package com.hisnulmuslimdua.reels

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.quran.mobile.feature.sharestudio.AyahCardArabicFont
import com.quran.mobile.feature.sharestudio.AyahCardAspectRatio
import com.quran.mobile.feature.sharestudio.AyahCardBitmapRenderer
import com.quran.mobile.feature.sharestudio.AyahCardTextColorScheme
import com.quran.mobile.feature.sharestudio.AyahCardTheme
import com.quran.mobile.feature.sharestudio.AyahShareCardData
import com.quran.mobile.feature.sharestudio.AyahVideoExporter
import com.quran.mobile.feature.sharestudio.GeneratedVideoLibrary
import com.quran.mobile.feature.sharestudio.LoopingBackgroundVideoView
import com.quran.mobile.feature.sharestudio.R as ShareStudioR
import com.quran.mobile.feature.sharestudio.RemoteAyahBackgroundItem
import com.quran.mobile.feature.sharestudio.RemoteBackgroundRepository
import com.quran.mobile.feature.sharestudio.ShareAyahImageActivity
import com.quran.mobile.feature.sharestudio.SharePreviewPlaybackPolicy
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import com.quran.mobile.feature.sharestudio.VideoExportAction
import com.quran.mobile.feature.sharestudio.VideoExportCoordinator
import com.quran.mobile.feature.sharestudio.VideoExportEvent
import com.quran.mobile.feature.sharestudio.VideoExportJobState
import com.quran.mobile.feature.sharestudio.VideoExportRequest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

data class PreviewLaunchTarget(
  val entry: ReelsDailyVerseEntry,
  val requestId: Long
)

