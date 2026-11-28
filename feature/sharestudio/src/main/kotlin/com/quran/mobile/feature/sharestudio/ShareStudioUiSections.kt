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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
  fontSizeScale: Float,
  onFontSizeScaleChange: (Float) -> Unit,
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
          modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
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
  SegmentedControlRow(
    options = bgModeOptions,
    selectedIndex = backgroundMode.coerceIn(0, bgModeOptions.lastIndex),
    onSelect = onSelectBackgroundMode,
    modifier = Modifier.padding(horizontal = 16.dp)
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

  // 3. Text Size Stepper (20% to 200%)
  StepperCard(
    label = stringResource(R.string.share_text_size),
    valueText = "${(fontSizeScale * 100).roundToInt()}%",
    canDecrease = fontSizeScale > 0.25f,
    canIncrease = fontSizeScale < 1.95f,
    onDecrease = { onFontSizeScaleChange((fontSizeScale - 0.1f).coerceAtLeast(0.2f)) },
    onIncrease = { onFontSizeScaleChange((fontSizeScale + 0.1f).coerceAtMost(2.0f)) },
    modifier = Modifier.padding(horizontal = 16.dp)
  )
}

@Composable
internal fun StudioFontColorAndContentControls(
  colorTarget: AyahCardTextColorTarget,
  onSelectColorTarget: (AyahCardTextColorTarget) -> Unit,
  selectedArabicFont: AyahCardArabicFont,
  onSelectArabicFont: (AyahCardArabicFont) -> Unit,
  selectedTranslationFont: AyahCardTranslationFont,
  onSelectTranslationFont: (AyahCardTranslationFont) -> Unit,
  arabicColorScheme: AyahCardTextColorScheme,
  onSelectArabicColorScheme: (AyahCardTextColorScheme) -> Unit,
  translationColorScheme: AyahCardTextColorScheme,
  onSelectTranslationColorScheme: (AyahCardTextColorScheme) -> Unit,
  activeColorScheme: AyahCardTextColorScheme,
  customArabicColorInt: Int,
  customTranslationColorInt: Int,
  onOpenColorPicker: () -> Unit,
  showArabic: Boolean,
  onShowArabicChange: (Boolean) -> Unit,
  showTranslation: Boolean,
  onShowTranslationChange: (Boolean) -> Unit,
  hasFootnotes: Boolean,
  showFootnotes: Boolean,
  onShowFootnotesChange: (Boolean) -> Unit,
  captionMode: AyahShareCaptionMode,
  onSelectCaptionMode: (AyahShareCaptionMode) -> Unit
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current

  // 4. Font Style Selector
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
          text = stringResource(R.string.share_font_style),
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
          color = palette.textPrimary
        )
        Text(
          text = if (colorTarget == AyahCardTextColorTarget.ARABIC) {
            selectedArabicFont.displayName(context)
          } else {
            selectedTranslationFont.displayName(context)
          },
          fontSize = 12.sp,
          color = palette.textMuted
        )
      }

      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (colorTarget == AyahCardTextColorTarget.ARABIC) {
          AyahCardArabicFont.entries.forEach { fontOption ->
            PillChip(
              text = fontOption.displayName(context),
              selected = selectedArabicFont == fontOption,
              onClick = { onSelectArabicFont(fontOption) }
            )
          }
        } else {
          AyahCardTranslationFont.entries.forEach { fontOption ->
            PillChip(
              text = fontOption.displayName(context),
              selected = selectedTranslationFont == fontOption,
              onClick = { onSelectTranslationFont(fontOption) }
            )
          }
        }
      }
    }
  }

  // 5. Text Color Selector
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
          text = stringResource(R.string.share_text_color),
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
          color = palette.textPrimary
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (arabicColorScheme != AyahCardTextColorScheme.THEME_DEFAULT ||
            translationColorScheme != AyahCardTextColorScheme.THEME_DEFAULT
          ) {
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(palette.accentContent.copy(alpha = if (palette.isDark) 0.18f else 0.12f))
                .clickable {
                  onSelectArabicColorScheme(AyahCardTextColorScheme.THEME_DEFAULT)
                  onSelectTranslationColorScheme(AyahCardTextColorScheme.THEME_DEFAULT)
                }
                .padding(horizontal = 8.dp, vertical = 3.dp),
              horizontalArrangement = Arrangement.spacedBy(3.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.share_reset),
                tint = palette.accentContent,
                modifier = Modifier.size(12.dp)
              )
              Text(
                text = stringResource(R.string.share_reset),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accentContent
              )
            }
          }
          Text(
            text = activeColorScheme.displayName(context),
            fontSize = 12.sp,
            color = palette.textMuted
          )
        }
      }

      SegmentedControlRow(
        options = AyahCardTextColorTarget.entries.map { it.displayName(context) },
        selectedIndex = if (colorTarget == AyahCardTextColorTarget.ARABIC) 0 else 1,
        onSelect = { idx ->
          onSelectColorTarget(
            if (idx == 0) AyahCardTextColorTarget.ARABIC else AyahCardTextColorTarget.TRANSLATION
          )
        }
      )

      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        AyahCardTextColorScheme.presets.forEach { scheme ->
          val isSelected = activeColorScheme == scheme
          val previewColor = scheme.colorInt?.let { Color(it) } ?: Color(0xFF8C94A6)
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(previewColor)
              .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) palette.accentContent else palette.border,
                shape = CircleShape
              )
              .clickable {
                if (colorTarget == AyahCardTextColorTarget.ARABIC) {
                  onSelectArabicColorScheme(scheme)
                } else {
                  onSelectTranslationColorScheme(scheme)
                }
              },
            contentAlignment = Alignment.Center
          ) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = if (scheme == AyahCardTextColorScheme.PURE_WHITE || scheme == AyahCardTextColorScheme.CLASSIC_GOLD) Color.Black else Color.White,
                modifier = Modifier.size(14.dp)
              )
            }
          }
        }

        val isCustomSelected = activeColorScheme == AyahCardTextColorScheme.CUSTOM
        val customPreview = Color(
          if (colorTarget == AyahCardTextColorTarget.ARABIC) customArabicColorInt else customTranslationColorInt
        )
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(customPreview)
            .border(
              width = if (isCustomSelected) 2.5.dp else 1.dp,
              color = if (isCustomSelected) palette.accentContent else palette.border,
              shape = CircleShape
            )
            .clickable(onClick = onOpenColorPicker),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Palette,
            contentDescription = stringResource(R.string.share_custom_color),
            tint = if (customPreview.luminance() < 0.4f) Color.White else Color(0xFF212529),
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }

  // 6. Content Toggles
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    Column {
      ToggleRow(
        label = stringResource(R.string.share_show_arabic),
        checked = showArabic,
        onCheckedChange = onShowArabicChange
      )
      HorizontalDivider(color = palette.divider, modifier = Modifier.padding(start = 16.dp))
      ToggleRow(
        label = stringResource(R.string.share_show_translation),
        checked = showTranslation,
        onCheckedChange = onShowTranslationChange
      )
      if (hasFootnotes) {
        HorizontalDivider(color = palette.divider, modifier = Modifier.padding(start = 16.dp))
        ToggleRow(
          label = stringResource(R.string.share_include_footnotes),
          checked = showFootnotes,
          onCheckedChange = onShowFootnotesChange
        )
      }
    }
  }

  // 7. Accompanying Text Mode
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
        SegmentedControlRow(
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
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
          ) {
            Text(
              text = label,
              fontSize = 13.sp,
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
    controller.selectedQariId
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
          if (!controller.userUnmutedInSession && !SharePreviewPlaybackPolicy.isSharePreviewMuted(context)) {
            controller.isPreviewMuted = SharePreviewPlaybackPolicy.shouldStartPreviewMuted(context, false)
          }
        }
        Lifecycle.Event.ON_PAUSE -> {
          controller.isLifecycleResumed = false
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

@Composable
internal fun StudioScaffoldBody(
  controller: ShareStudioController,
  modifier: Modifier = Modifier
) {
  val palette = LocalShareStudioPalette.current
  BoxWithConstraints(modifier = modifier) {
    val previewHeight = if (controller.isVideoMode) {
      (maxHeight * 0.44f).coerceIn(196.dp, 304.dp)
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
          ) {
            StudioLiveCardCanvas(
              bitmap = bmp,
              slideKey = controller.renderedPreviewSlideKey,
              activeVideoFile = controller.downloadedCloudVideoFile,
              isLiveVideoBackground = controller.isLiveVideoBackground && !controller.isFullScreenPreview,
              photoScale = controller.photoScale,
              modifier = Modifier.fillMaxSize()
            )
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
        StudioAudioPreviewControlsRow(controller)
      }
    }
  }
}

@Composable
private fun StudioAudioPreviewControlsRow(controller: ShareStudioController) {
  val palette = LocalShareStudioPalette.current
  val context = controller.context
  val isPlaying = controller.isPlayingAudioPreview
  val isLoading = controller.isLoadingAudioPreview
  val isMuted = controller.isPreviewMuted
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Surface(
      color = if (isPlaying) palette.accentSolid else palette.surface,
      border = if (isPlaying) null else BorderStroke(1.dp, palette.previewPillBorder),
      shape = RoundedCornerShape(999.dp),
      modifier = Modifier
        .weight(1f, fill = false)
        .clickable { controller.toggleAudioPreview() }
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            color = if (isPlaying) Color.White else palette.accentContent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(14.dp)
          )
        } else {
          Icon(
            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
            contentDescription = null,
            tint = if (isPlaying) Color.White else palette.accentContent,
            modifier = Modifier.size(16.dp)
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = resolveAudioPreviewPillLabel(
            context = context,
            isLoading = isLoading,
            isPlaying = isPlaying,
            previewQariName = controller.previewQariName,
            isAudioCachedForSelectedQari = controller.isAudioCachedForSelectedQari
          ),
          color = if (isPlaying) Color.White else palette.textPrimary,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    val mutedBg = if (isMuted) Color(0x2EB45309) else palette.surface
    val mutedBorder = if (isMuted) Color(0x99D97706) else palette.previewPillBorder
    val mutedTint = if (isMuted) Color(0xFFB45309) else palette.accentContent
    Surface(
      color = mutedBg,
      border = BorderStroke(1.dp, mutedBorder),
      shape = RoundedCornerShape(999.dp),
      modifier = Modifier.clickable { controller.togglePreviewMute() }
    ) {
      Row(
        modifier = Modifier.padding(
          horizontal = if (isMuted) 12.dp else 11.dp,
          vertical = 7.dp
        ),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = if (isMuted) {
            Icons.AutoMirrored.Filled.VolumeOff
          } else {
            Icons.AutoMirrored.Filled.VolumeUp
          },
          contentDescription = stringResource(
            if (isMuted) R.string.share_unmute_preview_desc else R.string.share_mute_preview_desc
          ),
          tint = mutedTint,
          modifier = Modifier.size(15.dp)
        )
        if (isMuted) {
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = stringResource(R.string.share_muted_pill),
            color = mutedTint,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
          )
        }
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    Surface(
      color = palette.surface,
      border = BorderStroke(1.dp, palette.previewPillBorder),
      shape = RoundedCornerShape(999.dp)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Default.Videocam,
          contentDescription = null,
          tint = palette.accentContent,
          modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = if (controller.syncAyahWithAudio && controller.hasMultiAyahSlides) {
            "${controller.activePreviewSlideIndex + 1}/${controller.activeData.ayahSlides.size}"
          } else {
            "MP4"
          },
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }
  }
}

@Composable
private fun StudioCustomizationColumn(
  controller: ShareStudioController,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .verticalScroll(rememberScrollState())
      .padding(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    StudioVideoOptionsSection(controller)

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
      fontSizeScale = controller.fontSizeScale,
      onFontSizeScaleChange = { controller.fontSizeScale = it },
      onBrowseCloudSheet = { tab ->
        controller.cloudSheetTab = tab
        controller.showCloudSheet = true
      },
      onSelectCloudPhotoItem = { controller.selectCloudPhotoItem(it) },
      onSelectCloudVideoItem = { controller.selectCloudVideoItem(it) }
    )

    StudioFontColorAndContentControls(
      colorTarget = controller.colorTarget,
      onSelectColorTarget = { controller.colorTarget = it },
      selectedArabicFont = controller.selectedArabicFont,
      onSelectArabicFont = { controller.selectedArabicFont = it },
      selectedTranslationFont = controller.selectedTranslationFont,
      onSelectTranslationFont = { controller.selectedTranslationFont = it },
      arabicColorScheme = controller.arabicColorScheme,
      onSelectArabicColorScheme = { controller.arabicColorScheme = it },
      translationColorScheme = controller.translationColorScheme,
      onSelectTranslationColorScheme = { controller.translationColorScheme = it },
      activeColorScheme = controller.activeColorScheme,
      customArabicColorInt = controller.customArabicColorInt,
      customTranslationColorInt = controller.customTranslationColorInt,
      onOpenColorPicker = { controller.showColorPickerDialog = true },
      showArabic = controller.showArabic,
      onShowArabicChange = { controller.showArabic = it },
      showTranslation = controller.showTranslation,
      onShowTranslationChange = { controller.showTranslation = it },
      hasFootnotes = controller.activeData.footnotes.isNotEmpty(),
      showFootnotes = controller.showFootnotes,
      onShowFootnotesChange = { controller.showFootnotes = it },
      captionMode = controller.captionMode,
      onSelectCaptionMode = { controller.captionMode = it }
    )

    Spacer(modifier = Modifier.height(12.dp))
  }
}

