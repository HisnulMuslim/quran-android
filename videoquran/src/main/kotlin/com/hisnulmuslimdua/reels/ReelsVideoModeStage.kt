package com.hisnulmuslimdua.reels

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.quran.mobile.feature.sharestudio.LoopingBackgroundVideoView
import com.quran.mobile.feature.sharestudio.RemoteAyahBackgroundItem
import com.quran.mobile.feature.sharestudio.RemoteBackgroundRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class VideoStageTypography(
  val arabicSp: Int,
  val arabicLineHeightFactor: Float,
  val arabicLineHeightSp: Float,
  val translationSp: Int,
  val translationLineHeightSp: Float
)

internal fun resolveDoubleTapVideoArabicSize(
  currentSp: Int,
  savedZoomSp: Int?
): Pair<Int, Int?> {
  val defaultSp = ReelsPreferences.DEFAULT_VIDEO_ARABIC_TEXT_SIZE
  val clampedCurrent = currentSp.coerceIn(
    ReelsPreferences.MIN_VIDEO_ARABIC_TEXT_SIZE,
    ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE
  )
  return when {
    clampedCurrent > defaultSp -> defaultSp to clampedCurrent
    clampedCurrent < defaultSp -> defaultSp to null
    else -> {
      val restoreTarget = (savedZoomSp?.takeIf { it > defaultSp } ?: 44).coerceIn(
        defaultSp + 2,
        ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE
      )
      restoreTarget to null
    }
  }
}

internal fun resolveVideoStageTypography(
  baseArabicSp: Int,
  baseTranslationSp: Int,
  arabicLength: Int,
  cleanTranslationLength: Int,
  showTranslation: Boolean
): VideoStageTypography {
  val clampedArabic = baseArabicSp.coerceIn(
    ReelsPreferences.MIN_VIDEO_ARABIC_TEXT_SIZE,
    ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE
  )
  val responsiveArabicSp = if (clampedArabic > 40) {
    when {
      arabicLength > 520 -> (clampedArabic - 6).coerceAtLeast(24)
      arabicLength > 260 -> (clampedArabic - 3).coerceAtLeast(24)
      else -> clampedArabic
    }
  } else {
    when {
      arabicLength > 520 -> (clampedArabic - 4).coerceAtLeast(16)
      arabicLength > 260 -> (clampedArabic - 2).coerceAtLeast(18)
      arabicLength < 70 && !showTranslation -> (clampedArabic + 4).coerceAtMost(42)
      else -> clampedArabic
    }
  }
  val arabicLineHeightFactor = if (responsiveArabicSp <= 36) {
    1.85f
  } else {
    val t = ((responsiveArabicSp - 36f) /
      (ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE - 36f)).coerceIn(0f, 1f)
    1.85f - (t * 0.22f)
  }
  val clampedTrans = baseTranslationSp.coerceIn(
    ReelsPreferences.MIN_VIDEO_TRANSLATION_TEXT_SIZE,
    ReelsPreferences.MAX_VIDEO_TRANSLATION_TEXT_SIZE
  )
  val responsiveTransSp = if (cleanTranslationLength > 500) {
    (clampedTrans - 2).coerceAtLeast(11)
  } else {
    clampedTrans
  }
  return VideoStageTypography(
    arabicSp = responsiveArabicSp,
    arabicLineHeightFactor = arabicLineHeightFactor,
    arabicLineHeightSp = responsiveArabicSp * arabicLineHeightFactor,
    translationSp = responsiveTransSp,
    translationLineHeightSp = responsiveTransSp * 1.48f
  )
}

private data class VideoAyahSlotKey(
  val surahNumber: Int,
  val ayahNumber: Int
) : Comparable<VideoAyahSlotKey> {
  override fun compareTo(other: VideoAyahSlotKey): Int {
    return if (surahNumber != other.surahNumber) {
      surahNumber.compareTo(other.surahNumber)
    } else {
      ayahNumber.compareTo(other.ayahNumber)
    }
  }
}

private data class CachedVideoAyahRender(
  val arabicText: String,
  val highlightResult: WordHighlightedArabicTextResult,
  val cleanTranslation: String
)

data class WordHighlightedArabicTextResult(
  val annotatedText: AnnotatedString,
  val activeCharIndex: Int?,
  val glyphRanges: List<IntRange>
)

/**
 * Builds an [AnnotatedString] for [arabicText] + Arabic-Indic ayah ornament, coloring the active
 * recited word in warm gold without altering `fontWeight`/`fontSize` so Arabic glyph shaping and
 * line wrapping remain rock-solid without flicker.
 */
fun buildWordHighlightedArabicText(
  arabicText: String,
  sura: Int,
  ayah: Int,
  wordCharRanges: Map<Int, List<IntRange>>,
  activeWord: Int?,
  hasWordTimings: Boolean,
  spokenColor: Color = Color(0xFFFDFBF7),
  upcomingColor: Color = Color(0xFFFDFBF7),
  fallbackAyahColor: Color = Color(0xFFFDFBF7),
  activeHighlightColor: Color = Color(0xFFFFC107),
  activeBackgroundColor: Color = Color.Transparent,
  ayahNumberColor: Color = Color(0xFFD9BE78)
): WordHighlightedArabicTextResult {
  val glyphRanges = ReelsWordTimingEngine.tokenizeUthmaniGlyphWords(sura, ayah, arabicText)
  val showWordSync = hasWordTimings && activeWord != null && wordCharRanges.isNotEmpty()
  val activeRanges = if (showWordSync) {
    wordCharRanges[activeWord].orEmpty()
  } else {
    emptyList()
  }

  val annotated = buildAnnotatedString {
    if (arabicText.isNotEmpty()) {
      withStyle(
        SpanStyle(
          color = if (showWordSync) upcomingColor else fallbackAyahColor
        )
      ) {
        append(arabicText)
      }

      if (activeWord != null && hasWordTimings && wordCharRanges.isNotEmpty()) {
        val textLen = arabicText.length
        for ((wordNum, ranges) in wordCharRanges) {
          val spanStyle = when {
            wordNum == activeWord -> if (activeBackgroundColor != Color.Transparent) {
              SpanStyle(
                color = activeHighlightColor,
                background = activeBackgroundColor
              )
            } else {
              SpanStyle(color = activeHighlightColor)
            }
            wordNum < activeWord && spokenColor != upcomingColor -> SpanStyle(color = spokenColor)
            else -> null
          } ?: continue

          for (range in ranges) {
            val start = range.first.coerceIn(0, textLen)
            val endExclusive = (range.last + 1).coerceIn(start, textLen)
            if (start < endExclusive) {
              addStyle(spanStyle, start, endExclusive)
            }
          }
        }
      }

      withStyle(SpanStyle(color = ayahNumberColor)) {
        append("\u00A0")
        append(ReelsQuranRepository.toArabicIndicDigits(ayah))
      }
    }
  }

  val activeCharIndex = activeRanges.firstOrNull()?.first?.coerceIn(0, maxOf(0, arabicText.length - 1))
  return WordHighlightedArabicTextResult(
    annotatedText = annotated,
    activeCharIndex = activeCharIndex,
    glyphRanges = glyphRanges
  )
}