@Composable
fun PreviewTabScreen(
  isTabActive: Boolean,
  surahs: List<ReelsSurahInfo>,
  catalog: List<ReelsTranslationItem>,
  dailyVerseFeed: ReelsDailyVerseFeed,
  dataRevision: Int,
  styleRevision: Int = 0,
  shuffleSeed: Int = 0,
  pendingLaunchTarget: PreviewLaunchTarget? = null,
  onConsumePendingLaunchTarget: () -> Unit = {},
  onOpenAudioManager: () -> Unit = {},
  onOpenSurah: (ReelsSurahInfo, Int?) -> Unit
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()

  val deps = remember(context) {
    (context.applicationContext as? ShareStudioHost)?.shareStudioDependencies
      ?: ReelsShareStudioDependencies(
        appContext = context.applicationContext,
        okHttpClient = OkHttpClient()
      )
  }
  val availableQaris = remember(deps) { deps.getAvailableQaris() }
  val defaultQariId = remember(context) { ReelsPreferences.getDefaultQariId(context) }
  var previewOverrideQariId by remember(context, availableQaris) {
    mutableStateOf(ReelsPreferences.getPreviewQariOverrideId(context))
  }
  val isAutoQariMode = previewOverrideQariId == null

  var selectedTopicName by rememberSaveable { mutableStateOf(ForYouTopic.CURATED.name) }
  val selectedTopic = remember(selectedTopicName) {
    runCatching { ForYouTopic.valueOf(selectedTopicName) }.getOrDefault(ForYouTopic.CURATED)
  }
  val effectiveShuffleSeed = rememberSaveable(shuffleSeed) {
    if (shuffleSeed > 0) shuffleSeed else ForYouReelsCatalog.nextSessionShuffleSeed()
  }
  var showTopicMenu by remember { mutableStateOf(false) }
  var showReciterSheet by remember { mutableStateOf(false) }

  var highlightWordsEnabled by remember {
    mutableStateOf(ReelsPreferences.isWordByWordHighlightEnabled(context))
  }
  var isLifecycleResumed by remember {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.Event.ON_RESUME.targetState))
  }
  var isLifecycleStarted by remember {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.Event.ON_START.targetState))
  }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> isLifecycleStarted = true
        Lifecycle.Event.ON_RESUME -> {
          isLifecycleStarted = true
          isLifecycleResumed = true
          highlightWordsEnabled = ReelsPreferences.isWordByWordHighlightEnabled(context)
        }
        Lifecycle.Event.ON_PAUSE -> isLifecycleResumed = false
        Lifecycle.Event.ON_STOP -> isLifecycleStarted = false
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      VideoExportCoordinator.setGenerationScreenVisible("preview", false)
    }
  }
  LaunchedEffect(isTabActive, isLifecycleStarted) {
    VideoExportCoordinator.setGenerationScreenVisible("preview", isTabActive && isLifecycleStarted)
  }
  LaunchedEffect(isTabActive, styleRevision) {
    highlightWordsEnabled = ReelsPreferences.isWordByWordHighlightEnabled(context)
  }

  var injectedLaunchEntry by remember { mutableStateOf<ReelsDailyVerseEntry?>(null) }

  val entries = remember(surahs, dailyVerseFeed, selectedTopic, effectiveShuffleSeed, injectedLaunchEntry) {
    ForYouReelsCatalog.buildFeed(
      surahs = surahs,
      dailyVerseFeed = dailyVerseFeed,
      topic = selectedTopic,
      shuffleSeed = effectiveShuffleSeed,
      fallbackTargetEntry = injectedLaunchEntry
    )
  }

  val bgRepository = remember(context) { RemoteBackgroundRepository(context) }
  // Loads that failed offline key on this and run again when the connection is back.
  val isOnline by rememberReelsOnline()
  var catalogItems by remember { mutableStateOf<List<RemoteAyahBackgroundItem>>(emptyList()) }
  var cachedVideoIds by remember { mutableStateOf<Set<String>>(emptySet()) }

  LaunchedEffect(bgRepository, isOnline) {
    if (catalogItems.isNotEmpty() && !isOnline) return@LaunchedEffect
    val cachedPair = withContext(Dispatchers.IO) {
      val items = bgRepository.cachedCatalogItems()
      val vidIds = if (items.isNotEmpty()) bgRepository.filterCachedVideoIds(items) else emptySet()
      items to vidIds
    }
    if (cachedPair.first.isNotEmpty()) {
      catalogItems = cachedPair.first
      cachedVideoIds = cachedPair.second
    }
    runCatching { bgRepository.fetchCatalog() }.getOrNull()?.let { fresh ->
      val vidIds = withContext(Dispatchers.IO) { bgRepository.filterCachedVideoIds(fresh) }
      catalogItems = fresh
      cachedVideoIds = vidIds
    }
  }

  val audioController = remember(context, deps) { PreviewAudioController(context, deps) }
  val audioState by audioController.state.collectAsState()
  var userOverrodeMuteInSession by remember { mutableStateOf(false) }
  LaunchedEffect(audioController, isLifecycleResumed) {
    if (isLifecycleResumed && !userOverrodeMuteInSession) {
      val shouldMute = SharePreviewPlaybackPolicy.shouldStartPreviewMuted(
        context = context,
        savedUserMuted = ReelsPreferences.isPreviewMuted(context)
      )
      audioController.setMuted(shouldMute)
    }
  }
  DisposableEffect(context, isTabActive, isLifecycleResumed, audioController) {
    val hostActivity = context as? ReelsMainActivity
    if (hostActivity != null && isTabActive && isLifecycleResumed) {
      hostActivity.onPreviewVolumeUpAction = {
        if (audioController.state.value.isMuted) {
          userOverrodeMuteInSession = true
          ReelsPreferences.setPreviewMuted(context, false)
          audioController.setMuted(false)
        }
      }
    }
    onDispose {
      if (hostActivity != null && isTabActive && isLifecycleResumed) {
        hostActivity.onPreviewVolumeUpAction = null
      }
    }
  }
  var loopMode by remember(context) {
    mutableStateOf(ReelsPreferences.getPreviewLoopMode(context))
  }
  var showTranslationEnabled by remember(context) {
    mutableStateOf(ReelsPreferences.isPreviewTranslationEnabled(context))
  }
  val bookmarksSnapshot by ReelsBookmarksStore.observe(context).collectAsState()
  var quickSaveBannerTarget by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
  var tagPickerEntry by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
  var isHoldingCleanView by remember { mutableStateOf(false) }
  LaunchedEffect(audioController, loopMode) {
    audioController.setLoopMode(loopMode)
  }

  DisposableEffect(audioController) {
    onDispose { audioController.stopAndRelease() }
  }

  val virtualPageCount = remember(entries) {
    if (entries.isEmpty()) 0 else entries.size * 20
  }
  val pagerState = rememberPagerState(
    initialPage = 0,
    pageCount = { virtualPageCount }
  )

  val activeEntry: ForYouReelEntry? = remember(entries, pagerState.currentPage) {
    if (entries.isEmpty()) null else entries[pagerState.currentPage % entries.size]
  }
  val activeQari: ShareStudioQari? = remember(
    availableQaris,
    previewOverrideQariId,
    activeEntry?.qariId,
    defaultQariId
  ) {
    ForYouReelsCatalog.pickQariForEntry(
      availableQaris = availableQaris,
      overrideQariId = previewOverrideQariId,
      entryQariId = activeEntry?.qariId,
      defaultQariId = defaultQariId,
      fallbackQari = ::availableQariFallback
    )
  }
  val activePageKey = activeEntry?.let { "${pagerState.currentPage}_${it.key}" }
  val activeIsBuffering = activePageKey != null && audioState.activeKey == activePageKey && audioState.isBuffering
  val activeIsPlaying = activePageKey != null && audioState.activeKey == activePageKey && audioState.isPlaying
  val activeBackground: RemoteAyahBackgroundItem? = remember(
    pagerState.currentPage,
    activeEntry?.backgroundId,
    catalogItems,
    cachedVideoIds
  ) {
    ForYouReelsCatalog.pickBackgroundForIndex(
      index = pagerState.currentPage,
      catalogItems = catalogItems,
      cachedVideoIds = cachedVideoIds,
      preferredBackgroundId = activeEntry?.backgroundId
    )
  }

  var quickSharePrepJob by remember { mutableStateOf<Job?>(null) }
  var activeQuickShareJobId by rememberSaveable { mutableStateOf<String?>(null) }
  val latestActiveQuickShareJobId by rememberUpdatedState(activeQuickShareJobId)
  var promptedQuickShareNotifPerm by rememberSaveable { mutableStateOf(false) }
  val quickShareNotifLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) {}
  val exportCoordinatorState by VideoExportCoordinator.state.collectAsState()
  val activeQuickShareJob = (exportCoordinatorState as? VideoExportJobState.Running)?.takeIf {
    it.jobId == activeQuickShareJobId && !it.isBackgrounded
  }
  val quickShareStatus = activeQuickShareJob?.statusText
    ?: if (quickSharePrepJob != null) context.getString(R.string.reels_preview_preparing_video) else null
  val quickSharePercent = activeQuickShareJob?.percent
  val isQuickSharing = quickSharePrepJob != null || activeQuickShareJob != null

  LaunchedEffect(isTabActive, exportCoordinatorState) {
    val currentId = activeQuickShareJobId
    if (currentId != null && !VideoExportCoordinator.isJobActiveOrQueued(currentId)) {
      activeQuickShareJobId = null
    }
  }

  LaunchedEffect(Unit) {
    VideoExportCoordinator.events.collect { event ->
      when (event) {
        is VideoExportEvent.Completed -> {
          if (event.jobId == latestActiveQuickShareJobId) {
            activeQuickShareJobId = null
            if (!event.wasBackgrounded) {
              val sendIntent = GeneratedVideoLibrary.buildShareIntent(
                context = context,
                item = event.item,
                captionText = event.shareCaptionText
              )
              if (sendIntent != null) {
                context.startActivity(
                  Intent.createChooser(sendIntent, context.getString(R.string.reels_preview_share))
                )
              }
            }
          }
        }
        is VideoExportEvent.Failed -> {
          if (event.jobId == latestActiveQuickShareJobId) {
            activeQuickShareJobId = null
            if (!event.wasBackgrounded) {
              Toast.makeText(
                context,
                context.getString(R.string.reels_preview_share_error, event.message),
                Toast.LENGTH_LONG
              ).show()
            }
          }
        }
        is VideoExportEvent.Cancelled -> {
          if (event.jobId == latestActiveQuickShareJobId) {
            activeQuickShareJobId = null
          }
        }
      }
    }
  }

  val settledActivePage by remember {
    derivedStateOf {
      if (pagerState.isScrollInProgress) -1 else pagerState.settledPage
    }
  }

  val videoPlaybackAllowed = isTabActive && isLifecycleResumed && !showReciterSheet && tagPickerEntry == null
  LaunchedEffect(quickSaveBannerTarget) {
    if (quickSaveBannerTarget != null) {
      kotlinx.coroutines.delay(3_500L)
      quickSaveBannerTarget = null
    }
  }
  val audioPlaybackAllowed = videoPlaybackAllowed && !isQuickSharing && pendingLaunchTarget == null
  LaunchedEffect(audioPlaybackAllowed) {
    audioController.setPlaybackWindowActive(audioPlaybackAllowed)
  }

  var dragHintStartPage by remember { mutableStateOf<Int?>(null) }
  var dragGestureCaptured by remember { mutableStateOf(false) }
  var dragObservedScroll by remember { mutableStateOf(false) }

  val latestLoopMode by rememberUpdatedState(loopMode)
  val latestPlaybackAllowed by rememberUpdatedState(audioPlaybackAllowed)
  val latestActiveEntry by rememberUpdatedState(activeEntry)
  val latestActivePageKey by rememberUpdatedState(activePageKey)

  val userSwipeHintConnection = remember(audioController, pagerState) {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f && !dragGestureCaptured) {
          dragGestureCaptured = true
          dragObservedScroll = false
          val curKey = latestActivePageKey
          val curAudio = audioController.state.value
          val progress = audioController.playbackProgress.value
          dragHintStartPage = if (
            curKey != null &&
            curAudio.activeKey == curKey &&
            curAudio.isPlaying &&
            !curAudio.isPausedByUser &&
            !curAudio.isMuted &&
            progress < 0.96f
          ) {
            pagerState.currentPage
          } else {
            null
          }
        }
        return Offset.Zero
      }
    }
  }

  LaunchedEffect(pendingLaunchTarget, selectedTopic, entries) {
    val target = pendingLaunchTarget ?: return@LaunchedEffect
    if (selectedTopic != ForYouTopic.CURATED) {
      selectedTopicName = ForYouTopic.CURATED.name
      return@LaunchedEffect
    }
    val targetIndex = ForYouReelsCatalog.findEntryIndex(entries, target.entry)
    if (targetIndex < 0) {
      if (injectedLaunchEntry != target.entry) {
        injectedLaunchEntry = target.entry
        return@LaunchedEffect
      }
      onConsumePendingLaunchTarget()
      return@LaunchedEffect
    }
    if (pagerState.currentPage != targetIndex) {
      dragHintStartPage = null
      dragGestureCaptured = false
      dragObservedScroll = false
      pagerState.scrollToPage(targetIndex)
    }
    onConsumePendingLaunchTarget()
  }

  LaunchedEffect(pagerState) {
    snapshotFlow { Triple(pagerState.currentPage, pagerState.isScrollInProgress, dragHintStartPage) }
      .collect { (pageNow, scrolling, startPage) ->
        if (scrolling && !dragObservedScroll) {
          dragObservedScroll = true
        }
        if (startPage != null && pageNow != startPage) {
          dragHintStartPage = null
          dragGestureCaptured = false
          dragObservedScroll = false
          if (ReelsPreferences.consumePreviewMidAyahSwipeHintIfEligible(context)) {
            Toast.makeText(
              context,
              R.string.reels_preview_mid_ayah_swipe_hint,
              Toast.LENGTH_SHORT
            ).show()
          }
        } else if (dragObservedScroll && !scrolling) {
          dragHintStartPage = null
          dragGestureCaptured = false
          dragObservedScroll = false
        } else if (!scrolling && dragGestureCaptured && startPage == null) {
          dragGestureCaptured = false
        }
      }
  }

  LaunchedEffect(audioController, virtualPageCount) {
    audioController.rangeCompletedEvents.collect { completedKey ->
      val entry = latestActiveEntry ?: return@collect
      val expectedKey = "${pagerState.currentPage}_${entry.key}"
      if (latestLoopMode != PreviewLoopMode.LOOP_INFINITE &&
        latestPlaybackAllowed &&
        completedKey == expectedKey &&
        !pagerState.isScrollInProgress &&
        pagerState.currentPage + 1 < virtualPageCount
      ) {
        dragHintStartPage = null
        dragGestureCaptured = false
        dragObservedScroll = false
        pagerState.animateScrollToPage(pagerState.currentPage + 1)
      }
    }
  }

  // Background prefetch of next card's video + poster + ayah cards once pager settles
  var inFlightPrefetch by remember { mutableStateOf<Pair<String, Job>?>(null) }
  LaunchedEffect(
    settledActivePage,
    activeBackground?.id,
    entries,
    catalogItems,
    videoPlaybackAllowed
  ) {
    val page = settledActivePage
    if (!videoPlaybackAllowed || page < 0 || entries.isEmpty() || catalogItems.isEmpty()) {
      inFlightPrefetch?.second?.cancel()
      inFlightPrefetch = null
      return@LaunchedEffect
    }
    val curBg = activeBackground
    val existing = inFlightPrefetch
    if (existing != null && existing.first != curBg?.id) {
      existing.second.cancel()
      inFlightPrefetch = null
    }
    delay(100L)
    // Download current page video concurrently so upcoming posters/cards/next video prefetch in parallel
    if (curBg != null && !curBg.videoUrl.isNullOrBlank()) {
      val curUrl = curBg.videoUrl!!
      val curCacheKey = "vid_${curBg.id}"
      scope.launch {
        bgRepository.loadVideo(url = curUrl, cacheKey = curCacheKey)
      }
    }
    // Prefetch upcoming 3 poster thumbnails & 2 Ayah cards in parallel; stream next page's MP4
    val upcomingOffsets = listOf(1, 2, 3)
    for (offset in upcomingOffsets) {
      val targetPage = page + offset
      if (targetPage >= virtualPageCount) break
      val upcomingEntry = entries[targetPage % entries.size]
      if (offset <= 2) {
        val cacheKey = "${dataRevision}_${upcomingEntry.key}"
        if (previewCardDataCache.get(cacheKey) == null) {
          scope.launch(Dispatchers.IO) {
            runCatching {
              ReelsQuranRepository.buildShareCardDataForRange(
                context = context,
                sura = upcomingEntry.sura,
                startAyah = upcomingEntry.startAyah,
                endAyah = upcomingEntry.endAyah,
                catalog = catalog
              )
            }.getOrNull()?.let { loaded ->
              previewCardDataCache.put(cacheKey, loaded)
            }
          }
        }
      }
      val upcomingBg = ForYouReelsCatalog.pickBackgroundForIndex(
        index = targetPage,
        catalogItems = catalogItems,
        cachedVideoIds = cachedVideoIds,
        preferredBackgroundId = upcomingEntry.backgroundId
      )
      if (upcomingBg != null) {
        val posterUrl = upcomingBg.imageUrl.ifBlank { upcomingBg.thumbnailUrl }
        val posterKey = if (upcomingBg.imageUrl.isNotBlank()) "full_${upcomingBg.id}" else "thumb_${upcomingBg.id}"
        if (posterUrl.isNotBlank() && bgRepository.getCachedBitmap(posterKey) == null) {
          scope.launch {
            bgRepository.loadImage(url = posterUrl, cacheKey = posterKey)
          }
        }
        if (offset == 1 && !upcomingBg.videoUrl.isNullOrBlank() && inFlightPrefetch?.first != upcomingBg.id) {
          val nextVideoUrl = upcomingBg.videoUrl!!
          val job = scope.launch {
            bgRepository.loadVideo(url = nextVideoUrl, cacheKey = "vid_${upcomingBg.id}")
          }
          inFlightPrefetch = upcomingBg.id to job
        }
      }
    }
  }

  // Targeted background prefetch of upcoming curated Qari timing DBs after active reel finishes buffering
  LaunchedEffect(
    settledActivePage,
    entries,
    previewOverrideQariId,
    defaultQariId,
    videoPlaybackAllowed,
    activeIsBuffering
  ) {
    val page = settledActivePage
    if (!videoPlaybackAllowed ||
      activeIsBuffering ||
      page < 0 ||
      entries.isEmpty() ||
      previewOverrideQariId != null
    ) {
      return@LaunchedEffect
    }
    delay(200L)
    val upcomingQaris = ForYouReelsCatalog.collectUpcomingQarisForPrefetch(
      settledPage = page,
      virtualPageCount = virtualPageCount,
      entries = entries,
      availableQaris = availableQaris,
      overrideQariId = null,
      defaultQariId = defaultQariId,
      fallbackQari = ::availableQariFallback
    )
    for (qari in upcomingQaris) {
      ensureActive()
      audioController.prefetchTimingDatabase(qari)
    }
  }

  LaunchedEffect(
    settledActivePage,
    entries,
    previewOverrideQariId,
    defaultQariId,
    audioPlaybackAllowed,
    isOnline
  ) {
    val page = settledActivePage
    if (!audioPlaybackAllowed || page < 0 || entries.isEmpty()) return@LaunchedEffect
    delay(60L)
    val entry = entries[page % entries.size]
    val qari = ForYouReelsCatalog.pickQariForEntry(
      availableQaris = availableQaris,
      overrideQariId = previewOverrideQariId,
      entryQariId = entry.qariId,
      defaultQariId = defaultQariId,
      fallbackQari = ::availableQariFallback
    ) ?: return@LaunchedEffect
    val pageKey = "${page}_${entry.key}"
    audioController.playSelection(
      key = pageKey,
      qari = qari,
      sura = entry.sura,
      startAyah = entry.startAyah,
      endAyah = entry.endAyah
    )
  }

  // Track current page verse card data so bottom action bar acts directly on what user sees
  var activeCardData by remember { mutableStateOf<AyahShareCardData?>(null) }
  LaunchedEffect(activeEntry?.key, dataRevision, catalog) {
    val entry = activeEntry
    if (entry == null) {
      activeCardData = null
      return@LaunchedEffect
    }
    val cacheKey = "${dataRevision}_${entry.key}"
    val cached = previewCardDataCache.get(cacheKey)
    if (cached != null) {
      activeCardData = cached
      return@LaunchedEffect
    }
    val loaded = withContext(Dispatchers.IO) {
      ReelsQuranRepository.buildShareCardDataForRange(
        context = context,
        sura = entry.sura,
        startAyah = entry.startAyah,
        endAyah = entry.endAyah,
        catalog = catalog
      )
    }
    previewCardDataCache.put(cacheKey, loaded)
    activeCardData = loaded
  }

  val activeSurahInfo = remember(surahs, activeEntry?.sura) {
    val targetSura = activeEntry?.sura ?: return@remember null
    surahs.firstOrNull { it.number == targetSura }
  }

  val startQuickShareVideo: () -> Unit = {
    val cardData = activeCardData
    val entry = activeEntry
    val qari = activeQari
    if (cardData != null && entry != null && qari != null && quickSharePrepJob == null && activeQuickShareJob == null) {
      audioController.setPlaybackWindowActive(false)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !promptedQuickShareNotifPerm &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
      ) {
        promptedQuickShareNotifPerm = true
        runCatching { quickShareNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
      }
      val bg = activeBackground
      val showTrans = showTranslationEnabled
      val shouldHighlightWords = highlightWordsEnabled && deps.supportsWordHighlight(qari.id)
      quickSharePrepJob = scope.launch {
        try {
          val segment = withContext(Dispatchers.IO) {
            val exporter = AyahVideoExporter(context)
            audioController.resolveSegmentForQuickExport(
              qari = qari,
              sura = entry.sura,
              startAyah = entry.startAyah,
              endAyah = entry.endAyah,
              exporter = exporter
            )
          }
          val jobId = UUID.randomUUID().toString()
          val photoUrl = if (bg?.videoUrl.isNullOrBlank()) {
            bg?.imageUrl?.ifBlank { bg.thumbnailUrl }
          } else {
            null
          }
          val photoCacheKey = if (!photoUrl.isNullOrBlank() && bg != null) {
            if (bg.imageUrl.isNotBlank()) "full_${bg.id}" else "thumb_${bg.id}"
          } else {
            null
          }
          val milestoneSnap = RecitationMilestoneTracker.currentSnapshot(context)
          val request = VideoExportRequest(
            jobId = jobId,
            sourceTag = "preview",
            action = VideoExportAction.SHARE_AND_ARCHIVE,
            cardData = cardData,
            isKannada = cardData.isKannada,
            qariId = qari.id,
            qariName = qari.name,
            theme = AyahCardTheme.EMERALD,
            aspectRatio = AyahCardAspectRatio.STORY,
            arabicFont = AyahCardArabicFont.UTHMANIC,
            textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
            fontSizeScale = 1.0f,
            showArabic = true,
            showTranslation = showTrans,
            showFootnotes = false,
            syncMultiAyahSlides = cardData.ayahSlides.size > 1,
            highlightWords = shouldHighlightWords,
            backgroundVideoUrl = bg?.videoUrl?.takeIf { it.isNotBlank() },
            backgroundVideoCacheKey = bg?.takeIf { !it.videoUrl.isNullOrBlank() }?.let { "vid_${it.id}" },
            backgroundPhotoUrl = photoUrl,
            backgroundPhotoCacheKey = photoCacheKey,
            preResolvedAudioSegment = segment,
            shareCaptionText = AyahCardBitmapRenderer.SHARE_URL,
            // Quick share always ends on the App End Card (QR, store badges, link), so the verse
            // frames carry only the light Minimal Credit, as in the Studio.
            watermarkMode = milestoneSnap.effectiveWatermarkMode.takeUnless {
              it == com.quran.mobile.feature.sharestudio.AyahCardWatermarkMode.FULL_BADGE
            } ?: com.quran.mobile.feature.sharestudio.AyahCardWatermarkMode.MINIMAL_TEXT
          )
          activeQuickShareJobId = jobId
          VideoExportCoordinator.enqueue(context, request)
        } catch (ce: CancellationException) {
          throw ce
        } catch (t: Throwable) {
          val reason = t.message?.takeIf { it.isNotBlank() } ?: "error"
          Toast.makeText(
            context,
            context.getString(R.string.reels_preview_share_error, reason),
            Toast.LENGTH_LONG
          ).show()
        } finally {
          quickSharePrepJob = null
        }
      }
    }
  }

  val openEditStudio: () -> Unit = {
    activeCardData?.let { data ->
      context.startActivity(
        ShareAyahImageActivity.createIntent(
          context = context,
          data = data,
          isVideoMode = activeBackground?.videoUrl != null,
          initialQariId = activeQari?.id,
          initialBackgroundId = activeBackground?.id
        )
      )
    }
  }

  val openActiveSurah: () -> Unit = {
    val surah = activeSurahInfo
    if (surah != null && activeEntry != null) {
      val ayah = activeEntry.startAyah
      audioController.setPlaybackWindowActive(false)
      onOpenSurah(surah, ayah)
    }
  }

  val activeSlideList = activeCardData?.ayahSlides.orEmpty()
  val activeSlideIdx = remember(activeSlideList, audioState.currentAyah, activePageKey) {
    val currentNum = if (activePageKey != null && audioState.activeKey == activePageKey) {
      audioState.currentAyah
    } else {
      activeEntry?.startAyah ?: 1
    }
    val idx = activeSlideList.indexOfFirst { it.ayah == currentNum }
    if (idx >= 0) idx else 0
  }
  val cancelQuickShare: () -> Unit = {
    quickSharePrepJob?.cancel()
    quickSharePrepJob = null
    activeQuickShareJob?.let { VideoExportCoordinator.cancelJob(it.jobId) }
    activeQuickShareJobId = null
  }
  val backgroundQuickShare: () -> Unit = {
    activeQuickShareJob?.let { job ->
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
      ) {
        promptedQuickShareNotifPerm = true
        runCatching { quickShareNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
      }
      VideoExportCoordinator.moveToBackground(job.jobId)
      activeQuickShareJobId = null
      Toast.makeText(
        context,
        context.getString(ShareStudioR.string.share_export_bg_started),
        Toast.LENGTH_SHORT
      ).show()
    }
  }
  val onSelectTopic: (ForYouTopic) -> Unit = { topic ->
    selectedTopicName = topic.name
    showTopicMenu = false
    dragHintStartPage = null
    dragGestureCaptured = false
    dragObservedScroll = false
    scope.launch { pagerState.scrollToPage(0) }
  }
  val activeEntryIsSaved = activeEntry?.let { entry ->
    bookmarksSnapshot.items.any {
      it.sura == entry.sura && it.startAyah == entry.startAyah && it.endAyah == entry.endAyah
    }
  } == true
  val onSaveOrEditReel: () -> Unit = {
    val entry = activeEntry
    if (entry != null) {
      if (activeEntryIsSaved) {
        quickSaveBannerTarget = null
        tagPickerEntry = Triple(entry.sura, entry.startAyah, entry.endAyah)
      } else {
        ReelsBookmarksStore.quickToggleReadLater(context, entry.sura, entry.startAyah, entry.endAyah)
        quickSaveBannerTarget = Triple(entry.sura, entry.startAyah, entry.endAyah)
      }
    }
  }

  val onCycleLoopMode: () -> Unit = {
    val next = loopMode.next()
    loopMode = next
    ReelsPreferences.setPreviewLoopMode(context, next)
  }
  val onToggleTranslation: () -> Unit = {
    val next = !showTranslationEnabled
    showTranslationEnabled = next
    ReelsPreferences.setPreviewTranslationEnabled(context, next)
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF0A0E0C))
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      if (entries.isEmpty()) {
        CircularProgressIndicator(
          color = Color(0xFFEBD08A)
        )
      } else {
        VerticalPager(
          state = pagerState,
          beyondViewportPageCount = 2,
          flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapPositionalThreshold = 0.35f
          ),
          key = { page -> "${selectedTopic.name}_${effectiveShuffleSeed}_$page" },
          modifier = Modifier
            .fillMaxSize()
            .nestedScroll(userSwipeHintConnection)
        ) { pageIndex ->
          val entry = entries[pageIndex % entries.size]
          val bgItem = remember(pageIndex, entry.backgroundId, catalogItems, cachedVideoIds) {
            ForYouReelsCatalog.pickBackgroundForIndex(
              index = pageIndex,
              catalogItems = catalogItems,
              cachedVideoIds = cachedVideoIds,
              preferredBackgroundId = entry.backgroundId
            )
          }
          val isCurrentPage = pageIndex == pagerState.currentPage
          val isSettledVideoPage = pageIndex == settledActivePage
          val pageKey = "${pageIndex}_${entry.key}"
          val currentAyahForPage = if (isCurrentPage && audioState.activeKey == pageKey) {
            audioState.currentAyah
          } else {
            entry.startAyah
          }
          val currentWordForPage = if (
            highlightWordsEnabled &&
            isCurrentPage &&
            audioState.activeKey == pageKey &&
            audioState.isPlaying
          ) {
            audioState.activeWord
          } else {
            null
          }

          PreviewReelSurface(
            entry = entry,
            catalog = catalog,
            dataRevision = dataRevision,
            bgRepository = bgRepository,
            backgroundItem = bgItem,
            isActivePage = isCurrentPage,
            isVideoMountAllowed = isSettledVideoPage && videoPlaybackAllowed,
            isPlaybackAllowed = videoPlaybackAllowed,
            showTranslation = showTranslationEnabled,
            wordHighlightEnabled = highlightWordsEnabled,
            isPausedByUser = isCurrentPage && audioState.isPausedByUser,
            activeAyahNumber = currentAyahForPage,
            activeWord = currentWordForPage,
            onHoldCleanViewChanged = { held ->
              isHoldingCleanView = held
            },
            onTogglePause = {
              if (isCurrentPage) {
                audioController.toggleUserPause()
              }
            }
          )
        }
      }
    }

    FullscreenReelsOverlay(
      activeEntry = activeEntry,
      activeSurahInfo = activeSurahInfo,
      activeQariName = activeQari?.name,
      isAutoQariMode = isAutoQariMode,
      hasQaris = availableQaris.isNotEmpty(),
      selectedTopic = selectedTopic,
      showTopicMenu = showTopicMenu,
      loopMode = loopMode,
      currentLoopPass = audioState.currentLoopPass,
      showTranslation = showTranslationEnabled,
      isHoldingCleanView = isHoldingCleanView,
      isMuted = audioState.isMuted,
      isBuffering = activeIsBuffering,
      isPlaying = activeIsPlaying,
      slideIndex = activeSlideIdx,
      slideCount = activeSlideList.size,
      isQuickSharing = isQuickSharing,
      quickShareStatus = quickShareStatus,
      quickSharePercent = quickSharePercent,
      playbackProgressFlow = audioController.playbackProgress,
      actionsEnabled = activeCardData != null,
      canRead = activeSurahInfo != null && activeEntry != null,
      isSaved = activeEntryIsSaved,
      onOpenTopicMenu = { showTopicMenu = true },
      onDismissTopicMenu = { showTopicMenu = false },
      onSelectTopic = onSelectTopic,
      onToggleAutoNext = onCycleLoopMode,
      onToggleTranslation = onToggleTranslation,
      onToggleMuted = {
        val nextMuted = !audioState.isMuted
        userOverrodeMuteInSession = !nextMuted
        ReelsPreferences.setPreviewMuted(context, nextMuted)
        audioController.setMuted(nextMuted)
      },
      onOpenReciterSheet = { showReciterSheet = true },
      onCancelQuickShare = cancelQuickShare,
      onBackgroundQuickShare = if (activeQuickShareJob != null) backgroundQuickShare else null,
      onShare = startQuickShareVideo,
      onEdit = openEditStudio,
      onSave = onSaveOrEditReel,
      onRead = openActiveSurah,
      modifier = Modifier.fillMaxSize()
    )

    val bannerTarget = quickSaveBannerTarget
    if (bannerTarget != null) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xE00C1F19),
        border = BorderStroke(0.8.dp, Color(0xFFEBD08A).copy(alpha = 0.65f)),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 66.dp)
      ) {
        Row(
          modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            Icons.Filled.Bookmark,
            contentDescription = null,
            tint = Color(0xFFEBD08A),
            modifier = Modifier.size(14.dp)
          )
          Text(
            text = stringResource(R.string.reels_saved_tags_quick_saved_msg, "Read Later"),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
          )
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xFFEBD08A).copy(alpha = 0.22f),
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .clickable {
                quickSaveBannerTarget = null
                tagPickerEntry = bannerTarget
              }
          ) {
            Text(
              text = stringResource(R.string.reels_saved_tags_action_edit),
              color = Color(0xFFEBD08A),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
          }
        }
      }
    }
  }

  val pickerTarget = tagPickerEntry
  if (pickerTarget != null) {
    val surahName = surahs.firstOrNull { it.number == pickerTarget.first }?.name ?: "Surah ${pickerTarget.first}"
    ReelsTagPickerSheet(
      sura = pickerTarget.first,
      startAyah = pickerTarget.second,
      endAyah = pickerTarget.third,
      surahName = surahName,
      onDismiss = { tagPickerEntry = null }
    )
  }

  if (showReciterSheet) {
    ReciterPickerSheet(
      selectedQariId = activeQari?.id ?: defaultQariId,
      isAutoModeSelected = isAutoQariMode,
      autoActiveQariName = activeQari?.name,
      onAutoSelected = {
        previewOverrideQariId = null
        ReelsPreferences.setPreviewQariOverrideId(context, null)
        showReciterSheet = false
      },
      onQariSelected = { chosen ->
        previewOverrideQariId = chosen.id
        ReelsPreferences.setPreviewQariOverrideId(context, chosen.id)
        showReciterSheet = false
      },
      onOpenAudioManager = {
        showReciterSheet = false
        onOpenAudioManager()
      },
      onDismiss = { showReciterSheet = false }
    )
  }
}

