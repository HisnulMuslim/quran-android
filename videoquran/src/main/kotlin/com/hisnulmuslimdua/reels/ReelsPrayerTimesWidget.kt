package com.hisnulmuslimdua.reels

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.SizeF
import android.view.View
import android.util.TypedValue
import android.widget.RemoteViews
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Hijri date shift in days (-2…+2) to match the local moon sighting. iOS: VQSettings.hijriOffset. */
object ReelsHijriAdjustment {
  val RANGE = -2..2
  private const val PREFS = "reels_hijri_prefs"
  private const val KEY_OFFSET = "offset_days"

  fun get(context: Context): Int =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_OFFSET, 0).coerceIn(RANGE)

  fun set(context: Context, days: Int) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_OFFSET, days.coerceIn(RANGE)).apply()
    ReelsPrayerTimesWidget.requestUpdate(context)
  }

  /** The Hijri date for a civil day, with the user's adjustment. */
  fun hijriFor(day: Calendar, offsetDays: Int): HijriDate {
    val shifted = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offsetDays) }
    return ReelsHijriCalendar.gregorianToHijri(
      shifted.get(Calendar.YEAR), shifted.get(Calendar.MONTH) + 1, shifted.get(Calendar.DAY_OF_MONTH)
    )
  }

  /** "25 Jumada II 1448". */
  fun label(date: HijriDate): String = "${date.day} ${ReelsHijriCalendar.hijriMonthName(date.month1Based)} ${date.year}"

  fun todayLabel(context: Context, now: Calendar = Calendar.getInstance()): String = label(hijriFor(now, get(context)))
}

internal enum class PrayerTimesRowKind(val slot: PrayerSlot?) {
  FAJR(PrayerSlot.FAJR),
  SUNRISE(null),
  DHUHR(PrayerSlot.DHUHR),
  ASR(PrayerSlot.ASR),
  MAGHRIB(PrayerSlot.MAGHRIB),
  ISHA(PrayerSlot.ISHA)
}

internal enum class PrayerRowStatus { PAST, NOW, NEXT, UPCOMING }

internal data class PrayerTimesRow(val kind: PrayerTimesRowKind, val atMillis: Long, val status: PrayerRowStatus)

internal data class PrayerTimesWidgetState(
  val nowMillis: Long,
  val cityName: String,
  /** Midday of the day shown: always today. It changes at midnight, not after Isha. */
  val dayMillis: Long,
  val hijri: HijriDate,
  val rows: List<PrayerTimesRow>,
  val next: PrayerTimesRow
)

/**
 * Home Screen "Prayer Times" widget: Fajr, Sunrise and the five prayers for the day with the Hijri
 * date. The next one is highlighted with a live countdown (a Chronometer the launcher ticks, so this
 * app never runs to count); a prayer that began in the last 30 minutes reads "Now"; 30 minutes after
 * Isha it switches to tomorrow. Nothing to configure: city and method follow the app.
 * iOS: VQPrayerTimesWidget.
 */
object ReelsPrayerTimesWidget {
  internal const val ACTION_TICK = "com.hisnulmuslimdua.reels.ACTION_PRAYER_WIDGET_TICK"
  /** How long a prayer that has begun reads "Now" (and how long Isha keeps today on screen). */
  internal const val NOW_WINDOW_MILLIS = 30 * 60_000L

  private const val TICK_REQUEST_CODE = 4610
  private const val REQUEST_OPEN = 4611
  private val worker = Executors.newSingleThreadExecutor()

  // MARK: State

  internal fun times(state: KhatmahPlanState, day: Calendar): List<Pair<PrayerTimesRowKind, Long>> {
    val schedule = ReelsPrayerTimeCalculator.calculateDailySchedule(
      year = day.get(Calendar.YEAR),
      month1Based = day.get(Calendar.MONTH) + 1,
      dayOfMonth = day.get(Calendar.DAY_OF_MONTH),
      latitude = state.latitude,
      longitude = state.longitude,
      timeZoneOffsetHours = day.timeZone.getOffset(day.timeInMillis) / 3_600_000.0,
      method = state.calcMethod,
      madhab = state.asrMadhab
    )
    return PrayerTimesRowKind.entries.map { kind ->
      kind to atMinutes(day, kind.slot?.let { schedule.minutesFor(it) } ?: schedule.sunriseMinutes)
    }
  }

