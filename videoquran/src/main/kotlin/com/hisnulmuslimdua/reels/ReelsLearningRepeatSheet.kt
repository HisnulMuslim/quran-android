package com.hisnulmuslimdua.reels

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsLearningRepeatSheet(
  surah: ReelsSurahInfo,
  currentAyah: Int,
  playbackState: ReelsPlaybackUiState,
  selectedRange: IntRange? = null,
  pageRangeForSurah: IntRange? = null,
  onApply: (
    ayahPlayCount: Int,
    rangePlayCount: Int,
    pauseMode: RepeatPauseMode,
    playbackSpeed: Float,
    rangeStart: Int,
    rangeEnd: Int,
    makeFullSurahContinuous: Boolean
  ) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalReelsPalette.current
  val maxAyah = surah.ayahCount.coerceAtLeast(1)
  val clampedCur = currentAyah.coerceIn(1, maxAyah)

  val sameActiveSurah = playbackState.isActive && playbackState.activeSura == surah.number
  val normPageRange = remember(pageRangeForSurah, maxAyah) {
    pageRangeForSurah?.let {
      val ps = it.first.coerceIn(1, maxAyah)
      val pe = it.last.coerceIn(ps, maxAyah)
      ps..pe
    }
  }
  var draftRestrictToRange by remember(
    surah.number,
    playbackState.isContinuous,
    sameActiveSurah,
    selectedRange
  ) {
    mutableStateOf(
      when {
        selectedRange != null -> true
        sameActiveSurah -> !playbackState.isContinuous
        else -> false
      }
    )
  }
  var draftStart by remember(surah.number, clampedCur, sameActiveSurah, selectedRange) {
    mutableIntStateOf(
      when {
        selectedRange != null -> selectedRange.first.coerceIn(1, maxAyah)
        sameActiveSurah && !playbackState.isContinuous -> playbackState.rangeStartAyah.coerceIn(1, maxAyah)
        else -> clampedCur
      }
    )
  }
  var draftEnd by remember(surah.number, clampedCur, sameActiveSurah, selectedRange, normPageRange) {
    mutableIntStateOf(
      when {
        selectedRange != null -> selectedRange.last.coerceIn(draftStart, maxAyah)
        sameActiveSurah && !playbackState.isContinuous -> playbackState.rangeEndAyah.coerceIn(draftStart, maxAyah)
        normPageRange != null -> normPageRange.last.coerceIn(draftStart, maxAyah)
        else -> maxAyah
      }
    )
  }
  var draftAyahPlayCount by remember(playbackState.ayahPlayCount) {
    mutableIntStateOf(playbackState.ayahPlayCount)
  }
  var draftRangePlayCount by remember(playbackState.rangePlayCount) {
    mutableIntStateOf(playbackState.rangePlayCount)
  }
  var draftPauseMode by remember(playbackState.pauseMode) {
    mutableStateOf(playbackState.pauseMode)
  }
  var draftSpeed by remember(playbackState.playbackSpeed) {
    mutableFloatStateOf(playbackState.playbackSpeed)
  }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.cardSurface,
    contentColor = palette.textPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Repeat,
          contentDescription = null,
          tint = palette.emeraldAccent,
          modifier = Modifier.size(20.dp)
        )
        Column {
          Text(
            text = stringResource(R.string.reels_learning_repeat_title),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          Text(
            text = "${surah.number}. ${surah.name}",
            fontSize = 12.sp,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      // 1. Ayah Range + Quick Hifz Block Presets
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.reels_learning_range_label),
          fontSize = 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val isThisAyah = draftRestrictToRange && draftStart == clampedCur && draftEnd == clampedCur
          val isThisPage = normPageRange != null &&
            draftRestrictToRange &&
            draftStart == normPageRange.first &&
            draftEnd == normPageRange.last &&
            !(normPageRange.first == 1 && normPageRange.last == maxAyah)
          val next5End = (clampedCur + 4).coerceAtMost(maxAyah)
          val isNext5 = draftRestrictToRange &&
            draftStart == clampedCur &&
            draftEnd == next5End &&
            next5End > clampedCur
          val isFullSurah = !draftRestrictToRange && draftStart == 1 && draftEnd == maxAyah

          LearningOptionChip(
            label = stringResource(R.string.reels_learning_preset_this_ayah),
            selected = isThisAyah,
            palette = palette,
            onClick = {
              draftRestrictToRange = true
              draftStart = clampedCur
              draftEnd = clampedCur
            }
          )
          if (normPageRange != null && !(normPageRange.first == 1 && normPageRange.last == maxAyah)) {
            LearningOptionChip(
              label = stringResource(R.string.reels_learning_preset_this_page),
              selected = isThisPage,
              palette = palette,
              onClick = {
                draftRestrictToRange = true
                draftStart = normPageRange.first
                draftEnd = normPageRange.last
              }
            )
          }
          if (maxAyah > clampedCur) {
            LearningOptionChip(
              label = stringResource(R.string.reels_learning_preset_next_5),
              selected = isNext5,
              palette = palette,
              onClick = {
                draftRestrictToRange = true
                draftStart = clampedCur
                draftEnd = next5End
              }
            )
          }
          LearningOptionChip(
            label = stringResource(R.string.reels_learning_preset_full_surah),
            selected = isFullSurah,
            palette = palette,
            onClick = {
              draftRestrictToRange = (draftRangePlayCount != 1)
              draftStart = 1
              draftEnd = maxAyah
            }
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          AyahStepperBox(
            label = stringResource(R.string.reels_learning_from_label),
            value = draftStart,
            minValue = 1,
            maxValue = maxAyah,
            canDecrement = draftStart > 1,
            canIncrement = draftStart < maxAyah,
            palette = palette,
            onDecrement = {
              draftRestrictToRange = true
              draftStart = (draftStart - 1).coerceAtLeast(1)
            },
            onIncrement = {
              draftRestrictToRange = true
              val next = (draftStart + 1).coerceAtMost(maxAyah)
              draftStart = next
              if (draftEnd < next) draftEnd = next
            },
            onSelectExact = { chosen ->
              draftRestrictToRange = true
              val clamped = chosen.coerceIn(1, maxAyah)
              draftStart = clamped
              if (draftEnd < clamped) draftEnd = clamped
            },
            modifier = Modifier.weight(1f)
          )
          AyahStepperBox(
            label = stringResource(R.string.reels_learning_to_label),
            value = draftEnd,
            minValue = draftStart,
            maxValue = maxAyah,
            canDecrement = draftEnd > draftStart,
            canIncrement = draftEnd < maxAyah,
            palette = palette,
            onDecrement = {
              draftRestrictToRange = true
              draftEnd = (draftEnd - 1).coerceAtLeast(draftStart)
            },
            onIncrement = {
              draftRestrictToRange = true
              draftEnd = (draftEnd + 1).coerceAtMost(maxAyah)
            },
            onSelectExact = { chosen ->
              draftRestrictToRange = true
              draftEnd = chosen.coerceIn(draftStart, maxAyah)
            },
            modifier = Modifier.weight(1f)
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable {
              val next = !draftRestrictToRange
              draftRestrictToRange = next
              if (!next && draftRangePlayCount != 1) {
                draftRangePlayCount = 1
              }
            }
            .padding(vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = stringResource(R.string.reels_learning_restrict_to_range),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary
          )
          Switch(
            checked = draftRestrictToRange,
            onCheckedChange = { checked ->
              draftRestrictToRange = checked
              if (!checked && draftRangePlayCount != 1) {
                draftRangePlayCount = 1
              }
            },
            colors = SwitchDefaults.colors(
              checkedThumbColor = palette.onAccentFill,
              checkedTrackColor = palette.accentFill,
              checkedBorderColor = palette.emeraldAccent.copy(alpha = 0.45f)
            )
          )
        }
      }

      HorizontalDivider(color = palette.rowDivider)

      // 2. Repeat Each Ayah (1..25 or ∞)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = stringResource(R.string.reels_learning_ayah_repeat_label),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
          )
          LearningCountStepper(
            count = draftAyahPlayCount,
            palette = palette,
            onCountChange = { draftAyahPlayCount = it }
          )
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          ReelsAudioControls.LEARNING_PLAY_COUNTS.forEach { count ->
            LearningOptionChip(
              label = ReelsAudioControls.formatLearningCount(count),
              selected = draftAyahPlayCount == count,
              palette = palette,
              onClick = { draftAyahPlayCount = count }
            )
          }
        }
      }

      // 3. Repeat Whole Range (1..25 or ∞)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = stringResource(R.string.reels_learning_range_repeat_label),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
          )
          LearningCountStepper(
            count = draftRangePlayCount,
            palette = palette,
            onCountChange = { nextCount ->
              draftRangePlayCount = nextCount
              if (nextCount != 1) {
                draftRestrictToRange = true
              }
            }
          )
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          ReelsAudioControls.LEARNING_PLAY_COUNTS.forEach { count ->
            LearningOptionChip(
              label = ReelsAudioControls.formatLearningCount(count),
              selected = draftRangePlayCount == count,
              palette = palette,
              onClick = {
                draftRangePlayCount = count
                if (count != 1) {
                  draftRestrictToRange = true
                }
              }
            )
          }
        }
      }

      // 4. Recite-After-Me Pause
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.reels_learning_pause_label),
          fontSize = 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val pauseOptions = listOf(
            RepeatPauseMode.OFF to stringResource(R.string.reels_learning_pause_off),
            RepeatPauseMode.SECONDS_2 to stringResource(R.string.reels_learning_pause_2s),
            RepeatPauseMode.SECONDS_5 to stringResource(R.string.reels_learning_pause_5s),
            RepeatPauseMode.MATCH_AYAH to stringResource(R.string.reels_learning_pause_match)
          )
          pauseOptions.forEach { (mode, label) ->
            LearningOptionChip(
              label = label,
              selected = draftPauseMode == mode,
              palette = palette,
              onClick = { draftPauseMode = mode }
            )
          }
        }
      }

      // 5. Playback Speed (0.5x..1.5x)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.reels_learning_speed_label),
          fontSize = 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          ReelsAudioControls.PLAYBACK_SPEEDS.forEach { speed ->
            LearningOptionChip(
              label = ReelsAudioControls.formatPlaybackSpeedLabel(speed),
              selected = kotlin.math.abs(draftSpeed - speed) < 0.05f,
              palette = palette,
              onClick = { draftSpeed = speed }
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(2.dp))

      // 6. Reset + Apply Footer
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        TextButton(
          onClick = {
            draftRestrictToRange = false
            draftStart = clampedCur
            draftEnd = normPageRange?.last?.coerceIn(clampedCur, maxAyah) ?: maxAyah
            draftAyahPlayCount = 1
            draftRangePlayCount = 1
            draftPauseMode = RepeatPauseMode.OFF
            draftSpeed = 1.0f
            onReset()
          }
        ) {
          Text(
            text = stringResource(R.string.reels_learning_reset),
            color = palette.textSecondary,
            fontWeight = FontWeight.SemiBold
          )
        }
        Button(
          onClick = {
            onApply(
              draftAyahPlayCount,
              draftRangePlayCount,
              draftPauseMode,
              draftSpeed,
              draftStart,
              draftEnd,
              !draftRestrictToRange
            )
            onDismiss()
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accentFill,
            contentColor = palette.onAccentFill
          ),
          shape = RoundedCornerShape(12.dp)
        ) {
          Text(
            text = stringResource(
              if (sameActiveSurah) R.string.reels_learning_apply else R.string.reels_learning_apply_and_play
            ),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun LearningCountStepper(
  count: Int,
  palette: ReelsUiPalette,
  onCountChange: (Int) -> Unit
) {
  val canDec = count == -1 || count > 1
  val canInc = count != -1
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(0.8.dp, palette.cardStroke),
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(enabled = canDec) {
          val next = when {
            count == -1 -> ReelsAudioControls.MAX_LEARNING_PLAY_COUNT
            count > 1 -> count - 1
            else -> 1
          }
          onCountChange(next)
        }
    ) {
      Icon(
        Icons.Filled.Remove,
        contentDescription = null,
        tint = palette.textPrimary.copy(alpha = if (canDec) 1f else 0.32f),
        modifier = Modifier
          .padding(5.dp)
          .size(14.dp)
      )
    }
    Text(
      text = ReelsAudioControls.formatLearningCount(count),
      fontSize = 12.5.sp,
      fontWeight = FontWeight.Bold,
      color = if (count != 1) palette.emeraldAccent else palette.textPrimary,
      modifier = Modifier.padding(horizontal = 6.dp)
    )
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(0.8.dp, palette.cardStroke),
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(enabled = canInc) {
          val next = if (count >= ReelsAudioControls.MAX_LEARNING_PLAY_COUNT) -1 else count + 1
          onCountChange(next)
        }
    ) {
      Icon(
        Icons.Filled.Add,
        contentDescription = null,
        tint = palette.textPrimary.copy(alpha = if (canInc) 1f else 0.32f),
        modifier = Modifier
          .padding(5.dp)
          .size(14.dp)
      )
    }
  }
}

