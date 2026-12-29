package com.quran.myprayers.widget

import android.app.AlarmManager
import androidx.core.app.AlarmManagerCompat
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.text.format.DateFormat
import com.quran.myprayers.MainActivity
import com.quran.myprayers.R
import com.quran.myprayers.core.AppLanguage
import com.quran.myprayers.core.HijriCalendar
import com.quran.myprayers.core.HijriDate
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.PrayerSlot
import com.quran.myprayers.core.PrayerTimeCalculator
import com.quran.myprayers.core.WidgetTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal enum class SalahWidgetRowStatus { PAST, NOW, NEXT, UPCOMING }

internal data class SalahWidgetRow(
  val slot: PrayerSlot,
  val atMillis: Long,
  val status: SalahWidgetRowStatus
)

internal data class ActiveIqama(
  val slot: PrayerSlot,
  val adhanMillis: Long,
  val iqamaEndMillis: Long
)

internal data class SalahWidgetState(
  val nowMillis: Long,
  val cityName: String,
  val timeZoneId: String,
  /** Midday of the day shown: always today. It changes at midnight, not after Isha. */
  val dayMillis: Long,
  val hijri: HijriDate,
  val rows: List<SalahWidgetRow>,
  val next: SalahWidgetRow,
  val activeIqama: ActiveIqama?,
  val lastThirdMillis: Long
)

internal data class SalahWidgetColors(
  val bgRes: Int,
  val cellRes: Int,
  val cellNextRes: Int,
  val cellNowRes: Int,
  val accent: Int,
  val bandNext: Int,
  val bandNow: Int,
  val nowText: Int,
  val hijri: Int,
  val text: Int,
  val secondary: Int,
  val past: Int,
  val bandEven: Int,
  val divider: Int
)

object SalahWidgets {
  internal const val EXTRA_INITIAL_TAB = "extra_initial_tab"
  internal const val TAB_PRAYER_TIMES = "prayer_times"
  internal const val TAB_CALENDAR = "calendar"

  internal fun colorsFor(theme: WidgetTheme): SalahWidgetColors = when (theme) {
    WidgetTheme.CHARCOAL -> SalahWidgetColors(
      bgRes = R.drawable.salah_widget_bg_charcoal,
      cellRes = R.drawable.salah_widget_cell,
      cellNextRes = R.drawable.salah_widget_cell_next,
      cellNowRes = R.drawable.salah_widget_cell_now,
      accent = 0xFF6FD3B8.toInt(),
      bandNext = 0x2E6FD3B8.toInt(),
      bandNow = 0x33E8C987.toInt(),
      nowText = 0xFFE8C987.toInt(),
      hijri = 0xFFE8C987.toInt(),
      text = 0xFFECEEF2.toInt(),
      secondary = 0xFFA6AAB6.toInt(),
      past = 0xB3A6AAB6.toInt(),
      bandEven = 0x7325262B.toInt(),
      divider = 0xFF383A44.toInt()
    )
    WidgetTheme.CHARCOAL_GOLD -> SalahWidgetColors(
      bgRes = R.drawable.salah_widget_bg_charcoal,
      cellRes = R.drawable.salah_widget_cell,
      cellNextRes = R.drawable.salah_widget_cell_now,
      cellNowRes = R.drawable.salah_widget_cell_now,
      accent = 0xFFE8C987.toInt(),
      bandNext = 0x2EE8C987.toInt(),
      bandNow = 0x33E8C987.toInt(),
      nowText = 0xFFE8C987.toInt(),
      hijri = 0xFFE8C987.toInt(),
      text = 0xFFECEEF2.toInt(),
      secondary = 0xFFA6AAB6.toInt(),
      past = 0xB3A6AAB6.toInt(),
      bandEven = 0x7325262B.toInt(),
      divider = 0xFF383A44.toInt()
    )
    WidgetTheme.FROSTED_GLASS -> SalahWidgetColors(
      bgRes = R.drawable.salah_widget_bg_glass,
      cellRes = R.drawable.salah_widget_cell,
      cellNextRes = R.drawable.salah_widget_cell_next,
      cellNowRes = R.drawable.salah_widget_cell_now,
      accent = 0xFF7D8CE0.toInt(),
      bandNext = 0x457D8CE0.toInt(),
      bandNow = 0x33E8C987.toInt(),
      nowText = 0xFFE8C987.toInt(),
      hijri = 0xFFE8C987.toInt(),
      text = 0xFFFFFFFF.toInt(),
      secondary = 0xB8FFFFFF.toInt(),
      past = 0x7AFFFFFF.toInt(),
      bandEven = 0x0DFFFFFF.toInt(),
      divider = 0x1FFFFFFF.toInt()
    )
    WidgetTheme.MIDNIGHT_GOLD -> SalahWidgetColors(
      bgRes = R.drawable.salah_widget_bg_midnight,
      cellRes = R.drawable.salah_widget_cell,
      cellNextRes = R.drawable.salah_widget_cell_next,
      cellNowRes = R.drawable.salah_widget_cell_now,
      accent = 0xFF7CC4FA.toInt(),
      bandNext = 0x387CC4FA.toInt(),
      bandNow = 0x33E8C987.toInt(),
      nowText = 0xFFE8C987.toInt(),
      hijri = 0xFFE8C987.toInt(),
      text = 0xFFFFFFFF.toInt(),
      secondary = 0xADFFFFFF.toInt(),
      past = 0x73FFFFFF.toInt(),
      bandEven = 0x0AFFFFFF.toInt(),
      divider = 0x1AFFFFFF.toInt()
    )
    WidgetTheme.EMERALD -> SalahWidgetColors(
      bgRes = R.drawable.salah_widget_bg,
      cellRes = R.drawable.salah_widget_cell,
      cellNextRes = R.drawable.salah_widget_cell_next,
      cellNowRes = R.drawable.salah_widget_cell_now,
      accent = 0xFF6FD3B8.toInt(),
      bandNext = 0x386FD3B8.toInt(),
      bandNow = 0x33E8C987.toInt(),
      nowText = 0xFFE8C987.toInt(),
      hijri = 0xFFE8C987.toInt(),
      text = 0xFFFFFFFF.toInt(),
      secondary = 0xADFFFFFF.toInt(),
      past = 0x7AFFFFFF.toInt(),
      bandEven = 0x0CFFFFFF.toInt(),
      divider = 0x1AFFFFFF.toInt()
    )
    WidgetTheme.LIGHT -> SalahWidgetColors(
      bgRes = R.drawable.salah_widget_bg_light,
      cellRes = R.drawable.salah_widget_cell_light,
      cellNextRes = R.drawable.salah_widget_cell_next_light,
      cellNowRes = R.drawable.salah_widget_cell_now_light,
      accent = 0xFF4758B8.toInt(),
      bandNext = 0x244758B8.toInt(),
      bandNow = 0x269A6B1E.toInt(),
      nowText = 0xFF9A6B1E.toInt(),
      hijri = 0xFF9A6B1E.toInt(),
      text = 0xFF181A20.toInt(),
      secondary = 0xFF5A5F70.toInt(),
      past = 0xFF8F95A6.toInt(),
      bandEven = 0x0A181A20.toInt(),
      divider = 0x16181A20.toInt()
    )
  }

