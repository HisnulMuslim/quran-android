package com.quran.mobile.feature.sharestudio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.TextureView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C as Media3C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Screen displaying all locally generated/archived MP4 videos with preview, share, save, and delete. */
class GeneratedVideosActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    val isDark = ShareStudioHostProvider.resolve(this).isDarkTheme(this)
    val transparent = android.graphics.Color.TRANSPARENT
    enableEdgeToEdge(
      statusBarStyle = if (isDark) {
        SystemBarStyle.dark(transparent)
      } else {
        SystemBarStyle.light(transparent, transparent)
      },
      navigationBarStyle = if (isDark) {
        SystemBarStyle.dark(transparent)
      } else {
        SystemBarStyle.light(transparent, transparent)
      }
    )
    super.onCreate(savedInstanceState)

    val highlightId = intent.getStringExtra(EXTRA_HIGHLIGHT_VIDEO_ID)
    val autoShareId = intent.getStringExtra(EXTRA_AUTO_SHARE_VIDEO_ID)
    val autoShareCaption = intent.getStringExtra(EXTRA_AUTO_SHARE_CAPTION)

    setContent {
      var isPreviewOverlayOpen by remember { mutableStateOf(false) }
      val view = LocalView.current
      DisposableEffect(isDark, isPreviewOverlayOpen) {
        val useDarkIcons = !isDark && !isPreviewOverlayOpen
        WindowCompat.getInsetsController(window, view).apply {
          isAppearanceLightStatusBars = useDarkIcons
          isAppearanceLightNavigationBars = useDarkIcons
        }
        onDispose {}
      }
      GeneratedVideosTabContent(
        darkTheme = isDark,
        highlightVideoId = highlightId,
        autoShareVideoId = autoShareId,
        autoShareCaption = autoShareCaption,
        embeddedInTab = false,
        onFullScreenPreviewChanged = { isPreviewOverlayOpen = it },
        onClose = { finish() }
      )
    }
  }

  companion object {
    private const val EXTRA_HIGHLIGHT_VIDEO_ID = "extra_highlight_video_id"
    private const val EXTRA_AUTO_SHARE_VIDEO_ID = "extra_auto_share_video_id"
    private const val EXTRA_AUTO_SHARE_CAPTION = "extra_auto_share_caption"

    fun createIntent(
      context: Context,
      highlightVideoId: String? = null,
      autoShareVideoId: String? = null,
      autoShareCaption: String? = null
    ): Intent {
      return Intent(context, GeneratedVideosActivity::class.java).apply {
        highlightVideoId?.let { putExtra(EXTRA_HIGHLIGHT_VIDEO_ID, it) }
        autoShareVideoId?.let { putExtra(EXTRA_AUTO_SHARE_VIDEO_ID, it) }
        autoShareCaption?.let { putExtra(EXTRA_AUTO_SHARE_CAPTION, it) }
      }
    }
  }
}

/**
 * Reusable generated-videos library and verse-range video creator shared between the main app's
 * My Videos tab ([embeddedInTab] = true) and standalone [GeneratedVideosActivity].
 */
