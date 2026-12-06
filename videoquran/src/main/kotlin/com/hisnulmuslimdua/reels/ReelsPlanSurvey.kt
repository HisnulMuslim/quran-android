package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.ceil

/**
 * "Before your Reading Plan": four one-tap questions (why, current habit, how you read, when and
 * how long) that suggest a pace the user can keep, and an optional intention (niyyah) that the
 * app shows back on the plan card and the day-complete sheet. Answers stay on the device.
 * "Set it up myself" opens the existing form. iOS: VQPlanSurvey.
 */

internal enum class SurveyWhy(val label: String, val intentionHint: String) {
  KHATMAH("Complete a Khatmah", "e.g. To read the whole Qur’an, cover to cover"),
  HABIT("Make reading a daily habit", "e.g. So the Qur’an is part of every day"),
  RAMADAN("Prepare for Ramadan", "e.g. To enter Ramadan close to the Qur’an"),
  RECONNECT("Reconnect after a long break", "e.g. To come back to the Qur’an"),
  OTHER("Something else", "Why are you starting? (optional)")
}

/** How often the user reads now; caps the suggested pages a day so the start stays gentle. */
internal enum class SurveyHabit(val label: String, val maxPagesPerDay: Int) {
  DAILY("Daily", Int.MAX_VALUE),
  FEW_A_WEEK("A few times a week", 10),
  RARELY("Rarely", 5),
  FRESH("Starting fresh", 2)
}

/** Approximate minutes a Mushaf page takes; always shown to the user as an estimate (~). */
internal enum class SurveyReading(val label: String, val minutesPerPage: Double) {
  FLUENT("Arabic, fluently", 1.5),
  SLOW("Arabic, slowly", 3.0),
  TRANSLATION("Mostly with translation", 4.0),
  LISTENING("Mostly listening", 1.5)
}

internal data class PlanSurveyAnswers(
  val why: SurveyWhy? = null,
  val habit: SurveyHabit? = null,
  val reading: SurveyReading? = null,
  val style: KhatmahScheduleStyle? = null,
  val minutes: Int? = null
)

internal data class PlanSurveyResult(
  val pace: KhatmahPace,
  val style: KhatmahScheduleStyle,
  /** Set for TARGET_DATE (finish before Ramadan). */
  val targetEndDateKey: String,
  val pagesPerDay: Int,
  val minutesPerDay: Int,
  val finishDateKey: String,
  /** Ladder steps for "Lighter" / "A bit more"; null at either end. */
  val lighterIndex: Int?,
  val heavierIndex: Int?,
  val note: String?
)

internal object ReelsPlanSurvey {
  /** Lightest to heaviest; "Lighter" and "A bit more" step along it. */
  val ladder = listOf(
    KhatmahPace.ONE_PAGE_DAILY,
    KhatmahPace.TWO_PAGES_DAILY,
    KhatmahPace.YEAR_ROUND_120,
    KhatmahPace.STEADY_60,
    KhatmahPace.MONTHLY_30
  )

  val minuteChoices = listOf(5, 10, 20, 30)

  fun recommend(
    answers: PlanSurveyAnswers,
    ladderOverride: Int? = null,
    now: Calendar = Calendar.getInstance()
  ): PlanSurveyResult {
    val reading = answers.reading ?: SurveyReading.SLOW
    val style = answers.style ?: KhatmahScheduleStyle.FIVE_SALAH
    val minutes = answers.minutes ?: 10
    val budget = (minutes / reading.minutesPerPage).toInt()
    var cap = (answers.habit ?: SurveyHabit.FEW_A_WEEK).maxPagesPerDay
    if (answers.why == SurveyWhy.RECONNECT) cap = minOf(cap, 5)
    val limit = minOf(budget, cap).coerceAtLeast(1)
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)

    fun ladderResult(index: Int, note: String?): PlanSurveyResult {
      val i = index.coerceIn(0, ladder.lastIndex)
      val pace = ladder[i]
      val days = ceil(ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES / pace.pagesPerDay.toDouble()).toInt()
      return PlanSurveyResult(
        pace = pace,
        style = style,
        targetEndDateKey = "",
        pagesPerDay = pace.pagesPerDay,
        minutesPerDay = ceil(pace.pagesPerDay * reading.minutesPerPage).toInt(),
        finishDateKey = ReelsHijriCalendar.addDaysToDateKey(todayKey, days - 1),
        lighterIndex = (i - 1).takeIf { it >= 0 },
        heavierIndex = (i + 1).takeIf { it <= ladder.lastIndex },
        note = note
      )
    }

    if (ladderOverride != null) return ladderResult(ladderOverride, null)
    val fitting = ladder.indexOfLast { it.pagesPerDay <= limit }.coerceAtLeast(0)