@Composable
fun ReelsVideoModeStage(
  surah: ReelsSurahInfo,
  prevSurah: ReelsSurahInfo?,
  nextSurah: ReelsSurahInfo?,
  displayAyah: Int,
  arabicText: String,
  translationText: String,
  hasTranslationPack: Boolean,
  activeTranslationLabel: String,
  playbackState: ReelsPlaybackUiState,
  activeQariName: String,
  qariSupportsWordSync: Boolean,
  wordHighlightEnabled: Boolean = true,
  arabicFont: FontFamily,
  arabicTextSizeSp: Int,
  translationTextSizeSp: Int,
  showTranslation: Boolean,
  onAdjustTextSizeDelta: (Int) -> Unit,
  onSetArabicTextSizeSp: (Int) -> Unit = {},
  onToggleShowTranslation: () -> Unit,
  onOpenTranslations: () -> Unit,
  onOpenSurahPicker: () -> Unit,
  onOpenReciterPicker: () -> Unit,
  onPrevious: () -> Unit,
  onTogglePauseResume: () -> Unit,
  onNext: () -> Unit,
  onCycleRepeat: () -> Unit,
  onCycleSleepTimer: () -> Unit,
  onExportClip: () -> Unit,
  onExit: () -> Unit
) {
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  var isFullscreen by remember { mutableStateOf(false) }

  var isLifecycleResumed by remember { mutableStateOf(true) }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
        Lifecycle.Event.ON_PAUSE -> isLifecycleResumed = false
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val isPlaying = playbackState.phase == ReelsPlaybackPhase.PLAYING
  val window = (context as? Activity)?.window
  DisposableEffect(window, isPlaying, isLifecycleResumed) {
    if (isPlaying && isLifecycleResumed) {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  DisposableEffect(window, view, isFullscreen, isLifecycleResumed) {
    val controller = window?.let { WindowCompat.getInsetsController(it, view) }
    if (controller != null && isFullscreen && isLifecycleResumed) {
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else if (controller != null) {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
    onDispose {
      window?.let { WindowCompat.getInsetsController(it, view) }
        ?.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  // Load word_alignment.db mapping once per surah on Dispatchers.IO.
  var surahAlignmentMap by remember(surah.number) {
    mutableStateOf<Map<Int, Map<Int, List<Int>>>>(emptyMap())
  }
  LaunchedEffect(surah.number) {
    surahAlignmentMap = withContext(Dispatchers.IO) {
      ReelsWordTimingEngine.loadSurahWordAlignment(context, surah.number)
    }
  }

  val ayahWordCharRanges = remember(surah.number, displayAyah, arabicText, surahAlignmentMap) {
    val alignmentForAyah = surahAlignmentMap[displayAyah].orEmpty()
    ReelsWordTimingEngine.buildAudioWordCharRanges(
      sura = surah.number,
      ayah = displayAyah,
      arabicText = arabicText,
      alignmentMap = alignmentForAyah
    )
  }

  // Backdrop state using :feature:sharestudio RemoteBackgroundRepository + LoopingBackgroundVideoView
  val bgRepository = remember(context) { RemoteBackgroundRepository(context) }
  var bgCatalog by remember { mutableStateOf<List<RemoteAyahBackgroundItem>>(emptyList()) }
  var selectedBgId by remember { mutableStateOf(ReelsPreferences.getVideoModeBackgroundId(context)) }
  var useStillImageMotion by remember {
    mutableStateOf(ReelsPreferences.isVideoModeImageMotionEnabled(context))
  }
  var showBackdropSheet by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    val cached = withContext(Dispatchers.IO) { bgRepository.cachedCatalogItems() }
    if (cached.isNotEmpty()) {
      bgCatalog = cached
    }
    val fresh = withContext(Dispatchers.IO) {
      runCatching { bgRepository.fetchCatalog() }.getOrNull()
    }
    if (!fresh.isNullOrEmpty()) {
      bgCatalog = fresh
    }
  }

  val resolvedBgItem = remember(bgCatalog, selectedBgId) {
    when (selectedBgId) {
      ReelsPreferences.VIDEO_MODE_BG_GRADIENT_ONLY -> null
      null -> {
        bgCatalog.firstOrNull {
          it.isVideo && bgRepository.getCachedVideoFile("vid_${it.id}") != null
        } ?: bgCatalog.firstOrNull { it.isVideo } ?: bgCatalog.firstOrNull()
      }
      else -> bgCatalog.firstOrNull { it.id == selectedBgId }
    }
  }

  val posterCacheKey = remember(resolvedBgItem?.id, resolvedBgItem?.imageUrl) {
    resolvedBgItem?.let { item ->
      if (item.imageUrl.isNotBlank()) "full_${item.id}" else "thumb_${item.id}"
    }
  }
  var backgroundBitmap by remember(resolvedBgItem?.id) {
    mutableStateOf(posterCacheKey?.let { bgRepository.getCachedBitmap(it) })
  }
  var backgroundVideoFile by remember(resolvedBgItem?.id) {
    mutableStateOf(
      resolvedBgItem?.takeIf { it.isVideo }?.let { bgRepository.getCachedVideoFile("vid_${it.id}") }
    )
  }
  var isLoadingVideoBackdrop by remember(resolvedBgItem?.id) { mutableStateOf(false) }

  LaunchedEffect(resolvedBgItem?.id) {
    val item = resolvedBgItem
    if (item == null) {
      backgroundBitmap = null
      backgroundVideoFile = null
      isLoadingVideoBackdrop = false
      return@LaunchedEffect
    }
    val thumbOrImgUrl = item.imageUrl.ifBlank { item.thumbnailUrl }
    if (thumbOrImgUrl.isNotBlank() && backgroundBitmap == null) {
      backgroundBitmap = bgRepository.loadImage(
        url = thumbOrImgUrl,
        cacheKey = if (item.imageUrl.isNotBlank()) "full_${item.id}" else "thumb_${item.id}"
      )
    }
    val videoUrl = item.videoUrl
    if (!videoUrl.isNullOrBlank()) {
      val cachedVid = bgRepository.getCachedVideoFile("vid_${item.id}")
      if (cachedVid != null) {
        backgroundVideoFile = cachedVid
        isLoadingVideoBackdrop = false
      } else {
        isLoadingVideoBackdrop = true
        delay(120L)
        backgroundVideoFile = bgRepository.loadVideo(url = videoUrl, cacheKey = "vid_${item.id}")
        isLoadingVideoBackdrop = false
      }
    } else {
      backgroundVideoFile = null
      isLoadingVideoBackdrop = false
    }
  }

  val gradient = remember(surah.number) {
    ForYouReelsCatalog.gradients[(surah.number - 1) % ForYouReelsCatalog.gradients.size]
  }

  val isActiveAyahPlaying =
    playbackState.activeSura == surah.number &&
      playbackState.activeAyah == displayAyah &&
      playbackState.phase == ReelsPlaybackPhase.PLAYING

  val activeWordForDisplay = playbackState.activeWord?.takeIf { isActiveAyahPlaying && wordHighlightEnabled }
  val hasWordTimingsNow = wordHighlightEnabled && playbackState.hasWordTimings && isActiveAyahPlaying

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(gradient.bottom)
  ) {
    // 1. Calm ambient backdrop (Gradient -> Image poster -> Looping ambient video)
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(listOf(gradient.top, gradient.middle, gradient.bottom)))
    )

    val bmp = backgroundBitmap
    val activeVideo = backgroundVideoFile
    if (bmp != null && !bmp.isRecycled) {
      val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
      val animateStillImage = activeVideo == null && useStillImageMotion && isPlaying && isLifecycleResumed
      val stillScale = if (animateStillImage) {
        val infiniteTransition = rememberInfiniteTransition(label = "still_backdrop_breathe")
        val animated by infiniteTransition.animateFloat(
          initialValue = 1.0f,
          targetValue = 1.08f,
          animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 20_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
          ),
          label = "still_backdrop_scale"
        )
        animated
      } else {
        1.0f
      }
      Image(
        bitmap = imageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .graphicsLayer {
            scaleX = stillScale
            scaleY = stillScale
          }
      )
    }

    if (selectedBgId != ReelsPreferences.VIDEO_MODE_BG_GRADIENT_ONLY && activeVideo != null) {
      LoopingBackgroundVideoView(
        videoFile = activeVideo,
        zoom = 1.0f,
        modifier = Modifier.fillMaxSize(),
        isPaused = !isPlaying || !isLifecycleResumed
      )
    }

    // 2. Soft editorial scrim + feathered radial center vignette
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawRect(
        brush = Brush.verticalGradient(
          0f to Color.Black.copy(alpha = 0.64f),
          0.28f to Color.Black.copy(alpha = 0.34f),
          0.66f to Color.Black.copy(alpha = 0.44f),
          1f to Color.Black.copy(alpha = 0.84f)
        )
      )
      drawRect(
        brush = Brush.radialGradient(
          0f to Color.Black.copy(alpha = 0.28f),
          0.55f to Color.Black.copy(alpha = 0.14f),
          1f to Color.Transparent,
          center = Offset(size.width * 0.5f, size.height * 0.46f),
          radius = maxOf(size.width, size.height) * 0.48f
        )
      )
    }

    // 3. Foreground HUD & Synchronized Verse Canvas
    val latestArabicTextSizeSp by rememberUpdatedState(arabicTextSizeSp)
    val latestOnSetArabicTextSizeSp by rememberUpdatedState(onSetArabicTextSizeSp)
    var savedZoomSpBeforeDefault by remember { mutableStateOf<Int?>(null) }
    var isPinchingNow by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize()) {
      // Center stage stays fixed behind overlaid bars so toggling fullscreen never jumps the verse vertically
      Box(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(Unit) {
            awaitEachGesture {
              awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
              var pinchActive = false
              var didPinchInGesture = false
              var pinchStartSp = latestArabicTextSizeSp
              var lastDispatchedSp = pinchStartSp
              var accumulatedScale = 1f
              while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount == 0) {
                  isPinchingNow = false
                  if (didPinchInGesture) {
                    event.changes.forEach { it.consume() }
                  }
                  break
                }
                if (pressedCount >= 2) {
                  if (!pinchActive) {
                    pinchActive = true
                    isPinchingNow = true
                    didPinchInGesture = true
                    pinchStartSp = latestArabicTextSizeSp
                    lastDispatchedSp = pinchStartSp
                    accumulatedScale = 1f
                  }
                  val zoomChange = event.calculateZoom()
                  if (zoomChange != 1f) {
                    accumulatedScale = (accumulatedScale * zoomChange).coerceIn(0.35f, 3.6f)
                    val targetSp = (pinchStartSp * accumulatedScale).roundToInt().coerceIn(
                      ReelsPreferences.MIN_VIDEO_ARABIC_TEXT_SIZE,
                      ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE
                    )
                    if (targetSp != lastDispatchedSp) {
                      lastDispatchedSp = targetSp
                      savedZoomSpBeforeDefault = null
                      latestOnSetArabicTextSizeSp(targetSp)
                    }
                  }
                  event.changes.forEach { it.consume() }
                } else {
                  pinchActive = false
                  isPinchingNow = false
                  if (didPinchInGesture) {
                    event.changes.forEach { it.consume() }
                  }
                }
              }
            }
          }
          .pointerInput(Unit) {
            detectTapGestures(
              onTap = { isFullscreen = !isFullscreen },
              onDoubleTap = {
                val (nextSp, nextSavedZoom) = resolveDoubleTapVideoArabicSize(
                  currentSp = latestArabicTextSizeSp,
                  savedZoomSp = savedZoomSpBeforeDefault
                )
                savedZoomSpBeforeDefault = nextSavedZoom
                latestOnSetArabicTextSizeSp(nextSp)
              }
            )
          }
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(top = 68.dp, bottom = 148.dp, start = 24.dp, end = 24.dp),
        contentAlignment = Alignment.Center
      ) {
        val currentSlotKey = VideoAyahSlotKey(surah.number, displayAyah)
        val highlightResult = remember(
          arabicText,
          surah.number,
          displayAyah,
          ayahWordCharRanges,
          activeWordForDisplay,
          hasWordTimingsNow
        ) {
          buildWordHighlightedArabicText(
            arabicText = arabicText,
            sura = surah.number,
            ayah = displayAyah,
            wordCharRanges = ayahWordCharRanges,
            activeWord = activeWordForDisplay,
            hasWordTimings = hasWordTimingsNow
          )
        }
        val cleanTransNow = remember(showTranslation, translationText) {
          if (showTranslation && translationText.isNotBlank()) {
            ReelsQuranRepository.stripInlineFootnoteMarkers(translationText)
          } else {
            ""
          }
        }
        val cachedRenders = remember { mutableStateMapOf<VideoAyahSlotKey, CachedVideoAyahRender>() }
        cachedRenders[currentSlotKey] = CachedVideoAyahRender(
          arabicText = arabicText,
          highlightResult = highlightResult,
          cleanTranslation = cleanTransNow
        )
        if (cachedRenders.size > 4) {
          cachedRenders.keys
            .filter { it != currentSlotKey }
            .dropLast(1)
            .forEach { cachedRenders.remove(it) }
        }

        AnimatedContent(
          targetState = currentSlotKey,
          contentAlignment = Alignment.Center,
          transitionSpec = {
            val isForward = targetState >= initialState
            val enter = fadeIn(
              animationSpec = tween(durationMillis = 320, delayMillis = 45, easing = FastOutSlowInEasing)
            ) + slideInVertically(
              animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
              initialOffsetY = { fullHeight ->
                val step = (fullHeight / 14).coerceIn(18, 48)
                if (isForward) step else -step
              }
            )
            val exit = fadeOut(
              animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + slideOutVertically(
              animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
              targetOffsetY = { fullHeight ->
                val step = (fullHeight / 16).coerceIn(16, 42)
                if (isForward) -step else step
              }
            )
            (enter togetherWith exit).using(
              SizeTransform(clip = false) { _, _ ->
                tween(durationMillis = 340, easing = FastOutSlowInEasing)
              }
            )
          },
          label = "video_mode_ayah_transition"
        ) { slotKey ->
          val slotRender = cachedRenders[slotKey] ?: CachedVideoAyahRender(
            arabicText = if (slotKey == currentSlotKey) arabicText else "",
            highlightResult = if (slotKey == currentSlotKey) {
              highlightResult
            } else {
              WordHighlightedArabicTextResult(AnnotatedString(""), null, emptyList())
            },
            cleanTranslation = if (slotKey == currentSlotKey) cleanTransNow else ""
          )
          val slideScrollState = rememberScrollState()
          var slideTextLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

          LaunchedEffect(
            if (slotKey == currentSlotKey) slotRender.highlightResult.activeCharIndex else null,
            slideTextLayout
          ) {
            if (slotKey != currentSlotKey) return@LaunchedEffect
            val layout = slideTextLayout ?: return@LaunchedEffect
            val charIdx = slotRender.highlightResult.activeCharIndex ?: return@LaunchedEffect
            if (slideScrollState.maxValue <= 0) return@LaunchedEffect
            val safeIdx = charIdx.coerceIn(0, maxOf(0, layout.layoutInput.text.length - 1))
            val box = layout.getBoundingBox(safeIdx)
            val viewportHeight = layout.size.height.coerceAtLeast(1)
            // Keep the recited word comfortably near the upper-middle of the scrollable container.
            val desiredScroll = (box.top.toInt() - (viewportHeight / 4))
              .coerceIn(0, slideScrollState.maxValue)
            if (kotlin.math.abs(slideScrollState.value - desiredScroll) > 36) {
              slideScrollState.animateScrollTo(desiredScroll, animationSpec = tween(220))
            }
          }

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(slideScrollState)
              .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            if (slotKey.ayahNumber == 1 && slotKey.surahNumber != 1 && slotKey.surahNumber != 9) {
              val isBasmallahOpening =
                slotKey == currentSlotKey &&
                  wordHighlightEnabled &&
                  isActiveAyahPlaying &&
                  playbackState.hasWordTimings &&
                  activeWordForDisplay == null
              Text(
                text = stringResource(R.string.reels_video_mode_bismillah),
                color = if (isBasmallahOpening) Color(0xFFFFE082) else Color(0xFFEBD08A),
                fontFamily = arabicFont,
                fontSize = 21.sp,
                lineHeight = 36.sp,
                textAlign = TextAlign.Center,
                style = TextStyle(
                  textDirection = TextDirection.Rtl,
                  shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.7f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 6f
                  )
                ),
                modifier = Modifier.padding(bottom = 14.dp)
              )
            }

            val stageTypography = resolveVideoStageTypography(
              baseArabicSp = arabicTextSizeSp,
              baseTranslationSp = translationTextSizeSp,
              arabicLength = slotRender.arabicText.length,
              cleanTranslationLength = slotRender.cleanTranslation.length,
              showTranslation = showTranslation
            )

            if (slotRender.arabicText.isBlank()) {
              CircularProgressIndicator(
                color = Color(0xFFEBD08A),
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.dp
              )
            } else {
              val animatedArabicSp by animateFloatAsState(
                targetValue = stageTypography.arabicSp.toFloat(),
                animationSpec = if (isPinchingNow) {
                  snap()
                } else {
                  tween(durationMillis = 200, easing = FastOutSlowInEasing)
                },
                label = "video_arabic_zoom_sp"
              )
              Text(
                text = slotRender.highlightResult.annotatedText,
                fontFamily = arabicFont,
                fontSize = animatedArabicSp.sp,
                lineHeight = (animatedArabicSp * stageTypography.arabicLineHeightFactor).sp,
                textAlign = TextAlign.Center,
                onTextLayout = { slideTextLayout = it },
                style = TextStyle(
                  textDirection = TextDirection.Rtl,
                  shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.72f),
                    offset = Offset(0f, 2f),
                    blurRadius = 8f
                  )
                ),
                modifier = Modifier.fillMaxWidth()
              )
            }

            if (showTranslation && slotRender.cleanTranslation.isNotBlank()) {
              Spacer(modifier = Modifier.height(16.dp))
              Text(
                text = slotRender.cleanTranslation,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = stageTypography.translationSp.sp,
                lineHeight = stageTypography.translationLineHeightSp.sp,
                textAlign = TextAlign.Center,
                style = TextStyle(
                  shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.75f),
                    offset = Offset(0f, 1f),
                    blurRadius = 6f
                  )
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 6.dp)
              )
            }
          }
        }
      }

      AnimatedVisibility(
        visible = !isFullscreen,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { -it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { -it / 2 },
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
      ) {
        VideoModeTopBar(
          surah = surah,
          displayAyah = displayAyah,
          hasTranslationPack = hasTranslationPack,
          showTranslation = showTranslation,
          isLoadingBackdrop = isLoadingVideoBackdrop,
          onExit = onExit,
          onOpenSurahPicker = onOpenSurahPicker,
          onToggleShowTranslation = onToggleShowTranslation,
          onToggleFullscreen = { isFullscreen = true },
          onExportClip = onExportClip
        )
      }

      AnimatedVisibility(
        visible = !isFullscreen,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { it / 2 },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
      ) {
        VideoModeTransportDock(
          surah = surah,
          prevSurah = prevSurah,
          nextSurah = nextSurah,
          displayAyah = displayAyah,
          playbackState = playbackState,
          activeQariName = activeQariName,
          qariSupportsWordSync = qariSupportsWordSync,
          wordHighlightEnabled = wordHighlightEnabled,
          activeTranslationLabel = activeTranslationLabel,
          hasTranslationPack = hasTranslationPack,
          arabicTextSizeSp = arabicTextSizeSp,
          onOpenTranslations = onOpenTranslations,
          onOpenBackdropPicker = { showBackdropSheet = true },
          onAdjustTextSizeDelta = onAdjustTextSizeDelta,
          onOpenReciterPicker = onOpenReciterPicker,
          onPrevious = onPrevious,
          onTogglePauseResume = onTogglePauseResume,
          onNext = onNext,
          onCycleRepeat = onCycleRepeat,
          onCycleSleepTimer = onCycleSleepTimer
        )
      }

      AnimatedVisibility(
        visible = isFullscreen,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .statusBarsPadding()
          .padding(top = 12.dp, end = 12.dp)
      ) {
        VideoModeCircleAction(
          icon = Icons.Filled.FullscreenExit,
          desc = stringResource(R.string.reels_video_mode_fullscreen_exit),
          onClick = { isFullscreen = false }
        )
      }
    }
  }

  if (showBackdropSheet) {
    VideoModeBackdropSheet(
      selectedBgId = selectedBgId,
      useStillImageMotion = useStillImageMotion,
      catalog = bgCatalog,
      bgRepository = bgRepository,
      onToggleStillImageMotion = { enabled ->
        useStillImageMotion = enabled
        ReelsPreferences.setVideoModeImageMotionEnabled(context, enabled)
      },
      onSelectBgId = { chosenId ->
        selectedBgId = chosenId
        ReelsPreferences.setVideoModeBackgroundId(context, chosenId)
      },
      onDismiss = { showBackdropSheet = false }
    )
  }
}
@Composable
private fun VideoModeTopBar(
  surah: ReelsSurahInfo,
  displayAyah: Int,
  hasTranslationPack: Boolean,
  showTranslation: Boolean,
  isLoadingBackdrop: Boolean,
  onExit: () -> Unit,
  onOpenSurahPicker: () -> Unit,
  onToggleShowTranslation: () -> Unit,
  onToggleFullscreen: () -> Unit,
  onExportClip: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    VideoModeCircleAction(
      icon = Icons.Filled.Close,
      desc = stringResource(R.string.reels_video_mode_exit),
      onClick = onExit
    )

    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color.Black.copy(alpha = 0.46f),
      border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 44.dp)
        .clickable(onClick = onOpenSurahPicker)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
          Text(
            text = "${surah.number}. ${surah.name}",
            color = Color.White,
            fontSize = 12.5.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = if (isLoadingBackdrop) {
              stringResource(R.string.reels_video_mode_downloading_backdrop)
            } else {
              stringResource(R.string.reels_video_mode_ayah_progress, displayAyah, surah.ayahCount)
            },
            color = Color(0xFFEBD08A),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Icon(
          imageVector = Icons.Filled.ExpandMore,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.85f),
          modifier = Modifier.size(16.dp)
        )
      }
    }

    if (hasTranslationPack) {
      VideoModeCircleAction(
        icon = Icons.Filled.Subtitles,
        desc = stringResource(
          if (showTranslation) R.string.reels_preview_hide_translation else R.string.reels_preview_show_translation
        ),
        onClick = onToggleShowTranslation,
        containerColor = if (showTranslation) {
          Color(0xFF80CBC4).copy(alpha = 0.22f)
        } else {
          Color.Black.copy(alpha = 0.45f)
        },
        borderColor = if (showTranslation) {
          Color(0xFF80CBC4).copy(alpha = 0.78f)
        } else {
          Color.White.copy(alpha = 0.24f)
        },
        iconTint = if (showTranslation) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.50f)
      )
    }

    VideoModeCircleAction(
      icon = Icons.Filled.Fullscreen,
      desc = stringResource(R.string.reels_video_mode_fullscreen),
      onClick = onToggleFullscreen,
      iconTint = Color.White.copy(alpha = 0.92f)
    )

    VideoModeCircleAction(
      icon = Icons.Filled.Share,
      desc = stringResource(R.string.reels_video_mode_export_clip),
      onClick = onExportClip,
      containerColor = Color(0xFF197A5E).copy(alpha = 0.85f),
      borderColor = Color(0xFF80CBC4).copy(alpha = 0.80f),
      iconTint = Color.White
    )
  }
}

