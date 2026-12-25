package com.hisnulmuslimdua.reels

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.os.SystemClock
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.viewpager.widget.ViewPager
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.ui.translation.TranslationView
import com.quran.mobile.feature.sharestudio.AyahShareCardData
import com.quran.mobile.feature.sharestudio.GeneratedVideosTabContent
import com.quran.mobile.feature.sharestudio.R as ShareStudioR
import com.quran.mobile.feature.sharestudio.ShareAyahImageActivity
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.sharestudio.VideoExportCoordinator
import com.quran.mobile.feature.sharestudio.VideoExportJobState
import com.quran.mobile.feature.translationview.TranslationHighlightTypes
import com.quran.mobile.feature.translationview.TranslationSelectionController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PendingNotificationRequest(
  val action: String,
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int,
  val qariId: Int? = null,
  val tag: String? = null,
  val backgroundId: String? = null,
  /** Firebase push: an in-app message, or a link to open. */
  val pushTitle: String? = null,
  val pushMessage: String? = null,
  val pushUrl: String? = null
)

private fun extractNotificationRequest(intent: Intent?): PendingNotificationRequest? {
  // A Firebase push tap carries raw custom data (`target`, …): turn it into the extras below.
  ReelsPush.translate(intent)
  val action = intent?.getStringExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION)
    ?.takeIf { it.isNotBlank() } ?: return null
  val sura = intent.getIntExtra(ReelsDailyNotificationManager.EXTRA_SURA, -1)
  if (sura !in 1..114) return null
  val startAyah = intent.getIntExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, 1).coerceAtLeast(1)
  val endAyah = intent.getIntExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, startAyah).coerceAtLeast(startAyah)
  val qariId = intent.getIntExtra(ReelsDailyNotificationManager.EXTRA_QARI_ID, -1).takeIf { it >= 0 }
  val tag = intent.getStringExtra(ReelsDailyNotificationManager.EXTRA_TAG)?.takeIf { it.isNotBlank() }
  val backgroundId = intent.getStringExtra(ReelsDailyNotificationManager.EXTRA_BACKGROUND_ID)?.takeIf { it.isNotBlank() }
  return PendingNotificationRequest(
    action, sura, startAyah, endAyah, qariId, tag, backgroundId,
    pushTitle = intent.getStringExtra(ReelsPush.EXTRA_TITLE),
    pushMessage = intent.getStringExtra(ReelsPush.EXTRA_MESSAGE),
    pushUrl = intent.getStringExtra(ReelsPush.EXTRA_URL)
  )
}

private fun clearNotificationExtras(target: Intent?) {
  target ?: return
  target.removeExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION)
  target.removeExtra(ReelsDailyNotificationManager.EXTRA_SURA)
  target.removeExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH)
  target.removeExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH)
  target.removeExtra(ReelsDailyNotificationManager.EXTRA_QARI_ID)
  target.removeExtra(ReelsDailyNotificationManager.EXTRA_TAG)
  target.removeExtra(ReelsDailyNotificationManager.EXTRA_BACKGROUND_ID)
  ReelsPush.clearPushExtras(target)
}

class ReelsMainActivity : AppCompatActivity() {

  internal var onPreviewVolumeUpAction: (() -> Unit)? = null

  private val pendingNotificationState = mutableStateOf<PendingNotificationRequest?>(null)
  private val openActivePlaybackTrigger = mutableIntStateOf(0)
  private var appliedSystemBars: Pair<Boolean, Boolean>? = null

