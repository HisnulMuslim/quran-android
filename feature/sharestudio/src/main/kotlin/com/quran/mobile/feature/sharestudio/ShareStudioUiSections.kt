package com.quran.mobile.feature.sharestudio

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Pause
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyColumnItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import timber.log.Timber
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt

internal fun buildInlineCatalogItems(
  downloaded: List<RemoteAyahBackgroundItem>,
  all: List<RemoteAyahBackgroundItem>,
  selectedId: String?
): List<RemoteAyahBackgroundItem> {
  val minimumInlineCount = 4
  val maxInlineCount = 12
  val orderedDownloaded = if (selectedId != null && downloaded.any { it.id == selectedId }) {
    val active = downloaded.first { it.id == selectedId }
    listOf(active) + downloaded.filterNot { it.id == selectedId }
  } else {
    downloaded
  }
  if (orderedDownloaded.size >= minimumInlineCount) {
    return orderedDownloaded.take(maxInlineCount)
  }
  val downloadedIds = orderedDownloaded.map { it.id }.toSet()
  return orderedDownloaded + all.filter { it.id !in downloadedIds }.take(minimumInlineCount - orderedDownloaded.size)
}

internal fun findCueIndexAt(cues: List<AyahVideoExporter.AyahAudioCue>, relMs: Long): Int {
  for (i in cues.indices.reversed()) {
    if (relMs >= cues[i].relativeStartMs) return i
  }
  return 0
}

internal fun findExportPlanAt(
  plans: List<AyahVideoExporter.ExportSlidePlan>,
  relMs: Long
): AyahVideoExporter.ExportSlidePlan? {
  for (i in plans.indices.reversed()) {
    val plan = plans[i]
    if (relMs >= plan.startMs && (plan.endMs == Long.MAX_VALUE || relMs < plan.endMs)) {
      return plan
    }
  }
  return plans.firstOrNull { relMs >= it.startMs && it.endMs == Long.MAX_VALUE }
}

internal fun requestPostNotificationsIfNeeded(
  context: Context,
  forceAsk: Boolean,
  alreadyPrompted: Boolean,
  markPrompted: () -> Unit,
  launcher: ActivityResultLauncher<String>
) {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
  val granted = ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.POST_NOTIFICATIONS
  ) == PackageManager.PERMISSION_GRANTED
  if (!granted && (forceAsk || !alreadyPrompted)) {
    markPrompted()
    runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
  }
}

@Composable
internal fun StudioAspectAndBackgroundControls(
  isVideoMode: Boolean,
  isKannada: Boolean,
  selectedAspectRatio: AyahCardAspectRatio,
  onSelectAspectRatio: (AyahCardAspectRatio) -> Unit,
  backgroundMode: Int,
  onSelectBackgroundMode: (Int) -> Unit,
  selectedTheme: AyahCardTheme,
  onSelectTheme: (AyahCardTheme) -> Unit,
  inlineVideoCatalogItems: List<RemoteAyahBackgroundItem>,
  inlinePhotoCatalogItems: List<RemoteAyahBackgroundItem>,
  selectedRemoteVideoItem: RemoteAyahBackgroundItem?,
  selectedRemotePhotoItem: RemoteAyahBackgroundItem?,
  downloadedVideoIdSet: Set<String>,
  downloadedPhotoIdSet: Set<String>,
  isLoadingRemoteVideo: Boolean,
  isLoadingRemoteImage: Boolean,
  isLoadingCatalog: Boolean,
  repository: RemoteBackgroundRepository,
  isLiveVideoBackground: Boolean,
  activePhotoBitmap: Bitmap?,
  downloadedCloudPhoto: Bitmap?,
  photoScale: Float,
  onPhotoScaleChange: (Float) -> Unit,
  backgroundTint: Float,
  onBackgroundTintChange: (Float) -> Unit,
  onBrowseCloudSheet: (Int) -> Unit,
  onSelectCloudPhotoItem: (RemoteAyahBackgroundItem) -> Unit,
  onSelectCloudVideoItem: (RemoteAyahBackgroundItem) -> Unit
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current

  // 1. Aspect Ratio Selector (1:1, 4:5, 9:16)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    AyahCardAspectRatio.entries.forEach { ratio ->
      val selected = selectedAspectRatio == ratio
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) palette.accentSolid else palette.surface,
        modifier = Modifier
          .weight(1f)
          .clickable { onSelectAspectRatio(ratio) }
      ) {
        Text(
          text = ratio.displayName(context),
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          color = if (selected) Color.White else palette.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
        )
      }
    }
  }

  // 2. Background Mode Segmented Control: Colors vs Photos (vs Videos in video mode)
  val bgModeOptions = if (isVideoMode) {
    listOf(
      stringResource(R.string.share_bg_colors),
      stringResource(R.string.share_bg_photos),
      stringResource(R.string.share_bg_videos)
    )
  } else {
    listOf(
      stringResource(R.string.share_bg_colors),
      stringResource(R.string.share_bg_photos)
    )
  }
  StudioTabBand(
    options = bgModeOptions,
    selectedIndex = backgroundMode.coerceIn(0, bgModeOptions.lastIndex),
    onSelect = onSelectBackgroundMode,
    modifier = Modifier.padding(horizontal = 16.dp),
    height = 34.dp,
    fontSize = 12.5.sp
  )

  if (backgroundMode == 0) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically
    ) {
      AyahCardTheme.entries.forEach { theme ->
        val isSelected = selectedTheme == theme
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                listOf(Color(theme.gradientStart), Color(theme.gradientEnd))
              )
            )
            .border(
              width = if (isSelected) 3.dp else 1.dp,
              color = if (isSelected) palette.accentContent else palette.border,
              shape = CircleShape
            )
            .clickable { onSelectTheme(theme) },
          contentAlignment = Alignment.Center
        ) {
          if (isSelected) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              tint = if (theme.isLight) Color.Black else Color.White,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }
    }
  } else if (backgroundMode == 2 && isVideoMode) {
    CloudBackgroundSwatchesRow(
      items = inlineVideoCatalogItems,
      isKannada = isKannada,
      repository = repository,
      selectedId = selectedRemoteVideoItem?.id,
      downloadedIds = downloadedVideoIdSet,
      isLoadingInline = inlineVideoCatalogItems.isEmpty() && (isLoadingRemoteVideo || isLoadingCatalog),
      moreDescription = stringResource(R.string.share_more_cloud_videos_desc),
      browseLabel = stringResource(R.string.share_browse_cloud_videos),
      downloadedBadgeIcon = Icons.Default.Videocam,
      onBrowseMore = { onBrowseCloudSheet(1) },
      onSelectItem = onSelectCloudVideoItem
    )

    if (isLiveVideoBackground) {
      StepperCard(
        label = stringResource(R.string.share_video_zoom),
        valueText = "${(photoScale * 100).roundToInt()}%",
        canDecrease = photoScale > 1.05f,
        canIncrease = photoScale < 1.95f,
        onDecrease = { onPhotoScaleChange((photoScale - 0.1f).coerceAtLeast(1.0f)) },
        onIncrease = { onPhotoScaleChange((photoScale + 0.1f).coerceAtMost(2.0f)) },
        modifier = Modifier.padding(horizontal = 16.dp)
      )
    }
  } else {
    CloudBackgroundSwatchesRow(
      items = inlinePhotoCatalogItems,
      isKannada = isKannada,
      repository = repository,
      selectedId = selectedRemotePhotoItem?.id,
      downloadedIds = downloadedPhotoIdSet,
      isLoadingInline = inlinePhotoCatalogItems.isEmpty() && (isLoadingRemoteImage || isLoadingCatalog),
      moreDescription = stringResource(R.string.share_more_cloud_backgrounds_desc),
      browseLabel = stringResource(R.string.share_browse_cloud_photos),
      downloadedBadgeIcon = Icons.Default.Photo,
      onBrowseMore = { onBrowseCloudSheet(0) },
      onSelectItem = onSelectCloudPhotoItem
    )

    if (downloadedCloudPhoto != null) {
      StepperCard(
        label = stringResource(R.string.share_photo_zoom),
        valueText = "${(photoScale * 100).roundToInt()}%",
        canDecrease = photoScale > 1.05f,
        canIncrease = photoScale < 1.95f,
        onDecrease = { onPhotoScaleChange((photoScale - 0.1f).coerceAtLeast(1.0f)) },
        onIncrease = { onPhotoScaleChange((photoScale + 0.1f).coerceAtMost(2.0f)) },
        modifier = Modifier.padding(horizontal = 16.dp)
      )
    }
  }

  if (isLiveVideoBackground || activePhotoBitmap != null) {
    StepperCard(
      label = stringResource(R.string.share_bg_tint),
      valueText = "${(backgroundTint * 100).roundToInt()}%",
      canDecrease = backgroundTint > 0.05f,
      canIncrease = backgroundTint < 0.95f,
      onDecrease = { onBackgroundTintChange(((backgroundTint * 10f).roundToInt() - 1).coerceAtLeast(0) / 10f) },
      onIncrease = { onBackgroundTintChange(((backgroundTint * 10f).roundToInt() + 1).coerceAtMost(10) / 10f) },
      modifier = Modifier.padding(horizontal = 16.dp)
    )
  }
}