@Composable
private fun VideoModeCircleAction(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  desc: String,
  onClick: () -> Unit,
  containerColor: Color = Color.Black.copy(alpha = 0.45f),
  borderColor: Color = Color.White.copy(alpha = 0.24f),
  iconTint: Color = Color.White
) {
  Surface(
    shape = CircleShape,
    color = containerColor,
    border = BorderStroke(0.8.dp, borderColor),
    modifier = Modifier
      .size(44.dp)
      .clickable(onClick = onClick)
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = iconTint,
        modifier = Modifier.size(20.dp)
      )
    }
  }
}

@Composable
internal fun rememberAudioLoadingBannerVisible(playbackState: ReelsPlaybackUiState): Boolean {
  val isLoading = playbackState.phase == ReelsPlaybackPhase.LOADING
  val hasDownloadProgress = playbackState.downloadPercent != null || !playbackState.downloadStatus.isNullOrBlank()
  var visible by remember { mutableStateOf(false) }
  LaunchedEffect(isLoading, hasDownloadProgress) {
    if (!isLoading) {
      visible = false
    } else if (hasDownloadProgress) {
      visible = true
    } else {
      visible = false
      delay(320L)
      visible = true
    }
  }
  return visible
}

@Composable
private fun VideoModeTransportDock(
  surah: ReelsSurahInfo,
  prevSurah: ReelsSurahInfo?,
  nextSurah: ReelsSurahInfo?,
  displayAyah: Int,
  playbackState: ReelsPlaybackUiState,
  activeQariName: String,
  qariSupportsWordSync: Boolean,
  wordHighlightEnabled: Boolean = true,
  activeTranslationLabel: String,
  hasTranslationPack: Boolean,
  arabicTextSizeSp: Int,
  onOpenTranslations: () -> Unit,
  onOpenBackdropPicker: () -> Unit,
  onAdjustTextSizeDelta: (Int) -> Unit,
  onOpenReciterPicker: () -> Unit,
  onPrevious: () -> Unit,
  onTogglePauseResume: () -> Unit,
  onNext: () -> Unit,
  onCycleRepeat: () -> Unit,
  onCycleSleepTimer: () -> Unit
) {
  val isLoading = playbackState.phase == ReelsPlaybackPhase.LOADING
  val isPlaying = playbackState.phase == ReelsPlaybackPhase.PLAYING
  val showLoadingBanner = rememberAudioLoadingBannerVisible(playbackState)
  val repeatBadge = ReelsAudioControls.formatRepeatBadge(playbackState.repeatCount)
  val sleepBadge = ReelsAudioControls.formatSleepBadge(
    remainingSeconds = playbackState.sleepRemainingSeconds,
    presetMinutes = playbackState.sleepTimerMinutes
  )
  val isWordSyncActiveNow = wordHighlightEnabled && (playbackState.hasWordTimings || qariSupportsWordSync)
  val eqTint = if (isWordSyncActiveNow) Color(0xFFFFD54F) else Color(0xFF80CBC4)

  // Strictly 2 compact rows: playback row + 4 tool items (Qari name · Language · Background · Size)
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = Color.Black.copy(alpha = 0.64f),
    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 6.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      AnimatedVisibility(visible = showLoadingBanner) {
        val pct = playbackState.downloadPercent
        val status = playbackState.downloadStatus?.takeIf { it.isNotBlank() }
          ?: stringResource(R.string.reels_preparing_audio)
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = status,
              color = Color.White.copy(alpha = 0.85f),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            if (pct != null) {
              Text(
                text = "$pct%",
                color = Color(0xFFFFD54F),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
          if (pct != null) {
            LinearProgressIndicator(
              progress = { pct / 100f },
              color = Color(0xFFFFD54F),
              trackColor = Color.White.copy(alpha = 0.18f),
              modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
            )
          } else {
            LinearProgressIndicator(
              color = Color(0xFFFFD54F),
              trackColor = Color.White.copy(alpha = 0.18f),
              modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
            )
          }
        }
      }

      // Row 1: Primary Playback Transport Controls
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
      ) {
        val canGoPrev = displayAyah > 1 || prevSurah != null
        val canGoNext = displayAyah < surah.ayahCount || nextSurah != null

        VideoTransportIconButton(
          icon = Icons.Filled.Repeat,
          desc = stringResource(R.string.reels_audio_repeat),
          badge = repeatBadge,
          highlighted = repeatBadge.isNotEmpty(),
          onClick = onCycleRepeat
        )

        VideoTransportIconButton(
          icon = Icons.Filled.SkipPrevious,
          desc = stringResource(R.string.reels_audio_prev_ayah),
          enabled = canGoPrev,
          onClick = onPrevious
        )

        Surface(
          shape = CircleShape,
          color = Color(0xFF197A5E),
          border = BorderStroke(1.2.dp, Color(0xFFEBD08A).copy(alpha = 0.75f)),
          modifier = Modifier
            .size(44.dp)
            .clickable(enabled = !isLoading, onClick = onTogglePauseResume)
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (showLoadingBanner) {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.2.dp,
                modifier = Modifier.size(20.dp)
              )
            } else {
              Icon(
                imageVector = if (isPlaying || isLoading) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(
                  if (isPlaying || isLoading) R.string.reels_audio_pause else R.string.reels_audio_resume
                ),
                tint = Color.White,
                modifier = Modifier.size(25.dp)
              )
            }
          }
        }

        VideoTransportIconButton(
          icon = Icons.Filled.SkipNext,
          desc = stringResource(R.string.reels_audio_next_ayah),
          enabled = canGoNext,
          onClick = onNext
        )

        VideoTransportIconButton(
          icon = Icons.Filled.Bedtime,
          desc = stringResource(R.string.reels_audio_sleep_timer),
          badge = sleepBadge,
          highlighted = sleepBadge.isNotEmpty(),
          onClick = onCycleSleepTimer
        )
      }

      HorizontalDivider(color = Color.White.copy(alpha = 0.12f), thickness = 0.6.dp)

      // Row 2: 4 aligned compact controls (Active Reciter · Language · Background · Size)
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
      ) {
        VideoDockToolItem(
          icon = Icons.Filled.RecordVoiceOver,
          label = activeQariName.ifBlank { stringResource(R.string.reels_video_mode_reciter_short) },
          contentDescription = activeQariName.ifBlank { stringResource(R.string.reels_video_mode_reciter_short) },
          iconTint = eqTint,
          labelColor = Color.White.copy(alpha = 0.88f),
          onClick = onOpenReciterPicker,
          labelMaxLines = 1,
          modifier = Modifier.weight(1.55f)
        )

        VideoDockToolItem(
          icon = Icons.Filled.Translate,
          label = activeTranslationLabel,
          contentDescription = stringResource(R.string.reels_video_mode_change_translator),
          iconTint = if (hasTranslationPack) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.72f),
          labelColor = Color.White.copy(alpha = 0.88f),
          onClick = onOpenTranslations,
          modifier = Modifier.weight(0.55f)
        )

        VideoDockToolItem(
          icon = Icons.Filled.Wallpaper,
          label = stringResource(R.string.reels_video_mode_backdrop_button),
          contentDescription = stringResource(R.string.reels_video_mode_backdrop_title),
          iconTint = Color(0xFFEBD08A),
          labelColor = Color.White.copy(alpha = 0.88f),
          onClick = onOpenBackdropPicker,
          modifier = Modifier.weight(0.95f)
        )

        VideoDockTextSizeControl(
          arabicTextSizeSp = arabicTextSizeSp,
          onAdjustTextSizeDelta = onAdjustTextSizeDelta,
          modifier = Modifier.weight(1.15f)
        )
      }
    }
  }
}