    if (answers.why == SurveyWhy.RAMADAN) {
      val target = dayBeforeNextRamadan(now)
      val days = ReelsHijriCalendar.daysBetweenDateKeys(todayKey, target) + 1
      if (days >= 7) {
        val required = ceil(ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES / days.toDouble()).toInt()
        if (required <= limit) {
          return PlanSurveyResult(
            pace = KhatmahPace.TARGET_DATE,
            style = style,
            targetEndDateKey = target,
            pagesPerDay = required,
            minutesPerDay = ceil(required * reading.minutesPerPage).toInt(),
            finishDateKey = target,
            lighterIndex = ladder.indexOfLast { it.pagesPerDay < required }.takeIf { it >= 0 },
            heavierIndex = ladder.indexOfFirst { it.pagesPerDay > required }.takeIf { it >= 0 },
            note = "Finishes the day before Ramadan begins (approx.)."
          )
        }
        return ladderResult(
          fitting,
          "Finishing before Ramadan would take ~$required pages a day. This starts gentler; you can choose “A bit more”."
        )
      }
    }
    return ladderResult(fitting, null)
  }

  private fun dayBeforeNextRamadan(now: Calendar): String {
    val h = ReelsHijriCalendar.gregorianToHijri(
      year = now.get(Calendar.YEAR),
      month1Based = now.get(Calendar.MONTH) + 1,
      day = now.get(Calendar.DAY_OF_MONTH)
    )
    val year = if (h.month1Based < 9) h.year else h.year + 1
    val firstOfRamadan = ReelsHijriCalendar.hijriToGregorianDateKey(year, 9, 1)
    return ReelsHijriCalendar.addDaysToDateKey(firstOfRamadan, -1)
  }

  fun planLine(result: PlanSurveyResult): String {
    if (result.style == KhatmahScheduleStyle.SINGLE_DAILY) {
      val n = result.pagesPerDay
      return if (result.pace == KhatmahPace.TARGET_DATE) "~$n pages a day, in one sitting"
      else if (n == 1) "1 page a day, in one sitting" else "$n pages a day, in one sitting"
    }
    return when (result.pace) {
      KhatmahPace.MONTHLY_30 -> "4 pages after each Salah"
      KhatmahPace.STEADY_60 -> "2 pages after each Salah"
      KhatmahPace.YEAR_ROUND_120 -> "1 page after each Salah"
      KhatmahPace.TWO_PAGES_DAILY -> "1 page after Fajr & Dhuhr"
      KhatmahPace.ONE_PAGE_DAILY -> "1 page after Fajr"
      KhatmahPace.TARGET_DATE -> "~${result.pagesPerDay} pages a day, across the five Salah"
    }
  }

  fun finishLabel(dateKey: String): String {
    val (y, m, _) = ReelsHijriCalendar.parseDateKey(dateKey) ?: return ""
    return "${ReelsHijriCalendar.gregorianMonthName(m)} $y"
  }
}

/** The intention written before a plan, kept per plan on the device. */
internal object ReelsPlanIntention {
  private const val PREFS = "reels_plan_intention"

  fun get(context: Context, planId: String): String? =
    planId.takeIf { it.isNotBlank() }?.let {
      context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(it, null)?.takeIf { text -> text.isNotBlank() }
    }

  fun set(context: Context, planId: String, text: String) {
    if (planId.isBlank()) return
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
    if (text.isBlank()) prefs.remove(planId) else prefs.putString(planId, text.trim())
    prefs.apply()
  }

  /** The active plan's intention, if it has one. */
  fun active(context: Context): String? = get(context, ReelsKhatmahStore.getState(context).planId)
}

/**
 * The survey, shown in the Reading Plan page before the setup form. [onStart] creates the plan with
 * the suggestion; [onAdjust] opens the form prefilled (or blank, for "Set it up myself").
 */