@Composable
internal fun StudioCaptionModeControls(
  captionMode: AyahShareCaptionMode,
  onSelectCaptionMode: (AyahShareCaptionMode) -> Unit,
  isVideoMode: Boolean = false,
  captionText: String? = null
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text(
      text = stringResource(R.string.share_accompanying_text),
      fontSize = 13.sp,
      fontWeight = FontWeight.Medium,
      color = palette.textMuted,
      modifier = Modifier.padding(start = 4.dp)
    )
    SegmentedControlRow(
      options = AyahShareCaptionMode.entries.map { it.displayName(context) },
      selectedIndex = AyahShareCaptionMode.entries.indexOf(captionMode),
      onSelect = { idx -> onSelectCaptionMode(AyahShareCaptionMode.entries[idx]) }
    )
    // What the choice sends with the card, so it is clear before sharing (iOS captionSample).
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = palette.surface,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        if (captionText.isNullOrBlank()) {
          Text(
            text = stringResource(if (isVideoMode) R.string.share_caption_none_video else R.string.share_caption_none_image),
            fontSize = 12.sp,
            color = palette.textMuted
          )
        } else {
          Text(
            text = stringResource(if (isVideoMode) R.string.share_caption_sent_with_video else R.string.share_caption_sent_with_image),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textMuted
          )
          Text(
            text = captionText,
            fontSize = 12.sp,
            color = palette.textPrimary,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioCloudBackgroundsSheet(
  isVideoMode: Boolean,
  isKannada: Boolean,
  repository: RemoteBackgroundRepository,
  cloudSheetTab: Int,
  onCloudSheetTabChange: (Int) -> Unit,
  videoResolutionFilter: RemoteVideoResolutionFilter,
  onVideoResolutionFilterChange: (RemoteVideoResolutionFilter) -> Unit,
  videoCatalogItems: List<RemoteAyahBackgroundItem>,
  photoCatalogItems: List<RemoteAyahBackgroundItem>,
  isCatalogEmpty: Boolean,
  isLoadingCatalog: Boolean,
  backgroundMode: Int,
  selectedRemoteVideoItem: RemoteAyahBackgroundItem?,
  selectedRemotePhotoItem: RemoteAyahBackgroundItem?,
  downloadedVideoIdSet: Set<String>,
  downloadedPhotoIdSet: Set<String>,
  onSelectVideo: (RemoteAyahBackgroundItem) -> Unit,
  onSelectPhoto: (RemoteAyahBackgroundItem) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val gridState = rememberLazyGridState()
  val hdVideoItems = remember(videoCatalogItems) { videoCatalogItems.filter { it.isHdVideo } }
  val standardVideoItems = remember(videoCatalogItems) { videoCatalogItems.filter { !it.isHdVideo } }
  val fullSheetItems = remember(
    isVideoMode,
    cloudSheetTab,
    videoResolutionFilter,
    videoCatalogItems,
    hdVideoItems,
    standardVideoItems,
    photoCatalogItems
  ) {
    when {
      isVideoMode && cloudSheetTab == 1 && videoCatalogItems.isNotEmpty() -> when (videoResolutionFilter) {
        RemoteVideoResolutionFilter.ALL -> videoCatalogItems
        RemoteVideoResolutionFilter.HD_1080P -> hdVideoItems
        RemoteVideoResolutionFilter.STANDARD_720P -> standardVideoItems
      }
      else -> photoCatalogItems
    }
  }
  val sheetPageSize = 30
  var visibleLimit by remember(cloudSheetTab, videoResolutionFilter) {
    mutableIntStateOf(sheetPageSize)
  }
  val activeSheetItems = remember(fullSheetItems, visibleLimit) {
    if (fullSheetItems.size <= visibleLimit) fullSheetItems else fullSheetItems.take(visibleLimit)
  }
  LaunchedEffect(cloudSheetTab, videoResolutionFilter) {
    gridState.scrollToItem(0)
  }
  LaunchedEffect(gridState, fullSheetItems.size) {
    snapshotFlow {
      val info = gridState.layoutInfo
      val lastIdx = info.visibleItemsInfo.lastOrNull()?.index ?: 0
      lastIdx to info.totalItemsCount
    }
      .distinctUntilChanged()
      .collect { (lastIdx, total) ->
        val currentLimit = visibleLimit
        if (total >= currentLimit && lastIdx >= total - 6 && currentLimit < fullSheetItems.size) {
          visibleLimit = (currentLimit + sheetPageSize).coerceAtMost(fullSheetItems.size)
        }
      }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
    contentColor = palette.textPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp)
    ) {
      Text(
        text = stringResource(R.string.share_cloud_backgrounds),
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
        modifier = Modifier.padding(bottom = 12.dp)
      )

      if (isVideoMode && videoCatalogItems.isNotEmpty()) {
        StudioTabBand(
          options = listOf(
            stringResource(R.string.share_bg_photos),
            stringResource(R.string.share_bg_videos)
          ),
          selectedIndex = cloudSheetTab.coerceIn(0, 1),
          onSelect = onCloudSheetTabChange,
          modifier = Modifier.padding(bottom = 8.dp)
        )

        if (cloudSheetTab == 1) {
          SegmentedControlRow(
            options = listOf(
              "${RemoteVideoResolutionFilter.ALL.displayName(context)} (${videoCatalogItems.size})",
              "${RemoteVideoResolutionFilter.HD_1080P.displayName(context)} (${hdVideoItems.size})",
              "${RemoteVideoResolutionFilter.STANDARD_720P.displayName(context)} (${standardVideoItems.size})"
            ),
            selectedIndex = RemoteVideoResolutionFilter.entries.indexOf(videoResolutionFilter).coerceAtLeast(0),
            onSelect = { idx ->
              onVideoResolutionFilterChange(
                RemoteVideoResolutionFilter.entries.getOrElse(idx) {
                  RemoteVideoResolutionFilter.ALL
                }
              )
            },
            modifier = Modifier.padding(bottom = 10.dp)
          )
        }
      }

      if (fullSheetItems.size > sheetPageSize) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = pickLocalizedLabel(
              context,
              "Showing ${activeSheetItems.size} of ${fullSheetItems.size}",
              "${fullSheetItems.size} ರಲ್ಲಿ ${activeSheetItems.size} ತೋರಿಸಲಾಗುತ್ತಿದೆ",
              "عرض ${activeSheetItems.size} من ${fullSheetItems.size}"
            ),
            fontSize = 12.sp,
            color = palette.textMuted
          )
          if (activeSheetItems.size < fullSheetItems.size) {
            TextButton(
              onClick = {
                visibleLimit = (visibleLimit + sheetPageSize).coerceAtMost(fullSheetItems.size)
              },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.height(28.dp)
            ) {
              Text(
                text = pickLocalizedLabel(
                  context,
                  "Load more +${minOf(sheetPageSize, fullSheetItems.size - activeSheetItems.size)}",
                  "ಇನ್ನಷ್ಟು +${minOf(sheetPageSize, fullSheetItems.size - activeSheetItems.size)}",
                  "عرض المزيد +${minOf(sheetPageSize, fullSheetItems.size - activeSheetItems.size)}"
                ),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accentContent
              )
            }
          }
        }
      }

      if (isLoadingCatalog && isCatalogEmpty) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
          contentAlignment = Alignment.Center
        ) {
          CircularProgressIndicator(color = palette.accentContent)
        }
      } else if (activeSheetItems.isEmpty()) {
        val emptyMessage = if (
          isVideoMode &&
          cloudSheetTab == 1 &&
          videoResolutionFilter == RemoteVideoResolutionFilter.HD_1080P
        ) {
          pickLocalizedLabel(
            context,
            "1080p HD videos coming soon",
            "1080p HD ವೀಡಿಯೊಗಳು ಶೀಘ್ರದಲ್ಲೇ ಬರಲಿವೆ",
            "فيديوهات 1080p HD قريباً"
          )
        } else {
          stringResource(R.string.share_no_cloud_backgrounds)
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = emptyMessage,
            color = palette.textMuted
          )
        }
      } else {
        val absorbGridFlingConnection = remember {
          object : NestedScrollConnection {
            override fun onPostScroll(
              consumed: Offset,
              available: Offset,
              source: NestedScrollSource
            ): Offset {
              return if (source == NestedScrollSource.SideEffect && available.y > 0f) {
                Offset(0f, available.y)
              } else {
                Offset.Zero
              }
            }

            override suspend fun onPostFling(
              consumed: Velocity,
              available: Velocity
            ): Velocity {
              return if (available.y > 0f) Velocity(0f, available.y) else Velocity.Zero
            }
          }
        }
        LazyVerticalGrid(
          state = gridState,
          columns = GridCells.Fixed(3),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(480.dp)
            .nestedScroll(absorbGridFlingConnection)
        ) {
          items(activeSheetItems, key = { it.id }) { item ->
            val isSelected = if (item.isVideo) {
              backgroundMode == 2 && selectedRemoteVideoItem?.id == item.id
            } else {
              backgroundMode == 1 && selectedRemotePhotoItem?.id == item.id
            }
            val isDownloaded = if (item.isVideo) {
              item.id in downloadedVideoIdSet
            } else {
              item.id in downloadedPhotoIdSet
            }
            RemoteBackgroundGridCell(
              item = item,
              isKannada = isKannada,
              repository = repository,
              isSelected = isSelected,
              isDownloaded = isDownloaded,
              onClick = {
                onDismiss()
                if (item.isVideo) {
                  onSelectVideo(item)
                } else {
                  onSelectPhoto(item)
                }
              }
            )
          }
        }
      }
    }
  }
}

/**
 * Compact tab band: text labels across the width with an underline under the selected one, on a
 * hairline. For switches that change what is shown below (studio tabs, Colors/Photos/Videos,
 * Arabic/Translation); value choices keep [SegmentedControlRow].
 */
@Composable
internal fun StudioTabBand(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = 38.dp,
  fontSize: TextUnit = 13.sp
) {
  val palette = LocalShareStudioPalette.current
  Column(modifier = modifier.fillMaxWidth()) {
    Row(modifier = Modifier.fillMaxWidth()) {
      options.forEachIndexed { idx, label ->
        val selected = idx == selectedIndex
        Column(
          modifier = Modifier
            .weight(1f)
            .height(height)
            .clickable { onSelect(idx) }
            .semantics { this.selected = selected },
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Bottom
        ) {
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(
              text = label,
              fontSize = fontSize,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              color = if (selected) palette.accentContent else palette.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 4.dp)
            )
          }
          Box(
            modifier = Modifier
              .fillMaxWidth(0.62f)
              .height(2.dp)
              .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
              .background(if (selected) palette.accentSolid else Color.Transparent)
          )
        }
      }
    }
    HorizontalDivider(color = palette.divider, thickness = 1.dp)
  }
}

@Composable
internal fun SegmentedControlRow(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalShareStudioPalette.current
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = palette.segmentedTrack,
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier.padding(3.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      options.forEachIndexed { idx, label ->
        val selected = idx == selectedIndex
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (selected) palette.segmentedThumb else Color.Transparent,
          shadowElevation = if (selected) 1.dp else 0.dp,
          modifier = Modifier
            .weight(1f)
            .clickable { onSelect(idx) }
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 5.dp, horizontal = 6.dp)
          ) {
            Text(
              text = label,
              fontSize = 12.5.sp,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              color = palette.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun ToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  enabled: Boolean = true,
  subtitle: String? = null
) {
  val palette = LocalShareStudioPalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(enabled = enabled) { onCheckedChange(!checked) }
      .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(end = 12.dp)
    ) {
      Text(
        text = label,
        fontSize = 14.sp,
        color = if (enabled) palette.textPrimary else palette.textMuted
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          fontSize = 11.sp,
          color = palette.textMuted
        )
      }
    }
    Switch(
      checked = checked,
      onCheckedChange = if (enabled) onCheckedChange else null,
      enabled = enabled,
      colors = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = palette.primaryCta,
        uncheckedThumbColor = if (palette.isDark) palette.textMuted else Color.White,
        uncheckedTrackColor = palette.surfaceElevated,
        uncheckedBorderColor = palette.border
      )
    )
  }
}

@Composable
internal fun CustomColorPickerDialog(
  title: String,
  initialColorInt: Int,
  onDismiss: () -> Unit,
  onConfirm: (Int) -> Unit
) {
  val palette = LocalShareStudioPalette.current
  var r by remember { mutableFloatStateOf(android.graphics.Color.red(initialColorInt) / 255f) }
  var g by remember { mutableFloatStateOf(android.graphics.Color.green(initialColorInt) / 255f) }
  var b by remember { mutableFloatStateOf(android.graphics.Color.blue(initialColorInt) / 255f) }
  val previewColor = Color(r, g, b)

  val quickSwatches = listOf(
    Color(0xFFFFFFFF),
    Color(0xFFF5E2AD),
    Color(0xFFFFD54F),
    Color(0xFFFF8A65),
    Color(0xFFF06292),
    Color(0xFFBA68C8),
    Color(0xFF64B5F6),
    Color(0xFF4DB6AC),
    Color(0xFF81C784),
    Color(0xFF1F2937)
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    titleContentColor = palette.textPrimary,
    textContentColor = palette.textPrimary,
    title = { Text(title, fontWeight = FontWeight.SemiBold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(previewColor)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
        )

        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          quickSwatches.forEach { c ->
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(c)
                .border(1.dp, palette.border, CircleShape)
                .clickable {
                  r = c.red
                  g = c.green
                  b = c.blue
                }
            )
          }
        }

        Column {
          Text("R: ${(r * 255).roundToInt()}", fontSize = 12.sp, color = palette.textSecondary)
          Slider(
            value = r,
            onValueChange = { r = it },
            colors = SliderDefaults.colors(thumbColor = Color.Red, activeTrackColor = Color.Red)
          )
          Text("G: ${(g * 255).roundToInt()}", fontSize = 12.sp, color = palette.textSecondary)
          Slider(
            value = g,
            onValueChange = { g = it },
            colors = SliderDefaults.colors(thumbColor = palette.primaryCta, activeTrackColor = palette.primaryCta)
          )
          Text("B: ${(b * 255).roundToInt()}", fontSize = 12.sp, color = palette.textSecondary)
          Slider(
            value = b,
            onValueChange = { b = it },
            colors = SliderDefaults.colors(thumbColor = Color.Blue, activeTrackColor = Color.Blue)
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(previewColor.toArgb()) }) {
        Text(stringResource(R.string.share_ok), color = palette.accentContent)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.share_cancel), color = palette.textSecondary)
      }
    }
  )
}

/** Each time the App End Card is switched off: what it does for viewers, then keep / turn off. */
@Composable
private fun EndCardOffDialog(onKeep: () -> Unit, onTurnOff: () -> Unit) {
  val palette = LocalShareStudioPalette.current
  AlertDialog(
    onDismissRequest = onKeep,
    containerColor = palette.surface,
    titleContentColor = palette.textPrimary,
    textContentColor = palette.textSecondary,
    icon = {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(palette.accentSolid.copy(alpha = if (palette.isDark) 0.22f else 0.12f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Share,
          contentDescription = null,
          tint = palette.accentContent,
          modifier = Modifier.size(22.dp)
        )
      }
    },
    title = {
      Text(
        text = stringResource(R.string.share_no_badge_dialog_title),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(R.string.share_end_card_off_dialog_message),
          fontSize = 13.5.sp,
          lineHeight = 19.sp,
          color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = onKeep,
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(containerColor = palette.primaryCta, contentColor = Color.White),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = stringResource(R.string.share_end_card_off_keep),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
          )
        }
        TextButton(onClick = onTurnOff, modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.share_end_card_off_confirm),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textMuted,
            maxLines = 1
          )
        }
      }
    },
    confirmButton = {}
  )
}