@Composable
private fun VideoDockToolItem(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  contentDescription: String,
  iconTint: Color,
  labelColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  labelMaxLines: Int = 1
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 3.dp, vertical = 2.dp)
  ) {
    Box(
      modifier = Modifier.height(28.dp),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = iconTint,
        modifier = Modifier.size(21.dp)
      )
    }
    VideoDockMicroLabel(text = label, color = labelColor, maxLines = labelMaxLines)
  }
}

@Composable
private fun VideoDockTextSizeControl(
  arabicTextSizeSp: Int,
  onAdjustTextSizeDelta: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  val canShrink = arabicTextSizeSp > ReelsPreferences.MIN_VIDEO_ARABIC_TEXT_SIZE
  val canGrow = arabicTextSizeSp < ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = modifier.padding(vertical = 2.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      modifier = Modifier
        .height(28.dp)
        .clip(RoundedCornerShape(9.dp))
        .background(Color.White.copy(alpha = 0.08f))
        .padding(horizontal = 3.dp)
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .clickable(enabled = canShrink) { onAdjustTextSizeDelta(-1) },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Filled.Remove,
          contentDescription = stringResource(R.string.reels_video_mode_text_smaller),
          tint = Color.White.copy(alpha = if (canShrink) 0.92f else 0.35f),
          modifier = Modifier.size(15.dp)
        )
      }
      Text(
        text = "$arabicTextSizeSp",
        color = Color(0xFFEBD08A),
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 2.dp)
      )
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .clickable(enabled = canGrow) { onAdjustTextSizeDelta(1) },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = stringResource(R.string.reels_video_mode_text_larger),
          tint = Color.White.copy(alpha = if (canGrow) 0.92f else 0.35f),
          modifier = Modifier.size(15.dp)
        )
      }
    }
    VideoDockMicroLabel(
      text = stringResource(R.string.reels_video_mode_text_size_label),
      color = Color.White.copy(alpha = 0.84f)
    )
  }
}

