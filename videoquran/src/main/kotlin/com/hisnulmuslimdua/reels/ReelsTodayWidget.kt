package com.hisnulmuslimdua.reels

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.Bundle
import android.text.format.DateFormat
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** What the Today widget leads with (iOS VQWidgetState.Focus). */
internal sealed class TodayWidgetFocus {
  data class Night(val count: Int, val minutes: Int) : TodayWidgetFocus()
  /** Morning (Fajr–Dhuhr) or Evening (Asr–Isha) Protection, open and not yet recited or hidden. */
  data class Protection(val period: ProtectionPeriod, val summary: String, val minutes: Int) : TodayWidgetFocus()
  /** `readyAtMinutes` is null when the block is due now. */
  data class Block(val block: KhatmahBlock, val readyAtMinutes: Int?) : TodayWidgetFocus()
  data class PlanDone(val pagesToday: Int) : TodayWidgetFocus()
  data class ContinueReading(val sura: Int, val ayah: Int, val surahName: String, val page: Int) : TodayWidgetFocus()
  data object StartPlan : TodayWidgetFocus()
}

internal data class TodayWidgetPrayer(val slot: PrayerSlot, val atMillis: Long)

internal data class TodayWidgetState(
  val nowMillis: Long,
  val cityName: String,
  val today: List<TodayWidgetPrayer>,
  val next: TodayWidgetPrayer,
  val focus: TodayWidgetFocus,
  val juz: Int?
)

/**
 * Home Screen "Today" widget: next prayer with a live countdown, and what to read now (the plan's
 * next block, Before Sleep or Morning & Evening while it is open, or Continue Reading). Nothing to configure: it follows
 * the app's city, plan and Before Sleep settings. Updates itself at each change (prayer, block due,
 * Before Sleep opening, midnight) and whenever the app's state changes. iOS: VideoQuranWidgets.
 */
object ReelsTodayWidget {
  internal const val ACTION_TICK = "com.hisnulmuslimdua.reels.ACTION_TODAY_WIDGET_TICK"
  /** Opens the Reading Plan sheet (notification-style action on ReelsMainActivity). */
  const val ACTION_OPEN_PLAN = "widget_open_plan"
  /** Opens the Prayer Times sheet (both widgets' prayer area). */
  const val ACTION_OPEN_PRAYER_TIMES = "widget_open_prayer_times"

  private const val TICK_REQUEST_CODE = 4600
  private const val REQUEST_NIGHT = 4601
  private const val REQUEST_READ = 4602
  private const val REQUEST_PLAN = 4603
  private const val REQUEST_CONTINUE = 4604
  private const val REQUEST_PRAYERS = 4605
  private const val REQUEST_PROTECTION = 4606
  private const val PLAN_TIP_PREFS = "reels_today_widget_prefs"
  private const val KEY_PLAN_TIP_SHOWN = "plan_tip_shown"

  private val worker = Executors.newSingleThreadExecutor()

  // MARK: State

  internal fun prayerTimes(state: KhatmahPlanState, day: Calendar): List<TodayWidgetPrayer> {
    val tz = day.timeZone
    val schedule = ReelsPrayerTimeCalculator.calculateDailySchedule(
      year = day.get(Calendar.YEAR),
      month1Based = day.get(Calendar.MONTH) + 1,
      dayOfMonth = day.get(Calendar.DAY_OF_MONTH),
      latitude = state.latitude,
      longitude = state.longitude,
      timeZoneOffsetHours = tz.getOffset(day.timeInMillis) / 3_600_000.0,
      method = state.calcMethod,
      madhab = state.asrMadhab
    )
    return PrayerSlot.entries.map { TodayWidgetPrayer(it, atMinutes(day, schedule.minutesFor(it))) }
  }