@Composable
private fun FullscreenReelsOverlay(
  activeEntry: ForYouReelEntry?,
  activeSurahInfo: ReelsSurahInfo?,
  activeQariName: String?,
  isAutoQariMode: Boolean,
  hasQaris: Boolean,
  selectedTopic: ForYouTopic,
  showTopicMenu: Boolean,
  loopMode: PreviewLoopMode,
  currentLoopPass: Int,
  showTranslation: Boolean,
  isHoldingCleanView: Boolean,
  isMuted: Boolean,
  isBuffering: Boolean,
  isPlaying: Boolean,
  slideIndex: Int,
  slideCount: Int,
  isQuickSharing: Boolean,
  quickShareStatus: String?,
  quickSharePercent: Int?,
  playbackProgressFlow: StateFlow<Float>,
  actionsEnabled: Boolean,
  canRead: Boolean,
  isSaved: Boolean,
  onOpenTopicMenu: () -> Unit,
  onDismissTopicMenu: () -> Unit,
  onSelectTopic: (ForYouTopic) -> Unit,
  onToggleAutoNext: () -> Unit,
  onToggleTranslation: () -> Unit,
  onToggleMuted: () -> Unit,
  onOpenReciterSheet: () -> Unit,
  onCancelQuickShare: () -> Unit,
  onBackgroundQuickShare: (() -> Unit)?,
  onShare: () -> Unit,
  onEdit: () -> Unit,
  onSave: () -> Unit,
  onRead: () -> Unit,
  modifier: Modifier = Modifier
) {
  Box(modifier = modifier) {
    AnimatedVisibility(
      visible = !isHoldingCleanView,
      enter = fadeIn(animationSpec = tween(160)),
      exit = fadeOut(animationSpec = tween(180)),
      modifier = Modifier.fillMaxSize()
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            PreviewTopicFilterPill(
              selectedTopic = selectedTopic,
              showTopicMenu = showTopicMenu,
              frosted = true,
              onOpenMenu = onOpenTopicMenu,
              onDismissMenu = onDismissTopicMenu,
              onSelectTopic = onSelectTopic
            )
            PreviewReelStatusPill(
              slideIndex = slideIndex,
              slideCount = slideCount
            )
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            PreviewAutoNextChip(
              loopMode = loopMode,
              currentLoopPass = currentLoopPass,
              frosted = true,
              onToggle = onToggleAutoNext
            )
            PreviewTranslationToggleButton(
              enabled = showTranslation,
              frosted = true,
              onClick = onToggleTranslation
            )
            PreviewMuteButton(
              isMuted = isMuted,
              frosted = true,
              onClick = onToggleMuted
            )
          }
        }

        Column(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(start = 14.dp, end = 12.dp, bottom = 14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (isQuickSharing) {
            if (activeSurahInfo != null && activeEntry != null) {
              FullscreenSurahHeaderRow(
                activeSurahInfo = activeSurahInfo,
                activeEntry = activeEntry
              )
            }
            QuickShareProgressBanner(
              statusText = quickShareStatus,
              percent = quickSharePercent,
              frosted = true,
              onBackground = onBackgroundQuickShare,
              onCancel = onCancelQuickShare
            )
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Column(
                modifier = Modifier
                  .weight(1f)
                  .padding(bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                if (activeSurahInfo != null && activeEntry != null) {
                  FullscreenSurahHeaderRow(
                    activeSurahInfo = activeSurahInfo,
                    activeEntry = activeEntry
                  )
                }

                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = Color.Black.copy(alpha = 0.45f),
                  border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
                  modifier = Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = hasQaris, onClick = onOpenReciterSheet)
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Box(
                      modifier = Modifier.size(14.dp),
                      contentAlignment = Alignment.Center
                    ) {
                      when {
                        isBuffering -> {
                          CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.6.dp,
                            color = Color(0xFFEBD08A)
                          )
                        }
                        isPlaying -> {
                          MiniEqualizerWave(color = Color(0xFFEBD08A))
                        }
                        else -> {
                          Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = Color(0xFFEBD08A),
                            modifier = Modifier.size(13.dp)
                          )
                        }
                      }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = activeQariName ?: stringResource(R.string.reels_audio_select_reciter),
                      color = Color.White.copy(alpha = 0.94f),
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isAutoQariMode && activeQariName != null) {
                      Spacer(modifier = Modifier.width(5.dp))
                      Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFEBD08A).copy(alpha = 0.16f)
                      ) {
                        Text(
                          text = stringResource(R.string.reels_audio_auto_badge),
                          color = Color(0xFFEBD08A),
                          fontSize = 9.5.sp,
                          fontWeight = FontWeight.SemiBold,
                          modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                      }
                    }
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                      imageVector = Icons.Filled.KeyboardArrowDown,
                      contentDescription = null,
                      tint = Color.White.copy(alpha = 0.82f),
                      modifier = Modifier.size(14.dp)
                    )
                  }
                }
              }

              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                FullscreenActionIconButton(
                  icon = Icons.Filled.Share,
                  label = stringResource(R.string.reels_preview_share),
                  enabled = actionsEnabled,
                  highlightAccent = true,
                  onClick = onShare
                )
                FullscreenActionIconButton(
                  icon = Icons.Filled.Edit,
                  label = stringResource(R.string.reels_feed_edit),
                  enabled = actionsEnabled,
                  highlightAccent = false,
                  onClick = onEdit
                )
                FullscreenActionIconButton(
                  icon = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                  label = stringResource(
                    if (isSaved) R.string.reels_saved_tags_saved else R.string.reels_saved_tags_save
                  ),
                  enabled = canRead,
                  highlightAccent = isSaved,
                  onClick = onSave
                )
                FullscreenActionIconButton(
                  icon = Icons.AutoMirrored.Filled.MenuBook,
                  label = stringResource(R.string.reels_feed_read),
                  enabled = canRead,
                  highlightAccent = false,
                  onClick = onRead
                )
              }
            }
          }
        }
      }
    }

    ReelAudioProgressHairline(
      progressFlow = playbackProgressFlow,
      resetKey = activeEntry?.key,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
    )
  }
}