@Composable
fun GeneratedVideosTabContent(
  darkTheme: Boolean,
  highlightVideoId: String? = null,
  autoShareVideoId: String? = null,
  autoShareCaption: String? = null,
  embeddedInTab: Boolean = false,
  onFullScreenPreviewChanged: (Boolean) -> Unit = {},
  onClose: (() -> Unit)? = null
) {
  ShareStudioTheme(darkTheme = darkTheme) {
    GeneratedVideosScreen(
      highlightVideoId = highlightVideoId,
      autoShareVideoId = autoShareVideoId,
      autoShareCaption = autoShareCaption,
      embeddedInTab = embeddedInTab,
      onFullScreenPreviewChanged = onFullScreenPreviewChanged,
      onClose = onClose
    )
  }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeneratedVideosScreen(
  highlightVideoId: String?,
  autoShareVideoId: String?,
  autoShareCaption: String?,
  embeddedInTab: Boolean,
  onFullScreenPreviewChanged: (Boolean) -> Unit,
  onClose: (() -> Unit)?
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val hostDeps = remember(context) { ShareStudioHostProvider.resolve(context) }

  val items by GeneratedVideoLibrary.itemsFlow.collectAsState()
  val exportState by VideoExportCoordinator.state.collectAsState()

  val surahCatalog = remember(hostDeps) { hostDeps.getSurahCatalog() }
  val preferredInitial = remember(hostDeps) { hostDeps.getPreferredInitialVideoVerse() ?: (1 to 1) }
  var draftSura by remember { mutableIntStateOf(preferredInitial.first.coerceIn(1, 114)) }
  val draftSurahAyahCount = remember(draftSura, surahCatalog, hostDeps) {
    (surahCatalog.firstOrNull { it.number == draftSura }?.ayahCount
      ?: hostDeps.getSurahAyahCount(draftSura)).coerceAtLeast(1)
  }
  var draftStartAyah by remember { mutableIntStateOf(preferredInitial.second.coerceIn(1, draftSurahAyahCount)) }
  var draftEndAyah by remember { mutableIntStateOf(preferredInitial.second.coerceIn(1, draftSurahAyahCount)) }
  var showCreateSheet by remember { mutableStateOf(false) }
  var showSurahPicker by remember { mutableStateOf(false) }
  var isLaunchingEditStudio by remember { mutableStateOf(false) }

  var activePreviewItem by remember { mutableStateOf<GeneratedVideoItem?>(null) }
  var pendingDeleteItem by remember { mutableStateOf<GeneratedVideoItem?>(null) }
  var showDeleteAllDialog by remember { mutableStateOf(false) }
  var pendingSaveItem by remember { mutableStateOf<GeneratedVideoItem?>(null) }
  var didAutoShare by remember(autoShareVideoId) { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    withContext(Dispatchers.IO) {
      GeneratedVideoLibrary.listVideos(context, forceReload = true)
    }
  }

  fun selectDraftSura(nextSura: Int) {
    val clamped = nextSura.coerceIn(1, 114)
    if (clamped != draftSura) {
      draftSura = clamped
      draftStartAyah = 1
      draftEndAyah = 1
    }
  }

  fun launchCreateVideoInStudio() {
    if (isLaunchingEditStudio) return
    val sura = draftSura.coerceIn(1, 114)
    val startAyah = draftStartAyah.coerceIn(1, draftSurahAyahCount)
    val endAyah = draftEndAyah.coerceIn(startAyah, draftSurahAyahCount)
    isLaunchingEditStudio = true
    scope.launch {
      try {
        val loaded = withContext(Dispatchers.IO) {
          hostDeps.loadAyahRangeCardData(
            context = context,
            sura = sura,
            startAyah = startAyah,
            endAyah = endAyah
          )
        }
        if (loaded != null) {
          showCreateSheet = false
          context.startActivity(
            ShareAyahImageActivity.createIntent(
              context = context,
              data = loaded,
              isVideoMode = true
            )
          )
        } else {
          snackbarHostState.showSnackbar(context.getString(R.string.share_error_load_verses))
        }
      } catch (e: Throwable) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        snackbarHostState.showSnackbar(context.getString(R.string.share_error_load_verses))
      } finally {
        isLaunchingEditStudio = false
      }
    }
  }

  fun launchShareForItem(item: GeneratedVideoItem, captionText: String? = null) {
    val sendIntent = GeneratedVideoLibrary.buildShareIntent(
      context = context,
      item = item,
      captionText = captionText ?: AyahCardBitmapRenderer.SHARE_URL
    )
    if (sendIntent != null) {
      context.startActivity(
        Intent.createChooser(sendIntent, context.getString(R.string.share_video_title))
      )
    } else {
      scope.launch {
        snackbarHostState.showSnackbar(context.getString(R.string.share_error_share_reason, "missing file"))
      }
    }
  }

  fun performSaveItemToPhotos(item: GeneratedVideoItem) {
    scope.launch {
      val ok = withContext(Dispatchers.IO) {
        GeneratedVideoLibrary.saveToDevicePhotos(context, item.id)
      }
      val msgRes = if (ok) R.string.share_saved_video else R.string.share_error_save
      snackbarHostState.showSnackbar(context.getString(msgRes))
      if (ok && activePreviewItem?.id == item.id) {
        activePreviewItem = withContext(Dispatchers.IO) {
          GeneratedVideoLibrary.findById(context, item.id)
        }
      }
    }
  }

  val storagePermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    val target = pendingSaveItem
    pendingSaveItem = null
    if (granted && target != null) {
      performSaveItemToPhotos(target)
    }
  }

  fun requestSaveToPhotos(item: GeneratedVideoItem) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      performSaveItemToPhotos(item)
      return
    }
    val hasPerm = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.WRITE_EXTERNAL_STORAGE
    ) == PackageManager.PERMISSION_GRANTED
    if (hasPerm) {
      performSaveItemToPhotos(item)
    } else {
      pendingSaveItem = item
      storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
  }

  LaunchedEffect(items, autoShareVideoId) {
    if (!autoShareVideoId.isNullOrBlank() && !didAutoShare) {
      val target = items.firstOrNull { it.id == autoShareVideoId }
      if (target != null) {
        didAutoShare = true
        launchShareForItem(target, autoShareCaption)
      }
    }
  }

  val latestPreviewChanged by rememberUpdatedState(onFullScreenPreviewChanged)
  val isPreviewOpen = activePreviewItem != null
  DisposableEffect(isPreviewOpen) {
    latestPreviewChanged(isPreviewOpen)
    onDispose {}
  }
  DisposableEffect(Unit) {
    onDispose { latestPreviewChanged(false) }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
      containerColor = palette.windowBackground,
      contentWindowInsets = if (embeddedInTab) WindowInsets.statusBars else ScaffoldDefaults.contentWindowInsets,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = palette.surface,
          titleContentColor = palette.textPrimary,
          navigationIconContentColor = palette.textPrimary
        ),
        navigationIcon = {
          if (onClose != null) {
            IconButton(onClick = onClose) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.share_close)
              )
            }
          }
        },
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = stringResource(R.string.share_gallery_title),
              fontSize = 18.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (items.isNotEmpty()) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.accentContent.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
              ) {
                Text(
                  text = items.size.toString(),
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.accentContent,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
              }
            }
          }
        },
        actions = {
          val activeRunning = exportState as? VideoExportJobState.Running
          if (items.isNotEmpty()) {
            IconButton(
              onClick = { showDeleteAllDialog = true }
            ) {
              Icon(
                imageVector = Icons.Default.DeleteSweep,
                contentDescription = stringResource(R.string.share_gallery_delete_all),
                tint = Color(0xFFE53935)
              )
            }
          }
          if (items.isNotEmpty() || activeRunning != null) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = palette.primaryCta,
              modifier = Modifier
                .padding(end = 12.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(enabled = !isLaunchingEditStudio) {
                  showCreateSheet = true
                }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Add,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = stringResource(R.string.share_create_video),
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = Color.White,
                  maxLines = 1
                )
              }
            }
          }
        }
      )
    }
  ) { innerPadding ->
    val activeRunning = exportState as? VideoExportJobState.Running
    if (items.isEmpty() && activeRunning == null) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
          shape = CircleShape,
          color = palette.accentContent.copy(alpha = 0.12f),
          modifier = Modifier.size(58.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.VideoLibrary,
              contentDescription = null,
              tint = palette.accentContent,
              modifier = Modifier.size(28.dp)
            )
          }
        }
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = stringResource(R.string.share_create_first_video_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
          )
          Text(
            text = stringResource(R.string.share_create_first_video_subtitle),
            fontSize = 13.sp,
            color = palette.textMuted,
            textAlign = TextAlign.Center
          )
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.55f else 0.7f),
          border = BorderStroke(1.dp, palette.border),
          modifier = Modifier.fillMaxWidth()
        ) {
          CreateVideoRangePanel(
            surahs = surahCatalog,
            selectedSura = draftSura,
            surahAyahCount = draftSurahAyahCount,
            startAyah = draftStartAyah,
            endAyah = draftEndAyah,
            isLaunching = isLaunchingEditStudio,
            ctaLabel = stringResource(R.string.share_create_video),
            onSelectSura = ::selectDraftSura,
            onStartChange = { next ->
              val (s, e) = AyahRangeSelectionLogic.updateOnStartChanged(next, draftEndAyah, draftSurahAyahCount)
              draftStartAyah = s
              draftEndAyah = e
            },
            onEndChange = { next ->
              val (s, e) = AyahRangeSelectionLogic.updateOnEndChanged(draftStartAyah, next, draftSurahAyahCount)
              draftStartAyah = s
              draftEndAyah = e
            },
            onPresetEndOffset = { offset ->
              val (s, e) = AyahRangeSelectionLogic.applyPresetCount(draftStartAyah, offset + 1, draftSurahAyahCount)
              draftStartAyah = s
              draftEndAyah = e
            },
            onOpenSurahPicker = { showSurahPicker = true },
            onLaunchEditStudio = ::launchCreateVideoInStudio,
            modifier = Modifier.padding(16.dp)
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (activeRunning != null) {
          item(key = "active_export_${activeRunning.jobId}") {
            ActiveBackgroundExportCard(
              running = activeRunning,
              onCancel = { VideoExportCoordinator.cancelJob(activeRunning.jobId) }
            )
          }
        }

        items(items, key = { it.id }) { item ->
          GeneratedVideoCard(
            item = item,
            highlighted = item.id == highlightVideoId,
            onPlay = { activePreviewItem = item },
            onShare = { launchShareForItem(item) },
            onSave = { requestSaveToPhotos(item) },
            onDelete = { pendingDeleteItem = item }
          )
        }
      }
    }
  }

  if (showCreateSheet) {
    val createSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { if (!isLaunchingEditStudio) showCreateSheet = false },
      sheetState = createSheetState,
      containerColor = palette.windowBackground,
      contentColor = palette.textPrimary
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp)
          .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Text(
          text = stringResource(R.string.share_create_video),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        CreateVideoRangePanel(
          surahs = surahCatalog,
          selectedSura = draftSura,
          surahAyahCount = draftSurahAyahCount,
          startAyah = draftStartAyah,
          endAyah = draftEndAyah,
          isLaunching = isLaunchingEditStudio,
          ctaLabel = stringResource(R.string.share_continue_to_studio),
          onSelectSura = ::selectDraftSura,
          onStartChange = { next ->
            val (s, e) = AyahRangeSelectionLogic.updateOnStartChanged(next, draftEndAyah, draftSurahAyahCount)
            draftStartAyah = s
            draftEndAyah = e
          },
          onEndChange = { next ->
            val (s, e) = AyahRangeSelectionLogic.updateOnEndChanged(draftStartAyah, next, draftSurahAyahCount)
            draftStartAyah = s
            draftEndAyah = e
          },
          onPresetEndOffset = { offset ->
            val (s, e) = AyahRangeSelectionLogic.applyPresetCount(draftStartAyah, offset + 1, draftSurahAyahCount)
            draftStartAyah = s
            draftEndAyah = e
          },
          onOpenSurahPicker = { showSurahPicker = true },
          onLaunchEditStudio = ::launchCreateVideoInStudio
        )
      }
    }
  }

  if (showSurahPicker && surahCatalog.isNotEmpty()) {
    SurahPickerModalSheet(
      surahs = surahCatalog,
      selectedSura = draftSura,
      onSelectSura = { chosen ->
        selectDraftSura(chosen.number)
        showSurahPicker = false
      },
      onDismiss = { showSurahPicker = false }
    )
  }

  activePreviewItem?.let { previewItem ->
    GeneratedVideoPreviewOverlay(
      item = previewItem,
      onDismiss = { activePreviewItem = null },
      onShare = { launchShareForItem(previewItem) },
      onSave = { requestSaveToPhotos(previewItem) },
      onDelete = {
        activePreviewItem = null
        pendingDeleteItem = previewItem
      }
    )
  }
  }

  pendingDeleteItem?.let { deleteTarget ->
    AlertDialog(
      onDismissRequest = { pendingDeleteItem = null },
      containerColor = palette.surface,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textMuted,
      title = {
        Text(
          text = stringResource(R.string.share_gallery_delete_title),
          fontWeight = FontWeight.SemiBold
        )
      },
      text = {
        Text(text = stringResource(R.string.share_gallery_delete_confirm))
      },
      confirmButton = {
        TextButton(
          onClick = {
            pendingDeleteItem = null
            scope.launch {
              withContext(Dispatchers.IO) {
                GeneratedVideoLibrary.deleteVideo(context, deleteTarget.id)
              }
            }
          }
        ) {
          Text(
            text = stringResource(R.string.share_gallery_action_delete),
            color = Color(0xFFE53935),
            fontWeight = FontWeight.SemiBold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteItem = null }) {
          Text(text = stringResource(R.string.share_cancel), color = palette.textPrimary)
        }
      }
    )
  }

  if (showDeleteAllDialog && items.isNotEmpty()) {
    val deleteCount = items.size
    AlertDialog(
      onDismissRequest = { showDeleteAllDialog = false },
      containerColor = palette.surface,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textMuted,
      title = {
        Text(
          text = stringResource(R.string.share_gallery_delete_all_title),
          fontWeight = FontWeight.SemiBold
        )
      },
      text = {
        Text(text = stringResource(R.string.share_gallery_delete_all_confirm, deleteCount))
      },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteAllDialog = false
            scope.launch {
              val deleted = withContext(Dispatchers.IO) {
                GeneratedVideoLibrary.deleteAllVideos(context)
              }
              if (deleted > 0) {
                snackbarHostState.showSnackbar(context.getString(R.string.share_gallery_deleted_all))
              }
            }
          }
        ) {
          Text(
            text = stringResource(R.string.share_gallery_delete_all),
            color = Color(0xFFE53935),
            fontWeight = FontWeight.SemiBold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteAllDialog = false }) {
          Text(text = stringResource(R.string.share_cancel), color = palette.textPrimary)
        }
      }
    )
  }
}