@Composable
private fun NoBadgeSadaqahJariyahDialog(
  isVideoMode: Boolean,
  onKeepMinimal: () -> Unit,
  onKeepFull: () -> Unit,
  onHideAnyway: () -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    titleContentColor = palette.textPrimary,
    textContentColor = palette.textSecondary,
    icon = {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(palette.accentSolid.copy(alpha = if (palette.isDark) 0.22f else 0.12f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Share,
          contentDescription = null,
          tint = palette.accentContent,
          modifier = Modifier.size(22.dp)
        )
      }
    },
    title = {
      Text(
        text = stringResource(R.string.share_no_badge_dialog_title),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(
            if (isVideoMode) R.string.share_no_badge_dialog_message_video else R.string.share_no_badge_dialog_message
          ),
          fontSize = 13.5.sp,
          lineHeight = 19.sp,
          color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = onKeepMinimal,
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.primaryCta,
            contentColor = Color.White
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = stringResource(R.string.share_no_badge_keep_minimal),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
          )
        }
        OutlinedButton(
          onClick = onKeepFull,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, palette.subtleBorder),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = stringResource(R.string.share_no_badge_keep_full),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
          )
        }
        TextButton(
          onClick = onHideAnyway,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = stringResource(R.string.share_no_badge_hide_anyway),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textMuted,
            maxLines = 1
          )
        }
      }
    },
    confirmButton = {}
  )
}

@Composable
private fun RemoteBackgroundGridCell(
  item: RemoteAyahBackgroundItem,
  isKannada: Boolean,
  repository: RemoteBackgroundRepository,
  isSelected: Boolean,
  isDownloaded: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  var thumbBitmap by remember(item.id) {
    mutableStateOf(repository.getCachedBitmap("thumb_${item.id}"))
  }
  var isLoadingThumb by remember(item.id) {
    mutableStateOf(thumbBitmap == null)
  }

  LaunchedEffect(item.id) {
    if (thumbBitmap == null) {
      isLoadingThumb = true
      thumbBitmap = try {
        repository.loadImage(
          url = item.thumbnailUrl,
          cacheKey = "thumb_${item.id}"
        )
      } finally {
        isLoadingThumb = false
      }
    }
  }

  Box(
    modifier = Modifier
      .aspectRatio(0.8f)
      .clip(RoundedCornerShape(10.dp))
      .background(palette.thumbPlaceholder)
      .border(
        width = if (isSelected) 3.dp else 0.5.dp,
        color = if (isSelected) palette.accentContent else palette.subtleBorder,
        shape = RoundedCornerShape(10.dp)
      )
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    val bmp = thumbBitmap
    if (bmp != null && !bmp.isRecycled) {
      val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
      Image(
        bitmap = imageBitmap,
        contentDescription = item.localizedName(isKannada),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else if (isLoadingThumb) {
      CircularProgressIndicator(
        strokeWidth = 2.dp,
        color = palette.accentContent,
        modifier = Modifier.size(20.dp)
      )
    } else {
      Text(
        text = item.localizedName(isKannada),
        fontSize = 11.sp,
        color = palette.textMuted,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(6.dp)
      )
    }

    if (item.isVideo && item.isHdVideo) {
      Surface(
        color = palette.accentSolid.copy(alpha = 0.92f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(6.dp)
      ) {
        Text(
          text = "HD",
          color = Color.White,
          fontSize = 9.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
      }
    }

    if (item.isVideo) {
      item.formattedSizeLabel()?.let { sizeText ->
        Surface(
          color = Color.Black.copy(alpha = 0.65f),
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
        ) {
          Text(
            text = sizeText,
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
          )
        }
      }
    }

    if (item.isVideo || isDownloaded) {
      Surface(
        color = Color.Black.copy(alpha = 0.65f),
        shape = CircleShape,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(6.dp)
      ) {
        Icon(
          imageVector = if (isDownloaded) Icons.Default.Check else Icons.Default.Videocam,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier
            .padding(4.dp)
            .size(12.dp)
        )
      }
    }
  }
}

@Composable
private fun CloudBackgroundSwatchesRow(
  items: List<RemoteAyahBackgroundItem>,
  isKannada: Boolean,
  repository: RemoteBackgroundRepository,
  selectedId: String?,
  downloadedIds: Set<String>,
  isLoadingInline: Boolean,
  moreDescription: String,
  browseLabel: String,
  downloadedBadgeIcon: ImageVector,
  onBrowseMore: () -> Unit,
  onSelectItem: (RemoteAyahBackgroundItem) -> Unit
) {
  val palette = LocalShareStudioPalette.current
  val tintAlpha = if (palette.isDark) 0.16f else 0.10f
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState())
      .padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .width(56.dp)
        .clickable(onClick = onBrowseMore)
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(palette.accentContent.copy(alpha = tintAlpha))
          .border(1.5.dp, palette.accentContent.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.CloudDownload,
          contentDescription = moreDescription,
          tint = palette.accentContent,
          modifier = Modifier.size(20.dp)
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.share_more),
        fontSize = 11.sp,
        color = palette.textSecondary,
        maxLines = 1
      )
    }

    if (items.isEmpty()) {
      if (isLoadingInline) {
        Box(
          modifier = Modifier.height(48.dp),
          contentAlignment = Alignment.Center
        ) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = palette.accentContent,
            modifier = Modifier.size(22.dp)
          )
        }
      } else {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = palette.accentContent.copy(alpha = tintAlpha),
          border = BorderStroke(1.dp, palette.accentContent.copy(alpha = 0.35f)),
          modifier = Modifier.clickable(onClick = onBrowseMore)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Default.CloudDownload,
              contentDescription = null,
              tint = palette.accentContent,
              modifier = Modifier.size(16.dp)
            )
            Text(
              text = browseLabel,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.accentContent
            )
          }
        }
      }
    } else {
      items.forEach { item ->
        CloudMediaSwatchCell(
          item = item,
          isKannada = isKannada,
          repository = repository,
          isSelected = selectedId == item.id,
          isDownloaded = item.id in downloadedIds,
          downloadedBadgeIcon = downloadedBadgeIcon,
          onClick = { onSelectItem(item) }
        )
      }
    }
  }
}

@Composable
private fun CloudMediaSwatchCell(
  item: RemoteAyahBackgroundItem,
  isKannada: Boolean,
  repository: RemoteBackgroundRepository,
  isSelected: Boolean,
  isDownloaded: Boolean,
  downloadedBadgeIcon: ImageVector,
  onClick: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  var thumbBitmap by remember(item.id) {
    mutableStateOf(repository.getCachedBitmap("thumb_${item.id}"))
  }

  LaunchedEffect(item.id) {
    if (thumbBitmap == null) {
      thumbBitmap = runCatching {
        repository.loadImage(url = item.thumbnailUrl, cacheKey = "thumb_${item.id}")
      }.getOrNull()
    }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .width(56.dp)
      .clickable(onClick = onClick)
  ) {
    Box(
      modifier = Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(palette.thumbPlaceholder)
        .border(
          width = if (isSelected) 3.dp else 1.dp,
          color = if (isSelected) palette.accentContent else palette.border,
          shape = CircleShape
        ),
      contentAlignment = Alignment.Center
    ) {
      val bmp = thumbBitmap
      if (bmp != null && !bmp.isRecycled) {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
          bitmap = imageBitmap,
          contentDescription = item.localizedName(isKannada),
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      }
      if (!isDownloaded) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Download,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
          )
        }
      } else if (isSelected) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(18.dp)
        )
      } else {
        Icon(
          imageVector = downloadedBadgeIcon,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.85f),
          modifier = Modifier.size(14.dp)
        )
      }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = item.localizedName(isKannada),
      fontSize = 11.sp,
      color = if (isSelected) palette.accentContent else palette.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

private val videoPlayerReleaseExecutor = Executors.newSingleThreadExecutor { runnable ->
  Thread(runnable, "bg-video-release").apply { isDaemon = true }
}

@Composable
fun LoopingBackgroundVideoView(
  videoFile: File,
  zoom: Float,
  modifier: Modifier = Modifier,
  isPaused: Boolean = false
) {
  key(videoFile.absolutePath) {
    val playerState = remember {
      object {
        var player: MediaPlayer? = null
        var surface: Surface? = null
        var videoWidth = 0
        var videoHeight = 0
        var currentZoom = zoom
        var isPrepared = false
        var paused = isPaused

        fun syncPlayState() {
          val mp = player ?: return
          if (!isPrepared) return
          runCatching {
            if (paused && mp.isPlaying) {
              mp.pause()
            } else if (!paused && !mp.isPlaying) {
              mp.start()
            }
          }
        }

        fun applyTransform(tv: TextureView) {
          val viewW = tv.width.toFloat()
          val viewH = tv.height.toFloat()
          if (viewW <= 0f || viewH <= 0f || videoWidth <= 0 || videoHeight <= 0) return
          val viewRatio = viewW / viewH
          val vidRatio = videoWidth.toFloat() / videoHeight.toFloat()
          val z = maxOf(1f, currentZoom)
          val scaleX: Float
          val scaleY: Float
          if (vidRatio > viewRatio) {
            scaleX = (vidRatio / viewRatio) * z
            scaleY = z
          } else {
            scaleX = z
            scaleY = (viewRatio / vidRatio) * z
          }
          val matrix = Matrix()
          matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
          tv.setTransform(matrix)
        }

        fun release() {
          isPrepared = false
          val dyingPlayer = player
          val dyingSurface = surface
          player = null
          surface = null
          if (dyingPlayer != null || dyingSurface != null) {
            runCatching { dyingPlayer?.setOnPreparedListener(null) }
            runCatching { dyingPlayer?.setOnVideoSizeChangedListener(null) }
            runCatching { dyingPlayer?.setOnErrorListener(null) }
            runCatching { dyingPlayer?.setSurface(null) }
            videoPlayerReleaseExecutor.execute {
              runCatching { dyingPlayer?.stop() }
              runCatching { dyingPlayer?.release() }
              runCatching { dyingSurface?.release() }
            }
          }
        }
      }
    }

    DisposableEffect(Unit) {
      onDispose {
        playerState.release()
      }
    }

    AndroidView(
      factory = { ctx ->
        TextureView(ctx).apply {
          clipToOutline = true
          addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            playerState.applyTransform(this)
          }
          surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
              playerState.release()
              val s = Surface(st)
              playerState.surface = s
              val mp = MediaPlayer()
              playerState.player = mp
              try {
                mp.setDataSource(videoFile.absolutePath)
                mp.setSurface(s)
                mp.isLooping = true
                mp.setVolume(0f, 0f)
                mp.setOnErrorListener { _, _, _ -> true }
                mp.setOnVideoSizeChangedListener { _, vw, vh ->
                  playerState.videoWidth = vw
                  playerState.videoHeight = vh
                  playerState.applyTransform(this@apply)
                }
                mp.setOnPreparedListener {
                  playerState.isPrepared = true
                  playerState.videoWidth = it.videoWidth
                  playerState.videoHeight = it.videoHeight
                  playerState.applyTransform(this@apply)
                  if (!playerState.paused) {
                    it.start()
                  }
                }
                mp.prepareAsync()
              } catch (e: Exception) {
                Timber.e(e, "Failed to start preview video player")
                playerState.release()
              }
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
              playerState.applyTransform(this@apply)
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
              playerState.release()
              return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
          }
        }
      },
      update = { tv ->
        playerState.currentZoom = zoom
        playerState.paused = isPaused
        playerState.applyTransform(tv)
        playerState.syncPlayState()
      },
      onRelease = { tv ->
        tv.surfaceTextureListener = null
        playerState.release()
      },
      modifier = modifier
    )
  }
}