@Composable
private fun FullscreenSurahHeaderRow(
  activeSurahInfo: ReelsSurahInfo,
  activeEntry: ForYouReelEntry
) {
  val rangeLabel = if (activeEntry.endAyah > activeEntry.startAyah) {
    "${activeEntry.sura}:${activeEntry.startAyah}-${activeEntry.endAyah}"
  } else {
    "${activeEntry.sura}:${activeEntry.startAyah}"
  }
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text(
      text = "${activeSurahInfo.name} • $rangeLabel",
      color = Color(0xFFEBD08A),
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = TextStyle(
        shadow = Shadow(
          color = Color.Black.copy(alpha = 0.7f),
          offset = Offset(0f, 1.5f),
          blurRadius = 4f
        )
      )
    )
    if (activeSurahInfo.arabicName.isNotBlank()) {
      Text(
        text = activeSurahInfo.arabicName,
        color = Color.White.copy(alpha = 0.88f),
        fontSize = 13.sp,
        maxLines = 1,
        style = TextStyle(
          shadow = Shadow(
            color = Color.Black.copy(alpha = 0.7f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f
          )
        )
      )
    }
  }
}

@Composable
private fun ReelAudioProgressHairline(
  progressFlow: StateFlow<Float>,
  resetKey: Any?,
  modifier: Modifier = Modifier
) {
  val animProgress = remember { Animatable(0f) }
  LaunchedEffect(resetKey) {
    animProgress.snapTo(0f)
  }
  LaunchedEffect(progressFlow) {
    progressFlow.collectLatest { rawTarget ->
      val target = rawTarget.coerceIn(0f, 1f)
      val current = animProgress.value
      when {
        target < current - 0.03f || target <= 0.002f -> animProgress.snapTo(target)
        target > current -> animProgress.animateTo(
          targetValue = target,
          animationSpec = tween(durationMillis = 90, easing = LinearEasing)
        )
      }
    }
  }
  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(2.5.dp)
  ) {
    drawRect(color = Color.White.copy(alpha = 0.14f))
    val frac = animProgress.value.coerceIn(0f, 1f)
    if (frac > 0.002f) {
      drawRect(
        color = Color(0xFFEBD08A),
        size = Size(width = size.width * frac, height = size.height)
      )
    }
  }
}