  internal fun computeState(
    context: Context,
    now: Calendar = Calendar.getInstance(),
    hijriOffset: Int = ReelsHijriAdjustment.get(context)
  ): PrayerTimesWidgetState {
    val plan = ReelsKhatmahStore.getState(context)
    val nowMillis = now.timeInMillis
    val today = times(plan, now)
    val tomorrowDay = shifted(now, 1)
    val tomorrow = times(plan, tomorrowDay)
    // Today stays shown until midnight: a reading plan's Isha block is open until then.
    val shown = today
    val nextPair = (today + tomorrow).first { it.second > nowMillis }
    val current = shown.lastOrNull { (kind, at) ->
      kind != PrayerTimesRowKind.SUNRISE && at <= nowMillis && nowMillis < at + NOW_WINDOW_MILLIS
    }
    val rows = shown.map { (kind, at) ->
      val status = when {
        kind == nextPair.first && at == nextPair.second -> PrayerRowStatus.NEXT
        at > nowMillis -> PrayerRowStatus.UPCOMING
        current?.second == at -> PrayerRowStatus.NOW
        else -> PrayerRowStatus.PAST
      }
      PrayerTimesRow(kind, at, status)
    }
    val day = now
    return PrayerTimesWidgetState(
      nowMillis = nowMillis,
      cityName = plan.cityName,
      dayMillis = atMinutes(day, 12 * 60),
      hijri = ReelsHijriAdjustment.hijriFor(day, hijriOffset),
      rows = rows,
      next = PrayerTimesRow(nextPair.first, nextPair.second, PrayerRowStatus.NEXT)
    )
  }

  /** The next moment what the widget shows changes: a time arriving, "Now" ending, or midnight. */
  internal fun nextChangeMillis(context: Context, now: Calendar = Calendar.getInstance()): Long {
    val plan = ReelsKhatmahStore.getState(context)
    val nowMillis = now.timeInMillis
    val candidates = mutableListOf(atMinutes(shifted(now, 1), 0))
    for (offset in 0..1) {
      times(plan, shifted(now, offset)).forEach { (_, at) ->
        candidates += at
        candidates += at + NOW_WINDOW_MILLIS
      }
    }
    return candidates.filter { it > nowMillis }.minOrNull() ?: (nowMillis + 6 * 3_600_000L)
  }

  // MARK: Updates

