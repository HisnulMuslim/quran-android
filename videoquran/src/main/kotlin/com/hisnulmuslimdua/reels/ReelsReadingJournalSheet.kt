package com.hisnulmuslimdua.reels

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.mobile.feature.sharestudio.JournalDaySummary
import com.quran.mobile.feature.sharestudio.ReadingJournalSnapshot
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker

@Composable
fun ReadingJournalEntryCard(
  snapshot: ReadingJournalSnapshot,
  palette: ReelsUiPalette,
  onClick: () -> Unit
) {
  val subtitle = if (snapshot.totalActiveSeconds <= 0) {
    stringResource(R.string.reels_journal_entry_subtitle_empty)
  } else {
    val todayLabel = formatJournalDuration(snapshot.todaySeconds)
    if (snapshot.totalActiveDays == 1) {
      stringResource(R.string.reels_journal_entry_subtitle_stats_one, todayLabel)
    } else {
      stringResource(R.string.reels_journal_entry_subtitle_stats, todayLabel, snapshot.totalActiveDays)
    }
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.surfaceElevated,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(palette.badgeBg),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.MenuBook,
          contentDescription = null,
          tint = palette.goldAccent,
          modifier = Modifier.size(18.dp)
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.reels_journal_title),
          fontSize = 13.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary
        )
        Text(
          text = subtitle,
          fontSize = 11.5.sp,
          color = palette.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Icon(
        imageVector = Icons.Filled.ChevronRight,
        contentDescription = null,
        tint = palette.textSecondary,
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranReadingJournalSheet(
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val snapshot by RecitationMilestoneTracker.journalState.collectAsState()
  var showClearConfirm by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    RecitationMilestoneTracker.currentJournalSnapshot(context)
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.cardSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.reels_journal_title),
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = palette.badgeBg
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = palette.goldAccent,
              modifier = Modifier.size(12.dp)
            )
            Text(
              text = stringResource(R.string.reels_journal_privacy_badge),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Medium,
              color = palette.textSecondary
            )
          }
        }
      }

      JournalTodayHeroCard(snapshot = snapshot, palette = palette)

      JournalWeekStripCard(snapshot = snapshot, palette = palette)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        JournalStatTile(
          label = stringResource(R.string.reels_journal_total_time),
          value = formatJournalDuration(snapshot.totalActiveSeconds),
          palette = palette,
          modifier = Modifier.weight(1f)
        )
        JournalStatTile(
          label = stringResource(R.string.reels_journal_active_days),
          value = "${snapshot.totalActiveDays}",
          palette = palette,
          modifier = Modifier.weight(1f)
        )
        JournalStatTile(
          label = stringResource(R.string.reels_journal_friday_time),
          value = formatJournalDuration(snapshot.fridayActiveSeconds),
          palette = palette,
          modifier = Modifier.weight(1f)
        )
      }

      JournalDailyGoalRow(
        selectedGoalMinutes = snapshot.dailyGoalMinutes,
        palette = palette,
        onSelectGoal = { minutes ->
          RecitationMilestoneTracker.setDailyGoalMinutes(context, minutes)
        }
      )

      Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
      ) {
        TextButton(
          enabled = snapshot.totalActiveSeconds > 0,
          onClick = { showClearConfirm = true }
        ) {
          Text(
            text = stringResource(R.string.reels_journal_clear_action),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (snapshot.totalActiveSeconds > 0) {
              palette.textSecondary
            } else {
              palette.textSecondary.copy(alpha = 0.45f)
            }
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      containerColor = palette.surfaceElevated,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = {
        Text(
          text = stringResource(R.string.reels_journal_clear_confirm_title),
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          text = stringResource(R.string.reels_journal_clear_confirm_body),
          fontSize = 13.5.sp,
          lineHeight = 19.sp
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showClearConfirm = false
            RecitationMilestoneTracker.clearReadingJournal(context)
            Toast.makeText(context, R.string.reels_journal_cleared_toast, Toast.LENGTH_SHORT).show()
          }
        ) {
          Text(
            text = stringResource(R.string.reels_journal_clear_confirm_btn),
            color = palette.emeraldAccent,
            fontWeight = FontWeight.SemiBold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) {
          Text(
            text = stringResource(R.string.reels_preview_cancel),
            color = palette.textSecondary
          )
        }
      }
    )
  }
}