private fun availableQariFallback(qaris: List<ShareStudioQari>): ShareStudioQari? {
  return qaris.firstOrNull {
    it.databaseName?.contains("zahrani", ignoreCase = true) == true
  } ?: qaris.firstOrNull {
    it.databaseName?.contains("alafasy", ignoreCase = true) == true
  } ?: qaris.firstOrNull()
}

private val previewCardDataCache = LruCache<String, AyahShareCardData>(48)

@Composable
private fun PreviewTopicFilterPill(
  selectedTopic: ForYouTopic,
  showTopicMenu: Boolean,
  frosted: Boolean,
  onOpenMenu: () -> Unit,
  onDismissMenu: () -> Unit,
  onSelectTopic: (ForYouTopic) -> Unit
) {
  val palette = LocalReelsPalette.current
  val bg = if (frosted) Color.Black.copy(alpha = 0.45f) else palette.badgeBg
  val border = if (frosted) Color.White.copy(alpha = 0.22f) else palette.rowDivider
  val fg = if (frosted) Color.White else palette.emeraldAccent
  Box {
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = bg,
      border = BorderStroke(if (frosted) 0.75.dp else 1.dp, border),
      modifier = Modifier
        .then(if (frosted) Modifier.height(30.dp) else Modifier)
        .clip(RoundedCornerShape(999.dp))
        .clickable(onClick = onOpenMenu)
    ) {
      Row(
        modifier = Modifier.padding(
          horizontal = if (frosted) 10.dp else 7.dp,
          vertical = if (frosted) 0.dp else 4.dp
        ),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(selectedTopic.labelResId),
          color = fg,
          fontSize = if (frosted) 11.sp else 10.5.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(2.dp))
        Icon(
          imageVector = Icons.Filled.KeyboardArrowDown,
          contentDescription = null,
          tint = fg,
          modifier = Modifier.size(13.dp)
        )
      }
    }

    DropdownMenu(
      expanded = showTopicMenu,
      onDismissRequest = onDismissMenu
    ) {
      ForYouTopic.entries.forEach { topic ->
        DropdownMenuItem(
          text = {
            Text(
              text = stringResource(topic.labelResId),
              fontWeight = if (topic == selectedTopic) FontWeight.Bold else FontWeight.Normal,
              color = if (topic == selectedTopic) palette.emeraldAccent else palette.textPrimary
            )
          },
          onClick = { onSelectTopic(topic) }
        )
      }
    }
  }
}

