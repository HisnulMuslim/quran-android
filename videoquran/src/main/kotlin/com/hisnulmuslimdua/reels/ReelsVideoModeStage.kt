package com.hisnulmuslimdua.reels

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import android.os.SystemClock

internal enum class SilentFocusTapAction {
  REVEAL_HIFZ,
  PREVIOUS_AYAH,
  NEXT_AYAH
}

internal fun resolveSilentFocusTapAction(
  tapX: Float,
  stageWidthPx: Float,
  hifzBlurActive: Boolean,
  isHifzRevealed: Boolean
): SilentFocusTapAction {
  if (hifzBlurActive && !isHifzRevealed) return SilentFocusTapAction.REVEAL_HIFZ
  if (stageWidthPx > 0f && tapX < stageWidthPx * 0.28f) return SilentFocusTapAction.PREVIOUS_AYAH
  return SilentFocusTapAction.NEXT_AYAH
}

internal enum class VideoCanvasDoubleTapAction {
  PREVIOUS_AYAH,
  TOGGLE_PLAY_PAUSE,
  NEXT_AYAH,
  NONE
}

internal fun resolveVideoCanvasDoubleTapAction(
  tapX: Float,
  stageWidthPx: Float,
  isSilentFocusMode: Boolean
): VideoCanvasDoubleTapAction {
  if (stageWidthPx <= 0f) return VideoCanvasDoubleTapAction.NONE
  return when {
    tapX < stageWidthPx * 0.30f -> VideoCanvasDoubleTapAction.PREVIOUS_AYAH
    tapX > stageWidthPx * 0.70f -> VideoCanvasDoubleTapAction.NEXT_AYAH
    !isSilentFocusMode -> VideoCanvasDoubleTapAction.TOGGLE_PLAY_PAUSE
    else -> VideoCanvasDoubleTapAction.NONE
  }
}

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
  val cleanTranslation: String,
  /** Split long ayahs: the ayah's parts and the one showing (null = shown whole). */
  val parts: VideoAyahParts? = null,
  val part: Int = 0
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
  onSkipRecitePause: () -> Unit = {},
  isBookmarked: Boolean = false,
  onOpenBookmarkSheet: () -> Unit = {},
  onExportClip: () -> Unit,
  onExit: () -> Unit,
  isSilentFocusMode: Boolean = false,
  isHifzBlurEnabled: Boolean = false,
  silentSessionTapCount: Int = 1,
  currentMushafPage: Int = 1,
  activeKhatmahBlock: KhatmahBlock? = null,
  /** A guided session's progress, e.g. "Before Sleep · 3 of 5 · Ayat al-Kursi". */
  sessionBanner: String? = null,
  /** The guided session's routine icon (Before Sleep: the moon). */
  sessionIcon: ImageVector = Icons.Filled.Bedtime,
  /** Opens the guided session's settings (Before Sleep: what to recite, schedule, reminder); null when it has none. */
  onOpenSessionSettings: (() -> Unit)? = null,
  /** A sheet or card is over the stage: keep the controls up (no auto-hide). */
  holdControls: Boolean = false,
  onSetSilentFocusMode: (Boolean) -> Unit = {},
  onToggleHifzBlur: () -> Unit = {},
  onMarkKhatmahBlockDone: (KhatmahBlock) -> Unit = {}
) {
  val context = LocalContext.current
  val view = LocalView.current
  val haptic = LocalHapticFeedback.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  var isFullscreen by remember { mutableStateOf(false) }
  // Like a video player: while reciting, the controls step aside after a few seconds untouched and a
  // tap brings them back. Only an automatic hide is undone by a pause; a chosen fullscreen stays.
  var autoHidden by remember { mutableStateOf(false) }
  var lastInteractionAt by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }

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
  LaunchedEffect(isFullscreen, isPlaying, isSilentFocusMode, holdControls, lastInteractionAt) {
    if (!isFullscreen && isPlaying && !isSilentFocusMode && !holdControls) {
      delay(VIDEO_CONTROLS_AUTO_HIDE_MS)
      autoHidden = true
      isFullscreen = true
    }
  }
  // Loading the next ayah's audio (a skip past the range, a repeat loop, the next Before Sleep step)
  // is not a pause: auto-hidden controls stay hidden through it.
  val keepsControlsHidden = (isPlaying || playbackState.phase == ReelsPlaybackPhase.LOADING) && !holdControls
  LaunchedEffect(keepsControlsHidden) {
    // Paused, stopped (or a sheet/card opened) while auto-hidden: bring the controls back.
    if (!keepsControlsHidden && autoHidden) {
      autoHidden = false
      isFullscreen = false
    }
  }
  LaunchedEffect(isFullscreen) {
    if (!isFullscreen) autoHidden = false
  }
  val window = (context as? Activity)?.window
  DisposableEffect(window, isPlaying, isSilentFocusMode, isLifecycleResumed) {
    if ((isPlaying || isSilentFocusMode) && isLifecycleResumed) {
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
  // Backdrops that failed offline load again once the connection is back.
  val isOnline by rememberReelsOnline()

  LaunchedEffect(isOnline) {
    if (bgCatalog.isNotEmpty() && !isOnline) return@LaunchedEffect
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

  LaunchedEffect(resolvedBgItem?.id, isOnline) {
    val item = resolvedBgItem
    // Already showing the video: nothing to retry.
    if (item != null && backgroundVideoFile != null) return@LaunchedEffect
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

  // Display (iOS VQVideoDisplaySheet): word highlight on/off and its colour, Split long ayahs.
  var highlightOn by remember(wordHighlightEnabled) { mutableStateOf(wordHighlightEnabled) }
  var highlightColor by remember { mutableStateOf(ReelsPreferences.getWordHighlightColor(context)) }
  var splitLongAyahs by remember { mutableStateOf(ReelsPreferences.isSplitLongAyahsEnabled(context)) }
  var showDisplaySheet by remember { mutableStateOf(false) }
  val activeWordForDisplay = playbackState.activeWord?.takeIf { isActiveAyahPlaying && highlightOn }
  val hasWordTimingsNow = highlightOn && playbackState.hasWordTimings && isActiveAyahPlaying

  // Split long ayahs: the parts of the ayah on screen (measured in the stage) and the one showing.
  // Silent (or Audio stopped) steps through the parts before the next or previous ayah; a recitation
  // moves them by the recited word, or by how far the ayah's audio has played without word timings.
  var currentParts by remember(surah.number, displayAyah) { mutableStateOf<VideoAyahParts?>(null) }
  var partIndex by remember(surah.number, displayAyah) { mutableIntStateOf(0) }
  val stepsThroughParts = isSilentFocusMode || !playbackState.isActive
  val hasNextPart = stepsThroughParts && (currentParts?.let { partIndex < it.count - 1 } ?: false)
  val hasPreviousPart = stepsThroughParts && partIndex > 0 && currentParts?.isSplit == true
  val stageOnNext: () -> Unit = { if (hasNextPart) partIndex++ else onNext() }
  val stageOnPrevious: () -> Unit = { if (hasPreviousPart) partIndex-- else onPrevious() }
  LaunchedEffect(playbackState.activeWord, playbackState.ayahProgress, currentParts, ayahWordCharRanges) {
    val parts = currentParts ?: return@LaunchedEffect
    if (!parts.isSplit || isSilentFocusMode) return@LaunchedEffect
    if (playbackState.activeSura != surah.number || playbackState.activeAyah != displayAyah) return@LaunchedEffect
    val word = playbackState.activeWord
    if (word != null) {
      val charIndex = ayahWordCharRanges[word]?.minOfOrNull { it.first } ?: return@LaunchedEffect
      partIndex = parts.partOfChar(charIndex)
    } else if (!playbackState.hasWordTimings) {
      val progress = playbackState.ayahProgress ?: return@LaunchedEffect
      partIndex = ReelsAyahSplit.partAtProgress(progress, parts.fractions)
    }
  }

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
    val latestSilentMode by rememberUpdatedState(isSilentFocusMode)
    var showAppearancePopover by remember { mutableStateOf(false) }
    LaunchedEffect(isFullscreen, isSilentFocusMode) {
      if (isFullscreen || !isSilentFocusMode) {
        showAppearancePopover = false
      }
    }
    var isHifzRevealed by remember(surah.number, displayAyah, isSilentFocusMode, isHifzBlurEnabled) {
      mutableStateOf(!(isSilentFocusMode && isHifzBlurEnabled))
    }
    val latestShowAppearance by rememberUpdatedState(showAppearancePopover)
    val latestOnNext by rememberUpdatedState(stageOnNext)
    val latestOnPrevious by rememberUpdatedState(stageOnPrevious)
    val latestOnTogglePauseResume by rememberUpdatedState(onTogglePauseResume)
    var isPinchingNow by remember { mutableStateOf(false) }
    // The ayah lives between the bars that are showing (measured, so a taller top bar, the mode
    // switch or the session label never sits over the text); long ayahs scroll inside that window.
    val density = LocalDensity.current
    var topChromePx by remember { mutableIntStateOf(0) }
    var bottomChromePx by remember { mutableIntStateOf(0) }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val measuredTop = with(density) { topChromePx.toDp() } - statusTop + 6.dp
    val measuredBottom = with(density) { bottomChromePx.toDp() } - navBottom + 6.dp
    val stageTopPadding by animateDpAsState(
      targetValue = if (isFullscreen) 52.dp else maxOf(96.dp, measuredTop),
      animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
      label = "stage_top_padding"
    )
    val stageBottomPadding by animateDpAsState(
      targetValue = when {
        isFullscreen && isSilentFocusMode -> 96.dp
        isFullscreen -> 36.dp
        isSilentFocusMode -> maxOf(104.dp, measuredBottom)
        else -> maxOf(156.dp, measuredBottom)
      },
      animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
      label = "stage_bottom_padding"
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        // Any touch counts as activity: the auto-hide countdown starts over.
        .pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent(PointerEventPass.Initial)
              lastInteractionAt = SystemClock.uptimeMillis()
            }
          }
        }
    ) {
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
            var totalHorizontalDrag = 0f
            val swipeThresholdPx = 72.dp.toPx()
            detectHorizontalDragGestures(
              onDragStart = { totalHorizontalDrag = 0f },
              onDragCancel = { totalHorizontalDrag = 0f },
              onDragEnd = {
                if (totalHorizontalDrag <= -swipeThresholdPx) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  latestOnNext()
                } else if (totalHorizontalDrag >= swipeThresholdPx) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  latestOnPrevious()
                }
                totalHorizontalDrag = 0f
              },
              onHorizontalDrag = { _, dragAmount ->
                totalHorizontalDrag += dragAmount
              }
            )
          }
          .pointerInput(Unit) {
            // A single tap shows / hides the controls at once (no wait to rule out a double tap). A
            // second tap close behind undoes that and acts as the double tap.
            var lastTapAt = 0L
            var lastTapPos = Offset.Zero
            var fullscreenBeforeTap = false
            val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
            val doubleTapSlop = 100.dp.toPx()
            detectTapGestures(onTap = { offset ->
              val now = SystemClock.uptimeMillis()
              val isDouble = now - lastTapAt <= doubleTapTimeout && (offset - lastTapPos).getDistance() <= doubleTapSlop
              if (!isDouble) {
                lastTapAt = now
                lastTapPos = offset
                if (latestShowAppearance) {
                  showAppearancePopover = false
                  lastTapAt = 0L
                } else {
                  fullscreenBeforeTap = isFullscreen
                  isFullscreen = !isFullscreen
                }
                return@detectTapGestures
              }
              lastTapAt = 0L
              isFullscreen = fullscreenBeforeTap
              run {
                when (
                  resolveVideoCanvasDoubleTapAction(
                    tapX = offset.x,
                    stageWidthPx = size.width.toFloat(),
                    isSilentFocusMode = latestSilentMode
                  )
                ) {
                  VideoCanvasDoubleTapAction.PREVIOUS_AYAH -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnPrevious()
                  }
                  VideoCanvasDoubleTapAction.NEXT_AYAH -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnNext()
                  }
                  VideoCanvasDoubleTapAction.TOGGLE_PLAY_PAUSE -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnTogglePauseResume()
                  }
                  VideoCanvasDoubleTapAction.NONE -> Unit
                }
              }
            })
          }
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(
            top = stageTopPadding,
            bottom = stageBottomPadding,
            start = 24.dp,
            end = 24.dp
          ),
        contentAlignment = Alignment.Center
      ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          // Split long ayahs: measure the whole ayah at the stage width; if it does not fit, cut it
          // into parts that do. Parts are cut for the stage with the controls showing, so they stay
          // the same when the controls step aside (fullscreen only adds room around them).
          val stageWidthPx = constraints.maxWidth
          val stageHeightPx = constraints.maxHeight
          var chromedHeightPx by remember { mutableIntStateOf(0) }
          LaunchedEffect(isFullscreen, stageHeightPx) {
            if (!isFullscreen) chromedHeightPx = stageHeightPx
          }
          val roomPx = if (chromedHeightPx > 0) minOf(stageHeightPx, chromedHeightPx) else stageHeightPx
          val textMeasurer = rememberTextMeasurer()
          val measureTranslation = if (showTranslation && translationText.isNotBlank()) {
            ReelsQuranRepository.stripInlineFootnoteMarkers(translationText)
          } else {
            ""
          }
          val measureTypography = resolveVideoStageTypography(
            baseArabicSp = arabicTextSizeSp,
            baseTranslationSp = translationTextSizeSp,
            arabicLength = arabicText.length,
            cleanTranslationLength = measureTranslation.length,
            showTranslation = showTranslation
          )
          val showsBismillahNow = displayAyah == 1 && surah.number != 1 && surah.number != 9
          val stageParts = remember(
            arabicText, splitLongAyahs, stageWidthPx, roomPx, measureTypography, measureTranslation,
            arabicFont, showsBismillahNow, isSilentFocusMode
          ) {
            var count = 1
            if (splitLongAyahs && arabicText.isNotBlank() && stageWidthPx > 0 && roomPx > 0) {
              val arabicHeight = textMeasurer.measure(
                text = arabicText + "\u00A0" + ReelsQuranRepository.toArabicIndicDigits(displayAyah),
                style = TextStyle(
                  fontFamily = arabicFont,
                  fontSize = measureTypography.arabicSp.sp,
                  lineHeight = (measureTypography.arabicSp * measureTypography.arabicLineHeightFactor).sp,
                  textAlign = TextAlign.Center,
                  textDirection = TextDirection.Rtl
                ),
                constraints = Constraints(maxWidth = stageWidthPx)
              ).size.height.toFloat()
              val translationHeight = if (measureTranslation.isNotBlank()) {
                textMeasurer.measure(
                  text = measureTranslation,
                  style = TextStyle(
                    fontSize = measureTypography.translationSp.sp,
                    lineHeight = measureTypography.translationLineHeightSp.sp,
                    textAlign = TextAlign.Center
                  ),
                  constraints = Constraints(maxWidth = (stageWidthPx - with(density) { 12.dp.roundToPx() }).coerceAtLeast(1))
                ).size.height + with(density) { 16.dp.toPx() }
              } else {
                0f
              }
              // Room besides the Arabic: Bismillah above ayah 1, the column padding, the part dots.
              val extras = with(density) {
                ((if (showsBismillahNow) 50.dp else 0.dp) + 24.dp + 30.dp).toPx()
              }
              val room = roomPx.toFloat()
              if (arabicHeight + translationHeight + extras > room) {
                // The translation shows with the last part; when it is short, every part leaves it room.
                val perPart = if (translationHeight <= room * 0.45f) {
                  room - translationHeight - extras
                } else {
                  room * 0.85f - extras
                }
                count = ReelsAyahSplit.partCount(arabicHeight, perPart)
              }
            }
            VideoAyahParts.of(surah.number, displayAyah, arabicText, count)
          }
          SideEffect { if (currentParts != stageParts) currentParts = stageParts }
          val stagePart = partIndex.coerceIn(0, stageParts.count - 1)

          val currentSlotKey = VideoAyahSlotKey(surah.number, displayAyah)
          val highlightResult = remember(
            arabicText,
            surah.number,
            displayAyah,
            ayahWordCharRanges,
            activeWordForDisplay,
            hasWordTimingsNow,
            highlightColor
          ) {
            buildWordHighlightedArabicText(
              arabicText = arabicText,
              sura = surah.number,
              ayah = displayAyah,
              wordCharRanges = ayahWordCharRanges,
              activeWord = activeWordForDisplay,
              hasWordTimings = hasWordTimingsNow,
              activeHighlightColor = highlightColor.color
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
            cleanTranslation = cleanTransNow,
            parts = stageParts.takeIf { it.isSplit },
            part = stagePart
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
            // A split ayah shows one part: its text, and the translation with the last part only.
            val slotParts = slotRender.parts
            val slotPart = slotRender.part.coerceIn(0, (slotParts?.count ?: 1) - 1)
            val isLastPart = slotParts == null || slotPart == slotParts.count - 1
            fun partText(part: Int): AnnotatedString {
              val full = slotRender.highlightResult.annotatedText
              val range = slotParts?.charRange(part) ?: return full
              val end = if (part == slotParts.count - 1) full.length else range.last + 1
              return full.subSequence(range.first.coerceIn(0, full.length), end.coerceIn(0, full.length))
            }
            LaunchedEffect(slotPart) { slideScrollState.scrollTo(0) }

            LaunchedEffect(
              if (slotKey == currentSlotKey) slotRender.highlightResult.activeCharIndex else null,
              slideTextLayout
            ) {
              if (slotKey != currentSlotKey) return@LaunchedEffect
              val layout = slideTextLayout ?: return@LaunchedEffect
              val charIdx = (slotRender.highlightResult.activeCharIndex ?: return@LaunchedEffect) -
                (slotParts?.charRange(slotPart)?.first ?: 0)
              if (charIdx < 0) return@LaunchedEffect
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
                    highlightOn &&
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
                val isHiddenForHifz = isSilentFocusMode &&
                  isHifzBlurEnabled &&
                  !isHifzRevealed &&
                  slotKey == currentSlotKey
                val animatedArabicSp by animateFloatAsState(
                  targetValue = stageTypography.arabicSp.toFloat(),
                  animationSpec = if (isPinchingNow) {
                    snap()
                  } else {
                    tween(durationMillis = 200, easing = FastOutSlowInEasing)
                  },
                  label = "video_arabic_zoom_sp"
                )
                if (isHiddenForHifz) {
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF0E5A47).copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, Color(0xFF80CBC4).copy(alpha = 0.65f)),
                    modifier = Modifier
                      .padding(bottom = 14.dp)
                      .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isHifzRevealed = true
                      }
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                      )
                      Text(
                        text = stringResource(R.string.reels_focus_hifz_reveal_hint),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                      )
                    }
                  }
                }
                Crossfade(
                  targetState = slotPart,
                  animationSpec = tween(durationMillis = 260),
                  label = "video_ayah_part"
                ) { shownPart ->
                  Text(
                    text = partText(shownPart),
                    fontFamily = arabicFont,
                    fontSize = animatedArabicSp.sp,
                    lineHeight = (animatedArabicSp * stageTypography.arabicLineHeightFactor).sp,
                    textAlign = TextAlign.Center,
                    onTextLayout = { if (shownPart == slotPart) slideTextLayout = it },
                    style = TextStyle(
                      textDirection = TextDirection.Rtl,
                      shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.72f),
                        offset = Offset(0f, 2f),
                        blurRadius = 8f
                      )
                    ),
                    modifier = Modifier
                      .fillMaxWidth()
                      .then(
                        if (isHiddenForHifz) {
                          Modifier.blur(12.dp).alpha(0.14f)
                        } else {
                          Modifier
                        }
                      )
                  )
                }
                if (slotParts != null) {
                  VideoAyahPartDots(
                    count = slotParts.count,
                    current = slotPart,
                    activeColor = highlightColor.color,
                    modifier = Modifier.padding(top = 14.dp)
                  )
                }
              }

              if (showTranslation && slotRender.cleanTranslation.isNotBlank() && isLastPart) {
                val isTransHiddenForHifz = isSilentFocusMode &&
                  isHifzBlurEnabled &&
                  !isHifzRevealed &&
                  slotKey == currentSlotKey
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
                    .then(
                      if (isTransHiddenForHifz) {
                        Modifier.blur(10.dp).alpha(0.12f)
                      } else {
                        Modifier
                      }
                    )
                )
              }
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
        Column(modifier = Modifier.fillMaxWidth().onSizeChanged { topChromePx = it.height }) {
          VideoModeTopBar(
            surah = surah,
            displayAyah = displayAyah,
            currentMushafPage = currentMushafPage,
            hasTranslationPack = hasTranslationPack,
            showTranslation = showTranslation,
            isLoadingBackdrop = isLoadingVideoBackdrop,
            isBookmarked = isBookmarked,
            onExit = onExit,
            onOpenSurahPicker = onOpenSurahPicker,
            onToggleShowTranslation = onToggleShowTranslation,
            onOpenBookmarkSheet = onOpenBookmarkSheet,
            onToggleFullscreen = { isFullscreen = true },
            onExportClip = onExportClip
          )
          SilentFocusTopUtilityStrip(
            isSilentFocusMode = isSilentFocusMode,
            onSetSilentFocusMode = onSetSilentFocusMode
          )
        }
      }

      AnimatedVisibility(
        visible = !isFullscreen,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { it / 2 },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .onSizeChanged { bottomChromePx = it.height }
      ) {
        if (isSilentFocusMode) {
          SilentFocusTasbihDock(
            surah = surah,
            prevSurah = prevSurah,
            nextSurah = nextSurah,
            displayAyah = displayAyah,
            currentMushafPage = currentMushafPage,
            activeKhatmahBlock = activeKhatmahBlock,
            isHifzBlurEnabled = isHifzBlurEnabled,
            isHifzAwaitingReveal = isHifzBlurEnabled && !isHifzRevealed,
            showAppearancePopover = showAppearancePopover,
            activeTranslationLabel = activeTranslationLabel,
            hasTranslationPack = hasTranslationPack,
            arabicTextSizeSp = arabicTextSizeSp,
            onToggleAppearancePopover = { showAppearancePopover = !showAppearancePopover },
            onOpenTranslations = {
              showAppearancePopover = false
              onOpenTranslations()
            },
            onOpenBackdropPicker = {
              showAppearancePopover = false
              showBackdropSheet = true
            },
            onAdjustTextSizeDelta = onAdjustTextSizeDelta,
            hasPreviousPart = hasPreviousPart,
            hasNextPart = hasNextPart,
            onOpenDisplay = {
              showAppearancePopover = false
              showDisplaySheet = true
            },
            onPrevious = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              stageOnPrevious()
            },
            onNextOrReveal = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              if (isHifzBlurEnabled && !isHifzRevealed) {
                isHifzRevealed = true
              } else {
                stageOnNext()
              }
            },
            onToggleHifzBlur = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onToggleHifzBlur()
            },
            onMarkKhatmahBlockDone = onMarkKhatmahBlockDone
          )
        } else {
          VideoModeTransportDock(
            surah = surah,
            prevSurah = prevSurah,
            nextSurah = nextSurah,
            displayAyah = displayAyah,
            playbackState = playbackState,
            activeQariName = activeQariName,
            qariSupportsWordSync = qariSupportsWordSync,
            wordHighlightEnabled = highlightOn,
            activeTranslationLabel = activeTranslationLabel,
            hasTranslationPack = hasTranslationPack,
            arabicTextSizeSp = arabicTextSizeSp,
            onOpenTranslations = onOpenTranslations,
            onOpenBackdropPicker = { showBackdropSheet = true },
            onOpenDisplay = { showDisplaySheet = true },
            onAdjustTextSizeDelta = onAdjustTextSizeDelta,
            onOpenReciterPicker = onOpenReciterPicker,
            onPrevious = stageOnPrevious,
            onTogglePauseResume = onTogglePauseResume,
            onNext = stageOnNext,
            onCycleRepeat = onCycleRepeat,
            onCycleSleepTimer = onCycleSleepTimer,
            sessionLabel = sessionBanner,
            sessionIcon = sessionIcon,
            onOpenSessionSettings = onOpenSessionSettings,
            onSkipRecitePause = onSkipRecitePause
          )
        }
      }

      AnimatedVisibility(
        visible = isFullscreen,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp)
      ) {
        val pageLabel = if (currentMushafPage in 1..ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES) {
          " · p. $currentMushafPage"
        } else {
          ""
        }
        val hudTitle = when {
          sessionBanner != null -> sessionBanner
          isSilentFocusMode -> "${surah.name}$pageLabel"
          else -> "${surah.name} · $displayAyah / ${surah.ayahCount}$pageLabel"
        }
        val hudFraction = (displayAyah.toFloat() / surah.ayahCount.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          // While the controls are hidden: just where you are (the routine step) and how far.
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              if (sessionBanner != null) {
                Icon(sessionIcon, contentDescription = null, tint = Color(0xFFEBD08A), modifier = Modifier.size(12.dp))
              }
              Text(
                text = hudTitle,
                color = if (sessionBanner != null) Color(0xFFEBD08A) else Color.White.copy(alpha = 0.66f),
                fontSize = 12.sp,
                fontWeight = if (sessionBanner != null) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            if (!isSilentFocusMode) {
              Box(
                modifier = Modifier
                  .padding(top = 6.dp)
                  .fillMaxWidth()
                  .height(2.5.dp)
                  .clip(RoundedCornerShape(999.dp))
                  .background(Color.White.copy(alpha = 0.16f))
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(hudFraction)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF25A180).copy(alpha = 0.78f))
                )
              }
            }
          }
          VideoModeCircleAction(
            icon = Icons.Filled.FullscreenExit,
            desc = stringResource(R.string.reels_video_mode_fullscreen_exit),
            onClick = { isFullscreen = false },
            containerColor = Color.Black.copy(alpha = 0.34f),
            borderColor = Color.White.copy(alpha = 0.18f),
            iconTint = Color.White.copy(alpha = 0.80f)
          )
        }
      }

      AnimatedVisibility(
        visible = isFullscreen,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
      ) {
        if (isSilentFocusMode) {
          val awaitingReveal = isHifzBlurEnabled && !isHifzRevealed
          val canAdvance = awaitingReveal || hasNextPart || displayAyah < surah.ayahCount || nextSurah != null
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(bottom = 18.dp),
            contentAlignment = Alignment.Center
          ) {
            TasbihAyahRingButton(
              sizeDp = 60.dp,
              displayAyah = displayAyah,
              totalAyahs = surah.ayahCount,
              isHifzAwaitingReveal = awaitingReveal,
              enabled = canAdvance,
              fillAlpha = 0.44f,
              onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (awaitingReveal) {
                  isHifzRevealed = true
                } else {
                  stageOnNext()
                }
              }
            )
          }
        }
      }
    }
  }

  if (showDisplaySheet) {
    VideoModeDisplaySheet(
      highlightOn = highlightOn,
      highlightColor = highlightColor,
      splitLongAyahs = splitLongAyahs,
      onHighlightOn = { enabled ->
        highlightOn = enabled
        ReelsPreferences.setWordByWordHighlightEnabled(context, enabled)
      },
      onHighlightColor = { color ->
        highlightColor = color
        ReelsPreferences.setWordHighlightColor(context, color)
      },
      onSplitLongAyahs = { enabled ->
        splitLongAyahs = enabled
        ReelsPreferences.setSplitLongAyahsEnabled(context, enabled)
      },
      onDismiss = { showDisplaySheet = false }
    )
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
  currentMushafPage: Int = 0,
  hasTranslationPack: Boolean,
  showTranslation: Boolean,
  isLoadingBackdrop: Boolean,
  isBookmarked: Boolean,
  onExit: () -> Unit,
  onOpenSurahPicker: () -> Unit,
  onToggleShowTranslation: () -> Unit,
  onOpenBookmarkSheet: () -> Unit,
  onToggleFullscreen: () -> Unit,
  onExportClip: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
        .heightIn(min = 38.dp)
        .clickable(onClick = onOpenSurahPicker)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
              val progressText = stringResource(R.string.reels_video_mode_ayah_progress, displayAyah, surah.ayahCount)
              if (currentMushafPage in 1..ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES) {
                "$progressText · p. $currentMushafPage"
              } else {
                progressText
              }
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
      icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
      desc = stringResource(R.string.reels_saved_tags_entry),
      onClick = onOpenBookmarkSheet,
      containerColor = if (isBookmarked) Color(0xFF7A5A16).copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.45f),
      borderColor = if (isBookmarked) Color(0xFFEBD08A).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
      iconTint = if (isBookmarked) Color(0xFFEBD08A) else Color.White.copy(alpha = 0.92f)
    )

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
      .size(38.dp)
      .clickable(onClick = onClick)
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = iconTint,
        modifier = Modifier.size(18.dp)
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
  onOpenDisplay: () -> Unit,
  onAdjustTextSizeDelta: (Int) -> Unit,
  onOpenReciterPicker: () -> Unit,
  onPrevious: () -> Unit,
  onTogglePauseResume: () -> Unit,
  onNext: () -> Unit,
  onCycleRepeat: () -> Unit,
  onCycleSleepTimer: () -> Unit,
  /**
   * A guided session (Before Sleep): its step, shown in place of the range pill so nothing sits over
   * the ayah, and Next / Previous always lead somewhere (the next step).
   */
  sessionLabel: String? = null,
  sessionIcon: ImageVector = Icons.Filled.Bedtime,
  /** Tapping the session label opens its settings; null when the routine has none. */
  onOpenSessionSettings: (() -> Unit)? = null,
  onSkipRecitePause: () -> Unit
) {
  val guidedSession = sessionLabel != null
  val isLoading = playbackState.phase == ReelsPlaybackPhase.LOADING
  val isPlaying = playbackState.phase == ReelsPlaybackPhase.PLAYING
  val showLoadingBanner = rememberAudioLoadingBannerVisible(playbackState)
  val repeatBadge = ReelsAudioControls.formatLearningRepeatBadge(
    ayahPlayCount = playbackState.ayahPlayCount,
    rangePlayCount = playbackState.rangePlayCount,
    pauseMode = playbackState.pauseMode,
    playbackSpeed = playbackState.playbackSpeed
  ).ifEmpty { ReelsAudioControls.formatRepeatBadge(playbackState.repeatCount) }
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

      // Row 1: Optional Active Hifz Summary + Recite-Pause Countdown
      val hasSpeedCustom = kotlin.math.abs(playbackState.playbackSpeed - 1.0f) >= 0.05f
      val ayahSummaryVal = if (playbackState.isActive && playbackState.ayahPlayCount > 1) {
        "${playbackState.currentAyahPlayIndex.coerceIn(1, playbackState.ayahPlayCount)}/${playbackState.ayahPlayCount}"
      } else {
        ReelsAudioControls.formatLearningCount(playbackState.ayahPlayCount)
      }
      val rangeSummaryVal = if (playbackState.isActive && playbackState.rangePlayCount > 1) {
        "${playbackState.currentRangePlayIndex.coerceIn(1, playbackState.rangePlayCount)}/${playbackState.rangePlayCount}"
      } else {
        ReelsAudioControls.formatLearningCount(playbackState.rangePlayCount)
      }
      val ayahSummaryStr = if (playbackState.ayahPlayCount != 1) {
        stringResource(R.string.reels_learning_summary_ayah, ayahSummaryVal)
      } else {
        ""
      }
      val rangeSummaryStr = if (playbackState.rangePlayCount != 1) {
        stringResource(R.string.reels_learning_summary_range, rangeSummaryVal)
      } else {
        ""
      }
      val pauseSummaryStr = when (playbackState.pauseMode) {
        RepeatPauseMode.SECONDS_2 -> stringResource(R.string.reels_learning_summary_pause_2s)
        RepeatPauseMode.SECONDS_5 -> stringResource(R.string.reels_learning_summary_pause_5s)
        RepeatPauseMode.MATCH_AYAH -> stringResource(R.string.reels_learning_pause_match)
        RepeatPauseMode.OFF -> ""
      }
      val learningParts = buildList {
        if (!playbackState.isContinuous) {
          add("${playbackState.rangeStartAyah}–${playbackState.rangeEndAyah}")
        }
        if (ayahSummaryStr.isNotEmpty()) {
          add(ayahSummaryStr)
        }
        if (rangeSummaryStr.isNotEmpty()) {
          add(rangeSummaryStr)
        }
        if (pauseSummaryStr.isNotEmpty()) {
          add(pauseSummaryStr)
        }
        if (hasSpeedCustom) {
          add(ReelsAudioControls.formatPlaybackSpeedLabel(playbackState.playbackSpeed))
        }
      }
      val learningSummary = sessionLabel ?: learningParts.joinToString(" · ")
      val reciteRemainingMs = playbackState.recitePauseRemainingMs
      val showReciteCountdown = reciteRemainingMs != null && reciteRemainingMs > 0L
      AnimatedVisibility(visible = learningSummary.isNotEmpty() || showReciteCountdown) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (learningSummary.isNotEmpty()) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0xFF197A5E).copy(alpha = 0.24f),
              border = BorderStroke(0.75.dp, Color(0xFFEBD08A).copy(alpha = 0.48f)),
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(
                  enabled = !guidedSession || onOpenSessionSettings != null,
                  onClick = if (guidedSession) onOpenSessionSettings ?: {} else onCycleRepeat
                )
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                if (guidedSession) {
                  Icon(sessionIcon, contentDescription = null, tint = Color(0xFFEBD08A), modifier = Modifier.size(12.dp))
                }
                Text(
                  text = learningSummary,
                  color = Color(0xFFEBD08A),
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis
                )
                if (guidedSession && onOpenSessionSettings != null) {
                  Icon(
                    Icons.Filled.Tune,
                    contentDescription = stringResource(R.string.reels_night_card_customize),
                    tint = Color(0xFFEBD08A),
                    modifier = Modifier.size(12.dp)
                  )
                }
              }
            }
          }
          if (showReciteCountdown) {
            val secs = (((reciteRemainingMs ?: 0L) + 999L) / 1000L).toInt().coerceAtLeast(1)
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0xFF7A5A16).copy(alpha = 0.85f),
              border = BorderStroke(0.75.dp, Color(0xFFEBD08A).copy(alpha = 0.85f)),
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onSkipRecitePause)
            ) {
              Text(
                text = stringResource(R.string.reels_learning_recite_countdown, secs),
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
      ) {
        val canGoPrev = guidedSession || displayAyah > 1 || prevSurah != null
        val canGoNext = guidedSession || displayAyah < surah.ayahCount || nextSurah != null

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

      // Row 2: 5 aligned compact controls (Active Reciter · Language · Background · Display · Size)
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

        VideoDockToolItem(
          icon = Icons.Filled.TextFormat,
          label = stringResource(R.string.reels_video_display_button),
          contentDescription = stringResource(R.string.reels_video_display_cd),
          iconTint = Color(0xFF80CBC4),
          labelColor = Color.White.copy(alpha = 0.88f),
          onClick = onOpenDisplay,
          modifier = Modifier.weight(0.8f)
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
private fun SilentFocusTopUtilityStrip(
  isSilentFocusMode: Boolean,
  onSetSilentFocusMode: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 2.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color.Black.copy(alpha = 0.50f),
      border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f))
    ) {
      Row(
        modifier = Modifier.padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        val modes = listOf(
          Triple(true, R.string.reels_focus_mode_silent, Icons.AutoMirrored.Filled.VolumeOff),
          Triple(false, R.string.reels_focus_mode_audio, Icons.AutoMirrored.Filled.VolumeUp)
        )
        modes.forEach { (silentOption, labelRes, modeIcon) ->
          val selected = isSilentFocusMode == silentOption
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) Color(0xFF0E5A47) else Color.Transparent,
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .clickable {
                if (!selected) {
                  onSetSilentFocusMode(silentOption)
                }
              }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(
                imageVector = modeIcon,
                contentDescription = null,
                tint = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(13.dp)
              )
              Text(
                text = stringResource(labelRes),
                color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TasbihAyahRingButton(
  sizeDp: androidx.compose.ui.unit.Dp,
  displayAyah: Int,
  totalAyahs: Int,
  isHifzAwaitingReveal: Boolean,
  enabled: Boolean,
  fillAlpha: Float,
  onClick: () -> Unit
) {
  val progressFraction = (displayAyah.toFloat() / totalAyahs.coerceAtLeast(1).toFloat())
    .coerceIn(0f, 1f)
  val animatedSweep by animateFloatAsState(
    targetValue = progressFraction * 360f,
    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
    label = "tasbih_ring_sweep"
  )
  Box(
    modifier = Modifier
      .size(sizeDp)
      .clip(CircleShape)
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
      val strokePx = 3.2.dp.toPx()
      drawCircle(
        color = Color(0xFF121817).copy(alpha = fillAlpha),
        radius = size.minDimension / 2f
      )
      drawArc(
        color = Color.White.copy(alpha = 0.16f),
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        style = Stroke(width = strokePx, cap = StrokeCap.Round)
      )
      drawArc(
        color = if (isHifzAwaitingReveal) Color(0xFFEBD08A) else Color(0xFF25A180),
        startAngle = -90f,
        sweepAngle = animatedSweep,
        useCenter = false,
        style = Stroke(width = strokePx, cap = StrokeCap.Round)
      )
    }
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      if (isHifzAwaitingReveal) {
        Icon(
          imageVector = Icons.Filled.Visibility,
          contentDescription = stringResource(R.string.reels_focus_hifz_reveal_hint),
          tint = Color(0xFFEBD08A),
          modifier = Modifier.size(16.dp)
        )
        Text(
          text = stringResource(R.string.reels_focus_reveal_label),
          color = Color(0xFFEBD08A),
          fontSize = 8.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.4.sp
        )
      } else {
        Text(
          text = "$displayAyah",
          color = Color.White,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = "/ $totalAyahs",
          color = Color.White.copy(alpha = 0.72f),
          fontSize = 9.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }
  }
}

@Composable
private fun SilentFocusTasbihDock(
  surah: ReelsSurahInfo,
  prevSurah: ReelsSurahInfo?,
  nextSurah: ReelsSurahInfo?,
  displayAyah: Int,
  currentMushafPage: Int,
  activeKhatmahBlock: KhatmahBlock?,
  isHifzBlurEnabled: Boolean,
  isHifzAwaitingReveal: Boolean,
  showAppearancePopover: Boolean,
  activeTranslationLabel: String,
  hasTranslationPack: Boolean,
  arabicTextSizeSp: Int,
  onToggleAppearancePopover: () -> Unit,
  onOpenTranslations: () -> Unit,
  onOpenBackdropPicker: () -> Unit,
  onAdjustTextSizeDelta: (Int) -> Unit,
  /** A split long ayah has parts before / after the one showing (they come before other ayahs). */
  hasPreviousPart: Boolean = false,
  hasNextPart: Boolean = false,
  onOpenDisplay: () -> Unit = {},
  onPrevious: () -> Unit,
  onNextOrReveal: () -> Unit,
  onToggleHifzBlur: () -> Unit,
  onMarkKhatmahBlockDone: (KhatmahBlock) -> Unit
) {
  val canGoPrev = hasPreviousPart || displayAyah > 1 || prevSurah != null
  val canGoNext = hasNextPart || displayAyah < surah.ayahCount || nextSurah != null

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    if (activeKhatmahBlock != null && currentMushafPage == activeKhatmahBlock.endPage) {
      val slotName = if (activeKhatmahBlock.prayerSlot != null) {
        activeKhatmahBlock.prayerSlot.name.lowercase().replaceFirstChar { it.uppercase() }
      } else {
        stringResource(R.string.reels_khatmah_daily_block)
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFF0E5A47),
        border = BorderStroke(0.8.dp, Color(0xFF80CBC4).copy(alpha = 0.65f)),
        modifier = Modifier
          .clip(RoundedCornerShape(999.dp))
          .clickable { onMarkKhatmahBlockDone(activeKhatmahBlock) }
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(14.dp)
          )
          Text(
            text = stringResource(
              R.string.reels_khatmah_reader_finish_block,
              slotName,
              "p. ${activeKhatmahBlock.resumePage}–${activeKhatmahBlock.endPage}"
            ),
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }

    AnimatedVisibility(
      visible = showAppearancePopover,
      enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 3 },
      exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 3 }
    ) {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.78f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.Top
        ) {
          VideoDockToolItem(
            icon = Icons.Filled.Translate,
            label = activeTranslationLabel,
            contentDescription = stringResource(R.string.reels_video_mode_change_translator),
            iconTint = if (hasTranslationPack) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.72f),
            labelColor = Color.White.copy(alpha = 0.88f),
            onClick = onOpenTranslations,
            modifier = Modifier.weight(1f)
          )

          VideoDockToolItem(
            icon = Icons.Filled.Wallpaper,
            label = stringResource(R.string.reels_video_mode_backdrop_button),
            contentDescription = stringResource(R.string.reels_video_mode_backdrop_title),
            iconTint = Color(0xFFEBD08A),
            labelColor = Color.White.copy(alpha = 0.88f),
            onClick = onOpenBackdropPicker,
            modifier = Modifier.weight(1f)
          )

          VideoDockToolItem(
            icon = Icons.Filled.TextFormat,
            label = stringResource(R.string.reels_video_display_button),
            contentDescription = stringResource(R.string.reels_video_display_cd),
            iconTint = Color(0xFF80CBC4),
            labelColor = Color.White.copy(alpha = 0.88f),
            onClick = onOpenDisplay,
            modifier = Modifier.weight(1f)
          )

          VideoDockTextSizeControl(
            arabicTextSizeSp = arabicTextSizeSp,
            onAdjustTextSizeDelta = onAdjustTextSizeDelta,
            modifier = Modifier.weight(1.15f)
          )
        }
      }
    }

    // Slim Floating Pill: [‹ Prev] · ( Ayah / Total ) · [Hifz Eye] · [Aa]
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color.Black.copy(alpha = 0.62f),
      border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f))
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = CircleShape,
          color = Color.White.copy(alpha = 0.08f),
          border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.20f)),
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = canGoPrev, onClick = onPrevious)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.SkipPrevious,
              contentDescription = stringResource(R.string.reels_audio_prev_ayah),
              tint = if (canGoPrev) Color.White else Color.White.copy(alpha = 0.32f),
              modifier = Modifier.size(20.dp)
            )
          }
        }

        TasbihAyahRingButton(
          sizeDp = 54.dp,
          displayAyah = displayAyah,
          totalAyahs = surah.ayahCount,
          isHifzAwaitingReveal = isHifzAwaitingReveal,
          enabled = isHifzAwaitingReveal || canGoNext,
          fillAlpha = 0.72f,
          onClick = onNextOrReveal
        )

        Surface(
          shape = CircleShape,
          color = if (isHifzBlurEnabled) Color(0xFF0E5A47).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.08f),
          border = BorderStroke(
            0.75.dp,
            if (isHifzBlurEnabled) Color(0xFF80CBC4).copy(alpha = 0.75f) else Color.White.copy(alpha = 0.20f)
          ),
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggleHifzBlur)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isHifzBlurEnabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
              contentDescription = stringResource(R.string.reels_focus_hifz_label),
              tint = if (isHifzBlurEnabled) Color(0xFFFFE082) else Color.White.copy(alpha = 0.88f),
              modifier = Modifier.size(18.dp)
            )
          }
        }

        val appearanceCd = stringResource(R.string.reels_focus_appearance_cd)
        Surface(
          shape = CircleShape,
          color = if (showAppearancePopover) Color(0xFF0E5A47).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.08f),
          border = BorderStroke(
            0.75.dp,
            if (showAppearancePopover) Color(0xFF80CBC4).copy(alpha = 0.75f) else Color.White.copy(alpha = 0.20f)
          ),
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggleAppearancePopover)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "Aa",
              color = if (showAppearancePopover) Color.White else Color.White.copy(alpha = 0.90f),
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.semantics {
                contentDescription = appearanceCd
              }
            )
          }
        }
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
      .widthIn(min = 46.dp)
      .height(40.dp)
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
          fontSize = 8.5.sp,
          lineHeight = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