  private fun iqamaDurationMillis(settings: PrayerSettings, slot: PrayerSlot): Long =
    if (slot.isObligatory) settings.iqamaMinutesFor(slot) * 60_000L else 0L

  internal fun computeState(
    context: Context,
    now: Calendar = Calendar.getInstance(),
    settings: PrayerSettings = PrayerPreferences.load(context)
  ): SalahWidgetState {
    val tz = TimeZone.getTimeZone(settings.timeZoneId)
    val baseDay = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis }
    val nowMillis = baseDay.timeInMillis
    val today = timesForDay(settings, baseDay, tz)
    val tomorrowDay = shifted(baseDay, 1)
    val tomorrow = timesForDay(settings, tomorrowDay, tz)
    val yesterdayDay = shifted(baseDay, -1)
    val yesterday = timesForDay(settings, yesterdayDay, tz)

    // Today's times until midnight (Isha's time runs to about then); after Isha only the next
    // prayer and its countdown look ahead to tomorrow's Fajr. Same rule as Video Quran.
    // Last night's Isha stays in the list while it, or its iqama, is still to come after midnight.
    val lastIsha = yesterday.last()
    val lastIshaPending = lastIsha.second + iqamaDurationMillis(settings, PrayerSlot.ISHA) > nowMillis
    val shown = if (lastIshaPending) today.dropLast(1) + lastIsha else today
    val nextPair = (yesterday + today + tomorrow).first { it.second > nowMillis }

    val activeIqama = shown.lastOrNull { (slot, at) ->
      val duration = iqamaDurationMillis(settings, slot)
      duration > 0L && at <= nowMillis && nowMillis < at + duration
    }?.let { (slot, at) ->
      ActiveIqama(slot = slot, adhanMillis = at, iqamaEndMillis = at + iqamaDurationMillis(settings, slot))
    }

