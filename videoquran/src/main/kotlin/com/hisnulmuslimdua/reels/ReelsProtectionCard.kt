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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/** Shared frame of the Sunnah cards on Today (Before Sleep, Friday, Morning & Evening). */
@Composable
private fun SunnahCardFrame(palette: ReelsUiPalette, content: @Composable () -> Unit) {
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
    ) { content() }
  }
}

/** One quiet line: icon, title, a short note, and one action (Play again / Recite). */
@Composable
private fun SunnahLine(
  icon: ImageVector,
  title: String,
  note: String,
  done: Boolean,
  actionLabel: String,
  palette: ReelsUiPalette,
  onAction: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Icon(icon, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(16.dp))
    Text(text = title, color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    if (done) {
      Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = palette.emeraldAccent, modifier = Modifier.size(15.dp))
    }
    Text(
      text = note,
      color = palette.textSecondary,
      fontSize = 13.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    TextButton(onClick = onAction) {
      Text(text = actionLabel, color = palette.goldAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
  }
}

/**
 * Today card from Fajr until Dhuhr and from Asr until Isha: one tap recites Ayat al-Kursi and the
 * three Quls in Video Mode. Once done it shrinks to a single line. iOS: VQProtectionCard.
 */
@Composable
internal fun ProtectionHomeCard(
  window: ProtectionWindow,
  isDone: Boolean,
  selectedItems: List<ProtectionItem>,
  palette: ReelsUiPalette,
  onRecite: () -> Unit,
  onCustomize: () -> Unit,
  onHide: () -> Unit
) {
  val period = window.period
  SunnahCardFrame(palette) {
    if (isDone) {
      SunnahLine(
        icon = period.icon,
        title = stringResource(period.titleRes),
        note = stringResource(period.doneRes),
        done = true,
        actionLabel = stringResource(R.string.reels_night_card_play_again),
        palette = palette,
        onAction = onRecite
      )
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
          Icon(period.icon, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(18.dp))
          Text(
            text = stringResource(period.titleRes).uppercase(),
            color = palette.goldAccent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.weight(1f)
          )
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onCustomize)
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
          ProtectionOptionsMenu(period = period, palette = palette, onHide = onHide)
        }
        Text(
          text = stringResource(period.headlineRes),
          color = palette.textPrimary,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = selectedItems.map { stringResource(it.labelRes) }.joinToString(" · "),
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
            text = stringResource(
              R.string.reels_protection_card_summary,
              ReelsProtection.totalApproxMinutes(selectedItems),
              stringResource(period.untilRes)
            ),
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
          )
          Button(
            onClick = onRecite,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill)
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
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

@Composable
private fun ProtectionOptionsMenu(period: ProtectionPeriod, palette: ReelsUiPalette, onHide: () -> Unit) {
  var expanded by remember { mutableStateOf(false) }
  var pendingHide by remember { mutableStateOf(false) }
  val latestOnHide by rememberUpdatedState(onHide)
  LaunchedEffect(expanded, pendingHide) {
    if (pendingHide && !expanded) {
      withFrameNanos { }
      pendingHide = false
      latestOnHide()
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
        Icons.Filled.MoreHoriz,
        contentDescription = stringResource(R.string.reels_protection_options_cd, stringResource(period.titleRes)),
        tint = palette.textSecondary,
        modifier = Modifier.size(20.dp)
      )
    }
    if (expanded) {
      DropdownMenu(expanded = true, onDismissRequest = { expanded = false }, containerColor = palette.surfaceElevated) {
        DropdownMenuItem(
          text = { Text(stringResource(period.hideRes), color = palette.textPrimary) },
          leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = palette.textSecondary) },
          onClick = {
            pendingHide = true
            expanded = false
          }
        )
      }
    }
  }
}

/** A Sunnah recitation that is also pending while another card leads Today: one line with Recite. */
@Composable
internal fun SunnahPendingRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  palette: ReelsUiPalette,
  onRecite: () -> Unit
) {
  SunnahCardFrame(palette) {
    SunnahLine(
      icon = icon,
      title = title,
      note = subtitle,
      done = false,
      actionLabel = stringResource(R.string.reels_protection_recite),
      palette = palette,
      onAction = onRecite
    )
  }
}

/** On/off, the Fajr & Asr reminder, and what to recite. iOS: VQProtectionCustomizeSheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProtectionCustomizeSheet(palette: ReelsUiPalette, onDismiss: () -> Unit, asPage: Boolean = false) {
  val context = LocalContext.current
  var enabled by remember { mutableStateOf(ReelsProtection.isEnabled(context)) }
  var reminderOn by remember { mutableStateOf(ReelsProtection.isReminderEnabled(context)) }
  var selected by remember { mutableStateOf(ReelsProtection.getSelectedItems(context).toSet()) }
  val today = remember { ReelsProtection.todaySummary(context) }

  val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) {
      reminderOn = true
      ReelsProtection.setReminderEnabled(context, true)
    } else {
      Toast.makeText(context, R.string.reels_protection_reminder_denied, Toast.LENGTH_LONG).show()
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
        text = stringResource(R.string.reels_protection_sheet_title),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )
      NightSwitchRow(
        title = stringResource(R.string.reels_protection_sheet_show_card),
        subtitle = stringResource(R.string.reels_protection_sheet_show_card_desc, today),
        checked = enabled,
        palette = palette,
        onCheckedChange = { next ->
          enabled = next
          ReelsProtection.setEnabled(context, next)
        }
      )

      if (enabled) {
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        NightSwitchRow(
          title = stringResource(R.string.reels_protection_sheet_reminder),
          subtitle = stringResource(R.string.reels_protection_sheet_reminder_desc),
          checked = reminderOn,
          palette = palette,
          onCheckedChange = { next ->
            val needsPermission = next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needsPermission) {
              notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              reminderOn = next
              ReelsProtection.setReminderEnabled(context, next)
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
        ProtectionItem.entries.forEach { item ->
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
                  ReelsProtection.setSelectedItems(context, ProtectionItem.entries.filter { it in next })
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
            Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
              Text(stringResource(item.labelRes), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
              Text(stringResource(item.referenceRes), fontSize = 11.sp, lineHeight = 14.sp, color = palette.textSecondary)
            }
            Text(
              text = stringResource(R.string.reels_night_item_minutes, item.approxMinutes),
              fontSize = 11.5.sp,
              color = palette.textSecondary,
              modifier = Modifier.padding(start = 8.dp)
            )
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(
          onClick = onDismiss,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill)
        ) {
          Text(text = stringResource(R.string.reels_night_sheet_done), fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
