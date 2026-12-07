package com.hisnulmuslimdua.reels

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.icu.util.IslamicCalendar
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.temporal.ChronoField
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.ceil
import org.json.JSONArray
import org.json.JSONObject

enum class KhatmahScheduleStyle(val key: String) {
  FIVE_SALAH("five_salah"),
  SINGLE_DAILY("single_daily");

  companion object {
    fun fromKey(key: String?): KhatmahScheduleStyle =
      entries.firstOrNull { it.key == key } ?: FIVE_SALAH
  }
}

enum class KhatmahPace(
  val key: String,
  val pagesPerSalah: Int,
  val pagesPerDay: Int,
  val approxDays: Int
) {
  MONTHLY_30("monthly_30", 4, 20, 30),
  STEADY_60("steady_60", 2, 10, 60),
  YEAR_ROUND_120("year_round_120", 1, 5, 120),
  /** Gentle paces for beginners: a page or two a day; the daily pages go to the first Salahs. */
  TWO_PAGES_DAILY("daily_2", 0, 2, 302),
  ONE_PAGE_DAILY("daily_1", 0, 1, 604),
  TARGET_DATE("target_date", 4, 20, 30);

  val isGentle: Boolean get() = this == TWO_PAGES_DAILY || this == ONE_PAGE_DAILY

  /**
   * The Salahs a new gentle plan reads after, until the user picks others: Fajr for 1 page,
   * Fajr & Maghrib for 2 (morning and evening, usually at home; Dhuhr often falls at work).
   */
  val defaultSalahs: List<PrayerSlot>
    get() = when (this) {
      ONE_PAGE_DAILY -> listOf(PrayerSlot.FAJR)
      TWO_PAGES_DAILY -> listOf(PrayerSlot.FAJR, PrayerSlot.MAGHRIB)
      else -> PrayerSlot.entries.toList()
    }

  /**
   * The Salahs to read after for this pace from the user's picks (in tap order): the latest
   * [pagesPerDay] picks, topped up from the defaults, in prayer order. All five for other paces.
   */
  fun resolveSalahs(picks: List<PrayerSlot>): List<PrayerSlot> {
    if (!isGentle) return PrayerSlot.entries.toList()
    val chosen = mutableListOf<PrayerSlot>()
    for (slot in picks.asReversed()) if (slot !in chosen && chosen.size < pagesPerDay) chosen += slot
    for (slot in defaultSalahs) if (slot !in chosen && chosen.size < pagesPerDay) chosen += slot
    return PrayerSlot.entries.filter { it in chosen }
  }

  companion object {
    fun fromKey(key: String?): KhatmahPace =
      entries.firstOrNull { it.key == key } ?: MONTHLY_30
  }
}

data class HijriDate(
  val year: Int,
  val month1Based: Int,
  val day: Int
)

object ReelsHijriCalendar {
  private val HIJRI_MONTHS = arrayOf(
    "Muharram",
    "Safar",
    "Rabi' I",
    "Rabi' II",
    "Jumada I",
    "Jumada II",
    "Rajab",
    "Sha'ban",
    "Ramadan",
    "Shawwal",
    "Dhul Qi'dah",
    "Dhul Hijjah"
  )