@Composable
internal fun ShareStudioEffects(controller: ShareStudioController) {
  val context = controller.context
  LaunchedEffect(controller) {
    controller.loadRecommendedQuality()
  }
  LaunchedEffect(controller, controller.isVideoMode, controller.selectedQariId) {
    controller.refreshWordHighlightSupport()
  }
  LaunchedEffect(controller) {
    RecitationMilestoneTracker.initialize(context)
    RecitationMilestoneTracker.state.collect { snapshot ->
      controller.milestoneSnapshot = snapshot
      when {
        snapshot.newlyUnlockedClean -> {
          RecitationMilestoneTracker.consumePendingCelebrations(context)
          controller.snackbarHostState.showSnackbar(
            // "No Badge is now unlocked" read as if nothing was unlocked.
            context.getString(R.string.share_watermark_unlocked_clean_celebration)
          )
        }
        snapshot.newlyUnlockedMinimal -> {
          RecitationMilestoneTracker.consumePendingCelebrations(context)
          controller.snackbarHostState.showSnackbar(
            if (controller.isVideoMode) {
              context.getString(R.string.share_end_card_unlocked_celebration)
            } else {
              context.getString(
                R.string.share_watermark_unlocked_celebration,
                AyahCardWatermarkMode.MINIMAL_TEXT.displayName(context)
              )
            }
          )
        }
      }
    }
  }
  LaunchedEffect(controller.isPlayingAudioPreview) {
    RecitationMilestoneTracker.setAudioPlaying(context, "studio_preview", controller.isPlayingAudioPreview)
  }
  LaunchedEffect(controller) {
    VideoExportCoordinator.state.collect { controller.coordinatorState = it }
  }
  LaunchedEffect(controller) {
    controller.collectExportEvents()
  }
  LaunchedEffect(controller) {
    controller.loadCatalog()
  }
  LaunchedEffect(
    controller.photoCatalogItems,
    controller.downloadedCloudPhoto,
    controller.isLoadingRemoteImage
  ) {
    controller.refreshDownloadedPhotoIds()
  }
  LaunchedEffect(
    controller.videoCatalogItems,
    controller.downloadedCloudVideoFile,
    controller.isLoadingRemoteVideo
  ) {
    controller.refreshDownloadedVideoIds()
  }
  LaunchedEffect(
    controller.activePreviewCues,
    controller.activeData,
    controller.isKn,
    controller.syncAyahWithAudio,
    controller.effectiveHighlightWords,
    controller.selectedQariId,
    controller.splitLongAyahs,
    controller.selectedAspectRatio,
    controller.selectedArabicFont,
    controller.selectedTranslationFont,
    controller.fontSizeScale,
    controller.translationSizeScale,
    controller.showArabic,
    controller.showTranslation,
    controller.showFootnotes
  ) {
    controller.rebuildPreviewSlidePlans()
  }
  LaunchedEffect(controller.isPreviewMuted, controller.mediaPlayer) {
    val vol = if (controller.isPreviewMuted) 0f else 1f
    runCatching { controller.mediaPlayer?.volume = vol }
  }
  LaunchedEffect(
    controller.isVideoMode,
    controller.activeData.startSura,
    controller.activeData.startAyah,
    controller.targetEndAyah,
    controller.selectedQariId,
    controller.isLifecycleResumed
  ) {
    controller.checkAudioEligibilityAndAutoPlay()
  }
  LaunchedEffect(controller) {
    snapshotFlow { controller.buildPreviewRenderSignature() }
      .distinctUntilChanged()
      .collectLatest { sig ->
        controller.renderPreviewBitmap(sig)
      }
  }

  val lifecycleOwner = context as? LifecycleOwner
  DisposableEffect(lifecycleOwner, context, controller.isVideoMode) {
    val hostActivity = context as? ShareAyahImageActivity
    if (hostActivity != null && controller.isVideoMode) {
      hostActivity.onVolumeUpAction = {
        if (controller.isPreviewMuted) {
          controller.unmutePreviewExplicitly()
        }
      }
    }
    val isCurrentlyStarted = lifecycleOwner?.lifecycle?.currentState
      ?.isAtLeast(Lifecycle.State.STARTED) ?: true
    VideoExportCoordinator.setGenerationScreenVisible("studio", isCurrentlyStarted)
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> {
          VideoExportCoordinator.setGenerationScreenVisible("studio", true)
        }
        Lifecycle.Event.ON_RESUME -> {
          controller.isLifecycleResumed = true
          RecitationMilestoneTracker.setAppForeground(context, true)
          if (!controller.userUnmutedInSession && !SharePreviewPlaybackPolicy.isSharePreviewMuted(context)) {
            controller.isPreviewMuted = SharePreviewPlaybackPolicy.shouldStartPreviewMuted(context, false)
          }
        }
        Lifecycle.Event.ON_PAUSE -> {
          controller.isLifecycleResumed = false
          RecitationMilestoneTracker.setAppForeground(context, false)
          controller.stopAudioPreview()
        }
        Lifecycle.Event.ON_STOP -> {
          VideoExportCoordinator.setGenerationScreenVisible("studio", false)
        }
        else -> Unit
      }
    }
    lifecycleOwner?.lifecycle?.addObserver(observer)

    val noisyReceiver = object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
          controller.handleNoisyAudio()
        }
      }
    }
    runCatching {
      ContextCompat.registerReceiver(
        context,
        noisyReceiver,
        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        ContextCompat.RECEIVER_NOT_EXPORTED
      )
    }

    onDispose {
      RecitationMilestoneTracker.setAudioPlaying(context, "studio_preview", false)
      RecitationMilestoneTracker.setAppForeground(context, false)
      VideoExportCoordinator.setGenerationScreenVisible("studio", false)
      hostActivity?.onVolumeUpAction = null
      lifecycleOwner?.lifecycle?.removeObserver(observer)
      runCatching { context.unregisterReceiver(noisyReceiver) }
      controller.dispose()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioTopBar(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val context = controller.context
  TopAppBar(
    colors = TopAppBarDefaults.topAppBarColors(
      containerColor = palette.surface,
      titleContentColor = palette.textPrimary,
      navigationIconContentColor = palette.textPrimary
    ),
    navigationIcon = {
      IconButton(onClick = { controller.handleCloseTapped() }) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = stringResource(R.string.share_close)
        )
      }
    },
    title = {
      Text(
        text = stringResource(if (controller.isVideoMode) R.string.share_video_title else R.string.share_card_title),
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    },
    actions = {
      if (controller.isVideoMode) {
        IconButton(
          onClick = { context.startActivity(GeneratedVideosActivity.createIntent(context)) }
        ) {
          Box(contentAlignment = Alignment.TopEnd) {
            Icon(
              imageVector = Icons.Default.VideoLibrary,
              contentDescription = stringResource(R.string.share_gallery_open_desc),
              tint = palette.textPrimary
            )
            if (controller.isAnyVideoExportRunning) {
              Box(
                modifier = Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(palette.primaryCta)
              )
            }
          }
        }
      }
      if (controller.surahAyahCount > 0 && controller.activeData.startSura > 0 && controller.activeData.startAyah > 0) {
        val rangeChipText = if (controller.targetEndAyah > controller.activeData.startAyah) {
          "${controller.activeData.startSura}:${controller.activeData.startAyah}–${controller.targetEndAyah}"
        } else {
          "${controller.activeData.startSura}:${controller.activeData.startAyah}"
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = palette.accentContent.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
          border = BorderStroke(1.dp, palette.accentContent.copy(alpha = 0.35f)),
          modifier = Modifier
            .padding(end = 12.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = !controller.isExporting && !controller.isUpdatingAyahRange) {
              controller.openAyahRangeSheet()
            }
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = stringResource(R.string.share_edit_ayah_range),
              tint = palette.accentContent,
              modifier = Modifier.size(13.dp)
            )
            Text(
              text = rangeChipText,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.accentContent,
              maxLines = 1
            )
          }
        }
      }
    }
  )
}

@Composable
internal fun StudioBottomBar(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val isVideoMode = controller.isVideoMode
  val isExporting = controller.isExporting
  val exportActionIsSave = controller.exportActionIsSave
  Surface(
    color = palette.surface,
    shadowElevation = 8.dp
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (isExporting && isVideoMode) {
        VideoProgressBanner(
          statusText = controller.exportStatusText ?: stringResource(R.string.share_creating_video),
          percent = controller.exportProgressPercent,
          onBackground = controller.activeVideoJob?.let { { controller.moveActiveExportToBackground() } },
          onCancel = controller.activeVideoJob?.let { { controller.cancelActiveExport() } }
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Share options (quality, accompanying text): a square button, so no extra row.
        OutlinedButton(
          onClick = { controller.showShareOptionsSheet = true },
          enabled = !isExporting,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, palette.border),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (palette.isDark) palette.surfaceElevated else palette.surface,
            contentColor = palette.textPrimary
          ),
          contentPadding = PaddingValues(0.dp),
          modifier = Modifier.size(48.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = stringResource(R.string.share_options_title),
            tint = palette.textPrimary,
            modifier = Modifier.size(20.dp)
          )
        }

        OutlinedButton(
          onClick = { controller.saveToPhotos() },
          enabled = !isExporting,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, palette.border),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (palette.isDark) palette.surfaceElevated else palette.surface,
            contentColor = palette.textPrimary
          ),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier
            .weight(0.95f)
            .height(48.dp)
        ) {
          if (isExporting && exportActionIsSave) {
            CircularProgressIndicator(
              color = palette.accentContent,
              strokeWidth = 2.dp,
              modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(if (isVideoMode) R.string.share_btn_saving_video else R.string.share_btn_saving),
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Medium,
              color = palette.accentContent,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          } else {
            Icon(
              Icons.Default.Download,
              contentDescription = null,
              tint = palette.textPrimary,
              modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(if (isVideoMode) R.string.share_btn_save_video else R.string.share_btn_save_photos),
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Medium,
              color = palette.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        Button(
          onClick = { controller.shareCard() },
          enabled = !isExporting,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.primaryCta,
            contentColor = Color.White,
            disabledContainerColor = palette.primaryCta.copy(alpha = 0.5f),
            disabledContentColor = Color.White.copy(alpha = 0.8f)
          ),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier
            .weight(1.2f)
            .height(48.dp)
        ) {
          if (isExporting && !exportActionIsSave) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(17.dp)
            )
            if (isVideoMode) {
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.share_btn_preparing_video),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          } else {
            Icon(
              imageVector = if (isVideoMode) Icons.Default.Videocam else Icons.Default.Share,
              contentDescription = null,
              modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(if (isVideoMode) R.string.share_btn_share_video else R.string.share_btn_share),
              fontSize = 14.5.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioShareOptionsSheet(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val context = controller.context
  ModalBottomSheet(
    onDismissRequest = { controller.showShareOptionsSheet = false },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = palette.windowBackground
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Text(
        text = stringResource(R.string.share_options_title),
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
        modifier = Modifier.padding(horizontal = 20.dp)
      )
      if (controller.isVideoMode) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = pickLocalizedLabel(context, "Video Quality", "ವೀಡಿಯೊ ಗುಣಮಟ್ಟ", "جودة الفيديو"),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textMuted,
            modifier = Modifier.padding(horizontal = 20.dp)
          )
          SegmentedControlRow(
            options = AyahVideoExportQuality.entries.map { it.displayName(context) },
            selectedIndex = AyahVideoExportQuality.entries.indexOf(controller.selectedVideoQuality).coerceAtLeast(0),
            onSelect = { idx ->
              controller.selectedVideoQuality =
                AyahVideoExportQuality.entries.getOrElse(idx) { AyahVideoExportQuality.HIGH_1080P }
            },
            modifier = Modifier.padding(horizontal = 16.dp)
          )
        }
      }
      StudioCaptionModeControls(
        captionMode = controller.captionMode,
        onSelectCaptionMode = { controller.captionMode = it },
        isVideoMode = controller.isVideoMode,
        captionText = controller.buildShareCaptionText()
      )
    }
  }
}

@Composable
internal fun StudioScaffoldBody(
  controller: ShareStudioController,
  modifier: Modifier = Modifier
) {
  val palette = LocalShareStudioPalette.current
  BoxWithConstraints(modifier = modifier) {
    val previewHeight = if (controller.isVideoMode) {
      (maxHeight * 0.48f).coerceIn(210.dp, 340.dp)
    } else {
      (maxHeight * 0.46f).coerceIn(210.dp, 320.dp)
    }

    Column(modifier = Modifier.fillMaxSize()) {
      StudioPreviewStage(controller = controller, previewHeight = previewHeight)
      HorizontalDivider(color = palette.stageDivider, thickness = 1.dp)
      StudioCustomizationColumn(
        controller = controller,
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
      )
    }
  }
}