@Composable
private fun StudioVideoOptionsSection(controller: ShareStudioController) {
  if (!controller.isVideoMode) return
  val palette = LocalShareStudioPalette.current
  val context = controller.context

  if (controller.isLoadingAudioPreview) {
    VideoProgressBanner(
      statusText = controller.previewAudioStatusText ?: stringResource(R.string.share_downloading_audio),
      percent = controller.previewAudioPercent,
      modifier = Modifier.padding(horizontal = 16.dp)
    )
  }

  if (controller.isLoadingRemoteVideo) {
    VideoProgressBanner(
      statusText = stringResource(R.string.share_downloading_bg_video),
      percent = controller.remoteVideoProgress,
      modifier = Modifier.padding(horizontal = 16.dp)
    )
  }

  if (controller.availableQaris.isNotEmpty()) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = stringResource(R.string.share_reciter_label),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textSecondary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        controller.availableQaris.forEach { (qId, qName) ->
          val selected = controller.selectedQariId == qId
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (selected) palette.accentSolid else palette.surface,
            border = if (selected) null else BorderStroke(1.dp, palette.subtleBorder),
            modifier = Modifier.clickable { controller.onQariSelected(qId, qName) }
          ) {
            Text(
              text = qName,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = if (selected) Color.White else palette.textPrimary,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
          }
        }
      }
    }
  }

  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = pickLocalizedLabel(context, "Video Quality", "ವೀಡಿಯೊ ಗುಣಮಟ್ಟ", "جودة الفيديو"),
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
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
      subtitle = if (supportsWords) null else stringResource(R.string.share_highlight_word_unavailable),
      onCheckedChange = { checked ->
        controller.highlightWordWithAudio = checked
        if (!checked) controller.activePreviewHighlightRanges = emptyList()
      }
    )
  }
}