@Composable
private fun VideoDockMicroLabel(
  text: String,
  color: Color,
  maxLines: Int = 1
) {
  Text(
    text = text,
    color = color,
    fontSize = 11.sp,
    lineHeight = if (maxLines > 1) 13.sp else 14.sp,
    fontWeight = FontWeight.Medium,
    textAlign = TextAlign.Center,
    maxLines = maxLines,
    softWrap = maxLines > 1,
    overflow = TextOverflow.Ellipsis
  )
}

@Composable
private fun VideoTransportIconButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  desc: String,
  badge: String = "",
  highlighted: Boolean = false,
  enabled: Boolean = true,
  onClick: () -> Unit
) {
  val tint = when {
    !enabled -> Color.White.copy(alpha = 0.35f)
    highlighted -> Color(0xFFFFD54F)
    else -> Color.White.copy(alpha = 0.92f)
  }
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(width = 46.dp, height = 40.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(enabled = enabled, onClick = onClick)
  ) {
    Icon(
      imageVector = icon,
      contentDescription = desc,
      tint = tint,
      modifier = Modifier.size(23.dp)
    )
    if (badge.isNotEmpty()) {
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xCC111614),
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 2.dp, bottom = 1.dp)
      ) {
        Text(
          text = badge,
          color = tint,
          fontSize = 9.sp,
          lineHeight = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoModeBackdropSheet(
  selectedBgId: String?,
  useStillImageMotion: Boolean,
  catalog: List<RemoteAyahBackgroundItem>,
  bgRepository: RemoteBackgroundRepository,
  onToggleStillImageMotion: (Boolean) -> Unit,
  onSelectBgId: (String?) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalReelsPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val videos = remember(catalog) { catalog.filter { it.isVideo } }
  val photos = remember(catalog) { catalog.filter { !it.isVideo } }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.cardSurface
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .navigationBarsPadding(),
      contentPadding = PaddingValues(bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      item {
        Text(
          text = stringResource(R.string.reels_video_mode_backdrop_title),
          fontSize = 19.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
      }

      item {
        BackdropPresetRow(
          title = stringResource(R.string.reels_video_mode_backdrop_auto),
          subtitle = stringResource(R.string.reels_video_mode_backdrop_auto_desc),
          icon = Icons.Filled.AutoAwesome,
          selected = selectedBgId == null,
          onClick = {
            onSelectBgId(null)
            onDismiss()
          }
        )
      }

      item {
        BackdropPresetRow(
          title = stringResource(R.string.reels_video_mode_backdrop_low_power),
          subtitle = stringResource(R.string.reels_video_mode_backdrop_low_power_desc),
          icon = Icons.Filled.Palette,
          selected = selectedBgId == ReelsPreferences.VIDEO_MODE_BG_GRADIENT_ONLY,
          onClick = {
            onSelectBgId(ReelsPreferences.VIDEO_MODE_BG_GRADIENT_ONLY)
            onDismiss()
          }
        )
      }

      if (photos.isNotEmpty()) {
        item {
          Text(
            text = stringResource(R.string.reels_video_mode_backdrop_photos_section),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary,
            modifier = Modifier.padding(top = 6.dp)
          )
        }
        item {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.cardStroke),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onToggleStillImageMotion(!useStillImageMotion) }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.reels_video_mode_image_motion_title),
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.textPrimary
                )
                Text(
                  text = stringResource(R.string.reels_video_mode_image_motion_desc),
                  fontSize = 11.sp,
                  color = palette.textSecondary
                )
              }
              Switch(
                checked = useStillImageMotion,
                onCheckedChange = onToggleStillImageMotion,
                colors = SwitchDefaults.colors(
                  checkedThumbColor = Color.White,
                  checkedTrackColor = palette.emeraldAccent
                )
              )
            }
          }
        }
        item {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            items(photos, key = { it.id }) { item ->
              BackdropCatalogThumb(
                item = item,
                bgRepository = bgRepository,
                selected = selectedBgId == item.id,
                onClick = {
                  onSelectBgId(item.id)
                  onDismiss()
                }
              )
            }
          }
        }
      }

      if (videos.isNotEmpty()) {
        item {
          Text(
            text = stringResource(R.string.reels_video_mode_backdrop_videos_section),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary,
            modifier = Modifier.padding(top = 6.dp)
          )
        }
        item {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            items(videos, key = { it.id }) { item ->
              BackdropCatalogThumb(
                item = item,
                bgRepository = bgRepository,
                selected = selectedBgId == item.id,
                onClick = {
                  onSelectBgId(item.id)
                  onDismiss()
                }
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BackdropPresetRow(
  title: String,
  subtitle: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalReelsPalette.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) palette.badgeBg else palette.surfaceElevated,
    border = BorderStroke(1.dp, if (selected) palette.emeraldAccent else palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = palette.emeraldAccent,
        modifier = Modifier.size(20.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          fontSize = 14.sp,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
          color = palette.textPrimary
        )
        Text(
          text = subtitle,
          fontSize = 11.5.sp,
          color = palette.textSecondary
        )
      }
      if (selected) {
        Icon(
          imageVector = Icons.Filled.Check,
          contentDescription = null,
          tint = palette.emeraldAccent,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}

@Composable
private fun BackdropCatalogThumb(
  item: RemoteAyahBackgroundItem,
  bgRepository: RemoteBackgroundRepository,
  selected: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalReelsPalette.current
  var thumbBitmap by remember(item.id) {
    mutableStateOf(bgRepository.getCachedBitmap("thumb_${item.id}"))
  }
  LaunchedEffect(item.id) {
    if (thumbBitmap == null && item.thumbnailUrl.isNotBlank()) {
      thumbBitmap = bgRepository.loadImage(item.thumbnailUrl, "thumb_${item.id}")
    }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .width(86.dp)
      .clickable(onClick = onClick)
  ) {
    Box(
      modifier = Modifier
        .size(width = 86.dp, height = 116.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(palette.surfaceElevated)
        .border(
          width = if (selected) 2.2.dp else 1.dp,
          color = if (selected) palette.emeraldAccent else palette.cardStroke,
          shape = RoundedCornerShape(12.dp)
        ),
      contentAlignment = Alignment.Center
    ) {
      val bmp = thumbBitmap
      if (bmp != null && !bmp.isRecycled) {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
          bitmap = imageBitmap,
          contentDescription = item.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      }
      if (item.isVideo) {
        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.55f),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .size(22.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.Videocam,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(13.dp)
            )
          }
        }
      }
      if (selected) {
        Surface(
          shape = CircleShape,
          color = palette.emeraldAccent,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
            .size(22.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(14.dp)
            )
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = item.name,
      fontSize = 11.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = palette.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}