@Composable
private fun LearningOptionChip(
  label: String,
  selected: Boolean,
  palette: ReelsUiPalette,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = if (selected) palette.accentFill else palette.surfaceElevated,
    border = BorderStroke(
      1.dp,
      if (selected) {
        palette.emeraldAccent.copy(alpha = if (palette.isDark) 0.50f else 1f)
      } else {
        palette.cardStroke
      }
    ),
    modifier = Modifier
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
  ) {
    Text(
      text = label,
      color = if (selected) palette.onAccentFill else palette.textPrimary,
      fontSize = 12.5.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
    )
  }
}

@Composable
private fun AyahStepperBox(
  label: String,
  value: Int,
  minValue: Int,
  maxValue: Int,
  canDecrement: Boolean,
  canIncrement: Boolean,
  palette: ReelsUiPalette,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  onSelectExact: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  var showPickerDialog by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surfaceElevated,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = modifier
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.cardSurface,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable(enabled = canDecrement, onClick = onDecrement)
      ) {
        Icon(
          Icons.Filled.Remove,
          contentDescription = null,
          tint = palette.textPrimary.copy(alpha = if (canDecrement) 1f else 0.32f),
          modifier = Modifier
            .padding(6.dp)
            .size(16.dp)
        )
      }
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable { showPickerDialog = true }
          .padding(horizontal = 8.dp, vertical = 2.dp)
      ) {
        Text(
          text = label,
          fontSize = 10.sp,
          color = palette.textSecondary
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Text(
            text = value.toString(),
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          Icon(
            Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(14.dp)
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.cardSurface,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable(enabled = canIncrement, onClick = onIncrement)
      ) {
        Icon(
          Icons.Filled.Add,
          contentDescription = null,
          tint = palette.textPrimary.copy(alpha = if (canIncrement) 1f else 0.32f),
          modifier = Modifier
            .padding(6.dp)
            .size(16.dp)
        )
      }
    }
  }

  if (showPickerDialog) {
    AyahNumberPickerDialog(
      title = stringResource(R.string.reels_learning_pick_ayah_title),
      minValue = minValue,
      maxValue = maxValue,
      selectedValue = value,
      palette = palette,
      onSelect = { chosen ->
        showPickerDialog = false
        onSelectExact(chosen)
      },
      onDismiss = { showPickerDialog = false }
    )
  }
}