  override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
    RecitationMilestoneTracker.recordUserInteraction(this)
    return super.dispatchTouchEvent(ev)
  }

  override fun onResume() {
    super.onResume()
    RecitationMilestoneTracker.setAppForeground(this, true)
    ReelsCommunity.refreshIfStale()
    ReelsAppUpdate.check(this)
  }

  override fun onPause() {
    RecitationMilestoneTracker.setAppForeground(this, false)
    super.onPause()
  }

  override fun onStop() {
    super.onStop()
    // Leaving the app: the widget shows the latest page, plan ticks and Before Sleep state.
    ReelsTodayWidget.requestUpdate(this)
    ReelsDailyAyahWidget.requestUpdate(this)
    ReelsJourneyWidget.requestUpdate(this)
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
      onPreviewVolumeUpAction?.invoke()
    }
    return super.dispatchKeyEvent(event)
  }

  private fun applySystemBarStyles(
    useDarkStatusIcons: Boolean,
    useDarkNavIcons: Boolean
  ) {
    val next = useDarkStatusIcons to useDarkNavIcons
    if (appliedSystemBars == next) return
    appliedSystemBars = next

    val transparent = android.graphics.Color.TRANSPARENT
    enableEdgeToEdge(
      statusBarStyle = if (useDarkStatusIcons) {
        SystemBarStyle.light(transparent, transparent)
      } else {
        SystemBarStyle.dark(transparent)
      },
      navigationBarStyle = if (useDarkNavIcons) {
        SystemBarStyle.light(transparent, transparent)
      } else {
        SystemBarStyle.dark(transparent)
      }
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      // Let our own edge-to-edge bar surfaces (e.g. #0A0E0C in Preview) paint cleanly under the
      // system navigation bar in both Light and Dark mode without a contrasting system scrim.
      window.isNavigationBarContrastEnforced = false
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    ReelsPreferences.syncAppCompatNightMode(this)
    val initialLightChrome = !ReelsPreferences.isAppDarkTheme(this)
    applySystemBarStyles(
      useDarkStatusIcons = initialLightChrome,
      useDarkNavIcons = initialLightChrome
    )
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) {
      pendingNotificationState.value = extractNotificationRequest(intent)
      if (intent?.getBooleanExtra(ReelsPlaybackMediaService.EXTRA_OPEN_ACTIVE_PLAYBACK, false) == true) {
        openActivePlaybackTrigger.intValue += 1
        intent?.removeExtra(ReelsPlaybackMediaService.EXTRA_OPEN_ACTIVE_PLAYBACK)
      }
    }

    setContent {
      Box(modifier = Modifier.fillMaxSize()) {
        ReelsAppRoot(
          pendingNotificationRequest = pendingNotificationState.value,
          openActivePlaybackTrigger = openActivePlaybackTrigger.intValue,
          onConsumeNotificationRequest = {
            pendingNotificationState.value = null
            clearNotificationExtras(intent)
          },
          onSystemBarStylesRequested = ::applySystemBarStyles
        )
        // Drawn last: reading-plan "… · Undo" over the reader and full-screen sheets.
        ReelsUndoBarHost()
        ReelsAppUpdateHost()
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractNotificationRequest(intent)?.let { pendingNotificationState.value = it }
    if (intent.getBooleanExtra(ReelsPlaybackMediaService.EXTRA_OPEN_ACTIVE_PLAYBACK, false)) {
      openActivePlaybackTrigger.intValue += 1
      intent.removeExtra(ReelsPlaybackMediaService.EXTRA_OPEN_ACTIVE_PLAYBACK)
    }
  }

  override fun onDestroy() {
    onPreviewVolumeUpAction = null
    super.onDestroy()
  }
}

@Composable
private fun ReelsAppRoot(
  pendingNotificationRequest: PendingNotificationRequest?,
  openActivePlaybackTrigger: Int,
  onConsumeNotificationRequest: () -> Unit,
  onSystemBarStylesRequested: (darkStatusIcons: Boolean, darkNavIcons: Boolean) -> Unit
) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as ReelsApplication }
  val okHttpClient = remember(app) { app.okHttpClient }

  var dataRevision by remember { mutableIntStateOf(0) }
  var styleRevision by remember { mutableIntStateOf(0) }
  var notifRevision by remember { mutableIntStateOf(0) }
  val isDarkTheme = remember(dataRevision, styleRevision) {
    ReelsPreferences.isAppDarkTheme(context)
  }
  val darkThemeStyle = remember(dataRevision, styleRevision) {
    ReelsPreferences.getDarkThemeStyle(context)
  }

  var catalog by remember {
    mutableStateOf(ReelsTranslationCatalog.defaultCatalog())
  }
  var dailyVerseFeed by remember {
    mutableStateOf(ReelsDailyVerseCatalog.peekMemoryFeed())
  }
  var showOnboarding by remember {
    mutableStateOf(!ReelsPreferences.hasCompletedOnboarding(context))
  }
  var showTranslationsSheet by remember { mutableStateOf(false) }
  var showDisplaySheet by remember { mutableStateOf(false) }
  var showHomeSettingsScreen by rememberSaveable { mutableStateOf(false) }
  var showAudioManagerSheet by remember { mutableStateOf(false) }
  var showReadingJournalSheet by rememberSaveable { mutableStateOf(false) }
  var showWidgetsScreen by rememberSaveable { mutableStateOf(false) }
  var showAboutScreen by rememberSaveable { mutableStateOf(false) }
  var showKhatmahSheet by rememberSaveable { mutableStateOf(false) }
  var showPrayerTimesSheet by rememberSaveable { mutableStateOf(false) }
  // A Firebase "message" push: title (optional) and text, shown over the app with Share.
  var pushMessage by remember { mutableStateOf<Pair<String?, String>?>(null) }
  var showSavedTagsScreen by rememberSaveable { mutableStateOf(false) }
  var tagPickerFromHomeItem by remember { mutableStateOf<ReelsSavedAyah?>(null) }
  val bookmarksSnapshot by ReelsBookmarksStore.observe(context).collectAsState()
  val khatmahPlanState by ReelsKhatmahStore.observe(context).collectAsState()
  var showSurahPicker by remember { mutableStateOf(false) }
  var showJumpDialog by remember { mutableStateOf(false) }
  val rootScope = rememberCoroutineScope()

  val surahs = remember { ReelsQuranRepository.loadSurahList(context) }
  var activeReaderPage by rememberSaveable { mutableIntStateOf(0) } // 0 = Home, 1..604 = Mushaf page
  var pendingScrollTarget by remember { mutableStateOf<SuraAyah?>(null) }
  var isReaderVideoMode by rememberSaveable { mutableStateOf(false) }
  var pendingAutoPlayVideoSura by rememberSaveable { mutableStateOf<Int?>(null) }
  var pendingAutoPlayVideoAyah by rememberSaveable { mutableStateOf<Int?>(null) }
  var pendingAutoPlayVideoEndAyah by rememberSaveable { mutableStateOf<Int?>(null) }
  var selectedHomeTab by rememberSaveable { mutableStateOf(ReelsHomeTab.HOME) }
  LaunchedEffect(selectedHomeTab) {
    ReelsAnalytics.logTabSelected(context, selectedHomeTab.name.lowercase())
  }
  val previewShuffleSeed by rememberSaveable {
    mutableIntStateOf(ForYouReelsCatalog.nextSessionShuffleSeed())
  }
  var pendingPreviewLaunch by remember { mutableStateOf<PreviewLaunchTarget?>(null) }
  var previewLaunchSeq by remember { mutableIntStateOf(0) }

  val openReaderAt: (Int, Int) -> Unit = { sura, ayah ->
    val clampedSura = sura.coerceIn(1, 114)
    val maxAyah = surahs.getOrNull(clampedSura - 1)?.ayahCount ?: 1
    val clampedAyah = ayah.coerceIn(1, maxAyah)
    val targetPage = ReelsQuranRepository.quranInfo.getPageFromSuraAyah(clampedSura, clampedAyah)
      .coerceIn(1, ReelsQuranRepository.quranInfo.numberOfPages)
    activeReaderPage = targetPage
    pendingScrollTarget = SuraAyah(clampedSura, clampedAyah)
    ReelsPreferences.saveLastRead(context, clampedSura, clampedAyah)
  }

  val openKhatmahBlock: (KhatmahBlock, Boolean) -> Unit = { block, listenInVideoMode ->
    val quranInfo = ReelsQuranRepository.quranInfo
    val startPage = block.resumePage.coerceIn(1, quranInfo.numberOfPages)
    val endPage = block.endPage.coerceIn(startPage, quranInfo.numberOfPages)
    val startSura = quranInfo.getSuraOnPage(startPage).coerceIn(1, 114)
    val startAyah = quranInfo.getFirstAyahOnPage(startPage).coerceAtLeast(1)
    selectedHomeTab = ReelsHomeTab.HOME
    openReaderAt(startSura, startAyah)
    if (listenInVideoMode) {
      val endBounds = quranInfo.getVerseRangeForPage(endPage)
      isReaderVideoMode = true
      pendingAutoPlayVideoSura = startSura
      pendingAutoPlayVideoAyah = startAyah
      pendingAutoPlayVideoEndAyah = if (endBounds.endingSura == startSura) endBounds.endingAyah else -1
    } else {
      isReaderVideoMode = false
    }
  }

  // Recitation routines (Before Sleep, …): a playlist played step by step in Video Mode.
  var recitationSession by remember { mutableStateOf<RecitationSession?>(null) }
  var recitationIndex by remember { mutableIntStateOf(-1) }
  var recitationSavedLastRead by remember { mutableStateOf<Pair<Int, Int>?>(null) }
  var nightRevision by remember { mutableIntStateOf(0) }
  var showNightCustomizeSheet by remember { mutableStateOf(false) }
  // Between rounds of an item: when the next round starts (shown with a countdown), and its job.
  var recitationPauseEndsAt by remember { mutableStateOf<Long?>(null) }
  var recitationPauseJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
  // The routine just finished: its completion card is showing.
  var completedRoutine by remember { mutableStateOf<RecitationRoutine?>(null) }
  val recitationSteps = recitationSession?.steps.orEmpty()

  val endRecitation: (Boolean) -> Unit = { restoreLastRead ->
    recitationPauseJob?.cancel()
    recitationPauseJob = null
    recitationPauseEndsAt = null
    if (recitationIndex >= 0) {
      val saved = recitationSavedLastRead
      if (restoreLastRead && saved != null) {
        ReelsPreferences.saveLastRead(context, saved.first, saved.second)
      }
      recitationSession = null
      recitationIndex = -1
      recitationSavedLastRead = null
    }
  }

  val playRecitationStep: (Int) -> Unit = { index ->
    val step = recitationSession?.steps?.getOrNull(index)
    if (step != null) {
      recitationIndex = index
      selectedHomeTab = ReelsHomeTab.HOME
      openReaderAt(step.segment.sura, step.segment.startAyah)
      isReaderVideoMode = true
      pendingAutoPlayVideoSura = step.segment.sura
      pendingAutoPlayVideoAyah = step.segment.startAyah
      pendingAutoPlayVideoEndAyah = step.segment.endAyah
    }
  }

  val startRecitation: (RecitationSession) -> Unit = { session ->
    if (session.steps.isNotEmpty()) {
      val alreadyActive = recitationIndex >= 0
      recitationSavedLastRead = if (alreadyActive) recitationSavedLastRead else ReelsPreferences.getLastRead(context)
      recitationSession = session
      app.reelsAudioPlayer.stop(notify = false)
      playRecitationStep(0)
    }
  }

  var showProtectionSheet by remember { mutableStateOf(false) }
  var showRuqyahSheet by remember { mutableStateOf(false) }
  val startRuqyah: () -> Unit = {
    selectedHomeTab = ReelsHomeTab.HOME
    startRecitation(ReelsRuqyah.session(context))
  }
  // My routines: the editor's routine id, NEW_ROUTINE for a new one, null when closed.
  var customRoutineSheet by remember { mutableStateOf<String?>(null) }
  /** The Recitations page (every routine); routine settings open over it as pages. */
  var showRecitationsScreen by remember { mutableStateOf(false) }
  val startCustomRoutine: (String) -> Unit = { id ->
    ReelsCustomRoutines.session(context, id)?.let {
      selectedHomeTab = ReelsHomeTab.HOME
      startRecitation(it)
    }
  }
  // Practice in Hifz mode: the reader on the range, with Learning & Hifz Repeat open on it.
  // Leaving Video Mode by any route (X, the system Back gesture, Saved, Friday, …) ends the routine, so a
  // later Video Mode on another surah never shows its step label or plays its step.
  LaunchedEffect(isReaderVideoMode) {
    if (!isReaderVideoMode) endRecitation(true)
  }

  val practiceHifz: (ReelsHifzRequest.Range) -> Unit = { range ->
    customRoutineSheet = null
    showRecitationsScreen = false
    endRecitation(false)
    app.reelsAudioPlayer.stop(notify = false)
    isReaderVideoMode = false
    selectedHomeTab = ReelsHomeTab.HOME
    openReaderAt(range.sura, range.startAyah)
    ReelsHifzRequest.pending.value = range
  }
  // Morning & Evening Protection: the period in progress, or the one asked for.
  val startProtection: (ProtectionPeriod?) -> Unit = { period ->
    selectedHomeTab = ReelsHomeTab.HOME
    startRecitation(ReelsProtection.session(context, period))
  }

  val startNightRecitation: () -> Unit = {
    val nightKey = ReelsNightRecitation.currentNightKey(context)
    startRecitation(
      RecitationSession(ReelsNightRecitation.routine(context), RecitationSettings.BEFORE_SLEEP) {
        nightKey?.let { ReelsNightRecitation.markCompleted(context, it) }
        nightRevision++
      }
    )
  }

  // Jumu'ah: recite Al-Kahf (or its next part) along in Video Mode.
  var fridayKahfRange by remember { mutableStateOf<IntRange?>(null) }
  val startFridayKahf: () -> Unit = {
    val range = ReelsFriday.nextRange(context)
    endRecitation(false)
    app.reelsAudioPlayer.stop(notify = false)
    fridayKahfRange = range
    selectedHomeTab = ReelsHomeTab.HOME
    openReaderAt(ReelsFriday.KAHF, range.first)
    isReaderVideoMode = true
    pendingAutoPlayVideoSura = ReelsFriday.KAHF
    pendingAutoPlayVideoAyah = range.first
    pendingAutoPlayVideoEndAyah = range.last
  }

  // The last step ended: let the routine record it, then a quiet completion card (Done closes the reader).
  val finishRecitation: () -> Unit = {
    val session = recitationSession
    session?.onComplete?.invoke()
    endRecitation(true)
    app.reelsAudioPlayer.stop(notify = false)
    completedRoutine = session?.routine
  }

  // Jump to a step now (Next / Previous / Continue), cancelling any pause between rounds.
  val goToRecitationStep: (Int) -> Unit = { index ->
    recitationPauseJob?.cancel()
    recitationPauseJob = null
    recitationPauseEndsAt = null
    if (index >= recitationSteps.size) {
      finishRecitation()
    } else {
      app.reelsAudioPlayer.stop(notify = false)
      playRecitationStep(index.coerceAtLeast(0))
    }
  }

  val onVideoRangeCompleted: (Int, Int, Int) -> Unit = { sura, startAyah, endAyah ->
    // Al-Kahf on Friday: the part (or the whole surah) reached its last ayah.
    val kahfRange = fridayKahfRange
    if (kahfRange != null && sura == ReelsFriday.KAHF && endAyah == kahfRange.last) {
      fridayKahfRange = null
      ReelsFriday.onRangeRecited(context, kahfRange)?.let {
        android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
      }
    }
    val current = recitationSteps.getOrNull(recitationIndex)?.segment
    if (current != null) {
      // Also a range restarted from an ayah inside the step (Next / Previous within it).
      if (current.sura == sura && current.endAyah == endAyah && startAyah in current.startAyah..current.endAyah) {
        val nextIndex = recitationIndex + 1
        val hasNext = nextIndex < recitationSteps.size
        val pauseMillis = recitationSteps[recitationIndex].pauseAfter.millis
        if (pauseMillis > 0L) {
          recitationPauseEndsAt = System.currentTimeMillis() + pauseMillis
          recitationPauseJob?.cancel()
          recitationPauseJob = rootScope.launch {
            delay(pauseMillis)
            recitationPauseEndsAt = null
            recitationPauseJob = null
            if (recitationIndex == nextIndex - 1 && isReaderVideoMode) {
              if (hasNext) playRecitationStep(nextIndex) else finishRecitation()
            }
          }
        } else if (hasNext) {
          playRecitationStep(nextIndex)
        } else {
          finishRecitation()
        }
      } else {
        // The user started something else in Video Mode; stop following the playlist.
        endRecitation(false)
      }
    }
  }

  val openEntryInPreview: (ReelsDailyVerseEntry) -> Unit = { entry ->
    app.reelsAudioPlayer.stop(notify = false)
    isReaderVideoMode = false
    pendingAutoPlayVideoSura = null
    pendingAutoPlayVideoAyah = null
    pendingAutoPlayVideoEndAyah = null
    activeReaderPage = 0
    pendingScrollTarget = null
    showJumpDialog = false
    showTranslationsSheet = false
    showDisplaySheet = false
    showHomeSettingsScreen = false
    showAudioManagerSheet = false
    showSurahPicker = false
    previewLaunchSeq += 1
    pendingPreviewLaunch = PreviewLaunchTarget(
      entry = entry,
      requestId = previewLaunchSeq.toLong()
    )
    selectedHomeTab = ReelsHomeTab.PREVIEW
  }

  LaunchedEffect(app.reelsAudioPlayer, surahs) {
    app.reelsAudioPlayer.state
      .map { Triple(it.isActive, it.activeSura, it.activeAyah) }
      .distinctUntilChanged()
      .collect { (isActive, activeSura, activeAyah) ->
        if (isActive &&
          activeSura != null &&
          activeSura in 1..114 &&
          activeReaderPage in 1..604
        ) {
          val surahObj = surahs[activeSura - 1]
          val nextAyah = (activeAyah ?: 1).coerceIn(1, surahObj.ayahCount)
          val targetPage = ReelsQuranRepository.quranInfo.getPageFromSuraAyah(activeSura, nextAyah)
            .coerceIn(1, ReelsQuranRepository.quranInfo.numberOfPages)
          if (activeReaderPage != targetPage) {
            activeReaderPage = targetPage
            pendingScrollTarget = SuraAyah(activeSura, nextAyah)
          }
          ReelsPreferences.saveLastRead(context, activeSura, nextAyah)
        }
      }
  }

  LaunchedEffect(openActivePlaybackTrigger) {
    if (openActivePlaybackTrigger > 0) {
      val st = app.reelsAudioPlayer.state.value
      val s = st.activeSura
      if (st.isActive && s != null && s in 1..114) {
        openReaderAt(s, st.activeAyah ?: 1)
        selectedHomeTab = ReelsHomeTab.HOME
      }
    }
  }

  LaunchedEffect(Unit) {
    withContext(Dispatchers.IO) {
      val cachedDailyFeed = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
      val cachedCatalog = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context)
      withContext(Dispatchers.Main) {
        catalog = cachedCatalog
        dailyVerseFeed = cachedDailyFeed
      }
      app.shareStudioDependencies.getAvailableQaris()
      ReelsTranslationCatalog.ensureBundledTranslationExtracted(context)
      val remoteCatalog = ReelsTranslationCatalog.fetchAndCacheCatalog(context, okHttpClient)
      val updatedTranslations = ReelsTranslationCatalog.updateAllOutdatedTranslations(
        context = context,
        okHttpClient = okHttpClient,
        catalog = remoteCatalog
      )
      val qariCatalogUpdated = DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = okHttpClient,
        isDebug = BuildConfig.DEBUG
      )
      ReelsAudioUpdater.checkAndApplyUpdates(
        context = context,
        okHttpClient = okHttpClient,
        qaris = app.shareStudioDependencies.getAvailableQaris(),
        forceCheck = false
      )
      val remoteDailyFeed = ReelsDailyVerseCatalog.fetchAndCacheFeed(context, okHttpClient)
      if (ReelsPreferences.isDailyNotificationEnabled(context)) {
        ReelsDailyNotificationManager.ensureDailyReminderScheduled(context)
      }
      withContext(Dispatchers.Main) {
        if (remoteCatalog != catalog) {
          catalog = remoteCatalog
        }
        if (remoteDailyFeed != dailyVerseFeed) {
          dailyVerseFeed = remoteDailyFeed
        }
        if (updatedTranslations > 0 || qariCatalogUpdated) {
          dataRevision += 1
        }
      }
    }
  }

  LaunchedEffect(pendingNotificationRequest, surahs) {
    val req = pendingNotificationRequest ?: return@LaunchedEffect
    onConsumeNotificationRequest()
    // A notification or widget tap is a fresh start: don't leave an old sheet over the destination.
    showJumpDialog = false
    showSurahPicker = false
    showTranslationsSheet = false
    showDisplaySheet = false
    showHomeSettingsScreen = false
    showAudioManagerSheet = false
    showReadingJournalSheet = false
    showWidgetsScreen = false
    showAboutScreen = false
    showKhatmahSheet = false
    showPrayerTimesSheet = false
    showNightCustomizeSheet = false
    showProtectionSheet = false
    showRuqyahSheet = false
    customRoutineSheet = null
    showRecitationsScreen = false
    showSavedTagsScreen = false
    tagPickerFromHomeItem = null
    ReelsAnalytics.logNotificationOpened(context, req.action)
    when (req.action) {
      ReelsDailyNotificationManager.ACTION_SHARE_VIDEO,
      ReelsDailyNotificationManager.ACTION_SHARE_IMAGE -> {
        rootScope.launch {
          val data = withContext(Dispatchers.IO) {
            ReelsTranslationCatalog.ensureBundledTranslationExtracted(context)
            ReelsQuranRepository.buildShareCardDataForRange(
              context = context,
              sura = req.sura,
              startAyah = req.startAyah,
              endAyah = req.endAyah,
              catalog = catalog
            )
          }
          val resolvedQariId = ReelsPreferences.getPreviewQariOverrideId(context)
            ?: req.qariId
            ?: ReelsPreferences.getDefaultQariId(context)
          context.startActivity(
            ShareAyahImageActivity.createIntent(
              context,
              data,
              isVideoMode = req.action == ReelsDailyNotificationManager.ACTION_SHARE_VIDEO,
              initialQariId = resolvedQariId
            )
          )
        }
      }
      ReelsDailyNotificationManager.ACTION_PREVIEW -> {
        openEntryInPreview(
          ReelsDailyVerseEntry(
            sura = req.sura,
            startAyah = req.startAyah,
            endAyah = req.endAyah,
            tag = req.tag,
            backgroundId = req.backgroundId,
            qariId = req.qariId
          )
        )
      }
      ReelsKhatmahReminderManager.ACTION_KHATMAH_LISTEN -> {
        endRecitation(false)
        selectedHomeTab = ReelsHomeTab.HOME
        openReaderAt(req.sura, req.startAyah)
        isReaderVideoMode = true
        pendingAutoPlayVideoSura = req.sura
        pendingAutoPlayVideoAyah = req.startAyah
        pendingAutoPlayVideoEndAyah = -1
      }
      ReelsKhatmahReminderManager.ACTION_KHATMAH_READ -> {
        selectedHomeTab = ReelsHomeTab.HOME
        isReaderVideoMode = false
        openReaderAt(req.sura, req.startAyah)
      }
      ReelsNightReminder.ACTION_NIGHT_RECITE -> {
        selectedHomeTab = ReelsHomeTab.HOME
        startNightRecitation()
      }
      ReelsProtectionReminder.ACTION_PROTECTION_RECITE -> {
        startProtection(ProtectionPeriod.fromKey(req.tag))
      }
      ReelsFriday.ACTION_FRIDAY_KAHF -> {
        startFridayKahf()
      }
      ReelsRecitationsWidget.ACTION_RECITE -> {
        selectedHomeTab = ReelsHomeTab.HOME
        when (val id = req.tag) {
          ReelsRecitationsWidget.ID_NIGHT, null -> startNightRecitation()
          ReelsRecitationsWidget.ID_PROTECTION -> startProtection(null)
          ReelsRecitationsWidget.ID_RUQYAH -> startRuqyah()
          else -> if (ReelsCustomRoutines.get(context, id) != null) {
            startCustomRoutine(id)
          } else {
            Toast.makeText(context, R.string.reels_routine_deleted, Toast.LENGTH_SHORT).show()
          }
        }
      }
      ReelsTodayWidget.ACTION_OPEN_PLAN -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showKhatmahSheet = true
      }
      ReelsTodayWidget.ACTION_OPEN_PRAYER_TIMES -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showPrayerTimesSheet = true
      }
      ReelsJourneyWidget.ACTION_OPEN_JOURNEY -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showReadingJournalSheet = true
      }
      ReelsDailyAyahWidget.ACTION_OPEN_DAILY_AYAH -> {
        openEntryInPreview(
          ReelsDailyVerseEntry(
            sura = req.sura,
            startAyah = req.startAyah,
            endAyah = req.endAyah
          )
        )
      }
      ReelsPush.ACTION_HOME -> {
        selectedHomeTab = ReelsHomeTab.HOME
      }
      ReelsPush.ACTION_QURAN -> {
        selectedHomeTab = ReelsHomeTab.QURAN
      }
      ReelsPush.ACTION_NIGHT_SETUP -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showNightCustomizeSheet = true
      }
      ReelsPush.ACTION_PROTECTION_SETUP -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showProtectionSheet = true
      }
      ReelsPush.ACTION_RUQYAH -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showRuqyahSheet = true
      }
      ReelsPush.ACTION_NEW_ROUTINE -> {
        selectedHomeTab = ReelsHomeTab.HOME
        customRoutineSheet = NEW_ROUTINE
      }
      ReelsPush.ACTION_JOURNEY -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showReadingJournalSheet = true
      }
      ReelsPush.ACTION_DAILY_VERSE -> {
        selectedHomeTab = ReelsHomeTab.HOME
        showHomeSettingsScreen = true
      }
      ReelsPush.ACTION_MESSAGE -> {
        selectedHomeTab = ReelsHomeTab.HOME
        req.pushMessage?.let { pushMessage = req.pushTitle to it }
      }
      ReelsPush.ACTION_URL -> {
        req.pushUrl?.let { url ->
          runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
          }
        }
      }
      else -> {
        openReaderAt(req.sura, req.startAyah)
      }
    }
  }

  ReelsAppTheme(darkTheme = isDarkTheme, darkStyle = darkThemeStyle) {
    val palette = LocalReelsPalette.current

    // "Alhamdulillah": a block read in the reader or the day's plan done, from anywhere.
    val readingCompletion by ReelsQuranDays.completion.collectAsState()
    readingCompletion?.let { ReelsReadingCompleteSheet(completion = it, palette = palette) }

    pushMessage?.let { (title, text) ->
      androidx.compose.material3.AlertDialog(
        onDismissRequest = { pushMessage = null },
        containerColor = palette.cardSurface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = title?.let { { Text(it) } },
        text = { Text(text) },
        confirmButton = {
          androidx.compose.material3.TextButton(onClick = { pushMessage = null }) { Text("OK") }
        },
        dismissButton = {
          androidx.compose.material3.TextButton(onClick = {
            val share = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, listOfNotNull(title, text).joinToString("\n\n"))
            }
            runCatching { context.startActivity(Intent.createChooser(share, null)) }
            pushMessage = null
          }) { Text("Share") }
        }
      )
    }

    if (activeReaderPage in 1..604) {
      val readerChrome = remember(styleRevision, dataRevision) {
        resolveReaderChromeColors(ReelsPreferences.getReadingTheme(context), darkThemeStyle)
      }
      // Reader top toolbar uses deep emerald/dark obsidian matching :app PagerActivity, while bottom
      // system navigation bar icons follow the active Reader theme's bottom dock surface.
      SideEffect {
        onSystemBarStylesRequested(false, !readerChrome.isDarkCanvas && !isReaderVideoMode)
      }
      BackHandler {
        if (isReaderVideoMode) {
          isReaderVideoMode = false
        } else {
          app.reelsAudioPlayer.stop(notify = false)
          pendingAutoPlayVideoSura = null
          pendingAutoPlayVideoAyah = null
          pendingAutoPlayVideoEndAyah = null
          activeReaderPage = 0
        }
      }
      MushafPageReaderScreen(
        surahs = surahs,
        currentPage = activeReaderPage,
        chrome = readerChrome,
        catalog = catalog,
        dataRevision = dataRevision,
        styleRevision = styleRevision,
        pendingScrollTarget = pendingScrollTarget,
        onClearPendingScroll = { pendingScrollTarget = null },
        isVideoMode = isReaderVideoMode,
        rootOverlayOpen = showJumpDialog || showSurahPicker || showTranslationsSheet || showDisplaySheet || showHomeSettingsScreen ||
          showAudioManagerSheet || showReadingJournalSheet || showKhatmahSheet || showNightCustomizeSheet || showProtectionSheet || showRuqyahSheet || customRoutineSheet != null ||
          showRecitationsScreen || showPrayerTimesSheet || showWidgetsScreen || showAboutScreen || showSavedTagsScreen || tagPickerFromHomeItem != null,
        pendingAutoPlayVideoTarget = if (pendingAutoPlayVideoSura != null && pendingAutoPlayVideoAyah != null) {
          Triple(
            pendingAutoPlayVideoSura!!,
            pendingAutoPlayVideoAyah!!,
            pendingAutoPlayVideoEndAyah ?: -1
          )
        } else {
          null
        },
        onConsumePendingAutoPlayVideo = {
          pendingAutoPlayVideoSura = null
          pendingAutoPlayVideoAyah = null
          pendingAutoPlayVideoEndAyah = null
        },
        onVideoRangeCompleted = onVideoRangeCompleted,
        night = recitationSteps.getOrNull(recitationIndex)?.let { step ->
          val session = recitationSession
          ReaderNightSession(
            segment = step.segment,
            banner = session?.title(context, recitationIndex),
            icon = session?.routine?.icon ?: BeforeSleepIcon,
            cardShowing = recitationPauseEndsAt != null || completedRoutine != null,
            onNext = { goToRecitationStep(recitationIndex + 1) },
            onPrevious = { goToRecitationStep(recitationIndex - 1) },
            onOpenSettings = when (session?.settings) {
              RecitationSettings.BEFORE_SLEEP -> ({ showNightCustomizeSheet = true })
              RecitationSettings.PROTECTION -> ({ showProtectionSheet = true })
              RecitationSettings.RUQYAH -> ({ showRuqyahSheet = true })
              RecitationSettings.CUSTOM -> session.customId?.let { id -> { customRoutineSheet = id } }
              null -> null
            }
          )
        },
        onSetVideoMode = { enabled ->
          isReaderVideoMode = enabled
          if (!enabled) {
            endRecitation(true)
            pendingAutoPlayVideoSura = null
            pendingAutoPlayVideoAyah = null
            pendingAutoPlayVideoEndAyah = null
          }
        },
        onNavigateVideoSurah = { next, startAyah, autoPlay ->
          if (autoPlay) {
            pendingAutoPlayVideoSura = next.number
            pendingAutoPlayVideoAyah = startAyah
            pendingAutoPlayVideoEndAyah = null
          }
          openReaderAt(next.number, startAyah)
        },
        onPageChanged = { newPage ->
          val clamped = newPage.coerceIn(1, ReelsQuranRepository.quranInfo.numberOfPages)
          if (activeReaderPage != clamped) {
            activeReaderPage = clamped
          }
        },
        onJumpToSurahAyah = { target ->
          openReaderAt(target.sura, target.ayah)
        },
        onRefreshStyle = { styleRevision++ },
        onOpenJumpDialog = { showJumpDialog = true },
        onOpenSurahPicker = { showSurahPicker = true },
        onOpenTranslations = { showTranslationsSheet = true },
        onOpenDisplaySettings = { showDisplaySheet = true },
        onOpenAudioManager = { showAudioManagerSheet = true },
        onBack = {
          endRecitation(true)
          isReaderVideoMode = false
          pendingAutoPlayVideoSura = null
          pendingAutoPlayVideoAyah = null
          pendingAutoPlayVideoEndAyah = null
          activeReaderPage = 0
        }
      )
      val pauseEndsAt = recitationPauseEndsAt
      val session = recitationSession
      val pausedIndex = recitationIndex
      val pauseNote = recitationSteps.getOrNull(pausedIndex)?.pauseAfter?.noteRes
      if (pauseEndsAt != null && session != null && pauseNote != null && isReaderVideoMode) {
        RecitationPauseCard(
          icon = session.routine.icon,
          noteRes = pauseNote,
          countdown = { seconds ->
            ReelsRecitationEngine.countdown(context, session.routine, session.steps, pausedIndex, seconds)
          },
          endsAtMillis = pauseEndsAt,
          onContinue = { goToRecitationStep(recitationIndex + 1) }
        )
      }
      completedRoutine?.let { routine ->
        RecitationCompletionCard(
          routine = routine,
          onDone = {
            completedRoutine = null
            app.reelsAudioPlayer.stop(notify = false)
            isReaderVideoMode = false
            pendingAutoPlayVideoSura = null
            pendingAutoPlayVideoAyah = null
            pendingAutoPlayVideoEndAyah = null
            activeReaderPage = 0
          }
        )
      }
    } else if (showSavedTagsScreen) {
      SideEffect {
        val useDarkIcons = !palette.isDark
        onSystemBarStylesRequested(useDarkIcons, useDarkIcons)
      }
      BackHandler {
        showSavedTagsScreen = false
      }
      ReelsSavedTagsScreen(
        surahs = surahs,
        onOpenRead = { targetSura, targetAyah ->
          isReaderVideoMode = false
          openReaderAt(targetSura, targetAyah)
        },
        onPracticeVideoMode = { targetSura, startAyah, endAyah ->
          endRecitation(false)
          pendingAutoPlayVideoSura = targetSura
          pendingAutoPlayVideoAyah = startAyah
          pendingAutoPlayVideoEndAyah = endAyah
          isReaderVideoMode = true
          openReaderAt(targetSura, startAyah)
        },
        onCreateVideo = { targetSura, startAyah, endAyah ->
          rootScope.launch {
            val data = withContext(Dispatchers.IO) {
              ReelsQuranRepository.buildShareCardDataForRange(
                context = context,
                sura = targetSura,
                startAyah = startAyah,
                endAyah = endAyah,
                catalog = catalog
              )
            }
            context.startActivity(
              ShareAyahImageActivity.createIntent(
                context,
                data,
                isVideoMode = true,
                initialQariId = ReelsPreferences.getDefaultQariId(context)
              )
            )
          }
        },
        onEditItem = { item ->
          tagPickerFromHomeItem = item
        },
        onBack = { showSavedTagsScreen = false }
      )
    } else {
      val exportCoordinatorState by VideoExportCoordinator.state.collectAsState()
      val isVideoExportRunning = exportCoordinatorState is VideoExportJobState.Running
      var isMyVideosPreviewOpen by remember { mutableStateOf(false) }
      val hideHomeBottomBar = selectedHomeTab == ReelsHomeTab.MY_VIDEOS && isMyVideosPreviewOpen
      BackHandler(enabled = selectedHomeTab != ReelsHomeTab.HOME && !hideHomeBottomBar) {
        selectedHomeTab = ReelsHomeTab.HOME
      }
      val useImmersivePreviewChrome = selectedHomeTab == ReelsHomeTab.PREVIEW || hideHomeBottomBar
      // Index toolbar uses :app's warm ivory surface (#FFFDF9) in Light or #0A1A14 in Dark;
      // Full-screen Reels preview and full-screen My Videos playback render dark-scrimmed
      // video under both status and navigation bars regardless of Light/Dark app theme.
      SideEffect {
        val useDarkIcons = !palette.isDark && !useImmersivePreviewChrome
        onSystemBarStylesRequested(useDarkIcons, useDarkIcons)
      }
      val anyHomeModalOpen = showJumpDialog || showTranslationsSheet || showDisplaySheet || showHomeSettingsScreen ||
        showAudioManagerSheet || showReadingJournalSheet || showKhatmahSheet || showPrayerTimesSheet || showWidgetsScreen || showAboutScreen ||
        tagPickerFromHomeItem != null
      val homeTabStateHolder = rememberSaveableStateHolder()
      Column(
        modifier = Modifier
          .fillMaxSize()
          .background(if (useImmersivePreviewChrome) Color(0xFF0A0E0C) else palette.background)
      ) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
        ) {
          homeTabStateHolder.SaveableStateProvider(selectedHomeTab) {
            when (selectedHomeTab) {
              ReelsHomeTab.HOME, ReelsHomeTab.QURAN -> {
                ReelsIndexShell(
                  section = selectedHomeTab,
                  onOpenQuranTab = { selectedHomeTab = ReelsHomeTab.QURAN },
                  surahs = surahs,
                  catalog = catalog,
                  dailyVerseFeed = dailyVerseFeed,
                  bookmarksSnapshot = bookmarksSnapshot,
                  khatmahState = khatmahPlanState,
                  dataRevision = dataRevision,
                  notifRevision = notifRevision,
                  onOpenJumpDialog = { showJumpDialog = true },
                  onOpenSavedTags = { showSavedTagsScreen = true },
                  onOpenTranslations = { showTranslationsSheet = true },
                  onOpenDisplaySettings = { showHomeSettingsScreen = true },
                  onOpenReadingJournal = { showReadingJournalSheet = true },
                  onOpenWidgets = { showWidgetsScreen = true },
                  onOpenKhatmahPlan = { showKhatmahSheet = true },
                  onOpenPrayerTimes = { showPrayerTimesSheet = true },
                  onOpenKhatmahBlock = openKhatmahBlock,
                  onDailyNotificationChanged = { notifRevision++ },
                  onPlayDailyVerseInPreview = openEntryInPreview,
                  nightRevision = nightRevision,
                  onStartNightRecitation = startNightRecitation,
                  onOpenNightCustomize = { showNightCustomizeSheet = true },
                  onStartProtection = { startProtection(it) },
                  onOpenProtectionCustomize = { showProtectionSheet = true },
                  onStartRuqyah = startRuqyah,
                  onOpenRuqyah = { showRuqyahSheet = true },
                  onStartCustomRoutine = startCustomRoutine,
                  onOpenCustomRoutine = { customRoutineSheet = it ?: NEW_ROUTINE },
                  onOpenRecitations = { showRecitationsScreen = true },
                  onOpenAbout = { showAboutScreen = true },
                  onStartFridayKahf = startFridayKahf,
                  onReadKahf = {
                    selectedHomeTab = ReelsHomeTab.HOME
                    isReaderVideoMode = false
                    openReaderAt(ReelsFriday.KAHF, 1)
                  },
                  onOpenSurah = { surah, targetAyah ->
                    openReaderAt(surah.number, targetAyah ?: 1)
                  }
                )
              }
              ReelsHomeTab.PREVIEW -> {
                PreviewTabScreen(
                  isTabActive = !anyHomeModalOpen,
                  surahs = surahs,
                  catalog = catalog,
                  dailyVerseFeed = dailyVerseFeed ?: ReelsDailyVerseCatalog.defaultFeed(),
                  dataRevision = dataRevision,
                  styleRevision = styleRevision,
                  shuffleSeed = previewShuffleSeed,
                  pendingLaunchTarget = pendingPreviewLaunch,
                  onConsumePendingLaunchTarget = { pendingPreviewLaunch = null },
                  onOpenAudioManager = { showAudioManagerSheet = true },
                  onOpenSurah = { surah, targetAyah ->
                    openReaderAt(surah.number, targetAyah ?: 1)
                  }
                )
              }
              ReelsHomeTab.MY_VIDEOS -> {
                GeneratedVideosTabContent(
                  darkTheme = palette.isDark,
                  embeddedInTab = true,
                  onFullScreenPreviewChanged = { isMyVideosPreviewOpen = it }
                )
              }
            }
          }
        }
        if (!hideHomeBottomBar) {
          ReelsHomeBottomBar(
            selectedTab = selectedHomeTab,
            immersiveDark = useImmersivePreviewChrome,
            isVideoExportRunning = isVideoExportRunning,
            onSelectTab = { selectedHomeTab = it }
          )
        }
      }
    }

    if (showOnboarding) {
      ReelsOnboardingDialog(
        catalog = catalog,
        okHttpClient = okHttpClient,
        dismissible = ReelsPreferences.hasCompletedOnboarding(context),
        onCompleted = {
          showOnboarding = false
          dataRevision++
          styleRevision++
        },
        onDismiss = { showOnboarding = false }
      )
    }

    if (showHomeSettingsScreen) {
      HomeSettingsScreen(
        catalog = catalog,
        dataRevision = dataRevision,
        onOpenTranslations = { showTranslationsSheet = true },
        onStyleChanged = { styleRevision++ },
        onContentModeChanged = {
          dataRevision++
          styleRevision++
        },
        onDailyNotificationChanged = { notifRevision++ },
        onOpenAudioManager = { showAudioManagerSheet = true },
        nightRevision = nightRevision,
        onNightChanged = { nightRevision++ },
        onOpenNightCustomize = { showNightCustomizeSheet = true },
        onOpenProtectionCustomize = { showProtectionSheet = true },
        onDismiss = { showHomeSettingsScreen = false }
      )
    }

    if (showTranslationsSheet) {
      TranslationsManagerSheet(
        catalog = catalog,
        okHttpClient = okHttpClient,
        onCatalogUpdated = { updated -> catalog = updated },
        onTranslationsChanged = {
          dataRevision++
          styleRevision++
        },
        onDismiss = { showTranslationsSheet = false }
      )
    }

    if (showDisplaySheet) {
      DisplaySettingsSheet(
        catalog = catalog,
        dataRevision = dataRevision,
        onOpenTranslations = { showTranslationsSheet = true },
        onStyleChanged = {
          styleRevision++
        },
        onContentModeChanged = {
          dataRevision++
          styleRevision++
        },
        onOpenAudioManager = { showAudioManagerSheet = true },
        onDismiss = { showDisplaySheet = false }
      )
    }

    if (showReadingJournalSheet) {
      QuranReadingJournalSheet(
        surahs = surahs,
        onOpenKhatmahPlan = { showKhatmahSheet = true },
        onOpenSurah = { surah ->
          showReadingJournalSheet = false
          openReaderAt(surah.number, 1)
        },
        onDismiss = { showReadingJournalSheet = false }
      )
    }

    if (showWidgetsScreen) {
      ReelsWidgetsScreen(onDismiss = { showWidgetsScreen = false })
    }

    if (showAboutScreen) {
      AboutScreen(palette = palette, onDismiss = { showAboutScreen = false })
    }

    if (showPrayerTimesSheet) {
      ReelsPrayerTimesSheet(
        onOpenBlock = { block ->
          showPrayerTimesSheet = false
          showHomeSettingsScreen = false
          openKhatmahBlock(block, false)
        },
        onReciteNight = {
          showPrayerTimesSheet = false
          showHomeSettingsScreen = false
          startNightRecitation()
        },
        onOpenPlan = {
          showPrayerTimesSheet = false
          showHomeSettingsScreen = false
          showKhatmahSheet = true
        },
        onDismiss = { showPrayerTimesSheet = false }
      )
    }

    if (showKhatmahSheet) {
      ReelsKhatmahSheet(
        surahs = surahs,
        onOpenBlock = openKhatmahBlock,
        onSystemBarStylesRequested = onSystemBarStylesRequested,
        onDismiss = { showKhatmahSheet = false }
      )
    }

    val editingHomeItem = tagPickerFromHomeItem
    if (editingHomeItem != null) {
      val surahName = surahs.firstOrNull { it.number == editingHomeItem.sura }?.name
        ?: "Surah ${editingHomeItem.sura}"
      ReelsTagPickerSheet(
        sura = editingHomeItem.sura,
        startAyah = editingHomeItem.startAyah,
        endAyah = editingHomeItem.endAyah,
        surahName = surahName,
        onDismiss = { tagPickerFromHomeItem = null }
      )
    }

    // Recitations: every routine; its settings open over it as pages (as sheets over Video Mode).
    if (showRecitationsScreen) {
      RecitationsScreen(
        palette = palette,
        nightRevision = nightRevision,
        onPlay = { entry ->
          showRecitationsScreen = false
          showHomeSettingsScreen = false
          when (entry.settings) {
            RecitationSettings.BEFORE_SLEEP -> startNightRecitation()
            RecitationSettings.PROTECTION -> startProtection(null)
            RecitationSettings.RUQYAH -> startRuqyah()
            RecitationSettings.CUSTOM -> entry.customId?.let(startCustomRoutine)
          }
        },
        onOpen = { entry ->
          when (entry.settings) {
            RecitationSettings.BEFORE_SLEEP -> showNightCustomizeSheet = true
            RecitationSettings.PROTECTION -> showProtectionSheet = true
            RecitationSettings.RUQYAH -> showRuqyahSheet = true
            RecitationSettings.CUSTOM -> customRoutineSheet = entry.customId
          }
        },
        onNewRoutine = { customRoutineSheet = NEW_ROUTINE },
        onDismiss = { showRecitationsScreen = false }
      )
    }

    customRoutineSheet?.let { id ->
      CustomRoutineSheet(
        palette = palette,
        routineId = id.takeUnless { it == NEW_ROUTINE },
        onRecite = { routineId ->
          customRoutineSheet = null
          showRecitationsScreen = false
          startCustomRoutine(routineId)
        },
        onPracticeHifz = practiceHifz,
        onDismiss = { customRoutineSheet = null },
        asPage = !isReaderVideoMode
      )
    }

    if (showRuqyahSheet) {
      RuqyahSheet(
        palette = palette,
        onRecite = {
          showRuqyahSheet = false
          showRecitationsScreen = false
          startRuqyah()
        },
        onDismiss = { showRuqyahSheet = false },
        asPage = !isReaderVideoMode
      )
    }

    if (showProtectionSheet) {
      ProtectionCustomizeSheet(palette = palette, onDismiss = { showProtectionSheet = false }, asPage = !isReaderVideoMode)
    }

    if (showNightCustomizeSheet) {
      NightRecitationCustomizeSheet(
        palette = palette,
        onChanged = { nightRevision++ },
        onDismiss = { showNightCustomizeSheet = false },
        asPage = !isReaderVideoMode
      )
    }

    if (showAudioManagerSheet) {
      AudioManagerSheet(
        surahs = surahs,
        onAudioChanged = {
          dataRevision++
          styleRevision++
        },
        onDismiss = { showAudioManagerSheet = false }
      )
    }

    if (showSurahPicker && activeReaderPage in 1..604) {
      val currentSurahNum = ReelsQuranRepository.quranInfo.getSuraOnPage(activeReaderPage).coerceIn(1, 114)
      SurahPickerSheet(
        surahs = surahs,
        currentSurahNumber = currentSurahNum,
        onSurahSelected = { next ->
          if (isReaderVideoMode) {
            pendingAutoPlayVideoSura = next.number
            pendingAutoPlayVideoAyah = 1
          }
          openReaderAt(next.number, 1)
        },
        onDismiss = { showSurahPicker = false }
      )
    }

    if (showJumpDialog) {
      val initialTarget = if (activeReaderPage in 1..604) {
        val last = ReelsPreferences.getLastRead(context)
        if (last != null &&
          ReelsQuranRepository.quranInfo.getPageFromSuraAyah(last.first, last.second) == activeReaderPage
        ) {
          last
        } else {
          val leadSura = ReelsQuranRepository.quranInfo.getSuraOnPage(activeReaderPage).coerceIn(1, 114)
          val leadAyah = ReelsQuranRepository.quranInfo.getFirstAyahOnPage(activeReaderPage).coerceAtLeast(1)
          leadSura to leadAyah
        }
      } else {
        ReelsPreferences.getLastRead(context) ?: (1 to 1)
      }
      ReelsJumpDialog(
        surahs = surahs,
        initialSura = initialTarget.first,
        initialAyah = initialTarget.second,
        onJumpToAyah = { targetSurah, targetAyah ->
          openReaderAt(targetSurah.number, targetAyah)
        },
        onMakeReelFromAyah = { targetSurah, targetAyah ->
          rootScope.launch {
            val data = withContext(Dispatchers.IO) {
              ReelsQuranRepository.buildShareCardDataForRange(
                context = context,
                sura = targetSurah.number,
                startAyah = targetAyah,
                endAyah = targetAyah,
                catalog = catalog
              )
            }
            context.startActivity(
              ShareAyahImageActivity.createIntent(
                context,
                data,
                isVideoMode = true,
                initialQariId = ReelsPreferences.getDefaultQariId(context)
              )
            )
          }
        },
        onDismiss = { showJumpDialog = false }
      )
    }
  }
}