@Composable
internal fun ReelsPlanSurveyFlow(
  palette: ReelsUiPalette,
  onStart: (PlanSurveyResult, String) -> Unit,
  onAdjust: (PlanSurveyResult?, String) -> Unit
) {
  var step by remember { mutableStateOf(0) }
  var answers by remember { mutableStateOf(PlanSurveyAnswers()) }
  var ladderOverride by remember { mutableStateOf<Int?>(null) }
  var intention by rememberSaveable { mutableStateOf("") }
  val gold = reelsGoldText(palette)

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    if (step < 4) {
      // Progress: four segments.
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        repeat(4) { i ->
          Box(
            modifier = Modifier
              .weight(1f)
              .height(4.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(if (i <= step) palette.emeraldAccent else palette.cardStroke)
          )
        }
      }
    }

    when (step) {
      0 -> SurveyQuestion(palette, "What brings you to the Qur’an?", null) {
        SurveyWhy.entries.forEach { why ->
          SurveyOption(palette, why.label, answers.why == why) {
            answers = answers.copy(why = why)
            step = 1
          }
        }
      }
      1 -> SurveyQuestion(palette, "How often do you read now?", "No judgment, this just sets a gentle start.") {
        SurveyHabit.entries.forEach { habit ->
          SurveyOption(palette, habit.label, answers.habit == habit) {
            answers = answers.copy(habit = habit)
            step = 2
          }
        }
      }
      2 -> SurveyQuestion(palette, "How do you read?", null) {
        SurveyReading.entries.forEach { reading ->
          SurveyOption(palette, reading.label, answers.reading == reading) {
            answers = answers.copy(reading = reading)
            step = 3
          }
        }
      }
      3 -> SurveyQuestion(palette, "When, and for how long?", null) {
        SurveyOption(palette, "After each Salah", answers.style == KhatmahScheduleStyle.FIVE_SALAH) {
          answers = answers.copy(style = KhatmahScheduleStyle.FIVE_SALAH)
        }
        SurveyOption(palette, "Once a day", answers.style == KhatmahScheduleStyle.SINGLE_DAILY) {
          answers = answers.copy(style = KhatmahScheduleStyle.SINGLE_DAILY)
        }
        Text("Minutes a day", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary, modifier = Modifier.padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          ReelsPlanSurvey.minuteChoices.forEach { m ->
            val selected = answers.minutes == m
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) palette.accentFill else palette.cardSurface,
              border = BorderStroke(1.dp, if (selected) palette.activeBorder else palette.cardStroke),
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable { answers = answers.copy(minutes = m) }
            ) {
              Text(
                text = if (m == 30) "30+" else "$m",
                color = if (selected) palette.onAccentFill else palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 12.dp)
              )
            }
          }
        }
        val ready = answers.style != null && answers.minutes != null
        SurveyPrimaryButton(palette, "See my plan", enabled = ready) {
          ladderOverride = null
          step = 4
        }
      }
      else -> {
        val result = remember(answers, ladderOverride) { ReelsPlanSurvey.recommend(answers, ladderOverride) }
        Text("Your plan", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.cardSurface,
          border = BorderStroke(0.8.dp, palette.cardStroke),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(ReelsPlanSurvey.planLine(result), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Text(
              "~${result.minutesPerDay} min a day · Khatmah by ~${ReelsPlanSurvey.finishLabel(result.finishDateKey)}",
              fontSize = 13.sp,
              color = palette.textSecondary
            )
            result.note?.let { Text(it, fontSize = 12.sp, color = gold) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
              SurveyChip(palette, "Lighter", enabled = result.lighterIndex != null) {
                result.lighterIndex?.let { ladderOverride = it }
              }
              SurveyChip(palette, "A bit more", enabled = result.heavierIndex != null) {
                result.heavierIndex?.let { ladderOverride = it }
              }
            }
          }
        }
        Text(
          ReelsQuranDays.CONSISTENCY_HADITH,
          fontSize = 12.5.sp,
          fontStyle = FontStyle.Italic,
          color = palette.textSecondary
        )
        Text("Your intention (optional)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
        OutlinedTextField(
          value = intention,
          onValueChange = { if (it.length <= 90) intention = it },
          placeholder = {
            Text((answers.why ?: SurveyWhy.OTHER).intentionHint, color = palette.textSecondary.copy(alpha = 0.7f), fontSize = 13.sp)
          },
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedBorderColor = palette.activeBorder,
            unfocusedBorderColor = palette.cardStroke,
            cursorColor = palette.emeraldAccent
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        Text(
          "We’ll show it to you on the plan card and when you finish a day. It stays on this phone.",
          fontSize = 11.5.sp,
          color = palette.textSecondary
        )
        SurveyPrimaryButton(palette, "Start Reading Plan", enabled = true) { onStart(result, intention) }
        Text(
          text = "Adjust details (start page, name, Salah times)",
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.emeraldAccent,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onAdjust(result, intention) }
            .padding(vertical = 8.dp)
        )
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      if (step > 0) {
        Text(
          text = "‹ Back",
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { step -= 1 }
            .padding(8.dp)
        )
      }
      Box(modifier = Modifier.weight(1f))
      Text(
        text = "Set it up myself ›",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textSecondary,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable { onAdjust(null, intention) }
          .padding(8.dp)
      )
    }
  }
}

@Composable
private fun SurveyQuestion(palette: ReelsUiPalette, title: String, note: String?, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
    note?.let { Text(it, fontSize = 13.sp, color = palette.textSecondary) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) { content() }
  }
}

@Composable
private fun SurveyOption(palette: ReelsUiPalette, label: String, selected: Boolean, onClick: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.cardSurface,
    border = BorderStroke(if (selected) 1.5.dp else 0.8.dp, if (selected) palette.emeraldAccent else palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, modifier = Modifier.weight(1f))
      if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = palette.emeraldAccent, modifier = Modifier.size(18.dp))
    }
  }
}

@Composable
private fun SurveyPrimaryButton(palette: ReelsUiPalette, text: String, enabled: Boolean, onClick: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (enabled) palette.accentFill else palette.cardStroke,
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 4.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(enabled = enabled, onClick = onClick)
  ) {
    Text(
      text = text,
      color = if (enabled) palette.onAccentFill else palette.textSecondary,
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(vertical = 13.dp)
    )
  }
}

@Composable
private fun SurveyChip(palette: ReelsUiPalette, text: String, enabled: Boolean, onClick: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = Color.Transparent,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier
      .clip(RoundedCornerShape(999.dp))
      .clickable(enabled = enabled, onClick = onClick)
  ) {
    Text(
      text = text,
      color = if (enabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.5f),
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
    )
  }
}
