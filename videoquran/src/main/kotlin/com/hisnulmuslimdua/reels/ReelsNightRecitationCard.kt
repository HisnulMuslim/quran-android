package com.hisnulmuslimdua.reels

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/**
 * Home card from the Before Sleep start time (after Isha, or a set time) until Fajr: one tap plays
 * the selected recitations in Video Mode. Once done tonight it shrinks to a single line.
 */
@Composable
internal fun NightRecitationHomeCard(
  selectedItems: List<NightRecitationItem>,
  isDoneTonight: Boolean,
  palette: ReelsUiPalette,
  onPlay: () -> Unit,
  onCustomize: () -> Unit,
  onHideTonight: () -> Unit
) {
  val totalMinutes = ReelsNightRecitation.totalApproxMinutes(selectedItems)
  val itemNames = selectedItems.map { stringResource(it.labelRes) }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.background)
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = if (palette.isDark) palette.cardSurface else palette.continueBg,
      border = BorderStroke(0.8.dp, palette.goldAccent.copy(alpha = 0.35f)),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
    ) {
      if (isDoneTonight) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Bedtime,
            contentDescription = null,
            tint = palette.goldAccent,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = stringResource(R.string.reels_night_card_label),
            color = palette.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold
          )
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = palette.emeraldAccent,
            modifier = Modifier.size(15.dp)
          )
          Text(
            text = stringResource(R.string.reels_night_card_done_short),
            color = palette.textSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          IconButton(onClick = onCustomize, modifier = Modifier.size(36.dp)) {
            Icon(
              Icons.Filled.Tune,
              contentDescription = stringResource(R.string.reels_night_card_customize),
              tint = palette.textSecondary,
              modifier = Modifier.size(18.dp)
            )
          }
          TextButton(onClick = onPlay) {
            Text(
              text = stringResource(R.string.reels_night_card_play_again),
              color = palette.goldAccent,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      } else {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Bedtime,
              contentDescription = null,
              tint = palette.goldAccent,
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = stringResource(R.string.reels_night_card_label).uppercase(),
              color = palette.goldAccent,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.8.sp,
              modifier = Modifier.weight(1f)
            )
            // Settings in plain sight (what to recite, when, the reminder); "⋯" keeps Hide tonight.
            NightCardCustomizeButton(palette = palette, onClick = onCustomize)
            NightCardOptionsMenu(palette = palette, onHideTonight = onHideTonight)
          }
          Text(
            text = stringResource(R.string.reels_night_card_title),
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = itemNames.joinToString(" · "),
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = if (selectedItems.size == 1) {
                stringResource(R.string.reels_night_card_summary_one, totalMinutes)
              } else {
                stringResource(R.string.reels_night_card_summary, selectedItems.size, totalMinutes)
              },
              color = palette.textSecondary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Medium
            )
            Button(
              onClick = onPlay,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.accentFill,
                contentColor = palette.onAccentFill
              )
            ) {
              Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = stringResource(R.string.reels_night_card_play),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp)
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NightCardCustomizeButton(palette: ReelsUiPalette, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Icon(Icons.Filled.Tune, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(15.dp))
    Text(
      text = stringResource(R.string.reels_night_card_customize),
      color = palette.goldAccent,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
private fun NightCardOptionsMenu(
  palette: ReelsUiPalette,
  onHideTonight: () -> Unit
) {
  var expanded by remember { mutableStateOf(false) }
  var pendingHide by remember { mutableStateOf(false) }
  val latestOnHideTonight by rememberUpdatedState(onHideTonight)
  LaunchedEffect(expanded, pendingHide) {
    if (pendingHide && !expanded) {
      withFrameNanos { }
      pendingHide = false
      latestOnHideTonight()
    }
  }
  Box {
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable { if (!pendingHide) expanded = true }
        .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
      Icon(
        imageVector = Icons.Filled.MoreHoriz,
        contentDescription = stringResource(R.string.reels_night_card_options_cd),
        tint = palette.textSecondary,
        modifier = Modifier.size(20.dp)
      )
    }
    if (expanded) {
      DropdownMenu(
        expanded = true,
        onDismissRequest = { expanded = false },
        containerColor = palette.surfaceElevated
      ) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.reels_night_card_hide_tonight), color = palette.textPrimary) },
          leadingIcon = { Icon(Icons.Filled.Bedtime, contentDescription = null, tint = palette.textSecondary) },
          onClick = {
            pendingHide = true
            expanded = false
          }
        )
      }
    }
  }
}

