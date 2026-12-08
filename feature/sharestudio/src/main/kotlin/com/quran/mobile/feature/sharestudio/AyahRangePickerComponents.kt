package com.quran.mobile.feature.sharestudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared pure helpers for bounding start/end ayah selections consistently across Studio & My Videos. */
internal object AyahRangeSelectionLogic {

  fun updateOnStartChanged(newStart: Int, currentEnd: Int, maxAyah: Int): Pair<Int, Int> {
    val safeMax = maxAyah.coerceAtLeast(1)
    val clampedStart = newStart.coerceIn(1, safeMax)
    val nextEnd = maxOf(clampedStart, currentEnd).coerceIn(clampedStart, safeMax)
    return clampedStart to nextEnd
  }

  fun updateOnEndChanged(currentStart: Int, newEnd: Int, maxAyah: Int): Pair<Int, Int> {
    val safeMax = maxAyah.coerceAtLeast(1)
    val clampedEnd = newEnd.coerceIn(1, safeMax)
    val nextStart = minOf(currentStart, clampedEnd).coerceIn(1, clampedEnd)
    return nextStart to clampedEnd
  }

  fun applyPresetCount(startAyah: Int, count: Int, maxAyah: Int): Pair<Int, Int> {
    val safeMax = maxAyah.coerceAtLeast(1)
    val safeStart = startAyah.coerceIn(1, safeMax)
    val nextEnd = (safeStart + count.coerceAtLeast(1) - 1).coerceIn(safeStart, safeMax)
    return safeStart to nextEnd
  }
}

@Composable
internal fun StepperCard(
  label: String,
  valueText: String,
  canDecrease: Boolean,
  canIncrease: Boolean,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  modifier: Modifier = Modifier,
  onValueClick: (() -> Unit)? = null
) {
  val palette = LocalShareStudioPalette.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = label,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        color = palette.textPrimary
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = palette.surfaceElevated,
          modifier = Modifier
            .size(32.dp)
            .clickable(enabled = canDecrease, onClick = onDecrease)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Default.Remove,
              contentDescription = stringResource(R.string.share_decrease_desc),
              tint = if (canDecrease) palette.textPrimary else palette.iconDisabled,
              modifier = Modifier.size(16.dp)
            )
          }
        }
        // Tap the number to choose any ayah from a grid (or type it); −/+ still step by one.
        Text(
          text = valueText,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp,
          color = palette.textPrimary,
          textAlign = TextAlign.Center,
          textDecoration = if (onValueClick != null) TextDecoration.Underline else null,
          modifier = Modifier
            .width(46.dp)
            .clip(RoundedCornerShape(6.dp))
            .then(if (onValueClick != null) Modifier.clickable(onClick = onValueClick) else Modifier)
            .padding(vertical = 6.dp)
        )
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = palette.surfaceElevated,
          modifier = Modifier
            .size(32.dp)
            .clickable(enabled = canIncrease, onClick = onIncrease)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Default.Add,
              contentDescription = stringResource(R.string.share_increase_desc),
              tint = if (canIncrease) palette.textPrimary else palette.iconDisabled,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun PillChip(
  text: String,
  selected: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  Surface(
    shape = RoundedCornerShape(50),
    color = if (selected) palette.accentSolid else palette.surfaceElevated,
    modifier = Modifier.clickable(onClick = onClick)
  ) {
    Text(
      text = text,
      fontSize = 12.5.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
      color = if (selected) Color.White else palette.textPrimary,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
    )
  }
}