    // While an iqama countdown runs, only that prayer is highlighted; the next one waits.
    val rows = shown.map { (slot, at) ->
      val status = when {
        activeIqama == null && slot == nextPair.first && at == nextPair.second -> SalahWidgetRowStatus.NEXT
        at > nowMillis -> SalahWidgetRowStatus.UPCOMING
        activeIqama?.slot == slot && activeIqama.adhanMillis == at -> SalahWidgetRowStatus.NOW
        else -> SalahWidgetRowStatus.PAST
      }
      SalahWidgetRow(slot, at, status)
    }

    val maghribMillis = today.first { it.first == PrayerSlot.MAGHRIB }.second
    val hijriDay = if (settings.hijriStartsAtMaghrib && nowMillis >= maghribMillis) {
      tomorrowDay
    } else {
      baseDay
    }
    val hijri = HijriCalendar.gregorianToHijri(
      year = hijriDay.get(Calendar.YEAR),
      month1Based = hijriDay.get(Calendar.MONTH) + 1,
      day = hijriDay.get(Calendar.DAY_OF_MONTH),
      offsetDays = settings.hijriOffsetDays
    )

    val todayFajrMillis = today.first().second
    val tomorrowFajrMillis = tomorrow.first().second
    val yesterdayMaghribMillis = yesterday.first { it.first == PrayerSlot.MAGHRIB }.second
    val (nightStart, nightEnd) = if (nowMillis < todayFajrMillis) {
      yesterdayMaghribMillis to todayFajrMillis
    } else {
      maghribMillis to tomorrowFajrMillis
    }
    val lastThirdMillis = nightEnd - (nightEnd - nightStart) / 3L