/** On/off, when to show (after Isha or a set time), bedtime reminder, and what to recite. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NightRecitationCustomizeSheet(
  palette: ReelsUiPalette,
  onChanged: () -> Unit,
  onDismiss: () -> Unit,
  /** A full page (Recitations, Today) rather than a sheet (over Video Mode). */
  asPage: Boolean = false
) {
  val context = LocalContext.current
  var enabled by remember { mutableStateOf(ReelsNightRecitation.isEnabled(context)) }
  var mode by remember { mutableStateOf(ReelsNightRecitation.getScheduleMode(context)) }
  var bufferMinutes by remember { mutableIntStateOf(ReelsNightRecitation.getBufferMinutes(context)) }
  var fixedMinutes by remember { mutableIntStateOf(ReelsNightRecitation.getFixedMinutes(context)) }
  var reminderOn by remember { mutableStateOf(ReelsNightRecitation.isReminderEnabled(context)) }
  var selected by remember { mutableStateOf(ReelsNightRecitation.getSelectedItems(context).toSet()) }
  var showTimePicker by remember { mutableStateOf(false) }
  var revision by remember { mutableIntStateOf(0) }
  val tonight = remember(enabled, mode, bufferMinutes, fixedMinutes, revision) {
    ReelsNightRecitation.tonightSummary(context)
  }

  fun changed() {
    revision++
    onChanged()
  }

  val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) {
      reminderOn = true
      ReelsNightRecitation.setReminderEnabled(context, true)
      changed()
    } else {
      Toast.makeText(context, R.string.reels_night_reminder_denied, Toast.LENGTH_LONG).show()
    }
  }

  RecitationSheetOrPage(asPage = asPage, palette = palette, onDismiss = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        text = stringResource(R.string.reels_night_card_label),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )

      NightSwitchRow(
        title = stringResource(R.string.reels_night_sheet_show_card),
        subtitle = stringResource(R.string.reels_night_sheet_show_card_desc),
        checked = enabled,
        palette = palette,
        onCheckedChange = { next ->
          enabled = next
          ReelsNightRecitation.setEnabled(context, next)
          changed()
        }
      )

      if (enabled) {
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        Text(
          text = stringResource(R.string.reels_night_sheet_when),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          NightScheduleMode.entries.forEach { option ->
            NightChip(
              label = stringResource(
                if (option == NightScheduleMode.AFTER_ISHA) R.string.reels_night_mode_after_isha else R.string.reels_night_mode_fixed
              ),
              isSelected = option == mode,
              palette = palette,
              onClick = {
                mode = option
                ReelsNightRecitation.setScheduleMode(context, option)
                changed()
              }
            )
          }
        }
        if (mode == NightScheduleMode.AFTER_ISHA) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReelsNightRecitation.BUFFER_OPTIONS_MINUTES.forEach { minutes ->
              NightChip(
                label = stringResource(R.string.reels_night_sheet_buffer_option, minutes),
                isSelected = minutes == bufferMinutes,
                palette = palette,
                onClick = {
                  bufferMinutes = minutes
                  ReelsNightRecitation.setBufferMinutes(context, minutes)
                  changed()
                }
              )
            }
          }
        } else {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable { showTimePicker = true }
              .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(Icons.Filled.Schedule, contentDescription = null, tint = palette.iconNeutral, modifier = Modifier.size(20.dp))
            Text(
              text = stringResource(R.string.reels_night_sheet_show_from),
              fontSize = 14.sp,
              color = palette.textPrimary,
              modifier = Modifier.weight(1f)
            )
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = palette.badgeBg,
              border = BorderStroke(1.dp, palette.cardStroke)
            ) {
              Text(
                text = ReelsPrayerTimeCalculator.formatMinutes12h(fixedMinutes),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
              )
            }
          }
        }
        Text(
          text = if (mode == NightScheduleMode.AFTER_ISHA) {
            stringResource(R.string.reels_night_sheet_tonight_isha, tonight)
          } else {
            tonight
          },
          fontSize = 11.5.sp,
          lineHeight = 15.sp,
          color = palette.textSecondary
        )

        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        NightSwitchRow(
          title = stringResource(R.string.reels_night_sheet_reminder),
          subtitle = stringResource(R.string.reels_night_sheet_reminder_desc),
          checked = reminderOn,
          palette = palette,
          onCheckedChange = { next ->
            val needsPermission = next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needsPermission) {
              notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              reminderOn = next
              ReelsNightRecitation.setReminderEnabled(context, next)
              changed()
            }
          }
        )

        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        Text(
          text = stringResource(R.string.reels_night_sheet_subtitle),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        NightRecitationItem.entries.forEach { item ->
          val isChecked = item in selected
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable {
                val next = if (isChecked) selected - item else selected + item
                if (next.isEmpty()) {
                  Toast.makeText(context, R.string.reels_night_sheet_min_one, Toast.LENGTH_SHORT).show()
                } else {
                  selected = next
                  ReelsNightRecitation.setSelectedItems(context, next)
                  changed()
                }
              }
              .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Checkbox(
              checked = isChecked,
              onCheckedChange = null,
              colors = CheckboxDefaults.colors(
                checkedColor = palette.accentFill,
                checkmarkColor = palette.onAccentFill,
                uncheckedColor = palette.textSecondary
              )
            )
            Column(
              modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
            ) {
              Text(
                text = stringResource(item.labelRes),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
              )
              Text(
                text = stringResource(item.referenceRes),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = palette.textSecondary
              )
            }
            Text(
              text = stringResource(R.string.reels_night_item_minutes, item.approxMinutes),
              fontSize = 11.5.sp,
              color = palette.textSecondary,
              modifier = Modifier.padding(start = 8.dp)
            )
          }
        }
        Text(
          text = stringResource(R.string.reels_night_card_quls_hint),
          fontSize = 11.5.sp,
          lineHeight = 15.sp,
          color = palette.goldAccent
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(
          onClick = onDismiss,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accentFill,
            contentColor = palette.onAccentFill
          )
        ) {
          Text(
            text = stringResource(R.string.reels_night_sheet_done),
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }

  if (showTimePicker) {
    ReelsTimePickerDialog(
      title = stringResource(R.string.reels_night_sheet_time_picker_title),
      initialHour = fixedMinutes / 60,
      initialMinute = fixedMinutes % 60,
      palette = palette,
      onDismiss = { showTimePicker = false },
      onSet = { hour, minute ->
        showTimePicker = false
        fixedMinutes = hour * 60 + minute
        ReelsNightRecitation.setFixedMinutes(context, fixedMinutes)
        changed()
      }
    )
  }
}

@Composable
private fun NightChip(
  label: String,
  isSelected: Boolean,
  palette: ReelsUiPalette,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (isSelected) palette.accentFill else palette.badgeBg,
    border = BorderStroke(1.dp, if (isSelected) palette.activeBorder else palette.cardStroke),
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
  ) {
    Text(
      text = label,
      color = if (isSelected) palette.onAccentFill else palette.textPrimary,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
    )
  }
}

@Composable
internal fun NightSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  palette: ReelsUiPalette,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
      Text(text = subtitle, fontSize = 11.5.sp, lineHeight = 15.sp, color = palette.textSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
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