@Composable
private fun ActiveBackgroundExportCard(
  running: VideoExportJobState.Running,
  onCancel: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.accentContent.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (running.title.isNotBlank()) {
              stringResource(R.string.share_export_creating_video_title, running.title)
            } else {
              stringResource(R.string.share_export_bg_notif_title)
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = running.statusText,
            fontSize = 12.sp,
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        if (running.percent != null) {
          Text(
            text = "${running.percent}%",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = palette.accentContent,
            modifier = Modifier.padding(horizontal = 8.dp)
          )
        }
        TextButton(onClick = onCancel) {
          Text(
            text = stringResource(R.string.share_cancel),
            fontSize = 12.sp,
            color = Color(0xFFE53935)
          )
        }
      }
      if (running.percent != null) {
        LinearProgressIndicator(
          progress = { (running.percent.coerceIn(0, 100)) / 100f },
          color = palette.accentContent,
          trackColor = palette.surfaceElevated,
          modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
        )
      } else {
        LinearProgressIndicator(
          color = palette.accentContent,
          trackColor = palette.surfaceElevated,
          modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
        )
      }
    }
  }
}

@Composable
private fun GeneratedVideoCard(
  item: GeneratedVideoItem,
  highlighted: Boolean,
  onPlay: () -> Unit,
  onShare: () -> Unit,
  onSave: () -> Unit,
  onDelete: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current
  val thumbFile = remember(item.id, item.thumbnailFileName) {
    GeneratedVideoLibrary.thumbnailFile(context, item)
  }
  val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.id, key2 = thumbFile?.absolutePath) {
    value = withContext(Dispatchers.IO) {
      thumbFile?.takeIf { it.exists() && it.length() > 0L }?.let {
        runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull()
      }
    }
  }
  val dateLabel = remember(item.createdAtMs) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.createdAtMs))
  }
  val metaParts = remember(item) {
    buildList {
      if (item.qariName.isNotBlank()) add(item.qariName)
      if (item.height > 0) add("${item.height}p")
      if (item.fileSizeBytes > 0L) add(formatFileSize(item.fileSizeBytes))
    }.joinToString(" · ")
  }
  val durationText = remember(item.durationMs) { formatDuration(item.durationMs) }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.surface,
    border = BorderStroke(
      width = if (highlighted) 1.5.dp else 1.dp,
      color = if (highlighted) palette.accentContent else palette.border
    ),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .width(82.dp)
          .height(116.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0xFF10241D))
          .clickable(onClick = onPlay),
        contentAlignment = Alignment.Center
      ) {
        val bmp = thumbBitmap
        if (bmp != null && !bmp.isRecycled) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  0f to Color.Transparent,
                  0.6f to Color.Black.copy(alpha = 0.25f),
                  1f to Color.Black.copy(alpha = 0.65f)
                )
              )
          )
        }

        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.56f),
          modifier = Modifier.size(34.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.PlayArrow,
              contentDescription = stringResource(R.string.share_gallery_play_desc),
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
        }

        if (durationText.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.68f),
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(5.dp)
          ) {
            Text(
              text = durationText,
              color = Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = item.title,
          fontSize = 15.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.clickable(onClick = onPlay)
        )
        if (metaParts.isNotBlank()) {
          Text(
            text = metaParts,
            fontSize = 12.sp,
            color = palette.textMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Text(
          text = dateLabel,
          fontSize = 11.sp,
          color = palette.textMuted.copy(alpha = 0.8f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Button(
            onClick = onShare,
            shape = RoundedCornerShape(9.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = palette.primaryCta,
              contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(34.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Share,
              contentDescription = null,
              modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.share_gallery_action_share),
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
          }

          val isSaved = !item.savedMediaUri.isNullOrBlank()
          OutlinedButton(
            onClick = onSave,
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(
              1.dp,
              if (isSaved) palette.accentContent.copy(alpha = 0.55f) else palette.border
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(34.dp)
          ) {
            Icon(
              imageVector = if (isSaved) Icons.Default.Check else Icons.Default.Download,
              contentDescription = null,
              tint = if (isSaved) palette.accentContent else palette.textPrimary,
              modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(
                if (isSaved) R.string.share_gallery_saved_badge else R.string.share_gallery_action_save
              ),
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = if (isSaved) palette.accentContent else palette.textPrimary,
              maxLines = 1
            )
          }

          Spacer(modifier = Modifier.weight(1f))

          IconButton(
            onClick = onDelete,
            modifier = Modifier.size(34.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Delete,
              contentDescription = stringResource(R.string.share_gallery_action_delete),
              tint = palette.textMuted,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun GeneratedVideoPreviewOverlay(
  item: GeneratedVideoItem,
  onDismiss: () -> Unit,
  onShare: () -> Unit,
  onSave: () -> Unit,
  onDelete: () -> Unit
) {
  BackHandler(onBack = onDismiss)

  val context = LocalContext.current
  val videoFile = remember(item.id, item.fileName) {
    GeneratedVideoLibrary.videoFile(context, item)
  }
  val aspect = remember(item.width, item.height) {
    if (item.width > 0 && item.height > 0) {
      (item.width.toFloat() / item.height.toFloat()).coerceIn(0.45f, 2.0f)
    } else {
      9f / 16f
    }
  }

  var isPlaying by remember { mutableStateOf(true) }

  val player = remember(videoFile.absolutePath) {
    ExoPlayer.Builder(context.applicationContext)
      .setAudioAttributes(
        Media3AudioAttributes.Builder()
          .setUsage(Media3C.USAGE_MEDIA)
          .setContentType(Media3C.AUDIO_CONTENT_TYPE_SPEECH)
          .build(),
        true
      )
      .build()
      .apply {
        repeatMode = Player.REPEAT_MODE_ALL
        setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
        prepare()
        playWhenReady = true
      }
  }

  DisposableEffect(player) {
    val listener = object : Player.Listener {
      override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
      }
    }
    player.addListener(listener)
    onDispose {
      player.removeListener(listener)
      runCatching { player.clearVideoTextureView(null) }
      runCatching { player.stop() }
      runCatching { player.release() }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF090D0C))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {}
      )
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.title,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (item.qariName.isNotBlank()) {
            Text(
              text = item.qariName,
              color = Color.White.copy(alpha = 0.72f),
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Surface(
          shape = CircleShape,
          color = Color.White.copy(alpha = 0.12f),
          border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onDismiss)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = stringResource(R.string.share_close),
              tint = Color.White,
              modifier = Modifier.size(19.dp)
            )
          }
        }
      }

      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
      ) {
        Box(
          modifier = Modifier
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .clickable {
              if (player.isPlaying) {
                player.pause()
              } else {
                player.play()
              }
            },
          contentAlignment = Alignment.Center
        ) {
          AndroidView(
            factory = { ctx ->
              TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                  override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    player.setVideoTextureView(this@apply)
                  }
                  override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                  override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    player.clearVideoTextureView(this@apply)
                    return true
                  }
                  override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
              }
            },
            onRelease = { tv ->
              tv.surfaceTextureListener = null
              runCatching { player.clearVideoTextureView(tv) }
            },
            modifier = Modifier.fillMaxSize()
          )
          if (!isPlaying) {
            Surface(
              shape = CircleShape,
              color = Color.Black.copy(alpha = 0.6f),
              modifier = Modifier.size(56.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.PlayArrow,
                  contentDescription = stringResource(R.string.share_gallery_play_desc),
                  tint = Color.White,
                  modifier = Modifier.size(32.dp)
                )
              }
            }
          }
        }
      }

      GeneratedVideoPlaybackTransportRow(
        player = player,
        isPlaying = isPlaying,
        initialDurationMs = item.durationMs
      )

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        OutlinedButton(
          onClick = onSave,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
          modifier = Modifier
            .weight(1f)
            .height(44.dp)
        ) {
          Icon(
            imageVector = if (item.savedMediaUri != null) Icons.Default.Check else Icons.Default.Download,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(
              if (item.savedMediaUri != null) R.string.share_gallery_saved_badge else R.string.share_gallery_action_save
            ),
            color = Color.White,
            fontSize = 13.sp
          )
        }
        Button(
          onClick = onShare,
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF00796B),
            contentColor = Color.White
          ),
          modifier = Modifier
            .weight(1f)
            .height(44.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Share,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.share_gallery_action_share),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
        IconButton(onClick = onDelete) {
          Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = stringResource(R.string.share_gallery_action_delete),
            tint = Color.White.copy(alpha = 0.85f)
          )
        }
      }
    }
  }
}