@Composable
private fun PreviewAutoNextChip(
  loopMode: PreviewLoopMode,
  currentLoopPass: Int,
  frosted: Boolean,
  onToggle: () -> Unit
) {
  val palette = LocalReelsPalette.current
  val enabled = loopMode != PreviewLoopMode.AUTO_NEXT_1X
  val bg = when {
    frosted && loopMode == PreviewLoopMode.LOOP_3X_NEXT -> Color(0xFF0E5A47).copy(alpha = 0.84f)
    frosted && loopMode == PreviewLoopMode.LOOP_INFINITE -> Color(0xFF7A5A16).copy(alpha = 0.78f)
    frosted -> Color.Black.copy(alpha = 0.45f)
    enabled -> palette.badgeBg
    else -> palette.rowSurface
  }
  val borderColor = when {
    frosted && loopMode == PreviewLoopMode.LOOP_3X_NEXT -> Color(0xFF80CBC4).copy(alpha = 0.80f)
    frosted && loopMode == PreviewLoopMode.LOOP_INFINITE -> Color(0xFFEBD08A).copy(alpha = 0.82f)
    frosted -> Color.White.copy(alpha = 0.22f)
    enabled -> palette.emeraldAccent
    else -> palette.rowDivider
  }
  val trackBg = when {
    loopMode == PreviewLoopMode.LOOP_3X_NEXT && frosted -> Color(0xFF80CBC4)
    loopMode == PreviewLoopMode.LOOP_INFINITE && frosted -> Color(0xFFEBD08A)
    enabled -> palette.emeraldAccent
    frosted -> Color.White.copy(alpha = 0.35f)
    else -> palette.rowDivider
  }
  val textColor = when {
    frosted -> Color.White
    enabled -> palette.emeraldAccent
    else -> palette.textSecondary
  }
  val labelText = when (loopMode) {
    PreviewLoopMode.AUTO_NEXT_1X -> stringResource(R.string.reels_preview_loop_1x)
    PreviewLoopMode.LOOP_3X_NEXT -> if (currentLoopPass in 1..3) {
      stringResource(R.string.reels_preview_loop_3x, currentLoopPass)
    } else {
      stringResource(R.string.reels_preview_loop_3x_idle)
    }
    PreviewLoopMode.LOOP_INFINITE -> stringResource(R.string.reels_preview_loop_inf)
  }
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = bg,
    border = BorderStroke(if (frosted) 0.75.dp else 1.dp, borderColor),
    modifier = Modifier
      .then(if (frosted) Modifier.height(30.dp) else Modifier)
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onToggle)
  ) {
    Row(
      modifier = Modifier.padding(
        horizontal = if (frosted) 9.dp else 6.dp,
        vertical = if (frosted) 0.dp else 4.dp
      ),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(width = 16.dp, height = 10.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(trackBg)
          .padding(horizontal = 1.5.dp),
        contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart
      ) {
        Box(
          modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(Color.White)
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = labelText,
        color = textColor,
        fontSize = 10.5.sp,
        fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

@Composable
private fun PreviewMuteButton(
  isMuted: Boolean,
  frosted: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalReelsPalette.current
  val mutedAccent = Color(0xFFFDE68A)
  val mod = when {
    frosted && isMuted -> Modifier
      .height(30.dp)
      .clip(RoundedCornerShape(999.dp))
      .background(Color(0xB892400E))
      .border(0.75.dp, Color(0x99FBBF24), RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
    frosted -> Modifier
      .size(30.dp)
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.45f))
      .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
      .clickable(onClick = onClick)
    isMuted -> Modifier
      .height(28.dp)
      .clip(RoundedCornerShape(999.dp))
      .background(Color(0x2EB45309))
      .border(0.75.dp, Color(0x99D97706), RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
    else -> Modifier
      .size(28.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
  }
  Row(
    modifier = mod.then(
      if (isMuted) Modifier.padding(horizontal = 9.dp) else Modifier
    ),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
      contentDescription = stringResource(
        if (isMuted) R.string.reels_feed_unmute else R.string.reels_feed_mute
      ),
      tint = when {
        frosted && isMuted -> mutedAccent
        frosted -> Color.White
        isMuted -> Color(0xFFB45309)
        else -> palette.textPrimary
      },
      modifier = Modifier.size(if (frosted) 15.dp else 17.dp)
    )
    if (isMuted) {
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = stringResource(R.string.reels_feed_muted_pill),
        color = if (frosted) mutedAccent else Color(0xFFB45309),
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

@Composable
private fun PreviewTranslationToggleButton(
  enabled: Boolean,
  frosted: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalReelsPalette.current
  val borderColor = if (enabled) {
    Color(0xFFEBD08A).copy(alpha = 0.55f)
  } else {
    Color.White.copy(alpha = 0.18f)
  }
  val mod = if (frosted) {
    Modifier
      .size(30.dp)
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = if (enabled) 0.50f else 0.35f))
      .border(0.75.dp, borderColor, CircleShape)
      .clickable(onClick = onClick)
  } else {
    Modifier
      .size(28.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
  }
  val tint = when {
    frosted && enabled -> Color(0xFFEBD08A)
    frosted -> Color.White.copy(alpha = 0.45f)
    enabled -> palette.emeraldAccent
    else -> palette.textSecondary.copy(alpha = 0.50f)
  }
  Box(modifier = mod, contentAlignment = Alignment.Center) {
    Icon(
      imageVector = Icons.Filled.Translate,
      contentDescription = stringResource(
        if (enabled) R.string.reels_preview_hide_translation else R.string.reels_preview_show_translation
      ),
      tint = tint,
      modifier = Modifier.size(if (frosted) 15.dp else 17.dp)
    )
  }
}

@Composable
private fun QuickShareProgressBanner(
  statusText: String?,
  percent: Int?,
  frosted: Boolean,
  onBackground: (() -> Unit)? = null,
  onCancel: () -> Unit
) {
  val palette = LocalReelsPalette.current
  val containerBg = if (frosted) Color.Black.copy(alpha = 0.72f) else palette.rowSurface
  val borderColor = if (frosted) Color.White.copy(alpha = 0.24f) else palette.rowDivider
  val textColor = if (frosted) Color.White else palette.textPrimary
  val accentColor = if (frosted) Color(0xFF80CBC4) else palette.emeraldAccent
  val trackColor = if (frosted) Color.White.copy(alpha = 0.20f) else palette.badgeBg
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = containerBg,
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          val label = statusText?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.reels_preview_preparing_video)
          Text(
            text = if (percent != null) "$label ($percent%)" else label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(modifier = Modifier.height(6.dp))
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(5.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(trackColor)
          ) {
            if (percent != null) {
              val animatedFraction by animateFloatAsState(
                targetValue = (percent.coerceIn(0, 100) / 100f),
                animationSpec = tween(durationMillis = 160),
                label = "quick_share_progress"
              )
              Box(
                modifier = Modifier
                  .fillMaxHeight()
                  .fillMaxWidth(animatedFraction)
                  .clip(RoundedCornerShape(999.dp))
                  .background(accentColor)
              )
            } else {
              val shimmerTransition = rememberInfiniteTransition(label = "quick_share_indeterminate")
              val sweep by shimmerTransition.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                  animation = tween(durationMillis = 1050, easing = LinearEasing),
                  repeatMode = RepeatMode.Restart
                ),
                label = "quick_share_sweep"
              )
              Canvas(modifier = Modifier.fillMaxSize()) {
                val segW = size.width * 0.35f
                val startX = (sweep * size.width).coerceAtLeast(0f)
                val endX = ((sweep * size.width) + segW).coerceAtMost(size.width)
                if (endX > startX) {
                  drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(startX, 0f),
                    size = Size(endX - startX, size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.width(6.dp))
        if (onBackground != null) {
          TextButton(
            onClick = onBackground,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Text(
              text = stringResource(ShareStudioR.string.share_btn_run_background),
              color = textColor.copy(alpha = 0.9f),
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }
        TextButton(
          onClick = onCancel,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
          Text(
            text = stringResource(R.string.reels_preview_cancel),
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
      Text(
        text = stringResource(ShareStudioR.string.share_export_bg_hint),
        color = textColor.copy(alpha = 0.78f),
        fontSize = 11.sp,
        lineHeight = 14.sp
      )
    }
  }
}

@Composable
private fun FullscreenActionIconButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  enabled: Boolean,
  highlightAccent: Boolean,
  onClick: () -> Unit
) {
  val bg = if (highlightAccent) {
    Color(0xFF0E5A47).copy(alpha = 0.85f)
  } else {
    Color.Black.copy(alpha = 0.45f)
  }
  val border = if (highlightAccent) {
    Color(0xFF80CBC4).copy(alpha = 0.65f)
  } else {
    Color.White.copy(alpha = 0.24f)
  }
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.clickable(enabled = enabled, onClick = onClick)
  ) {
    Surface(
      shape = CircleShape,
      color = bg,
      border = BorderStroke(0.75.dp, border),
      modifier = Modifier.size(38.dp)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = Color.White.copy(alpha = if (enabled) 0.96f else 0.45f),
          modifier = Modifier.size(18.dp)
        )
      }
    }
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = label,
      color = Color.White.copy(alpha = if (enabled) 0.92f else 0.50f),
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium,
      style = TextStyle(
        shadow = Shadow(
          color = Color.Black.copy(alpha = 0.65f),
          offset = Offset(0f, 1f),
          blurRadius = 3f
        )
      )
    )
  }
}

@Composable
private fun PreviewReelStatusPill(
  slideIndex: Int,
  slideCount: Int
) {
  if (slideCount > 1) {
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color.Black.copy(alpha = 0.45f),
      border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
      modifier = Modifier.height(30.dp)
    ) {
      Box(
        modifier = Modifier.padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "${slideIndex + 1}/$slideCount",
          color = Color.White.copy(alpha = 0.92f),
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          softWrap = false
        )
      }
    }
  }
}

@Composable
private fun PreviewReelSurface(
  entry: ForYouReelEntry,
  catalog: List<ReelsTranslationItem>,
  dataRevision: Int,
  bgRepository: RemoteBackgroundRepository,
  backgroundItem: RemoteAyahBackgroundItem?,
  isActivePage: Boolean,
  isVideoMountAllowed: Boolean,
  isPlaybackAllowed: Boolean,
  showTranslation: Boolean,
  wordHighlightEnabled: Boolean,
  isPausedByUser: Boolean,
  activeAyahNumber: Int,
  activeWord: Int?,
  onHoldCleanViewChanged: (Boolean) -> Unit,
  onTogglePause: () -> Unit
) {
  val context = LocalContext.current
  val arabicFont = remember(context) { ReelsComposeFonts.arabicFontFamily(context) }

  val cardCacheKey = "${dataRevision}_${entry.key}"
  var cardData by remember(cardCacheKey) {
    mutableStateOf(previewCardDataCache.get(cardCacheKey))
  }
  LaunchedEffect(cardCacheKey, catalog) {
    if (cardData == null) {
      val loaded = withContext(Dispatchers.IO) {
        ReelsQuranRepository.buildShareCardDataForRange(
          context = context,
          sura = entry.sura,
          startAyah = entry.startAyah,
          endAyah = entry.endAyah,
          catalog = catalog
        )
      }
      previewCardDataCache.put(cardCacheKey, loaded)
      cardData = loaded
    }
  }

  val posterCacheKey = remember(backgroundItem?.id, backgroundItem?.imageUrl) {
    backgroundItem?.let { item ->
      if (item.imageUrl.isNotBlank()) "full_${item.id}" else "thumb_${item.id}"
    }
  }
  var backgroundBitmap by remember(backgroundItem?.id) {
    mutableStateOf(posterCacheKey?.let { bgRepository.getCachedBitmap(it) })
  }
  var backgroundVideoFile by remember(backgroundItem?.id) { mutableStateOf<File?>(null) }

  val isOnline by rememberReelsOnline()
  LaunchedEffect(backgroundItem?.id, isVideoMountAllowed, isOnline) {
    val item = backgroundItem
    if (item == null) {
      backgroundBitmap = null
      backgroundVideoFile = null
      return@LaunchedEffect
    }
    val thumbOrImgUrl = item.imageUrl.ifBlank { item.thumbnailUrl }
    if (thumbOrImgUrl.isNotBlank() && backgroundBitmap == null) {
      backgroundBitmap = bgRepository.loadImage(
        url = thumbOrImgUrl,
        cacheKey = if (item.imageUrl.isNotBlank()) "full_${item.id}" else "thumb_${item.id}"
      )
    }
    val vUrl = item.videoUrl
    if (isVideoMountAllowed && !vUrl.isNullOrBlank()) {
      delay(160L)
      backgroundVideoFile = bgRepository.loadVideo(url = vUrl, cacheKey = "vid_${item.id}")
    } else {
      backgroundVideoFile = null
    }
  }

  val slides = cardData?.ayahSlides.orEmpty()
  val activeSlideIndex = remember(slides, activeAyahNumber) {
    val idx = slides.indexOfFirst { it.ayah == activeAyahNumber }
    if (idx >= 0) idx else 0
  }
  val activeSlide = slides.getOrNull(activeSlideIndex)
  val gradient = ForYouReelsCatalog.gradients[entry.paletteIndex % ForYouReelsCatalog.gradients.size]

  val tapHoldModifier = Modifier.pointerInput(isActivePage) {
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      val pointerId = down.id
      var holdActivated = false
      var pointerUp = false
      var movedBeyondSlop = false
      val touchSlop = viewConfiguration.touchSlop
      val deadline = SystemClock.uptimeMillis() + 220L

      while (!pointerUp && !movedBeyondSlop) {
        val remaining = (deadline - SystemClock.uptimeMillis()).coerceAtLeast(1L)
        val event = withTimeoutOrNull(remaining) {
          awaitPointerEvent()
        }
        if (event == null) {
          if (isActivePage) {
            holdActivated = true
            onHoldCleanViewChanged(true)
          }
          break
        }
        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
          pointerUp = true
        } else if (change.isConsumed || (change.position - down.position).getDistance() > touchSlop) {
          movedBeyondSlop = true
        }
      }

      if (holdActivated) {
        try {
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId }
            if (change == null || change.changedToUpIgnoreConsumed() || !change.pressed) {
              break
            }
          }
        } finally {
          onHoldCleanViewChanged(false)
        }
      } else if (pointerUp && !movedBeyondSlop) {
        onTogglePause()
      }
    }
  }

  PreviewReelStage(
    surfaceModifier = Modifier.fillMaxSize().then(tapHoldModifier),
    gradient = gradient,
    backgroundBitmap = backgroundBitmap,
    backgroundVideoFile = backgroundVideoFile,
    isVideoMountAllowed = isVideoMountAllowed,
    isPlaybackAllowed = isPlaybackAllowed,
    showTranslation = showTranslation,
    wordHighlightEnabled = wordHighlightEnabled,
    isPausedByUser = isPausedByUser,
    activeSlide = activeSlide,
    activeWord = activeWord,
    arabicFont = arabicFont
  )
}

