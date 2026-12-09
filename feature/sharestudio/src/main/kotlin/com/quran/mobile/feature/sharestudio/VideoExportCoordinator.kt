package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.roundToInt

/** Target action upon completion of a video export job. */
enum class VideoExportAction {
  SHARE_AND_ARCHIVE,
  SAVE_TO_PHOTOS_AND_ARCHIVE,
  ARCHIVE_ONLY
}

/** Pure value description of a video export task so [VideoExportService] can execute independently of UI. */
data class VideoExportRequest(
  val jobId: String = UUID.randomUUID().toString(),
  val sourceTag: String,
  val action: VideoExportAction,
  val cardData: AyahShareCardData,
  val isKannada: Boolean,
  val qariId: Int,
  val qariName: String = "",
  val theme: AyahCardTheme = AyahCardTheme.EMERALD,
  val aspectRatio: AyahCardAspectRatio = AyahCardAspectRatio.STORY,
  val arabicFont: AyahCardArabicFont = AyahCardArabicFont.UTHMANIC,
  val translationFont: AyahCardTranslationFont = AyahCardTranslationFont.SERIF,
  val textColorScheme: AyahCardTextColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
  val customArabicColor: Int? = null,
  val translationTextColorScheme: AyahCardTextColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
  val customTranslationColor: Int? = null,
  val fontSizeScale: Float = 1.0f,
  val translationSizeScale: Float = fontSizeScale,
  val photoScale: Float = 1.0f,
  val backgroundTint: Float = 0.5f,
  val showArabic: Boolean = true,
  val showTranslation: Boolean = true,
  val showFootnotes: Boolean = false,
  val syncMultiAyahSlides: Boolean = true,
  val highlightWords: Boolean = true,
  /** Studio "Split long ayahs": an ayah too long for the card is shown in timed parts. */
  val splitLongAyahs: Boolean = false,
  val requestedQuality: AyahVideoExportQuality? = null,
  val backgroundVideoUrl: String? = null,
  val backgroundVideoCacheKey: String? = null,
  val backgroundPhotoUrl: String? = null,
  val backgroundPhotoCacheKey: String? = null,
  val stagedPhotoPath: String? = null,
  val preResolvedAudioSegment: AyahVideoExporter.AudioSegment? = null,
  val shareCaptionText: String? = null,
  val watermarkMode: AyahCardWatermarkMode = AyahCardWatermarkMode.FULL_BADGE,
  val closingDuaConfig: ClosingDuaConfig = ClosingDuaConfig(),
  /** End the video on the app end card (QR code + URL). */
  val includeAppEndCard: Boolean = true,
  val targetEndAyah: Int = cardData.endAyah.takeIf {
    cardData.endSura == cardData.startSura && it >= cardData.startAyah
  } ?: cardData.startAyah,
  val ayahListPairs: List<Pair<Int, Int>> = cardData.ayahSlides.map { it.sura to it.ayah }
)

/** Live observable state of the export queue for Studio, Preview, Gallery, and Notification UI. */
sealed class VideoExportJobState {
  data object Idle : VideoExportJobState()

  data class Running(
    val jobId: String,
    val sourceTag: String,
    val title: String,
    val action: VideoExportAction,
    val statusText: String,
    val percent: Int?,
    val isBackgrounded: Boolean = false
  ) : VideoExportJobState()
}

/** One-shot events emitted when an export job finishes, fails, or is cancelled. */
sealed class VideoExportEvent {
  data class Completed(
    val jobId: String,
    val sourceTag: String,
    val action: VideoExportAction,
    val item: GeneratedVideoItem,
    val shareCaptionText: String?,
    val savedToPhotos: Boolean,
    val wasBackgrounded: Boolean
  ) : VideoExportEvent()

  data class Failed(
    val jobId: String,
    val sourceTag: String,
    val action: VideoExportAction,
    val title: String,
    val message: String,
    val wasBackgrounded: Boolean
  ) : VideoExportEvent()

  data class Cancelled(
    val jobId: String,
    val sourceTag: String,
    val wasBackgrounded: Boolean
  ) : VideoExportEvent()
}