@Composable
internal fun AyahRangeControlsSection(
  surahAyahCount: Int,
  startAyah: Int,
  endAyah: Int,
  isBusy: Boolean,
  onStartChange: (Int) -> Unit,
  onEndChange: (Int) -> Unit,
  onPresetEndOffset: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  val safeMax = surahAyahCount.coerceAtLeast(1)
  var picking by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
  picking?.let { pickingStart ->
    AyahNumberPickerDialog(
      title = stringResource(if (pickingStart) R.string.share_ayah_start_label else R.string.share_ayah_end_label),
      ayahCount = safeMax,
      selected = if (pickingStart) startAyah else endAyah,
      onPick = { number ->
        picking = null
        if (pickingStart) onStartChange(number) else onEndChange(number)
      },
      onDismiss = { picking = null }
    )
  }
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      StepperCard(
        label = stringResource(R.string.share_ayah_start_label),
        valueText = startAyah.toString(),
        canDecrease = !isBusy && startAyah > 1,
        canIncrease = !isBusy && startAyah < safeMax,
        onDecrease = { onStartChange(startAyah - 1) },
        onIncrease = { onStartChange(startAyah + 1) },
        onValueClick = if (isBusy) null else ({ picking = true })
      )
      StepperCard(
        label = stringResource(R.string.share_ayah_end_label),
        valueText = endAyah.toString(),
        canDecrease = !isBusy && endAyah > 1,
        canIncrease = !isBusy && endAyah < safeMax,
        onDecrease = { onEndChange(endAyah - 1) },
        onIncrease = { onEndChange(endAyah + 1) },
        onValueClick = if (isBusy) null else ({ picking = false })
      )
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      listOf(1, 2, 3, 5).forEach { count ->
        val presetEnd = (startAyah + count - 1).coerceAtMost(safeMax)
        val presetSelected = endAyah == presetEnd && (count == 1 || presetEnd - startAyah + 1 == count)
        val label = if (count == 1) {
          stringResource(R.string.share_ayah_range_preset_single)
        } else {
          stringResource(R.string.share_ayah_range_preset_count, count)
        }
        PillChip(
          text = label,
          selected = presetSelected,
          onClick = { if (!isBusy) onPresetEndOffset(count - 1) }
        )
      }
    }
  }
}

@Composable
internal fun SurahSelectorRow(
  selectedSura: Int,
  surahInfo: ShareStudioSurah?,
  canBrowseCatalog: Boolean,
  enabled: Boolean,
  onSelectSura: (Int) -> Unit,
  onOpenSurahPicker: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalShareStudioPalette.current
  val displayTitle = if (surahInfo != null) {
    "${surahInfo.number}. ${surahInfo.name}"
  } else {
    "${stringResource(R.string.share_select_surah)} $selectedSura"
  }
  val arabicSuffix = surahInfo?.arabicName?.takeIf { it.isNotBlank() }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(enabled = enabled && canBrowseCatalog, onClick = onOpenSurahPicker)
        .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.share_select_surah),
          fontSize = 11.5.sp,
          color = palette.textMuted
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = displayTitle,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (arabicSuffix != null) {
            Text(
              text = arabicSuffix,
              fontSize = 14.sp,
              fontWeight = FontWeight.Medium,
              color = palette.accentContent,
              maxLines = 1
            )
          }
          if (canBrowseCatalog) {
            Icon(
              imageVector = Icons.Default.ExpandMore,
              contentDescription = stringResource(R.string.share_choose_surah_title),
              tint = palette.textMuted,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = palette.surfaceElevated,
          modifier = Modifier
            .size(32.dp)
            .clickable(enabled = enabled && selectedSura > 1) {
              onSelectSura((selectedSura - 1).coerceIn(1, 114))
            }
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Default.Remove,
              contentDescription = stringResource(R.string.share_decrease_desc),
              tint = if (enabled && selectedSura > 1) palette.textPrimary else palette.iconDisabled,
              modifier = Modifier.size(16.dp)
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = palette.surfaceElevated,
          modifier = Modifier
            .size(32.dp)
            .clickable(enabled = enabled && selectedSura < 114) {
              onSelectSura((selectedSura + 1).coerceIn(1, 114))
            }
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Default.Add,
              contentDescription = stringResource(R.string.share_increase_desc),
              tint = if (enabled && selectedSura < 114) palette.textPrimary else palette.iconDisabled,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SurahPickerModalSheet(
  surahs: List<ShareStudioSurah>,
  selectedSura: Int,
  onSelectSura: (ShareStudioSurah) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var query by remember { mutableStateOf("") }
  val filtered = remember(surahs, query) {
    val clean = query.trim().lowercase()
    if (clean.isEmpty()) {
      surahs
    } else {
      surahs.filter { s ->
        s.number.toString() == clean ||
          s.name.lowercase().contains(clean) ||
          s.arabicName.contains(clean)
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.windowBackground,
    contentColor = palette.textPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.share_choose_surah_title),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = stringResource(R.string.share_close),
            tint = palette.textMuted
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = palette.textMuted,
            modifier = Modifier.size(18.dp)
          )
          Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
              Text(
                text = stringResource(R.string.share_search_surah_hint),
                fontSize = 13.5.sp,
                color = palette.textMuted
              )
            }
            BasicTextField(
              value = query,
              onValueChange = { query = it },
              singleLine = true,
              textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
              cursorBrush = SolidColor(palette.accentContent),
              modifier = Modifier.fillMaxWidth()
            )
          }
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }, modifier = Modifier.size(22.dp)) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = palette.textMuted,
                modifier = Modifier.size(16.dp)
              )
            }
          }
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 380.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
      ) {
        items(filtered, key = { it.number }) { item ->
          val isSelected = item.number == selectedSura
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(if (isSelected) palette.accentSolid.copy(alpha = 0.14f) else Color.Transparent)
              .clickable { onSelectSura(item) }
              .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f)
            ) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) palette.accentSolid else palette.surfaceElevated
              ) {
                Text(
                  text = item.number.toString(),
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (isSelected) Color.White else palette.textPrimary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
              Text(
                text = item.name,
                fontSize = 14.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            if (item.arabicName.isNotBlank()) {
              Text(
                text = item.arabicName,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accentContent
              )
            }
          }
          HorizontalDivider(color = palette.divider.copy(alpha = 0.6f))
        }
      }
    }
  }
}