@Composable
private fun ReelsIndexShell(
  section: ReelsHomeTab,
  onOpenQuranTab: () -> Unit,
  surahs: List<ReelsSurahInfo>,
  catalog: List<ReelsTranslationItem>,
  dailyVerseFeed: ReelsDailyVerseFeed?,
  bookmarksSnapshot: ReelsBookmarksSnapshot,
  khatmahState: KhatmahPlanState,
  dataRevision: Int,
  notifRevision: Int,
  onOpenJumpDialog: () -> Unit,
  onOpenSavedTags: () -> Unit,
  onOpenTranslations: () -> Unit,
  onOpenDisplaySettings: () -> Unit,
  onOpenReadingJournal: () -> Unit,
  onOpenWidgets: () -> Unit = {},
  onOpenKhatmahPlan: () -> Unit,
  onOpenPrayerTimes: () -> Unit = {},
  onOpenKhatmahBlock: (KhatmahBlock, Boolean) -> Unit,
  onDailyNotificationChanged: () -> Unit,
  onPlayDailyVerseInPreview: (ReelsDailyVerseEntry) -> Unit,
  nightRevision: Int,
  onStartNightRecitation: () -> Unit,
  onOpenNightCustomize: () -> Unit,
  onStartProtection: (ProtectionPeriod?) -> Unit = {},
  onOpenProtectionCustomize: () -> Unit = {},
  onStartRuqyah: () -> Unit = {},
  onOpenRuqyah: () -> Unit = {},
  onStartCustomRoutine: (String) -> Unit = {},
  onOpenCustomRoutine: (String?) -> Unit = {},
  onOpenRecitations: () -> Unit = {},
  onOpenAbout: () -> Unit = {},
  onStartFridayKahf: () -> Unit = {},
  onReadKahf: () -> Unit = {},
  onOpenSurah: (ReelsSurahInfo, Int?) -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  var isSearchExpanded by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  val searchFocusRequester = remember { FocusRequester() }
  var showMoreMenu by remember { mutableStateOf(false) }

  LaunchedEffect(isSearchExpanded) {
    if (isSearchExpanded) {
      searchFocusRequester.requestFocus()
    }
  }

  BackHandler(enabled = isSearchExpanded) {
    isSearchExpanded = false
    searchQuery = ""
  }

  val activeLangCode = remember(catalog, dataRevision) {
    val active = ReelsQuranRepository.resolveActiveTranslationItems(context, catalog)
    when {
      active.isEmpty() -> "AR"
      active.size == 1 -> active.first().languageCode.uppercase()
      else -> "${active.size}×"
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(palette.background)
  ) {
    // 1. Branded Video Quran Toolbar (obsidian-emerald crest + obsidian/ivory chrome)
    Surface(color = palette.toolbarBg) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .height(56.dp)
          .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (isSearchExpanded) {
          IconButton(
            onClick = {
              isSearchExpanded = false
              searchQuery = ""
            },
            modifier = Modifier.size(36.dp)
          ) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = null,
              tint = palette.textPrimary
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Box(
            modifier = Modifier
              .weight(1f)
              .padding(vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
          ) {
            if (searchQuery.isEmpty()) {
              Text(
                text = stringResource(R.string.reels_search_hint),
                color = palette.textSecondary.copy(alpha = 0.65f),
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            BasicTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              singleLine = true,
              textStyle = TextStyle(
                color = palette.textPrimary,
                fontSize = 15.sp
              ),
              cursorBrush = SolidColor(palette.emeraldAccent),
              modifier = Modifier
                .fillMaxWidth()
                .focusRequester(searchFocusRequester)
            )
          }
          if (searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { searchQuery = "" },
              modifier = Modifier.size(36.dp)
            ) {
              Icon(
                Icons.Filled.Close,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(20.dp)
              )
            }
          }
        } else {
          val toolbarIconTint = if (palette.isDark) palette.textPrimary else palette.iconNeutral
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = palette.emeraldDeep,
              border = BorderStroke(
                1.dp,
                if (palette.isDark) palette.activeBorder else palette.emeraldMid
              ),
              modifier = Modifier.size(26.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                PreviewStudioCardIcon(
                  tint = Color(0xFFF4F6F5),
                  selected = true,
                  modifier = Modifier.size(15.dp)
                )
              }
            }
            Spacer(modifier = Modifier.width(9.dp))
            Text(
              text = if (section == ReelsHomeTab.QURAN) {
                stringResource(R.string.reels_tab_quran)
              } else {
                stringResource(R.string.app_name)
              },
              color = palette.textPrimary,
              fontSize = 18.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          IconButton(
            onClick = onOpenSavedTags,
            modifier = Modifier.size(34.dp)
          ) {
            Icon(
              imageVector = if (bookmarksSnapshot.items.isNotEmpty()) {
                Icons.Filled.Bookmarks
              } else {
                Icons.Outlined.Bookmarks
              },
              contentDescription = stringResource(R.string.reels_saved_tags_entry),
              tint = if (bookmarksSnapshot.items.isNotEmpty()) palette.goldAccent else toolbarIconTint,
              modifier = Modifier.size(20.dp)
            )
          }
          IconButton(
            onClick = { isSearchExpanded = true },
            modifier = Modifier.size(34.dp)
          ) {
            Icon(
              Icons.Filled.Search,
              contentDescription = stringResource(R.string.reels_search_hint),
              tint = toolbarIconTint,
              modifier = Modifier.size(21.dp)
            )
          }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.badgeBg,
            border = BorderStroke(1.dp, palette.cardStroke),
            modifier = Modifier
              .padding(horizontal = 3.dp)
              .clickable(onClick = onOpenTranslations)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
              Icon(
                Icons.Filled.Translate,
                contentDescription = stringResource(R.string.reels_languages_button),
                tint = toolbarIconTint,
                modifier = Modifier.size(14.dp)
              )
              Text(
                text = activeLangCode,
                color = toolbarIconTint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          IconButton(
            onClick = onOpenDisplaySettings,
            modifier = Modifier.size(34.dp)
          ) {
            Icon(
              Icons.Filled.Tune,
              contentDescription = stringResource(R.string.reels_appearance_label),
              tint = toolbarIconTint,
              modifier = Modifier.size(20.dp)
            )
          }

          Box {
            IconButton(
              onClick = { showMoreMenu = true },
              modifier = Modifier.size(34.dp)
            ) {
              Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.reels_more_options_desc),
                tint = toolbarIconTint,
                modifier = Modifier.size(20.dp)
              )
            }
            DropdownMenu(
              expanded = showMoreMenu,
              onDismissRequest = { showMoreMenu = false },
              containerColor = palette.cardSurface
            ) {
              DropdownMenuItem(
                text = {
                  val savedLabel = if (bookmarksSnapshot.items.isNotEmpty()) {
                    "${stringResource(R.string.reels_saved_tags_title)} (${bookmarksSnapshot.items.size})"
                  } else {
                    stringResource(R.string.reels_saved_tags_title)
                  }
                  Text(savedLabel, color = palette.textPrimary)
                },
                leadingIcon = {
                  Icon(
                    Icons.Filled.Bookmarks,
                    contentDescription = null,
                    tint = palette.goldAccent
                  )
                },
                onClick = {
                  showMoreMenu = false
                  onOpenSavedTags()
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_jump_title), color = palette.textPrimary) },
                leadingIcon = {
                  Icon(
                    painter = painterResource(id = R.drawable.ic_jump_ayah),
                    contentDescription = null,
                    tint = palette.iconNeutral,
                    modifier = Modifier.size(20.dp)
                  )
                },
                onClick = {
                  showMoreMenu = false
                  onOpenJumpDialog()
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_khatmah_title), color = palette.textPrimary) },
                leadingIcon = {
                  Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = if (khatmahState.isActive) palette.goldAccent else palette.iconNeutral
                  )
                },
                onClick = {
                  showMoreMenu = false
                  onOpenKhatmahPlan()
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_journal_title), color = palette.textPrimary) },
                leadingIcon = {
                  Icon(
                    Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = palette.goldAccent
                  )
                },
                onClick = {
                  showMoreMenu = false
                  onOpenReadingJournal()
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_routines_settings_title), color = palette.textPrimary) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null, tint = palette.iconNeutral) },
                onClick = {
                  showMoreMenu = false
                  onOpenRecitations()
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_prayer_settings_title), color = palette.textPrimary) },
                leadingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null, tint = palette.iconNeutral) },
                onClick = {
                  showMoreMenu = false
                  onOpenPrayerTimes()
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_widgets_title), color = palette.textPrimary) },
                leadingIcon = { Icon(Icons.Filled.Widgets, contentDescription = null, tint = palette.iconNeutral) },
                onClick = {
                  showMoreMenu = false
                  onOpenWidgets()
                }
              )
              HorizontalDivider(color = palette.rowDivider, thickness = 0.7.dp)
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_rate_app_title), color = palette.textPrimary) },
                leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null, tint = palette.iconNeutral) },
                onClick = {
                  showMoreMenu = false
                  ReelsAppInfoActions.openRateApp(context)
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_share_app_title), color = palette.textPrimary) },
                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, tint = palette.iconNeutral) },
                onClick = {
                  showMoreMenu = false
                  ReelsAppInfoActions.shareApp(context)
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_more_apps_title), color = palette.textPrimary) },
                leadingIcon = { Icon(Icons.Filled.Apps, contentDescription = null, tint = palette.iconNeutral) },
                onClick = {
                  showMoreMenu = false
                  ReelsAppInfoActions.openMoreApps(context)
                }
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.reels_about_us_title), color = palette.textPrimary) },
                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = palette.iconNeutral) },
                onClick = {
                  showMoreMenu = false
                  onOpenAbout()
                }
              )
            }
          }
        }
      }
    }

    HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

    // 2. Main Body: Search Results OR Calm Home (Continue Reading + Daily Verse + All 114 Surahs)
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
    ) {
      if (isSearchExpanded) {
        ReelsSearchResultsContent(
          query = searchQuery,
          surahs = surahs,
          catalog = catalog,
          dataRevision = dataRevision,
          onSuggestionClick = { suggestion -> searchQuery = suggestion },
          onOpenSurah = { surah, ayah ->
            isSearchExpanded = false
            searchQuery = ""
            onOpenSurah(surah, ayah)
          }
        )
      } else {
        ReelsSurahsIndexContent(
          surahs = surahs,
          catalog = catalog,
          dailyVerseFeed = dailyVerseFeed,
          bookmarksSnapshot = bookmarksSnapshot,
          khatmahState = khatmahState,
          searchQuery = "",
          showCards = section == ReelsHomeTab.HOME,
          showSurahs = section == ReelsHomeTab.QURAN,
          onOpenQuranTab = onOpenQuranTab,
          onOpenJumpDialog = onOpenJumpDialog,
          dataRevision = dataRevision,
          notifRevision = notifRevision,
          onOpenSavedTags = onOpenSavedTags,
          onOpenReadingJournal = onOpenReadingJournal,
          onOpenKhatmahPlan = onOpenKhatmahPlan,
          onOpenPrayerTimes = onOpenPrayerTimes,
          onOpenKhatmahBlock = onOpenKhatmahBlock,
          onDailyNotificationChanged = onDailyNotificationChanged,
          onPlayDailyVerseInPreview = onPlayDailyVerseInPreview,
          nightRevision = nightRevision,
          onStartNightRecitation = onStartNightRecitation,
          onOpenNightCustomize = onOpenNightCustomize,
          onStartProtection = onStartProtection,
          onOpenProtectionCustomize = onOpenProtectionCustomize,
          onStartRuqyah = onStartRuqyah,
          onOpenRuqyah = onOpenRuqyah,
          onStartCustomRoutine = onStartCustomRoutine,
          onOpenCustomRoutine = onOpenCustomRoutine,
          onOpenRecitations = onOpenRecitations,
          onStartFridayKahf = onStartFridayKahf,
          onReadKahf = onReadKahf,
          onOpenSurah = onOpenSurah
        )
      }
    }
  }
}

@Composable
private fun ReelsHomeBottomBar(
  selectedTab: ReelsHomeTab,
  immersiveDark: Boolean = false,
  isVideoExportRunning: Boolean = false,
  onSelectTab: (ReelsHomeTab) -> Unit
) {
  val palette = LocalReelsPalette.current
  val barBg = if (immersiveDark) Color(0xFF0A0E0C) else palette.toolbarBg
  val dividerColor = if (immersiveDark) Color.White.copy(alpha = 0.12f) else palette.rowDivider
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(barBg)
      .navigationBarsPadding()
  ) {
    HorizontalDivider(color = dividerColor, thickness = 0.8.dp)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(58.dp)
        .padding(horizontal = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ReelsHomeTabItem(
        selected = selectedTab == ReelsHomeTab.HOME,
        label = stringResource(R.string.reels_tab_home),
        immersiveDark = immersiveDark,
        modifier = Modifier.weight(1f),
        onClick = { onSelectTab(ReelsHomeTab.HOME) },
        icon = { tint ->
          Icon(
            imageVector = Icons.Filled.Home,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
          )
        }
      )
      ReelsHomeTabItem(
        selected = selectedTab == ReelsHomeTab.QURAN,
        label = stringResource(R.string.reels_tab_quran),
        immersiveDark = immersiveDark,
        modifier = Modifier.weight(1f),
        onClick = { onSelectTab(ReelsHomeTab.QURAN) },
        icon = { tint ->
          Icon(
            imageVector = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
          )
        }
      )
      ReelsHomeTabItem(
        selected = selectedTab == ReelsHomeTab.PREVIEW,
        label = stringResource(R.string.reels_tab_preview),
        immersiveDark = immersiveDark,
        modifier = Modifier.weight(1f),
        onClick = { onSelectTab(ReelsHomeTab.PREVIEW) },
        icon = { tint ->
          PreviewStudioCardIcon(
            tint = tint,
            selected = selectedTab == ReelsHomeTab.PREVIEW,
            modifier = Modifier.size(20.dp)
          )
        }
      )
      ReelsHomeTabItem(
        selected = selectedTab == ReelsHomeTab.MY_VIDEOS,
        label = stringResource(R.string.reels_tab_my_videos),
        immersiveDark = immersiveDark,
        modifier = Modifier.weight(1f),
        onClick = { onSelectTab(ReelsHomeTab.MY_VIDEOS) },
        icon = { tint ->
          Box(contentAlignment = Alignment.TopEnd) {
            Icon(
              imageVector = Icons.Filled.VideoLibrary,
              contentDescription = null,
              tint = tint,
              modifier = Modifier.size(20.dp)
            )
            if (isVideoExportRunning) {
              Box(
                modifier = Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(
                    if (immersiveDark) Color(0xFFF4F6F5) else palette.emeraldAccent
                  )
              )
            }
          }
        }
      )
    }
  }
}

@Composable
private fun ReelsHomeTabItem(
  selected: Boolean,
  label: String,
  immersiveDark: Boolean = false,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
  icon: @Composable (Color) -> Unit
) {
  val palette = LocalReelsPalette.current
  val contentTint = when {
    immersiveDark && selected -> Color(0xFFF4F6F5)
    immersiveDark -> Color.White.copy(alpha = 0.68f)
    selected && palette.isDark -> palette.onAccentFill
    selected -> palette.emeraldAccent
    else -> palette.textSecondary
  }
  val activePillBg = when {
    immersiveDark && selected -> Color(0xFF0E3F30)
    selected && palette.isDark -> palette.accentFill
    selected -> palette.badgeBg
    else -> Color.Transparent
  }
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(999.dp))
        .background(activePillBg)
        .padding(horizontal = 16.dp, vertical = 3.dp),
      contentAlignment = Alignment.Center
    ) {
      icon(contentTint)
    }
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = label,
      // The label sits below the pill, so a selected tab in Dark uses text colour, not on-pill colour.
      color = if (selected && palette.isDark && !immersiveDark) palette.textPrimary else contentTint,
      fontSize = 11.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

/**
 * Triangle-free vertical 9:16 Studio Preview card icon (rounded portrait frame with subtle
 * calligraphic lines and crest dot).
 */
@Composable
private fun PreviewStudioCardIcon(
  tint: Color,
  selected: Boolean,
  modifier: Modifier = Modifier
) {
  Canvas(modifier = modifier) {
    val frameW = size.width * 0.62f
    val frameH = size.height * 0.86f
    val left = (size.width - frameW) / 2f
    val top = (size.height - frameH) / 2f
    val corner = frameW * 0.24f
    val strokeW = size.minDimension * 0.095f

    if (selected) {
      drawRoundRect(
        color = tint.copy(alpha = 0.14f),
        topLeft = Offset(left, top),
        size = Size(frameW, frameH),
        cornerRadius = CornerRadius(corner, corner)
      )
    }
    drawRoundRect(
      color = tint,
      topLeft = Offset(left, top),
      size = Size(frameW, frameH),
      cornerRadius = CornerRadius(corner, corner),
      style = Stroke(width = strokeW)
    )
    // Two soft horizontal verse lines + top center bar inside preview frame
    val lineH = strokeW * 0.95f
    drawRoundRect(
      color = tint,
      topLeft = Offset(left + frameW * 0.22f, top + frameH * 0.34f),
      size = Size(frameW * 0.56f, lineH),
      cornerRadius = CornerRadius(lineH / 2f, lineH / 2f)
    )
    drawRoundRect(
      color = tint,
      topLeft = Offset(left + frameW * 0.28f, top + frameH * 0.52f),
      size = Size(frameW * 0.44f, lineH),
      cornerRadius = CornerRadius(lineH / 2f, lineH / 2f)
    )
    drawRoundRect(
      color = tint,
      topLeft = Offset(left + frameW * 0.36f, top + frameH * 0.70f),
      size = Size(frameW * 0.28f, lineH),
      cornerRadius = CornerRadius(lineH / 2f, lineH / 2f)
    )
  }
}

