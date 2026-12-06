package com.hisnulmuslimdua.reels

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

private fun journalMilestoneGold(palette: ReelsUiPalette): Color =
  if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)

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
      val milestoneGold = journalMilestoneGold(palette)
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(palette.badgeBg)
          .border(
            0.8.dp,
            milestoneGold.copy(alpha = if (palette.isDark) 0.35f else 0.25f),
            CircleShape
          ),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.MenuBook,
          contentDescription = null,
          tint = milestoneGold,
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

@Composable
fun QuranReadingJournalSheet(
  surahs: List<ReelsSurahInfo> = emptyList(),
  onOpenKhatmahPlan: (() -> Unit)? = null,
  onOpenSurah: ((ReelsSurahInfo) -> Unit)? = null,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val snapshot by RecitationMilestoneTracker.journalState.collectAsState()
  val khatmahState by ReelsKhatmahStore.observe(context).collectAsState()
  val journeyRevision by ReelsQuranDays.revision.collectAsState()
  var showHasanat by remember { mutableStateOf(ReelsHasanat.isShown(context)) }
  var showMenu by remember { mutableStateOf(false) }
  var showGoalDialog by remember { mutableStateOf(false) }
  var showClearConfirm by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    RecitationMilestoneTracker.currentJournalSnapshot(context)
  }

  val surahsEver = remember(journeyRevision) { ReelsQuranDays.surahsEver(context).size }
  val hasJourney = snapshot.totalActiveSeconds > 0 || ReelsQuranDays.totalDays(context) > 0 || surahsEver > 0

  RecitationSheetOrPage(
    asPage = true,
    palette = palette,
    onDismiss = onDismiss,
    title = stringResource(R.string.reels_journal_title),
    actions = {
      Box {
        IconButton(onClick = { showMenu = true }, modifier = Modifier.size(40.dp)) {
          Icon(Icons.Filled.MoreVert, contentDescription = "Journey options", tint = palette.textPrimary)
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
          DropdownMenuItem(
            text = { Text("Daily Goal (${snapshot.dailyGoalMinutes}m)") },
            onClick = {
              showMenu = false
              showGoalDialog = true
            }
          )
          DropdownMenuItem(
            text = { Text(if (showHasanat) "Hide Hasanat Estimate" else "Show Hasanat Estimate") },
            onClick = {
              showMenu = false
              val next = !showHasanat
              showHasanat = next
              ReelsHasanat.setShown(context, next)
            }
          )
          DropdownMenuItem(
            text = {
              Text(
                stringResource(R.string.reels_journal_clear_action),
                color = if (hasJourney) palette.textPrimary else palette.textSecondary.copy(alpha = 0.45f)
              )
            },
            enabled = hasJourney,
            onClick = {
              showMenu = false
              showClearConfirm = true
            }
          )
        }
      }
    }
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(top = 6.dp, bottom = 16.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (palette.isDark) palette.cardSurface else palette.badgeBg
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = palette.iconNeutral,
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

      JournalTodayHeroCard(snapshot = snapshot, palette = palette)

      val surahNames = remember(surahs) { surahs.associate { it.number to it.name } }
      val weekStory = remember(snapshot, journeyRevision, surahNames, showHasanat) {
        journeyWeekStory(context, snapshot, surahNames, ::formatJournalDuration, showHasanat = showHasanat)
      }
      Text(text = weekStory, fontSize = 14.sp, lineHeight = 20.sp, color = palette.textPrimary)

      // Days with the Qur'an
      JourneyHeader("Days with the Qur’an", palette)
      JourneyCard(palette) {
        JourneyMonthCalendar(palette, surahNames = surahNames)
        val best = remember(journeyRevision) { ReelsQuranDays.bestMonth(context) }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          JournalStatColumn("This Month", "${ReelsQuranDays.daysThisMonth(context)}", palette, Modifier.weight(1f))
          JournalStatColumn("All Time", "${ReelsQuranDays.totalDays(context)}", palette, Modifier.weight(1f))
          best?.let { JournalStatColumn("Best · ${it.first}", "${it.second}", palette, Modifier.weight(1f)) }
        }
      }
      JourneyFooter(ReelsMotivation.CONSISTENCY_HADITH, palette)

      // This month's recap
      JourneyHeader("This Month’s Recap", palette)
      JourneyCard(palette) { JourneyMonthlyRecap(palette) }
      val monthPrefix = remember { ReelsKhatmahPlanEngine.formatDateKey(java.util.Calendar.getInstance()).take(7) }
      val keptThisMonth = remember(journeyRevision) { ReelsQuranDays.keptAyahs(context, monthPrefix) }
      JourneyFooter(
        if (keptThisMonth.isEmpty()) {
          "The ayah you pick in “Which ayah stayed with you?” after a reading block appears here."
        } else {
          "“Whoever guides to good gets a reward like the one who does it” · Muslim 1893"
        },
        palette
      )

      // Khatmah path
      val surahsByNum = remember(surahs) { surahs.associateBy { it.number } }
      val daySnap = remember(khatmahState, surahsByNum) {
        ReelsKhatmahStore.buildSnapshot(
          context = context,
          surahNameForPage = { pg ->
            val sNum = ReelsQuranRepository.quranInfo.getSuraOnPage(
              pg.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
            )
            surahsByNum[sNum]?.name ?: "Surah $sNum"
          }
        )
      }
      JourneyHeader("Khatmah Path", palette)
      JourneyCard(palette) {
        JourneyKhatmahPath(daySnap, palette) {
          onOpenKhatmahPlan?.invoke()
        }
      }

      // Surah map
      JourneyHeader("Surah Map · $surahsEver of 114", palette)
      JourneyCard(palette) {
        JourneySurahMap(palette, surahs = surahs, onOpenSurah = onOpenSurah)
      }
      JourneyFooter("A surah lights up when you read or listen to it. Tap any surah to open it.", palette)

      // Hasanat (controlled from the top-bar menu)
      if (showHasanat) {
        JourneyHeader("Hasanat · Reading Plan pages", palette)
        JourneyCard(palette) {
          JourneyHasanat(palette) { label, value, modifier -> JournalStatColumn(label, value, palette, modifier) }
        }
        JourneyFooter(
          "${ReelsHasanat.HADITH_TEXT} · ${ReelsHasanat.HADITH_REFERENCE}. An estimate (≈) from the letters you read; the reward is Allah’s, and He multiplies it for whom He wills.",
          palette
        )
      }

      // Time
      JournalWeekStripCard(snapshot = snapshot, palette = palette)

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
        border = BorderStroke(0.8.dp, palette.cardStroke),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          JournalStatColumn(
            label = stringResource(R.string.reels_journal_total_time),
            value = formatJournalDuration(snapshot.totalActiveSeconds),
            palette = palette,
            modifier = Modifier.weight(1f)
          )
          Box(
            modifier = Modifier
              .width(0.8.dp)
              .height(28.dp)
              .background(palette.rowDivider)
          )
          JournalStatColumn(
            label = stringResource(R.string.reels_journal_friday_time),
            value = formatJournalDuration(snapshot.fridayActiveSeconds),
            palette = palette,
            modifier = Modifier.weight(1f)
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }

  if (showGoalDialog) {
    AlertDialog(
      onDismissRequest = { showGoalDialog = false },
      containerColor = palette.surfaceElevated,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = { Text("Gentle Daily Goal", fontWeight = FontWeight.Bold) },
      text = {
        JournalDailyGoalRow(
          selectedGoalMinutes = snapshot.dailyGoalMinutes,
          palette = palette,
          onSelectGoal = { minutes ->
            RecitationMilestoneTracker.setDailyGoalMinutes(context, minutes)
            showGoalDialog = false
          }
        )
      },
      confirmButton = {
        TextButton(onClick = { showGoalDialog = false }) {
          Text(stringResource(R.string.reels_about_close), color = palette.emeraldAccent, fontWeight = FontWeight.SemiBold)
        }
      }
    )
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
            ReelsQuranDays.clearJourney(context)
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
  val goalText = when {
    snapshot.isTodayGoalMet -> stringResource(R.string.reels_journal_goal_reached)
    snapshot.todaySeconds <= 0 -> "Ready when you are · ${snapshot.dailyGoalMinutes}m daily goal"
    else -> stringResource(
      R.string.reels_journal_goal_progress,
      todayFormatted,
      snapshot.dailyGoalMinutes
    )
  }
  val milestoneGold = journalMilestoneGold(palette)
  val progressColor = if (snapshot.isTodayGoalMet) {
    milestoneGold
  } else {
    if (palette.isDark) palette.sliderTrackActive else palette.emeraldAccent
  }
  val clampedProgress = snapshot.todayGoalProgress.coerceIn(0f, 1f)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (palette.isDark) palette.cardSurface else palette.continueBg,
    border = BorderStroke(
      0.8.dp,
      if (palette.isDark) palette.cardStroke else palette.continueStroke
    ),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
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
          color = if (snapshot.isTodayGoalMet) milestoneGold else palette.textSecondary
        )
        Text(
          text = todayFormatted,
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(if (palette.isDark) palette.surfaceElevated else palette.cardSurface)
      ) {
        if (clampedProgress > 0f) {
          Box(
            modifier = Modifier
              .fillMaxWidth(clampedProgress)
              .fillMaxHeight()
              .clip(RoundedCornerShape(999.dp))
              .background(progressColor)
          )
        }
      }
      Text(
        text = goalText,
        fontSize = 12.sp,
        fontWeight = if (snapshot.isTodayGoalMet) FontWeight.SemiBold else FontWeight.Normal,
        color = if (snapshot.isTodayGoalMet) milestoneGold else palette.textSecondary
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
    color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
    border = BorderStroke(0.8.dp, palette.cardStroke),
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
    day.activeSeconds >= goalSeconds -> journalMilestoneGold(palette)
    day.activeSeconds > 0 -> if (palette.isDark) palette.sliderTrackActive else palette.emeraldAccent.copy(alpha = 0.55f)
    else -> if (palette.isDark) palette.cardStroke else palette.textSecondary.copy(alpha = 0.24f)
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
private fun JournalStatColumn(
  label: String,
  value: String,
  palette: ReelsUiPalette,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier.padding(horizontal = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    Text(
      text = value,
      fontSize = 16.sp,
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

@Composable
private fun JournalDailyGoalRow(
  selectedGoalMinutes: Int,
  palette: ReelsUiPalette,
  onSelectGoal: (Int) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.reels_journal_daily_goal_label),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
      border = BorderStroke(0.8.dp, palette.cardStroke)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        RecitationMilestoneTracker.DAILY_GOAL_OPTIONS_MINUTES.forEach { minutes ->
          val selected = minutes == selectedGoalMinutes
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (selected) palette.accentFill else Color.Transparent,
            border = if (selected && palette.isDark) {
              BorderStroke(0.8.dp, palette.activeBorder)
            } else {
              null
            },
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .clickable { onSelectGoal(minutes) }
          ) {
            Box(
              modifier = Modifier.padding(vertical = 9.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = stringResource(R.string.reels_journal_goal_minutes, minutes),
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) palette.onAccentFill else palette.textSecondary
              )
            }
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