@Composable
private fun AyahNumberPickerDialog(
  title: String,
  minValue: Int,
  maxValue: Int,
  selectedValue: Int,
  palette: ReelsUiPalette,
  onSelect: (Int) -> Unit,
  onDismiss: () -> Unit
) {
  val safeMin = minValue.coerceAtLeast(1)
  val safeMax = maxValue.coerceAtLeast(safeMin)
  val ayahs = remember(safeMin, safeMax) { (safeMin..safeMax).toList() }
  val gridState = rememberLazyGridState()

  LaunchedEffect(safeMin, safeMax, selectedValue) {
    val targetIdx = (selectedValue - safeMin).coerceIn(0, (ayahs.size - 1).coerceAtLeast(0))
    gridState.scrollToItem(targetIdx)
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = palette.cardSurface,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 360.dp)
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(
              Icons.Filled.Close,
              contentDescription = stringResource(R.string.reels_about_close),
              tint = palette.textSecondary,
              modifier = Modifier.size(18.dp)
            )
          }
        }

        LazyVerticalGrid(
          columns = GridCells.Fixed(5),
          state = gridState,
          contentPadding = PaddingValues(vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp)
        ) {
          items(ayahs, key = { it }) { ayahNum ->
            val isSelected = ayahNum == selectedValue
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isSelected) palette.accentFill else palette.surfaceElevated,
              border = BorderStroke(
                0.8.dp,
                if (isSelected) {
                  palette.emeraldAccent.copy(alpha = if (palette.isDark) 0.55f else 1f)
                } else {
                  palette.cardStroke
                }
              ),
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSelect(ayahNum) }
            ) {
              Text(
                text = ayahNum.toString(),
                color = if (isSelected) palette.onAccentFill else palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 9.dp)
              )
            }
          }
        }
      }
    }
  }
}