@Composable
private fun ReelsSearchResultsContent(
  query: String,
  surahs: List<ReelsSurahInfo>,
  catalog: List<ReelsTranslationItem>,
  dataRevision: Int,
  onSuggestionClick: (String) -> Unit,
  onOpenSurah: (ReelsSurahInfo, Int?) -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val arabicFont = remember { ReelsComposeFonts.arabicFontFamily(context) }
  val scope = rememberCoroutineScope()

  val trimmed = query.trim()
  val matchingSurahs = remember(surahs, trimmed) {
    if (trimmed.isEmpty()) emptyList()
    else surahs.filter { info ->
      ReelsQuranRepository.matchesSurahQuery(info, trimmed)
    }.take(8)
  }

  var ayahHits by remember { mutableStateOf<List<ReelsAyahSearchResult>>(emptyList()) }
  var hasMoreHits by remember { mutableStateOf(false) }
  var isSearching by remember { mutableStateOf(false) }

  LaunchedEffect(trimmed, dataRevision, catalog) {
    if (trimmed.isEmpty()) {
      ayahHits = emptyList()
      hasMoreHits = false
      isSearching = false
      return@LaunchedEffect
    }
    isSearching = true
    delay(180L)
    val response = withContext(Dispatchers.IO) {
      ReelsSearchEngine.searchWithSummary(
        context = context,
        query = trimmed,
        catalog = catalog,
        surahs = surahs
      )
    }
    ayahHits = response.hits
    hasMoreHits = response.hasMore
    isSearching = false
  }

  if (trimmed.isEmpty()) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .background(palette.rowSurface),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      item(key = "search_prompt_hint") {
        Text(
          text = stringResource(R.string.reels_search_prompt),
          color = palette.textSecondary,
          fontSize = 13.sp
        )
      }
      item(key = "search_topics_header") {
        Text(
          text = stringResource(R.string.reels_quick_picks_section),
          color = palette.emeraldAccent,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold
        )
      }
      item(key = "search_topic_chips") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          listOf("2:255", "94:5", "Mercy", "Patience", "Forgiveness", "Paradise").forEach { topic ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = palette.badgeBg,
              border = BorderStroke(1.dp, palette.cardStroke),
              modifier = Modifier.clickable { onSuggestionClick(topic) }
            ) {
              Text(
                text = topic,
                color = palette.badgeText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
              )
            }
          }
        }
      }
      items(ReelsQuranRepository.quickPicks, key = { "qp_${it.sura}_${it.startAyah}_${it.endAyah}" }) { pick ->
        val surahObj = surahs.getOrNull(pick.sura - 1)
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.cardSurface,
          border = BorderStroke(1.dp, palette.cardStroke),
          modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = surahObj != null) {
              if (surahObj != null) onOpenSurah(surahObj, pick.startAyah)
            }
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = pick.title,
                color = palette.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = pick.subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp
              )
            }
            if (pick.arabicSnippet.isNotBlank()) {
              Text(
                text = pick.arabicSnippet,
                fontFamily = arabicFont,
                color = palette.badgeText,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.9f),
                textAlign = TextAlign.End
              )
            }
          }
        }
      }
    }
    return
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .background(palette.rowSurface)
  ) {
    if (matchingSurahs.isNotEmpty()) {
      item(key = "search_surahs_hdr") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.headerRowBg)
            .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
          Text(
            text = stringResource(R.string.reels_search_surahs_section),
            color = palette.emeraldAccent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
          )
        }
        HorizontalDivider(color = palette.rowDivider, thickness = 0.5.dp)
      }

      items(matchingSurahs, key = { "hit_sura_${it.number}" }) { surah ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenSurah(surah, null) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(RoundedCornerShape(9.dp))
              .background(palette.badgeBg),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = surah.number.toString(),
              color = palette.badgeText,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = surah.name,
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = surah.meaningName.ifBlank {
                stringResource(R.string.reels_ayahs_count, surah.ayahCount)
              },
              color = palette.textSecondary,
              fontSize = 12.sp
            )
          }
          if (surah.arabicName.isNotBlank()) {
            Text(
              text = surah.arabicName,
              fontFamily = arabicFont,
              color = palette.textPrimary,
              fontSize = 18.sp
            )
          }
        }
        HorizontalDivider(color = palette.rowDivider, thickness = 0.5.dp)
      }
    }

    item(key = "search_ayahs_hdr") {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.headerRowBg)
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.reels_search_ayahs_section),
          color = palette.emeraldAccent,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold
        )
        if (isSearching) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = palette.emeraldAccent
          )
        } else if (ayahHits.isNotEmpty()) {
          Text(
            text = if (hasMoreHits) {
              stringResource(R.string.reels_search_more_hits, ayahHits.size)
            } else {
              "${ayahHits.size}"
            },
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
      HorizontalDivider(color = palette.rowDivider, thickness = 0.5.dp)
    }

    if (!isSearching && ayahHits.isEmpty() && matchingSurahs.isEmpty()) {
      item(key = "search_empty") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = stringResource(R.string.reels_search_no_results),
            color = palette.textSecondary,
            fontSize = 14.sp
          )
        }
      }
    }

    items(ayahHits, key = { "hit_ayah_${it.sura}_${it.ayah}_${it.matchedSourceLabel}" }) { hit ->
      val surahObj = surahs.getOrNull(hit.sura - 1)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clickable {
            if (surahObj != null) onOpenSurah(surahObj, hit.ayah)
          }
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.badgeBg
          ) {
            Text(
              text = "${hit.surahName} • ${hit.sura}:${hit.ayah}",
              color = palette.badgeText,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
          }

          Text(
            text = hit.matchedSourceLabel,
            color = palette.textSecondary.copy(alpha = 0.8f),
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        if (hit.arabicPreview.isNotBlank()) {
          Text(
            text = hit.arabicPreview,
            fontFamily = arabicFont,
            color = palette.textPrimary,
            fontSize = 19.sp,
            lineHeight = 31.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth()
          )
        }

        val displaySnippet = hit.snippet
        if (displaySnippet.isNotBlank() && !hit.isArabicMatch) {
          Text(
            text = formatSearchSnippet(displaySnippet, palette.emeraldAccent),
            color = palette.textSecondary,
            fontSize = 13.5.sp,
            lineHeight = 20.sp
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardStroke),
            modifier = Modifier.clickable {
              if (surahObj != null) onOpenSurah(surahObj, hit.ayah)
            }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(14.dp)
              )
              Text(
                text = stringResource(R.string.reels_read_surah),
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
              )
            }
          }

          Spacer(modifier = Modifier.width(8.dp))

          Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.emeraldDeep,
            modifier = Modifier.clickable {
              scope.launch {
                val cardData = withContext(Dispatchers.IO) {
                  ReelsQuranRepository.buildShareCardDataForRange(
                    context = context,
                    sura = hit.sura,
                    startAyah = hit.ayah,
                    endAyah = hit.ayah,
                    catalog = catalog
                  )
                }
                context.startActivity(
                  ShareAyahImageActivity.createIntent(
                    context,
                    cardData,
                    isVideoMode = true,
                    initialQariId = ReelsPreferences.getDefaultQariId(context)
                  )
                )
              }
            }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                Icons.Filled.MovieCreation,
                contentDescription = null,
                tint = Color(0xFFDAB470),
                modifier = Modifier.size(14.dp)
              )
              Text(
                text = stringResource(R.string.reels_remix_video),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
              )
            }
          }
        }
      }
      HorizontalDivider(color = palette.rowDivider, thickness = 0.5.dp)
    }
  }
}

private fun formatSearchSnippet(snippet: String, highlightColor: Color): AnnotatedString {
  return buildAnnotatedString {
    var cursor = 0
    while (cursor < snippet.length) {
      val start = snippet.indexOf(ReelsSearchEngine.MATCH_START_TOKEN, cursor)
      if (start < 0) {
        append(snippet.substring(cursor))
        break
      }
      if (start > cursor) {
        append(snippet.substring(cursor, start))
      }
      val tokenStart = start + ReelsSearchEngine.MATCH_START_TOKEN.length
      val end = snippet.indexOf(ReelsSearchEngine.MATCH_END_TOKEN, tokenStart)
      if (end < 0) {
        append(snippet.substring(tokenStart))
        break
      }
      withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
        append(snippet.substring(tokenStart, end))
      }
      cursor = end + ReelsSearchEngine.MATCH_END_TOKEN.length
    }
  }
}