/** Which part of a split ayah is showing. */
@Composable
private fun VideoAyahPartDots(count: Int, current: Int, activeColor: Color, modifier: Modifier = Modifier) {
  val description = stringResource(R.string.reels_video_part_cd, current + 1, count)
  Row(
    modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    repeat(count) { index ->
      val width by animateDpAsState(if (index == current) 16.dp else 6.dp, label = "part_dot_width")
      Box(
        modifier = Modifier
          .size(width = width, height = 6.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(if (index == current) activeColor else Color.White.copy(alpha = 0.35f))
      )
    }
  }
}

/** Video Mode "Display" (iOS VQVideoDisplaySheet): the same rows as Settings › Reading › Video Mode. */
@Composable
private fun VideoModeDisplaySheet(
  highlightOn: Boolean,
  highlightColor: ReelsWordHighlightColor,
  splitLongAyahs: Boolean,
  onHighlightOn: (Boolean) -> Unit,
  onHighlightColor: (ReelsWordHighlightColor) -> Unit,
  onSplitLongAyahs: (Boolean) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalReelsPalette.current
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = palette.cardSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
    ) {
      Text(
        text = stringResource(R.string.reels_video_display_button),
        color = palette.textPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 12.dp)
      )
      ReelsVideoDisplayRows(
        highlightOn = highlightOn,
        highlightColor = highlightColor,
        splitLongAyahs = splitLongAyahs,
        onHighlightOn = onHighlightOn,
        onHighlightColor = onHighlightColor,
        onSplitLongAyahs = onSplitLongAyahs
      )
    }
  }
}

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
                  checkedThumbColor = palette.onAccentFill,
                  checkedTrackColor = palette.accentFill,
                  checkedBorderColor = palette.activeBorder,
                  uncheckedThumbColor = palette.textSecondary,
                  uncheckedTrackColor = if (palette.isDark) palette.background else palette.cardSurface,
                  uncheckedBorderColor = palette.cardStroke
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

/** Untouched this long while reciting, Video Mode hides its controls (a tap brings them back). */
private const val VIDEO_CONTROLS_AUTO_HIDE_MS = 4_000L