@Composable
private fun PreviewReelStage(
  surfaceModifier: Modifier,
  gradient: ForYouBackdropGradient,
  backgroundBitmap: Bitmap?,
  backgroundVideoFile: File?,
  isVideoMountAllowed: Boolean,
  isPlaybackAllowed: Boolean,
  showTranslation: Boolean,
  wordHighlightEnabled: Boolean,
  isPausedByUser: Boolean,
  activeSlide: com.quran.mobile.feature.sharestudio.AyahSlideData?,
  activeWord: Int?,
  arabicFont: androidx.compose.ui.text.font.FontFamily?
) {
  Surface(
    color = gradient.bottom,
    modifier = surfaceModifier
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      // 1. Calm ambient backdrop (Gradient -> Image -> Active Looping Video)
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(listOf(gradient.top, gradient.middle, gradient.bottom))
          )
      )

      val bmp = backgroundBitmap
      if (bmp != null && !bmp.isRecycled) {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
          bitmap = imageBitmap,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      }

      val activeVid = backgroundVideoFile
      if (isVideoMountAllowed && activeVid != null && isPlaybackAllowed) {
        LoopingBackgroundVideoView(
          videoFile = activeVid,
          zoom = 1.0f,
          modifier = Modifier.fillMaxSize(),
          isPaused = isPausedByUser || !isPlaybackAllowed
        )
      }

      // Studio contrast scrim + soft feathered mid vignette for crisp readability across bright backdrops
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
          brush = Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.54f),
            0.35f to Color.Black.copy(alpha = 0.28f),
            0.68f to Color.Black.copy(alpha = 0.44f),
            1f to Color.Black.copy(alpha = 0.78f)
          )
        )
        drawRect(
          brush = Brush.radialGradient(
            0.0f to Color.Black.copy(alpha = 0.28f),
            0.52f to Color.Black.copy(alpha = 0.14f),
            1.0f to Color.Transparent,
            center = Offset(size.width * 0.5f, size.height * 0.46f),
            radius = maxOf(size.width, size.height) * 0.46f
          )
        )
      }

      Column(modifier = Modifier.fillMaxSize()) {
        // Center inside stage: Arabic Quran Ayah + Active Translation
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 50.dp, bottom = 116.dp, start = 20.dp, end = 20.dp),
          contentAlignment = Alignment.Center
        ) {
          val cachedWordByAyah = remember(activeSlide?.sura) { mutableStateMapOf<Int, Int?>() }
          if (activeSlide != null && activeWord != null) {
            cachedWordByAyah[activeSlide.ayah] = activeWord
            if (cachedWordByAyah.size > 4) {
              cachedWordByAyah.keys
                .filter { it != activeSlide.ayah }
                .dropLast(1)
                .forEach { cachedWordByAyah.remove(it) }
            }
          }
          if (activeSlide == null) {
            CircularProgressIndicator(
              color = Color(0xFFEBD08A),
              modifier = Modifier.size(26.dp),
              strokeWidth = 2.dp
            )
          } else {
            AnimatedContent(
              targetState = activeSlide,
              contentAlignment = Alignment.Center,
              transitionSpec = {
                val isForward = targetState.ayah >= initialState.ayah
                val enter = fadeIn(
                  animationSpec = tween(durationMillis = 300, delayMillis = 40, easing = FastOutSlowInEasing)
                ) + slideInVertically(
                  animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                  initialOffsetY = { fullHeight ->
                    val step = (fullHeight / 14).coerceIn(16, 44)
                    if (isForward) step else -step
                  }
                )
                val exit = fadeOut(
                  animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ) + slideOutVertically(
                  animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                  targetOffsetY = { fullHeight ->
                    val step = (fullHeight / 16).coerceIn(14, 38)
                    if (isForward) -step else step
                  }
                )
                (enter togetherWith exit).using(
                  SizeTransform(clip = false) { _, _ ->
                    tween(durationMillis = 320, easing = FastOutSlowInEasing)
                  }
                )
              },
              label = "preview_slide_anim"
            ) { slide ->
              val cleanTranslation = remember(slide.translationText) {
                AyahCardBitmapRenderer.stripFootnoteMarkers(slide.translationText)
              }
              val hasTranslation = showTranslation && cleanTranslation.isNotBlank()
              val previewTypo = remember(slide.arabicText, cleanTranslation, hasTranslation) {
                resolvePreviewTypography(
                  arabicText = slide.arabicText,
                  cleanTranslation = cleanTranslation,
                  showTranslation = hasTranslation
                )
              }
              val arabicSize = previewTypo.arabicSp.sp
              val transSize = previewTypo.translationSp.sp
              val arabicLineMult = previewTypo.arabicLineHeightMultiplier
              val transLineMult = previewTypo.translationLineHeightMultiplier
              val trimmedArabic = slide.arabicText.trimEnd()
              val alreadyHasNumberMark = trimmedArabic.lastOrNull()?.let { ch ->
                ch in '\u0660'..'\u0669' || ch == '\u06DD' || ch.isDigit()
              } == true
              val displayArabic = if (alreadyHasNumberMark) {
                trimmedArabic
              } else {
                "$trimmedArabic (${slide.ayah})"
              }

              val stageContext = LocalContext.current
              // An in-memory preference read: changes from Video Mode's Display sheet show at once.
              val highlightColor = ReelsPreferences.getWordHighlightColor(stageContext).color
              val cleanVerseArabic = remember(slide.arabicText) {
                slide.arabicText.trimEnd().replace(PREVIEW_TRAILING_AYAH_REGEX, "").trimEnd()
              }
              val wordCharRanges by produceState<Map<Int, List<IntRange>>>(
                initialValue = emptyMap(),
                key1 = slide.sura to slide.ayah,
                key2 = cleanVerseArabic,
                key3 = wordHighlightEnabled
              ) {
                value = if (
                  wordHighlightEnabled &&
                  slide.sura in 1..114 &&
                  slide.ayah > 0 &&
                  cleanVerseArabic.isNotEmpty()
                ) {
                  withContext(Dispatchers.IO) {
                    val align = ReelsWordTimingEngine.loadSurahWordAlignment(
                      stageContext,
                      slide.sura
                    )[slide.ayah].orEmpty()
                    ReelsWordTimingEngine.buildAudioWordCharRanges(
                      slide.sura,
                      slide.ayah,
                      cleanVerseArabic,
                      align
                    )
                  }
                } else {
                  emptyMap()
                }
              }
              val wordForSlide = if (slide.ayah == activeSlide?.ayah) {
                activeWord
              } else {
                cachedWordByAyah[slide.ayah]
              }
              val highlightedArabic = remember(
                cleanVerseArabic,
                slide.sura,
                slide.ayah,
                wordCharRanges,
                wordForSlide,
                wordHighlightEnabled,
                highlightColor
              ) {
                if (slide.sura in 1..114 && slide.ayah > 0 && cleanVerseArabic.isNotEmpty()) {
                  buildWordHighlightedArabicText(
                    arabicText = cleanVerseArabic,
                    sura = slide.sura,
                    ayah = slide.ayah,
                    wordCharRanges = wordCharRanges,
                    activeWord = wordForSlide?.takeIf { wordHighlightEnabled },
                    hasWordTimings = wordHighlightEnabled && wordForSlide != null && wordCharRanges.isNotEmpty(),
                    spokenColor = Color(0xFFFFFDF8),
                    upcomingColor = Color(0xFFFFFDF8),
                    fallbackAyahColor = Color(0xFFFFFDF8),
                    activeHighlightColor = highlightColor,
                    activeBackgroundColor = Color.Transparent,
                    ayahNumberColor = Color(0xFFD9BE78)
                  ).annotatedText
                } else {
                  null
                }
              }

              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
              ) {
                if (highlightedArabic != null) {
                  Text(
                    text = highlightedArabic,
                    fontFamily = arabicFont,
                    fontSize = arabicSize,
                    lineHeight = arabicSize * arabicLineMult,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                      textDirection = TextDirection.Rtl,
                      shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.6f),
                        offset = Offset(0f, 2f),
                        blurRadius = 6f
                      )
                    ),
                    maxLines = Int.MAX_VALUE
                  )
                } else {
                  Text(
                    text = displayArabic,
                    fontFamily = arabicFont,
                    fontSize = arabicSize,
                    lineHeight = arabicSize * arabicLineMult,
                    color = Color(0xFFFFFDF8),
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                      textDirection = TextDirection.Rtl,
                      shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.6f),
                        offset = Offset(0f, 2f),
                        blurRadius = 6f
                      )
                    ),
                    maxLines = Int.MAX_VALUE
                  )
                }

                if (hasTranslation) {
                  Spacer(modifier = Modifier.height(8.dp))
                  Box(
                    modifier = Modifier
                      .width(34.dp)
                      .height(1.5.dp)
                      .clip(RoundedCornerShape(1.dp))
                      .background(Color(0xFFEBD08A).copy(alpha = 0.8f))
                  )
                  Spacer(modifier = Modifier.height(7.dp))
                  Text(
                    text = cleanTranslation,
                    fontSize = transSize,
                    lineHeight = transSize * transLineMult,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center,
                    maxLines = Int.MAX_VALUE,
                    style = TextStyle(
                      shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                      )
                    )
                  )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "${slide.sura}:${slide.ayah}",
                  color = Color(0xFFEBD08A),
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 0.5.sp
                )
              }
            }
          }
        }
      }

      // Calm Pause Overlay (two vertical capsule bars, zero triangles)
      if (isPausedByUser) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Black.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
          modifier = Modifier.align(Alignment.Center)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            PauseBarsGlyph(color = Color(0xFFEBD08A))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${stringResource(R.string.reels_feed_paused)} • ${stringResource(R.string.reels_feed_tap_resume)}",
              color = Color.White,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PauseBarsGlyph(color: Color) {
  Canvas(modifier = Modifier.size(12.dp)) {
    val barW = size.width * 0.28f
    val barH = size.height * 0.78f
    val top = (size.height - barH) / 2f
    drawRoundRect(
      color = color,
      topLeft = Offset(size.width * 0.14f, top),
      size = Size(barW, barH),
      cornerRadius = CornerRadius(barW / 2f, barW / 2f)
    )
    drawRoundRect(
      color = color,
      topLeft = Offset(size.width * 0.58f, top),
      size = Size(barW, barH),
      cornerRadius = CornerRadius(barW / 2f, barW / 2f)
    )
  }
}