/**
 * Reusable Surah + Start/End Ayah selector panel used both in the My Videos empty state and the
 * pre-selection modal before entering Edit Studio in Video Mode.
 */
@Composable
internal fun CreateVideoRangePanel(
  surahs: List<ShareStudioSurah>,
  selectedSura: Int,
  surahAyahCount: Int,
  startAyah: Int,
  endAyah: Int,
  isLaunching: Boolean,
  ctaLabel: String,
  onSelectSura: (Int) -> Unit,
  onStartChange: (Int) -> Unit,
  onEndChange: (Int) -> Unit,
  onPresetEndOffset: (Int) -> Unit,
  onOpenSurahPicker: () -> Unit,
  onLaunchEditStudio: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalShareStudioPalette.current
  val safeMax = surahAyahCount.coerceAtLeast(1)
  val selectedCount = (endAyah - startAyah + 1).coerceAtLeast(1)
  val rangeText = if (endAyah > startAyah) "$selectedSura:$startAyah–$endAyah" else "$selectedSura:$startAyah"
  val surahInfo = remember(surahs, selectedSura) {
    surahs.firstOrNull { it.number == selectedSura }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.share_edit_ayah_range),
          fontSize = 15.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary
        )
        Text(
          text = stringResource(R.string.share_ayah_range_count_summary, selectedCount, safeMax),
          fontSize = 12.sp,
          color = palette.textMuted
        )
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.accentSolid
      ) {
        Text(
          text = rangeText,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
      }
    }

    SurahSelectorRow(
      selectedSura = selectedSura,
      surahInfo = surahInfo,
      canBrowseCatalog = surahs.isNotEmpty(),
      enabled = !isLaunching,
      onSelectSura = onSelectSura,
      onOpenSurahPicker = onOpenSurahPicker
    )

    AyahRangeControlsSection(
      surahAyahCount = safeMax,
      startAyah = startAyah,
      endAyah = endAyah,
      isBusy = isLaunching,
      onStartChange = onStartChange,
      onEndChange = onEndChange,
      onPresetEndOffset = onPresetEndOffset
    )

    Button(
      onClick = onLaunchEditStudio,
      enabled = !isLaunching,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = palette.primaryCta,
        contentColor = Color.White
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
    ) {
      if (isLaunching) {
        CircularProgressIndicator(
          color = Color.White,
          strokeWidth = 2.dp,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
      } else {
        Icon(
          imageVector = Icons.Default.Videocam,
          contentDescription = null,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
      }
      Text(
        text = ctaLabel,
        fontSize = 14.5.sp,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AyahRangeEditorModalSheet(
  sura: Int,
  surahAyahCount: Int,
  startAyah: Int,
  endAyah: Int,
  isApplying: Boolean,
  onStartChange: (Int) -> Unit,
  onEndChange: (Int) -> Unit,
  onPresetEndOffset: (Int) -> Unit,
  onDismiss: () -> Unit,
  onApply: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val selectedCount = (endAyah - startAyah + 1).coerceAtLeast(1)
  val rangeText = if (endAyah > startAyah) "$sura:$startAyah–$endAyah" else "$sura:$startAyah"

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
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
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.share_edit_ayah_range),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          Text(
            text = stringResource(R.string.share_ayah_range_count_summary, selectedCount, surahAyahCount),
            fontSize = 12.sp,
            color = palette.textMuted
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = palette.accentSolid
        ) {
          Text(
            text = rangeText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
          )
        }
      }

      AyahRangeControlsSection(
        surahAyahCount = surahAyahCount,
        startAyah = startAyah,
        endAyah = endAyah,
        isBusy = isApplying,
        onStartChange = onStartChange,
        onEndChange = onEndChange,
        onPresetEndOffset = onPresetEndOffset
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedButton(
          onClick = onDismiss,
          enabled = !isApplying,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, palette.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
          modifier = Modifier
            .weight(1f)
            .height(46.dp)
        ) {
          Text(
            text = stringResource(R.string.share_cancel),
            fontWeight = FontWeight.SemiBold
          )
        }
        Button(
          onClick = onApply,
          enabled = !isApplying,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accentSolid,
            contentColor = Color.White
          ),
          modifier = Modifier
            .weight(1.3f)
            .height(46.dp)
        ) {
          if (isApplying) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
          }
          Text(
            text = stringResource(R.string.share_apply),
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }
  }
}

/**
 * Grid of a surah's ayah numbers, scrolled to the current one, plus a field to type a number
 * (Al-Baqarah has 286). Same as iOS AyahNumberPicker.
 */
@Composable
internal fun AyahNumberPickerDialog(
  title: String,
  ayahCount: Int,
  selected: Int,
  onPick: (Int) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  val safeMax = ayahCount.coerceAtLeast(1)
  var typed by remember { mutableStateOf("") }
  val typedNumber = typed.trim().toIntOrNull()?.takeIf { it in 1..safeMax }
  val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = (selected - 1 - 10).coerceAtLeast(0))

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = palette.windowBackground,
      contentColor = palette.textPrimary
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f)
          )
          Surface(shape = RoundedCornerShape(8.dp), color = palette.surfaceElevated) {
            BasicTextField(
              value = typed,
              onValueChange = { value -> typed = value.filter { it.isDigit() }.take(3) },
              singleLine = true,
              textStyle = TextStyle(
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
              ),
              cursorBrush = SolidColor(palette.textPrimary),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
              keyboardActions = KeyboardActions(onGo = { typedNumber?.let(onPick) }),
              decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center) {
                  if (typed.isEmpty()) {
                    Text(text = "1–$safeMax", fontSize = 13.sp, color = palette.textMuted)
                  }
                  inner()
                }
              },
              modifier = Modifier
                .width(76.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
            )
          }
          Button(
            onClick = { typedNumber?.let(onPick) },
            enabled = typedNumber != null,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.accentSolid, contentColor = Color.White),
            modifier = Modifier.height(38.dp)
          ) {
            Text(text = stringResource(R.string.share_ayah_picker_go), fontWeight = FontWeight.SemiBold)
          }
        }

        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 52.dp),
          state = gridState,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
        ) {
          items((1..safeMax).toList(), key = { it }) { number ->
            val isSelected = number == selected
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isSelected) palette.accentSolid else palette.surface,
              modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onPick(number) }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = number.toString(),
                  fontSize = 15.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  color = if (isSelected) Color.White else palette.textPrimary
                )
              }
            }
          }
        }

        OutlinedButton(
          onClick = onDismiss,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, palette.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(text = stringResource(R.string.share_cancel), fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}
