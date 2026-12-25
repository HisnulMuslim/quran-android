package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.OptIn
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C as Media3C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.UUID

internal data class SharePreviewRenderSignature(
  val displayedCardData: AyahShareCardData,
  val highlightRanges: List<IntRange>,
  val selectedTheme: AyahCardTheme,
  val selectedAspectRatio: AyahCardAspectRatio,
  val backgroundMode: Int,
  val isLiveVideoBackground: Boolean,
  val selectedRemotePhotoId: String?,
  val downloadedCloudPhoto: Bitmap?,
  val loadingVideoThumbnail: Bitmap?,
  val selectedArabicFont: AyahCardArabicFont,
  val selectedTranslationFont: AyahCardTranslationFont,
  val arabicColorScheme: AyahCardTextColorScheme,
  val customArabicColorInt: Int,
  val translationColorScheme: AyahCardTextColorScheme,
  val customTranslationColorInt: Int,
  val fontSizeScale: Float,
  val translationSizeScale: Float,
  val showArabic: Boolean,
  val showTranslation: Boolean,
  val showFootnotes: Boolean,
  val backgroundTint: Float,
  val effectiveOverlayPhotoScale: Float,
  val watermarkMode: AyahCardWatermarkMode,
  val closingDuaConfig: ClosingDuaConfig,
  val previewingClosingDua: Boolean,
  val previewingAppEndCard: Boolean = false
)