  internal fun computeState(context: Context, now: Calendar = Calendar.getInstance()): TodayWidgetState {
    val plan = ReelsKhatmahStore.getState(context)
    val nowMillis = now.timeInMillis
    val today = prayerTimes(plan, now)
    val tomorrow = prayerTimes(plan, shifted(now, 1))
    val next = (today + tomorrow).firstOrNull { it.atMillis > nowMillis } ?: tomorrow.first()

    val snapshot = if (plan.isActive && !plan.isPaused) {
      ReelsKhatmahStore.buildSnapshot(context, { surahNameForPage(context, it) }, now)
    } else null

    // Before Sleep leads while it is open (time-bound, like on Home).
    val nightKey = ReelsNightRecitation.visibleNightKey(context, now)
    val focus: TodayWidgetFocus = if (nightKey != null && !ReelsNightRecitation.isCompleted(context, nightKey)) {
      val items = ReelsNightRecitation.getSelectedItems(context)
      TodayWidgetFocus.Night(items.size, ReelsNightRecitation.totalApproxMinutes(items))
    } else if (protectionFocus(context, now) != null) {
      // Then Morning & Evening while its window is open (it never overlaps Before Sleep).
      protectionFocus(context, now)!!
    } else if (snapshot != null) {
      val block = snapshot.nextPendingBlock
      if (snapshot.isAllTodayDone || block == null) {
        TodayWidgetFocus.PlanDone(snapshot.blocks.sumOf { it.pageCount })
      } else {
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        TodayWidgetFocus.Block(block, block.reminderMinutes?.takeIf { it > nowMinutes })
      }
    } else {
      val last = ReelsPreferences.getLastRead(context)
      if (last != null) {
        val page = ReelsQuranRepository.quranInfo.getPageFromSuraAyah(last.first, last.second)
        TodayWidgetFocus.ContinueReading(last.first, last.second, surahName(context, last.first), page)
      } else {
        TodayWidgetFocus.StartPlan
      }
    }
    return TodayWidgetState(nowMillis, plan.cityName, today, next, focus, snapshot?.currentJuz)
  }

  private fun protectionFocus(context: Context, now: Calendar): TodayWidgetFocus.Protection? {
    val window = ReelsProtection.visibleWindow(context, now) ?: return null
    if (ReelsProtection.isCompleted(context, window.key)) return null
    val items = ReelsProtection.getSelectedItems(context)
    // Short, for the narrow card: "Kursi & 3 Quls".
    val summary = items.joinToString(" & ") {
      context.getString(if (it == ProtectionItem.AYAT_AL_KURSI) R.string.reels_widget_short_kursi else R.string.reels_widget_short_quls)
    }
    return TodayWidgetFocus.Protection(window.period, summary, ReelsProtection.totalApproxMinutes(items))
  }

  /** The next moment what the widget shows changes. */
  internal fun nextChangeMillis(context: Context, now: Calendar = Calendar.getInstance()): Long {
    val plan = ReelsKhatmahStore.getState(context)
    val nowMillis = now.timeInMillis
    val candidates = mutableListOf<Long>()
    for (offset in 0..1) {
      val day = shifted(now, offset)
      candidates += prayerTimes(plan, day).map { it.atMillis }
      if (ReelsNightRecitation.isEnabled(context)) {
        candidates += atMinutes(day, ReelsNightRecitation.windowFor(context, day).first)
      }
    }
    candidates += atMinutes(shifted(now, 1), 0) // midnight: a new plan day
    if (plan.isActive && !plan.isPaused) {
      val snapshot = ReelsKhatmahStore.buildSnapshot(context, { surahNameForPage(context, it) }, now)
      candidates += snapshot.blocks.mapNotNull { it.reminderMinutes }.map { atMinutes(now, it) }
    }
    return candidates.filter { it > nowMillis }.minOrNull() ?: (nowMillis + 6 * 3_600_000L)
  }

  // MARK: Updates

  /** Re-renders every placed widget off the main thread (no-op when none are placed). */
  fun requestUpdate(context: Context) {
    // Every caller (plan, city, Before Sleep, app backgrounded) also matters to Prayer Times.
    ReelsPrayerTimesWidget.requestUpdate(context)
    ReelsRecitationsWidget.requestUpdate(context)
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching { manager.getAppWidgetIds(ComponentName(appContext, ReelsTodayWidgetProvider::class.java)) }
      .getOrNull() ?: return
    if (ids.isEmpty()) return
    worker.execute { runCatching { update(appContext, manager, ids) } }
  }