/**
 * Isolates high-frequency playback position polling from the rest of the preview overlay so the
 * header, TextureView container, and bottom Save/Share action buttons never recompose at 8 Hz.
 */
@Composable
private fun GeneratedVideoPlaybackTransportRow(
  player: ExoPlayer,
  isPlaying: Boolean,
  initialDurationMs: Long
) {
  var positionMs by remember(player) { mutableLongStateOf(0L) }
  var totalMs by remember(player, initialDurationMs) {
    mutableLongStateOf(initialDurationMs.coerceAtLeast(1L))
  }
  var isScrubbing by remember(player) { mutableStateOf(false) }
  var scrubFraction by remember(player) { mutableFloatStateOf(0f) }

  LaunchedEffect(player, isPlaying) {
    val dur = player.duration.takeIf { it > 0L && it != Media3C.TIME_UNSET }
    if (dur != null) totalMs = dur
    if (!isScrubbing) {
      positionMs = player.currentPosition.coerceAtLeast(0L)
    }
    if (!isPlaying) return@LaunchedEffect
    while (true) {
      val liveDur = player.duration.takeIf { it > 0L && it != Media3C.TIME_UNSET }
      if (liveDur != null) totalMs = liveDur
      if (!isScrubbing) {
        positionMs = player.currentPosition.coerceAtLeast(0L)
      }
      delay(120L)
    }
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    IconButton(
      onClick = {
        if (player.isPlaying) player.pause() else player.play()
      },
      modifier = Modifier.size(36.dp)
    ) {
      Icon(
        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
        contentDescription = stringResource(
          if (isPlaying) R.string.share_gallery_pause_desc else R.string.share_gallery_play_desc
        ),
        tint = Color.White
      )
    }
    val fraction = if (isScrubbing) {
      scrubFraction
    } else {
      (positionMs.toFloat() / totalMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    }
    SleekVideoScrubberBar(
      fraction = fraction,
      onScrub = { v ->
        isScrubbing = true
        scrubFraction = v
      },
      onScrubEnd = {
        val seekTarget = (scrubFraction * totalMs).toLong().coerceIn(0L, totalMs)
        player.seekTo(seekTarget)
        positionMs = seekTarget
        isScrubbing = false
      },
      modifier = Modifier.weight(1f)
    )
    Text(
      text = "${formatDuration(positionMs)} / ${formatDuration(totalMs)}",
      color = Color.White.copy(alpha = 0.85f),
      fontSize = 11.5.sp
    )
  }
}

@Composable
private fun SleekVideoScrubberBar(
  fraction: Float,
  onScrub: (Float) -> Unit,
  onScrubEnd: () -> Unit,
  modifier: Modifier = Modifier
) {
  val clamped = fraction.coerceIn(0f, 1f)
  var trackWidthPx by remember { mutableFloatStateOf(1f) }
  Box(
    modifier = modifier
      .height(28.dp)
      .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
      .pointerInput(Unit) {
        detectTapGestures { offset ->
          onScrub((offset.x / trackWidthPx).coerceIn(0f, 1f))
          onScrubEnd()
        }
      }
      .pointerInput(Unit) {
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            onScrub((offset.x / trackWidthPx).coerceIn(0f, 1f))
          },
          onHorizontalDrag = { change, _ ->
            change.consume()
            onScrub((change.position.x / trackWidthPx).coerceIn(0f, 1f))
          },
          onDragEnd = onScrubEnd,
          onDragCancel = onScrubEnd
        )
      },
    contentAlignment = Alignment.CenterStart
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(16.dp)
    ) {
      val cy = size.height / 2f
      val trackHeight = 3.5.dp.toPx()
      val radius = trackHeight / 2f
      drawRoundRect(
        color = Color.White.copy(alpha = 0.24f),
        topLeft = Offset(0f, cy - radius),
        size = Size(size.width, trackHeight),
        cornerRadius = CornerRadius(radius, radius)
      )
      val activeW = (size.width * clamped).coerceIn(0f, size.width)
      if (activeW > 0f) {
        drawRoundRect(
          color = Color(0xFF199E83),
          topLeft = Offset(0f, cy - radius),
          size = Size(activeW, trackHeight),
          cornerRadius = CornerRadius(radius, radius)
        )
      }
      val thumbRadius = 6.dp.toPx()
      drawCircle(
        color = Color(0xFF80CBC4),
        radius = thumbRadius,
        center = Offset(
          activeW.coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius)),
          cy
        )
      )
    }
  }
}

internal fun formatDuration(durationMs: Long): String {
  if (durationMs <= 0L) return "0:00"
  val totalSec = ((durationMs + 500L) / 1000L).toInt().coerceAtLeast(0)
  val mins = totalSec / 60
  val secs = totalSec % 60
  return String.format(Locale.US, "%d:%02d", mins, secs)
}

internal fun formatFileSize(bytes: Long): String {
  if (bytes <= 0L) return ""
  val kb = bytes / 1024.0
  return if (kb < 1024.0) {
    String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
  } else {
    String.format(Locale.US, "%.1f MB", kb / 1024.0)
  }
}