@Composable
private fun JournalTodayHeroCard(
  snapshot: ReadingJournalSnapshot,
  palette: ReelsUiPalette
) {
  val todayFormatted = formatJournalDuration(snapshot.todaySeconds)
  val goalText = if (snapshot.isTodayGoalMet) {
    stringResource(R.string.reels_journal_goal_reached)
  } else {
    stringResource(
      R.string.reels_journal_goal_progress,
      todayFormatted,
      snapshot.dailyGoalMinutes
    )
  }
  val progressColor = if (snapshot.isTodayGoalMet) palette.goldAccent else palette.emeraldAccent

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.continueBg,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
      ) {
        Text(
          text = stringResource(R.string.reels_journal_today_label).uppercase(),
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.8.sp,
          color = palette.goldAccent
        )
        Text(
          text = todayFormatted,
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
      }
      LinearProgressIndicator(
        progress = { snapshot.todayGoalProgress },
        color = progressColor,
        trackColor = palette.cardSurface,
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(999.dp))
      )
      Text(
        text = goalText,
        fontSize = 12.sp,
        fontWeight = if (snapshot.isTodayGoalMet) FontWeight.SemiBold else FontWeight.Normal,
        color = if (snapshot.isTodayGoalMet) palette.goldAccent else palette.textSecondary
      )
    }
  }
}

@Composable
private fun JournalWeekStripCard(
  snapshot: ReadingJournalSnapshot,
  palette: ReelsUiPalette
) {
  val goalSeconds = snapshot.dailyGoalMinutes.coerceAtLeast(1) * 60
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.surfaceElevated,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        text = stringResource(R.string.reels_journal_this_week),
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textSecondary
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        snapshot.last7Days.forEach { day ->
          JournalDayColumn(
            day = day,
            goalSeconds = goalSeconds,
            palette = palette,
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  }
}

@Composable
private fun JournalDayColumn(
  day: JournalDaySummary,
  goalSeconds: Int,
  palette: ReelsUiPalette,
  modifier: Modifier = Modifier
) {
  val dotColor = when {
    day.activeSeconds >= goalSeconds -> palette.goldAccent
    day.activeSeconds > 0 -> palette.emeraldAccent
    else -> palette.textSecondary.copy(alpha = 0.24f)
  }
  val minutesLabel = when {
    day.activeSeconds <= 0 -> "—"
    day.activeSeconds < 60 -> "<1m"
    else -> "${day.activeSeconds / 60}m"
  }

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    Text(
      text = day.dayShortLabel,
      fontSize = 11.sp,
      fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
      color = if (day.isToday) palette.textPrimary else palette.textSecondary,
      maxLines = 1
    )
    Box(
      modifier = Modifier
        .size(if (day.isToday) 12.dp else 10.dp)
        .clip(CircleShape)
        .background(dotColor)
    )
    Text(
      text = minutesLabel,
      fontSize = 10.5.sp,
      color = if (day.activeSeconds > 0) palette.textPrimary else palette.textSecondary.copy(alpha = 0.6f),
      maxLines = 1
    )
  }
}

@Composable
private fun JournalStatTile(
  label: String,
  value: String,
  palette: ReelsUiPalette,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surfaceElevated,
    modifier = modifier
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      Text(
        text = value,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary,
        maxLines = 1
      )
      Text(
        text = label,
        fontSize = 11.sp,
        color = palette.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun JournalDailyGoalRow(
  selectedGoalMinutes: Int,
  palette: ReelsUiPalette,
  onSelectGoal: (Int) -> Unit
) {
  val selectedTextColor = if (palette.isDark) Color(0xFF062018) else Color.White
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.reels_journal_daily_goal_label),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      RecitationMilestoneTracker.DAILY_GOAL_OPTIONS_MINUTES.forEach { minutes ->
        val selected = minutes == selectedGoalMinutes
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (selected) palette.emeraldAccent else palette.surfaceElevated,
          border = if (selected) null else BorderStroke(1.dp, palette.cardStroke),
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onSelectGoal(minutes) }
        ) {
          Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = stringResource(R.string.reels_journal_goal_minutes, minutes),
              fontSize = 12.5.sp,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              color = if (selected) selectedTextColor else palette.textPrimary
            )
          }
        }
      }
    }
  }
}

private fun formatJournalDuration(seconds: Int): String {
  if (seconds <= 0) return "0m"
  return RecitationMilestoneTracker.formatDurationCompact(seconds)
}