@Composable
private fun StudioPreviewStage(
  controller: ShareStudioController,
  previewHeight: Dp
) {
  val palette = LocalShareStudioPalette.current
  Surface(
    color = palette.windowBackground,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(previewHeight)
          .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
      ) {
        val bmp = controller.previewBitmap
        if (bmp != null && !bmp.isRecycled) {
          Box(
            modifier = Modifier
              .shadow(10.dp, RoundedCornerShape(0.dp))
              .clip(RoundedCornerShape(0.dp))
              .aspectRatio(
                1f / controller.selectedAspectRatio.heightRatio,
                matchHeightConstraintsFirst = true
              )
              .clickable { controller.isFullScreenPreview = true }
              .previewStepSwipe { controller.stepPreview(it) }
          ) {
            val pauseLivePreview = !controller.isLifecycleResumed ||
              controller.isExporting ||
              controller.isFullScreenPreview ||
              controller.showCloudSheet ||
              controller.showReciterSheet ||
              controller.showAyahRangeSheet ||
              controller.showColorPickerDialog
            StudioLiveCardCanvas(
              bitmap = bmp,
              slideKey = controller.renderedPreviewSlideKey,
              activeVideoFile = controller.downloadedCloudVideoFile,
              isLiveVideoBackground = controller.isLiveVideoBackground && !controller.isFullScreenPreview,
              photoScale = controller.photoScale,
              isPaused = pauseLivePreview,
              modifier = Modifier.fillMaxSize()
            )
          }

          if (controller.isVideoMode && controller.previewVerseStepCount > 1) {
            PreviewStepPill(controller, modifier = Modifier.align(Alignment.BottomStart))
          }

          Surface(
            shape = CircleShape,
            color = palette.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, palette.previewPillBorder),
            shadowElevation = 2.dp,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .size(34.dp)
              .clip(CircleShape)
              .clickable { controller.isFullScreenPreview = true }
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Fullscreen,
                contentDescription = stringResource(R.string.share_preview_fullscreen),
                tint = palette.textPrimary,
                modifier = Modifier.size(19.dp)
              )
            }
          }
        } else {
          CircularProgressIndicator(color = palette.accentContent)
        }

        if (controller.isLoadingRemoteImage) {
          Surface(
            color = Color.Black.copy(alpha = 0.7f),
            shape = RoundedCornerShape(20.dp)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.share_loading_bg),
                color = Color.White,
                fontSize = 12.sp
              )
            }
          }
        }
      }

      if (controller.isVideoMode) {
        StudioMiniPlayerRow(controller)
      }
    }
  }
}

/**
 * Horizontal swipe on the preview: next / previous step (ayah cards, then du'a and app card).
 * Swiping toward the start of the reading direction goes forward.
 */
@Composable
internal fun Modifier.previewStepSwipe(onStep: (Int) -> Unit): Modifier {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val thresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
  return this.pointerInput(isRtl) {
    var total = 0f
    detectHorizontalDragGestures(
      onDragStart = { total = 0f },
      onDragEnd = {
        if (kotlin.math.abs(total) > thresholdPx) {
          val forward = if (isRtl) total > 0 else total < 0
          onStep(if (forward) 1 else -1)
        }
      },
      onHorizontalDrag = { change, dragAmount ->
        change.consume()
        total += dragAmount
      }
    )
  }
}

/** "‹ 3/5 ›" on the preview stage: where you are among the ayah cards (then Du'a, App). */
@Composable
private fun PreviewStepPill(controller: ShareStudioController, modifier: Modifier = Modifier) {
  val count = controller.previewStepCount
  val index = controller.previewStepIndex
  val verses = controller.previewVerseStepCount
  val label = when {
    controller.previewingAppEndCard -> stringResource(R.string.share_timeline_app)
    controller.previewingClosingDua -> stringResource(R.string.share_timeline_dua)
    else -> "${index + 1}/$verses"
  }
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = Color.Black.copy(alpha = 0.55f),
    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.2f)),
    modifier = modifier
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
        contentDescription = null,
        tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.3f),
        modifier = Modifier
          .size(30.dp)
          .clip(CircleShape)
          .clickable(enabled = index > 0) { controller.stepPreview(-1) }
          .padding(5.dp)
      )
      Text(
        text = label,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
      )
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = if (index < count - 1) Color.White else Color.White.copy(alpha = 0.3f),
        modifier = Modifier
          .size(30.dp)
          .clip(CircleShape)
          .clickable(enabled = index < count - 1) { controller.stepPreview(1) }
          .padding(5.dp)
      )
    }
  }
}

/**
 * Mini-player under the preview, like a video player's: play/pause, a seekbar laid out exactly as
 * the exported video plays (each ayah, then the closing du'a and the App End Card), position /
 * length, and mute. Tap or drag the bar to seek; the preview shows the frame at that moment.
 */
@Composable
private fun StudioMiniPlayerRow(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val context = controller.context
  val isPlaying = controller.isPlayingAudioPreview
  val isLoading = controller.isLoadingAudioPreview
  val isMuted = controller.isPreviewMuted

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    val playLabel = resolveAudioPreviewPillLabel(
      context = context,
      isLoading = isLoading,
      isPlaying = isPlaying,
      previewQariName = controller.previewQariName,
      isAudioCachedForSelectedQari = controller.isAudioCachedForSelectedQari
    )
    Surface(
      shape = CircleShape,
      color = palette.accentSolid,
      modifier = Modifier
        .size(38.dp)
        .clip(CircleShape)
        .clickable { controller.toggleAudioPreview() }
        .semantics { contentDescription = playLabel }
    ) {
      Box(contentAlignment = Alignment.Center) {
        if (isLoading) {
          CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        } else {
          Icon(
            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
          )
        }
      }
    }

    Spacer(modifier = Modifier.width(10.dp))

    StudioSeekBar(controller, modifier = Modifier.weight(1f))

    Spacer(modifier = Modifier.width(10.dp))

    val known = controller.knownRecitationMs != null
    Text(
      text = if (known) {
        "${formatClock(controller.previewPositionMs)} / ${formatClock(controller.timelineTotalMs)}"
      } else {
        "~${formatClock(controller.timelineTotalMs)}"
      },
      fontSize = 11.5.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary,
      maxLines = 1,
      style = TextStyle(fontFeatureSettings = "tnum")
    )

    Spacer(modifier = Modifier.width(8.dp))

    val mutedTint = if (isMuted) Color(0xFFB45309) else palette.accentContent
    Surface(
      shape = CircleShape,
      color = if (isMuted) Color(0x2EB45309) else palette.surface,
      border = BorderStroke(1.dp, if (isMuted) Color(0x99D97706) else palette.previewPillBorder),
      modifier = Modifier
        .size(36.dp)
        .clip(CircleShape)
        .clickable { controller.togglePreviewMute() }
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
          contentDescription = stringResource(
            if (isMuted) R.string.share_unmute_preview_desc else R.string.share_mute_preview_desc
          ),
          tint = mutedTint,
          modifier = Modifier.size(17.dp)
        )
      }
    }
  }
}

private fun formatClock(ms: Long): String {
  val sec = (ms.coerceAtLeast(0L) / 1000L).toInt()
  return String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60)
}

/**
 * The seekbar: the recitation in emerald with a small gap where each ayah card changes, the
 * closing du'a in gold and the App End Card in teal; played parts solid, the rest dimmed; a
 * thumb at the position. Tap to seek, drag to scrub (pauses while dragging, resumes after).
 */
@Composable
private fun StudioSeekBar(controller: ShareStudioController, modifier: Modifier = Modifier) {
  val palette = LocalShareStudioPalette.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val total = controller.timelineTotalMs.coerceAtLeast(1L)
  val rec = controller.timelineRecitationMs
  val dua = controller.timelineDuaMs
  val app = controller.timelineAppMs
  val position = controller.previewPositionMs.coerceIn(0L, total)
  // Ayah boundaries, only where cards actually change (one card per ayah).
  val boundaries = if (controller.previewVerseStepCount > 1) {
    (1 until controller.previewVerseStepCount).map { controller.ayahStartMs(it) }
  } else {
    emptyList()
  }
  val recColor = palette.accentSolid
  val duaColor = Color(0xFFD4A017)
  val appColor = Color(0xFF6FD3BE)
  val thumbColor = Color.White
  var dragging by remember { mutableStateOf(false) }
  val latestController by rememberUpdatedState(controller)

  fun msAt(x: Float, width: Float): Long {
    val f = (x / width).coerceIn(0f, 1f)
    return ((if (isRtl) 1f - f else f) * total).toLong()
  }

  Canvas(
    modifier = modifier
      .height(36.dp)
      .pointerInput(isRtl, total) {
        detectTapGestures { offset -> latestController.seekPreview(msAt(offset.x, size.width.toFloat())) }
      }
      .pointerInput(isRtl, total) {
        var resume = false
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            dragging = true
            resume = latestController.beginScrub()
            latestController.scrubTo(msAt(offset.x, size.width.toFloat()))
          },
          onDragEnd = {
            dragging = false
            latestController.endScrub(resume)
          },
          onDragCancel = {
            dragging = false
            latestController.endScrub(resume)
          },
          onHorizontalDrag = { change, _ ->
            change.consume()
            latestController.scrubTo(msAt(change.position.x, size.width.toFloat()))
          }
        )
      }
      .semantics {
        contentDescription = "${formatClock(position)} / ${formatClock(total)}"
      }
  ) {
    val w = size.width
    val trackH = (if (dragging) 6.dp else 4.dp).toPx()
    val y = size.height / 2f
    val gap = 2.dp.toPx()
    fun xAt(ms: Long): Float {
      val f = (ms.toFloat() / total).coerceIn(0f, 1f)
      return if (isRtl) w - f * w else f * w
    }
    // Sections in play order; ayah boundaries split the recitation.
    val cuts = (listOf(0L) + boundaries + listOf(rec)).distinct().sorted()
    val sections = buildList {
      for (n in 0 until cuts.size - 1) add(Triple(cuts[n], cuts[n + 1], recColor))
      if (dua > 0L) add(Triple(rec, rec + dua, duaColor))
      if (app > 0L) add(Triple(rec + dua, rec + dua + app, appColor))
    }
    sections.forEach { (start, end, color) ->
      val a = xAt(start)
      val b = xAt(end)
      val left = minOf(a, b) + gap / 2f
      val right = maxOf(a, b) - gap / 2f
      if (right <= left) return@forEach
      drawRoundRect(
        color = color.copy(alpha = 0.3f),
        topLeft = Offset(left, y - trackH / 2f),
        size = Size(right - left, trackH),
        cornerRadius = CornerRadius(trackH / 2f)
      )
      // Played part of this section.
      if (position > start) {
        val p = xAt(minOf(position, end))
        val pl = if (isRtl) maxOf(p, left) else left
        val pr = if (isRtl) right else minOf(p, right)
        if (pr > pl) {
          drawRoundRect(
            color = color,
            topLeft = Offset(pl, y - trackH / 2f),
            size = Size(pr - pl, trackH),
            cornerRadius = CornerRadius(trackH / 2f)
          )
        }
      }
    }
    val thumbR = (if (dragging) 8.dp else 6.dp).toPx()
    drawCircle(color = thumbColor, radius = thumbR, center = Offset(xAt(position), y))
  }
}