@Stable
internal class ShareStudioController(
  val context: Context,
  val initialData: AyahShareCardData,
  val isVideoMode: Boolean,
  val initialQariId: Int?,
  val initialBackgroundId: String?,
  val scope: CoroutineScope,
  val snackbarHostState: SnackbarHostState,
  val hostDeps: ShareStudioDependencies,
  val repository: RemoteBackgroundRepository,
  private val activeStudioJobIdState: MutableState<String?>,
  private val promptedExportNotifPermissionState: MutableState<Boolean>,
  var onClose: () -> Unit
) {
  var notifPermissionLauncher: ActivityResultLauncher<String>? = null
  var storagePermissionLauncher: ActivityResultLauncher<String>? = null

  var activeData by mutableStateOf(initialData)
  var surahAyahCount by mutableIntStateOf(hostDeps.getSurahAyahCount(initialData.startSura))
  var showAyahRangeSheet by mutableStateOf(false)
  var isUpdatingAyahRange by mutableStateOf(false)
  var userToggledSync by mutableStateOf(false)
  var draftRangeStart by mutableIntStateOf(initialData.startAyah.coerceAtLeast(1))
  var draftRangeEnd by mutableIntStateOf(
    if (initialData.endSura == initialData.startSura && initialData.endAyah >= initialData.startAyah) {
      initialData.endAyah
    } else {
      initialData.startAyah.coerceAtLeast(1)
    }
  )

  val isKn: Boolean
    get() = activeData.isKannada || context.resources.configuration.locales[0]?.language == "kn"

  private val isLowRamDevice: Boolean =
    (context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true
  private val previewRenderWidthPx: Int = if (isLowRamDevice) 720 else 1080
  private val imageExportWidthPx: Int = if (isLowRamDevice) 1080 else 1440

  // Videos tab is default when Share as Video; Photos tab is default when Share as Image
  var selectedTheme by mutableStateOf(AyahCardTheme.EMERALD)
  var selectedAspectRatio by mutableStateOf(AyahCardAspectRatio.STORY)
  var backgroundMode by mutableIntStateOf(if (isVideoMode) 2 else 1) // 0 = Colors, 1 = Photos, 2 = Videos
  var selectedRemotePhotoItem by mutableStateOf<RemoteAyahBackgroundItem?>(null)
  var downloadedCloudPhoto by mutableStateOf<Bitmap?>(null)
  private var photoDownloadJob: Job? = null

  var selectedRemoteVideoItem by mutableStateOf<RemoteAyahBackgroundItem?>(null)
  var downloadedCloudVideoFile by mutableStateOf<File?>(null)
  var loadingVideoThumbnail by mutableStateOf<Bitmap?>(null)
  var isLoadingRemoteVideo by mutableStateOf(false)
  var remoteVideoProgress by mutableStateOf<Int?>(null)
  private var videoDownloadJob: Job? = null
  var cloudSheetTab by mutableIntStateOf(if (isVideoMode) 1 else 0) // 0 = Photos, 1 = Videos

  var selectedArabicFont by mutableStateOf(AyahCardArabicFont.UTHMANIC)
  var selectedTranslationFont by mutableStateOf(AyahCardTranslationFont.SERIF)
  var colorTarget by mutableStateOf(AyahCardTextColorTarget.ARABIC)
  var arabicColorScheme by mutableStateOf(AyahCardTextColorScheme.THEME_DEFAULT)
  var customArabicColorInt by mutableIntStateOf(android.graphics.Color.rgb(255, 217, 128))
  var translationColorScheme by mutableStateOf(AyahCardTextColorScheme.THEME_DEFAULT)
  var customTranslationColorInt by mutableIntStateOf(android.graphics.Color.WHITE)

  /** Arabic text size (0.2…2.0). */
  var fontSizeScale by mutableFloatStateOf(1.0f)
  /** Translation and footnote size (0.2…2.0), set apart from the Arabic (iOS translationSizeScale). */
  var translationSizeScale by mutableFloatStateOf(1.0f)
  var photoScale by mutableFloatStateOf(1.0f)
  var backgroundTint by mutableFloatStateOf(0.5f)
  var showArabic by mutableStateOf(initialData.arabicText.isNotBlank())
  var showTranslation by mutableStateOf(initialData.translationText.isNotBlank())
  var showFootnotes by mutableStateOf(false)
  var captionMode by mutableStateOf(AyahShareCaptionMode.LINK_ONLY)

  var selectedTab by mutableStateOf(StudioCustomizationTab.STYLE)
  var milestoneSnapshot by mutableStateOf(RecitationMilestoneTracker.currentSnapshot(context))
  var previewingClosingDua by mutableStateOf(false)

  /**
   * Videos end on the app end card (QR code + URL). Every studio session starts with it on;
   * switching it off unlocks with the first reading milestone and asks each time (Sadaqah Jariyah).
   */
  var includeAppEndCard by mutableStateOf(true)
    private set

  /** "Keep the App End Card?" dialog, shown each time it is switched off. */
  var showEndCardOffDialog by mutableStateOf(false)
  var previewingAppEndCard by mutableStateOf(false)

  val canRemoveAppEndCard: Boolean
    get() = milestoneSnapshot.isMinimalUnlocked

  val effectiveAppEndCard: Boolean
    get() = includeAppEndCard || !canRemoveAppEndCard

  /**
   * Videos carry the full promotion on the App End Card, so their verse frames start on the light
   * Minimal Credit, available before its milestone while the end card is on. Images (one frame,
   * no end card) keep the Full Badge with its QR code. False: the tracker's selection applies.
   */
  var videoMinimalCredit by mutableStateOf(isVideoMode)
    private set

  val minimalCreditViaEndCard: Boolean
    get() = isVideoMode && effectiveAppEndCard

  /** What the verse frames show (this session's choice layered over the tracker's). */
  val effectiveWatermarkMode: AyahCardWatermarkMode
    get() = if (videoMinimalCredit && (minimalCreditViaEndCard || milestoneSnapshot.isMinimalUnlocked)) {
      AyahCardWatermarkMode.MINIMAL_TEXT
    } else {
      milestoneSnapshot.effectiveWatermarkMode
    }

  fun isWatermarkAvailable(mode: AyahCardWatermarkMode): Boolean = when (mode) {
    AyahCardWatermarkMode.FULL_BADGE -> true
    AyahCardWatermarkMode.MINIMAL_TEXT -> milestoneSnapshot.isMinimalUnlocked || minimalCreditViaEndCard
    AyahCardWatermarkMode.NONE -> milestoneSnapshot.isCleanUnlocked
  }

  /** Debug "Reset": back to this session's starting badge. */
  fun resetWatermarkToSessionDefault() {
    videoMinimalCredit = isVideoMode
    RecitationMilestoneTracker.selectWatermarkMode(context, AyahCardWatermarkMode.FULL_BADGE)
  }

  fun setAppEndCard(include: Boolean) {
    if (!include && !canRemoveAppEndCard) {
      val label = RecitationMilestoneTracker.formatDurationCompact(RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS)
      scope.launch {
        snackbarHostState.showSnackbar(context.getString(R.string.share_end_card_locked_message, label))
      }
      return
    }
    if (!include) {
      showEndCardOffDialog = true
      return
    }
    applyAppEndCard(true)
  }

  /** The dialog's "Turn off": remove the end card from this video. */
  fun confirmAppEndCardOff() {
    showEndCardOffDialog = false
    applyAppEndCard(false)
  }

  private fun applyAppEndCard(include: Boolean) {
    includeAppEndCard = include
    if (!include) previewingAppEndCard = false
  }

  /** Share options sheet (video quality, accompanying text), opened from the row above the buttons. */
  var showShareOptionsSheet by mutableStateOf(false)

  /** Ayah timings of the last resolved preview audio; kept across pause so the seekbar can map times. */
  var timelineCues by mutableStateOf<List<AyahVideoExporter.AyahAudioCue>>(emptyList())
    private set
  private var timelinePlans: List<AyahVideoExporter.ExportSlidePlan> = emptyList()
  private var cachedSegment: Pair<String, AyahVideoExporter.AudioSegment>? = null

  private val segmentKey: String
    get() = "$selectedQariId|${activeData.startSura}|${activeData.startAyah}|$targetEndAyah|${ayahListPairs.hashCode()}"

  /** Playback position across recitation and outros (ms from the start), for the mini-player's bar. */
  var previewPositionMs by mutableLongStateOf(0L)
    private set

  /** Recitation length of the last resolved preview audio, for the timeline's total; null until known. */
  var knownRecitationMs by mutableStateOf<Long?>(null)
    private set

  /** Recitation length for the seekbar: the resolved audio's, or an estimate until it is known. */
  val timelineRecitationMs: Long
    get() = knownRecitationMs ?: ((targetEndAyah - activeData.startAyah + 1).coerceAtLeast(1) * 8_000L)

  val timelineDuaMs: Long
    get() = if (isVideoMode) milestoneSnapshot.closingDuaConfig.resolvedDurationMs else 0L

  val timelineAppMs: Long
    get() = if (isVideoMode && effectiveAppEndCard) AyahVideoExporter.APP_END_CARD_DURATION_MS else 0L

  /** The exported video's length: recitation, then the closing du'a and the App End Card. */
  val timelineTotalMs: Long
    get() = timelineRecitationMs + timelineDuaMs + timelineAppMs

  /** Where ayah card [slideIndex] starts on the timeline (audio cues, or evenly until they are known). */
  fun ayahStartMs(slideIndex: Int): Long {
    val slide = activeData.ayahSlides.getOrNull(slideIndex)
    val cue = slide?.let { sl -> timelineCues.firstOrNull { it.sura == sl.sura && it.ayah == sl.ayah } }
    if (cue != null) return cue.relativeStartMs.coerceAtLeast(0L)
    val count = activeData.ayahSlides.size.coerceAtLeast(1)
    return timelineRecitationMs * slideIndex / count
  }

  /** Shows the frame the video has at [ms]: an ayah card (or part of one), the du'a or the app card. */
  private fun showFrameAt(ms: Long) {
    val rec = timelineRecitationMs
    val dua = timelineDuaMs
    if (ms >= rec && (dua > 0L || timelineAppMs > 0L)) {
      activePreviewPartCard = null
      activePreviewHighlightRanges = emptyList()
      if (dua > 0L && ms < rec + dua) {
        previewingAppEndCard = false
        previewingClosingDua = true
      } else {
        previewingClosingDua = false
        previewingAppEndCard = true
      }
      return
    }
    previewingClosingDua = false
    previewingAppEndCard = false
    if (hasMultiAyahSlides && syncAyahWithAudio) {
      var idx = 0
      for (n in activeData.ayahSlides.indices) if (ayahStartMs(n) <= ms) idx = n
      activePreviewSlideIndex = idx
    }
    activePreviewPartCard = if (splitLongAyahs) {
      findExportPlanAt(timelinePlans, ms)?.takeIf { it.partCount > 1 }?.slideCardData
    } else {
      null
    }
  }

  /** Seekbar / steps: jump to [ms]. Playing keeps playing from there; paused shows that frame. */
  fun seekPreview(ms: Long) {
    val target = ms.coerceIn(0L, timelineTotalMs)
    if (isPlayingAudioPreview || isLoadingAudioPreview) {
      startAudioPreview(isAutoPlay = false, fromMs = target)
    } else {
      previewPositionMs = target
      showFrameAt(target)
    }
  }

  /** Dragging the seekbar pauses; frames follow the thumb. Returns whether it was playing. */
  fun beginScrub(): Boolean {
    val wasPlaying = isPlayingAudioPreview || isLoadingAudioPreview
    if (wasPlaying) pauseAudioPreview()
    return wasPlaying
  }

  fun scrubTo(ms: Long) {
    val target = ms.coerceIn(0L, timelineTotalMs)
    previewPositionMs = target
    showFrameAt(target)
  }

  fun endScrub(resume: Boolean) {
    if (resume) startAudioPreview(isAutoPlay = false, fromMs = previewPositionMs)
  }

  /** Pause: stop the audio but keep the position and the frame on screen. */
  fun pauseAudioPreview() {
    val position = previewPositionMs
    stopAudioPreview()
    previewPositionMs = position
    showFrameAt(position)
  }

  /** Show ayah card [slideIndex] (or the single card) from its start. */
  fun previewVerseSegment(slideIndex: Int) {
    seekPreview(if (previewVerseStepCount > 1) ayahStartMs(slideIndex) else 0L)
  }

  /** Show the closing du'a from its start. */
  fun previewClosingDuaSegment() {
    seekPreview(timelineRecitationMs)
  }

  /** Show the App End Card from its start. */
  fun previewAppEndCardSegment() {
    seekPreview(timelineRecitationMs + timelineDuaMs)
  }

  /** Ayah cards the preview can step through (1 when the range is one card). */
  val previewVerseStepCount: Int
    get() = if (syncAyahWithAudio && hasMultiAyahSlides) activeData.ayahSlides.size else 1

  /** Preview steps in play order: each ayah card, then the closing du'a and the App End Card. */
  val previewStepCount: Int
    get() = previewVerseStepCount + (if (timelineDuaMs > 0L) 1 else 0) + (if (timelineAppMs > 0L) 1 else 0)

  val previewStepIndex: Int
    get() = when {
      previewingAppEndCard -> previewStepCount - 1
      previewingClosingDua -> previewVerseStepCount
      previewVerseStepCount > 1 -> activePreviewSlideIndex.coerceIn(0, previewVerseStepCount - 1)
      else -> 0
    }

  /** Swipe / arrows on the preview: next or previous step, from its start (playing keeps playing). */
  fun stepPreview(delta: Int) {
    val target = (previewStepIndex + delta).coerceIn(0, previewStepCount - 1)
    if (target == previewStepIndex) return
    when {
      target < previewVerseStepCount -> previewVerseSegment(target)
      target == previewVerseStepCount && timelineDuaMs > 0L -> previewClosingDuaSegment()
      else -> previewAppEndCardSegment()
    }
  }

  val hasMultiAyahSlides: Boolean
    get() = activeData.ayahSlides.size > 1
  var syncAyahWithAudio by mutableStateOf(isVideoMode && initialData.ayahSlides.size > 1)
  var activePreviewSlideIndex by mutableIntStateOf(0)
  var selectedVideoQuality by mutableStateOf(AyahVideoExportQuality.STANDARD_720P)
  var videoResolutionFilter by mutableStateOf(RemoteVideoResolutionFilter.ALL)

  var catalogItems by mutableStateOf<List<RemoteAyahBackgroundItem>>(emptyList())
  val photoCatalogItems by derivedStateOf { catalogItems.filter { !it.isVideo } }
  val videoCatalogItems by derivedStateOf { catalogItems.filter { it.isVideo } }
  var isLoadingCatalog by mutableStateOf(false)
  var isLoadingRemoteImage by mutableStateOf(false)
  var downloadedPhotoIdSet by mutableStateOf<Set<String>>(emptySet())
  var downloadedVideoIdSet by mutableStateOf<Set<String>>(emptySet())
  val downloadedPhotoCatalogItems by derivedStateOf {
    photoCatalogItems.filter { it.id in downloadedPhotoIdSet }
  }
  val downloadedVideoCatalogItems by derivedStateOf {
    videoCatalogItems.filter { it.id in downloadedVideoIdSet }
  }
  val inlinePhotoCatalogItems by derivedStateOf {
    buildInlineCatalogItems(downloadedPhotoCatalogItems, photoCatalogItems, selectedRemotePhotoItem?.id)
  }
  val inlineVideoCatalogItems by derivedStateOf {
    buildInlineCatalogItems(downloadedVideoCatalogItems, videoCatalogItems, selectedRemoteVideoItem?.id)
  }

  var showCloudSheet by mutableStateOf(false)
  var showReciterSheet by mutableStateOf(false)
  var reciterOptions by mutableStateOf<List<StudioReciterOption>>(emptyList())
  var showColorPickerDialog by mutableStateOf(false)
  var showNoBadgeSadaqahDialog by mutableStateOf(false)
  var isFullScreenPreview by mutableStateOf(false)
  var isExportingImage by mutableStateOf(false)
  var imageExportActionIsSave by mutableStateOf(false)
  var imageExportStatusText by mutableStateOf<String?>(null)
  var imageExportProgressPercent by mutableStateOf<Int?>(null)

  var activeStudioJobId: String?
    get() = activeStudioJobIdState.value
    set(value) {
      activeStudioJobIdState.value = value
    }

  var promptedExportNotifPermission: Boolean
    get() = promptedExportNotifPermissionState.value
    set(value) {
      promptedExportNotifPermissionState.value = value
    }

  var coordinatorState by mutableStateOf(VideoExportCoordinator.state.value)
  val activeVideoJob: VideoExportJobState.Running?
    get() = (coordinatorState as? VideoExportJobState.Running)?.takeIf {
      it.jobId == activeStudioJobId && !it.isBackgrounded
    }
  val isAnyVideoExportRunning: Boolean
    get() = coordinatorState is VideoExportJobState.Running
  val isExporting: Boolean
    get() = isExportingImage || activeVideoJob != null
  val exportActionIsSave: Boolean
    get() = activeVideoJob?.let {
      it.action == VideoExportAction.SAVE_TO_PHOTOS_AND_ARCHIVE
    } ?: imageExportActionIsSave
  val exportStatusText: String?
    get() = activeVideoJob?.statusText ?: imageExportStatusText
  val exportProgressPercent: Int?
    get() = activeVideoJob?.percent ?: imageExportProgressPercent

  private val mainHandler = Handler(Looper.getMainLooper())
  private val previewHandler = Handler(Looper.getMainLooper())

  var isPlayingAudioPreview by mutableStateOf(false)
  var isLoadingAudioPreview by mutableStateOf(false)
  var isPreviewMuted by mutableStateOf(
    SharePreviewPlaybackPolicy.shouldStartPreviewMuted(
      context,
      SharePreviewPlaybackPolicy.isSharePreviewMuted(context)
    )
  )
  var userUnmutedInSession by mutableStateOf(false)
  var isAudioCachedForSelectedQari by mutableStateOf(true)
  var isLifecycleResumed by mutableStateOf(true)
  var didAttemptInitialAutoPlay by mutableStateOf(false)
  private var appliedInitialBackground = false
  private var previewSessionToken: Int = 0
  var previewAudioStatusText by mutableStateOf<String?>(null)
  var previewAudioPercent by mutableStateOf<Int?>(null)
  private var previewJob: Job? = null

  val availableQaris: List<Pair<Int, String>> =
    if (isVideoMode) AyahVideoExporter(context).getAvailableQaris() else emptyList()

  var selectedQariId by mutableIntStateOf(
    if (isVideoMode) {
      initialQariId?.takeIf { id -> availableQaris.any { it.first == id } }
        ?: AyahVideoExporter(context).getDefaultQariId()
    } else {
      0
    }
  )
  val selectedQariName: String?
    get() = availableQaris.firstOrNull { it.first == selectedQariId }?.second
  var previewQariName by mutableStateOf<String?>(selectedQariName)
  var mediaPlayer by mutableStateOf<ExoPlayer?>(null)

  val targetEndAyah: Int
    get() = if (activeData.endSura == activeData.startSura && activeData.endAyah >= activeData.startAyah) {
      activeData.endAyah
    } else {
      activeData.startAyah
    }

  val ayahListPairs: List<Pair<Int, Int>>
    get() = activeData.ayahSlides.map { it.sura to it.ayah }

  var highlightWordWithAudio by mutableStateOf(true)
  var reciterSupportsWordHighlight by mutableStateOf(false)
  val effectiveHighlightWords: Boolean
    get() = isVideoMode && highlightWordWithAudio && reciterSupportsWordHighlight

  suspend fun refreshWordHighlightSupport() {
    reciterSupportsWordHighlight = if (isVideoMode) {
      withContext(Dispatchers.IO) { hostDeps.supportsWordHighlight(selectedQariId) }
    } else {
      false
    }
  }

  var activePreviewCues by mutableStateOf<List<AyahVideoExporter.AyahAudioCue>>(emptyList())
  var previewSlidePlans by mutableStateOf<List<AyahVideoExporter.ExportSlidePlan>>(emptyList())
  var activePreviewHighlightRanges by mutableStateOf<List<IntRange>>(emptyList())
  /** Split long ayahs: show an ayah too long for the card in timed parts (video only). */
  var splitLongAyahs by mutableStateOf(true)
  /** The part card the preview is reciting, when the playing ayah is split. */
  var activePreviewPartCard by mutableStateOf<AyahShareCardData?>(null)

  /** Parts an ayah card needs at the current style (see [AyahCardBitmapRenderer.requiredPartCount]). */
  fun partCountFor(card: AyahShareCardData): Int = AyahCardBitmapRenderer.requiredPartCount(
    context = context,
    data = card,
    theme = selectedTheme,
    aspectRatio = selectedAspectRatio,
    arabicFont = selectedArabicFont,
    translationFont = selectedTranslationFont,
    fontSizeScale = fontSizeScale,
    translationSizeScale = translationSizeScale,
    showArabic = showArabic,
    showTranslation = showTranslation,
    showFootnotes = showFootnotes,
    watermarkMode = effectiveWatermarkMode
  )

  val isLiveVideoBackground: Boolean
    get() = isVideoMode && backgroundMode == 2 && downloadedCloudVideoFile != null

  val activePhotoBitmap: Bitmap?
    get() = when {
      backgroundMode == 0 -> null
      backgroundMode == 2 -> if (downloadedCloudVideoFile == null) loadingVideoThumbnail else null
      else -> downloadedCloudPhoto
    }

  val displayedCardData by derivedStateOf {
    val partCard = activePreviewPartCard
    if (isVideoMode && partCard != null) {
      partCard
    } else if (isVideoMode && syncAyahWithAudio && activeData.ayahSlides.isNotEmpty()) {
      activeData.ayahSlides[activePreviewSlideIndex.coerceIn(0, activeData.ayahSlides.lastIndex)].toCardData(isKn)
    } else {
      activeData
    }
  }

  val activeColorScheme: AyahCardTextColorScheme
    get() = if (colorTarget == AyahCardTextColorTarget.ARABIC) {
      arabicColorScheme
    } else {
      translationColorScheme
    }

  val effectiveOverlayPhotoScale: Float
    get() = if (isLiveVideoBackground) 1.0f else photoScale

  var previewBitmap by mutableStateOf<Bitmap?>(null)
  var renderedPreviewSlideKey by mutableStateOf("")

  suspend fun loadRecommendedQuality() {
    if (isVideoMode) {
      selectedVideoQuality = withContext(Dispatchers.IO) {
        AyahVideoExporter(context).recommendedExportQuality()
      }
    }
  }

  suspend fun collectExportEvents() {
    val restoredId = activeStudioJobId
    if (restoredId != null && !VideoExportCoordinator.isJobActiveOrQueued(restoredId)) {
      activeStudioJobId = null
    }
    VideoExportCoordinator.events.collect { event ->
      when (event) {
        is VideoExportEvent.Completed -> {
          if (event.jobId == activeStudioJobId) {
            activeStudioJobId = null
            if (!event.wasBackgrounded) {
              if (event.action == VideoExportAction.SHARE_AND_ARCHIVE) {
                val sendIntent = GeneratedVideoLibrary.buildShareIntent(
                  context = context,
                  item = event.item,
                  captionText = event.shareCaptionText
                )
                if (sendIntent != null) {
                  context.startActivity(
                    Intent.createChooser(sendIntent, context.getString(R.string.share_video_title))
                  )
                } else {
                  snackbarHostState.showSnackbar(
                    context.getString(R.string.share_error_share_reason, "missing file")
                  )
                }
              } else if (event.action == VideoExportAction.SAVE_TO_PHOTOS_AND_ARCHIVE) {
                val msgRes = if (event.savedToPhotos) {
                  R.string.share_gallery_saved_and_archived
                } else {
                  R.string.share_error_save
                }
                snackbarHostState.showSnackbar(context.getString(msgRes))
              }
            }
          }
        }
        is VideoExportEvent.Failed -> {
          if (event.jobId == activeStudioJobId) {
            activeStudioJobId = null
            if (!event.wasBackgrounded) {
              snackbarHostState.showSnackbar(
                context.getString(
                  if (event.action == VideoExportAction.SAVE_TO_PHOTOS_AND_ARCHIVE) {
                    R.string.share_error_save_reason
                  } else {
                    R.string.share_error_create_video_reason
                  },
                  event.message
                )
              )
            }
          }
        }
        is VideoExportEvent.Cancelled -> {
          if (event.jobId == activeStudioJobId) {
            activeStudioJobId = null
            snackbarHostState.showSnackbar(context.getString(R.string.share_export_cancelled))
          }
        }
      }
    }
  }

  suspend fun refreshDownloadedPhotoIds() {
    downloadedPhotoIdSet = repository.filterCachedPhotoIds(photoCatalogItems)
  }

  suspend fun refreshDownloadedVideoIds() {
    downloadedVideoIdSet = repository.filterCachedVideoIds(videoCatalogItems)
  }

  suspend fun loadCatalog() {
    suspend fun applyCatalog(items: List<RemoteAyahBackgroundItem>) {
      catalogItems = items
      val cachedPhotos = repository.filterCachedPhotoIds(items)
      val cachedVideos = repository.filterCachedVideoIds(items)
      downloadedPhotoIdSet = cachedPhotos
      downloadedVideoIdSet = cachedVideos
      if (isVideoMode && backgroundMode == 2) {
        val preferred = if (!appliedInitialBackground) {
          initialBackgroundId?.let { id -> items.firstOrNull { it.isVideo && it.id == id } }
        } else {
          null
        }
        if (preferred != null) {
          appliedInitialBackground = true
          selectCloudVideoItem(preferred)
        } else if (selectedRemoteVideoItem == null) {
          val targetVideo = repository.pickDefaultBackground(
            items = items.filter { it.isVideo },
            cachedIds = cachedVideos,
            isVideo = true
          )
          targetVideo?.let { selectCloudVideoItem(it) }
        }
      } else if (backgroundMode == 1) {
        val preferred = if (!appliedInitialBackground) {
          initialBackgroundId?.let { id -> items.firstOrNull { !it.isVideo && it.id == id } }
        } else {
          null
        }
        if (preferred != null) {
          appliedInitialBackground = true
          selectCloudPhotoItem(preferred)
        } else if (selectedRemotePhotoItem == null) {
          val targetPhoto = repository.pickDefaultBackground(
            items = items.filter { !it.isVideo },
            cachedIds = cachedPhotos,
            isVideo = false
          )
          targetPhoto?.let { selectCloudPhotoItem(it) }
        }
      }
    }

    isLoadingCatalog = true
    val cached = repository.cachedCatalogItems()
    if (cached.isNotEmpty()) {
      applyCatalog(cached)
    }
    val fetched = runCatching { repository.fetchCatalog() }.getOrDefault(emptyList())
    if (fetched.isNotEmpty()) {
      applyCatalog(fetched)
    }
    isLoadingCatalog = false
  }

  fun buildPreviewRenderSignature(): SharePreviewRenderSignature {
    return SharePreviewRenderSignature(
      displayedCardData = displayedCardData,
      highlightRanges = activePreviewHighlightRanges,
      selectedTheme = selectedTheme,
      selectedAspectRatio = selectedAspectRatio,
      backgroundMode = backgroundMode,
      isLiveVideoBackground = isLiveVideoBackground,
      selectedRemotePhotoId = selectedRemotePhotoItem?.id,
      downloadedCloudPhoto = downloadedCloudPhoto,
      loadingVideoThumbnail = loadingVideoThumbnail,
      selectedArabicFont = selectedArabicFont,
      selectedTranslationFont = selectedTranslationFont,
      arabicColorScheme = arabicColorScheme,
      customArabicColorInt = customArabicColorInt,
      translationColorScheme = translationColorScheme,
      customTranslationColorInt = customTranslationColorInt,
      fontSizeScale = fontSizeScale,
      translationSizeScale = translationSizeScale,
      showArabic = showArabic,
      showTranslation = showTranslation,
      showFootnotes = showFootnotes,
      backgroundTint = backgroundTint,
      effectiveOverlayPhotoScale = effectiveOverlayPhotoScale,
      watermarkMode = effectiveWatermarkMode,
      closingDuaConfig = milestoneSnapshot.closingDuaConfig,
      previewingClosingDua = isVideoMode && previewingClosingDua && milestoneSnapshot.closingDuaConfig.isEnabledAndValid,
      previewingAppEndCard = isVideoMode && previewingAppEndCard && effectiveAppEndCard
    )
  }

  suspend fun renderPreviewBitmap(sig: SharePreviewRenderSignature) {
    val photoBmp = when {
      sig.backgroundMode == 0 -> null
      sig.backgroundMode == 2 -> if (sig.isLiveVideoBackground) null else sig.loadingVideoThumbnail
      else -> sig.downloadedCloudPhoto
    }
    val rendered = withContext(Dispatchers.Default) {
      try {
        if (sig.previewingAppEndCard) {
          AyahCardBitmapRenderer.renderAppEndCardFrame(
            context = context,
            theme = sig.selectedTheme,
            aspectRatio = sig.selectedAspectRatio,
            photoBackground = photoBmp?.takeIf { !it.isRecycled },
            photoScale = sig.effectiveOverlayPhotoScale,
            transparentBackground = sig.isLiveVideoBackground,
            backgroundTint = sig.backgroundTint,
            cardWidthPx = previewRenderWidthPx
          )
        } else if (sig.previewingClosingDua) {
          AyahCardBitmapRenderer.renderClosingDuaFrame(
            context = context,
            config = sig.closingDuaConfig,
            isKannada = sig.displayedCardData.isKannada,
            theme = sig.selectedTheme,
            aspectRatio = sig.selectedAspectRatio,
            arabicFont = sig.selectedArabicFont,
            translationFont = sig.selectedTranslationFont,
            fontSizeScale = sig.fontSizeScale,
            translationSizeScale = sig.translationSizeScale,
            photoBackground = photoBmp?.takeIf { !it.isRecycled },
            photoScale = sig.effectiveOverlayPhotoScale,
            transparentBackground = sig.isLiveVideoBackground,
            backgroundTint = sig.backgroundTint,
            cardWidthPx = previewRenderWidthPx,
            watermarkMode = sig.watermarkMode
          )
        } else {
          AyahCardBitmapRenderer.render(
            context = context,
            data = sig.displayedCardData,
            theme = sig.selectedTheme,
            aspectRatio = sig.selectedAspectRatio,
            arabicFont = sig.selectedArabicFont,
            translationFont = sig.selectedTranslationFont,
            textColorScheme = sig.arabicColorScheme,
            customArabicColor = sig.customArabicColorInt,
            translationTextColorScheme = sig.translationColorScheme,
            customTranslationColor = sig.customTranslationColorInt,
            fontSizeScale = sig.fontSizeScale,
            translationSizeScale = sig.translationSizeScale,
            showArabic = sig.showArabic,
            showTranslation = sig.showTranslation,
            showFootnotes = sig.showFootnotes,
            photoBackground = photoBmp?.takeIf { !it.isRecycled },
            photoScale = sig.effectiveOverlayPhotoScale,
            transparentBackground = sig.isLiveVideoBackground,
            backgroundTint = sig.backgroundTint,
            cardWidthPx = previewRenderWidthPx,
            highlightCharRanges = sig.highlightRanges,
            watermarkMode = sig.watermarkMode
          )
        }
      } catch (t: Throwable) {
        if (t is CancellationException) throw t
        Timber.e(t, "Failed to render preview bitmap")
        null
      }
    }
    if (rendered != null) {
      previewBitmap = rendered
      renderedPreviewSlideKey = if (sig.previewingAppEndCard) {
        "app_end_card"
      } else if (sig.previewingClosingDua) {
        val dua = sig.closingDuaConfig
        "closing_dua:${dua.mode.id}:${dua.preset.id}:${dua.deceasedTemplate.id}:${dua.gender.id}:${dua.sanitizedName}"
      } else {
        "${sig.displayedCardData.startSura}:${sig.displayedCardData.startAyah}:${sig.displayedCardData.endAyah}"
      }
    }
  }

  suspend fun rebuildPreviewSlidePlans() {
    activePreviewHighlightRanges = emptyList()
    activePreviewPartCard = null
    if (activePreviewCues.isEmpty()) {
      previewSlidePlans = emptyList()
      return
    }
    val plans = withContext(Dispatchers.IO) {
      AyahVideoExporter(context).buildExportSlidePlans(
        resolvedCues = activePreviewCues,
        cardData = activeData,
        isKannada = isKn,
        syncMultiAyahSlides = syncAyahWithAudio,
        highlightWords = effectiveHighlightWords,
        qariId = selectedQariId,
        splitLongAyahs = isVideoMode && splitLongAyahs,
        partCountFor = ::partCountFor
      )
    }
    previewSlidePlans = plans
  }

  suspend fun checkAudioEligibilityAndAutoPlay() {
    if (!isVideoMode || activeData.startSura <= 0 || activeData.startAyah <= 0) return
    val eligibility = withContext(Dispatchers.IO) {
      AyahVideoExporter(context).checkPreviewAudioEligibility(
        sura = activeData.startSura,
        startAyah = activeData.startAyah,
        endAyah = targetEndAyah,
        qariId = selectedQariId,
        ayahList = ayahListPairs
      )
    }
    isAudioCachedForSelectedQari = eligibility.isCachedLocally
    if (!didAttemptInitialAutoPlay && isLifecycleResumed && !isExporting) {
      didAttemptInitialAutoPlay = true
      if (eligibility.canAutoPlay && !isPlayingAudioPreview && !isLoadingAudioPreview) {
        startAudioPreview(isAutoPlay = true)
      }
    }
  }

  fun openReciterSheet() {
    if (!isVideoMode || availableQaris.isEmpty()) return
    showReciterSheet = true
  }

  suspend fun refreshReciterOptions() {
    if (!isVideoMode) {
      reciterOptions = emptyList()
      return
    }
    val dataSnapshot = activeData
    val endAyahSnapshot = targetEndAyah
    val pairsSnapshot = ayahListPairs
    val built = withContext(Dispatchers.IO) {
      val exporter = AyahVideoExporter(context)
      hostDeps.getAvailableQaris()
        .map { qari ->
          val cached = if (dataSnapshot.startSura > 0 && dataSnapshot.startAyah > 0) {
            exporter.checkPreviewAudioEligibility(
              sura = dataSnapshot.startSura,
              startAyah = dataSnapshot.startAyah,
              endAyah = endAyahSnapshot,
              qariId = qari.id,
              ayahList = pairsSnapshot
            ).isCachedLocally
          } else {
            false
          }
          StudioReciterOption(
            id = qari.id,
            name = qari.name,
            isGapless = qari.isGapless,
            supportsWordSync = hostDeps.supportsWordHighlight(qari.id),
            isCachedForActiveRange = cached
          )
        }
        .sortedWith(
          compareByDescending<StudioReciterOption> { it.supportsWordSync }
            .thenByDescending { it.isCachedForActiveRange }
        )
    }
    reciterOptions = built
  }

  fun onQariSelected(qId: Int, qName: String) {
    if (selectedQariId == qId) return
    val wasActive = isPlayingAudioPreview || isLoadingAudioPreview
    stopAudioPreview()
    selectedQariId = qId
    previewQariName = qName
    knownRecitationMs = null
    timelineCues = emptyList()
    timelinePlans = emptyList()
    scope.launch {
      val eligibility = withContext(Dispatchers.IO) {
        AyahVideoExporter(context).checkPreviewAudioEligibility(
          sura = activeData.startSura,
          startAyah = activeData.startAyah,
          endAyah = targetEndAyah,
          qariId = qId,
          ayahList = ayahListPairs
        )
      }
      if (selectedQariId == qId) {
        isAudioCachedForSelectedQari = eligibility.isCachedLocally
        if (wasActive) {
          startAudioPreview(isAutoPlay = false)
        } else if (eligibility.canAutoPlay && isLifecycleResumed && !isExporting) {
          startAudioPreview(isAutoPlay = true)
        }
      }
    }
  }

  fun selectBackgroundMode(newMode: Int) {
    backgroundMode = newMode
    if (newMode == 1 && selectedRemotePhotoItem == null) {
      repository.pickDefaultBackground(
        items = photoCatalogItems,
        cachedIds = downloadedPhotoIdSet,
        isVideo = false
      )?.let { selectCloudPhotoItem(it) }
    } else if (newMode == 2 && selectedRemoteVideoItem == null) {
      repository.pickDefaultBackground(
        items = videoCatalogItems,
        cachedIds = downloadedVideoIdSet,
        isVideo = true
      )?.let { selectCloudVideoItem(it) }
    }
  }

  fun selectCloudPhotoItem(item: RemoteAyahBackgroundItem) {
    if (item.imageUrl.isBlank()) return
    selectedRemotePhotoItem = item
    backgroundMode = 1
    photoScale = 1.0f
    repository.recordRecentBackground(item.id, isVideo = false)

    val cacheKey = "full_${item.id}"
    photoDownloadJob?.cancel()
    if (!repository.hasCachedImage(cacheKey)) {
      downloadedCloudPhoto = null
    }
    isLoadingRemoteImage = true
    photoDownloadJob = scope.launch {
      try {
        val fullBmp = repository.loadImage(url = item.imageUrl, cacheKey = cacheKey)
        if (selectedRemotePhotoItem?.id == item.id) {
          if (fullBmp != null) {
            downloadedCloudPhoto = fullBmp
          } else {
            selectedRemotePhotoItem = null
            snackbarHostState.showSnackbar(context.getString(R.string.share_error_bg_photo))
          }
        }
      } catch (_: CancellationException) {
        // User selected another photo
      } finally {
        if (selectedRemotePhotoItem?.id == item.id) {
          isLoadingRemoteImage = false
        }
      }
    }
  }

  fun selectCloudVideoItem(item: RemoteAyahBackgroundItem) {
    val videoUrl = item.videoUrl ?: return
    selectedRemoteVideoItem = item
    backgroundMode = 2
    photoScale = 1.0f
    repository.recordRecentBackground(item.id, isVideo = true)

    val cacheKey = "vid_${item.id}"
    val existing = repository.getCachedVideoFile(cacheKey)
    videoDownloadJob?.cancel()
    if (existing != null) {
      downloadedCloudVideoFile = existing
      loadingVideoThumbnail = null
      isLoadingRemoteVideo = false
      remoteVideoProgress = null
      return
    }

    downloadedCloudVideoFile = null
    isLoadingRemoteVideo = true
    remoteVideoProgress = 0
    videoDownloadJob = scope.launch {
      try {
        val thumbJob = launch {
          loadingVideoThumbnail = runCatching {
            repository.loadImage(url = item.thumbnailUrl, cacheKey = "thumb_${item.id}")
          }.getOrNull()
        }
        val downloaded = repository.loadVideo(url = videoUrl, cacheKey = cacheKey) { pct ->
          mainHandler.post {
            if (selectedRemoteVideoItem?.id == item.id) {
              remoteVideoProgress = pct
            }
          }
        }
        thumbJob.join()
        if (selectedRemoteVideoItem?.id == item.id) {
          if (downloaded != null) {
            downloadedCloudVideoFile = downloaded
          } else {
            selectedRemoteVideoItem = null
            snackbarHostState.showSnackbar(context.getString(R.string.share_error_bg_video))
          }
        }
      } catch (_: CancellationException) {
        // User selected another item
      } finally {
        if (selectedRemoteVideoItem?.id == item.id) {
          isLoadingRemoteVideo = false
          remoteVideoProgress = null
        }
      }
    }
  }

  fun stopAudioPreview() {
    previewSessionToken++
    previewJob?.cancel()
    previewJob = null
    previewHandler.removeCallbacksAndMessages(null)
    try {
      mediaPlayer?.stop()
    } catch (_: Exception) {
    }
    mediaPlayer?.release()
    mediaPlayer = null
    isPlayingAudioPreview = false
    isLoadingAudioPreview = false
    previewAudioStatusText = null
    previewAudioPercent = null
    activePreviewSlideIndex = 0
    previewPositionMs = 0L
    previewingClosingDua = false
    previewingAppEndCard = false
    activePreviewCues = emptyList()
    previewSlidePlans = emptyList()
    activePreviewHighlightRanges = emptyList()
  }

  @OptIn(UnstableApi::class)
  private suspend fun playPartWithCueTracking(
    partIndex: Int,
    part: AyahVideoExporter.AudioTrackPart,
    cues: List<AyahVideoExporter.AyahAudioCue>,
    partCumulativeOffsetMs: Long,
    sessionToken: Int,
    seekIntoPartMs: Long = 0L
  ) {
    if (previewSessionToken != sessionToken) return
    val extractorsFactory = withContext(Dispatchers.IO) {
      MpegPrecisionAudio.createExtractorsFactory(part.file)
    }
    if (previewSessionToken != sessionToken) return

    val player = ExoPlayer.Builder(context.applicationContext)
      .setAudioAttributes(
        Media3AudioAttributes.Builder()
          .setUsage(Media3C.USAGE_MEDIA)
          .setContentType(Media3C.AUDIO_CONTENT_TYPE_SPEECH)
          .build(),
        false
      )
      .build()
    mediaPlayer?.let { old ->
      runCatching { old.stop() }
      runCatching { old.release() }
    }
    mediaPlayer = player

    var listener: Player.Listener? = null
    try {
      val cuesInPart = cues.withIndex().filter { it.value.partIndex == partIndex }
      if (cuesInPart.size == 1 && activeData.ayahSlides.isNotEmpty()) {
        val cue = cuesInPart[0].value
        val slideIdx = activeData.ayahSlides.indexOfFirst { it.sura == cue.sura && it.ayah == cue.ayah }
          .takeIf { it >= 0 } ?: cuesInPart[0].index
        activePreviewSlideIndex = slideIdx.coerceIn(0, activeData.ayahSlides.lastIndex)
      }

      var completed = false
      val startSeek = (part.startMs + seekIntoPartMs).coerceAtLeast(0L)
      val mediaSource = ProgressiveMediaSource.Factory(
        DefaultDataSource.Factory(context.applicationContext),
        extractorsFactory
      ).createMediaSource(MediaItem.fromUri(Uri.fromFile(part.file)))

      val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_ENDED) {
            completed = true
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          completed = true
        }
      }
      listener = playerListener
      player.addListener(playerListener)
      player.volume = if (isPreviewMuted) 0f else 1f
      player.setMediaSource(mediaSource, startSeek)
      player.prepare()
      player.playWhenReady = true

      val pollDelayMs = if (effectiveHighlightWords || (cuesInPart.size > 1 && activeData.ayahSlides.isNotEmpty())) {
        45L
      } else {
        200L
      }
      while (!completed && mediaPlayer === player && previewSessionToken == sessionToken) {
        val state = player.playbackState
        val posMs = runCatching { player.currentPosition.coerceAtLeast(startSeek) }.getOrDefault(startSeek)
        if (state == Player.STATE_READY && part.endMs != Long.MAX_VALUE && posMs >= part.endMs) {
          break
        }
        val relMs = partCumulativeOffsetMs + maxOf(0L, posMs - part.startMs)
        if (state == Player.STATE_READY) previewPositionMs = relMs
        if (cuesInPart.size > 1 && activeData.ayahSlides.isNotEmpty() && state == Player.STATE_READY) {
          val cueIdx = findCueIndexAt(cues, relMs)
          val cue = cues[cueIdx]
          val slideIdx = activeData.ayahSlides.indexOfFirst { it.sura == cue.sura && it.ayah == cue.ayah }
            .takeIf { it >= 0 } ?: cueIdx
          val clamped = slideIdx.coerceIn(0, activeData.ayahSlides.lastIndex)
          if (activePreviewSlideIndex != clamped) {
            activePreviewSlideIndex = clamped
          }
        }
        val activePlan = if (state == Player.STATE_READY) findExportPlanAt(previewSlidePlans, relMs) else null
        val nextPartCard = activePlan?.takeIf { it.partCount > 1 }?.slideCardData
        if (activePreviewPartCard !== nextPartCard) {
          activePreviewPartCard = nextPartCard
        }
        val nextHighlightRanges = if (effectiveHighlightWords && activePlan != null) {
          activePlan.highlightCharRanges
        } else {
          emptyList()
        }
        if (activePreviewHighlightRanges != nextHighlightRanges) {
          activePreviewHighlightRanges = nextHighlightRanges
        }
        delay(pollDelayMs)
      }
    } finally {
      activePreviewHighlightRanges = emptyList()
      activePreviewPartCard = null
      listener?.let { runCatching { player.removeListener(it) } }
      if (mediaPlayer === player) {
        runCatching { player.stop() }
        runCatching { player.release() }
        mediaPlayer = null
      } else {
        runCatching { player.release() }
      }
    }
  }

  fun startAudioPreview(isAutoPlay: Boolean = false, fromMs: Long = 0L) {
    if (activeData.startSura <= 0 || activeData.startAyah <= 0 || isExporting) return
    // A position picked against the estimated length is rescaled once the real one is known.
    val estimatedTotal = if (knownRecitationMs == null) timelineTotalMs else null
    stopAudioPreview()
    previewPositionMs = fromMs
    val sessionToken = previewSessionToken
    isLoadingAudioPreview = true
    previewAudioPercent = null
    previewAudioStatusText = if (isAutoPlay) null else context.getString(R.string.share_loading_audio)
    activePreviewSlideIndex = 0
    previewJob = scope.launch {
      try {
        val key = segmentKey
        val segment = cachedSegment?.takeIf { it.first == key }?.second ?: try {
          withContext(Dispatchers.IO) {
            AyahVideoExporter(context).resolveAudioForAyah(
              sura = activeData.startSura,
              startAyah = activeData.startAyah,
              endAyah = targetEndAyah,
              qariId = selectedQariId,
              ayahList = ayahListPairs
            ) { p ->
              if (!isAutoPlay && previewSessionToken == sessionToken) {
                previewHandler.post {
                  if (previewSessionToken == sessionToken) {
                    previewAudioStatusText = p.statusText
                    previewAudioPercent = p.percent
                  }
                }
              }
            }
          }
        } finally {
          previewHandler.removeCallbacksAndMessages(null)
          if (previewSessionToken == sessionToken) {
            isLoadingAudioPreview = false
            previewAudioStatusText = null
            previewAudioPercent = null
          }
        }

        isLoadingAudioPreview = false
        if (previewSessionToken != sessionToken) return@launch
        cachedSegment = key to segment
        isAudioCachedForSelectedQari = true
        previewQariName = segment.qariName
        activePreviewCues = segment.ayahCues
        timelineCues = segment.ayahCues
        knownRecitationMs = segment.ayahCues.lastOrNull()?.relativeEndMs?.takeIf { it in 1 until Long.MAX_VALUE }
        previewSlidePlans = withContext(Dispatchers.IO) {
          AyahVideoExporter(context).buildExportSlidePlans(
            resolvedCues = segment.ayahCues,
            cardData = activeData,
            isKannada = isKn,
            syncMultiAyahSlides = syncAyahWithAudio,
            highlightWords = effectiveHighlightWords,
            qariId = selectedQariId,
            splitLongAyahs = isVideoMode && splitLongAyahs,
            partCountFor = ::partCountFor
          )
        }
        timelinePlans = previewSlidePlans
        val startMs = if (estimatedTotal != null && estimatedTotal > 0L) {
          fromMs * timelineTotalMs / estimatedTotal
        } else {
          fromMs
        }.coerceIn(0L, timelineTotalMs)
        previewPositionMs = startMs
        showFrameAt(startMs)
        isPlayingAudioPreview = true
        val parts = segment.parts.ifEmpty {
          listOf(AyahVideoExporter.AudioTrackPart(segment.file, segment.startMs, segment.endMs))
        }
        // Where each part starts on the timeline: after the last ayah of the part before it.
        val partOffsets = LongArray(parts.size)
        var offset = 0L
        for (partIdx in parts.indices) {
          partOffsets[partIdx] = offset
          val lastEnd = segment.ayahCues.lastOrNull { it.partIndex == partIdx }?.relativeEndMs
          if (lastEnd != null && lastEnd != Long.MAX_VALUE) offset = lastEnd
        }
        if (startMs < timelineRecitationMs) {
          val firstPart = partOffsets.indices.lastOrNull { partOffsets[it] <= startMs } ?: 0
          for (partIdx in firstPart until parts.size) {
            if (previewSessionToken != sessionToken) break
            val seekInto = if (partIdx == firstPart) startMs - partOffsets[partIdx] else 0L
            playPartWithCueTracking(
              partIdx,
              parts[partIdx],
              segment.ayahCues,
              partOffsets[partIdx],
              sessionToken,
              seekIntoPartMs = seekInto.coerceAtLeast(0L)
            )
          }
        }
        if (previewSessionToken == sessionToken) {
          playPreviewOutros(sessionToken, fromMs = maxOf(startMs, timelineRecitationMs))
        }
        if (previewSessionToken == sessionToken) {
          stopAudioPreview()
        }
      } catch (_: CancellationException) {
        // Ignore user-initiated cancellation
      } catch (e: Exception) {
        if (previewSessionToken != sessionToken) return@launch
        stopAudioPreview()
        if (isAutoPlay) {
          Timber.d(e, "Skipped auto-play audio preview")
        } else {
          Timber.e(e, "Failed to load audio preview")
          snackbarHostState.showSnackbar(
            context.getString(R.string.share_error_audio_preview_reason, e.message ?: "error")
          )
        }
      }
    }
  }

  /** After the recitation, show the closing du'a and the App End Card for their export durations, as the video ends. */
  private suspend fun playPreviewOutros(sessionToken: Int, fromMs: Long) {
    if (!isVideoMode) return
    val duaMs = timelineDuaMs
    val rec = timelineRecitationMs
    var position = fromMs
    // Holds a frame for [ms], moving the mini-player's bar along with it.
    suspend fun hold(ms: Long) {
      val end = position + ms
      while (position < end && previewSessionToken == sessionToken) {
        delay(50L)
        position = minOf(end, position + 50L)
        previewPositionMs = position
      }
    }
    try {
      if (duaMs > 0L && position < rec + duaMs && previewSessionToken == sessionToken) {
        previewingAppEndCard = false
        previewingClosingDua = true
        hold(rec + duaMs - position)
      }
      if (effectiveAppEndCard && previewSessionToken == sessionToken) {
        previewingClosingDua = false
        previewingAppEndCard = true
        hold(rec + duaMs + AyahVideoExporter.APP_END_CARD_DURATION_MS - position)
      }
    } finally {
      // A stop clears these itself; don't undo a frame chosen right after it.
      if (previewSessionToken == sessionToken) {
        previewingClosingDua = false
        previewingAppEndCard = false
      }
    }
  }

  fun unmutePreviewExplicitly() {
    isPreviewMuted = false
    userUnmutedInSession = true
    SharePreviewPlaybackPolicy.setSharePreviewMuted(context, false)
  }

  fun toggleAudioPreview() {
    if (isPlayingAudioPreview && isPreviewMuted) {
      unmutePreviewExplicitly()
      return
    }
    if (isPlayingAudioPreview || isLoadingAudioPreview) {
      pauseAudioPreview()
      return
    }
    unmutePreviewExplicitly()
    // Resume where it was paused; from the start once it has reached the end.
    val from = previewPositionMs.takeIf { it < timelineTotalMs - 250L } ?: 0L
    startAudioPreview(isAutoPlay = false, fromMs = from)
  }

  fun togglePreviewMute() {
    val nextMuted = !isPreviewMuted
    isPreviewMuted = nextMuted
    userUnmutedInSession = !nextMuted
    SharePreviewPlaybackPolicy.setSharePreviewMuted(context, nextMuted)
    if (!nextMuted && !isPlayingAudioPreview && !isLoadingAudioPreview && isVideoMode && !isExporting) {
      startAudioPreview(isAutoPlay = false, fromMs = previewPositionMs.takeIf { it < timelineTotalMs - 250L } ?: 0L)
    }
  }

  fun openAyahRangeSheet() {
    draftRangeStart = activeData.startAyah.coerceIn(1, surahAyahCount.coerceAtLeast(1))
    draftRangeEnd = targetEndAyah.coerceIn(draftRangeStart, surahAyahCount.coerceAtLeast(1))
    showAyahRangeSheet = true
  }

  fun applyDraftAyahRange(startAyah: Int, endAyah: Int) {
    if (isUpdatingAyahRange || isExporting) return
    val maxAyah = surahAyahCount.coerceAtLeast(1)
    val safeStart = startAyah.coerceIn(1, maxAyah)
    val safeEnd = endAyah.coerceIn(safeStart, maxAyah)
    if (safeStart == activeData.startAyah && safeEnd == targetEndAyah) {
      showAyahRangeSheet = false
      return
    }
    val wasAudioActive = isPlayingAudioPreview || isLoadingAudioPreview
    stopAudioPreview()
    isUpdatingAyahRange = true
    scope.launch {
      try {
        val reloaded = hostDeps.loadAyahRangeCardData(
          context = context,
          sura = activeData.startSura,
          startAyah = safeStart,
          endAyah = safeEnd
        )
        if (reloaded != null) {
          activeData = reloaded
          knownRecitationMs = null
          timelineCues = emptyList()
          timelinePlans = emptyList()
          surahAyahCount = hostDeps.getSurahAyahCount(reloaded.startSura)
          activePreviewSlideIndex = 0
          if (!userToggledSync) {
            syncAyahWithAudio = isVideoMode && reloaded.ayahSlides.size > 1
          }
          if (reloaded.translationText.isBlank() && reloaded.arabicText.isNotBlank()) {
            showTranslation = false
            showArabic = true
          }
          showAyahRangeSheet = false
          if (isVideoMode && !isExporting && wasAudioActive) {
            startAudioPreview(isAutoPlay = false)
          }
        }
      } finally {
        isUpdatingAyahRange = false
      }
    }
  }

  fun selectTab(tab: StudioCustomizationTab) {
    if (selectedTab == tab) return
    selectedTab = tab
    previewingClosingDua = false
    previewingAppEndCard = false
  }

  fun selectWatermarkMode(mode: AyahCardWatermarkMode) {
    if (mode == AyahCardWatermarkMode.MINIMAL_TEXT && minimalCreditViaEndCard) {
      applyWatermarkSelection(mode)
      return
    }
    if (mode == AyahCardWatermarkMode.NONE) {
      if (!milestoneSnapshot.isCleanUnlocked) {
        showLockedWatermarkSnackbar(mode)
      } else {
        showNoBadgeSadaqahDialog = true
      }
      return
    }
    applyWatermarkSelection(mode)
  }

  fun applyWatermarkSelection(mode: AyahCardWatermarkMode) {
    showNoBadgeSadaqahDialog = false
    if (mode == AyahCardWatermarkMode.MINIMAL_TEXT && minimalCreditViaEndCard) {
      videoMinimalCredit = true
      return
    }
    videoMinimalCredit = false
    // No Badge on a video means no promotion at all: the end card goes too (removable by then).
    if (mode == AyahCardWatermarkMode.NONE && isVideoMode && canRemoveAppEndCard) applyAppEndCard(false)
    val accepted = RecitationMilestoneTracker.selectWatermarkMode(context, mode)
    if (!accepted) {
      showLockedWatermarkSnackbar(mode)
    }
  }

  private fun showLockedWatermarkSnackbar(mode: AyahCardWatermarkMode) {
    val targetSeconds = when (mode) {
      AyahCardWatermarkMode.MINIMAL_TEXT -> RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS
      AyahCardWatermarkMode.NONE -> RecitationMilestoneTracker.CLEAN_UNLOCK_POINTS
      AyahCardWatermarkMode.FULL_BADGE -> 0
    }
    val label = RecitationMilestoneTracker.formatDurationCompact(targetSeconds)
    scope.launch {
      snackbarHostState.showSnackbar(
        context.getString(R.string.share_watermark_locked_message, label, mode.displayName(context))
      )
    }
  }

  fun updateClosingDuaMode(mode: ClosingDuaMode) {
    val next = milestoneSnapshot.closingDuaConfig.copy(mode = mode)
    RecitationMilestoneTracker.updateClosingDuaConfig(context, next)
    if (mode == ClosingDuaMode.OFF || !next.isValid) {
      previewingClosingDua = false
    }
  }

  fun updateClosingDuaName(raw: String) {
    val capped = if (raw.length > ClosingDuaConfig.MAX_NAME_LENGTH * 2) {
      raw.substring(0, ClosingDuaConfig.MAX_NAME_LENGTH * 2)
    } else {
      raw
    }
    val next = milestoneSnapshot.closingDuaConfig.copy(deceasedName = capped)
    RecitationMilestoneTracker.updateClosingDuaConfig(context, next)
    if (!next.isValid) {
      previewingClosingDua = false
    }
  }

  fun updateClosingDuaGender(gender: DeceasedGender) {
    val next = milestoneSnapshot.closingDuaConfig.copy(gender = gender)
    RecitationMilestoneTracker.updateClosingDuaConfig(context, next)
  }

  fun updateClosingDuaPreset(preset: ClosingDuaPreset) {
    val next = milestoneSnapshot.closingDuaConfig.copy(preset = preset)
    RecitationMilestoneTracker.updateClosingDuaConfig(context, next)
  }

  fun updateDeceasedDuaTemplate(template: DeceasedDuaTemplate) {
    val next = milestoneSnapshot.closingDuaConfig.copy(deceasedTemplate = template)
    RecitationMilestoneTracker.updateClosingDuaConfig(context, next)
  }

  private fun renderCardBitmap(
    cardData: AyahShareCardData,
    widthPx: Int,
    photoBg: Bitmap?,
    transparentBg: Boolean,
    heightPxOverride: Int? = null,
    highlightCharRanges: List<IntRange> = emptyList()
  ): Bitmap {
    return AyahCardBitmapRenderer.render(
      context = context,
      data = cardData,
      theme = selectedTheme,
      aspectRatio = selectedAspectRatio,
      arabicFont = selectedArabicFont,
      translationFont = selectedTranslationFont,
      textColorScheme = arabicColorScheme,
      customArabicColor = customArabicColorInt,
      translationTextColorScheme = translationColorScheme,
      customTranslationColor = customTranslationColorInt,
      fontSizeScale = fontSizeScale,
      translationSizeScale = translationSizeScale,
      showArabic = showArabic,
      showTranslation = showTranslation,
      showFootnotes = showFootnotes,
      photoBackground = photoBg,
      photoScale = photoScale,
      transparentBackground = transparentBg,
      backgroundTint = backgroundTint,
      cardWidthPx = widthPx,
      cardHeightPxOverride = heightPxOverride,
      highlightCharRanges = highlightCharRanges,
      watermarkMode = effectiveWatermarkMode
    )
  }

  internal fun buildShareCaptionText(): String? = when (captionMode) {
    AyahShareCaptionMode.IMAGE_ONLY -> null
    AyahShareCaptionMode.LINK_ONLY -> AyahCardBitmapRenderer.SHARE_URL
    AyahShareCaptionMode.FULL_TEXT -> AyahCardBitmapRenderer.buildFullCaptionText(
      data = activeData,
      showArabic = showArabic,
      showTranslation = showTranslation,
      showFootnotes = showFootnotes
    )
  }

  private fun validateClosingDuaForVideoExport(): Boolean {
    if (!isVideoMode) return true
    val dua = milestoneSnapshot.closingDuaConfig
    if (dua.mode == ClosingDuaMode.CUSTOM_DECEASED && !dua.isValid) {
      selectedTab = StudioCustomizationTab.ATTRIBUTION
      scope.launch {
        snackbarHostState.showSnackbar(context.getString(R.string.share_dua_name_required))
      }
      return false
    }
    return true
  }

  private fun enqueueStudioVideoExport(action: VideoExportAction, captionText: String?) {
    if (isExporting) return
    if (!validateClosingDuaForVideoExport()) return
    stopAudioPreview()
    notifPermissionLauncher?.let { launcher ->
      requestPostNotificationsIfNeeded(
        context = context,
        forceAsk = false,
        alreadyPrompted = promptedExportNotifPermission,
        markPrompted = { promptedExportNotifPermission = true },
        launcher = launcher
      )
    }
    val jobId = UUID.randomUUID().toString()
    val snapshotPhoto = activePhotoBitmap?.takeIf { !it.isRecycled }
    val bgMode = backgroundMode
    val remotePhoto = selectedRemotePhotoItem
    val remoteVideo = selectedRemoteVideoItem
    val shouldHighlightWords = highlightWordWithAudio && hostDeps.supportsWordHighlight(selectedQariId)
    val shouldSyncSlides = syncAyahWithAudio && activeData.ayahSlides.size > 1
    val watermarkMode = effectiveWatermarkMode
    val closingDua = milestoneSnapshot.closingDuaConfig
    val withAppEndCard = effectiveAppEndCard
    scope.launch {
      val stagedPath = if (bgMode == 1 || (bgMode == 2 && remoteVideo?.videoUrl.isNullOrBlank())) {
        withContext(Dispatchers.IO) {
          VideoExportCoordinator.stagePhotoBitmap(context, jobId, snapshotPhoto)
        }
      } else {
        null
      }
      val request = VideoExportRequest(
        jobId = jobId,
        sourceTag = "studio",
        action = action,
        cardData = activeData,
        isKannada = isKn,
        qariId = selectedQariId,
        qariName = selectedQariName.orEmpty(),
        theme = selectedTheme,
        aspectRatio = selectedAspectRatio,
        arabicFont = selectedArabicFont,
        translationFont = selectedTranslationFont,
        textColorScheme = arabicColorScheme,
        customArabicColor = customArabicColorInt,
        translationTextColorScheme = translationColorScheme,
        customTranslationColor = customTranslationColorInt,
        fontSizeScale = fontSizeScale,
        translationSizeScale = translationSizeScale,
        photoScale = photoScale,
        backgroundTint = backgroundTint,
        showArabic = showArabic,
        showTranslation = showTranslation,
        showFootnotes = showFootnotes,
        syncMultiAyahSlides = shouldSyncSlides,
        highlightWords = shouldHighlightWords,
        splitLongAyahs = splitLongAyahs,
        requestedQuality = selectedVideoQuality,
        backgroundVideoUrl = if (bgMode == 2) remoteVideo?.videoUrl else null,
        backgroundVideoCacheKey = if (bgMode == 2) remoteVideo?.let { "vid_${it.id}" } else null,
        backgroundPhotoUrl = if (bgMode == 1) remotePhoto?.imageUrl else null,
        backgroundPhotoCacheKey = if (bgMode == 1) remotePhoto?.let { "full_${it.id}" } else null,
        stagedPhotoPath = stagedPath,
        shareCaptionText = captionText,
        watermarkMode = watermarkMode,
        closingDuaConfig = closingDua,
        includeAppEndCard = withAppEndCard
      )
      activeStudioJobId = jobId
      VideoExportCoordinator.enqueue(context, request)
    }
  }

  fun shareCard() {
    if (isExporting) return
    val captionText = buildShareCaptionText()
    if (isVideoMode && activeData.startSura > 0 && activeData.startAyah > 0) {
      enqueueStudioVideoExport(VideoExportAction.SHARE_AND_ARCHIVE, captionText)
      return
    }
    stopAudioPreview()
    isExportingImage = true
    imageExportActionIsSave = false
    imageExportStatusText = context.getString(R.string.share_preparing)
    imageExportProgressPercent = null
    scope.launch {
      try {
        val highRes = withContext(Dispatchers.Default) {
          renderCardBitmap(
            cardData = activeData,
            widthPx = imageExportWidthPx,
            photoBg = activePhotoBitmap?.takeIf { !it.isRecycled },
            transparentBg = false
          )
        }
        val file = try {
          withContext(Dispatchers.IO) {
            AyahCardBitmapRenderer.savePngToShareCache(
              context = context,
              bitmap = highRes,
              startSura = activeData.startSura,
              startAyah = activeData.startAyah,
              endSura = activeData.endSura,
              endAyah = activeData.endAyah
            )
          }
        } finally {
          highRes.recycle()
        }
        val shareUri = FileProvider.getUriForFile(
          context,
          ShareStudioHostProvider.resolve(context).fileProviderAuthority,
          file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
          type = "image/png"
          putExtra(Intent.EXTRA_STREAM, shareUri)
          if (!captionText.isNullOrBlank()) {
            putExtra(Intent.EXTRA_TEXT, captionText)
          }
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
          Intent.createChooser(sendIntent, context.getString(R.string.share_card_title))
        )
      } catch (e: Throwable) {
        if (e is CancellationException) throw e
        Timber.e(e, "Failed to share card")
        val reason = e.message?.takeIf { it.isNotBlank() } ?: "error"
        snackbarHostState.showSnackbar(context.getString(R.string.share_error_share_reason, reason))
      } finally {
        mainHandler.removeCallbacksAndMessages(null)
        isExportingImage = false
        imageExportActionIsSave = false
        imageExportStatusText = null
        imageExportProgressPercent = null
      }
    }
  }

  fun performSaveToPhotos() {
    if (isExporting) return
    if (isVideoMode && activeData.startSura > 0 && activeData.startAyah > 0) {
      enqueueStudioVideoExport(VideoExportAction.SAVE_TO_PHOTOS_AND_ARCHIVE, null)
      return
    }
    stopAudioPreview()
    isExportingImage = true
    imageExportActionIsSave = true
    imageExportStatusText = context.getString(R.string.share_preparing)
    imageExportProgressPercent = null
    scope.launch {
      try {
        val highRes = withContext(Dispatchers.Default) {
          renderCardBitmap(
            cardData = activeData,
            widthPx = imageExportWidthPx,
            photoBg = activePhotoBitmap?.takeIf { !it.isRecycled },
            transparentBg = false
          )
        }
        val saved = try {
          withContext(Dispatchers.IO) {
            ShareMediaStoreHelper.saveBitmapToGallery(context, highRes, activeData)
          }
        } finally {
          highRes.recycle()
        }
        snackbarHostState.showSnackbar(
          context.getString(if (saved) R.string.share_saved_photos else R.string.share_error_save)
        )
      } catch (e: Throwable) {
        if (e is CancellationException) throw e
        Timber.e(e, "Failed to save card")
        val reason = e.message?.takeIf { it.isNotBlank() } ?: "error"
        snackbarHostState.showSnackbar(context.getString(R.string.share_error_save_reason, reason))
      } finally {
        mainHandler.removeCallbacksAndMessages(null)
        isExportingImage = false
        imageExportActionIsSave = false
        imageExportStatusText = null
        imageExportProgressPercent = null
      }
    }
  }

  fun saveToPhotos() {
    if (isExporting) return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      val permission = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
      if (ContextCompat.checkSelfPermission(context, permission) !=
        PackageManager.PERMISSION_GRANTED
      ) {
        storagePermissionLauncher?.launch(permission)
        return
      }
    }
    performSaveToPhotos()
  }

  fun moveActiveExportToBackground() {
    val job = activeVideoJob ?: return
    notifPermissionLauncher?.let { launcher ->
      requestPostNotificationsIfNeeded(
        context = context,
        forceAsk = true,
        alreadyPrompted = promptedExportNotifPermission,
        markPrompted = { promptedExportNotifPermission = true },
        launcher = launcher
      )
    }
    VideoExportCoordinator.moveToBackground(job.jobId)
    activeStudioJobId = null
    scope.launch {
      snackbarHostState.showSnackbar(context.getString(R.string.share_export_bg_started))
    }
  }

  fun cancelActiveExport() {
    val job = activeVideoJob ?: return
    VideoExportCoordinator.cancelJob(job.jobId)
  }

  fun handleCloseTapped() {
    activeVideoJob?.let { VideoExportCoordinator.moveToBackground(it.jobId) }
    onClose()
  }

  fun handleNoisyAudio() {
    if (mediaPlayer != null && !isPreviewMuted) {
      isPreviewMuted = true
      runCatching { mediaPlayer?.volume = 0f }
    }
  }

  fun dispose() {
    photoDownloadJob?.cancel()
    videoDownloadJob?.cancel()
    stopAudioPreview()
    mainHandler.removeCallbacksAndMessages(null)
    previewHandler.removeCallbacksAndMessages(null)
    notifPermissionLauncher = null
    storagePermissionLauncher = null
  }
}