  internal fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val now = Calendar.getInstance()
    val state = computeState(context, now)
    ids.forEach { id -> manager.updateAppWidget(id, buildViews(context, state, manager.getAppWidgetOptions(id))) }
    scheduleTick(context, nextChangeMillis(context, now))
  }

  private fun scheduleTick(context: Context, atMillis: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    // Wakes only when the content changes (prayer, block, Before Sleep): the countdown itself is a
    // Chronometer the launcher ticks while it is on screen, so this app never runs to count.
    // Refresh when the countdown reaches 0 (a Chronometer runs on past zero into "−0:42" until
    // then). A one-shot window is stretched to ~10 min by Android, but a 1-minute repeating alarm
    // gets only ~45 s, with no exact-alarm permission; the refresh replaces it with the next one.
    alarmManager.setRepeating(AlarmManager.RTC, atMillis, 60_000L, tickIntent(context))
  }

  internal fun cancelTick(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.cancel(tickIntent(context))
  }

  private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context,
    TICK_REQUEST_CODE,
    Intent(context, ReelsTodayWidgetProvider::class.java).setAction(ACTION_TICK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
  )

  // MARK: Add to Home Screen

  /** Asks the launcher to place the widget (it shows its own confirmation). False when unsupported. */
  fun requestPin(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val manager = AppWidgetManager.getInstance(context) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    return runCatching {
      manager.requestPinAppWidget(ComponentName(context, ReelsTodayWidgetProvider::class.java), null, null)
    }.getOrDefault(false)
  }

  fun isPinSupported(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true

  /** Once, after the first reading plan is created: point at the widget (iOS offerAfterPlanCreated). */
  fun offerAfterPlanCreated(context: Context) {
    val prefs = context.getSharedPreferences(PLAN_TIP_PREFS, Context.MODE_PRIVATE)
    if (prefs.getBoolean(KEY_PLAN_TIP_SHOWN, false) || !isPinSupported(context)) return
    prefs.edit().putBoolean(KEY_PLAN_TIP_SHOWN, true).apply()
    ReelsUndoBus.show(
      text = context.getString(R.string.reels_widget_plan_tip),
      actionLabel = context.getString(R.string.reels_widget_plan_tip_action)
    ) { requestPin(context) }
  }

  // MARK: Views

  internal enum class Size { SMALL, MEDIUM, LARGE }

  private fun buildViews(context: Context, state: TodayWidgetState, options: Bundle?): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      return RemoteViews(
        mapOf(
          SizeF(110f, 100f) to views(context, state, Size.SMALL),
          SizeF(250f, 100f) to views(context, state, Size.MEDIUM),
          SizeF(250f, 250f) to views(context, state, Size.LARGE)
        )
      )
    }
    // Portrait: the widget is min-width wide and max-height tall.
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
    val size = when {
      width >= 250 && height >= 250 -> Size.LARGE
      width >= 250 -> Size.MEDIUM
      else -> Size.SMALL
    }
    return views(context, state, size)
  }

  internal fun views(
    context: Context,
    state: TodayWidgetState,
    size: Size,
    theme: ReelsWidgetTheme = ReelsWidgetTheme.get(context)
  ): RemoteViews {
    val layout = when (size) {
      Size.SMALL -> R.layout.reels_widget_today_small
      Size.MEDIUM -> R.layout.reels_widget_today_medium
      Size.LARGE -> R.layout.reels_widget_today_large
    }
    val views = RemoteViews(context.packageName, layout)
    ReelsWidgetTheming.apply(context, views, layout, theme)
    val colors = theme.colors
    val focusIntent = focusIntent(context, state.focus)
    val prayersIntent = mainIntent(context, REQUEST_PRAYERS, ACTION_OPEN_PRAYER_TIMES, 1, 1)

    views.setTextViewText(R.id.widget_city, state.cityName.uppercase(Locale.getDefault()))
    views.setTextViewText(R.id.widget_prayer_name, slotName(context, state.next.slot))
    views.setTextViewText(R.id.widget_prayer_time, formatTime(context, state.next.atMillis))
    val remaining = (state.next.atMillis - System.currentTimeMillis()).coerceAtLeast(0L)
    views.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + remaining, null, true)
    views.setChronometerCountDown(R.id.widget_countdown, true)

    when (size) {
      Size.SMALL -> {
        views.setTextViewText(R.id.widget_focus_short, focusShort(context, state.focus))
        views.setOnClickPendingIntent(R.id.widget_root, focusIntent)
      }
      Size.MEDIUM, Size.LARGE -> {
        bindFocusCard(context, views, state, theme)
        views.setOnClickPendingIntent(R.id.widget_prayer_area, prayersIntent)
        views.setOnClickPendingIntent(R.id.widget_focus_card, focusIntent)
      }
    }
    if (size == Size.LARGE) {
      views.setTextViewText(
        R.id.widget_date,
        DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"), Date(state.nowMillis))
      )
      val cells = listOf(
        Triple(R.id.widget_cell_0, R.id.widget_cell_name_0, R.id.widget_cell_time_0),
        Triple(R.id.widget_cell_1, R.id.widget_cell_name_1, R.id.widget_cell_time_1),
        Triple(R.id.widget_cell_2, R.id.widget_cell_name_2, R.id.widget_cell_time_2),
        Triple(R.id.widget_cell_3, R.id.widget_cell_name_3, R.id.widget_cell_time_3),
        Triple(R.id.widget_cell_4, R.id.widget_cell_name_4, R.id.widget_cell_time_4)
      )
      state.today.zip(cells).forEach { (prayer, ids) ->
        val isNext = prayer.slot == state.next.slot && prayer.atMillis == state.next.atMillis
        val isPast = prayer.atMillis <= state.nowMillis
        val color = when {
          isNext -> colors.accent
          isPast -> colors.secondary
          else -> colors.textSoft
        }
        views.setInt(
          ids.first,
          "setBackgroundResource",
          ReelsWidgetTheming.drawable(theme, if (isNext) R.drawable.reels_widget_cell_next else R.drawable.reels_widget_cell)
        )
        views.setTextViewText(ids.second, slotName(context, prayer.slot))
        views.setTextViewText(ids.third, formatTime(context, prayer.atMillis))
        views.setTextColor(ids.second, color)
        views.setTextColor(ids.third, color)
      }
    }
    return views
  }

  private fun bindFocusCard(context: Context, views: RemoteViews, state: TodayWidgetState, theme: ReelsWidgetTheme) {
    val colors = theme.colors
    val focus = state.focus
    val isNight = focus is TodayWidgetFocus.Night || focus is TodayWidgetFocus.Protection
    views.setTextViewText(
      R.id.widget_focus_label,
      context.getString(
        when (focus) {
          is TodayWidgetFocus.Night -> R.string.reels_widget_label_night
          is TodayWidgetFocus.Protection ->
            if (focus.period == ProtectionPeriod.MORNING) R.string.reels_widget_label_morning else R.string.reels_widget_label_evening
          is TodayWidgetFocus.ContinueReading -> R.string.reels_widget_label_continue
          else -> R.string.reels_widget_label_plan
        }
      )
    )
    views.setTextColor(R.id.widget_focus_label, if (isNight) colors.gold else colors.secondary)
    views.setTextViewText(R.id.widget_focus_title, focusTitle(context, focus))
    views.setTextViewText(R.id.widget_focus_detail, focusDetail(context, focus))
    val sub = when (focus) {
      is TodayWidgetFocus.Block -> focus.block.surahSpanLabel.ifBlank { null }
      is TodayWidgetFocus.PlanDone -> state.juz?.let { context.getString(R.string.reels_widget_juz_fmt, it) }
      is TodayWidgetFocus.Protection -> context.getString(R.string.reels_widget_minutes_fmt, focus.minutes)
      else -> null
    }
    views.setTextViewText(R.id.widget_focus_sub, sub ?: "")
    views.setViewVisibility(R.id.widget_focus_sub, if (sub == null) View.GONE else View.VISIBLE)

    val status = when (focus) {
      is TodayWidgetFocus.Block -> focus.readyAtMinutes?.let {
        context.getString(R.string.reels_widget_from_fmt, ReelsPrayerTimeCalculator.formatMinutes12h(it))
      } ?: context.getString(R.string.reels_widget_ready_now)
      is TodayWidgetFocus.PlanDone -> context.getString(R.string.reels_widget_done)
      is TodayWidgetFocus.Protection -> context.getString(focus.period.untilRes).replaceFirstChar { it.uppercase() }
      else -> ""
    }
    views.setTextViewText(R.id.widget_focus_status, status)
    views.setTextColor(
      R.id.widget_focus_status,
      if ((focus is TodayWidgetFocus.Block && focus.readyAtMinutes != null) || focus is TodayWidgetFocus.Protection) colors.secondary else colors.accent
    )

    val action = when (focus) {
      is TodayWidgetFocus.Night, is TodayWidgetFocus.Protection -> R.string.reels_widget_action_recite
      is TodayWidgetFocus.Block, is TodayWidgetFocus.ContinueReading -> R.string.reels_widget_action_read
      is TodayWidgetFocus.StartPlan -> R.string.reels_widget_action_start
      is TodayWidgetFocus.PlanDone -> null
    }
    if (action == null) {
      views.setViewVisibility(R.id.widget_focus_action, View.GONE)
    } else {
      views.setViewVisibility(R.id.widget_focus_action, View.VISIBLE)
      views.setTextViewText(R.id.widget_focus_action, context.getString(action))
      views.setInt(
        R.id.widget_focus_action,
        "setBackgroundResource",
        ReelsWidgetTheming.drawable(theme, if (isNight) R.drawable.reels_widget_pill_gold else R.drawable.reels_widget_pill)
      )
      views.setTextColor(R.id.widget_focus_action, colors.onAccent)
    }
  }

  private fun focusTitle(context: Context, focus: TodayWidgetFocus): String = when (focus) {
    is TodayWidgetFocus.Night -> context.getString(R.string.reels_widget_night_title)
    is TodayWidgetFocus.Protection -> context.getString(focus.period.titleRes)
    is TodayWidgetFocus.Block -> focus.block.prayerSlot
      ?.let { context.getString(R.string.reels_widget_after_fmt, slotName(context, it)) }
      ?: context.getString(R.string.reels_widget_daily_block)
    is TodayWidgetFocus.PlanDone -> context.getString(R.string.reels_widget_done_title)
    is TodayWidgetFocus.ContinueReading -> focus.surahName
    TodayWidgetFocus.StartPlan -> context.getString(R.string.reels_widget_start_title)
  }

  private fun focusDetail(context: Context, focus: TodayWidgetFocus): String = when (focus) {
    is TodayWidgetFocus.Night -> context.resources.getQuantityString(
      R.plurals.reels_widget_night_detail, focus.count, focus.count, focus.minutes
    )
    is TodayWidgetFocus.Protection -> focus.summary
    is TodayWidgetFocus.Block -> pagesLabel(context, focus.block)
    is TodayWidgetFocus.PlanDone -> context.getString(R.string.reels_widget_done_detail_fmt, focus.pagesToday)
    is TodayWidgetFocus.ContinueReading -> context.getString(R.string.reels_widget_page_fmt, focus.page)
    TodayWidgetFocus.StartPlan -> context.getString(R.string.reels_widget_start_detail)
  }

  private fun focusShort(context: Context, focus: TodayWidgetFocus): String = when (focus) {
    is TodayWidgetFocus.Night -> context.getString(R.string.reels_widget_short_night)
    is TodayWidgetFocus.Protection -> context.getString(
      if (focus.period == ProtectionPeriod.MORNING) R.string.reels_widget_short_morning else R.string.reels_widget_short_evening
    )
    is TodayWidgetFocus.Block -> context.getString(
      R.string.reels_widget_short_block_fmt,
      focus.block.prayerSlot?.let { slotName(context, it) } ?: context.getString(R.string.reels_widget_daily_block),
      if (focus.block.startPage == focus.block.endPage) "${focus.block.startPage}" else "${focus.block.startPage}–${focus.block.endPage}"
    )
    is TodayWidgetFocus.PlanDone -> context.getString(R.string.reels_widget_short_done)
    is TodayWidgetFocus.ContinueReading -> context.getString(R.string.reels_widget_short_continue_fmt, focus.surahName, focus.page)
    TodayWidgetFocus.StartPlan -> context.getString(R.string.reels_widget_short_start)
  }

  private fun pagesLabel(context: Context, block: KhatmahBlock): String =
    if (block.startPage == block.endPage) context.getString(R.string.reels_widget_page_fmt, block.startPage)
    else context.getString(R.string.reels_widget_pages_fmt, block.startPage, block.endPage)

  private fun focusIntent(context: Context, focus: TodayWidgetFocus): PendingIntent = when (focus) {
    is TodayWidgetFocus.Night -> mainIntent(context, REQUEST_NIGHT, ReelsNightReminder.ACTION_NIGHT_RECITE, 67, 1)
    is TodayWidgetFocus.Protection ->
      mainIntent(context, REQUEST_PROTECTION, ReelsProtectionReminder.ACTION_PROTECTION_RECITE, 2, 255, tag = focus.period.key)
    is TodayWidgetFocus.Block -> {
      val info = ReelsQuranRepository.quranInfo
      val page = focus.block.resumePage.coerceIn(focus.block.startPage, focus.block.endPage)
      mainIntent(
        context, REQUEST_READ, ReelsKhatmahReminderManager.ACTION_KHATMAH_READ,
        info.getSuraOnPage(page).coerceIn(1, 114), info.getFirstAyahOnPage(page).coerceAtLeast(1)
      )
    }
    is TodayWidgetFocus.ContinueReading ->
      mainIntent(context, REQUEST_CONTINUE, ReelsKhatmahReminderManager.ACTION_KHATMAH_READ, focus.sura, focus.ayah)
    is TodayWidgetFocus.PlanDone, TodayWidgetFocus.StartPlan -> mainIntent(context, REQUEST_PLAN, ACTION_OPEN_PLAN, 1, 1)
  }

  private fun mainIntent(context: Context, requestCode: Int, action: String, sura: Int, ayah: Int, tag: String? = null): PendingIntent {
    val intent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, action)
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, sura)
      putExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, ayah)
      putExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, ayah)
      tag?.let { putExtra(ReelsDailyNotificationManager.EXTRA_TAG, it) }
    }
    return PendingIntent.getActivity(
      context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  // MARK: Helpers

  private fun shifted(base: Calendar, days: Int): Calendar =
    (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }

  private fun atMinutes(day: Calendar, minutes: Int): Long = (day.clone() as Calendar).apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    add(Calendar.MINUTE, minutes)
  }.timeInMillis

  private fun formatTime(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

  private fun slotName(context: Context, slot: PrayerSlot): String = context.getString(
    when (slot) {
      PrayerSlot.FAJR -> R.string.reels_khatmah_slot_fajr
      PrayerSlot.DHUHR -> R.string.reels_khatmah_slot_dhuhr
      PrayerSlot.ASR -> R.string.reels_khatmah_slot_asr
      PrayerSlot.MAGHRIB -> R.string.reels_khatmah_slot_maghrib
      PrayerSlot.ISHA -> R.string.reels_khatmah_slot_isha
    }
  )

  private fun surahName(context: Context, sura: Int): String =
    ReelsQuranRepository.loadSurahList(context).firstOrNull { it.number == sura }?.name ?: "Surah $sura"

  internal fun surahNameForPage(context: Context, page: Int): String =
    surahName(context, ReelsQuranRepository.quranInfo.getSuraOnPage(page.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)))

}

class ReelsTodayWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    ReelsTodayWidget.requestUpdate(context)
  }

  override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
    ReelsTodayWidget.requestUpdate(context)
  }

  override fun onDisabled(context: Context) {
    ReelsTodayWidget.cancelTick(context)
  }

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ReelsTodayWidget.ACTION_TICK,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_DATE_CHANGED,
      Intent.ACTION_BOOT_COMPLETED -> ReelsTodayWidget.requestUpdate(context)
      else -> super.onReceive(context, intent)
    }
  }
}