@Composable
private fun StudioCustomizationColumn(
  controller: ShareStudioController,
  modifier: Modifier = Modifier
) {
  val palette = LocalShareStudioPalette.current
  val context = controller.context
  val tabs = remember(controller.isVideoMode) { StudioCustomizationTab.tabs(controller.isVideoMode) }
  val effectiveTab = if (controller.selectedTab in tabs) {
    controller.selectedTab
  } else {
    StudioCustomizationTab.STYLE
  }

  Column(modifier = modifier) {
    // Tab band (Video: Style | Text | Audio | Ending; Image: Style | Text | Credit)
    Surface(color = palette.surface, modifier = Modifier.fillMaxWidth()) {
      StudioTabBand(
        options = tabs.map { it.displayName(context, controller.isVideoMode) },
        selectedIndex = tabs.indexOf(effectiveTab).coerceAtLeast(0),
        onSelect = { controller.selectTab(tabs[it]) },
        height = 42.dp,
        fontSize = 13.5.sp
      )
    }

    val styleScrollState = rememberScrollState()
    val textScrollState = rememberScrollState()
    val audioScrollState = rememberScrollState()
    val attributionScrollState = rememberScrollState()
    val activeScrollState = when (effectiveTab) {
      StudioCustomizationTab.STYLE -> styleScrollState
      StudioCustomizationTab.TEXT -> textScrollState
      StudioCustomizationTab.AUDIO_AND_RANGE -> audioScrollState
      StudioCustomizationTab.ATTRIBUTION -> attributionScrollState
    }

    LaunchedEffect(
      controller.isVideoMode,
      controller.activeData.startSura,
      controller.activeData.startAyah,
      controller.targetEndAyah,
      controller.showReciterSheet
    ) {
      controller.refreshReciterOptions()
    }

    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .verticalScroll(activeScrollState)
        .padding(vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      if (controller.isVideoMode && controller.isLoadingAudioPreview) {
        VideoProgressBanner(
          statusText = controller.previewAudioStatusText ?: stringResource(R.string.share_downloading_audio),
          percent = controller.previewAudioPercent,
          modifier = Modifier.padding(horizontal = 16.dp)
        )
      }
      if (controller.isVideoMode && controller.isLoadingRemoteVideo) {
        VideoProgressBanner(
          statusText = stringResource(R.string.share_downloading_bg_video),
          percent = controller.remoteVideoProgress,
          modifier = Modifier.padding(horizontal = 16.dp)
        )
      }

      when (effectiveTab) {
        StudioCustomizationTab.STYLE -> {
          StudioAspectAndBackgroundControls(
            isVideoMode = controller.isVideoMode,
            isKannada = controller.isKn,
            selectedAspectRatio = controller.selectedAspectRatio,
            onSelectAspectRatio = { controller.selectedAspectRatio = it },
            backgroundMode = controller.backgroundMode,
            onSelectBackgroundMode = { controller.selectBackgroundMode(it) },
            selectedTheme = controller.selectedTheme,
            onSelectTheme = { controller.selectedTheme = it },
            inlineVideoCatalogItems = controller.inlineVideoCatalogItems,
            inlinePhotoCatalogItems = controller.inlinePhotoCatalogItems,
            selectedRemoteVideoItem = controller.selectedRemoteVideoItem,
            selectedRemotePhotoItem = controller.selectedRemotePhotoItem,
            downloadedVideoIdSet = controller.downloadedVideoIdSet,
            downloadedPhotoIdSet = controller.downloadedPhotoIdSet,
            isLoadingRemoteVideo = controller.isLoadingRemoteVideo,
            isLoadingRemoteImage = controller.isLoadingRemoteImage,
            isLoadingCatalog = controller.isLoadingCatalog,
            repository = controller.repository,
            isLiveVideoBackground = controller.isLiveVideoBackground,
            activePhotoBitmap = controller.activePhotoBitmap,
            downloadedCloudPhoto = controller.downloadedCloudPhoto,
            photoScale = controller.photoScale,
            onPhotoScaleChange = { controller.photoScale = it },
            backgroundTint = controller.backgroundTint,
            onBackgroundTintChange = { controller.backgroundTint = it },
            onBrowseCloudSheet = { tab ->
              controller.cloudSheetTab = tab
              controller.showCloudSheet = true
            },
            onSelectCloudPhotoItem = { controller.selectCloudPhotoItem(it) },
            onSelectCloudVideoItem = { controller.selectCloudVideoItem(it) }
          )
        }

        StudioCustomizationTab.TEXT -> {
          StudioTextCard(
            colorTarget = controller.colorTarget,
            onSelectColorTarget = { controller.colorTarget = it },
            showArabic = controller.showArabic,
            onShowArabicChange = { controller.showArabic = it },
            showTranslation = controller.showTranslation,
            onShowTranslationChange = { controller.showTranslation = it },
            hasFootnotes = controller.activeData.footnotes.isNotEmpty(),
            showFootnotes = controller.showFootnotes,
            onShowFootnotesChange = { controller.showFootnotes = it },
            arabicSizeScale = controller.fontSizeScale,
            onArabicSizeChange = { controller.fontSizeScale = it },
            translationSizeScale = controller.translationSizeScale,
            onTranslationSizeChange = { controller.translationSizeScale = it },
            selectedArabicFont = controller.selectedArabicFont,
            onSelectArabicFont = { controller.selectedArabicFont = it },
            selectedTranslationFont = controller.selectedTranslationFont,
            onSelectTranslationFont = { controller.selectedTranslationFont = it },
            translationSample = controller.activeData.translationText.trim().split(Regex("\\s+")).take(3)
              .joinToString(" ").ifBlank { "Aa" },
            arabicColorScheme = controller.arabicColorScheme,
            onSelectArabicColorScheme = { controller.arabicColorScheme = it },
            translationColorScheme = controller.translationColorScheme,
            onSelectTranslationColorScheme = { controller.translationColorScheme = it },
            customArabicColorInt = controller.customArabicColorInt,
            customTranslationColorInt = controller.customTranslationColorInt,
            onOpenColorPicker = { controller.showColorPickerDialog = true }
          )
        }

        StudioCustomizationTab.AUDIO_AND_RANGE -> {
          StudioRangeShortcutCard(controller)
          StudioVideoOptionsSection(controller)
        }

        // Video "Ending", in playback order: closing du'a, then the App End Card with the badge.
        // Accompanying Text lives in the share options sheet above the buttons.
        StudioCustomizationTab.ATTRIBUTION -> {
          if (controller.isVideoMode) {
            StudioClosingDuaSection(controller)
          }
          StudioWatermarkMilestonesCard(controller)
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun StudioRangeShortcutCard(controller: ShareStudioController) {
  if (controller.surahAyahCount <= 0 || controller.activeData.startSura <= 0) return
  val palette = LocalShareStudioPalette.current
  val rangeText = if (controller.targetEndAyah > controller.activeData.startAyah) {
    "${controller.activeData.referenceText} (${controller.activeData.startSura}:${controller.activeData.startAyah}–${controller.targetEndAyah})"
  } else {
    "${controller.activeData.referenceText} (${controller.activeData.startSura}:${controller.activeData.startAyah})"
  }
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(enabled = !controller.isExporting && !controller.isUpdatingAyahRange) {
        controller.openAyahRangeSheet()
      }
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.share_range_row_title),
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
          color = palette.textPrimary
        )
        Text(
          text = rangeText,
          fontSize = 12.sp,
          color = palette.textMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.accentContent.copy(alpha = if (palette.isDark) 0.16f else 0.10f)
      ) {
        Text(
          text = stringResource(R.string.share_range_change),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.accentContent,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
      }
    }
  }
}

@Composable
private fun StudioWatermarkMilestonesCard(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val context = controller.context
  val snapshot = controller.milestoneSnapshot
  val nextTarget = snapshot.nextTargetPoints

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.share_watermark_section_title),
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary,
          modifier = Modifier.weight(1f)
        )
        if (snapshot.isFridayMultiplierActive) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.accentSolid.copy(alpha = if (palette.isDark) 0.25f else 0.14f),
            border = BorderStroke(1.dp, palette.accentContent.copy(alpha = 0.45f))
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = palette.accentContent,
                modifier = Modifier.size(11.dp)
              )
              Text(
                text = stringResource(R.string.share_watermark_friday_badge),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accentContent
              )
            }
          }
        }
      }

      Text(
        text = stringResource(R.string.share_watermark_section_subtitle),
        fontSize = 12.sp,
        color = palette.textMuted
      )

      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val statusText = if (nextTarget == null) {
          stringResource(R.string.share_watermark_all_unlocked)
        } else {
          stringResource(
            when {
              // Videos already have Minimal Credit (the end card carries the link); 45m removes the end card.
              !snapshot.isMinimalUnlocked && controller.isVideoMode -> R.string.share_watermark_progress_end_card
              !snapshot.isMinimalUnlocked -> R.string.share_watermark_progress_minimal
              else -> R.string.share_watermark_progress_no_badge
            },
            RecitationMilestoneTracker.formatDurationCompact(snapshot.milestonePoints),
            RecitationMilestoneTracker.formatDurationCompact(nextTarget)
          )
        }
        Text(
          text = statusText,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          color = palette.accentContent
        )
        LinearProgressIndicator(
          progress = { snapshot.progressFractionToNext },
          color = palette.accentSolid,
          trackColor = palette.surfaceElevated,
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
        )
      }

      if (controller.isVideoMode) {
        HorizontalDivider(color = palette.subtleBorder)
        StudioAppEndCardSection(controller)
        HorizontalDivider(color = palette.subtleBorder)
        Text(
          text = stringResource(R.string.share_watermark_badge_label),
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        AyahCardWatermarkMode.entries.forEach { mode ->
          val unlocked = controller.isWatermarkAvailable(mode)
          val selected = controller.effectiveWatermarkMode == mode
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = when {
              selected -> palette.accentSolid
              unlocked -> palette.surfaceElevated
              else -> palette.surfaceElevated.copy(alpha = 0.65f)
            },
            border = if (selected) null else BorderStroke(1.dp, palette.subtleBorder),
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .clickable { controller.selectWatermarkMode(mode) }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (!unlocked) {
                Icon(
                  imageVector = Icons.Default.Lock,
                  contentDescription = null,
                  tint = palette.textMuted,
                  modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
              }
              Text(
                text = mode.displayName(context),
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = when {
                  selected -> Color.White
                  unlocked -> palette.textPrimary
                  else -> palette.textMuted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }

      // Before its milestone, Minimal Credit on videos comes from the end card: say so.
      if (controller.minimalCreditViaEndCard && !snapshot.isMinimalUnlocked) {
        Text(
          text = stringResource(R.string.share_watermark_minimal_via_end_card),
          fontSize = 11.5.sp,
          color = palette.textMuted
        )
      }

      if (controller.effectiveWatermarkMode == AyahCardWatermarkMode.NONE) {
        Text(
          text = stringResource(R.string.share_watermark_clean_nudge),
          fontSize = 11.5.sp,
          color = palette.textMuted
        )
      }

      if (controller.hostDeps.useDebugBackgroundCatalog) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          PillChip(
            text = "+15m",
            selected = false,
            onClick = { RecitationMilestoneTracker.addDebugBonusPoints(context, 15 * 60) }
          )
          PillChip(
            text = "+1h",
            selected = false,
            onClick = { RecitationMilestoneTracker.addDebugBonusPoints(context, 60 * 60) }
          )
          PillChip(
            text = "Jumu'ah 2x",
            selected = snapshot.isDebugFridayForced,
            onClick = { RecitationMilestoneTracker.toggleDebugFridayForced(context) }
          )
          PillChip(
            text = stringResource(R.string.share_reset),
            selected = false,
            onClick = {
              RecitationMilestoneTracker.resetDebugProgress(context)
              controller.resetWatermarkToSessionDefault()
            }
          )
        }
      }
    }
  }
}