    val shownDay = baseDay
    return SalahWidgetState(
      nowMillis = nowMillis,
      cityName = settings.cityName,
      timeZoneId = settings.timeZoneId,
      dayMillis = atMinutes(shownDay, 12 * 60),
      hijri = hijri,
      rows = rows,
      next = SalahWidgetRow(nextPair.first, nextPair.second, SalahWidgetRowStatus.NEXT),
      activeIqama = activeIqama,
      lastThirdMillis = lastThirdMillis
    )
  }

  /**
   * Re-renders the widget when its countdown reaches 0 (a prayer or iqama starts/ends). A
   * countdown Chronometer keeps going past zero (into "−0:42") until that refresh.
   * - "Alarms & reminders" allowed: one exact allow-while-idle alarm, on the second.
   * - Not allowed: a 1-minute repeating alarm (~45 s window, no permission needed) started at
   *   the zero moment, plus an allow-while-idle backup: Battery Saver holds plain alarms back
   *   indefinitely, and only allow-while-idle ones get through. Whichever fires first refreshes
   *   the widget, which re-schedules (replaces) both for the next change.
   * Non-wakeup: with the screen off they fire as soon as the screen comes back on.
   */
  internal fun scheduleTick(
    context: Context,
    triggerAtMillis: Long,
    intent: PendingIntent,
    backupIntent: PendingIntent
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    runCatching {
      val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
      if (canExact) {
        alarmManager.cancel(backupIntent)
        AlarmManagerCompat.setExactAndAllowWhileIdle(alarmManager, AlarmManager.RTC, triggerAtMillis, intent)
      } else {
        alarmManager.setRepeating(AlarmManager.RTC, triggerAtMillis, 60_000L, intent)
        AlarmManagerCompat.setAndAllowWhileIdle(alarmManager, AlarmManager.RTC, triggerAtMillis, backupIntent)
      }
    }
  }

  internal fun nextChangeMillis(
    context: Context,
    now: Calendar = Calendar.getInstance(),
    settings: PrayerSettings = PrayerPreferences.load(context)
  ): Long {
    val tz = TimeZone.getTimeZone(settings.timeZoneId)
    val baseDay = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis }
    val nowMillis = baseDay.timeInMillis
    val candidates = mutableListOf(atMinutes(shifted(baseDay, 1), 0))
    for (offset in -1..1) {
      timesForDay(settings, shifted(baseDay, offset), tz).forEach { (slot, at) ->
        candidates += at
        val duration = iqamaDurationMillis(settings, slot)
        if (duration > 0L) candidates += at + duration
      }
    }
    return candidates.filter { it > nowMillis }.minOrNull() ?: (nowMillis + 6 * 3_600_000L)
  }

  internal fun hijriDateAt(
    settings: PrayerSettings,
    now: Calendar = Calendar.getInstance()
  ): HijriDate {
    val tz = TimeZone.getTimeZone(settings.timeZoneId)
    val localNow = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis }
    val today = timesForDay(settings, localNow, tz)
    val maghribMillis = today.first { it.first == PrayerSlot.MAGHRIB }.second
    val hijriDay = if (settings.hijriStartsAtMaghrib && localNow.timeInMillis >= maghribMillis) {
      shifted(localNow, 1)
    } else {
      localNow
    }
    return HijriCalendar.gregorianToHijri(
      year = hijriDay.get(Calendar.YEAR),
      month1Based = hijriDay.get(Calendar.MONTH) + 1,
      day = hijriDay.get(Calendar.DAY_OF_MONTH),
      offsetDays = settings.hijriOffsetDays
    )
  }

  internal fun nextDateTimeUpdateMillis(
    settings: PrayerSettings,
    now: Calendar = Calendar.getInstance()
  ): Long {
    val tz = TimeZone.getTimeZone(settings.timeZoneId)
    val localNow = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis }
    val midnight = atMinutes(shifted(localNow, 1), 0)
    if (!settings.hijriStartsAtMaghrib) return midnight
    val maghribMillis = timesForDay(settings, localNow, tz)
      .first { it.first == PrayerSlot.MAGHRIB }.second
    return if (maghribMillis > localNow.timeInMillis && maghribMillis < midnight) maghribMillis else midnight
  }

  fun updateAll(context: Context) {
    SalahPrayerTimesWidget.requestUpdate(context)
    SalahUpcomingWidget.requestUpdate(context)
    SalahDateTimeWidget.requestUpdate(context)
  }

  internal fun requestPin(
    context: Context,
    providerClass: Class<out AppWidgetProvider>
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val manager = AppWidgetManager.getInstance(context) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    return runCatching {
      manager.requestPinAppWidget(ComponentName(context, providerClass), null, null)
    }.getOrDefault(false)
  }

  internal fun openAppIntent(context: Context, requestCode: Int, initialTab: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(EXTRA_INITIAL_TAB, initialTab)
    }
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  internal fun localizedContext(context: Context, settings: PrayerSettings): Context {
    val tag = settings.language.tag
    if (tag.isEmpty()) return context
    val locale = Locale.forLanguageTag(tag)
    val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
    return context.createConfigurationContext(config)
  }

  internal fun effectiveLocale(settings: PrayerSettings): Locale = when (settings.language) {
    AppLanguage.ENGLISH -> Locale.ENGLISH
    AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
    AppLanguage.SYSTEM -> Locale.getDefault()
  }

  internal fun slotName(context: Context, slot: PrayerSlot): String = context.getString(
    when (slot) {
      PrayerSlot.FAJR -> R.string.prayer_fajr
      PrayerSlot.SUNRISE -> R.string.prayer_sunrise
      PrayerSlot.DHUHR -> R.string.prayer_dhuhr
      PrayerSlot.ASR -> R.string.prayer_asr
      PrayerSlot.MAGHRIB -> R.string.prayer_maghrib
      PrayerSlot.ISHA -> R.string.prayer_isha
    }
  )

  internal fun formatTime(
    context: Context,
    millis: Long,
    timeZoneId: String,
    locale: Locale,
    compact: Boolean = false
  ): String {
    val pattern = when {
      DateFormat.is24HourFormat(context) -> "H:mm"
      compact -> "h:mm"
      else -> "h:mm a"
    }
    return SimpleDateFormat(pattern, locale).apply {
      timeZone = TimeZone.getTimeZone(timeZoneId)
    }.format(Date(millis))
  }

  internal fun formatPattern(
    skeleton: String,
    millis: Long,
    timeZoneId: String,
    locale: Locale
  ): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return SimpleDateFormat(pattern, locale).apply {
      timeZone = TimeZone.getTimeZone(timeZoneId)
    }.format(Date(millis))
  }

  private fun timesForDay(
    settings: PrayerSettings,
    day: Calendar,
    tz: TimeZone
  ): List<Pair<PrayerSlot, Long>> {
    val schedule = PrayerTimeCalculator.calculateForDate(
      year = day.get(Calendar.YEAR),
      month1Based = day.get(Calendar.MONTH) + 1,
      dayOfMonth = day.get(Calendar.DAY_OF_MONTH),
      latitude = settings.latitude,
      longitude = settings.longitude,
      timeZone = tz,
      method = settings.calcMethod,
      madhab = settings.asrMadhab,
      ramadanIshaMinutes = settings.ramadanIshaMinutes,
      hijriOffsetDays = settings.hijriOffsetDays
    )
    return PrayerSlot.entries.map { slot ->
      slot to atMinutes(day, schedule.minutesFor(slot))
    }
  }

  private fun shifted(base: Calendar, days: Int): Calendar =
    (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }

  private fun atMinutes(day: Calendar, minutes: Int): Long = (day.clone() as Calendar).apply {
    // Set as clock time, not added to midnight, so clock-change days are not an hour off.
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, minutes)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}