@Composable
private fun MiniEqualizerWave(color: Color) {
  val transition = rememberInfiniteTransition(label = "preview_wave")
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 720, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "wave_phase"
  )
  Canvas(modifier = Modifier.size(width = 14.dp, height = 10.dp)) {
    val fractions = listOf(
      0.35f + 0.55f * phase,
      0.90f - 0.50f * phase,
      0.45f + 0.45f * phase,
      0.75f - 0.35f * phase
    )
    val barW = size.width / 7f
    fractions.forEachIndexed { index, frac ->
      val h = size.height * frac.coerceIn(0.25f, 1f)
      val x = index * (barW * 1.85f)
      val y = (size.height - h) / 2f
      drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(barW, h),
        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
      )
    }
  }
}

internal data class PreviewTypographySpec(
  val arabicSp: Float,
  val translationSp: Float,
  val arabicLineHeightMultiplier: Float,
  val translationLineHeightMultiplier: Float
)

private val PREVIEW_ARABIC_WITH_TRANS_CURVE = listOf(
  50f to 36.0f,
  110f to 33.0f,
  220f to 28.0f,
  360f to 24.0f,
  540f to 20.5f,
  760f to 17.5f
)

private val PREVIEW_ARABIC_ONLY_CURVE = listOf(
  45f to 41.0f,
  100f to 38.0f,
  200f to 32.0f,
  340f to 28.0f,
  520f to 24.0f,
  760f to 20.0f
)

private val PREVIEW_TRANS_CURVE = listOf(
  50f to 19.0f,
  110f to 18.0f,
  220f to 16.5f,
  360f to 15.0f,
  540f to 13.5f,
  760f to 12.5f
)

private val PREVIEW_ARABIC_LINE_CURVE = listOf(
  110f to 1.44f,
  540f to 1.38f,
  760f to 1.36f
)

private val PREVIEW_TRANS_LINE_CURVE = listOf(
  110f to 1.36f,
  540f to 1.30f,
  760f to 1.28f
)

internal fun countEffectivePreviewLength(
  arabicText: String,
  translationText: String?
): Float {
  var arabicBaseCount = 0
  for (ch in arabicText) {
    val category = ch.category
    if (category != CharCategory.NON_SPACING_MARK &&
      category != CharCategory.COMBINING_SPACING_MARK &&
      category != CharCategory.FORMAT
    ) {
      arabicBaseCount++
    }
  }
  val transCount = translationText?.trim()?.length ?: 0
  return arabicBaseCount * 1.6f + transCount
}

private fun interpolatePreviewCurve(
  value: Float,
  anchors: List<Pair<Float, Float>>
): Float {
  if (value <= anchors.first().first) return anchors.first().second
  if (value >= anchors.last().first) return anchors.last().second
  for (i in 0 until anchors.lastIndex) {
    val (x0, y0) = anchors[i]
    val (x1, y1) = anchors[i + 1]
    if (value <= x1) {
      val fraction = ((value - x0) / (x1 - x0)).coerceIn(0f, 1f)
      return y0 + (y1 - y0) * fraction
    }
  }
  return anchors.last().second
}

internal fun resolvePreviewTypography(
  arabicText: String,
  cleanTranslation: String,
  showTranslation: Boolean
): PreviewTypographySpec {
  val hasTranslation = showTranslation && cleanTranslation.isNotBlank()
  val effectiveLen = countEffectivePreviewLength(
    arabicText = arabicText,
    translationText = if (hasTranslation) cleanTranslation else null
  )
  val arabicSp = interpolatePreviewCurve(
    value = effectiveLen,
    anchors = if (hasTranslation) PREVIEW_ARABIC_WITH_TRANS_CURVE else PREVIEW_ARABIC_ONLY_CURVE
  )
  val translationSp = interpolatePreviewCurve(
    value = effectiveLen,
    anchors = PREVIEW_TRANS_CURVE
  )
  return PreviewTypographySpec(
    arabicSp = arabicSp,
    translationSp = translationSp,
    arabicLineHeightMultiplier = interpolatePreviewCurve(effectiveLen, PREVIEW_ARABIC_LINE_CURVE),
    translationLineHeightMultiplier = interpolatePreviewCurve(effectiveLen, PREVIEW_TRANS_LINE_CURVE)
  )
}

internal fun buildQuickShareVideoIntent(shareUri: android.net.Uri): Intent {
  return Intent(Intent.ACTION_SEND).apply {
    type = "video/mp4"
    putExtra(Intent.EXTRA_STREAM, shareUri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  }
}

private val PREVIEW_TRAILING_AYAH_REGEX = Regex("\u00A0[٠-٩]+$")