/** Video only, inside the watermark card: the app end card. On for every video until the first milestone, then removable. */
@Composable
private fun StudioAppEndCardSection(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val unlocked = controller.canRemoveAppEndCard
  val included = controller.effectiveAppEndCard
  val unlockLabel = RecitationMilestoneTracker.formatDurationCompact(RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS)

  run {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.share_end_card_title),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
          )
          Text(
            text = stringResource(R.string.share_end_card_subtitle),
            fontSize = 12.sp,
            color = palette.textMuted
          )
        }
        if (included) {
          Spacer(modifier = Modifier.width(8.dp))
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.accentContent.copy(alpha = if (palette.isDark) 0.16f else 0.10f)
          ) {
            Text(
              text = String.format(java.util.Locale.US, "%.1fs", AyahVideoExporter.APP_END_CARD_DURATION_MS / 1000.0),
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.accentContent,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
          }
        }
      }

      if (unlocked) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { controller.setAppEndCard(!included) },
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stringResource(R.string.share_end_card_show),
            fontSize = 13.sp,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f)
          )
          Switch(
            checked = included,
            onCheckedChange = { controller.setAppEndCard(it) },
            colors = SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = palette.primaryCta,
              uncheckedThumbColor = if (palette.isDark) palette.textMuted else Color.White,
              uncheckedTrackColor = palette.surfaceElevated,
              uncheckedBorderColor = palette.border
            )
          )
        }
      } else {
        // Not a switch that refuses: a plain status until the first milestone.
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = palette.textMuted,
            modifier = Modifier.size(13.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.share_end_card_included_locked, unlockLabel),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textSecondary
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioClosingDuaSection(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val context = controller.context
  val config = controller.milestoneSnapshot.closingDuaConfig
  val previewLines = remember(config, controller.isKn) {
    config.buildLines(context, controller.isKn)
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.share_dua_section_title),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
          )
          Text(
            text = stringResource(R.string.share_dua_section_subtitle),
            fontSize = 12.sp,
            color = palette.textMuted
          )
        }
        if (config.isEnabledAndValid && config.resolvedDurationMs > 0L) {
          Spacer(modifier = Modifier.width(8.dp))
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.accentContent.copy(alpha = if (palette.isDark) 0.16f else 0.10f)
          ) {
            val secStr = String.format(java.util.Locale.US, "%.1fs", config.resolvedDurationMs / 1000.0)
            Text(
              text = secStr,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.accentContent,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
          }
        }
      }

      SegmentedControlRow(
        options = ClosingDuaMode.entries.map { it.displayName(context) },
        selectedIndex = ClosingDuaMode.entries.indexOf(config.mode).coerceAtLeast(0),
        onSelect = { idx ->
          controller.updateClosingDuaMode(ClosingDuaMode.entries.getOrElse(idx) { ClosingDuaMode.OFF })
        }
      )

      AnimatedVisibility(visible = config.mode == ClosingDuaMode.PARENTS_AND_ALL) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          ClosingDuaPreset.entries.forEach { preset ->
            PillChip(
              text = preset.displayName(context),
              selected = config.preset == preset,
              onClick = { controller.updateClosingDuaPreset(preset) }
            )
          }
        }
      }

      AnimatedVisibility(visible = config.mode == ClosingDuaMode.CUSTOM_DECEASED) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            DeceasedDuaTemplate.entries.forEach { template ->
              PillChip(
                text = template.displayName(context),
                selected = config.deceasedTemplate == template,
                onClick = { controller.updateDeceasedDuaTemplate(template) }
              )
            }
          }

          OutlinedTextField(
            value = config.deceasedName,
            onValueChange = { controller.updateClosingDuaName(it) },
            singleLine = true,
            label = { Text(stringResource(R.string.share_dua_name_label)) },
            placeholder = { Text(stringResource(R.string.share_dua_name_hint)) },
            keyboardOptions = KeyboardOptions(
              capitalization = KeyboardCapitalization.Words,
              imeAction = ImeAction.Done
            ),
            supportingText = {
              val cleanLen = config.sanitizedName.length
              Text(
                text = if (config.isValid) {
                  "$cleanLen/${ClosingDuaConfig.MAX_NAME_LENGTH}"
                } else {
                  stringResource(R.string.share_dua_name_required)
                }
              )
            },
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = palette.accentContent,
              unfocusedBorderColor = palette.border,
              focusedLabelColor = palette.accentContent,
              unfocusedLabelColor = palette.textMuted,
              focusedTextColor = palette.textPrimary,
              unfocusedTextColor = palette.textPrimary
            ),
            modifier = Modifier.fillMaxWidth()
          )

          SegmentedControlRow(
            options = DeceasedGender.entries.map { it.displayName(context) },
            selectedIndex = DeceasedGender.entries.indexOf(config.gender).coerceAtLeast(0),
            onSelect = { idx ->
              controller.updateClosingDuaGender(
                DeceasedGender.entries.getOrElse(idx) { DeceasedGender.MALE }
              )
            }
          )
        }
      }

      if (previewLines != null) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, palette.subtleBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = previewLines.headerLabel,
              color = palette.textMuted,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth()
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
              Text(
                text = previewLines.composeArabicText,
                color = palette.accentContent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                style = TextStyle(textDirection = TextDirection.Rtl),
                modifier = Modifier.fillMaxWidth()
              )
            }
            if (previewLines.translationText.isNotBlank()) {
              Text(
                text = previewLines.translationText,
                color = palette.textSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudioVideoOptionsSection(controller: ShareStudioController) {
  if (!controller.isVideoMode) return
  val palette = LocalShareStudioPalette.current
  val context = controller.context

  if (controller.availableQaris.isNotEmpty()) {
    val activeOption = controller.reciterOptions.firstOrNull { it.id == controller.selectedQariId }
    val activeQariLabel = activeOption?.name
      ?: controller.selectedQariName
      ?: stringResource(R.string.share_reciter_select_title)
    val wordSyncSupported = activeOption?.supportsWordSync ?: controller.reciterSupportsWordHighlight
    val cachedOffline = activeOption?.isCachedForActiveRange ?: controller.isAudioCachedForSelectedQari

    Surface(
      shape = RoundedCornerShape(12.dp),
      color = palette.surface,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .clip(RoundedCornerShape(12.dp))
        .clickable { controller.openReciterSheet() }
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Text(
            text = stringResource(R.string.share_reciter_label),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = activeQariLabel,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Medium,
              color = palette.textMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            if (wordSyncSupported) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x26D97706),
                border = BorderStroke(0.75.dp, Color(0x66D97706))
              ) {
                Text(
                  text = stringResource(R.string.share_reciter_word_sync),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = Color(0xFFD97706),
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }
            if (cachedOffline) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.accentContent.copy(alpha = if (palette.isDark) 0.18f else 0.12f)
              ) {
                Text(
                  text = stringResource(R.string.share_reciter_cached),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.accentContent,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = palette.accentContent.copy(alpha = if (palette.isDark) 0.16f else 0.10f)
        ) {
          Text(
            text = stringResource(R.string.share_range_change),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.accentContent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
          )
        }
      }
    }
  }

  if (controller.hasMultiAyahSlides) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = palette.surface,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
    ) {
      ToggleRow(
        label = stringResource(R.string.share_sync_ayah_audio),
        subtitle = stringResource(R.string.share_sync_ayah_audio_subtitle),
        checked = controller.syncAyahWithAudio,
        onCheckedChange = { checked ->
          controller.userToggledSync = true
          controller.syncAyahWithAudio = checked
          if (!checked) controller.activePreviewSlideIndex = 0
        }
      )
    }
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    val supportsWords = controller.reciterSupportsWordHighlight
    ToggleRow(
      label = stringResource(R.string.share_highlight_word_audio),
      checked = controller.highlightWordWithAudio && supportsWords,
      enabled = supportsWords,
      subtitle = stringResource(
        if (supportsWords) R.string.share_highlight_word_subtitle else R.string.share_highlight_word_unavailable
      ),
      onCheckedChange = { checked ->
        controller.highlightWordWithAudio = checked
        if (!checked) controller.activePreviewHighlightRanges = emptyList()
      }
    )
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    ToggleRow(
      label = stringResource(R.string.share_split_long_ayahs),
      checked = controller.splitLongAyahs,
      subtitle = stringResource(R.string.share_split_long_ayahs_subtitle),
      onCheckedChange = { checked ->
        controller.splitLongAyahs = checked
        if (!checked) controller.activePreviewPartCard = null
      }
    )
  }
}