@Composable
internal fun StudioModalOverlays(controller: ShareStudioController) {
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
      onToggleAudioPreview = { controller.toggleAudioPreview() },
      onToggleMute = { controller.togglePreviewMute() },
      onDismiss = { controller.isFullScreenPreview = false }
    )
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
  Box(modifier = modifier) {
    if (isLiveVideoBackground && activeVideoFile != null) {
      LoopingBackgroundVideoView(
        videoFile = activeVideoFile,
        zoom = photoScale,
        modifier = Modifier.fillMaxSize()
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

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF070A09))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = { showControls = !showControls }
      )
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize(),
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
          modifier = Modifier
            .width(fittedWidth)
            .aspectRatio(targetRatio)
        )
      } else {
        CircularProgressIndicator(color = Color(0xFF80CBC4))
      }
    }

    AnimatedVisibility(
      visible = showControls,
      enter = fadeIn(animationSpec = tween(160)),
      exit = fadeOut(animationSpec = tween(160)),
      modifier = Modifier.fillMaxSize()
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
              .clickable(onClick = onDismiss)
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

        if (isVideoMode) {
          Row(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (isPlayingAudioPreview) Color(0xFF0E5A47) else Color.Black.copy(alpha = 0.65f),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
              modifier = Modifier.clickable(onClick = onToggleAudioPreview)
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

            Surface(
              shape = CircleShape,
              color = if (isPreviewMuted) Color(0xCCB45309) else Color.Black.copy(alpha = 0.65f),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
              modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleMute)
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