@Composable
private fun ReelsSurahsIndexContent(
  surahs: List<ReelsSurahInfo>,
  catalog: List<ReelsTranslationItem>,
  dailyVerseFeed: ReelsDailyVerseFeed?,
  bookmarksSnapshot: ReelsBookmarksSnapshot,
  khatmahState: KhatmahPlanState,
  searchQuery: String,
  showCards: Boolean = true,
  showSurahs: Boolean = true,
  onOpenQuranTab: () -> Unit = {},
  onOpenJumpDialog: () -> Unit = {},
  dataRevision: Int,
  notifRevision: Int,
  onOpenSavedTags: () -> Unit,
  onOpenReadingJournal: () -> Unit = {},
  onOpenKhatmahPlan: () -> Unit,
  onOpenPrayerTimes: () -> Unit = {},
  onOpenKhatmahBlock: (KhatmahBlock, Boolean) -> Unit,
  onDailyNotificationChanged: () -> Unit,
  onPlayDailyVerseInPreview: (ReelsDailyVerseEntry) -> Unit,
  nightRevision: Int,
  onStartNightRecitation: () -> Unit,
  onOpenNightCustomize: () -> Unit,
  onStartProtection: (ProtectionPeriod?) -> Unit = {},
  onOpenProtectionCustomize: () -> Unit = {},
  onStartRuqyah: () -> Unit = {},
  onOpenRuqyah: () -> Unit = {},
  onStartCustomRoutine: (String) -> Unit = {},
  onOpenCustomRoutine: (String?) -> Unit = {},
  onOpenRecitations: () -> Unit = {},
  onOpenAbout: () -> Unit = {},
  onStartFridayKahf: () -> Unit = {},
  onReadKahf: () -> Unit = {},
  onOpenSurah: (ReelsSurahInfo, Int?) -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val scope = rememberCoroutineScope()

  // "Hide for tonight" (and its Undo) re-evaluates the card at once.
  var nightHideRevision by remember { mutableIntStateOf(0) }
  // Re-evaluated every minute so the card appears at its start time and leaves at Fajr on its own.
  val nightCardState by produceState<Pair<String, Boolean>?>(
    initialValue = null,
    nightRevision,
    nightHideRevision,
    notifRevision,
    dataRevision
  ) {
    while (true) {
      value = withContext(Dispatchers.Default) {
        ReelsNightRecitation.visibleNightKey(context)?.let { key ->
          key to ReelsNightRecitation.isCompleted(context, key)
        }
      }
      delay(60_000L)
    }
  }
  val nightSelectedItems = remember(nightRevision, nightCardState) {
    ReelsNightRecitation.getSelectedItems(context)
  }
  val arabicFont = remember { ReelsComposeFonts.arabicFontFamily(context) }

  val lastReadInfo = remember(surahs, dataRevision) {
    val saved = ReelsPreferences.getLastRead(context) ?: return@remember null
    val surah = surahs.firstOrNull { it.number == saved.first } ?: return@remember null
    val juz = ReelsQuranRepository.getJuzDisplayFromSuraAyah(surah.number, saved.second)
    Triple(surah, saved.second, juz)
  }

  val hideNightForTonight: () -> Unit = {
    ReelsNightRecitation.hideForTonight(context)
    nightHideRevision++
    ReelsUndoBus.show(
      text = context.getString(R.string.reels_night_hidden_toast),
      actionLabel = context.getString(R.string.reels_undo)
    ) {
      ReelsNightRecitation.unhide(context)
      nightHideRevision++
    }
  }
  val nightCardPending = nightCardState?.second == false
  val nightCardDone = nightCardState?.second == true

  // Jumu'ah: Al-Kahf from Thursday Maghrib until Friday Maghrib, re-evaluated every minute.
  val fridayRevision by ReelsFriday.revision.collectAsState()
  val fridayCardState by produceState<Pair<String, Boolean>?>(initialValue = null, fridayRevision, dataRevision) {
    while (true) {
      value = withContext(Dispatchers.Default) {
        ReelsFriday.visibleFridayKey(context)?.let { key -> key to ReelsFriday.isDone(context, key) }
      }
      delay(60_000L)
    }
  }
  // Morning & Evening: Fajr–Dhuhr and Asr–Isha, re-evaluated every minute.
  val protectionRevision by ReelsProtection.revision.collectAsState()
  val protectionCardState by produceState<Pair<ProtectionWindow, Boolean>?>(initialValue = null, protectionRevision, dataRevision) {
    while (true) {
      value = withContext(Dispatchers.Default) {
        ReelsProtection.visibleWindow(context)?.let { it to ReelsProtection.isCompleted(context, it.key) }
      }
      delay(60_000L)
    }
  }
  val protectionItems = remember(protectionRevision) { ReelsProtection.getSelectedItems(context) }
  val hideProtection: (ProtectionPeriod) -> Unit = { period ->
    ReelsProtection.hideCurrent(context)
    ReelsUndoBus.show(
      text = context.getString(R.string.reels_protection_hidden_toast, context.getString(period.titleRes)),
      actionLabel = context.getString(R.string.reels_undo)
    ) { ReelsProtection.unhide(context) }
  }

  val fridayToast: (String, (() -> Unit)?) -> Unit = { text, undo ->
    if (undo != null) {
      ReelsUndoBus.show(text = text, actionLabel = context.getString(R.string.reels_undo), onAction = undo)
    } else {
      android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
    }
  }

  val surahsByNumberForKhatmah = remember(surahs) { surahs.associateBy { it.number } }
  val khatmahSnapshot = remember(khatmahState, dataRevision, surahsByNumberForKhatmah) {
    if (!khatmahState.isActive) null
    else ReelsKhatmahStore.buildSnapshot(
      context = context,
      surahNameForPage = { pg ->
        val sNum = ReelsQuranRepository.quranInfo.getSuraOnPage(
          pg.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
        )
        surahsByNumberForKhatmah[sNum]?.name ?: "Surah $sNum"
      }
    )
  }

  val indexEntries = remember(showSurahs, surahs, searchQuery) {
    if (!showSurahs) {
      emptyList()
    } else {
      val q = searchQuery.trim()
      if (q.isEmpty()) {
        ReelsQuranRepository.buildJuzInterleavedIndex(surahs)
      } else {
        surahs.filter { info ->
          ReelsQuranRepository.matchesSurahQuery(info, q)
        }.map { info ->
          ReelsIndexEntry.SurahItem(
            surah = info,
            startPage = ReelsQuranRepository.quranInfo.getPageNumberForSura(info.number),
            startJuz = ReelsQuranRepository.getJuzDisplayFromSuraAyah(info.number, 1)
          )
        }
      }
    }
  }
  val surahsByNumber = remember(showSurahs, surahs) {
    if (!showSurahs) emptyMap() else surahs.associateBy { it.number }
  }

  // Hoist Daily Verse deck + loaded state above the scroll container so it preloads when Today opens
  // and survives scrolling without resetting to a spinner or fluctuating height.
  val dailyVerseDeck = remember(dailyVerseFeed) {
    dailyVerseFeed?.let { ReelsDailyVerseCatalog.buildDeck(it, fridayCardOn = ReelsFriday.isEnabled(context)) }.orEmpty()
  }
  var dailyVerseIndex by remember { mutableIntStateOf(0) }
  val dailyVerseTargetSpec = if (dailyVerseDeck.isNotEmpty()) dailyVerseDeck[dailyVerseIndex % dailyVerseDeck.size] else null
  var dailyVerseLoadedState by remember { mutableStateOf<LoadedDailyVerseState?>(null) }
  LaunchedEffect(showCards, dailyVerseTargetSpec, dataRevision, catalog) {
    if (!showCards) return@LaunchedEffect
    val requestSpec = dailyVerseTargetSpec ?: return@LaunchedEffect
    val loadedState = withContext(Dispatchers.IO) {
      val loaded = ReelsQuranRepository.buildShareCardDataForRange(
        context = context,
        sura = requestSpec.sura,
        startAyah = requestSpec.startAyah,
        endAyah = requestSpec.endAyah,
        catalog = catalog
      )
      val cleanTranslation = if (loaded.translationText.isNotBlank()) {
        ReelsQuranRepository.stripInlineFootnoteMarkers(loaded.translationText)
      } else {
        ""
      }
      LoadedDailyVerseState(entry = requestSpec, cardData = loaded, cleanTranslation = cleanTranslation)
    }
    dailyVerseLoadedState = loadedState
  }

  val cardsVisible = showCards && searchQuery.isBlank()
  if (!showSurahs) {
    // The night card is inserted above the plan card once its state loads (or at its start time);
    // keep the user at the top when they haven't scrolled down yet.
    val homeScrollState = rememberScrollState()
    LaunchedEffect(nightCardPending) {
      if (nightCardPending && homeScrollState.value <= 200) {
        homeScrollState.scrollTo(0)
      }
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(palette.background)
        .verticalScroll(homeScrollState)
        .padding(bottom = 12.dp)
    ) {
      if (cardsVisible) {
        // Today's header: the day, the Hijri date and the next prayer (opens Prayer Times).
        TodayHeaderLine(palette = palette, onClick = onOpenPrayerTimes)

        // Time-bound Sunnah recitations come first while pending: the one closing soonest as a card,
        // any other as a line under it (iOS VQQuranHomeView.pendingSunnah).
        val pendingNight = nightCardState
        val friday = fridayCardState
        val protectionState = protectionCardState
        val pendingSunnah = ReelsSunnahOrder.pending(
          context = context,
          nightKey = pendingNight?.first?.takeIf { nightCardPending },
          fridayKey = friday?.first?.takeIf { !friday.second },
          protection = protectionState?.first?.takeIf { !protectionState.second }
        )
        pendingSunnah.forEachIndexed { index, card ->
          if (index == 0) {
            when (card) {
              is SunnahCard.Night -> NightRecitationHomeCard(
                selectedItems = nightSelectedItems,
                isDoneTonight = false,
                palette = palette,
                onPlay = onStartNightRecitation,
                onCustomize = onOpenNightCustomize,
                onHideTonight = hideNightForTonight
              )
              is SunnahCard.Friday -> FridayKahfHomeCard(
                fridayKey = card.key, palette = palette, onRecite = onStartFridayKahf, onRead = onReadKahf, onToast = fridayToast
              )
              is SunnahCard.Protection -> ProtectionHomeCard(
                window = card.window,
                isDone = false,
                selectedItems = protectionItems,
                palette = palette,
                onRecite = { onStartProtection(card.window.period) },
                onCustomize = onOpenProtectionCustomize,
                onHide = { hideProtection(card.window.period) }
              )
            }
          } else {
            when (card) {
              is SunnahCard.Night -> SunnahPendingRow(
                icon = Icons.Filled.Bedtime,
                title = stringResource(R.string.reels_night_card_label),
                subtitle = stringResource(R.string.reels_sunnah_until_fajr),
                palette = palette,
                onRecite = onStartNightRecitation
              )
              is SunnahCard.Friday -> SunnahPendingRow(
                icon = Icons.Filled.WbSunny,
                title = stringResource(R.string.reels_sunnah_kahf),
                subtitle = stringResource(R.string.reels_sunnah_until_maghrib_friday),
                palette = palette,
                onRecite = onStartFridayKahf
              )
              is SunnahCard.Protection -> SunnahPendingRow(
                icon = card.window.period.icon,
                title = stringResource(card.window.period.titleRes),
                subtitle = stringResource(card.window.period.untilRes),
                palette = palette,
                onRecite = { onStartProtection(card.window.period) }
              )
            }
          }
        }

        if (khatmahSnapshot != null) {
          KhatmahHomeCard(
            snapshot = khatmahSnapshot,
            palette = palette,
            onOpenPlanSheet = onOpenKhatmahPlan,
            onReadBlock = { block -> onOpenKhatmahBlock(block, false) },
            onListenBlock = { block -> onOpenKhatmahBlock(block, true) }
          )
        }
        // After 7 full days at this pace and today's portion read: "A bit more?".
        val stepUpPace = khatmahSnapshot?.let { ReelsKhatmahStore.stepUpOffer(it) }
        if (khatmahSnapshot != null && stepUpPace != null) {
          PlanStepUpCard(snapshot = khatmahSnapshot, next = stepUpPace, palette = palette)
        }
        // The Read card carries Continue Reading without a plan. With one, the plan card resumes the
        // plan (reading it moves the plan's cursor, so the two stay together), and a page read outside
        // it (Al-Kahf on Friday, say) is only a one-line "Also reading" row.
        val continueInfo = if (khatmahSnapshot == null) lastReadInfo else null
        val alsoReadingInfo = khatmahSnapshot?.let { snapshot ->
          lastReadInfo?.takeIf { (lastSurah, lastAyah, _) ->
            val plan = snapshot.state
            val lastPage = ReelsQuranRepository.quranInfo.getPageFromSuraAyah(lastSurah.number, lastAyah)
            !plan.justCompletedKhatmah && kotlin.math.abs(lastPage - plan.currentPage) > 1
          }
        }
        ReadQuranHomeCard(
          palette = palette,
          continueInfo = continueInfo,
          alsoReadingInfo = alsoReadingInfo,
          onContinue = { (surah, ayah, _) -> onOpenSurah(surah, ayah) },
          onBrowse = onOpenQuranTab,
          onJump = onOpenJumpDialog
        )

        // The Daily Verse: fresh each day, right after the core reading cards.
        DailyVerseCard(
          surahs = surahs,
          catalog = catalog,
          targetSpec = dailyVerseTargetSpec,
          loadedState = dailyVerseLoadedState,
          canShuffle = dailyVerseDeck.size > 1,
          onShuffle = {
            if (dailyVerseDeck.isNotEmpty()) {
              dailyVerseIndex = (dailyVerseIndex + 1) % dailyVerseDeck.size
            }
          },
          notifRevision = notifRevision,
          arabicFont = arabicFont,
          onDailyNotificationChanged = onDailyNotificationChanged,
          onPlayInPreview = onPlayDailyVerseInPreview,
          onOpenSurah = onOpenSurah
        )

        // Every recitation routine, to play any time (Ruqyah lives only here).
        RecitationsHomeCard(
          palette = palette,
          nightRevision = nightRevision,
          onPlay = { entry ->
            when (entry.settings) {
              RecitationSettings.BEFORE_SLEEP -> onStartNightRecitation()
              RecitationSettings.PROTECTION -> onStartProtection(null)
              RecitationSettings.RUQYAH -> onStartRuqyah()
              RecitationSettings.CUSTOM -> entry.customId?.let(onStartCustomRoutine)
            }
          },
          onOpen = { entry ->
            when (entry.settings) {
              RecitationSettings.BEFORE_SLEEP -> onOpenNightCustomize()
              RecitationSettings.PROTECTION -> onOpenProtectionCustomize()
              RecitationSettings.RUQYAH -> onOpenRuqyah()
              RecitationSettings.CUSTOM -> onOpenCustomRoutine(entry.customId)
            }
          },
          onOpenAll = onOpenRecitations
        )

        // Journey, with Saved & Tags beside it once anything is saved.
        if (bookmarksSnapshot.items.isNotEmpty()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(IntrinsicSize.Min)
              .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            JourneyHomeTile(palette = palette, onClick = onOpenReadingJournal, modifier = Modifier.weight(1f).fillMaxHeight())
            SavedTagsHomeTile(
              palette = palette,
              count = bookmarksSnapshot.items.size,
              onClick = onOpenSavedTags,
              modifier = Modifier.weight(1f).fillMaxHeight()
            )
          }
        } else {
          JourneyHomeRow(palette = palette, showWeek = khatmahSnapshot == null, onClick = onOpenReadingJournal)
        }
        // With no Reading Plan, offer one under the Journey card: the plan survey (4 quick questions).
        if (khatmahSnapshot == null) {
          PlanPromptHomeRow(palette = palette, onClick = onOpenKhatmahPlan)
        }
        // Once they've had a day with the Qur'an: one ask for notifications (Android 13+).
        NotificationAskHomeRow(palette = palette)

        // Done tonight: a single line below the reading cards.
        if (nightCardDone) {
          NightRecitationHomeCard(
            selectedItems = nightSelectedItems,
            isDoneTonight = true,
            palette = palette,
            onPlay = onStartNightRecitation,
            onCustomize = onOpenNightCustomize,
            onHideTonight = hideNightForTonight
          )
        }
        if (friday != null && friday.second) {
          FridayKahfHomeCard(fridayKey = friday.first, palette = palette, onRecite = onStartFridayKahf, onRead = onReadKahf, onToast = fridayToast)
        }
        if (protectionState != null && protectionState.second) {
          ProtectionHomeCard(
            window = protectionState.first,
            isDone = true,
            selectedItems = protectionItems,
            palette = palette,
            onRecite = { onStartProtection(protectionState.first.period) },
            onCustomize = onOpenProtectionCustomize,
            onHide = {}
          )
        }
      }
    }
  } else {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .background(palette.background),
      contentPadding = PaddingValues(bottom = 12.dp)
    ) {
      itemsIndexed(
        items = indexEntries,
        key = { _, entry -> entry.key },
        contentType = { _, entry ->
          when (entry) {
            is ReelsIndexEntry.JuzHeader -> "juz_hdr"
            is ReelsIndexEntry.SurahItem -> "surah_row"
          }
        }
      ) { index, entry ->
        when (entry) {
          is ReelsIndexEntry.JuzHeader -> {
            val targetSurah = surahsByNumber[entry.startSura]
            ReelsJuzSectionHeaderRow(
              header = entry,
              palette = palette,
              onClick = {
                if (targetSurah != null) {
                  onOpenSurah(targetSurah, entry.startAyah)
                }
              }
            )
          }
          is ReelsIndexEntry.SurahItem -> {
            val showBottomDivider = indexEntries.getOrNull(index + 1) is ReelsIndexEntry.SurahItem
            ReelsSurahIndexRow(
              item = entry,
              arabicFont = arabicFont,
              palette = palette,
              showBottomDivider = showBottomDivider,
              onClick = { onOpenSurah(entry.surah, null) }
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ReelsJuzSectionHeaderRow(
  header: ReelsIndexEntry.JuzHeader,
  palette: ReelsUiPalette,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.background)
      .clickable(onClick = onClick)
      .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .width(3.dp)
        .height(13.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(palette.goldAccent)
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = stringResource(R.string.reels_juz_title, header.juzNumber),
      color = palette.goldAccent,
      fontSize = 12.5.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 0.3.sp
    )
    Spacer(modifier = Modifier.weight(1f))
    if (header.startAyah > 1) {
      Text(
        text = "${header.startSurahName} ${header.startSura}:${header.startAyah}",
        color = palette.textSecondary,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun ReelsSurahIndexRow(
  item: ReelsIndexEntry.SurahItem,
  arabicFont: androidx.compose.ui.text.font.FontFamily,
  palette: ReelsUiPalette,
  showBottomDivider: Boolean,
  onClick: () -> Unit
) {
  val surah = item.surah
  val origin = if (surah.isMakki) {
    stringResource(R.string.reels_makki)
  } else {
    stringResource(R.string.reels_madani)
  }
  val metadata = "$origin • ${stringResource(R.string.reels_verses_count, surah.ayahCount)}"

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.cardSurface)
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(palette.badgeBg),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = surah.number.toString(),
          color = palette.badgeText,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Bold
        )
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = surah.name,
          color = palette.textPrimary,
          fontSize = 15.5.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = metadata,
          color = palette.textSecondary,
          fontSize = 12.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (surah.arabicName.isNotBlank()) {
        Spacer(modifier = Modifier.width(12.dp))
        Text(
          text = surah.arabicName,
          fontFamily = arabicFont,
          color = palette.textPrimary,
          fontSize = 19.sp
        )
      }
    }
    if (showBottomDivider) {
      HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = palette.rowDivider
      )
    }
  }
}

private data class LoadedDailyVerseState(
  val entry: ReelsDailyVerseEntry,
  val cardData: AyahShareCardData,
  val cleanTranslation: String
)

@Composable
private fun DailyVerseCard(
  surahs: List<ReelsSurahInfo>,
  catalog: List<ReelsTranslationItem>,
  targetSpec: ReelsDailyVerseEntry?,
  loadedState: LoadedDailyVerseState?,
  canShuffle: Boolean,
  onShuffle: () -> Unit,
  notifRevision: Int,
  arabicFont: androidx.compose.ui.text.font.FontFamily,
  onDailyNotificationChanged: () -> Unit,
  onPlayInPreview: (ReelsDailyVerseEntry) -> Unit,
  onOpenSurah: (ReelsSurahInfo, Int?) -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val scope = rememberCoroutineScope()

  var spinCount by remember { mutableIntStateOf(0) }
  val iconRotation by animateFloatAsState(
    targetValue = spinCount * 360f,
    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
    label = "daily_verse_reload_rotation"
  )

  var notifEnabled by remember(notifRevision) {
    mutableStateOf(ReelsPreferences.isDailyNotificationEnabled(context))
  }

  val enableNotificationNow: () -> Unit = {
    notifEnabled = true
    ReelsPreferences.setDailyNotificationEnabled(context, true)
    ReelsDailyNotificationManager.scheduleDailyReminder(context)
    onDailyNotificationChanged()
    val formatted = ReelsDailyNotificationManager.formatReminderTime(
      ReelsPreferences.getDailyNotificationHour(context),
      ReelsPreferences.getDailyNotificationMinute(context)
    )
    Toast.makeText(
      context,
      context.getString(R.string.reels_daily_notif_enabled_toast, formatted),
      Toast.LENGTH_SHORT
    ).show()
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted || ReelsDailyNotificationManager.hasNotificationPermission(context)) {
      enableNotificationNow()
    } else {
      Toast.makeText(context, R.string.reels_daily_notif_permission_needed, Toast.LENGTH_SHORT).show()
    }
  }

  val displayedState = loadedState
  val spec = displayedState?.entry ?: targetSpec
  val cardData = displayedState?.cardData
  val surahInfo = remember(surahs, spec?.sura) {
    spec?.sura?.let { s -> surahs.firstOrNull { it.number == s } }
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = palette.cardSurface,
      border = BorderStroke(1.dp, palette.continueStroke),
      shadowElevation = 1.dp,
      modifier = Modifier
        .fillMaxWidth()
        .clickable(enabled = surahInfo != null && spec != null) {
          val openSpec = spec ?: return@clickable
          surahInfo?.let { onOpenSurah(it, openSpec.startAyah) }
        }
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        // Header: animated badge + clickable Surah ref | Listen, Notification toggle, Shuffle
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          AnimatedContent(
            targetState = spec,
            transitionSpec = {
              ContentTransform(
                targetContentEnter = fadeIn(tween(220)),
                initialContentExit = fadeOut(tween(160)),
                sizeTransform = null
              )
            },
            label = "daily_verse_header",
            modifier = Modifier.weight(1f)
          ) { animSpec ->
            val animSurah = animSpec?.let { entry -> surahs.firstOrNull { it.number == entry.sura } }
            val animBadgeRes = when (animSpec?.tag) {
              "friday" -> R.string.reels_friday_reminder
              "ramadan" -> R.string.reels_ramadan_verse
              "featured" -> R.string.reels_featured_verse
              else -> R.string.reels_daily_verse
            }
            val isHighlighted = animSpec?.tag in setOf("friday", "ramadan", "featured")

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isHighlighted) palette.goldAccent.copy(alpha = 0.18f) else palette.badgeBg
              ) {
                Text(
                  text = stringResource(animBadgeRes).uppercase(),
                  color = if (isHighlighted) palette.goldAccent else palette.badgeText,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 0.7.sp,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
              }
              if (animSpec != null) {
                val animRef = if (animSpec.startAyah == animSpec.endAyah) {
                  "${animSurah?.name ?: "Surah ${animSpec.sura}"} • ${animSpec.sura}:${animSpec.startAyah}"
                } else {
                  "${animSurah?.name ?: "Surah ${animSpec.sura}"} • ${animSpec.sura}:${animSpec.startAyah}–${animSpec.endAyah}"
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = animSurah != null) {
                      animSurah?.let { onOpenSurah(it, animSpec.startAyah) }
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                  Text(
                    text = animRef,
                    color = palette.badgeText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = stringResource(R.string.reels_read_surah),
                    tint = palette.badgeText,
                    modifier = Modifier.size(15.dp)
                  )
                }
              }
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Surface(
              shape = CircleShape,
              color = palette.surfaceElevated,
              modifier = Modifier
                .size(32.dp)
                .clickable(enabled = spec != null) {
                  spec?.let(onPlayInPreview)
                }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  Icons.Filled.PlayArrow,
                  contentDescription = stringResource(R.string.reels_listen_action),
                  tint = palette.badgeText,
                  modifier = Modifier.size(16.dp)
                )
              }
            }

            Surface(
              shape = CircleShape,
              color = if (notifEnabled) palette.badgeBg else palette.surfaceElevated,
              border = if (notifEnabled) BorderStroke(1.dp, palette.emeraldAccent) else null,
              modifier = Modifier
                .size(32.dp)
                .clickable {
                  if (notifEnabled) {
                    notifEnabled = false
                    ReelsPreferences.setDailyNotificationEnabled(context, false)
                    ReelsDailyNotificationManager.cancelDailyReminder(context)
                    onDailyNotificationChanged()
                    Toast.makeText(context, R.string.reels_daily_notif_disabled_toast, Toast.LENGTH_SHORT).show()
                  } else if (ReelsDailyNotificationManager.hasNotificationPermission(context)) {
                    enableNotificationNow()
                  } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  } else {
                    enableNotificationNow()
                  }
                }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  if (notifEnabled) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                  contentDescription = stringResource(R.string.reels_daily_notif_toggle_desc),
                  tint = if (notifEnabled) palette.emeraldAccent else palette.badgeText,
                  modifier = Modifier.size(16.dp)
                )
              }
            }

            Surface(
              shape = CircleShape,
              color = palette.surfaceElevated,
              modifier = Modifier
                .size(32.dp)
                .clickable(enabled = canShuffle) {
                  spinCount++
                  onShuffle()
                }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  Icons.Filled.Refresh,
                  contentDescription = stringResource(R.string.reels_daily_shuffle),
                  tint = palette.badgeText,
                  modifier = Modifier
                    .size(17.dp)
                    .rotate(iconRotation)
                )
              }
            }
          }
        }

        if (displayedState == null || spec == null) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(64.dp),
            contentAlignment = Alignment.Center
          ) {
            CircularProgressIndicator(
              color = palette.emeraldAccent,
              strokeWidth = 2.dp,
              modifier = Modifier.size(22.dp)
            )
          }
        } else {
          AnimatedContent(
            targetState = displayedState,
            transitionSpec = {
              ContentTransform(
                targetContentEnter = fadeIn(tween(180)),
                initialContentExit = fadeOut(tween(140)),
                sizeTransform = null
              )
            },
            label = "daily_verse_body"
          ) { state ->
            val isLongVerse = state.cardData.arabicText.length > 140
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = surahInfo != null) {
                  surahInfo?.let { onOpenSurah(it, spec.startAyah) }
                }
            ) {
              Text(
                text = state.cardData.arabicText,
                fontFamily = arabicFont,
                color = palette.textPrimary,
                fontSize = if (isLongVerse) 17.5.sp else 20.sp,
                lineHeight = if (isLongVerse) 28.sp else 33.sp,
                textAlign = TextAlign.End,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
              )

              if (state.cleanTranslation.isNotBlank()) {
                HorizontalDivider(color = palette.rowDivider, thickness = 0.7.dp)
                Text(
                  text = state.cleanTranslation,
                  color = palette.textSecondary,
                  fontSize = 13.sp,
                  lineHeight = 18.5.sp,
                  maxLines = if (isLongVerse) 5 else 4,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }

        val launchDailyShare: (Boolean) -> Unit = { isVideoMode ->
          val shareSpec = spec
          if (shareSpec != null) {
            scope.launch {
              val data = cardData ?: withContext(Dispatchers.IO) {
                ReelsQuranRepository.buildShareCardDataForRange(
                  context = context,
                  sura = shareSpec.sura,
                  startAyah = shareSpec.startAyah,
                  endAyah = shareSpec.endAyah,
                  catalog = catalog
                )
              }
              context.startActivity(
                ShareAyahImageActivity.createIntent(
                  context,
                  data,
                  isVideoMode = isVideoMode,
                  initialQariId = ReelsPreferences.getDefaultQariId(context)
                )
              )
            }
          }
        }

        // Action row: 50/50 [Share as Image] [Share as Video]
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.cardStroke),
            modifier = Modifier
              .weight(1f)
              .height(40.dp)
              .clickable(enabled = spec != null) { launchDailyShare(false) }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center
            ) {
              Icon(
                Icons.Filled.Image,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.reels_create_card),
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (palette.isDark) Color(0xFF197A5E) else palette.emeraldDeep,
            modifier = Modifier
              .weight(1f)
              .height(40.dp)
              .clickable(enabled = spec != null) { launchDailyShare(true) }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center
            ) {
              Icon(
                Icons.Filled.MovieCreation,
                contentDescription = null,
                tint = Color(0xFFDAB470),
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.reels_remix_video),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MushafPageReaderScreen(
  surahs: List<ReelsSurahInfo>,
  currentPage: Int,
  chrome: ReaderChromeColors,
  catalog: List<ReelsTranslationItem>,
  dataRevision: Int,
  styleRevision: Int,
  pendingScrollTarget: SuraAyah?,
  onClearPendingScroll: () -> Unit,
  isVideoMode: Boolean,
  pendingAutoPlayVideoTarget: Triple<Int, Int, Int>?,
  onVideoRangeCompleted: (Int, Int, Int) -> Unit = { _, _, _ -> },
  /** Before Sleep: the step playing; Next / Previous stay inside the list instead of leaving it. */
  /** The Before Sleep step playing now (one parameter: this function is near ART's register limit). */
  night: ReaderNightSession? = null,
  onConsumePendingAutoPlayVideo: () -> Unit,
  onSetVideoMode: (Boolean) -> Unit,
  onNavigateVideoSurah: (ReelsSurahInfo, Int, Boolean) -> Unit,
  onPageChanged: (Int) -> Unit,
  onJumpToSurahAyah: (SuraAyah) -> Unit,
  onRefreshStyle: () -> Unit,
  onOpenJumpDialog: () -> Unit,
  onOpenSurahPicker: () -> Unit,
  onOpenTranslations: () -> Unit,
  onOpenDisplaySettings: () -> Unit,
  onOpenAudioManager: () -> Unit = {},
  /** A sheet or dialog opened from the reader's root (menus, journal, plans) covers the page. */
  rootOverlayOpen: Boolean = false,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as ReelsApplication }
  val scope = rememberCoroutineScope()
  val audioPlayer = remember(app) { app.reelsAudioPlayer }
  val quranInfo = ReelsQuranRepository.quranInfo
  val totalPages = quranInfo.numberOfPages

  var displayedPage by remember { mutableIntStateOf(currentPage.coerceIn(1, totalPages)) }
  val displayedJuz = remember(displayedPage) { quranInfo.getJuzForDisplayFromPage(displayedPage) }
  val displayedBounds = remember(displayedPage) { quranInfo.getVerseRangeForPage(displayedPage) }
  val khatmahPlanState by ReelsKhatmahStore.observe(context).collectAsState()
  val surahsByNumber = remember(surahs) { surahs.associateBy { it.number } }
  val khatmahReaderSnapshot = remember(khatmahPlanState, displayedPage, surahsByNumber) {
    if (!khatmahPlanState.isActive) null
    else ReelsKhatmahStore.buildSnapshot(
      context = context,
      surahNameForPage = { pg ->
        val sNum = quranInfo.getSuraOnPage(pg.coerceIn(1, totalPages))
        surahsByNumber[sNum]?.name ?: "Surah $sNum"
      }
    )
  }
  var dismissedKhatmahEndPage by remember { mutableIntStateOf(0) }
  // A block read here opens the completion sheet ("Alhamdulillah", Which ayah stayed with you?,
  // Next Block). The day's last block gets the day-complete sheet from ReelsQuranDays instead.
  val showBlockComplete: (KhatmahBlock) -> Unit = { block ->
    val after = ReelsKhatmahStore.buildSnapshot(
      context = context,
      surahNameForPage = { pg ->
        val sNum = quranInfo.getSuraOnPage(pg.coerceIn(1, totalPages))
        surahsByNumber[sNum]?.name ?: "Surah $sNum"
      }
    )
    if (!after.isAllTodayDone && !after.state.justCompletedKhatmah) {
      ReelsQuranDays.showCompletion(
        ReelsQuranDays.Completion(
          title = context.getString(R.string.reels_khatmah_reader_block_done, khatmahBlockName(context, block)),
          pages = block.resumePage..block.endPage.coerceAtLeast(block.resumePage),
          nextPage = after.nextPendingBlock?.takeIf { after.isNextBlockReadyNow }?.resumePage,
          isDay = false
        )
      )
    }
  }
  val readerJump by ReelsQuranDays.readerJumpPage.collectAsState()
  LaunchedEffect(readerJump) {
    val target = readerJump ?: return@LaunchedEffect
    ReelsQuranDays.consumeReaderJump()
    onPageChanged(target)
  }
  DisposableEffect(Unit) {
    ReelsCommunity.enter(context)
    onDispose { ReelsCommunity.leave(context) }
  }
  var lastTrackedKhatmahPage by remember { mutableIntStateOf(displayedPage) }
  // Reading time on the block's last page (paused while the screen is not resumed or a sheet covers
  // it) and whether its last ayah was recited. Leaving after a real read counts the page, which no
  // forward swipe ever will.
  val khatmahBlockDwell = remember { KhatmahBlockDwell() }
  var heardKhatmahBlockEnd by remember { mutableStateOf(false) }
  var readerResumed by remember { mutableStateOf(true) }
  val nextBlockEndPage = khatmahReaderSnapshot?.nextPendingBlock?.endPage

  LaunchedEffect(displayedPage, nextBlockEndPage) {
    if (nextBlockEndPage != displayedPage) {
      khatmahBlockDwell.reset()
      heardKhatmahBlockEnd = false
    }
  }

  LaunchedEffect(displayedPage, khatmahPlanState.isActive) {
    val prevPage = lastTrackedKhatmahPage
    // Turning forward finishes a page: its ayahs count towards "Together today".
    if (displayedPage == prevPage + 1) {
      val b = quranInfo.getVerseRangeForPage(prevPage)
      ReelsCommunity.recordAyahs(quranInfo.getAyahId(b.endingSura, b.endingAyah) - quranInfo.getAyahId(b.startSura, b.startAyah) + 1)
    }
    ReelsQuranDays.recordPage(context, displayedPage)
    if (khatmahPlanState.isActive && displayedPage != prevPage) {
      val before = ReelsKhatmahStore.getState(context)
      val (after, completedAll) = ReelsKhatmahStore.recordSequentialPageTransition(
        context = context,
        previousPage = prevPage,
        newPage = displayedPage
      )
      khatmahOfferSwipeUndo(context, before, after, completedAll)
    }
    lastTrackedKhatmahPage = displayedPage
  }

  var visibleSuraAyah by remember {
    mutableStateOf(SuraAyah(displayedBounds.startSura, displayedBounds.startAyah))
  }
  LaunchedEffect(displayedPage) {
    val curBounds = quranInfo.getVerseRangeForPage(displayedPage)
    val inBounds = (visibleSuraAyah.sura > curBounds.startSura ||
      (visibleSuraAyah.sura == curBounds.startSura && visibleSuraAyah.ayah >= curBounds.startAyah)) &&
      (visibleSuraAyah.sura < curBounds.endingSura ||
        (visibleSuraAyah.sura == curBounds.endingSura && visibleSuraAyah.ayah <= curBounds.endingAyah))
    if (!inBounds) {
      visibleSuraAyah = SuraAyah(curBounds.startSura, curBounds.startAyah)
    }
  }

  var readerPagerView by remember { mutableStateOf<SafeQuranViewPager?>(null) }
  val pageViews = remember { mutableStateMapOf<Int, TranslationView>() }
  val pageVersesMap = remember(dataRevision, catalog) {
    mutableStateMapOf<Int, ReelsSurahVersesResult>()
  }
  LaunchedEffect(displayedPage, dataRevision, catalog) {
    val pagesToLoad = listOf(displayedPage, displayedPage - 1, displayedPage + 1)
      .filter { it in 1..totalPages }
      .distinct()
    for (pg in pagesToLoad) {
      if (pageVersesMap[pg] == null) {
        val loaded = withContext(Dispatchers.IO) {
          ReelsQuranRepository.loadPageVerses(
            context = context,
            page = pg,
            catalog = catalog
          )
        }
        pageVersesMap[pg] = loaded
        // A page the pager attached outside the AndroidView update (a jump from a notification or a
        // widget) isn't observed by it: bind it here, or it keeps its spinner.
        (readerPagerView?.adapter as? ReelsReaderPagerAdapter)?.syncAllAttachedPages()
      }
    }
    if (pageVersesMap.size > 12) {
      pageVersesMap.keys
        .filter { kotlin.math.abs(it - displayedPage) > 4 && pageViews[it] == null }
        .forEach { pageVersesMap.remove(it) }
    }
  }

  var selectionStart by remember { mutableStateOf<SuraAyah?>(null) }
  var selectionEnd by remember { mutableStateOf<SuraAyah?>(null) }
  var isReaderFullscreen by remember { mutableStateOf(false) }

  val playbackState by audioPlayer.state.collectAsState()
  val isAudioActive = playbackState.isActive
  val isLoadingAudio = playbackState.phase == ReelsPlaybackPhase.LOADING
  val playingAyah = if (playbackState.activeSura != null && playbackState.activeAyah != null) {
    SuraAyah(playbackState.activeSura!!, playbackState.activeAyah!!)
  } else {
    null
  }

  var lastKhatmahPlayingAyah by remember { mutableStateOf<SuraAyah?>(null) }
  LaunchedEffect(playingAyah) {
    val previous = lastKhatmahPlayingAyah
    lastKhatmahPlayingAyah = playingAyah
    val block = khatmahReaderSnapshot?.nextPendingBlock ?: return@LaunchedEffect
    if (previous == null || previous == playingAyah || isVideoMode || displayedPage != block.endPage) return@LaunchedEffect
    val bounds = quranInfo.getVerseRangeForPage(block.endPage)
    if (previous.sura != bounds.endingSura || previous.ayah != bounds.endingAyah) return@LaunchedEffect
    heardKhatmahBlockEnd = true
    // Recitation ended on the block's last ayah: the block is read.
    if (playingAyah == null) {
      khatmahMarkDoneWithUndo(context, block, atTop = true)
      showBlockComplete(block)
    }
  }

  val latestIsVideoMode by rememberUpdatedState(isVideoMode)
  val latestOnVideoRangeCompleted by rememberUpdatedState(onVideoRangeCompleted)
  val latestPendingScroll by rememberUpdatedState(pendingScrollTarget)
  val latestDisplayedPage by rememberUpdatedState(displayedPage)

  var pagerScrollState by remember { mutableIntStateOf(ViewPager.SCROLL_STATE_IDLE) }
  val unackedSwipePages = remember { ArrayDeque<Int>() }

  LaunchedEffect(currentPage) {
    val targetPage = currentPage.coerceIn(1, totalPages)
    val swipeIdx = unackedSwipePages.indexOf(targetPage)
    if (swipeIdx >= 0) {
      repeat(swipeIdx + 1) { unackedSwipePages.removeFirstOrNull() }
      return@LaunchedEffect
    }
    if (displayedPage != targetPage) {
      displayedPage = targetPage
    }
    val pager = readerPagerView
    if (pager != null) {
      val targetPos = ReelsReaderPagerMath.pageToAdapterPosition(targetPage, totalPages)
      if (pager.currentItem != targetPos) {
        val smooth = pagerScrollState == ViewPager.SCROLL_STATE_IDLE &&
          kotlin.math.abs(pager.currentItem - targetPos) <= 3
        pager.setCurrentItem(targetPos, smooth)
        // Pages already loaded bind now; the rest bind when their verses arrive (see above).
        (pager.adapter as? ReelsReaderPagerAdapter)?.syncAllAttachedPages()
      }
    }
  }

  val hasActiveSelection = selectionStart != null && selectionEnd != null
  LaunchedEffect(hasActiveSelection) {
    if (hasActiveSelection) {
      isReaderFullscreen = false
    }
  }
  LaunchedEffect(isVideoMode) {
    if (isVideoMode) {
      isReaderFullscreen = false
    }
  }

  val clearSelection: () -> Unit = {
    selectionStart = null
    selectionEnd = null
    pageViews.values.forEach { it.unhighlightAyat(TranslationHighlightTypes.SELECTION) }
  }
  val scrollToPageTarget: (TranslationView, Int, SuraAyah) -> Unit = { view, targetPage, target ->
    val pageBounds = quranInfo.getVerseRangeForPage(targetPage)
    val isPageStart = target.sura == pageBounds.startSura && target.ayah == pageBounds.startAyah
    view.post {
      if (isPageStart) {
        view.setScrollPosition(0)
      } else {
        view.scrollToAyah(target.sura, target.ayah)
      }
    }
  }

  LaunchedEffect(displayedPage) {
    if (selectionStart != null) {
      clearSelection()
    }
  }

  val showReaderChrome = !isReaderFullscreen && !isVideoMode
  val hostView = LocalView.current
  val density = LocalDensity.current
  LaunchedEffect(isReaderFullscreen, isVideoMode) {
    val activity = context as? Activity ?: return@LaunchedEffect
    val controller = WindowCompat.getInsetsController(activity.window, hostView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (isReaderFullscreen && !isVideoMode) {
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }
  DisposableEffect(hostView) {
    onDispose {
      val activity = context as? Activity ?: return@onDispose
      WindowCompat.getInsetsController(activity.window, hostView)
        .show(WindowInsetsCompat.Type.systemBars())
    }
  }

  val statusBarTopPx = WindowInsets.statusBars.getTop(density)
  val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
  var stableStatusTopPx by remember { mutableIntStateOf(0) }
  var stableNavBottomPx by remember { mutableIntStateOf(0) }
  if (statusBarTopPx > 0 && stableStatusTopPx != statusBarTopPx) {
    stableStatusTopPx = statusBarTopPx
  }
  if (navBarBottomPx > 0 && stableNavBottomPx != navBarBottomPx) {
    stableNavBottomPx = navBarBottomPx
  }
  var measuredTopChromePx by remember { mutableIntStateOf(0) }
  var measuredBottomChromePx by remember { mutableIntStateOf(0) }
  val effectiveTopPadPx = if (measuredTopChromePx > 0) {
    measuredTopChromePx
  } else {
    stableStatusTopPx + with(density) { 56.dp.roundToPx() }
  }
  val effectiveBottomChromePadPx = if (measuredBottomChromePx > 0) {
    measuredBottomChromePx
  } else {
    stableNavBottomPx + with(density) { 94.dp.roundToPx() }
  }

  var showReciterPicker by remember { mutableStateOf(false) }
  var showLearningRepeatSheet by remember { mutableStateOf(false) }
  // Practice in Hifz mode (My routines): select the range, then open Learning & Hifz Repeat on it.
  val hifzRequest by ReelsHifzRequest.pending.collectAsState()
  LaunchedEffect(hifzRequest, isVideoMode) {
    val range = hifzRequest ?: return@LaunchedEffect
    if (isVideoMode) return@LaunchedEffect
    delay(450)
    selectionStart = SuraAyah(range.sura, range.startAyah)
    selectionEnd = SuraAyah(range.sura, range.endAyah)
    ReelsHifzRequest.pending.value = null
    showLearningRepeatSheet = true
  }
  var readerTagPickerTarget by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }

  val readerOverlayOpen = rootOverlayOpen || showReciterPicker || showLearningRepeatSheet || readerTagPickerTarget != null
  val dwellRunning = nextBlockEndPage == displayedPage && !khatmahPlanState.isPaused && readerResumed && !readerOverlayOpen
  LaunchedEffect(dwellRunning) { khatmahBlockDwell.sync(dwellRunning) }

  // Counts the block when the reader is left (or the app stops) after a real read.
  val finishKhatmahDwell by rememberUpdatedState {
    khatmahBlockDwell.sync(false)
    val block = khatmahReaderSnapshot?.nextPendingBlock
    if (!readerOverlayOpen && block != null && !khatmahPlanState.isPaused && displayedPage == block.endPage &&
      dismissedKhatmahEndPage != block.endPage &&
      (heardKhatmahBlockEnd || khatmahBlockDwell.totalMs() >= KHATMAH_BLOCK_END_DWELL_MS)
    ) {
      khatmahBlockDwell.reset()
      heardKhatmahBlockEnd = false
      khatmahMarkDoneWithUndo(context, block, atTop = true)
    }
  }
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> readerResumed = true
        Lifecycle.Event.ON_PAUSE -> {
          readerResumed = false
          khatmahBlockDwell.sync(false)
        }
        // Home button, recents, or another screen on top: the reader is no longer on screen.
        Lifecycle.Event.ON_STOP -> finishKhatmahDwell()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  DisposableEffect(Unit) {
    onDispose {
      // A rotation recreates the reader on the same page: that is not leaving it.
      if (context.findHostActivity()?.isChangingConfigurations != true) finishKhatmahDwell()
    }
  }
  val bookmarksSnapshot by ReelsBookmarksStore.observe(context).collectAsState()
  var showVideoTranslation by remember {
    mutableStateOf(ReelsPreferences.isVideoModeTranslationEnabled(context))
  }
  var isSilentFocusMode by remember {
    mutableStateOf(ReelsPreferences.isVideoSilentFocusMode(context))
  }
  var isHifzBlurEnabled by remember {
    mutableStateOf(ReelsPreferences.isVideoHifzBlurEnabled(context))
  }
  var silentSessionTapCount by remember { mutableIntStateOf(1) }

  val activeQariObj = remember(styleRevision, dataRevision, playbackState.phase) {
    val qaris = (context.applicationContext as? ShareStudioHost)
      ?.shareStudioDependencies?.getAvailableQaris().orEmpty()
    val defaultId = ReelsPreferences.getDefaultQariId(context)
    qaris.firstOrNull { it.id == defaultId } ?: qaris.firstOrNull()
  }
  val activeQariName = activeQariObj?.name ?: context.getString(R.string.reels_reciter_label)
  val qariSupportsWordSync by produceState(
    initialValue = false,
    key1 = activeQariObj?.id,
    key2 = activeQariObj?.databasePath,
    key3 = playbackState.phase
  ) {
    value = withContext(Dispatchers.IO) {
      ReelsWordTimingEngine.supportsWordSync(context, activeQariObj)
    }
  }
  var lastSyncedReaderQariId by remember {
    mutableIntStateOf(ReelsPreferences.getDefaultQariId(context))
  }
  LaunchedEffect(styleRevision) {
    val currentQariId = ReelsPreferences.getDefaultQariId(context)
    if (currentQariId != lastSyncedReaderQariId) {
      lastSyncedReaderQariId = currentQariId
      audioPlayer.updateQariAndRestartIfPlaying(currentQariId)
    }
  }

  val readingTheme = remember(styleRevision, dataRevision) {
    ReelsPreferences.getReadingTheme(context)
  }
  val readingBgInt = remember(readingTheme) {
    ReelsPreferences.resolveReadingBackgroundColor(readingTheme)
  }
  val arabicFontAsset = remember(styleRevision, dataRevision) {
    ReelsPreferences.getArabicFont(context)
  }
  val videoArabicFont = remember(arabicFontAsset) {
    ReelsComposeFonts.arabicFontFamily(context, arabicFontAsset)
  }
  val readerTextSizes = remember(styleRevision, dataRevision) {
    ReelsPreferences.getAyahTextSize(context) to ReelsPreferences.getTranslationTextSize(context)
  }
  var videoTextSizes by remember(styleRevision, dataRevision) {
    mutableStateOf(
      ReelsPreferences.getVideoArabicTextSize(context) to
        ReelsPreferences.getVideoTranslationTextSize(context)
    )
  }
  val wordHighlightEnabled = remember(styleRevision, dataRevision) {
    ReelsPreferences.isWordByWordHighlightEnabled(context)
  }

  val stopAudioPlayback: () -> Unit = {
    audioPlayer.stop(notify = false)
    pageViews.values.forEach { view ->
      if (view.isAttachedToWindow) {
        view.unhighlightAyat(TranslationHighlightTypes.AUDIO)
      }
    }
  }

  val startReaderAudio: (Boolean, Int, Int, Int) -> Unit = { continuous, targetSura, rangeStart, rangeEnd ->
    val safeSura = targetSura.coerceIn(1, 114)
    val surahCount = surahs[safeSura - 1].ayahCount
    val qariId = ReelsPreferences.getDefaultQariId(context)
    audioPlayer.continuousSurahAdvance = continuous
    val onActiveAyah: (Int, Int) -> Unit = { s, a ->
      val clampedAyah = a.coerceIn(1, surahs.getOrNull(s - 1)?.ayahCount ?: 1)
      val targetPage = quranInfo.getPageFromSuraAyah(s, clampedAyah)
      if (targetPage == latestDisplayedPage) {
        visibleSuraAyah = SuraAyah(s, clampedAyah)
      }
      ReelsPreferences.saveLastRead(app, s, clampedAyah)
      if (!latestIsVideoMode) {
        val targetView = pageViews[targetPage]
        val id = quranInfo.getAyahId(s, clampedAyah)
        pageViews.forEach { (pg, v) ->
          if (pg != targetPage) {
            v.unhighlightAyat(TranslationHighlightTypes.AUDIO)
          }
        }
        if (targetView != null) {
          targetView.highlightAyah(SuraAyah(s, clampedAyah), id, TranslationHighlightTypes.AUDIO)
          targetView.post { targetView.scrollToAyah(s, clampedAyah) }
        }
      }
    }
    val onFinished: () -> Unit = {
      pageViews.values.forEach { it.unhighlightAyat(TranslationHighlightTypes.AUDIO) }
    }
    val onError: () -> Unit = {
      pageViews.values.forEach { it.unhighlightAyat(TranslationHighlightTypes.AUDIO) }
      Toast.makeText(app, R.string.reels_audio_error, Toast.LENGTH_SHORT).show()
    }
    if (continuous) {
      audioPlayer.playContinuousFrom(
        sura = safeSura,
        startAyah = rangeStart.coerceIn(1, surahCount),
        surahAyahCount = surahCount,
        qariId = qariId,
        onActiveAyahChanged = onActiveAyah,
        onFinished = onFinished,
        onError = onError
      )
    } else {
      val playStart = rangeStart.coerceIn(1, surahCount)
      val playEnd = rangeEnd.coerceIn(rangeStart, surahCount)
      audioPlayer.playRange(
        sura = safeSura,
        startAyah = playStart,
        endAyah = playEnd,
        qariId = qariId,
        onActiveAyahChanged = onActiveAyah,
        onFinished = onFinished,
        onError = onError,
        onCompleted = { latestOnVideoRangeCompleted(safeSura, playStart, playEnd) }
      )
    }
  }

  var wasVideoMode by remember { mutableStateOf(isVideoMode) }
  LaunchedEffect(
    isVideoMode,
    isAudioActive,
    playingAyah?.sura,
    playingAyah?.ayah,
    displayedPage,
    pageViews[displayedPage],
    pageVersesMap[displayedPage]
  ) {
    val justExitedVideoMode = wasVideoMode && !isVideoMode
    wasVideoMode = isVideoMode
    val pair = playingAyah
    if (!isVideoMode && isAudioActive && pair != null) {
      val audioPage = quranInfo.getPageFromSuraAyah(pair.sura, pair.ayah).coerceIn(1, totalPages)
      if (audioPage == displayedPage) {
        val view = pageViews[audioPage]
        if (view != null && pageVersesMap[audioPage] != null) {
          visibleSuraAyah = pair
          val id = quranInfo.getAyahId(pair.sura, pair.ayah)
          view.highlightAyah(pair, id, TranslationHighlightTypes.AUDIO)
          view.post { view.post { view.scrollToAyah(pair.sura, pair.ayah) } }
        }
      }
    } else if (!isAudioActive) {
      pageViews.values.forEach { it.unhighlightAyat(TranslationHighlightTypes.AUDIO) }
      if (justExitedVideoMode) {
        val target = selectionStart ?: visibleSuraAyah
        val targetPage = quranInfo.getPageFromSuraAyah(target.sura, target.ayah)
        if (targetPage == displayedPage) {
          pageViews[displayedPage]?.post { pageViews[displayedPage]?.scrollToAyah(target.sura, target.ayah) }
        }
      }
    }
  }

  DisposableEffect(app) {
    val deps = app.reelsTranslationViewDependencies
    deps.onRefreshPagesHandler = { onRefreshStyle() }
    deps.onJumpToAyahHandler = { target ->
      val targetPage = quranInfo.getPageFromSuraAyah(target.sura, target.ayah)
      val maxAyah = surahs.getOrNull(target.sura - 1)?.ayahCount ?: 1
      val clampedAyah = target.ayah.coerceIn(1, maxAyah)
      val resolvedTarget = SuraAyah(target.sura, clampedAyah)
      if (targetPage == latestDisplayedPage) {
        visibleSuraAyah = resolvedTarget
        ReelsPreferences.saveLastRead(context, resolvedTarget.sura, resolvedTarget.ayah)
        if (latestIsVideoMode) {
          clearSelection()
          startReaderAudio(true, resolvedTarget.sura, resolvedTarget.ayah, maxAyah)
        } else {
          selectionStart = resolvedTarget
          selectionEnd = resolvedTarget
          val ayahId = quranInfo.getAyahId(resolvedTarget.sura, resolvedTarget.ayah)
          val view = pageViews[targetPage]
          view?.unhighlightAyat(TranslationHighlightTypes.SELECTION)
          view?.highlightAyat(setOf(ayahId), TranslationHighlightTypes.SELECTION)
          if (view != null) {
            scrollToPageTarget(view, targetPage, resolvedTarget)
          }
        }
      } else {
        stopAudioPlayback()
        onJumpToSurahAyah(resolvedTarget)
      }
    }
    onDispose {
      audioPlayer.clearUiCallbacks()
      deps.onJumpToAyahHandler = null
      deps.onRefreshPagesHandler = null
      pageViews.clear()
      pageVersesMap.clear()
    }
  }

  LaunchedEffect(isVideoMode, pendingAutoPlayVideoTarget) {
    val target = pendingAutoPlayVideoTarget
    if (isVideoMode && target != null) {
      val maxAyah = surahs.getOrNull(target.first - 1)?.ayahCount ?: 1
      val clampedAyah = target.second.coerceIn(1, maxAyah)
      isSilentFocusMode = false
      ReelsPreferences.setVideoSilentFocusMode(context, false)
      onConsumePendingAutoPlayVideo()
      visibleSuraAyah = SuraAyah(target.first, clampedAyah)
      clearSelection()
      if (target.third in clampedAyah..maxAyah) {
        startReaderAudio(false, target.first, clampedAyah, target.third)
      } else {
        startReaderAudio(true, target.first, clampedAyah, maxAyah)
      }
    }
  }

  // In a routine, Play (or Audio after Silent) resumes the step, never "from here to the end of the
  // surah": after an offline Ayat al-Kursi in Before Sleep that played the rest of Al-Baqarah.
  val resumeRecitationStep: (ReaderNightSession, Int, Int) -> Unit = { session, shownSura, shownAyah ->
    if (session.cardShowing) {
      session.onNext()
    } else {
      val seg = session.segment
      val from = if (shownSura == seg.sura && shownAyah in seg.startAyah..seg.endAyah) shownAyah else seg.startAyah
      startReaderAudio(false, seg.sura, from, seg.endAyah)
    }
  }

  val videoTargetSuraAyah = playingAyah ?: selectionStart ?: visibleSuraAyah
  val videoSurah = surahs[(videoTargetSuraAyah.sura - 1).coerceIn(0, surahs.lastIndex)]
  val videoPrevSurah = surahs.getOrNull(videoSurah.number - 2)
  val videoNextSurah = surahs.getOrNull(videoSurah.number)

  var videoSurahVerses by remember(videoSurah.number, dataRevision) {
    mutableStateOf<ReelsSurahVersesResult?>(null)
  }
  var videoArabicMap by remember(videoSurah.number) {
    mutableStateOf<Map<Int, String>>(emptyMap())
  }
  LaunchedEffect(videoSurah.number, isVideoMode, dataRevision, catalog) {
    if (isVideoMode) {
      videoSurahVerses = withContext(Dispatchers.IO) {
        ReelsQuranRepository.loadSurahVerses(
          context = context,
          sura = videoSurah.number,
          catalog = catalog
        )
      }
      if (videoArabicMap.isEmpty()) {
        videoArabicMap = withContext(Dispatchers.IO) {
          ReelsQuranRepository.loadSurahAyahs(context, videoSurah.number)
            .associate { it.ayah to it.arabicText }
        }
      }
    }
  }

  val stepSilentAyah: (Int, Int, Boolean) -> Unit = { targetSura, targetAyah, countTap ->
    val clampedSura = targetSura.coerceIn(1, surahs.size)
    val maxAyah = surahs.getOrNull(clampedSura - 1)?.ayahCount ?: 1
    val clampedAyah = targetAyah.coerceIn(1, maxAyah)
    if (isAudioActive) {
      audioPlayer.stop(notify = false)
    }
    clearSelection()
    visibleSuraAyah = SuraAyah(clampedSura, clampedAyah)
    ReelsPreferences.saveLastRead(context, clampedSura, clampedAyah)
    RecitationMilestoneTracker.recordUserInteraction(context)
    val nextPage = quranInfo.getPageFromSuraAyah(clampedSura, clampedAyah).coerceIn(1, totalPages)
    if (nextPage != displayedPage) {
      displayedPage = nextPage
      onPageChanged(nextPage)
    }
    if (countTap) {
      silentSessionTapCount += 1
    }
  }

  LaunchedEffect(isVideoMode, playbackState.phase) {
    if (isVideoMode && playbackState.phase == ReelsPlaybackPhase.PLAYING && isSilentFocusMode) {
      isSilentFocusMode = false
      ReelsPreferences.setVideoSilentFocusMode(context, false)
    }
  }

  val enterVideoMode: () -> Unit = {
    val selS = selectionStart
    val selE = selectionEnd
    val target = selS ?: playingAyah ?: visibleSuraAyah
    val maxAyah = surahs.getOrNull(target.sura - 1)?.ayahCount ?: 1
    val clampedAyah = target.ayah.coerceIn(1, maxAyah)
    if (isAudioActive) {
      // Keep active reader audio playing continuously when entering Video Mode
      isSilentFocusMode = false
      ReelsPreferences.setVideoSilentFocusMode(context, false)
      clearSelection()
    } else if (isSilentFocusMode) {
      clearSelection()
      visibleSuraAyah = SuraAyah(target.sura, clampedAyah)
      ReelsPreferences.saveLastRead(context, target.sura, clampedAyah)
    } else {
      if (selS != null && selE != null && selS.sura == selE.sura) {
        val selSura = selS.sura
        val selSurahMax = surahs.getOrNull(selSura - 1)?.ayahCount ?: maxAyah
        val selStart = minOf(selS.ayah, selE.ayah).coerceIn(1, selSurahMax)
        val selEnd = maxOf(selS.ayah, selE.ayah).coerceIn(selStart, selSurahMax)
        clearSelection()
        startReaderAudio(false, selSura, selStart, selEnd)
      } else {
        clearSelection()
        startReaderAudio(true, target.sura, clampedAyah, maxAyah)
      }
    }
    onSetVideoMode(true)
  }

  val applySameSuraSelection: (Int, Int, Int) -> Unit = { suraNum, startAyah, endAyah ->
    val maxAyah = surahs.getOrNull(suraNum - 1)?.ayahCount ?: 1
    val clampedStart = startAyah.coerceIn(1, maxAyah)
    val clampedEnd = endAyah.coerceIn(clampedStart, maxAyah)
    selectionStart = SuraAyah(suraNum, clampedStart)
    selectionEnd = SuraAyah(suraNum, clampedEnd)
    visibleSuraAyah = SuraAyah(suraNum, clampedStart)
    ReelsPreferences.saveLastRead(context, suraNum, clampedStart)
    val ids = (clampedStart..clampedEnd)
      .map { quranInfo.getAyahId(suraNum, it) }
      .toSet()
    val view = pageViews[displayedPage]
    view?.unhighlightAyat(TranslationHighlightTypes.SELECTION)
    view?.highlightAyat(ids, TranslationHighlightTypes.SELECTION)
  }

  val openShareStudio: (Int, Int, Int, Boolean) -> Unit = { targetSura, rangeStart, rangeEnd, videoMode ->
    audioPlayer.pauseIfPlaying()
    scope.launch {
      val data = withContext(Dispatchers.IO) {
        ReelsQuranRepository.buildShareCardDataForRange(
          context = context,
          sura = targetSura,
          startAyah = rangeStart,
          endAyah = rangeEnd,
          catalog = catalog
        )
      }
      context.startActivity(
        ShareAyahImageActivity.createIntent(
          context,
          data,
          isVideoMode = videoMode,
          initialQariId = ReelsPreferences.getDefaultQariId(context)
        )
      )
    }
  }

  val headerSuraNum = if (visibleSuraAyah.sura in displayedBounds.startSura..displayedBounds.endingSura) {
    visibleSuraAyah.sura
  } else {
    displayedBounds.startSura
  }
  val headerSurah = surahs[(headerSuraNum - 1).coerceIn(0, surahs.lastIndex)]
  val displayedPageResult = pageVersesMap[displayedPage]

  Box(modifier = Modifier.fillMaxSize()) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(readingBgInt))
        .alpha(if (isVideoMode) 0f else 1f)
    ) {
      val accentInt = chrome.accent.toArgb()
      val buildController: (Int, TranslationView) -> TranslationSelectionController = { pageNum, view ->
        object : TranslationSelectionController {
          override fun onVisibleAyahChanged(suraAyah: SuraAyah) {
            if (pageNum == latestDisplayedPage && !latestIsVideoMode && latestPendingScroll == null) {
              visibleSuraAyah = suraAyah
              if (selectionStart == null) {
                ReelsPreferences.saveLastRead(context, suraAyah.sura, suraAyah.ayah)
              }
            }
          }

          override fun onBottomStateChanged(atBottom: Boolean) = Unit

          override fun handleSingleTap(suraAyah: SuraAyah) {
            val maxAyah = surahs.getOrNull(suraAyah.sura - 1)?.ayahCount ?: 1
            val clamped = SuraAyah(suraAyah.sura, suraAyah.ayah.coerceIn(1, maxAyah))
            selectionStart = clamped
            selectionEnd = clamped
            visibleSuraAyah = clamped
            ReelsPreferences.saveLastRead(context, clamped.sura, clamped.ayah)
            val id = quranInfo.getAyahId(clamped.sura, clamped.ayah)
            view.highlightAyah(clamped, id, TranslationHighlightTypes.SELECTION)
          }

          override fun handleAyahRange(start: SuraAyah, end: SuraAyah) {
            val startId = quranInfo.getAyahId(start.sura, start.ayah)
            val endId = quranInfo.getAyahId(end.sura, end.ayah)
            val minId = minOf(startId, endId)
            val maxId = maxOf(startId, endId)
            val startOrdered = if (startId <= endId) start else end
            val endOrdered = if (startOrdered == start) end else start
            selectionStart = startOrdered
            selectionEnd = endOrdered
            visibleSuraAyah = startOrdered
            ReelsPreferences.saveLastRead(context, startOrdered.sura, startOrdered.ayah)
            val ids = (minId..maxId).toSet()
            view.unhighlightAyat(TranslationHighlightTypes.SELECTION)
            view.highlightAyat(ids, TranslationHighlightTypes.SELECTION)
          }

          override fun endAyahMode() {
            selectionStart = null
            selectionEnd = null
            pageViews.values.forEach { it.unhighlightAyat(TranslationHighlightTypes.SELECTION) }
          }
        }
      }
      val applyHighlightsForPage: (Int, TranslationView) -> Unit = { pageNum, view ->
        val selStart = selectionStart
        val selEnd = selectionEnd
        if (selStart != null && selEnd != null) {
          val sId = quranInfo.getAyahId(selStart.sura, selStart.ayah)
          val eId = quranInfo.getAyahId(selEnd.sura, selEnd.ayah)
          val ids = (minOf(sId, eId)..maxOf(sId, eId)).toSet()
          view.highlightAyat(ids, TranslationHighlightTypes.SELECTION)
        }
        val activePair = playingAyah
        if (!isVideoMode && isAudioActive && activePair != null &&
          quranInfo.getPageFromSuraAyah(activePair.sura, activePair.ayah) == pageNum
        ) {
          val id = quranInfo.getAyahId(activePair.sura, activePair.ayah)
          view.highlightAyah(activePair, id, TranslationHighlightTypes.AUDIO)
        }
      }
      val pagerBindState = remember {
        ReelsReaderPagerBindState(
          pageViews = pageViews,
          pageVersesProvider = { pg -> pageVersesMap[pg] },
          dataRevisionProvider = { dataRevision },
          styleRevisionProvider = { styleRevision },
          readingBgIntProvider = { readingBgInt },
          accentIntProvider = { accentInt },
          paddingPairProvider = { effectiveTopPadPx to effectiveBottomChromePadPx },
          pendingScrollTargetProvider = { pendingScrollTarget },
          isPageMatchForTarget = { pg, target ->
            quranInfo.getPageFromSuraAyah(target.sura, target.ayah) == pg
          },
          onScrollToPageTarget = { view, pg, target ->
            visibleSuraAyah = target
            scrollToPageTarget(view, pg, target)
          },
          onClearPendingScroll = onClearPendingScroll,
          onToggleFullscreen = { isReaderFullscreen = !isReaderFullscreen },
          controllerFactory = buildController,
          onApplyHighlightsForPage = applyHighlightsForPage
        )
      }
      pagerBindState.pageViews = pageViews
      pagerBindState.pageVersesProvider = { pg -> pageVersesMap[pg] }
      pagerBindState.dataRevisionProvider = { dataRevision }
      pagerBindState.styleRevisionProvider = { styleRevision }
      pagerBindState.readingBgIntProvider = { readingBgInt }
      pagerBindState.accentIntProvider = { accentInt }
      pagerBindState.paddingPairProvider = { effectiveTopPadPx to effectiveBottomChromePadPx }
      pagerBindState.pendingScrollTargetProvider = { pendingScrollTarget }
      pagerBindState.onScrollToPageTarget = { view, pg, target ->
        visibleSuraAyah = target
        scrollToPageTarget(view, pg, target)
      }
      pagerBindState.onClearPendingScroll = onClearPendingScroll
      pagerBindState.onToggleFullscreen = { isReaderFullscreen = !isReaderFullscreen }
      pagerBindState.controllerFactory = buildController
      pagerBindState.onApplyHighlightsForPage = applyHighlightsForPage
      val pagerAdapter = remember(totalPages) {
        ReelsReaderPagerAdapter(totalPages = totalPages, bindState = pagerBindState)
      }

      // Genuine 604-page RTL Mushaf ViewPager matching :app swipe physics (clear horizontal turns page; diagonal scrolls vertically)
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { viewContext ->
          SafeQuranViewPager(viewContext).apply {
            id = android.view.View.generateViewId()
            offscreenPageLimit = 1
            adapter = pagerAdapter
            setCurrentItem(
              ReelsReaderPagerMath.pageToAdapterPosition(displayedPage, totalPages),
              false
            )
            addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
              override fun onPageScrollStateChanged(state: Int) {
                pagerScrollState = state
              }

              override fun onPageSelected(position: Int) {
                val settledPageNum = ReelsReaderPagerMath.adapterPositionToPage(position, totalPages)
                if (displayedPage != settledPageNum) {
                  displayedPage = settledPageNum
                  if (unackedSwipePages.size >= 8) {
                    unackedSwipePages.removeFirstOrNull()
                  }
                  unackedSwipePages.addLast(settledPageNum)
                  onPageChanged(settledPageNum)
                }
                val leadSura = quranInfo.getSuraOnPage(settledPageNum).coerceIn(1, 114)
                val leadAyah = quranInfo.getFirstAyahOnPage(settledPageNum).coerceAtLeast(1)
                ReelsPreferences.saveLastRead(context, leadSura, leadAyah)
              }
            })
            readerPagerView = this
          }
        },
        update = { pager ->
          readerPagerView = pager
          // Read Compose snapshot dependencies unconditionally so updates always sync attached pages
          dataRevision.hashCode()
          styleRevision.hashCode()
          readingBgInt.hashCode()
          accentInt.hashCode()
          effectiveTopPadPx.hashCode()
          effectiveBottomChromePadPx.hashCode()
          pendingScrollTarget.hashCode()
          pagerAdapter.syncAllAttachedPages()
        },
        onRelease = { pager ->
          pager.clearOnPageChangeListeners()
          pager.adapter = null
          if (readerPagerView === pager) {
            readerPagerView = null
          }
        }
      )

      AnimatedVisibility(
        visible = showReaderChrome,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { -it },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it },
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
      ) {
        // Exact :app PagerActivity deep emerald toolbar with crisp white titles & icons
        Surface(
          color = chrome.topBarBg,
          modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
              if (showReaderChrome && size.height > 0) {
                measuredTopChromePx = size.height
              }
            }
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .height(54.dp)
              .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(
              onClick = {
                stopAudioPlayback()
                onBack()
              },
              modifier = Modifier.size(40.dp)
            ) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
              )
            }

            Row(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenSurahPicker)
                .padding(horizontal = 4.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                  Text(
                    text = "${headerSurah.number}. ${headerSurah.name}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                  )
                }
                val pageJuzText = stringResource(R.string.reels_reader_page_juz, displayedPage, displayedJuz)
                val langSuffix = displayedPageResult?.items?.takeIf { it.isNotEmpty() }
                  ?.joinToString(" + ") { it.languageNative }
                  ?: stringResource(R.string.reels_arabic_only_short)
                val activeSub = if (isLoadingAudio) {
                  stringResource(R.string.reels_preparing_audio)
                } else {
                  "$pageJuzText • $langSuffix"
                }
                Text(
                  text = activeSub,
                  color = Color.White.copy(alpha = 0.8f),
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            IconButton(
              onClick = onOpenJumpDialog,
              modifier = Modifier.size(40.dp)
            ) {
              Icon(
                painter = painterResource(id = R.drawable.ic_jump_ayah),
                contentDescription = stringResource(R.string.reels_jump_title),
                tint = Color.White,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(
              onClick = onOpenTranslations,
              modifier = Modifier.size(40.dp)
            ) {
              Icon(
                Icons.Filled.Translate,
                contentDescription = stringResource(R.string.reels_manage_translations),
                tint = Color.White,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(
              onClick = onOpenDisplaySettings,
              modifier = Modifier.size(40.dp)
            ) {
              Icon(
                Icons.Filled.Tune,
                contentDescription = stringResource(R.string.reels_display_settings_title),
                tint = Color.White,
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      }

      AnimatedVisibility(
        visible = showReaderChrome,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
      ) {
        val start = selectionStart
        val end = selectionEnd
        Surface(
          color = chrome.bottomBarBg,
          shadowElevation = 6.dp,
          border = BorderStroke(0.8.dp, chrome.barBorder),
          modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
              if (showReaderChrome && size.height > 0) {
                measuredBottomChromePx = size.height
              }
            }
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
          ) {
            val activeKhatmahBlock = khatmahReaderSnapshot?.nextPendingBlock
            val showFinishKhatmahRow = activeKhatmahBlock != null &&
              displayedPage == activeKhatmahBlock.endPage &&
              dismissedKhatmahEndPage != activeKhatmahBlock.endPage
            AnimatedVisibility(visible = showFinishKhatmahRow && !isVideoMode) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                if (activeKhatmahBlock != null) {
                  val slotName = khatmahBlockName(context, activeKhatmahBlock)
                  val rangeText = khatmahPageRangeLabel(
                    context,
                    activeKhatmahBlock.resumePage,
                    activeKhatmahBlock.endPage
                  )
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF0E5A47),
                    modifier = Modifier
                      .weight(1f)
                      .clip(RoundedCornerShape(999.dp))
                      .clickable {
                        khatmahMarkDoneWithUndo(context, activeKhatmahBlock, atTop = true)
                        showBlockComplete(activeKhatmahBlock)
                      }
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.Center
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = stringResource(R.string.reels_khatmah_reader_finish_block, slotName, rangeText),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }
                  IconButton(
                    onClick = { dismissedKhatmahEndPage = activeKhatmahBlock.endPage },
                    modifier = Modifier.size(28.dp)
                  ) {
                    Icon(
                      Icons.Filled.Close,
                      contentDescription = null,
                      tint = chrome.onBarSecondary,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                }
              }
            }
            // Pages inside the active block: a quiet position label, no button (forward swipes count them).
            val positionBlock = if (showFinishKhatmahRow || isVideoMode || khatmahPlanState.isPaused) {
              null
            } else {
              khatmahReaderSnapshot?.nextPendingBlock?.takeIf { it.containsPage(displayedPage) }
            }
            if (positionBlock != null) {
              Text(
                text = stringResource(
                  R.string.reels_khatmah_reader_block_position_fmt,
                  khatmahBlockName(context, positionBlock),
                  displayedPage - positionBlock.startPage + 1,
                  positionBlock.pageCount
                ),
                color = chrome.onBarSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 4.dp)
              )
            }
            AnimatedVisibility(visible = isAudioActive) {
              val activeAudioSura = playbackState.activeSura?.coerceIn(1, 114)
              val activeAudioAyah = (playbackState.activeAyah ?: visibleSuraAyah.ayah).coerceAtLeast(1)
              val activeAudioSurahName = activeAudioSura?.let { surahs[(it - 1).coerceIn(0, surahs.lastIndex)].name }
              val existingPlayingBookmark = activeAudioSura?.let {
                bookmarksSnapshot.findForAyah(it, activeAudioAyah)
              }
              Column {
                ReaderAudioTransportBar(
                  playbackState = playbackState,
                  activeSurahName = activeAudioSurahName,
                  activeQariName = activeQariName,
                  chrome = chrome,
                  isActiveAyahBookmarked = existingPlayingBookmark != null,
                  onStop = stopAudioPlayback,
                  onPrevious = { audioPlayer.skipPrevious() },
                  onTogglePauseResume = { audioPlayer.togglePauseResume() },
                  onNext = { audioPlayer.skipNext() },
                  onCycleRepeat = { showLearningRepeatSheet = true },
                  onCycleSleepTimer = { audioPlayer.cycleSleepTimer() },
                  onSkipRecitePause = { audioPlayer.skipRecitePauseNow() },
                  onOpenBookmarkSheet = {
                    if (existingPlayingBookmark != null) {
                      readerTagPickerTarget = Triple(
                        existingPlayingBookmark.sura,
                        existingPlayingBookmark.startAyah,
                        existingPlayingBookmark.endAyah
                      )
                    } else if (activeAudioSura != null) {
                      readerTagPickerTarget = Triple(activeAudioSura, activeAudioAyah, activeAudioAyah)
                    }
                  },
                  onOpenReciterPicker = { showReciterPicker = true },
                  onOpenVideoMode = enterVideoMode
                )
                HorizontalDivider(color = chrome.barBorder, thickness = 0.6.dp)
              }
            }

            val readerRepeatBadge = ReelsAudioControls.formatLearningRepeatBadge(
              ayahPlayCount = playbackState.ayahPlayCount,
              rangePlayCount = playbackState.rangePlayCount,
              pauseMode = playbackState.pauseMode,
              playbackSpeed = playbackState.playbackSpeed
            ).ifEmpty {
              ReelsAudioControls.formatRepeatBadge(playbackState.repeatCount)
            }

            AnimatedContent(
              targetState = start != null && end != null,
              label = "reader_bottom_dock"
            ) { hasSelection ->
              if (hasSelection && start != null && end != null) {
                val startId = quranInfo.getAyahId(start.sura, start.ayah)
                val endId = quranInfo.getAyahId(end.sura, end.ayah)
                val sameSura = start.sura == end.sura
                val startSurahObj = surahs[(start.sura - 1).coerceIn(0, surahs.lastIndex)]
                val canDecrement = sameSura && end.ayah > start.ayah
                val canIncrement = sameSura && end.ayah < startSurahObj.ayahCount
                val shareEndAyah = if (sameSura) end.ayah else startSurahObj.ayahCount
                val rangeLabel = when {
                  sameSura && start.ayah == end.ayah ->
                    stringResource(R.string.reels_ayah_single_label, start.sura, start.ayah)
                  sameSura ->
                    stringResource(R.string.reels_ayah_range_label, start.sura, start.ayah, end.ayah)
                  else -> "${start.sura}:${start.ayah}–${end.sura}:${end.ayah}"
                }
                val selectedCount = (endId - startId + 1).coerceAtLeast(1)
                val countText = if (selectedCount == 1) {
                  stringResource(R.string.reels_ayah_singular)
                } else {
                  stringResource(R.string.reels_ayahs_count, selectedCount)
                }
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(
                      modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = chrome.chipBg,
                        modifier = Modifier.weight(1f, fill = false)
                      ) {
                        Text(
                          text = "$rangeLabel • $countText",
                          color = chrome.accent,
                          fontWeight = FontWeight.Bold,
                          fontSize = 11.5.sp,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                      }
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = chrome.chipBg,
                        modifier = Modifier.clickable(enabled = canDecrement) {
                          applySameSuraSelection(start.sura, start.ayah, end.ayah - 1)
                        }
                      ) {
                        Icon(
                          Icons.Filled.Remove,
                          contentDescription = null,
                          tint = chrome.onBarText.copy(alpha = if (canDecrement) 1f else 0.35f),
                          modifier = Modifier.padding(6.dp).size(16.dp)
                        )
                      }
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = chrome.chipBg,
                        modifier = Modifier.clickable(enabled = canIncrement) {
                          applySameSuraSelection(start.sura, start.ayah, end.ayah + 1)
                        }
                      ) {
                        Icon(
                          Icons.Filled.Add,
                          contentDescription = null,
                          tint = chrome.onBarText.copy(alpha = if (canIncrement) 1f else 0.35f),
                          modifier = Modifier.padding(6.dp).size(16.dp)
                        )
                      }
                    }

                    val isRangeSaved = bookmarksSnapshot.items.any {
                      it.sura == start.sura &&
                        it.startAyah == minOf(start.ayah, shareEndAyah) &&
                        it.endAyah == maxOf(start.ayah, shareEndAyah)
                    }

                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                      IconButton(
                        onClick = {
                          readerTagPickerTarget = Triple(
                            start.sura,
                            minOf(start.ayah, shareEndAyah),
                            maxOf(start.ayah, shareEndAyah)
                          )
                        },
                        modifier = Modifier.size(34.dp)
                      ) {
                        Icon(
                          imageVector = if (isRangeSaved) {
                            Icons.Filled.Bookmark
                          } else {
                            Icons.Outlined.BookmarkBorder
                          },
                          contentDescription = stringResource(R.string.reels_saved_tags_entry),
                          tint = if (isRangeSaved) Color(0xFFD4A23A) else chrome.onBarSecondary,
                          modifier = Modifier.size(19.dp)
                        )
                      }

                      IconButton(
                        onClick = {
                          val result = displayedPageResult ?: return@IconButton
                          val selectedVerses = result.verses.filter { it.ayahId in startId..endId }
                          val copyText = ReelsQuranRepository.formatClipboardText(
                            context = context,
                            surahName = startSurahObj.name,
                            verses = selectedVerses,
                            translations = result.items
                          )
                          val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                          clipboard.setPrimaryClip(ClipData.newPlainText("Quran Ayah", copyText))
                          Toast.makeText(context, R.string.reels_copied_toast, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(34.dp)
                      ) {
                        Icon(
                          Icons.Filled.ContentCopy,
                          contentDescription = stringResource(R.string.reels_copy_text),
                          tint = chrome.onBarSecondary,
                          modifier = Modifier.size(18.dp)
                        )
                      }

                      IconButton(
                        onClick = clearSelection,
                        modifier = Modifier.size(34.dp)
                      ) {
                        Icon(
                          Icons.Filled.Close,
                          contentDescription = stringResource(R.string.reels_clear_selection),
                          tint = chrome.onBarSecondary,
                          modifier = Modifier.size(19.dp)
                        )
                      }
                    }
                  }

                  if (!isAudioActive) {
                    ReaderPlaybackAndVideoActionRow(
                      sura = start.sura,
                      ayah = start.ayah,
                      activeQariName = activeQariName,
                      chrome = chrome,
                      height = 36.dp,
                      repeatBadge = readerRepeatBadge,
                      onRepeatClick = { showLearningRepeatSheet = true },
                      showBookmarkButton = false,
                      onPlayClick = { startReaderAudio(false, start.sura, start.ayah, shareEndAyah) },
                      onVideoClick = enterVideoMode,
                      onReciterClick = { showReciterPicker = true }
                    )
                  }

                  ReaderShareActionButtonsRow(
                    chrome = chrome,
                    buttonHeight = 40.dp,
                    onShareImage = { openShareStudio(start.sura, start.ayah, shareEndAyah, false) },
                    onShareVideo = { openShareStudio(start.sura, start.ayah, shareEndAyah, true) }
                  )
                }
              } else {
                val quickTarget = playingAyah ?: visibleSuraAyah
                val targetSura = quickTarget.sura.coerceIn(1, 114)
                val targetSuraObj = surahs[targetSura - 1]
                val quickAyah = quickTarget.ayah.coerceIn(1, targetSuraObj.ayahCount)
                val existingIdleBookmark = bookmarksSnapshot.findForAyah(targetSura, quickAyah)
                if (isAudioActive) {
                  ReaderShareActionButtonsRow(
                    chrome = chrome,
                    buttonHeight = 34.dp,
                    onShareImage = { openShareStudio(targetSura, quickAyah, quickAyah, false) },
                    onShareVideo = { openShareStudio(targetSura, quickAyah, quickAyah, true) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 12.dp, vertical = 5.dp)
                  )
                } else {
                  Column(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    ReaderPlaybackAndVideoActionRow(
                      sura = targetSura,
                      ayah = quickAyah,
                      activeQariName = activeQariName,
                      chrome = chrome,
                      height = 38.dp,
                      repeatBadge = readerRepeatBadge,
                      onRepeatClick = { showLearningRepeatSheet = true },
                      showBookmarkButton = true,
                      isBookmarked = existingIdleBookmark != null,
                      onBookmarkClick = {
                        readerTagPickerTarget = if (existingIdleBookmark != null) {
                          Triple(
                            existingIdleBookmark.sura,
                            existingIdleBookmark.startAyah,
                            existingIdleBookmark.endAyah
                          )
                        } else {
                          Triple(targetSura, quickAyah, quickAyah)
                        }
                      },
                      onPlayClick = { startReaderAudio(true, targetSura, quickAyah, targetSuraObj.ayahCount) },
                      onVideoClick = enterVideoMode,
                      onReciterClick = { showReciterPicker = true }
                    )

                    ReaderShareActionButtonsRow(
                      chrome = chrome,
                      buttonHeight = 38.dp,
                      onShareImage = { openShareStudio(targetSura, quickAyah, quickAyah, false) },
                      onShareVideo = { openShareStudio(targetSura, quickAyah, quickAyah, true) }
                    )
                  }
                }
              }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = isReaderFullscreen && !isVideoMode,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(bottom = 10.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = chrome.bottomBarBg.copy(alpha = 0.96f),
          shadowElevation = 4.dp,
          border = BorderStroke(0.8.dp, chrome.barBorder)
        ) {
          Text(
            text = stringResource(R.string.reels_reader_page_juz, displayedPage, displayedJuz),
            color = chrome.onBarText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 5.dp)
          )
        }
      }
    }

    AnimatedVisibility(
      visible = isVideoMode,
      enter = fadeIn(tween(180)),
      exit = androidx.compose.animation.ExitTransition.None
    ) {
      val displayAyah = videoTargetSuraAyah.ayah.coerceIn(1, videoSurah.ayahCount)
      val activeResult = videoSurahVerses ?: displayedPageResult
      val verseItem = activeResult?.verses?.firstOrNull {
        it.sura == videoSurah.number && it.ayah == displayAyah
      }
      val arabicForVideo = videoArabicMap[displayAyah] ?: verseItem?.arabicText.orEmpty()
      val hasTranslationPack = activeResult?.items?.isNotEmpty() == true
      val activeTranslationLabel = remember(activeResult?.items) {
        val items = activeResult?.items.orEmpty()
        when {
          items.isEmpty() -> context.getString(R.string.reels_video_mode_arabic_short)
          items.size == 1 -> items.first().languageCode.ifBlank {
            items.first().languageNative
          }.uppercase()
          else -> items.joinToString("+") { it.languageCode.uppercase() }
        }
      }
      val translationForVideo = verseItem?.texts
        ?.map { it.text.trim() }
        ?.filter { it.isNotEmpty() }
        ?.joinToString("\n")
        .orEmpty()

      val existingVideoBookmark = bookmarksSnapshot.findForAyah(videoSurah.number, displayAyah)
      // The routine only applies on its step's surah (or while its pause card shows).
      val stepNight = night?.takeIf { it.segment.sura == videoSurah.number || it.cardShowing }
      ReelsVideoModeStage(
        surah = videoSurah,
        prevSurah = videoPrevSurah,
        nextSurah = videoNextSurah,
        displayAyah = displayAyah,
        arabicText = arabicForVideo,
        translationText = translationForVideo,
        hasTranslationPack = hasTranslationPack,
        activeTranslationLabel = activeTranslationLabel,
        playbackState = playbackState,
        activeQariName = activeQariName,
        qariSupportsWordSync = qariSupportsWordSync,
        wordHighlightEnabled = wordHighlightEnabled,
        arabicFont = videoArabicFont,
        arabicTextSizeSp = videoTextSizes.first,
        translationTextSizeSp = videoTextSizes.second,
        showTranslation = showVideoTranslation,
        onAdjustTextSizeDelta = { delta ->
          val nextArabic = (videoTextSizes.first + delta * 2).coerceIn(
            ReelsPreferences.MIN_VIDEO_ARABIC_TEXT_SIZE,
            ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE
          )
          val nextTrans = (videoTextSizes.second + delta).coerceIn(
            ReelsPreferences.MIN_VIDEO_TRANSLATION_TEXT_SIZE,
            24
          )
          ReelsPreferences.setVideoTextSizes(context, nextArabic, nextTrans)
          videoTextSizes = nextArabic to nextTrans
        },
        onSetArabicTextSizeSp = { targetArabicSp ->
          val clampedArabic = targetArabicSp.coerceIn(
            ReelsPreferences.MIN_VIDEO_ARABIC_TEXT_SIZE,
            ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE
          )
          if (clampedArabic != videoTextSizes.first) {
            val trans = videoTextSizes.second
            ReelsPreferences.setVideoTextSizes(context, clampedArabic, trans)
            videoTextSizes = clampedArabic to trans
          }
        },
        onToggleShowTranslation = {
          val nextVal = !showVideoTranslation
          showVideoTranslation = nextVal
          ReelsPreferences.setVideoModeTranslationEnabled(context, nextVal)
        },
        onOpenTranslations = onOpenTranslations,
        onOpenSurahPicker = onOpenSurahPicker,
        onOpenReciterPicker = { showReciterPicker = true },
        onPrevious = {
          val nightStep = night?.segment?.takeIf { it.sura == videoSurah.number && !isSilentFocusMode }
          if (nightStep != null) {
            when {
              displayAyah <= nightStep.startAyah -> night.onPrevious()
              isAudioActive -> audioPlayer.skipPrevious()
              else -> startReaderAudio(false, nightStep.sura, displayAyah - 1, nightStep.endAyah)
            }
          } else if (isSilentFocusMode) {
            when {
              displayAyah > 1 -> stepSilentAyah(videoSurah.number, displayAyah - 1, false)
              videoPrevSurah != null -> stepSilentAyah(videoPrevSurah.number, videoPrevSurah.ayahCount, false)
            }
          } else {
            when {
              isAudioActive -> audioPlayer.skipPrevious()
              displayAyah > 1 -> startReaderAudio(true, videoSurah.number, displayAyah - 1, videoSurah.ayahCount)
              videoPrevSurah != null -> onNavigateVideoSurah(videoPrevSurah, videoPrevSurah.ayahCount, true)
            }
          }
        },
        onTogglePauseResume = {
          if (isAudioActive) {
            audioPlayer.togglePauseResume()
          } else if (stepNight != null) {
            resumeRecitationStep(stepNight, videoSurah.number, displayAyah)
          } else {
            startReaderAudio(true, videoSurah.number, displayAyah, videoSurah.ayahCount)
          }
        },
        onNext = {
          val nightStep = night?.segment?.takeIf { it.sura == videoSurah.number && !isSilentFocusMode }
          if (nightStep != null) {
            when {
              displayAyah >= nightStep.endAyah -> night.onNext()
              isAudioActive -> audioPlayer.skipNext()
              else -> startReaderAudio(false, nightStep.sura, displayAyah + 1, nightStep.endAyah)
            }
          } else if (isSilentFocusMode) {
            when {
              displayAyah < videoSurah.ayahCount -> stepSilentAyah(videoSurah.number, displayAyah + 1, true)
              videoNextSurah != null -> stepSilentAyah(videoNextSurah.number, 1, true)
            }
          } else {
            when {
              isAudioActive -> audioPlayer.skipNext()
              displayAyah < videoSurah.ayahCount ->
                startReaderAudio(true, videoSurah.number, displayAyah + 1, videoSurah.ayahCount)
              videoNextSurah != null -> onNavigateVideoSurah(videoNextSurah, 1, true)
            }
          }
        },
        onCycleRepeat = { showLearningRepeatSheet = true },
        onCycleSleepTimer = { audioPlayer.cycleSleepTimer() },
        onSkipRecitePause = { audioPlayer.skipRecitePauseNow() },
        isBookmarked = existingVideoBookmark != null,
        onOpenBookmarkSheet = {
          readerTagPickerTarget = if (existingVideoBookmark != null) {
            Triple(
              existingVideoBookmark.sura,
              existingVideoBookmark.startAyah,
              existingVideoBookmark.endAyah
            )
          } else {
            Triple(videoSurah.number, displayAyah, displayAyah)
          }
        },
        onExportClip = { openShareStudio(videoSurah.number, displayAyah, displayAyah, true) },
        onExit = { onSetVideoMode(false) },
        isSilentFocusMode = isSilentFocusMode,
        isHifzBlurEnabled = isHifzBlurEnabled,
        silentSessionTapCount = silentSessionTapCount,
        currentMushafPage = displayedPage,
        activeKhatmahBlock = khatmahReaderSnapshot?.nextPendingBlock,
        sessionBanner = stepNight?.banner,
        sessionIcon = stepNight?.icon ?: Icons.Filled.Bedtime,
        onOpenSessionSettings = stepNight?.onOpenSettings,
        holdControls = readerOverlayOpen || night?.cardShowing == true,
        onSetSilentFocusMode = { nextSilent ->
          isSilentFocusMode = nextSilent
          ReelsPreferences.setVideoSilentFocusMode(context, nextSilent)
          if (nextSilent) {
            silentSessionTapCount = 1
            visibleSuraAyah = SuraAyah(videoSurah.number, displayAyah)
            if (isAudioActive) {
              audioPlayer.stop(notify = false)
            }
          } else if (!isAudioActive) {
            if (stepNight != null) {
              resumeRecitationStep(stepNight, videoSurah.number, displayAyah)
            } else {
              startReaderAudio(true, videoSurah.number, displayAyah, videoSurah.ayahCount)
            }
          }
        },
        onToggleHifzBlur = {
          val nextHifz = !isHifzBlurEnabled
          isHifzBlurEnabled = nextHifz
          ReelsPreferences.setVideoHifzBlurEnabled(context, nextHifz)
        },
        onMarkKhatmahBlockDone = { block ->
          khatmahMarkDoneWithUndo(context, block, atTop = true)
        }
      )
    }
  }

  if (showLearningRepeatSheet) {
    val selS = selectionStart
    val selE = selectionEnd
    val selectedRangeForSheet = if (selS != null && selE != null &&
      selS.sura == videoSurah.number && selE.sura == videoSurah.number
    ) {
      minOf(selS.ayah, selE.ayah)..maxOf(selS.ayah, selE.ayah)
    } else {
      null
    }
    val pageRangeForSurah = if (videoSurah.number in displayedBounds.startSura..displayedBounds.endingSura) {
      val pageStart = if (displayedBounds.startSura == videoSurah.number) {
        displayedBounds.startAyah
      } else {
        1
      }.coerceIn(1, videoSurah.ayahCount)
      val pageEnd = if (displayedBounds.endingSura == videoSurah.number) {
        displayedBounds.endingAyah
      } else {
        videoSurah.ayahCount
      }.coerceIn(pageStart, videoSurah.ayahCount)
      pageStart..pageEnd
    } else {
      null
    }
    ReelsLearningRepeatSheet(
      surah = videoSurah,
      currentAyah = videoTargetSuraAyah.ayah.coerceIn(1, videoSurah.ayahCount),
      playbackState = playbackState,
      selectedRange = selectedRangeForSheet,
      pageRangeForSurah = pageRangeForSurah,
      onApply = { ayahCount, rangeCount, pauseMode, speed, rStart, rEnd, fullSurah ->
        val wasActiveSameSurah = isAudioActive && playbackState.activeSura == videoSurah.number
        audioPlayer.applyLearningSettings(
          ayahPlayCount = ayahCount,
          rangePlayCount = rangeCount,
          pauseMode = pauseMode,
          playbackSpeed = speed,
          newRangeStart = rStart,
          newRangeEnd = rEnd,
          makeFullSurahContinuous = fullSurah,
          surahAyahCount = videoSurah.ayahCount
        )
        if (!wasActiveSameSurah) {
          clearSelection()
          val playEnd = if (fullSurah) videoSurah.ayahCount else rEnd
          startReaderAudio(fullSurah, videoSurah.number, rStart, playEnd)
        }
        showLearningRepeatSheet = false
      },
      onReset = {
        audioPlayer.resetLearningSettings()
      },
      onDismiss = { showLearningRepeatSheet = false }
    )
  }

  val tagTarget = readerTagPickerTarget
  if (tagTarget != null) {
    val targetSurahName = surahs.firstOrNull { it.number == tagTarget.first }?.name
      ?: "Surah ${tagTarget.first}"
    ReelsTagPickerSheet(
      sura = tagTarget.first,
      startAyah = tagTarget.second,
      endAyah = tagTarget.third,
      surahName = targetSurahName,
      onDismiss = { readerTagPickerTarget = null }
    )
  }

  if (showReciterPicker) {
    ReciterPickerSheet(
      selectedQariId = activeQariObj?.id ?: ReelsPreferences.DEFAULT_QARI_ID,
      onQariSelected = { qari ->
        lastSyncedReaderQariId = qari.id
        ReelsPreferences.setDefaultQariId(context, qari.id)
        audioPlayer.updateQariAndRestartIfPlaying(qari.id)
        onRefreshStyle()
      },
      onOpenAudioManager = {
        showReciterPicker = false
        onOpenAudioManager()
      },
      onDismiss = { showReciterPicker = false }
    )
  }
}