  private val GREGORIAN_MONTHS = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
  )

  private val GREGORIAN_FULL_MONTHS = arrayOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
  )

  private fun canUseJavaTimeHijrah(): Boolean =
    Build.VERSION.SDK_INT == 0 || Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

  fun gregorianToJulianDay(year: Int, month1Based: Int, day: Int): Int {
    val a = (14 - month1Based) / 12
    val y = year + 4800 - a
    val m = month1Based + 12 * a - 3
    return day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
  }

  fun julianDayToGregorian(jd: Int): Triple<Int, Int, Int> {
    var l = jd + 68569
    val n = (4 * l) / 146097
    l -= (146097 * n + 3) / 4
    val i = (4000 * (l + 1)) / 1461001
    l = l - (1461 * i) / 4 + 31
    val j = (80 * l) / 2447
    val d = l - (2447 * j) / 80
    l = j / 11
    val m = j + 2 - 12 * l
    val y = 100 * (n - 49) + i + l
    return Triple(y, m, d)
  }

  @SuppressLint("NewApi")
  fun gregorianToHijri(year: Int, month1Based: Int, day: Int): HijriDate {
    if (canUseJavaTimeHijrah()) {
      try {
        val gDate = LocalDate.of(year, month1Based, day)
        val hDate = HijrahChronology.INSTANCE.date(gDate)
        return HijriDate(
          year = hDate.get(ChronoField.YEAR),
          month1Based = hDate.get(ChronoField.MONTH_OF_YEAR).coerceIn(1, 12),
          day = hDate.get(ChronoField.DAY_OF_MONTH).coerceIn(1, 30)
        )
      } catch (_: Throwable) {
        // Fall through to ICU or tabular fallback
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      try {
        val cal = IslamicCalendar().apply {
          calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        }
        val gCal = java.util.GregorianCalendar(year, month1Based - 1, day, 12, 0, 0)
        cal.timeInMillis = gCal.timeInMillis
        return HijriDate(
          year = cal.get(android.icu.util.Calendar.YEAR),
          month1Based = (cal.get(android.icu.util.Calendar.MONTH) + 1).coerceIn(1, 12),
          day = cal.get(android.icu.util.Calendar.DAY_OF_MONTH).coerceIn(1, 30)
        )
      } catch (_: Throwable) {
        // Fall through to tabular fallback
      }
    }
    return tabularGregorianToHijri(year, month1Based, day)
  }

  @SuppressLint("NewApi")
  fun hijriToGregorianDateKey(hYear: Int, hMonth1Based: Int, hDay: Int): String {
    val safeMonth = hMonth1Based.coerceIn(1, 12)
    val safeDay = hDay.coerceIn(1, hijriMonthLength(hYear, safeMonth))
    if (canUseJavaTimeHijrah()) {
      try {
        val hDate = HijrahChronology.INSTANCE.date(hYear, safeMonth, safeDay)
        val gDate = LocalDate.from(hDate)
        return String.format(Locale.US, "%04d-%02d-%02d", gDate.year, gDate.monthValue, gDate.dayOfMonth)
      } catch (_: Throwable) {
        // Fall through to ICU or tabular fallback
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      try {
        val cal = IslamicCalendar().apply {
          calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        }
        cal.set(hYear, safeMonth - 1, safeDay)
        val gCal = java.util.GregorianCalendar()
        gCal.timeInMillis = cal.timeInMillis
        return String.format(
          Locale.US,
          "%04d-%02d-%02d",
          gCal.get(Calendar.YEAR),
          gCal.get(Calendar.MONTH) + 1,
          gCal.get(Calendar.DAY_OF_MONTH)
        )
      } catch (_: Throwable) {
        // Fall through to tabular fallback
      }
    }
    return tabularHijriToGregorianDateKey(hYear, safeMonth, safeDay)
  }

  @SuppressLint("NewApi")
  fun hijriMonthLength(hYear: Int, hMonth1Based: Int): Int {
    val safeMonth = hMonth1Based.coerceIn(1, 12)
    if (canUseJavaTimeHijrah()) {
      try {
        return HijrahChronology.INSTANCE.date(hYear, safeMonth, 1).lengthOfMonth()
      } catch (_: Throwable) {
        // Fall through
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      try {
        val cal = IslamicCalendar().apply {
          calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        }
        cal.set(hYear, safeMonth - 1, 1)
        return cal.getActualMaximum(android.icu.util.Calendar.DAY_OF_MONTH)
      } catch (_: Throwable) {
        // Fall through
      }
    }
    return if (safeMonth % 2 == 1 || (safeMonth == 12 && ((11 * hYear + 14) % 30) < 11)) 30 else 29
  }

  fun hijriMonthName(hMonth1Based: Int): String =
    HIJRI_MONTHS.getOrElse(hMonth1Based - 1) { "M$hMonth1Based" }

  fun gregorianMonthName(month1Based: Int, full: Boolean = false): String =
    (if (full) GREGORIAN_FULL_MONTHS else GREGORIAN_MONTHS).getOrElse(month1Based - 1) { "$month1Based" }

  fun gregorianMonthLength(year: Int, month1Based: Int): Int = when (month1Based) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
    else -> 30
  }

  fun firstDayOfWeekForGregorianMonth(year: Int, month1Based: Int): Int =
    ((gregorianToJulianDay(year, month1Based, 1) + 1) % 7 + 7) % 7

  fun firstDayOfWeekForHijriMonth(hYear: Int, hMonth1Based: Int): Int {
    val firstKey = hijriToGregorianDateKey(hYear, hMonth1Based, 1)
    val (y, m, d) = parseDateKey(firstKey) ?: return 0
    return ((gregorianToJulianDay(y, m, d) + 1) % 7 + 7) % 7
  }

  private fun tabularGregorianToHijri(year: Int, month1Based: Int, day: Int): HijriDate {
    val jd = gregorianToJulianDay(year, month1Based, day)
    var l = jd - 1948440 + 10632
    val n = (l - 1) / 10631
    l = l - 10631 * n + 354
    val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
    l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
    val hMonth = (24 * l) / 709
    val hDay = l - (709 * hMonth) / 24
    val hYear = 30 * n + j - 30
    return HijriDate(hYear, hMonth.coerceIn(1, 12), hDay.coerceIn(1, 30))
  }

  private fun tabularHijriToGregorianDateKey(hYear: Int, hMonth1Based: Int, hDay: Int): String {
    val jd = (11 * hYear + 3) / 30 + 354 * hYear + 30 * hMonth1Based -
      (hMonth1Based - 1) / 2 + hDay + 1948440 - 385
    val (y, m, d) = julianDayToGregorian(jd)
    return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
  }

  fun parseDateKey(dateKey: String): Triple<Int, Int, Int>? {
    val parts = dateKey.trim().split('-')
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    val d = parts[2].toIntOrNull()?.takeIf { it in 1..31 } ?: return null
    return Triple(y, m, d)
  }

  fun addDaysToDateKey(dateKey: String, daysToAdd: Int): String {
    val (y, m, d) = parseDateKey(dateKey) ?: return dateKey
    val jd = gregorianToJulianDay(y, m, d) + daysToAdd
    val (ny, nm, nd) = julianDayToGregorian(jd)
    return String.format(Locale.US, "%04d-%02d-%02d", ny, nm, nd)
  }

  fun daysBetweenDateKeys(startKey: String, endKey: String): Int {
    val s = parseDateKey(startKey) ?: return 0
    val e = parseDateKey(endKey) ?: return 0
    return gregorianToJulianDay(e.first, e.second, e.third) -
      gregorianToJulianDay(s.first, s.second, s.third)
  }

  fun nextEndOfRamadanDateKey(now: Calendar = Calendar.getInstance()): String {
    val h = gregorianToHijri(
      year = now.get(Calendar.YEAR),
      month1Based = now.get(Calendar.MONTH) + 1,
      day = now.get(Calendar.DAY_OF_MONTH)
    )
    val targetYear = if (h.month1Based < 9 || (h.month1Based == 9 && h.day <= 29)) h.year else h.year + 1
    return hijriToGregorianDateKey(targetYear, 9, 29)
  }

  fun formatTentativeFinishLabel(dateKey: String): String {
    val (y, m, d) = parseDateKey(dateKey) ?: return ""
    val h = gregorianToHijri(y, m, d)
    val hijriMonth = HIJRI_MONTHS.getOrElse(h.month1Based - 1) { "M${h.month1Based}" }
    val gregMonth = GREGORIAN_MONTHS.getOrElse(m - 1) { "$m" }
    return "~${h.day} $hijriMonth ($gregMonth $d)"
  }
}

data class KhatmahBlock(
  val slotIndex: Int,
  val prayerSlot: PrayerSlot?,
  val startPage: Int,
  val endPage: Int,
  val isCompleted: Boolean,
  val adhanMinutes: Int?,
  val reminderMinutes: Int?,
  val surahSpanLabel: String,
  val resumePage: Int = startPage,
  val completedAtMillis: Long? = null
) {
  val pageCount: Int get() = (endPage - startPage + 1).coerceAtLeast(1)
  val remainingPageCount: Int get() = if (isCompleted) 0 else (endPage - resumePage + 1).coerceAtLeast(1)
  /** Ticking this block reaches page 604 and completes the Khatmah. */
  val finishesKhatmah: Boolean get() = endPage >= ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES
  fun containsPage(page: Int): Boolean = page in startPage..endPage
}

data class SavedKhatmahPlan(
  val id: String,
  val name: String,
  val pace: KhatmahPace,
  val scheduleStyle: KhatmahScheduleStyle,
  val currentPage: Int,
  val dayStartPage: Int,
  val activeDateKey: String,
  val dayCompletedAll: Boolean,
  val completedKhatmahCount: Int,
  val justCompletedKhatmah: Boolean,
  val isPaused: Boolean,
  val completedBlockTimestamps: Map<Int, Long> = emptyMap(),
  val createdAtMillis: Long = 0L,
  val completedAtMillis: Long? = null,
  val targetEndDateKey: String = "",
  /** Gentle paces after each Salah: the Salahs read after; null (plans saved before) keeps Fajr (& Dhuhr). */
  val salahs: List<PrayerSlot>? = null,
  /**
   * Days (date keys) the whole day's portion was read at the current pace; reset when the pace
   * changes. Drives the gentle "A bit more?" step-up on Today.
   */
  val paceFullDays: List<String> = emptyList(),
  /** A step up accepted on Today: the next ladder pace, applied when the next day starts. */
  val pendingPace: KhatmahPace? = null,
  /** "Not now" on the step-up: ask again on or after this date key. */
  val stepUpSnoozedUntil: String = ""
)

data class KhatmahPlanState(
  val isActive: Boolean = false,
  val pace: KhatmahPace = KhatmahPace.MONTHLY_30,
  val scheduleStyle: KhatmahScheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
  val currentPage: Int = 1,
  val dayStartPage: Int = 1,
  val activeDateKey: String = "",
  val dayCompletedAll: Boolean = false,
  val completedKhatmahCount: Int = 0,
  val justCompletedKhatmah: Boolean = false,
  val prayerTimesEnabled: Boolean = true,
  val postSalahRemindersEnabled: Boolean = false,
  val cityName: String = "Riyadh",
  val latitude: Double = 24.7136,
  val longitude: Double = 46.6753,
  val calcMethod: PrayerCalcMethod = PrayerCalcMethod.UMM_AL_QURA,
  val asrMadhab: AsrMadhab = AsrMadhab.SHAFI,
  val iqamahOffsets: Map<PrayerSlot, Int> = defaultIqamahMap(),
  val salahBufferMinutes: Int = 10,
  val dailyReminderHour: Int = 20,
  val dailyReminderMinute: Int = 0,
  /** "1 Daily Block" read after this Salah (reminder after its Iqamah); null = the fixed daily time. */
  val dailyAnchor: PrayerSlot? = null,
  val planId: String = "",
  val planName: String = "",
  val isPaused: Boolean = false,
  val completedBlockTimestamps: Map<Int, Long> = emptyMap(),
  val createdAtMillis: Long = 0L,
  val completedAtMillis: Long? = null,
  val targetEndDateKey: String = "",
  /** Gentle paces after each Salah: the Salahs read after; null (plans saved before) keeps Fajr (& Dhuhr). */
  val salahs: List<PrayerSlot>? = null,
  /**
   * Days (date keys) the whole day's portion was read at the current pace; reset when the pace
   * changes. Drives the gentle "A bit more?" step-up on Today.
   */
  val paceFullDays: List<String> = emptyList(),
  /** A step up accepted on Today: the next ladder pace, applied when the next day starts. */
  val pendingPace: KhatmahPace? = null,
  /** "Not now" on the step-up: ask again on or after this date key. */
  val stepUpSnoozedUntil: String = ""
) {
  /** The Salah each block of the day is read after, in order. */
  val readingSalahs: List<PrayerSlot>
    get() = pace.resolveSalahs(salahs ?: PrayerSlot.entries.take(pace.pagesPerDay))

  /** Block [index]'s Salah; null for the single daily block. */
  fun salahForBlock(index: Int): PrayerSlot? =
    if (scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH) readingSalahs.getOrNull(index) else null

  companion object {
    fun defaultIqamahMap(): Map<PrayerSlot, Int> =
      PrayerSlot.entries.associateWith { it.defaultIqamahMinutes }
  }
}

data class KhatmahDaySnapshot(
  val state: KhatmahPlanState,
  val blocks: List<KhatmahBlock>,
  val completedPagesTotal: Int,
  val totalPages: Int = ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES,
  val progressFraction: Float,
  val currentJuz: Int,
  val completedBlocksToday: Int,
  val nextPendingBlock: KhatmahBlock?,
  val isAllTodayDone: Boolean,
  val isNextBlockReadyNow: Boolean,
  val estimatedDaysRemaining: Int,
  val tomorrowFajrReminderMinutes: Int?,
  val effectivePagesPerDay: Int = state.pace.pagesPerDay,
  val tentativeFinishDateKey: String = "",
  val tentativeFinishLabel: String = "",
  val requiredTargetDailyPages: Int? = null
)

object ReelsKhatmahPlanEngine {
  const val TOTAL_MUSHAF_PAGES = 604
  const val TARGET_DATE_SOFT_CAP_PAGES_PER_DAY = 30
  private const val TAIL_FOLD_THRESHOLD_PAGES = 4

  /** When the single daily block is due: after the anchor Salah's Iqamah, or the fixed time. */
  fun dailyBlockMinutes(state: KhatmahPlanState, schedule: DailyPrayerSchedule?): Int {
    val anchor = state.dailyAnchor
    if (anchor == null || schedule == null) {
      return state.dailyReminderHour.coerceIn(0, 23) * 60 + state.dailyReminderMinute.coerceIn(0, 59)
    }
    val iqamah = state.iqamahOffsets[anchor] ?: anchor.defaultIqamahMinutes
    return computeReminderMinute(schedule.minutesFor(anchor), iqamah, state.salahBufferMinutes)
  }

  fun formatDateKey(cal: Calendar): String = String.format(
    Locale.US,
    "%04d-%02d-%02d",
    cal.get(Calendar.YEAR),
    cal.get(Calendar.MONTH) + 1,
    cal.get(Calendar.DAY_OF_MONTH)
  )

  fun defaultPlanName(pace: KhatmahPace, planNumber: Int = 1): String {
    val base = when (pace) {
      KhatmahPace.MONTHLY_30 -> "30-Day Khatmah"
      KhatmahPace.STEADY_60 -> "60-Day Khatmah"
      KhatmahPace.YEAR_ROUND_120 -> "120-Day Khatmah"
      KhatmahPace.TWO_PAGES_DAILY, KhatmahPace.ONE_PAGE_DAILY -> "Gentle Khatmah"
      KhatmahPace.TARGET_DATE -> "Target Khatmah"
    }
    return if (planNumber > 1) "$base #$planNumber" else base
  }

  fun formatCompletedTime(millis: Long): String {
    val fmt = SimpleDateFormat("h:mm a", Locale.US)
    return fmt.format(Date(millis))
  }

  /**
   * Computes Pair(effectiveDailyPages, intensePaceDailyPagesIfOverThreshold) for a day starting at
   * [dayStartPage] on [referenceDateKey]. Because this depends only on (dayStartPage, activeDateKey),
   * target-date replanning runs strictly on new-day rollovers and never shifts blocks mid-day.
   * Target Date pace is uncapped so any chosen finish date reflects its true daily requirement.
   */
  fun resolveDailyQuota(
    dayStartPage: Int,
    pace: KhatmahPace,
    referenceDateKey: String,
    targetEndDateKey: String
  ): Pair<Int, Int?> {
    if (pace != KhatmahPace.TARGET_DATE || targetEndDateKey.isBlank() || referenceDateKey.isBlank()) {
      return pace.pagesPerDay to null
    }
    val remainingFromDayStart = (TOTAL_MUSHAF_PAGES - dayStartPage.coerceIn(1, TOTAL_MUSHAF_PAGES) + 1)
      .coerceAtLeast(1)
    val remainingDaysInclusive = (ReelsHijriCalendar.daysBetweenDateKeys(referenceDateKey, targetEndDateKey) + 1)
      .coerceAtLeast(1)
    val rawRequired = ceil(remainingFromDayStart.toDouble() / remainingDaysInclusive.toDouble())
      .toInt()
      .coerceAtLeast(1)
    val intenseNotice = rawRequired.takeIf { it > TARGET_DATE_SOFT_CAP_PAGES_PER_DAY }
    return rawRequired to intenseNotice
  }

  fun computeDayPageRanges(
    dayStartPage: Int,
    pace: KhatmahPace,
    scheduleStyle: KhatmahScheduleStyle,
    effectiveDailyPagesOverride: Int? = null
  ): List<Pair<Int, Int>> {
    val startAnchor = dayStartPage.coerceIn(1, TOTAL_MUSHAF_PAGES)
    val totalDailyPages = (effectiveDailyPagesOverride ?: pace.pagesPerDay).coerceAtLeast(1)
    return if (scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
      val rawEnd = (startAnchor + totalDailyPages - 1).coerceAtMost(TOTAL_MUSHAF_PAGES)
      val end = if (TOTAL_MUSHAF_PAGES - rawEnd in 1..TAIL_FOLD_THRESHOLD_PAGES) {
        TOTAL_MUSHAF_PAGES
      } else {
        rawEnd
      }
      listOf(startAnchor to end)
    } else {
      val basePerSalah = totalDailyPages / 5
      val extraSlots = totalDailyPages % 5
      val list = ArrayList<Pair<Int, Int>>(5)
      var cursor = startAnchor
      for (slot in 0 until 5) {
        if (cursor > TOTAL_MUSHAF_PAGES) break
        val slotPages = if (pace == KhatmahPace.TARGET_DATE || effectiveDailyPagesOverride != null || pace.pagesPerSalah == 0) {
          basePerSalah + if (slot < extraSlots) 1 else 0
        } else {
          pace.pagesPerSalah
        }
        if (slotPages <= 0) continue
        var end = (cursor + slotPages - 1).coerceAtMost(TOTAL_MUSHAF_PAGES)
        val remainingAfter = TOTAL_MUSHAF_PAGES - end
        val isLastActiveSlot = slot == 4 || (basePerSalah == 0 && slot == extraSlots - 1)
        if (isLastActiveSlot && remainingAfter in 1..TAIL_FOLD_THRESHOLD_PAGES) {
          end = TOTAL_MUSHAF_PAGES
        }
        list.add(cursor to end)
        cursor = end + 1
      }
      list
    }
  }

  fun normalizeForDate(state: KhatmahPlanState, todayDateKey: String): KhatmahPlanState {
    if (!state.isActive || state.isPaused) return state
    if (state.activeDateKey == todayDateKey) return state
    val rolled = state.copy(
      activeDateKey = todayDateKey,
      dayStartPage = state.currentPage.coerceIn(1, TOTAL_MUSHAF_PAGES),
      dayCompletedAll = false,
      completedBlockTimestamps = emptyMap()
    )
    val pending = rolled.pendingPace ?: return rolled
    return rolled.copy(
      pace = pending,
      pendingPace = null,
      paceFullDays = emptyList(),
      salahs = if (pending.isGentle) pending.resolveSalahs(rolled.salahs.orEmpty()) else rolled.salahs
    )
  }

  fun startPlan(
    previous: KhatmahPlanState,
    pace: KhatmahPace,
    scheduleStyle: KhatmahScheduleStyle,
    startPage: Int,
    todayDateKey: String,
    planId: String = previous.planId,
    planName: String = previous.planName,
    createdAtMillis: Long = previous.createdAtMillis,
    targetEndDateKey: String = previous.targetEndDateKey,
    salahs: List<PrayerSlot> = emptyList()
  ): KhatmahPlanState {
    val clampedStart = startPage.coerceIn(1, TOTAL_MUSHAF_PAGES)
    val resolvedTarget = if (pace == KhatmahPace.TARGET_DATE) {
      targetEndDateKey.ifBlank { ReelsHijriCalendar.addDaysToDateKey(todayDateKey, 29) }
    } else {
      targetEndDateKey
    }
    return previous.copy(
      isActive = true,
      isPaused = false,
      pace = pace,
      scheduleStyle = scheduleStyle,
      currentPage = clampedStart,
      dayStartPage = clampedStart,
      activeDateKey = todayDateKey,
      dayCompletedAll = false,
      justCompletedKhatmah = false,
      planId = planId,
      planName = planName,
      completedBlockTimestamps = emptyMap(),
      createdAtMillis = createdAtMillis,
      completedAtMillis = null,
      targetEndDateKey = resolvedTarget,
      salahs = if (pace.isGentle) pace.resolveSalahs(salahs) else null,
      paceFullDays = emptyList(),
      pendingPace = null,
      stepUpSnoozedUntil = ""
    )
  }

  fun updatePace(
    previous: KhatmahPlanState,
    pace: KhatmahPace,
    todayDateKey: String,
    targetEndDateKey: String? = null
  ): KhatmahPlanState {
    val normalized = normalizeForDate(previous, todayDateKey)
    val anchorStart = if (normalized.dayCompletedAll) {
      normalized.currentPage
    } else {
      normalized.currentPage.coerceIn(1, TOTAL_MUSHAF_PAGES)
    }
    val resolvedTarget = when {
      targetEndDateKey != null -> targetEndDateKey
      pace == KhatmahPace.TARGET_DATE && normalized.targetEndDateKey.isBlank() ->
        ReelsHijriCalendar.addDaysToDateKey(todayDateKey, 29)
      else -> normalized.targetEndDateKey
    }
    return normalized.copy(
      pace = pace,
      dayStartPage = anchorStart,
      dayCompletedAll = false,
      completedBlockTimestamps = emptyMap(),
      targetEndDateKey = resolvedTarget,
      salahs = if (pace.isGentle) pace.resolveSalahs(normalized.salahs.orEmpty()) else normalized.salahs,
      paceFullDays = if (pace != normalized.pace) emptyList() else normalized.paceFullDays,
      pendingPace = null
    )
  }

  fun updateScheduleStyle(
    previous: KhatmahPlanState,
    scheduleStyle: KhatmahScheduleStyle,
    todayDateKey: String
  ): KhatmahPlanState {
    val normalized = normalizeForDate(previous, todayDateKey)
    val anchorStart = normalized.currentPage.coerceIn(1, TOTAL_MUSHAF_PAGES)
    return normalized.copy(
      scheduleStyle = scheduleStyle,
      dayStartPage = anchorStart,
      dayCompletedAll = false,
      completedBlockTimestamps = emptyMap()
    )
  }

  fun jumpCurrentPage(
    previous: KhatmahPlanState,
    targetPage: Int,
    todayDateKey: String
  ): KhatmahPlanState {
    val clamped = targetPage.coerceIn(1, TOTAL_MUSHAF_PAGES)
    return previous.copy(
      currentPage = clamped,
      dayStartPage = clamped,
      activeDateKey = todayDateKey,
      dayCompletedAll = false,
      justCompletedKhatmah = false,
      completedBlockTimestamps = emptyMap(),
      completedAtMillis = null
    )
  }

  fun startNextDayEarly(
    previous: KhatmahPlanState,
    todayDateKey: String
  ): KhatmahPlanState {
    if (!previous.isActive || previous.isPaused || previous.justCompletedKhatmah) return previous
    val nextAnchor = previous.currentPage.coerceIn(1, TOTAL_MUSHAF_PAGES)
    return previous.copy(
      activeDateKey = todayDateKey,
      dayStartPage = nextAnchor,
      dayCompletedAll = false,
      completedBlockTimestamps = emptyMap()
    )
  }

  /**
   * Advances progress through [completedEndPage], wrapping cleanly from page 604 back to 1 when a
   * full Khatmah completes. Returns Pair(updatedState, completedFullKhatmahNow).
   */
  fun markPagesCompletedThrough(
    previous: KhatmahPlanState,
    completedEndPage: Int,
    todayDateKey: String,
    completedAtMillis: Long = System.currentTimeMillis()
  ): Pair<KhatmahPlanState, Boolean> {
    if (!previous.isActive || previous.isPaused) return previous to false
    val normalized = normalizeForDate(previous, todayDateKey)
    if (normalized.justCompletedKhatmah) return normalized to false
    val clampedEnd = completedEndPage.coerceIn(1, TOTAL_MUSHAF_PAGES)
    if (clampedEnd < normalized.currentPage && !normalized.dayCompletedAll) {
      return normalized to false
    }
    val (effectiveDailyPages, _) = resolveDailyQuota(
      dayStartPage = normalized.dayStartPage,
      pace = normalized.pace,
      referenceDateKey = normalized.activeDateKey.ifBlank { todayDateKey },
      targetEndDateKey = normalized.targetEndDateKey
    )
    val ranges = computeDayPageRanges(
      dayStartPage = normalized.dayStartPage,
      pace = normalized.pace,
      scheduleStyle = normalized.scheduleStyle,
      effectiveDailyPagesOverride = if (normalized.pace == KhatmahPace.TARGET_DATE) effectiveDailyPages else null
    )
    val updatedTimestamps = normalized.completedBlockTimestamps.toMutableMap()
    ranges.forEachIndexed { idx, (_, blockEnd) ->
      if (blockEnd <= clampedEnd && !updatedTimestamps.containsKey(idx)) {
        updatedTimestamps[idx] = completedAtMillis
      }
    }
    return if (clampedEnd >= TOTAL_MUSHAF_PAGES) {
      normalized.copy(
        currentPage = 1,
        dayCompletedAll = true,
        completedKhatmahCount = normalized.completedKhatmahCount + 1,
        justCompletedKhatmah = true,
        completedBlockTimestamps = updatedTimestamps,
        completedAtMillis = completedAtMillis
      ) to true
    } else {
      val nextPage = (clampedEnd + 1).coerceIn(1, TOTAL_MUSHAF_PAGES)
      val allTodayBlocksDone = ranges.isNotEmpty() && clampedEnd >= ranges.last().second
      val fullDays = if (allTodayBlocksDone && todayDateKey !in normalized.paceFullDays) {
        (normalized.paceFullDays + todayDateKey).takeLast(60)
      } else {
        normalized.paceFullDays
      }
      normalized.copy(
        currentPage = nextPage.coerceAtLeast(normalized.currentPage),
        dayCompletedAll = allTodayBlocksDone,
        completedBlockTimestamps = updatedTimestamps,
        paceFullDays = fullDays
      ) to false
    }
  }

  /**
   * Un-ticks a block of today: it and every later block become pending again and the plan resumes
   * at the block's first page. Earlier blocks stay done.
   */
  fun reopenBlock(
    previous: KhatmahPlanState,
    startPage: Int,
    slotIndex: Int,
    todayDateKey: String
  ): KhatmahPlanState {
    if (!previous.isActive || previous.isPaused) return previous
    val normalized = normalizeForDate(previous, todayDateKey)
    if (normalized.justCompletedKhatmah) return normalized
    return normalized.copy(
      currentPage = startPage.coerceIn(1, TOTAL_MUSHAF_PAGES),
      dayCompletedAll = false,
      completedBlockTimestamps = normalized.completedBlockTimestamps.filterKeys { it < slotIndex },
      paceFullDays = normalized.paceFullDays - todayDateKey
    )
  }

  /**
   * Smart Resume sequential progress tracker:
   * Advances `currentPage` page-by-page only when the reader moves forward sequentially
   * (1–2 pages) from the user's current Khatmah cursor, protecting the plan from random
   * jumps (e.g., opening Surah Al-Kahf on Friday while on Page 6).
   */
  fun advanceSequentialPageTransition(
    previous: KhatmahPlanState,
    previousPage: Int,
    newPage: Int,
    todayDateKey: String,
    completedAtMillis: Long = System.currentTimeMillis()
  ): Pair<KhatmahPlanState, Boolean> {
    if (!previous.isActive || previous.isPaused) return previous to false
    val normalized = normalizeForDate(previous, todayDateKey)
    if (normalized.justCompletedKhatmah) return normalized to false
    if (previousPage !in 1..TOTAL_MUSHAF_PAGES || newPage !in 1..TOTAL_MUSHAF_PAGES) {
      return normalized to false
    }
    val step = newPage - previousPage
    if (step !in 1..2) return normalized to false
    if (previousPage < normalized.currentPage || previousPage > normalized.currentPage + 1) {
      return normalized to false
    }
    return markPagesCompletedThrough(
      previous = normalized,
      completedEndPage = (newPage - 1).coerceAtLeast(previousPage),
      todayDateKey = todayDateKey,
      completedAtMillis = completedAtMillis
    )
  }

  fun computeReminderMinute(
    adhanMinutes: Int,
    iqamahMinutes: Int,
    bufferMinutes: Int
  ): Int = ((adhanMinutes + iqamahMinutes + bufferMinutes) % 1440 + 1440) % 1440

  fun buildBlocksForDay(
    rawState: KhatmahPlanState,
    todayDateKey: String,
    prayerSchedule: DailyPrayerSchedule?,
    tomorrowPrayerSchedule: DailyPrayerSchedule?,
    nowMinutes: Int,
    surahNameForPage: (Int) -> String
  ): KhatmahDaySnapshot {
    val state = normalizeForDate(rawState, todayDateKey)
    val referenceKey = state.activeDateKey.ifBlank { todayDateKey }
    val (effectiveDailyPages, requiredOverCap) = resolveDailyQuota(
      dayStartPage = state.dayStartPage,
      pace = state.pace,
      referenceDateKey = referenceKey,
      targetEndDateKey = state.targetEndDateKey
    )
    val pageRanges: List<Pair<Int, Int>> = if (state.dayCompletedAll && state.justCompletedKhatmah) {
      emptyList()
    } else {
      computeDayPageRanges(
        dayStartPage = state.dayStartPage,
        pace = state.pace,
        scheduleStyle = state.scheduleStyle,
        effectiveDailyPagesOverride = if (state.pace == KhatmahPace.TARGET_DATE) effectiveDailyPages else null
      )
    }

    val blocks = pageRanges.mapIndexed { idx, (startPage, endPage) ->
      val prayerSlot = if (state.scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH) {
        state.salahForBlock(idx)
      } else {
        state.dailyAnchor
      }
      val adhanMin = if (state.prayerTimesEnabled && prayerSlot != null && prayerSchedule != null) {
        prayerSchedule.minutesFor(prayerSlot)
      } else {
        null
      }
      val reminderMin = when {
        prayerSlot != null && adhanMin != null -> {
          val iqamah = state.iqamahOffsets[prayerSlot] ?: prayerSlot.defaultIqamahMinutes
          computeReminderMinute(adhanMin, iqamah, state.salahBufferMinutes)
        }
        state.scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY && state.prayerTimesEnabled -> {
          dailyBlockMinutes(state, prayerSchedule)
        }
        else -> null
      }
      val completed = state.dayCompletedAll || state.currentPage > endPage
      val resumePage = if (!completed && state.currentPage in startPage..endPage) {
        state.currentPage
      } else {
        startPage
      }
      val displayStartSurah = surahNameForPage(resumePage)
      val displayEndSurah = surahNameForPage(endPage)
      val surahSpanLabel = if (displayStartSurah == displayEndSurah || displayEndSurah.isBlank()) {
        displayStartSurah
      } else {
        "$displayStartSurah – $displayEndSurah"
      }
      KhatmahBlock(
        slotIndex = idx,
        prayerSlot = prayerSlot,
        startPage = startPage,
        endPage = endPage,
        isCompleted = completed,
        adhanMinutes = adhanMin,
        reminderMinutes = reminderMin,
        surahSpanLabel = surahSpanLabel,
        resumePage = resumePage,
        completedAtMillis = if (completed) state.completedBlockTimestamps[idx] else null
      )
    }

    val completedBlocksToday = blocks.count { it.isCompleted }
    val nextPending = blocks.firstOrNull { !it.isCompleted }
    val isAllDone = state.dayCompletedAll || (blocks.isNotEmpty() && nextPending == null)
    val nextReminder = nextPending?.reminderMinutes
    val isReadyNow = state.prayerTimesEnabled &&
      nextReminder != null &&
      nowMinutes >= nextReminder

    val completedPagesTotal = if (state.dayCompletedAll && state.justCompletedKhatmah) {
      TOTAL_MUSHAF_PAGES
    } else {
      (state.currentPage - 1).coerceIn(0, TOTAL_MUSHAF_PAGES)
    }
    val remainingPages = if (completedPagesTotal >= TOTAL_MUSHAF_PAGES) {
      0
    } else {
      TOTAL_MUSHAF_PAGES - completedPagesTotal
    }
    val estDays = if (remainingPages <= 0) {
      0
    } else {
      ceil(remainingPages.toDouble() / effectiveDailyPages.coerceAtLeast(1).toDouble())
        .toInt()
        .coerceAtLeast(1)
    }
    val tentativeFinishKey = if (remainingPages <= 0 || todayDateKey.isBlank()) {
      ""
    } else {
      val offsetDays = if (isAllDone) estDays else (estDays - 1).coerceAtLeast(0)
      ReelsHijriCalendar.addDaysToDateKey(todayDateKey, offsetDays)
    }
    val tentativeFinishLabel = if (tentativeFinishKey.isNotBlank()) {
      ReelsHijriCalendar.formatTentativeFinishLabel(tentativeFinishKey)
    } else {
      ""
    }
    val juz = (((state.currentPage.coerceIn(1, TOTAL_MUSHAF_PAGES) - 2).coerceAtLeast(0)) / 20 + 1)
      .coerceIn(1, 30)

    val tomorrowFajrReminder = if (state.prayerTimesEnabled && tomorrowPrayerSchedule != null) {
      if (state.scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH) {
        val first = state.readingSalahs.firstOrNull() ?: PrayerSlot.FAJR
        val iqamah = state.iqamahOffsets[first] ?: first.defaultIqamahMinutes
        computeReminderMinute(tomorrowPrayerSchedule.minutesFor(first), iqamah, state.salahBufferMinutes)
      } else {
        dailyBlockMinutes(state, tomorrowPrayerSchedule)
      }
    } else {
      null
    }

    return KhatmahDaySnapshot(
      state = state,
      blocks = blocks,
      completedPagesTotal = completedPagesTotal,
      totalPages = TOTAL_MUSHAF_PAGES,
      progressFraction = (completedPagesTotal.toFloat() / TOTAL_MUSHAF_PAGES.toFloat()).coerceIn(0f, 1f),
      currentJuz = juz,
      completedBlocksToday = completedBlocksToday,
      nextPendingBlock = nextPending,
      isAllTodayDone = isAllDone,
      isNextBlockReadyNow = isReadyNow,
      estimatedDaysRemaining = estDays,
      tomorrowFajrReminderMinutes = tomorrowFajrReminder,
      effectivePagesPerDay = effectiveDailyPages,
      tentativeFinishDateKey = tentativeFinishKey,
      tentativeFinishLabel = tentativeFinishLabel,
      requiredTargetDailyPages = requiredOverCap
    )
  }
}

object ReelsKhatmahStore {
  private const val PREFS_NAME = "reels_khatmah_prefs"

  private const val KEY_ACTIVE = "khatmah_active"
  private const val KEY_PACE = "khatmah_pace"
  private const val KEY_SCHEDULE_STYLE = "khatmah_schedule_style"
  private const val KEY_CURRENT_PAGE = "khatmah_current_page"
  private const val KEY_DAY_START_PAGE = "khatmah_day_start_page"
  private const val KEY_ACTIVE_DATE = "khatmah_active_date"
  private const val KEY_DAY_COMPLETED_ALL = "khatmah_day_completed_all"
  private const val KEY_COMPLETED_COUNT = "khatmah_completed_count"
  private const val KEY_JUST_COMPLETED = "khatmah_just_completed"
  private const val KEY_PRAYER_TIMES_ENABLED = "khatmah_prayer_times_enabled"
  private const val KEY_REMINDERS_ENABLED = "khatmah_reminders_enabled"
  private const val KEY_CITY_NAME = "khatmah_city_name"
  private const val KEY_LAT = "khatmah_lat"
  private const val KEY_LON = "khatmah_lon"
  private const val KEY_CALC_METHOD = "khatmah_calc_method"
  private const val KEY_ASR_MADHAB = "khatmah_asr_madhab"
  private const val KEY_SALAH_BUFFER_MIN = "khatmah_salah_buffer_min"
  private const val KEY_DAILY_REMINDER_HOUR = "khatmah_daily_reminder_hour"
  private const val KEY_DAILY_REMINDER_MINUTE = "khatmah_daily_reminder_minute"
  private const val KEY_DAILY_ANCHOR = "khatmah_daily_anchor"
  private const val KEY_IQAMAH_PREFIX = "khatmah_iqamah_"
  private const val KEY_SAVED_PLANS_JSON = "khatmah_saved_plans_json"
  private const val KEY_ACTIVE_PLAN_ID = "khatmah_active_plan_id"
  private const val KEY_PLAN_ID = "khatmah_plan_id"
  private const val KEY_PLAN_NAME = "khatmah_plan_name"
  private const val KEY_PAUSED = "khatmah_paused"
  private const val KEY_BLOCK_TIMESTAMPS_JSON = "khatmah_block_timestamps_json"
  private const val KEY_CREATED_AT = "khatmah_created_at"
  private const val KEY_COMPLETED_AT = "khatmah_completed_at"
  private const val KEY_TARGET_END_DATE = "khatmah_target_end_date"

  private val stateFlow = MutableStateFlow<KhatmahPlanState?>(null)
  private val plansFlow = MutableStateFlow<List<SavedKhatmahPlan>?>(null)

  private fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun observe(context: Context): StateFlow<KhatmahPlanState> {
    if (stateFlow.value == null) {
      stateFlow.value = readState(context)
    }
    @Suppress("UNCHECKED_CAST")
    return stateFlow.asStateFlow() as StateFlow<KhatmahPlanState>
  }

  fun observePlans(context: Context): StateFlow<List<SavedKhatmahPlan>> {
    if (plansFlow.value == null) {
      val loaded = readState(context)
      if (stateFlow.value == null) stateFlow.value = loaded
    }
    @Suppress("UNCHECKED_CAST")
    return plansFlow.asStateFlow() as StateFlow<List<SavedKhatmahPlan>>
  }

  fun getSavedPlans(context: Context): List<SavedKhatmahPlan> {
    val existing = plansFlow.value
    if (existing != null) return existing
    val loaded = readState(context)
    if (stateFlow.value == null) stateFlow.value = loaded
    return plansFlow.value ?: emptyList()
  }

  fun getState(context: Context): KhatmahPlanState {
    val existing = stateFlow.value
    if (existing != null) return existing
    val loaded = readState(context)
    stateFlow.value = loaded
    return loaded
  }

  fun reloadFromPrefs(context: Context): KhatmahPlanState {
    plansFlow.value = null
    val loaded = readState(context)
    stateFlow.value = loaded
    return loaded
  }

  internal fun clearForTests(context: Context) {
    prefs(context).edit().clear().commit()
    stateFlow.value = null
    plansFlow.value = null
  }

  fun buildSnapshot(
    context: Context,
    surahNameForPage: (Int) -> String,
    now: Calendar = Calendar.getInstance()
  ): KhatmahDaySnapshot {
    val raw = getState(context)
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    val normalized = ReelsKhatmahPlanEngine.normalizeForDate(raw, todayKey)
    if (normalized != raw && raw.isActive) {
      saveState(context, normalized)
    }

    val tz = now.timeZone ?: TimeZone.getDefault()
    val todayOffsetHours = tz.getOffset(now.timeInMillis) / 3_600_000.0
    val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
    val tomorrowOffsetHours = tz.getOffset(tomorrowCal.timeInMillis) / 3_600_000.0

    val todaySchedule = if (normalized.prayerTimesEnabled) {
      ReelsPrayerTimeCalculator.calculateDailySchedule(
        year = now.get(Calendar.YEAR),
        month1Based = now.get(Calendar.MONTH) + 1,
        dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
        latitude = normalized.latitude,
        longitude = normalized.longitude,
        timeZoneOffsetHours = todayOffsetHours,
        method = normalized.calcMethod,
        madhab = normalized.asrMadhab
      )
    } else {
      null
    }

    val tomorrowSchedule = if (normalized.prayerTimesEnabled) {
      ReelsPrayerTimeCalculator.calculateDailySchedule(
        year = tomorrowCal.get(Calendar.YEAR),
        month1Based = tomorrowCal.get(Calendar.MONTH) + 1,
        dayOfMonth = tomorrowCal.get(Calendar.DAY_OF_MONTH),
        latitude = normalized.latitude,
        longitude = normalized.longitude,
        timeZoneOffsetHours = tomorrowOffsetHours,
        method = normalized.calcMethod,
        madhab = normalized.asrMadhab
      )
    } else {
      null
    }

    val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val snapshot = ReelsKhatmahPlanEngine.buildBlocksForDay(
      rawState = normalized,
      todayDateKey = todayKey,
      prayerSchedule = todaySchedule,
      tomorrowPrayerSchedule = tomorrowSchedule,
      nowMinutes = nowMinutes,
      surahNameForPage = surahNameForPage
    )

    val quranJuz = ReelsQuranRepository.quranInfo.getJuzForDisplayFromPage(
      normalized.currentPage.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
    )
    return snapshot.copy(currentJuz = quranJuz)
  }

  fun startPlan(
    context: Context,
    pace: KhatmahPace,
    scheduleStyle: KhatmahScheduleStyle,
    startPage: Int,
    now: Calendar = Calendar.getInstance(),
    name: String = "",
    targetEndDateKey: String = "",
    salahs: List<PrayerSlot> = emptyList()
  ): KhatmahPlanState = createAndActivatePlan(
    context = context,
    pace = pace,
    scheduleStyle = scheduleStyle,
    startPage = startPage,
    name = name,
    now = now,
    targetEndDateKey = targetEndDateKey,
    salahs = salahs
  )

  fun createAndActivatePlan(
    context: Context,
    pace: KhatmahPace,
    scheduleStyle: KhatmahScheduleStyle,
    startPage: Int,
    name: String = "",
    now: Calendar = Calendar.getInstance(),
    targetEndDateKey: String = "",
    salahs: List<PrayerSlot> = emptyList()
  ): KhatmahPlanState {
    val currentState = getState(context)
    val frozenExisting = getSavedPlans(context).map { it.copy(isPaused = true) }
    val resolvedName = name.trim().ifBlank {
      ReelsKhatmahPlanEngine.defaultPlanName(pace, frozenExisting.size + 1)
    }
    val newId = UUID.randomUUID().toString()
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    val next = ReelsKhatmahPlanEngine.startPlan(
      previous = currentState.copy(completedKhatmahCount = 0),
      pace = pace,
      scheduleStyle = scheduleStyle,
      startPage = startPage,
      todayDateKey = todayKey,
      planId = newId,
      planName = resolvedName,
      createdAtMillis = now.timeInMillis,
      targetEndDateKey = targetEndDateKey,
      salahs = salahs
    )
    saveStateWithPlans(context, next, frozenExisting + next.toSavedPlan())
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  fun pausePlan(context: Context): KhatmahPlanState {
    val cur = getState(context)
    if (cur.planId.isBlank() && !cur.isActive) return cur
    val ensuredId = cur.planId.ifBlank { UUID.randomUUID().toString() }
    val ensuredName = cur.planName.ifBlank { ReelsKhatmahPlanEngine.defaultPlanName(cur.pace, 1) }
    val next = cur.copy(
      planId = ensuredId,
      planName = ensuredName,
      isActive = false,
      isPaused = true
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.cancelReminders(context)
    return next
  }

  fun resumePlan(
    context: Context,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val cur = getState(context)
    if (cur.planId.isBlank() && !cur.isPaused) return cur
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    val unpaused = cur.copy(
      isActive = true,
      isPaused = false,
      activeDateKey = cur.activeDateKey.ifBlank { todayKey }
    )
    val next = ReelsKhatmahPlanEngine.normalizeForDate(unpaused, todayKey)
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  fun startNextDayEarly(
    context: Context,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val cur = getState(context)
    val next = ReelsKhatmahPlanEngine.startNextDayEarly(
      previous = cur,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    )
    if (next != cur) {
      saveState(context, next)
      ReelsKhatmahReminderManager.ensureScheduled(context, now)
    }
    return next
  }

  fun switchActivePlan(
    context: Context,
    planId: String,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val cur = getState(context)
    val plans = getSavedPlans(context)
    val target = plans.firstOrNull { it.id == planId } ?: return cur
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    val activated = ReelsKhatmahPlanEngine.normalizeForDate(
      state = cur.withPlan(target, isActive = true, isPaused = false),
      todayDateKey = todayKey
    )
    val updatedPlans = plans.map { existing ->
      if (existing.id == planId) activated.toSavedPlan() else existing.copy(isPaused = true)
    }
    saveStateWithPlans(context, activated, updatedPlans)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return activated
  }

  fun deletePlan(
    context: Context,
    planId: String,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val cur = getState(context)
    val plans = getSavedPlans(context)
    val remaining = plans.filterNot { it.id == planId }
    if (remaining.size == plans.size) return cur
    val nextState = if (cur.planId == planId) {
      val fallback = remaining.firstOrNull()
      if (fallback == null) {
        cur.clearPlanData()
      } else {
        cur.withPlan(fallback, isActive = !fallback.isPaused, isPaused = fallback.isPaused)
      }
    } else {
      cur
    }
    saveStateWithPlans(context, nextState, remaining)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return nextState
  }

  fun updatePlanName(context: Context, name: String): KhatmahPlanState {
    val cur = getState(context)
    if (cur.planId.isBlank()) return cur
    val resolved = name.trim().ifBlank { ReelsKhatmahPlanEngine.defaultPlanName(cur.pace, 1) }
    if (resolved == cur.planName) return cur
    val next = cur.copy(planName = resolved)
    saveState(context, next)
    return next
  }

  fun resetPlan(context: Context, now: Calendar = Calendar.getInstance()): KhatmahPlanState {
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    val cur = getState(context)
    val next = cur.copy(
      currentPage = 1,
      dayStartPage = 1,
      activeDateKey = todayKey,
      dayCompletedAll = false,
      justCompletedKhatmah = false,
      completedBlockTimestamps = emptyMap(),
      completedAtMillis = null
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  fun updatePace(
    context: Context,
    pace: KhatmahPace,
    now: Calendar = Calendar.getInstance(),
    targetEndDateKey: String? = null
  ): KhatmahPlanState {
    val next = ReelsKhatmahPlanEngine.updatePace(
      previous = getState(context),
      pace = pace,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now),
      targetEndDateKey = targetEndDateKey
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  fun updateTargetEndDate(
    context: Context,
    targetEndDateKey: String,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState = updatePace(
    context = context,
    pace = KhatmahPace.TARGET_DATE,
    now = now,
    targetEndDateKey = targetEndDateKey
  )

  fun extendTargetEndDate(
    context: Context,
    extraDays: Int,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val cur = getState(context)
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    val baseKey = if (cur.targetEndDateKey.isNotBlank() &&
      ReelsHijriCalendar.daysBetweenDateKeys(todayKey, cur.targetEndDateKey) > 0
    ) {
      cur.targetEndDateKey
    } else {
      todayKey
    }
    val extendedKey = ReelsHijriCalendar.addDaysToDateKey(baseKey, extraDays)
    val clampedKey = if (ReelsHijriCalendar.daysBetweenDateKeys(todayKey, extendedKey) < 0) {
      todayKey
    } else {
      extendedKey
    }
    return updateTargetEndDate(context, clampedKey, now)
  }

  fun updateScheduleStyle(
    context: Context,
    style: KhatmahScheduleStyle,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val next = ReelsKhatmahPlanEngine.updateScheduleStyle(
      previous = getState(context),
      scheduleStyle = style,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  fun jumpToPage(
    context: Context,
    page: Int,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val next = ReelsKhatmahPlanEngine.jumpCurrentPage(
      previous = getState(context),
      targetPage = page,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  fun markBlockDone(
    context: Context,
    block: KhatmahBlock,
    now: Calendar = Calendar.getInstance()
  ): Pair<KhatmahPlanState, Boolean> {
    val before = getState(context)
    val (next, completedAll) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(
      previous = before,
      completedEndPage = block.endPage,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now),
      completedAtMillis = now.timeInMillis
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    ReelsQuranDays.afterReading(context, before, next)
    return next to completedAll
  }

  /** Un-ticks [block]: it and later blocks of today become pending again. */
  fun markBlockNotDone(
    context: Context,
    block: KhatmahBlock,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val next = ReelsKhatmahPlanEngine.reopenBlock(
      previous = getState(context),
      startPage = block.startPage,
      slotIndex = block.slotIndex,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  /** Undo: puts the plan back exactly as it was, including a Khatmah count raised by mistake. */
  fun restoreState(
    context: Context,
    state: KhatmahPlanState,
    now: Calendar = Calendar.getInstance()
  ) {
    // The user switched plans in the meantime: leave the other plan alone.
    if (getState(context).planId != state.planId) return
    saveState(context, state)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
  }

  fun recordReaderPagePassed(
    context: Context,
    completedPage: Int,
    now: Calendar = Calendar.getInstance()
  ): Pair<KhatmahPlanState, Boolean> {
    val before = getState(context)
    val (next, completedAll) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(
      previous = before,
      completedEndPage = completedPage,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now),
      completedAtMillis = now.timeInMillis
    )
    if (next != before) {
      saveState(context, next)
      ReelsKhatmahReminderManager.ensureScheduled(context, now)
      ReelsQuranDays.afterReading(context, before, next)
    }
    return next to completedAll
  }

  fun recordSequentialPageTransition(
    context: Context,
    previousPage: Int,
    newPage: Int,
    now: Calendar = Calendar.getInstance()
  ): Pair<KhatmahPlanState, Boolean> {
    val before = getState(context)
    val (next, completedAll) = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(
      previous = before,
      previousPage = previousPage,
      newPage = newPage,
      todayDateKey = ReelsKhatmahPlanEngine.formatDateKey(now),
      completedAtMillis = now.timeInMillis
    )
    if (next != before) {
      saveState(context, next)
      ReelsKhatmahReminderManager.ensureScheduled(context, now)
      ReelsQuranDays.afterReading(context, before, next)
    }
    return next to completedAll
  }

  fun acknowledgeKhatmahCompleted(
    context: Context,
    now: Calendar = Calendar.getInstance()
  ): KhatmahPlanState {
    val cur = getState(context)
    val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    val next = cur.copy(
      justCompletedKhatmah = false,
      currentPage = 1,
      dayStartPage = 1,
      activeDateKey = todayKey,
      dayCompletedAll = false,
      completedBlockTimestamps = emptyMap(),
      completedAtMillis = null
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context, now)
    return next
  }

  fun updatePrayerSettings(
    context: Context,
    prayerTimesEnabled: Boolean? = null,
    cityName: String? = null,
    latitude: Double? = null,
    longitude: Double? = null,
    calcMethod: PrayerCalcMethod? = null,
    asrMadhab: AsrMadhab? = null,
    salahBufferMinutes: Int? = null
  ): KhatmahPlanState {
    val cur = getState(context)
    val next = cur.copy(
      prayerTimesEnabled = prayerTimesEnabled ?: cur.prayerTimesEnabled,
      cityName = cityName ?: cur.cityName,
      latitude = latitude ?: cur.latitude,
      longitude = longitude ?: cur.longitude,
      calcMethod = calcMethod ?: cur.calcMethod,
      asrMadhab = asrMadhab ?: cur.asrMadhab,
      salahBufferMinutes = (salahBufferMinutes ?: cur.salahBufferMinutes).coerceIn(0, 45)
    )
    saveState(context, next)
    // One prayer setting feeds everything: reminders and Before Sleep (rescheduled here) and both
    // widgets, whichever screen changed it.
    ReelsKhatmahReminderManager.ensureScheduled(context)
    ReelsTodayWidget.requestUpdate(context)
    return next
  }

  fun updateIqamahPreset(context: Context, baseMinutes: Int): KhatmahPlanState {
    val cur = getState(context)
    val safeBase = baseMinutes.coerceIn(0, 45)
    val maghribVal = (safeBase / 2).coerceIn(3, 20).let { if (safeBase <= 5) safeBase else it }
    val updatedMap = PrayerSlot.entries.associateWith { slot ->
      if (slot == PrayerSlot.MAGHRIB) maghribVal else safeBase
    }
    val next = cur.copy(iqamahOffsets = updatedMap)
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context)
    return next
  }

  fun updateSlotIqamah(context: Context, slot: PrayerSlot, minutes: Int): KhatmahPlanState {
    val cur = getState(context)
    val updatedMap = cur.iqamahOffsets.toMutableMap().apply {
      put(slot, minutes.coerceIn(0, 45))
    }
    val next = cur.copy(iqamahOffsets = updatedMap)
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context)
    return next
  }

  fun setRemindersEnabled(context: Context, enabled: Boolean): KhatmahPlanState {
    val cur = getState(context)
    val next = cur.copy(
      postSalahRemindersEnabled = enabled,
      prayerTimesEnabled = if (enabled) true else cur.prayerTimesEnabled
    )
    saveState(context, next)
    if (enabled) {
      ReelsKhatmahReminderManager.scheduleNextReminder(context)
    } else {
      ReelsKhatmahReminderManager.cancelReminders(context)
    }
    return next
  }

  /** Gentle paces: which Salahs to read after. Today's done blocks stay done; only their Salah changes. */
  fun updateSalahs(context: Context, picks: List<PrayerSlot>): KhatmahPlanState {
    val cur = getState(context)
    val next = cur.copy(salahs = cur.pace.resolveSalahs(picks))
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context)
    return next
  }

  /** "Read After": the Salah the single daily block follows, or null for the fixed time. */
  fun updateDailyAnchor(context: Context, anchor: PrayerSlot?): KhatmahPlanState {
    val next = getState(context).copy(dailyAnchor = anchor)
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context)
    return next
  }

  fun updateDailyReminderTime(context: Context, hour: Int, minute: Int): KhatmahPlanState {
    val cur = getState(context)
    val next = cur.copy(
      dailyReminderHour = hour.coerceIn(0, 23),
      dailyReminderMinute = minute.coerceIn(0, 59)
    )
    saveState(context, next)
    ReelsKhatmahReminderManager.ensureScheduled(context)
    return next
  }

  // Step up ("A bit more?")

  /** Days at today's pace that make the step-up worth offering. */
  const val STEP_UP_AFTER_DAYS = 7

  /**
   * The next pace up the survey's ladder, offered on Today once the user has read their whole
   * portion on [STEP_UP_AFTER_DAYS] days at the current pace (any days, not a streak) and has
   * finished today's. Never for "finish by a date", at the top of the ladder, after a Khatmah,
   * while one is already scheduled, or within 30 days of "Not now".
   */
  fun stepUpOffer(snapshot: KhatmahDaySnapshot, now: Calendar = Calendar.getInstance()): KhatmahPace? {
    val plan = snapshot.state
    if (!plan.isActive || plan.isPaused || plan.justCompletedKhatmah || plan.pendingPace != null) return null
    if (!snapshot.isAllTodayDone || plan.paceFullDays.size < STEP_UP_AFTER_DAYS) return null
    if (plan.stepUpSnoozedUntil > ReelsKhatmahPlanEngine.formatDateKey(now)) return null
    val index = ReelsPlanSurvey.ladder.indexOf(plan.pace)
    if (index < 0 || index + 1 > ReelsPlanSurvey.ladder.lastIndex) return null
    return ReelsPlanSurvey.ladder[index + 1]
  }

  /** Today's portion is already read, so the new pace starts with tomorrow's. */
  fun scheduleStepUp(context: Context, pace: KhatmahPace?): KhatmahPlanState {
    val next = getState(context).copy(pendingPace = pace)
    saveState(context, next)
    return next
  }

  fun snoozeStepUp(context: Context, days: Int = 30, now: Calendar = Calendar.getInstance()): KhatmahPlanState {
    val until = ReelsHijriCalendar.addDaysToDateKey(ReelsKhatmahPlanEngine.formatDateKey(now), days)
    val next = getState(context).copy(stepUpSnoozedUntil = until)
    saveState(context, next)
    return next
  }

  /** "2 pages a day", or "1 page after each Salah" for the fixed after-Salah paces. */
  fun stepUpLabel(pace: KhatmahPace, style: KhatmahScheduleStyle): String {
    if (style == KhatmahScheduleStyle.FIVE_SALAH && pace.pagesPerSalah > 0) {
      val n = pace.pagesPerSalah
      return "$n page${if (n == 1) "" else "s"} after each Salah"
    }
    val n = pace.pagesPerDay
    return "$n page${if (n == 1) "" else "s"} a day"
  }

  private fun KhatmahPlanState.toSavedPlan(): SavedKhatmahPlan = SavedKhatmahPlan(
    id = planId.ifBlank { UUID.randomUUID().toString() },
    name = planName.ifBlank { ReelsKhatmahPlanEngine.defaultPlanName(pace, 1) },
    pace = pace,
    scheduleStyle = scheduleStyle,
    currentPage = currentPage,
    dayStartPage = dayStartPage,
    activeDateKey = activeDateKey,
    dayCompletedAll = dayCompletedAll,
    completedKhatmahCount = completedKhatmahCount,
    justCompletedKhatmah = justCompletedKhatmah,
    isPaused = isPaused,
    completedBlockTimestamps = completedBlockTimestamps,
    createdAtMillis = createdAtMillis,
    completedAtMillis = completedAtMillis,
    targetEndDateKey = targetEndDateKey,
    salahs = salahs,
    paceFullDays = paceFullDays,
    pendingPace = pendingPace,
    stepUpSnoozedUntil = stepUpSnoozedUntil
  )

  private fun KhatmahPlanState.withPlan(
    plan: SavedKhatmahPlan,
    isActive: Boolean,
    isPaused: Boolean
  ): KhatmahPlanState = copy(
    planId = plan.id,
    planName = plan.name,
    isActive = isActive,
    isPaused = isPaused,
    pace = plan.pace,
    scheduleStyle = plan.scheduleStyle,
    currentPage = plan.currentPage,
    dayStartPage = plan.dayStartPage,
    activeDateKey = plan.activeDateKey,
    dayCompletedAll = plan.dayCompletedAll,
    completedKhatmahCount = plan.completedKhatmahCount,
    justCompletedKhatmah = plan.justCompletedKhatmah,
    completedBlockTimestamps = plan.completedBlockTimestamps,
    createdAtMillis = plan.createdAtMillis,
    completedAtMillis = plan.completedAtMillis,
    targetEndDateKey = plan.targetEndDateKey,
    salahs = plan.salahs,
    paceFullDays = plan.paceFullDays,
    pendingPace = plan.pendingPace,
    stepUpSnoozedUntil = plan.stepUpSnoozedUntil
  )

  private fun KhatmahPlanState.clearPlanData(): KhatmahPlanState = copy(
    isActive = false,
    isPaused = false,
    planId = "",
    planName = "",
    currentPage = 1,
    dayStartPage = 1,
    activeDateKey = "",
    dayCompletedAll = false,
    completedKhatmahCount = 0,
    justCompletedKhatmah = false,
    completedBlockTimestamps = emptyMap(),
    createdAtMillis = 0L,
    completedAtMillis = null,
    targetEndDateKey = "",
    salahs = null,
    paceFullDays = emptyList(),
    pendingPace = null,
    stepUpSnoozedUntil = ""
  )

  private fun parseTimestampMap(rawJson: String?): Map<Int, Long> {
    if (rawJson.isNullOrBlank()) return emptyMap()
    return try {
      val obj = JSONObject(rawJson)
      val result = mutableMapOf<Int, Long>()
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val idx = k.toIntOrNull() ?: continue
        val ts = obj.optLong(k, -1L)
        if (ts > 0L) result[idx] = ts
      }
      result
    } catch (_: Throwable) {
      emptyMap()
    }
  }

  private fun serializeTimestampMap(map: Map<Int, Long>): String {
    val obj = JSONObject()
    map.forEach { (idx, ts) -> obj.put(idx.toString(), ts) }
    return obj.toString()
  }

  private fun serializeSavedPlans(plans: List<SavedKhatmahPlan>): String {
    val arr = JSONArray()
    plans.forEach { p ->
      val tsObj = JSONObject()
      p.completedBlockTimestamps.forEach { (idx, ts) -> tsObj.put(idx.toString(), ts) }
      val obj = JSONObject()
        .put("id", p.id)
        .put("name", p.name)
        .put("pace", p.pace.key)
        .put("scheduleStyle", p.scheduleStyle.key)
        .put("currentPage", p.currentPage)
        .put("dayStartPage", p.dayStartPage)
        .put("activeDateKey", p.activeDateKey)
        .put("dayCompletedAll", p.dayCompletedAll)
        .put("completedKhatmahCount", p.completedKhatmahCount)
        .put("justCompletedKhatmah", p.justCompletedKhatmah)
        .put("isPaused", p.isPaused)
        .put("completedBlockTimestamps", tsObj)
        .put("createdAtMillis", p.createdAtMillis)
        .put("targetEndDateKey", p.targetEndDateKey)
      if (p.completedAtMillis != null) {
        obj.put("completedAtMillis", p.completedAtMillis)
      }
      if (p.salahs != null) {
        obj.put("salahs", JSONArray().apply { p.salahs.forEach { put(it.key) } })
      }
      if (p.paceFullDays.isNotEmpty()) {
        obj.put("paceFullDays", JSONArray().apply { p.paceFullDays.forEach { put(it) } })
      }
      if (p.pendingPace != null) obj.put("pendingPace", p.pendingPace.key)
      if (p.stepUpSnoozedUntil.isNotBlank()) obj.put("stepUpSnoozedUntil", p.stepUpSnoozedUntil)
      arr.put(obj)
    }
    return arr.toString()
  }

  private fun parseSavedPlans(rawJson: String?): List<SavedKhatmahPlan> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return try {
      val arr = JSONArray(rawJson)
      val out = ArrayList<SavedKhatmahPlan>(arr.length())
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id", "").trim()
        if (id.isEmpty()) continue
        val pace = KhatmahPace.fromKey(obj.optString("pace", ""))
        val name = obj.optString("name", "").trim()
          .ifBlank { ReelsKhatmahPlanEngine.defaultPlanName(pace, out.size + 1) }
        val tsObj = obj.optJSONObject("completedBlockTimestamps")
        val tsMap = mutableMapOf<Int, Long>()
        if (tsObj != null) {
          val keys = tsObj.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            val slotIdx = k.toIntOrNull() ?: continue
            val ts = tsObj.optLong(k, -1L)
            if (ts > 0L) tsMap[slotIdx] = ts
          }
        }
        val completedAt = if (obj.has("completedAtMillis") && !obj.isNull("completedAtMillis")) {
          obj.optLong("completedAtMillis", -1L).takeIf { it > 0L }
        } else {
          null
        }
        out.add(
          SavedKhatmahPlan(
            id = id,
            name = name,
            pace = pace,
            scheduleStyle = KhatmahScheduleStyle.fromKey(obj.optString("scheduleStyle", "")),
            currentPage = obj.optInt("currentPage", 1).coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES),
            dayStartPage = obj.optInt("dayStartPage", 1).coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES),
            activeDateKey = obj.optString("activeDateKey", ""),
            dayCompletedAll = obj.optBoolean("dayCompletedAll", false),
            completedKhatmahCount = obj.optInt("completedKhatmahCount", 0).coerceAtLeast(0),
            justCompletedKhatmah = obj.optBoolean("justCompletedKhatmah", false),
            isPaused = obj.optBoolean("isPaused", false),
            completedBlockTimestamps = tsMap,
            createdAtMillis = obj.optLong("createdAtMillis", 0L).coerceAtLeast(0L),
            completedAtMillis = completedAt,
            targetEndDateKey = obj.optString("targetEndDateKey", ""),
            salahs = obj.optJSONArray("salahs")?.let { a ->
              (0 until a.length()).mapNotNull { PrayerSlot.fromKey(a.optString(it)) }
            },
            paceFullDays = obj.optJSONArray("paceFullDays")?.let { a ->
              (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
            }.orEmpty(),
            pendingPace = obj.optString("pendingPace", "").takeIf { it.isNotBlank() }?.let { KhatmahPace.fromKey(it) },
            stepUpSnoozedUntil = obj.optString("stepUpSnoozedUntil", "")
          )
        )
      }
      out
    } catch (_: Throwable) {
      emptyList()
    }
  }

  private fun readState(context: Context): KhatmahPlanState {
    val p = prefs(context)
    val defaultPreset = ReelsPrayerTimeCalculator.findPresetByTimeZone(TimeZone.getDefault().id)
    val hasLatLon = p.contains(KEY_LAT) && p.contains(KEY_LON)
    val lat = if (hasLatLon) p.getFloat(KEY_LAT, defaultPreset.latitude.toFloat()).toDouble() else defaultPreset.latitude
    val lon = if (hasLatLon) p.getFloat(KEY_LON, defaultPreset.longitude.toFloat()).toDouble() else defaultPreset.longitude
    val city = p.getString(KEY_CITY_NAME, defaultPreset.name) ?: defaultPreset.name
    val method = PrayerCalcMethod.fromKey(p.getString(KEY_CALC_METHOD, null)) ?: defaultPreset.defaultMethod
    val madhab = if (p.contains(KEY_ASR_MADHAB)) {
      AsrMadhab.fromKey(p.getString(KEY_ASR_MADHAB, null))
    } else {
      defaultPreset.defaultMadhab
    }
    val iqamahMap = PrayerSlot.entries.associateWith { slot ->
      p.getInt(KEY_IQAMAH_PREFIX + slot.key, slot.defaultIqamahMinutes).coerceIn(0, 45)
    }

    val legacyActive = p.getBoolean(KEY_ACTIVE, false)
    val legacyPace = KhatmahPace.fromKey(p.getString(KEY_PACE, null))
    val legacyStyle = KhatmahScheduleStyle.fromKey(p.getString(KEY_SCHEDULE_STYLE, null))
    val legacyCurrentPage = p.getInt(KEY_CURRENT_PAGE, 1).coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
    val legacyDayStartPage = p.getInt(KEY_DAY_START_PAGE, 1).coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
    val legacyActiveDate = p.getString(KEY_ACTIVE_DATE, "") ?: ""
    val legacyDayCompleted = p.getBoolean(KEY_DAY_COMPLETED_ALL, false)
    val legacyCompletedCount = p.getInt(KEY_COMPLETED_COUNT, 0).coerceAtLeast(0)
    val legacyJustCompleted = p.getBoolean(KEY_JUST_COMPLETED, false)
    val legacyPaused = p.getBoolean(KEY_PAUSED, false)
    val legacyTimestamps = parseTimestampMap(p.getString(KEY_BLOCK_TIMESTAMPS_JSON, null))
    val legacyCreatedAt = p.getLong(KEY_CREATED_AT, 0L).coerceAtLeast(0L)
    val legacyTargetEndDate = p.getString(KEY_TARGET_END_DATE, "") ?: ""
    val legacyCompletedAt = if (p.contains(KEY_COMPLETED_AT)) {
      p.getLong(KEY_COMPLETED_AT, -1L).takeIf { it > 0L }
    } else {
      null
    }

    val basePrayerState = KhatmahPlanState(
      prayerTimesEnabled = p.getBoolean(KEY_PRAYER_TIMES_ENABLED, true),
      postSalahRemindersEnabled = p.getBoolean(KEY_REMINDERS_ENABLED, false),
      cityName = city,
      latitude = lat,
      longitude = lon,
      calcMethod = method,
      asrMadhab = madhab,
      iqamahOffsets = iqamahMap,
      salahBufferMinutes = p.getInt(KEY_SALAH_BUFFER_MIN, 10).coerceIn(0, 45),
      dailyReminderHour = p.getInt(KEY_DAILY_REMINDER_HOUR, 20).coerceIn(0, 23),
      dailyReminderMinute = p.getInt(KEY_DAILY_REMINDER_MINUTE, 0).coerceIn(0, 59),
      dailyAnchor = PrayerSlot.fromKey(p.getString(KEY_DAILY_ANCHOR, null))
    )

    val hasPlansKey = p.contains(KEY_SAVED_PLANS_JSON)
    val loadedPlans = if (hasPlansKey) {
      parseSavedPlans(p.getString(KEY_SAVED_PLANS_JSON, null))
    } else if (legacyActive || legacyPaused || legacyCurrentPage > 1 || legacyCompletedCount > 0) {
      val migratedId = p.getString(KEY_PLAN_ID, null)?.takeIf { it.isNotBlank() } ?: "legacy-default"
      val migratedName = p.getString(KEY_PLAN_NAME, null)?.takeIf { it.isNotBlank() }
        ?: ReelsKhatmahPlanEngine.defaultPlanName(legacyPace, 1)
      val migrated = SavedKhatmahPlan(
        id = migratedId,
        name = migratedName,
        pace = legacyPace,
        scheduleStyle = legacyStyle,
        currentPage = legacyCurrentPage,
        dayStartPage = legacyDayStartPage,
        activeDateKey = legacyActiveDate,
        dayCompletedAll = legacyDayCompleted,
        completedKhatmahCount = legacyCompletedCount,
        justCompletedKhatmah = legacyJustCompleted,
        isPaused = !legacyActive,
        completedBlockTimestamps = legacyTimestamps,
        createdAtMillis = legacyCreatedAt,
        completedAtMillis = legacyCompletedAt,
        targetEndDateKey = legacyTargetEndDate
      )
      listOf(migrated)
    } else {
      emptyList()
    }

    val storedActiveId = p.getString(KEY_ACTIVE_PLAN_ID, null)?.takeIf { it.isNotBlank() }
    val selectedPlan = loadedPlans.firstOrNull { it.id == storedActiveId }
      ?: loadedPlans.firstOrNull { !it.isPaused }
      ?: loadedPlans.firstOrNull()

    plansFlow.value = loadedPlans

    return if (selectedPlan != null) {
      basePrayerState.withPlan(
        plan = selectedPlan,
        isActive = !selectedPlan.isPaused,
        isPaused = selectedPlan.isPaused
      )
    } else {
      basePrayerState
    }
  }

  private fun saveState(context: Context, state: KhatmahPlanState) {
    val existing = plansFlow.value ?: parseSavedPlans(prefs(context).getString(KEY_SAVED_PLANS_JSON, null))
    val updatedPlans = if (state.planId.isNotBlank()) {
      val saved = state.toSavedPlan()
      var found = false
      val mapped = existing.map { entry ->
        if (entry.id == state.planId) {
          found = true
          saved
        } else if (state.isActive && !state.isPaused) {
          entry.copy(isPaused = true)
        } else {
          entry
        }
      }
      if (found) mapped else mapped + saved
    } else {
      existing
    }
    saveStateWithPlans(context, state, updatedPlans)
  }

  private fun saveStateWithPlans(
    context: Context,
    state: KhatmahPlanState,
    plans: List<SavedKhatmahPlan>
  ) {
    val editor = prefs(context).edit()
      .putBoolean(KEY_ACTIVE, state.isActive)
      .putBoolean(KEY_PAUSED, state.isPaused)
      .putString(KEY_PLAN_ID, state.planId)
      .putString(KEY_PLAN_NAME, state.planName)
      .putString(KEY_PACE, state.pace.key)
      .putString(KEY_SCHEDULE_STYLE, state.scheduleStyle.key)
      .putInt(KEY_CURRENT_PAGE, state.currentPage)
      .putInt(KEY_DAY_START_PAGE, state.dayStartPage)
      .putString(KEY_ACTIVE_DATE, state.activeDateKey)
      .putBoolean(KEY_DAY_COMPLETED_ALL, state.dayCompletedAll)
      .putInt(KEY_COMPLETED_COUNT, state.completedKhatmahCount)
      .putBoolean(KEY_JUST_COMPLETED, state.justCompletedKhatmah)
      .putString(KEY_BLOCK_TIMESTAMPS_JSON, serializeTimestampMap(state.completedBlockTimestamps))
      .putLong(KEY_CREATED_AT, state.createdAtMillis)
      .putString(KEY_TARGET_END_DATE, state.targetEndDateKey)
      .putBoolean(KEY_PRAYER_TIMES_ENABLED, state.prayerTimesEnabled)
      .putBoolean(KEY_REMINDERS_ENABLED, state.postSalahRemindersEnabled)
      .putString(KEY_CITY_NAME, state.cityName)
      .putFloat(KEY_LAT, state.latitude.toFloat())
      .putFloat(KEY_LON, state.longitude.toFloat())
      .putString(KEY_CALC_METHOD, state.calcMethod.key)
      .putString(KEY_ASR_MADHAB, state.asrMadhab.key)
      .putInt(KEY_SALAH_BUFFER_MIN, state.salahBufferMinutes)
      .putInt(KEY_DAILY_REMINDER_HOUR, state.dailyReminderHour)
      .putInt(KEY_DAILY_REMINDER_MINUTE, state.dailyReminderMinute)
      .putString(KEY_DAILY_ANCHOR, state.dailyAnchor?.key ?: "")
      .putString(KEY_SAVED_PLANS_JSON, serializeSavedPlans(plans))
      .putString(KEY_ACTIVE_PLAN_ID, state.planId)
    if (state.completedAtMillis != null) {
      editor.putLong(KEY_COMPLETED_AT, state.completedAtMillis)
    } else {
      editor.remove(KEY_COMPLETED_AT)
    }
    PrayerSlot.entries.forEach { slot ->
      editor.putInt(
        KEY_IQAMAH_PREFIX + slot.key,
        state.iqamahOffsets[slot] ?: slot.defaultIqamahMinutes
      )
    }
    editor.apply()
    plansFlow.value = plans
    stateFlow.value = state
  }
}