@Composable
internal fun StudioModalOverlays(controller: ShareStudioController) {
  if (controller.showShareOptionsSheet) {
    StudioShareOptionsSheet(controller)
  }

  if (controller.showCloudSheet) {
    StudioCloudBackgroundsSheet(
      isVideoMode = controller.isVideoMode,
      isKannada = controller.isKn,
      repository = controller.repository,
      cloudSheetTab = controller.cloudSheetTab,
      onCloudSheetTabChange = { controller.cloudSheetTab = it },
      videoResolutionFilter = controller.videoResolutionFilter,
      onVideoResolutionFilterChange = { controller.videoResolutionFilter = it },
      videoCatalogItems = controller.videoCatalogItems,
      photoCatalogItems = controller.photoCatalogItems,
      isCatalogEmpty = controller.catalogItems.isEmpty(),
      isLoadingCatalog = controller.isLoadingCatalog,
      backgroundMode = controller.backgroundMode,
      selectedRemoteVideoItem = controller.selectedRemoteVideoItem,
      selectedRemotePhotoItem = controller.selectedRemotePhotoItem,
      downloadedVideoIdSet = controller.downloadedVideoIdSet,
      downloadedPhotoIdSet = controller.downloadedPhotoIdSet,
      onSelectVideo = { controller.selectCloudVideoItem(it) },
      onSelectPhoto = { controller.selectCloudPhotoItem(it) },
      onDismiss = { controller.showCloudSheet = false }
    )
  }

  if (controller.showReciterSheet && controller.isVideoMode && controller.availableQaris.isNotEmpty()) {
    val fallbackOptions = remember(controller.availableQaris, controller.selectedQariId, controller.isAudioCachedForSelectedQari) {
      controller.availableQaris.map { (id, name) ->
        StudioReciterOption(
          id = id,
          name = name,
          isGapless = true,
          supportsWordSync = controller.hostDeps.supportsWordHighlight(id),
          isCachedForActiveRange = id == controller.selectedQariId && controller.isAudioCachedForSelectedQari
        )
      }.sortedWith(compareByDescending<StudioReciterOption> { it.supportsWordSync }.thenByDescending { it.isCachedForActiveRange })
    }
    StudioReciterPickerModalSheet(
      options = controller.reciterOptions.ifEmpty { fallbackOptions },
      selectedQariId = controller.selectedQariId,
      onSelectQari = { option ->
        controller.onQariSelected(option.id, option.name)
        controller.showReciterSheet = false
      },
      onDismiss = { controller.showReciterSheet = false }
    )
  }

  if (controller.showColorPickerDialog) {
    val initialColor = if (controller.colorTarget == AyahCardTextColorTarget.ARABIC) {
      controller.customArabicColorInt
    } else {
      controller.customTranslationColorInt
    }
    CustomColorPickerDialog(
      title = stringResource(R.string.share_custom_color),
      initialColorInt = initialColor,
      onDismiss = { controller.showColorPickerDialog = false },
      onConfirm = { chosenInt ->
        if (controller.colorTarget == AyahCardTextColorTarget.ARABIC) {
          controller.customArabicColorInt = chosenInt
          controller.arabicColorScheme = AyahCardTextColorScheme.CUSTOM
        } else {
          controller.customTranslationColorInt = chosenInt
          controller.translationColorScheme = AyahCardTextColorScheme.CUSTOM
        }
        controller.showColorPickerDialog = false
      }
    )
  }

  if (controller.showEndCardOffDialog) {
    EndCardOffDialog(
      onKeep = { controller.showEndCardOffDialog = false },
      onTurnOff = { controller.confirmAppEndCardOff() }
    )
  }

  if (controller.showNoBadgeSadaqahDialog) {
    NoBadgeSadaqahJariyahDialog(
      isVideoMode = controller.isVideoMode,
      onKeepMinimal = { controller.applyWatermarkSelection(AyahCardWatermarkMode.MINIMAL_TEXT) },
      onKeepFull = { controller.applyWatermarkSelection(AyahCardWatermarkMode.FULL_BADGE) },
      onHideAnyway = { controller.applyWatermarkSelection(AyahCardWatermarkMode.NONE) },
      onDismiss = { controller.showNoBadgeSadaqahDialog = false }
    )
  }

  if (controller.showAyahRangeSheet && controller.surahAyahCount > 0 && controller.activeData.startSura > 0) {
    AyahRangeEditorModalSheet(
      sura = controller.activeData.startSura,
      surahAyahCount = controller.surahAyahCount,
      startAyah = controller.draftRangeStart,
      endAyah = controller.draftRangeEnd,
      isApplying = controller.isUpdatingAyahRange,
      onStartChange = { nextStart ->
        val (s, e) = AyahRangeSelectionLogic.updateOnStartChanged(
          nextStart,
          controller.draftRangeEnd,
          controller.surahAyahCount
        )
        controller.draftRangeStart = s
        controller.draftRangeEnd = e
      },
      onEndChange = { nextEnd ->
        val (s, e) = AyahRangeSelectionLogic.updateOnEndChanged(
          controller.draftRangeStart,
          nextEnd,
          controller.surahAyahCount
        )
        controller.draftRangeStart = s
        controller.draftRangeEnd = e
      },
      onPresetEndOffset = { offset ->
        val (s, e) = AyahRangeSelectionLogic.applyPresetCount(
          controller.draftRangeStart,
          offset + 1,
          controller.surahAyahCount
        )
        controller.draftRangeStart = s
        controller.draftRangeEnd = e
      },
      onDismiss = {
        if (!controller.isUpdatingAyahRange) {
          controller.showAyahRangeSheet = false
        }
      },
      onApply = { controller.applyDraftAyahRange(controller.draftRangeStart, controller.draftRangeEnd) }
    )
  }

  if (controller.isFullScreenPreview) {
    FullScreenStudioPreviewOverlay(
      bitmap = controller.previewBitmap,
      slideKey = controller.renderedPreviewSlideKey,
      activeVideoFile = controller.downloadedCloudVideoFile,
      isLiveVideoBackground = controller.isLiveVideoBackground,
      photoScale = controller.photoScale,
      aspectRatio = controller.selectedAspectRatio,
      referenceText = controller.displayedCardData.referenceText,
      isVideoMode = controller.isVideoMode,
      isPlayingAudioPreview = controller.isPlayingAudioPreview,
      isLoadingAudioPreview = controller.isLoadingAudioPreview,
      previewQariName = controller.previewQariName,
      isAudioCachedForSelectedQari = controller.isAudioCachedForSelectedQari,
      isPreviewMuted = controller.isPreviewMuted,
      isPaused = !controller.isLifecycleResumed || controller.isExporting,
      onSwipeStep = if (controller.isVideoMode) { step -> controller.stepPreview(step) } else null,
      onToggleAudioPreview = { controller.toggleAudioPreview() },
      onToggleMute = { controller.togglePreviewMute() },
      onDismiss = { controller.isFullScreenPreview = false }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioReciterPickerModalSheet(
  options: List<StudioReciterOption>,
  selectedQariId: Int,
  onSelectQari: (StudioReciterOption) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var query by remember { mutableStateOf("") }
  val filtered = remember(options, query) {
    val q = query.trim()
    if (q.isEmpty()) options else options.filter { it.name.contains(q, ignoreCase = true) }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
    contentColor = palette.textPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        text = stringResource(R.string.share_reciter_select_title),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )

      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        leadingIcon = {
          Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = palette.textMuted
          )
        },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.share_close),
                tint = palette.textMuted
              )
            }
          }
        },
        placeholder = { Text(stringResource(R.string.share_reciter_search_hint)) },
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = palette.accentContent,
          unfocusedBorderColor = palette.border,
          focusedTextColor = palette.textPrimary,
          unfocusedTextColor = palette.textPrimary
        ),
        modifier = Modifier.fillMaxWidth()
      )

      if (filtered.isEmpty()) {
        Text(
          text = stringResource(R.string.share_reciter_no_results),
          fontSize = 13.sp,
          color = palette.textMuted,
          modifier = Modifier.padding(vertical = 20.dp)
        )
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          lazyColumnItems(filtered, key = { it.id }) { option ->
            val selected = option.id == selectedQariId
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) {
                palette.accentContent.copy(alpha = if (palette.isDark) 0.18f else 0.09f)
              } else {
                palette.surfaceElevated
              },
              border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) palette.accentContent else palette.subtleBorder
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelectQari(option) }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Text(
                      text = option.name,
                      fontSize = 14.sp,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                      color = palette.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                    if (option.supportsWordSync) {
                      Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x26D97706),
                        border = BorderStroke(0.75.dp, Color(0x66D97706))
                      ) {
                        Text(
                          text = stringResource(R.string.share_reciter_word_sync),
                          fontSize = 10.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = Color(0xFFD97706),
                          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                      }
                    }
                    if (option.isCachedForActiveRange) {
                      Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.accentContent.copy(alpha = if (palette.isDark) 0.2f else 0.12f)
                      ) {
                        Text(
                          text = stringResource(R.string.share_reciter_cached),
                          fontSize = 10.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = palette.accentContent,
                          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                      }
                    }
                  }
                  Text(
                    text = stringResource(
                      if (option.isGapless) R.string.share_reciter_gapless else R.string.share_reciter_ayah_by_ayah
                    ),
                    fontSize = 11.5.sp,
                    color = palette.textMuted
                  )
                }
                if (selected) {
                  Spacer(modifier = Modifier.width(8.dp))
                  Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = palette.accentContent,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
internal fun VideoProgressBanner(
  statusText: String,
  percent: Int?,
  onBackground: (() -> Unit)? = null,
  onCancel: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val palette = LocalShareStudioPalette.current
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = palette.surfaceElevated,
    border = BorderStroke(1.dp, palette.divider),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = statusText,
          fontSize = 13.sp,
          fontWeight = FontWeight.Medium,
          color = palette.accentContent,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        if (percent != null) {
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "$percent%",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = palette.accentContent
          )
        }
        if (onBackground != null) {
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.share_btn_run_background),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onBackground)
              .padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }
        if (onCancel != null) {
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.share_cancel),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFE53935),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onCancel)
              .padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }
      }
      if (percent != null) {
        LinearProgressIndicator(
          progress = { percent / 100f },
          color = palette.primaryCta,
          trackColor = palette.divider,
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
        )
      } else {
        LinearProgressIndicator(
          color = palette.primaryCta,
          trackColor = palette.divider,
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
        )
      }
      if (onBackground != null) {
        Text(
          text = stringResource(R.string.share_export_bg_hint),
          fontSize = 11.sp,
          lineHeight = 14.sp,
          color = palette.textSecondary
        )
      }
    }
  }
}

@Composable
internal fun StudioLiveCardCanvas(
  bitmap: Bitmap,
  slideKey: Any = 0,
  activeVideoFile: File?,
  isLiveVideoBackground: Boolean,
  photoScale: Float,
  isPaused: Boolean = false,
  modifier: Modifier = Modifier
) {
  val cachedImages = remember { mutableStateMapOf<Any, ImageBitmap>() }
  val previewImageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
  cachedImages[slideKey] = previewImageBitmap
  if (cachedImages.size > 4) {
    cachedImages.keys
      .filter { it != slideKey }
      .dropLast(1)
      .forEach { cachedImages.remove(it) }
  }
  Box(modifier = modifier.clipToBounds()) {
    if (isLiveVideoBackground && activeVideoFile != null) {
      LoopingBackgroundVideoView(
        videoFile = activeVideoFile,
        zoom = photoScale,
        isPaused = isPaused,
        modifier = Modifier
          .fillMaxSize()
          .clipToBounds()
      )
    }
    AnimatedContent(
      targetState = slideKey,
      transitionSpec = {
        fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) togetherWith
          fadeOut(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
      },
      label = "studio_slide_crossfade",
      modifier = Modifier.fillMaxSize()
    ) { activeKey ->
      val img = cachedImages[activeKey] ?: previewImageBitmap
      Image(
        bitmap = img,
        contentDescription = stringResource(R.string.share_card_preview_desc),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.High,
        modifier = Modifier.fillMaxSize()
      )
    }
  }
}

@Composable
internal fun FullScreenStudioPreviewOverlay(
  bitmap: Bitmap?,
  slideKey: Any = 0,
  activeVideoFile: File?,
  isLiveVideoBackground: Boolean,
  photoScale: Float,
  aspectRatio: AyahCardAspectRatio,
  referenceText: String,
  isVideoMode: Boolean,
  isPlayingAudioPreview: Boolean,
  isLoadingAudioPreview: Boolean,
  previewQariName: String?,
  isAudioCachedForSelectedQari: Boolean,
  isPreviewMuted: Boolean,
  isPaused: Boolean = false,
  onSwipeStep: ((Int) -> Unit)? = null,
  onToggleAudioPreview: () -> Unit,
  onToggleMute: () -> Unit,
  onDismiss: () -> Unit
) {
  BackHandler(onBack = onDismiss)

  val context = LocalContext.current
  val hostView = LocalView.current
  val palette = LocalShareStudioPalette.current
  var showControls by remember { mutableStateOf(true) }

  DisposableEffect(hostView, palette.isDark) {
    val window = (context as? Activity)?.window
    val controller = window?.let { WindowCompat.getInsetsController(it, hostView) }
    controller?.apply {
      isAppearanceLightStatusBars = false
      isAppearanceLightNavigationBars = false
    }
    onDispose {
      val useDarkIcons = !palette.isDark
      controller?.apply {
        isAppearanceLightStatusBars = useDarkIcons
        isAppearanceLightNavigationBars = useDarkIcons
      }
    }
  }

  val controlAlpha by animateFloatAsState(
    targetValue = if (showControls) 1f else 0f,
    animationSpec = tween(durationMillis = 160),
    label = "fullscreen_controls_alpha"
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF070A09))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = { showControls = !showControls }
      )
      .then(if (onSwipeStep != null) Modifier.previewStepSwipe(onSwipeStep) else Modifier)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .alpha(controlAlpha)
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.Black.copy(alpha = 0.58f),
          border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.2f))
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (referenceText.isNotBlank()) {
              Text(
                text = referenceText,
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            Text(
              text = aspectRatio.displayName(context),
              color = Color(0xFFEBD08A),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }

        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.58f),
          border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f)),
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(enabled = showControls, onClick = onDismiss)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.FullscreenExit,
              contentDescription = stringResource(R.string.share_preview_exit_fullscreen),
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }

      BoxWithConstraints(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
      ) {
        val targetRatio = 1f / aspectRatio.heightRatio
        val fittedWidth = (maxHeight * targetRatio).coerceAtMost(maxWidth)
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
          StudioLiveCardCanvas(
            bitmap = bmp,
            slideKey = slideKey,
            activeVideoFile = activeVideoFile,
            isLiveVideoBackground = isLiveVideoBackground,
            photoScale = photoScale,
            isPaused = isPaused,
            modifier = Modifier
              .width(fittedWidth)
              .aspectRatio(targetRatio)
          )
        } else {
          CircularProgressIndicator(color = Color(0xFF80CBC4))
        }
      }

      if (isVideoMode) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .alpha(controlAlpha)
            .padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isPlayingAudioPreview) Color(0xFF0E5A47) else Color.Black.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier.clickable(enabled = showControls, onClick = onToggleAudioPreview)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (isLoadingAudioPreview) {
                CircularProgressIndicator(
                  color = Color.White,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(14.dp)
                )
              } else {
                Icon(
                  imageVector = if (isPlayingAudioPreview) Icons.Default.Stop else Icons.Default.PlayArrow,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(16.dp)
                )
              }
              Text(
                text = resolveAudioPreviewPillLabel(
                  context = context,
                  isLoading = isLoadingAudioPreview,
                  isPlaying = isPlayingAudioPreview,
                  previewQariName = previewQariName,
                  isAudioCachedForSelectedQari = isAudioCachedForSelectedQari
                ),
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          Spacer(modifier = Modifier.width(10.dp))

          Surface(
            shape = CircleShape,
            color = if (isPreviewMuted) Color(0xCCB45309) else Color.Black.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
              .size(38.dp)
              .clip(CircleShape)
              .clickable(enabled = showControls, onClick = onToggleMute)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isPreviewMuted) {
                  Icons.AutoMirrored.Filled.VolumeOff
                } else {
                  Icons.AutoMirrored.Filled.VolumeUp
                },
                contentDescription = stringResource(
                  if (isPreviewMuted) R.string.share_unmute_preview_desc else R.string.share_mute_preview_desc
                ),
                tint = Color.White,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }
    }
  }
}

internal fun resolveAudioPreviewPillLabel(
  context: Context,
  isLoading: Boolean,
  isPlaying: Boolean,
  previewQariName: String?,
  isAudioCachedForSelectedQari: Boolean
): String {
  return when {
    isLoading -> context.getString(R.string.share_downloading)
    isPlaying -> {
      previewQariName?.let { context.getString(R.string.share_stop_action_qari, it) }
        ?: context.getString(R.string.share_stop_preview)
    }
    else -> {
      val qName = previewQariName
      when {
        qName != null && isAudioCachedForSelectedQari ->
          context.getString(R.string.share_preview_action_qari, qName)
        qName != null ->
          context.getString(R.string.share_load_action_qari, qName)
        else -> context.getString(R.string.share_preview_recitation)
      }
    }
  }
}