  /** Re-renders every placed Prayer Times widget off the main thread (no-op when none are placed). */
  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching { manager.getAppWidgetIds(ComponentName(appContext, ReelsPrayerTimesWidgetProvider::class.java)) }
      .getOrNull() ?: return
    if (ids.isEmpty()) return
    worker.execute { runCatching { update(appContext, manager, ids) } }
  }

  private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val now = Calendar.getInstance()
    val state = computeState(context, now)
    ids.forEach { id -> manager.updateAppWidget(id, buildViews(context, state, manager.getAppWidgetOptions(id))) }
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    // Wakes only when the content changes; RTC never wakes a sleeping phone.
    // Refresh when the countdown reaches 0 (a Chronometer runs on past zero into "−0:42" until
    // then). A one-shot window is stretched to ~10 min by Android, but a 1-minute repeating alarm
    // gets only ~45 s, with no exact-alarm permission; the refresh replaces it with the next one.
    alarmManager.setRepeating(AlarmManager.RTC, nextChangeMillis(context, now), 60_000L, tickIntent(context))
  }

  internal fun cancelTick(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.cancel(tickIntent(context))
  }

  private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context,
    TICK_REQUEST_CODE,
    Intent(context, ReelsPrayerTimesWidgetProvider::class.java).setAction(ACTION_TICK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
  )

  /** Asks the launcher to place the widget (it shows its own confirmation). False when unsupported. */
  fun requestPin(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val manager = AppWidgetManager.getInstance(context) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    return runCatching {
      manager.requestPinAppWidget(ComponentName(context, ReelsPrayerTimesWidgetProvider::class.java), null, null)
    }.getOrDefault(false)
  }

  // MARK: Views

  /** TALL_NARROW: 2×3 and other tall, narrow sizes; the band list, compact (My Prayers' fix). */
  internal enum class Size { SMALL, MEDIUM, TALL_NARROW, LARGE }

  private fun buildViews(context: Context, state: PrayerTimesWidgetState, options: Bundle?): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      return RemoteViews(
        mapOf(
          SizeF(110f, 100f) to views(context, state, Size.SMALL),
          SizeF(250f, 100f) to views(context, state, Size.MEDIUM),
          SizeF(110f, 220f) to views(context, state, Size.TALL_NARROW),
          SizeF(250f, 250f) to views(context, state, Size.LARGE)
        )
      )
    }
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
    val size = when {
      width >= 250 && height >= 250 -> Size.LARGE
      height >= 220 -> Size.TALL_NARROW
      width >= 250 -> Size.MEDIUM
      else -> Size.SMALL
    }
    return views(context, state, size)
  }

  internal fun views(
    context: Context,
    state: PrayerTimesWidgetState,
    size: Size,
    theme: ReelsWidgetTheme = ReelsWidgetTheme.get(context)
  ): RemoteViews {
    val layout = when (size) {
      Size.SMALL -> R.layout.reels_widget_prayer_small
      Size.MEDIUM -> R.layout.reels_widget_prayer_medium
      Size.TALL_NARROW, Size.LARGE -> R.layout.reels_widget_prayer_large
    }
    val views = RemoteViews(context.packageName, layout)
    ReelsWidgetTheming.apply(context, views, layout, theme)
    val colors = theme.colors
    val isTallNarrow = size == Size.TALL_NARROW
    val isBandLayout = size == Size.LARGE || isTallNarrow
    views.setOnClickPendingIntent(R.id.pt_root, openIntent(context))

    val hijri = ReelsHijriAdjustment.label(state.hijri)
    val shortHijri = "${state.hijri.day} ${ReelsHijriCalendar.hijriMonthName(state.hijri.month1Based)}"
    views.setTextViewText(R.id.pt_hijri, if (size == Size.SMALL || isTallNarrow) shortHijri else hijri)
    if (isTallNarrow) views.setTextViewTextSize(R.id.pt_hijri, TypedValue.COMPLEX_UNIT_SP, 12f)
    if (size != Size.SMALL) {
      val gregorian = DateFormat.format(
        DateFormat.getBestDateTimePattern(Locale.getDefault(), if (size == Size.LARGE) "EEEEdMMMM" else "EEEdMMM"),
        Date(state.dayMillis)
      ).toString()
      views.setTextViewText(R.id.pt_date, gregorian)
      if (isTallNarrow) {
        // Two cells wide: no room for the city beside the date; the date a size smaller.
        views.setViewVisibility(R.id.pt_city, View.GONE)
        views.setTextViewTextSize(R.id.pt_date, TypedValue.COMPLEX_UNIT_SP, 11f)
      } else {
        views.setTextViewText(R.id.pt_city, state.cityName.uppercase(Locale.getDefault()))
      }
    }

    val remaining = (state.next.atMillis - System.currentTimeMillis()).coerceAtLeast(0L)
    if (isTallNarrow) {
      // "Fajr · 3:56:19" on one line instead of name, time and countdown side by side.
      views.setViewVisibility(R.id.pt_next_name, View.GONE)
      views.setViewVisibility(R.id.pt_next_time, View.GONE)
      val format = context.getString(R.string.reels_prayer_widget_next_in_fmt, rowName(context, state.next.kind), "%s")
      views.setChronometer(R.id.pt_countdown, SystemClock.elapsedRealtime() + remaining, format, true)
      views.setTextViewTextSize(R.id.pt_countdown, TypedValue.COMPLEX_UNIT_SP, 15f)
    } else {
      views.setTextViewText(R.id.pt_next_name, rowName(context, state.next.kind))
      views.setTextViewText(R.id.pt_next_time, formatTime(context, state.next.atMillis))
      views.setChronometer(R.id.pt_countdown, SystemClock.elapsedRealtime() + remaining, null, true)
    }
    views.setChronometerCountDown(R.id.pt_countdown, true)

    if (size == Size.SMALL) return views
    state.rows.forEachIndexed { index, row ->
      val ids = ROW_IDS[index]
      val color = when (row.status) {
        PrayerRowStatus.NEXT -> colors.accent
        PrayerRowStatus.NOW -> colors.gold
        PrayerRowStatus.PAST -> colors.faint
        PrayerRowStatus.UPCOMING -> colors.textSoft
      }
      views.setInt(
        ids.container,
        "setBackgroundResource",
        ReelsWidgetTheming.drawable(theme, if (isBandLayout) {
          when (row.status) {
            PrayerRowStatus.NEXT -> R.drawable.reels_widget_band_next
            PrayerRowStatus.NOW -> R.drawable.reels_widget_band_now
            else -> if (index % 2 == 0) R.drawable.reels_widget_band else R.drawable.reels_widget_band_alt
          }
        } else {
          when (row.status) {
            PrayerRowStatus.NEXT -> R.drawable.reels_widget_cell_next
            PrayerRowStatus.NOW -> R.drawable.reels_widget_cell_now
            else -> R.drawable.reels_widget_cell
          }
        })
      )
      views.setTextViewText(ids.name, rowName(context, row.kind))
      views.setTextViewText(ids.time, formatTime(context, row.atMillis, compact = size == Size.MEDIUM))
      views.setTextColor(ids.name, color)
      views.setTextColor(ids.time, color)
      if (isTallNarrow) {
        views.setTextViewTextSize(ids.name, TypedValue.COMPLEX_UNIT_SP, 13f)
        views.setTextViewTextSize(ids.time, TypedValue.COMPLEX_UNIT_SP, 13f)
        views.setViewVisibility(ids.status, View.GONE)
      } else if (size == Size.LARGE) {
        views.setTextViewText(
          ids.status,
          when (row.status) {
            PrayerRowStatus.NOW -> context.getString(R.string.reels_prayer_widget_now)
            PrayerRowStatus.NEXT -> context.getString(R.string.reels_prayer_widget_next)
            else -> ""
          }
        )
        views.setTextColor(ids.status, color)
      }
    }
    return views
  }

  private data class RowIds(val container: Int, val name: Int, val time: Int, val status: Int)

  private val ROW_IDS = listOf(
    RowIds(R.id.pt_row_0, R.id.pt_row_name_0, R.id.pt_row_time_0, R.id.pt_row_status_0),
    RowIds(R.id.pt_row_1, R.id.pt_row_name_1, R.id.pt_row_time_1, R.id.pt_row_status_1),
    RowIds(R.id.pt_row_2, R.id.pt_row_name_2, R.id.pt_row_time_2, R.id.pt_row_status_2),
    RowIds(R.id.pt_row_3, R.id.pt_row_name_3, R.id.pt_row_time_3, R.id.pt_row_status_3),
    RowIds(R.id.pt_row_4, R.id.pt_row_name_4, R.id.pt_row_time_4, R.id.pt_row_status_4),
    RowIds(R.id.pt_row_5, R.id.pt_row_name_5, R.id.pt_row_time_5, R.id.pt_row_status_5)
  )

  private fun openIntent(context: Context): PendingIntent {
    val intent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, ReelsTodayWidget.ACTION_OPEN_PRAYER_TIMES)
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, 1)
      putExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, 1)
      putExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, 1)
    }
    return PendingIntent.getActivity(context, REQUEST_OPEN, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  // MARK: Helpers

  internal fun rowName(context: Context, kind: PrayerTimesRowKind): String = context.getString(
    when (kind) {
      PrayerTimesRowKind.FAJR -> R.string.reels_khatmah_slot_fajr
      PrayerTimesRowKind.SUNRISE -> R.string.reels_prayer_widget_sunrise
      PrayerTimesRowKind.DHUHR -> R.string.reels_khatmah_slot_dhuhr
      PrayerTimesRowKind.ASR -> R.string.reels_khatmah_slot_asr
      PrayerTimesRowKind.MAGHRIB -> R.string.reels_khatmah_slot_maghrib
      PrayerTimesRowKind.ISHA -> R.string.reels_khatmah_slot_isha
    }
  )

  /** "5:01 AM", or "5:01" in the medium row where six columns share the width (12-hour clocks only). */
  private fun formatTime(context: Context, millis: Long, compact: Boolean = false): String {
    val pattern = when {
      DateFormat.is24HourFormat(context) -> "H:mm"
      compact -> "h:mm"
      else -> "h:mm a"
    }
    return DateFormat.format(pattern, Date(millis)).toString()
  }

  private fun shifted(base: Calendar, days: Int): Calendar =
    (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }

  private fun atMinutes(day: Calendar, minutes: Int): Long = (day.clone() as Calendar).apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    add(Calendar.MINUTE, minutes)
  }.timeInMillis
}

class ReelsPrayerTimesWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    ReelsPrayerTimesWidget.requestUpdate(context)
  }

  override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
    ReelsPrayerTimesWidget.requestUpdate(context)
  }

  override fun onDisabled(context: Context) {
    ReelsPrayerTimesWidget.cancelTick(context)
  }

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ReelsPrayerTimesWidget.ACTION_TICK,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_DATE_CHANGED -> ReelsPrayerTimesWidget.requestUpdate(context)
      else -> super.onReceive(context, intent)
    }
  }
}