/**
 * Process-scoped coordinator bridging UI screens (`ShareAyahImageActivity`, `PreviewTabScreen`,
 * `GeneratedVideosActivity`) with the background-resilient [VideoExportService].
 */
object VideoExportCoordinator {

  private val pendingQueue = ConcurrentLinkedQueue<VideoExportRequest>()
  private val queuedRequestsById = ConcurrentHashMap<String, VideoExportRequest>()
  private val cancelledJobIds = ConcurrentHashMap.newKeySet<String>()
  private val backgroundedJobIds = ConcurrentHashMap.newKeySet<String>()
  private val activeGenerationScreens = ConcurrentHashMap.newKeySet<String>()

  private val _state = MutableStateFlow<VideoExportJobState>(VideoExportJobState.Idle)
  val state: StateFlow<VideoExportJobState> = _state.asStateFlow()

  private val _events = MutableSharedFlow<VideoExportEvent>(extraBufferCapacity = 8)
  val events: SharedFlow<VideoExportEvent> = _events.asSharedFlow()

  /**
   * Copies an in-memory [Bitmap] to a staging JPEG inside `filesDir/shared_exports/jobs` so
   * background export jobs never pin Activity references or large bitmaps in memory.
   */
  fun stagePhotoBitmap(context: Context, jobId: String, bitmap: Bitmap?): String? {
    if (bitmap == null || bitmap.isRecycled) return null
    return runCatching {
      val dir = File(context.applicationContext.filesDir, "shared_exports/jobs").apply { mkdirs() }
      val file = File(dir, "bg_$jobId.jpg")
      FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
      }
      if (file.exists() && file.length() > 0L) file.absolutePath else null
    }.getOrNull()
  }

  /** Enqueues [request] and ensures [VideoExportService] runs in the foreground until drained. */
  fun enqueue(context: Context, request: VideoExportRequest): String {
    val appCtx = context.applicationContext
    cancelledJobIds.remove(request.jobId)
    backgroundedJobIds.remove(request.jobId)
    queuedRequestsById[request.jobId] = request
    pendingQueue.add(request)
    if (_state.value is VideoExportJobState.Idle) {
      _state.value = VideoExportJobState.Running(
        jobId = request.jobId,
        sourceTag = request.sourceTag,
        title = request.cardData.referenceText,
        action = request.action,
        statusText = appCtx.getString(R.string.share_preparing),
        percent = null,
        isBackgrounded = false
      )
    }
    val startedService = runCatching {
      ContextCompat.startForegroundService(appCtx, VideoExportService.createStartIntent(appCtx))
    }
    if (startedService.isFailure) {
      Timber.w(startedService.exceptionOrNull(), "Unable to start VideoExportService in foreground")
      pendingQueue.remove(request)
      queuedRequestsById.remove(request.jobId)
      if ((_state.value as? VideoExportJobState.Running)?.jobId == request.jobId) {
        markIdle()
      }
      cleanupStagedPhoto(request)
      emitEvent(
        VideoExportEvent.Failed(
          jobId = request.jobId,
          sourceTag = request.sourceTag,
          action = request.action,
          title = request.cardData.referenceText,
          message = startedService.exceptionOrNull()?.message ?: "Foreground service blocked",
          wasBackgrounded = shouldNotifyOffGenerationScreen(request.jobId, request.sourceTag)
        )
      )
    }
    return request.jobId
  }

  fun moveToBackground(jobId: String) {
    backgroundedJobIds.add(jobId)
    val cur = _state.value
    if (cur is VideoExportJobState.Running && cur.jobId == jobId && !cur.isBackgrounded) {
      _state.value = cur.copy(isBackgrounded = true)
    }
  }

  fun cancelJob(jobId: String) {
    cancelledJobIds.add(jobId)
    val removedPending = queuedRequestsById.remove(jobId)
    if (removedPending != null) {
      pendingQueue.remove(removedPending)
      cleanupStagedPhoto(removedPending)
    }
    val cur = _state.value
    if (cur is VideoExportJobState.Running && cur.jobId == jobId) {
      _state.value = cur.copy(statusText = "Cancelling...")
    }
  }

  fun isCancelled(jobId: String): Boolean = jobId in cancelledJobIds

  fun isBackgrounded(jobId: String): Boolean = jobId in backgroundedJobIds

  fun setGenerationScreenVisible(sourceTag: String, visible: Boolean) {
    if (sourceTag.isBlank()) return
    if (visible) {
      activeGenerationScreens.add(sourceTag)
    } else {
      activeGenerationScreens.remove(sourceTag)
    }
  }

  fun isGenerationScreenVisible(sourceTag: String): Boolean =
    sourceTag in activeGenerationScreens

  fun isJobActiveOrQueued(jobId: String): Boolean {
    val cur = _state.value as? VideoExportJobState.Running
    return cur?.jobId == jobId || queuedRequestsById.containsKey(jobId)
  }

  internal fun shouldNotifyOffGenerationScreen(jobId: String, sourceTag: String): Boolean =
    isBackgrounded(jobId) || !isGenerationScreenVisible(sourceTag)

  internal fun pollNextPending(): VideoExportRequest? {
    while (true) {
      val next = pendingQueue.poll() ?: return null
      queuedRequestsById.remove(next.jobId)
      if (next.jobId !in cancelledJobIds) {
        return next
      }
      cleanupStagedPhoto(next)
    }
  }

  internal fun updateProgress(
    request: VideoExportRequest,
    statusText: String,
    percent: Int?
  ) {
    _state.value = VideoExportJobState.Running(
      jobId = request.jobId,
      sourceTag = request.sourceTag,
      title = request.cardData.referenceText,
      action = request.action,
      statusText = statusText,
      percent = percent,
      isBackgrounded = request.jobId in backgroundedJobIds
    )
  }

  internal fun markIdle() {
    _state.value = VideoExportJobState.Idle
  }

  internal suspend fun executeExportRequest(
    appContext: Context,
    request: VideoExportRequest,
    onProgressUpdate: (statusText: String, percent: Int?) -> Unit
  ): VideoExportEvent = withContext(Dispatchers.IO) {
    val exporter = AyahVideoExporter(appContext)
    val repo = RemoteBackgroundRepository(appContext)
    var decodedPhoto: Bitmap? = null
    try {
      if (isCancelled(request.jobId)) {
        return@withContext VideoExportEvent.Cancelled(
          jobId = request.jobId,
          sourceTag = request.sourceTag,
          wasBackgrounded = isBackgrounded(request.jobId)
        )
      }

      onProgressUpdate(appContext.getString(R.string.share_preparing), null)

      val videoBgFile = request.backgroundVideoUrl?.takeIf { it.isNotBlank() }?.let { url ->
        val dlText = appContext.getString(R.string.share_downloading_bg_video)
        onProgressUpdate(dlText, 0)
        val cacheKey = request.backgroundVideoCacheKey?.takeIf { it.isNotBlank() }
          ?: "vid_${url.hashCode()}"
        repo.loadVideo(url = url, cacheKey = cacheKey) { pct ->
          onProgressUpdate(dlText, pct)
        }
      }

      val useTransparentOverlay = videoBgFile != null
      val staticPhoto = if (useTransparentOverlay) {
        null
      } else {
        decodeStaticBackground(request, repo)?.also { decodedPhoto = it }
      }

      if (isCancelled(request.jobId)) {
        return@withContext VideoExportEvent.Cancelled(
          jobId = request.jobId,
          sourceTag = request.sourceTag,
          wasBackgrounded = shouldNotifyOffGenerationScreen(request.jobId, request.sourceTag)
        )
      }

      val segment = request.preResolvedAudioSegment ?: exporter.resolveAudioForAyah(
        sura = request.cardData.startSura,
        startAyah = request.cardData.startAyah,
        endAyah = request.targetEndAyah,
        qariId = request.qariId,
        ayahList = request.ayahListPairs
      ) { p ->
        onProgressUpdate(p.statusText, p.percent)
      }

      if (isCancelled(request.jobId)) {
        return@withContext VideoExportEvent.Cancelled(
          jobId = request.jobId,
          sourceTag = request.sourceTag,
          wasBackgrounded = shouldNotifyOffGenerationScreen(request.jobId, request.sourceTag)
        )
      }

      val baseWidth = 1080
      val baseHeight = request.aspectRatio.heightFor(baseWidth.toFloat()).roundToInt()
      val shouldSyncSlides = request.syncMultiAyahSlides && request.cardData.ayahSlides.size > 1
      val resolvedTitle = request.cardData.referenceText.ifBlank {
        if (request.targetEndAyah > request.cardData.startAyah) {
          "${request.cardData.startSura}:${request.cardData.startAyah}–${request.targetEndAyah}"
        } else {
          "${request.cardData.startSura}:${request.cardData.startAyah}"
        }
      }

      val closingDuaRenderer: ((Int, Int) -> Bitmap)? = if (request.closingDuaConfig.isEnabledAndValid) {
        { w, h ->
          AyahCardBitmapRenderer.renderClosingDuaFrame(
            context = appContext,
            config = request.closingDuaConfig,
            isKannada = request.isKannada,
            theme = request.theme,
            aspectRatio = request.aspectRatio,
            arabicFont = request.arabicFont,
            translationFont = request.translationFont,
            fontSizeScale = request.fontSizeScale,
            translationSizeScale = request.translationSizeScale,
            photoBackground = staticPhoto?.takeIf { !it.isRecycled },
            photoScale = request.photoScale,
            transparentBackground = useTransparentOverlay,
            backgroundTint = request.backgroundTint,
            cardWidthPx = w,
            cardHeightPxOverride = h,
            watermarkMode = request.watermarkMode
          )
        }
      } else {
        null
      }

      val appEndCardRenderer: ((Int, Int) -> Bitmap)? = if (request.includeAppEndCard) {
        { w, h ->
          AyahCardBitmapRenderer.renderAppEndCardFrame(
            context = appContext,
            theme = request.theme,
            aspectRatio = request.aspectRatio,
            photoBackground = staticPhoto?.takeIf { !it.isRecycled },
            photoScale = request.photoScale,
            transparentBackground = useTransparentOverlay,
            backgroundTint = request.backgroundTint,
            cardWidthPx = w,
            cardHeightPxOverride = h
          )
        }
      } else {
        null
      }
      val closingDuaMs = if (closingDuaRenderer != null) request.closingDuaConfig.resolvedDurationMs else 0L
      val appEndCardMs = if (appEndCardRenderer != null) AyahVideoExporter.APP_END_CARD_DURATION_MS else 0L

      val exportedMp4 = exporter.exportMp4WithSlides(
        baseWidth = baseWidth,
        baseHeight = baseHeight,
        segment = segment,
        backgroundVideoFile = videoBgFile,
        backgroundVideoScale = request.photoScale,
        slideFactory = { resolvedCues, targetWidth, targetHeight ->
          exporter.buildTimedExportSlides(
            resolvedCues = resolvedCues,
            cardData = request.cardData,
            isKannada = request.isKannada,
            syncMultiAyahSlides = shouldSyncSlides,
            highlightWords = request.highlightWords,
            qariId = request.qariId,
            splitLongAyahs = request.splitLongAyahs,
            partCountFor = { card ->
              AyahCardBitmapRenderer.requiredPartCount(
                context = appContext,
                data = card,
                theme = request.theme,
                aspectRatio = request.aspectRatio,
                arabicFont = request.arabicFont,
                translationFont = request.translationFont,
                fontSizeScale = request.fontSizeScale,
                translationSizeScale = request.translationSizeScale,
                showArabic = request.showArabic,
                showTranslation = request.showTranslation,
                showFootnotes = request.showFootnotes,
                cardHeightRatio = if (targetWidth > 0) targetHeight.toFloat() / targetWidth else null,
                watermarkMode = request.watermarkMode
              )
            }
          ) { slideCardData, highlightCharRanges, w, h ->
            AyahCardBitmapRenderer.render(
              context = appContext,
              data = slideCardData,
              theme = request.theme,
              aspectRatio = request.aspectRatio,
              arabicFont = request.arabicFont,
              translationFont = request.translationFont,
              textColorScheme = request.textColorScheme,
              customArabicColor = request.customArabicColor,
              translationTextColorScheme = request.translationTextColorScheme,
              customTranslationColor = request.customTranslationColor,
              fontSizeScale = request.fontSizeScale,
              translationSizeScale = request.translationSizeScale,
              showArabic = request.showArabic,
              showTranslation = request.showTranslation && slideCardData.translationText.isNotBlank(),
              showFootnotes = request.showFootnotes,
              photoBackground = staticPhoto?.takeIf { !it.isRecycled },
              photoScale = request.photoScale,
              transparentBackground = useTransparentOverlay,
              backgroundTint = request.backgroundTint,
              cardWidthPx = w,
              cardHeightPxOverride = h,
              highlightCharRanges = highlightCharRanges,
              watermarkMode = request.watermarkMode
            )
          }
        },
        trailingSilenceMs = closingDuaMs + appEndCardMs,
        closingDuaSlideRenderer = closingDuaRenderer,
        closingDuaDurationMs = closingDuaMs,
        appEndCardRenderer = appEndCardRenderer,
        recycleProducedBitmaps = true,
        requestedQuality = request.requestedQuality,
        isCancelled = { isCancelled(request.jobId) },
        onProgress = { p -> onProgressUpdate(p.statusText, p.percent) }
      )

      val resolvedQariName = request.qariName.ifBlank { segment.qariName }
      var item = GeneratedVideoLibrary.registerGeneratedVideo(
        context = appContext,
        sourceFile = exportedMp4,
        title = resolvedTitle,
        sura = request.cardData.startSura,
        startAyah = request.cardData.startAyah,
        endAyah = request.targetEndAyah,
        qariId = request.qariId,
        qariName = resolvedQariName,
        wordHighlightEnabled = request.highlightWords,
        moveFile = true
      )

      var savedToPhotos = false
      if (request.action == VideoExportAction.SAVE_TO_PHOTOS_AND_ARCHIVE) {
        savedToPhotos = GeneratedVideoLibrary.saveToDevicePhotos(appContext, item.id)
        if (savedToPhotos) {
          item = GeneratedVideoLibrary.findById(appContext, item.id) ?: item
        }
      }

      VideoExportEvent.Completed(
        jobId = request.jobId,
        sourceTag = request.sourceTag,
        action = request.action,
        item = item,
        shareCaptionText = request.shareCaptionText,
        savedToPhotos = savedToPhotos,
        wasBackgrounded = shouldNotifyOffGenerationScreen(request.jobId, request.sourceTag)
      )
    } catch (_: CancellationException) {
      VideoExportEvent.Cancelled(
        jobId = request.jobId,
        sourceTag = request.sourceTag,
        wasBackgrounded = shouldNotifyOffGenerationScreen(request.jobId, request.sourceTag)
      )
    } catch (t: Throwable) {
      Timber.e(t, "Background video export failed for job %s", request.jobId)
      VideoExportEvent.Failed(
        jobId = request.jobId,
        sourceTag = request.sourceTag,
        action = request.action,
        title = request.cardData.referenceText,
        message = t.message?.takeIf { it.isNotBlank() } ?: "error",
        wasBackgrounded = shouldNotifyOffGenerationScreen(request.jobId, request.sourceTag)
      )
    } finally {
      decodedPhoto?.let { if (!it.isRecycled) it.recycle() }
      cleanupStagedPhoto(request)
      cancelledJobIds.remove(request.jobId)
      backgroundedJobIds.remove(request.jobId)
    }
  }

  internal fun emitEvent(event: VideoExportEvent) {
    _events.tryEmit(event)
  }

  private suspend fun decodeStaticBackground(
    request: VideoExportRequest,
    repo: RemoteBackgroundRepository
  ): Bitmap? {
    val staged = request.stagedPhotoPath?.let(::File)
    if (staged != null && staged.exists() && staged.length() > 0L) {
      BitmapFactory.decodeFile(staged.absolutePath)?.let { return it }
    }
    val photoUrl = request.backgroundPhotoUrl?.takeIf { it.isNotBlank() } ?: return null
    val cacheKey = request.backgroundPhotoCacheKey?.takeIf { it.isNotBlank() }
      ?: "full_${photoUrl.hashCode()}"
    return repo.loadImage(url = photoUrl, cacheKey = cacheKey)
  }

  private fun cleanupStagedPhoto(request: VideoExportRequest) {
    request.stagedPhotoPath?.let { path ->
      runCatching { File(path).delete() }
    }
  }
}