@Composable
private fun ReaderPlaybackAndVideoActionRow(
  sura: Int,
  ayah: Int,
  activeQariName: String,
  chrome: ReaderChromeColors,
  height: androidx.compose.ui.unit.Dp,
  repeatBadge: String = "",
  onRepeatClick: () -> Unit,
  showBookmarkButton: Boolean = true,
  isBookmarked: Boolean = false,
  onBookmarkClick: () -> Unit = {},
  onPlayClick: () -> Unit,
  onVideoClick: () -> Unit,
  onReciterClick: () -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = chrome.accent.copy(alpha = if (chrome.isDarkCanvas) 0.18f else 0.10f),
      border = BorderStroke(1.dp, chrome.accent.copy(alpha = 0.45f)),
      modifier = Modifier
        .height(height)
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onPlayClick)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Icon(
          Icons.Filled.PlayArrow,
          contentDescription = stringResource(R.string.reels_play_selection),
          tint = chrome.accent,
          modifier = Modifier.size(16.dp)
        )
        Text(
          text = stringResource(R.string.reels_play_ayah_ref, sura, ayah),
          color = chrome.accent,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(10.dp),
      color = chrome.chipBg,
      border = BorderStroke(1.dp, chrome.barBorder),
      modifier = Modifier
        .height(height)
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onVideoClick)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Icon(
          Icons.Filled.OndemandVideo,
          contentDescription = stringResource(R.string.reels_video_mode_title),
          tint = if (chrome.isDarkCanvas) Color(0xFFFFD54F) else Color(0xFFB45309),
          modifier = Modifier.size(15.dp)
        )
        Text(
          text = stringResource(R.string.reels_video_mode_watch),
          color = chrome.onBarText,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          softWrap = false
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(10.dp),
      color = chrome.chipBg,
      border = BorderStroke(1.dp, chrome.barBorder),
      modifier = Modifier
        .weight(1f)
        .height(height)
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onReciterClick)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = activeQariName,
          color = chrome.onBarText,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        Icon(
          Icons.Filled.ExpandMore,
          contentDescription = stringResource(R.string.reels_audio_select_reciter),
          tint = chrome.onBarSecondary,
          modifier = Modifier.size(15.dp)
        )
      }
    }

    val hasRepeatActive = repeatBadge.isNotEmpty()
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = if (hasRepeatActive) {
        chrome.accent.copy(alpha = if (chrome.isDarkCanvas) 0.18f else 0.10f)
      } else {
        chrome.chipBg
      },
      border = BorderStroke(
        1.dp,
        if (hasRepeatActive) chrome.accent.copy(alpha = 0.55f) else chrome.barBorder
      ),
      modifier = Modifier
        .height(height)
        .widthIn(min = height, max = 76.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onRepeatClick)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = if (hasRepeatActive) 7.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
      ) {
        Icon(
          Icons.Filled.Repeat,
          contentDescription = stringResource(R.string.reels_learning_repeat_title),
          tint = if (hasRepeatActive) chrome.accent else chrome.onBarText,
          modifier = Modifier.size(16.dp)
        )
        if (hasRepeatActive) {
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = repeatBadge,
            color = chrome.accent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }

    if (showBookmarkButton) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isBookmarked) Color(0xFFD4A23A).copy(alpha = 0.16f) else chrome.chipBg,
        border = BorderStroke(
          1.dp,
          if (isBookmarked) Color(0xFFD4A23A).copy(alpha = 0.55f) else chrome.barBorder
        ),
        modifier = Modifier
          .height(height)
          .widthIn(min = height)
          .clip(RoundedCornerShape(10.dp))
          .clickable(onClick = onBookmarkClick)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription = stringResource(R.string.reels_saved_tags_entry),
            tint = if (isBookmarked) Color(0xFFD4A23A) else chrome.onBarText,
            modifier = Modifier.size(17.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun ReaderShareActionButtonsRow(
  chrome: ReaderChromeColors,
  buttonHeight: androidx.compose.ui.unit.Dp,
  onShareImage: () -> Unit,
  onShareVideo: () -> Unit,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    OutlinedButton(
      onClick = onShareImage,
      border = BorderStroke(1.dp, chrome.barBorder),
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier
        .weight(1f)
        .height(buttonHeight),
      contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
      Icon(
        Icons.Filled.Image,
        contentDescription = null,
        tint = chrome.onBarText,
        modifier = Modifier.size(16.dp)
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = stringResource(R.string.reels_create_card),
        color = chrome.onBarText,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
      )
    }

    Button(
      onClick = onShareVideo,
      colors = ButtonDefaults.buttonColors(
        containerColor = if (chrome.isDarkCanvas) Color(0xFF1A5947) else Color(0xFF022B24),
        contentColor = if (chrome.isDarkCanvas) Color(0xFFF0F7F4) else Color.White
      ),
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier
        .weight(1f)
        .height(buttonHeight),
      contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
      Icon(
        Icons.Filled.MovieCreation,
        contentDescription = null,
        modifier = Modifier.size(16.dp)
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = stringResource(R.string.reels_create_video),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun ReaderAudioTransportBar(
  playbackState: ReelsPlaybackUiState,
  activeSurahName: String?,
  activeQariName: String,
  chrome: ReaderChromeColors,
  isActiveAyahBookmarked: Boolean = false,
  onStop: () -> Unit,
  onPrevious: () -> Unit,
  onTogglePauseResume: () -> Unit,
  onNext: () -> Unit,
  onCycleRepeat: () -> Unit,
  onCycleSleepTimer: () -> Unit,
  onSkipRecitePause: () -> Unit = {},
  onOpenBookmarkSheet: (() -> Unit)? = null,
  onOpenReciterPicker: () -> Unit,
  onOpenVideoMode: (() -> Unit)? = null
) {
  val isLoading = playbackState.phase == ReelsPlaybackPhase.LOADING
  val isPlaying = playbackState.phase == ReelsPlaybackPhase.PLAYING
  val showLoadingBanner = rememberAudioLoadingBannerVisible(playbackState)
  val repeatBadge = ReelsAudioControls.formatLearningRepeatBadge(
    ayahPlayCount = playbackState.ayahPlayCount,
    rangePlayCount = playbackState.rangePlayCount,
    pauseMode = playbackState.pauseMode,
    playbackSpeed = playbackState.playbackSpeed
  ).ifEmpty {
    ReelsAudioControls.formatRepeatBadge(playbackState.repeatCount)
  }
  val sleepBadge = ReelsAudioControls.formatSleepBadge(
    remainingSeconds = playbackState.sleepRemainingSeconds,
    presetMinutes = playbackState.sleepTimerMinutes
  )

  @Composable
  fun TransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    badge: String = "",
    activeHighlight: Boolean = false,
    onClick: () -> Unit
  ) {
    val tint = if (activeHighlight) chrome.accent else chrome.onBarText
    Row(
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = Modifier.size(19.dp)
      )
      if (badge.isNotEmpty()) {
        Text(
          text = badge,
          color = tint,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false
        )
      }
    }
  }

  Column(modifier = Modifier.fillMaxWidth()) {
    val playingSura = playbackState.activeSura
    val playingAyahNum = playbackState.activeAyah
    if (playingSura != null && playingAyahNum != null) {
      val playingLabel = stringResource(R.string.reels_playing_status, playingSura, playingAyahNum)
      val rangeText = if (!playbackState.isContinuous) {
        " (${playbackState.rangeStartAyah}–${playbackState.rangeEndAyah})"
      } else {
        ""
      }
      val passProgressText = when {
        playbackState.ayahPlayCount > 1 ->
          " · ${playbackState.currentAyahPlayIndex.coerceIn(1, playbackState.ayahPlayCount)}/${playbackState.ayahPlayCount}"
        playbackState.rangePlayCount > 1 ->
          " · ${playbackState.currentRangePlayIndex.coerceIn(1, playbackState.rangePlayCount)}/${playbackState.rangePlayCount}"
        else -> ""
      }
      val baseContext = if (!activeSurahName.isNullOrBlank()) {
        "$playingLabel$rangeText · $activeSurahName"
      } else {
        "$playingLabel$rangeText"
      }
      val contextText = "$baseContext$passProgressText"
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = chrome.accent.copy(alpha = if (chrome.isDarkCanvas) 0.16f else 0.10f),
          modifier = Modifier.weight(1f, fill = false)
        ) {
          Text(
            text = contextText,
            color = chrome.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = chrome.chipBg,
            border = BorderStroke(0.75.dp, chrome.barBorder),
            modifier = Modifier
              .widthIn(max = 128.dp)
              .clip(RoundedCornerShape(999.dp))
              .clickable(onClick = onOpenReciterPicker)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = activeQariName,
                color = chrome.onBarText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
              )
              Icon(
                Icons.Filled.ExpandMore,
                contentDescription = stringResource(R.string.reels_audio_select_reciter),
                tint = chrome.onBarSecondary,
                modifier = Modifier.size(14.dp)
              )
            }
          }
          if (onOpenBookmarkSheet != null) {
            IconButton(
              onClick = onOpenBookmarkSheet,
              modifier = Modifier.size(30.dp)
            ) {
              Icon(
                imageVector = if (isActiveAyahBookmarked) {
                  Icons.Filled.Bookmark
                } else {
                  Icons.Outlined.BookmarkBorder
                },
                contentDescription = stringResource(R.string.reels_saved_tags_entry),
                tint = if (isActiveAyahBookmarked) Color(0xFFD4A23A) else chrome.onBarSecondary,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }
    }

    val reciteRemMs = playbackState.recitePauseRemainingMs
    AnimatedVisibility(visible = reciteRemMs != null && reciteRemMs > 0L) {
      val remSec = (((reciteRemMs ?: 0L) + 999L) / 1000L).toInt().coerceAtLeast(1)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 3.dp, bottom = 1.dp),
        contentAlignment = Alignment.Center
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color(0xFFD4A23A).copy(alpha = 0.22f),
          border = BorderStroke(0.75.dp, Color(0xFFD4A23A).copy(alpha = 0.65f)),
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onSkipRecitePause)
        ) {
          Text(
            text = stringResource(R.string.reels_learning_recite_countdown, remSec),
            color = Color(0xFFD4A23A),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
          )
        }
      }
    }

    AnimatedVisibility(visible = showLoadingBanner) {
      val pct = playbackState.downloadPercent
      val status = playbackState.downloadStatus?.takeIf { it.isNotBlank() }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        if (status != null || pct != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = status ?: stringResource(R.string.reels_loading_audio_label),
              color = chrome.onBarSecondary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            if (pct != null) {
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "$pct%",
                color = chrome.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
        if (pct != null) {
          LinearProgressIndicator(
            progress = { pct / 100f },
            color = chrome.accent,
            trackColor = chrome.chipBg,
            modifier = Modifier
              .fillMaxWidth()
              .height(2.5.dp)
              .clip(RoundedCornerShape(999.dp))
          )
        } else {
          LinearProgressIndicator(
            color = chrome.accent,
            trackColor = chrome.chipBg,
            modifier = Modifier
              .fillMaxWidth()
              .height(2.5.dp)
              .clip(RoundedCornerShape(999.dp))
          )
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceEvenly
    ) {
      TransportButton(
        icon = Icons.Filled.Stop,
        desc = stringResource(R.string.reels_stop_selection),
        onClick = onStop
      )
      TransportButton(
        icon = Icons.Filled.SkipPrevious,
        desc = stringResource(R.string.reels_audio_prev_ayah),
        onClick = onPrevious
      )
      if (showLoadingBanner) {
        val pct = playbackState.downloadPercent
        Box(
          modifier = Modifier
            .height(36.dp)
            .padding(horizontal = 4.dp),
          contentAlignment = Alignment.Center
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = chrome.accent
            )
            if (pct != null) {
              Text(
                text = "$pct%",
                color = chrome.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      } else {
        TransportButton(
          icon = if (isPlaying || isLoading) Icons.Filled.Pause else Icons.Filled.PlayArrow,
          desc = stringResource(if (isPlaying || isLoading) R.string.reels_audio_pause else R.string.reels_audio_resume),
          onClick = onTogglePauseResume
        )
      }
      TransportButton(
        icon = Icons.Filled.SkipNext,
        desc = stringResource(R.string.reels_audio_next_ayah),
        onClick = onNext
      )
      TransportButton(
        icon = Icons.Filled.Repeat,
        desc = stringResource(R.string.reels_audio_repeat),
        badge = repeatBadge,
        activeHighlight = repeatBadge.isNotEmpty(),
        onClick = onCycleRepeat
      )
      TransportButton(
        icon = Icons.Filled.Bedtime,
        desc = stringResource(R.string.reels_audio_sleep_timer),
        badge = sleepBadge,
        activeHighlight = sleepBadge.isNotEmpty(),
        onClick = onCycleSleepTimer
      )
      if (onOpenVideoMode != null) {
        TransportButton(
          icon = Icons.Filled.OndemandVideo,
          desc = stringResource(R.string.reels_video_mode_title),
          onClick = onOpenVideoMode
        )
      }
    }
  }
}

private const val KHATMAH_BLOCK_END_DWELL_MS = 20_000L

/** customRoutineSheet value for a new routine. */
private const val NEW_ROUTINE = "new"

/** Time spent on a plan block's last page while it is visible and nothing covers it. */
private class KhatmahBlockDwell {
  private var accumulatedMs = 0L
  private var startedAtMs: Long? = null

  fun totalMs(): Long = accumulatedMs + (startedAtMs?.let { SystemClock.elapsedRealtime() - it } ?: 0L)

  fun sync(running: Boolean) {
    val now = SystemClock.elapsedRealtime()
    if (running) {
      if (startedAtMs == null) startedAtMs = now
    } else {
      val started = startedAtMs
      if (started != null) {
        accumulatedMs += now - started
        startedAtMs = null
      }
    }
  }

  fun reset() {
    accumulatedMs = 0L
    startedAtMs = null
  }
}

private fun android.content.Context.findHostActivity(): Activity? {
  var current: android.content.Context? = this
  while (current is ContextWrapper) {
    if (current is Activity) return current
    current = current.baseContext
  }
  return null
}

/**
 * Today tab: the way into the Qur'an. Without a plan, a last-read spot leads as Continue Reading
 * ([continueInfo]); with a plan, a page read outside it is one quiet "Also reading" row
 * ([alsoReadingInfo]). Browse Surahs opens the Quran tab, Jump to Ayah the jump dialog.
 * iOS: VQReadQuranCard.
 */
@Composable
private fun ReadQuranHomeCard(
  palette: ReelsUiPalette,
  continueInfo: Triple<ReelsSurahInfo, Int, Int>?,
  alsoReadingInfo: Triple<ReelsSurahInfo, Int, Int>?,
  onContinue: (Triple<ReelsSurahInfo, Int, Int>) -> Unit,
  onBrowse: () -> Unit,
  onJump: () -> Unit
) {
  @Composable
  fun ActionButton(text: String, filled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = if (filled) palette.accentFill else Color.Transparent,
      border = if (filled) null else BorderStroke(1.dp, palette.cardStroke),
      modifier = modifier
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
    ) {
      Text(
        text = text,
        color = if (filled) palette.onAccentFill else palette.textPrimary,
        fontSize = 14.sp,
        fontWeight = if (filled) FontWeight.Bold else FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
      )
    }
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.background)
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = palette.cardSurface,
      border = BorderStroke(0.75.dp, palette.cardStroke),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.emeraldDeep,
            modifier = Modifier.size(40.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = palette.goldAccent,
                modifier = Modifier.size(22.dp)
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            if (continueInfo != null) {
              val (surah, ayah, juz) = continueInfo
              Text(
                text = stringResource(R.string.reels_continue_reading).uppercase(),
                color = palette.goldAccent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
              )
              Text(
                text = "${surah.name} • ${surah.number}:$ayah · ${stringResource(R.string.reels_juz_title, juz)}",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            } else {
              Text(
                text = stringResource(R.string.reels_read_quran_title),
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = stringResource(R.string.reels_read_quran_subtitle),
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (continueInfo != null) {
          ActionButton(
            text = stringResource(R.string.reels_resume_action),
            filled = true,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onContinue(continueInfo) }
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(stringResource(R.string.reels_read_quran_browse), false, Modifier.weight(1f), onBrowse)
            ActionButton(stringResource(R.string.reels_jump_title), false, Modifier.weight(1f), onJump)
          }
        } else {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(stringResource(R.string.reels_read_quran_browse), true, Modifier.weight(1f), onBrowse)
            ActionButton(stringResource(R.string.reels_jump_title), false, Modifier, onJump)
          }
        }
        if (alsoReadingInfo != null) {
          val (surah, ayah, juz) = alsoReadingInfo
          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(color = palette.cardStroke, thickness = 0.75.dp)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClickLabel = stringResource(R.string.reels_resume_action)) { onContinue(alsoReadingInfo) }
              .padding(top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = stringResource(R.string.reels_also_reading),
              color = palette.textSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = "${surah.name} ${surah.number}:$ayah · ${stringResource(R.string.reels_juz_title, juz)}",
              color = palette.textPrimary,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Text(
              text = stringResource(R.string.reels_resume_action),
              color = palette.goldAccent,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold
            )
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
          }
        }
      }
    }
  }
}

/** Saved & Tags as a half-width tile beside the Journey tile on Today. */
@Composable
private fun SavedTagsHomeTile(palette: ReelsUiPalette, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.cardSurface,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(Icons.Filled.Bookmarks, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(20.dp))
      Text(
        text = stringResource(R.string.reels_saved_tags_title),
        color = palette.textPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = stringResource(R.string.reels_saved_tags_summary_count, count),
        color = palette.textSecondary,
        fontSize = 12.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/** The routine step the reader is playing, with its controls (see MushafPageReaderScreen). */
internal class ReaderNightSession(
  val segment: RecitationSegment,
  val banner: String?,
  val icon: ImageVector,
  val cardShowing: Boolean,
  val onNext: () -> Unit,
  val onPrevious: () -> Unit,
  /** Null when the routine has no settings. */
  val onOpenSettings: (() -> Unit)?
)
