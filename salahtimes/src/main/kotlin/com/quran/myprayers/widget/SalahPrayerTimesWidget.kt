package com.quran.myprayers.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.quran.myprayers.R
import com.quran.myprayers.core.HijriCalendar
import com.quran.myprayers.core.PrayerPreferences
import java.util.Calendar
import java.util.concurrent.Executors

object SalahPrayerTimesWidget {
  internal const val ACTION_TICK = "com.quran.myprayers.ACTION_SALAH_PRAYER_WIDGET_TICK"
  private const val TICK_REQUEST_CODE = 5610
  private const val OPEN_REQUEST_CODE = 5611
  private val worker = Executors.newSingleThreadExecutor()

  internal enum class Size { SMALL, MEDIUM, TALL_NARROW, LARGE }

  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching {
      manager.getAppWidgetIds(ComponentName(appContext, SalahPrayerTimesWidgetProvider::class.java))
    }.getOrNull() ?: return
    if (ids.isEmpty()) return
    worker.execute { runCatching { update(appContext, manager, ids) } }
  }

  private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val now = Calendar.getInstance()
    val state = SalahWidgets.computeState(context, now)
    ids.forEach { id ->
      manager.updateAppWidget(id, buildViews(context, state, manager.getAppWidgetOptions(id)))
    }
    SalahWidgets.scheduleTick(
      context,
      SalahWidgets.nextChangeMillis(context, now),
      tickIntent(context),
      tickIntent(context, backup = true)
    )
  }

  internal fun cancelTick(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.cancel(tickIntent(context))
    alarmManager.cancel(tickIntent(context, backup = true))
  }

  private fun tickIntent(context: Context, backup: Boolean = false): PendingIntent = PendingIntent.getBroadcast(
    context,
    if (backup) TICK_REQUEST_CODE + 50 else TICK_REQUEST_CODE,
    Intent(context, SalahPrayerTimesWidgetProvider::class.java).setAction(ACTION_TICK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
  )

  fun requestPin(context: Context): Boolean =
    SalahWidgets.requestPin(context, SalahPrayerTimesWidgetProvider::class.java)

  private fun buildViews(context: Context, state: SalahWidgetState, options: Bundle?): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      return RemoteViews(
        mapOf(
          SizeF(110f, 100f) to views(context, state, Size.SMALL),
          SizeF(250f, 100f) to views(context, state, Size.MEDIUM),
          SizeF(110f, 220f) to views(context, state, Size.TALL_NARROW),
          SizeF(230f, 220f) to views(context, state, Size.LARGE)
        )
      )
    }
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
    val size = when {
      width >= 230 && height >= 220 -> Size.LARGE
      height >= 220 -> Size.TALL_NARROW
      width >= 250 -> Size.MEDIUM
      else -> Size.SMALL
    }
    return views(context, state, size)
  }

  internal fun views(context: Context, state: SalahWidgetState, size: Size): RemoteViews {
    val settings = PrayerPreferences.load(context)
    val colors = SalahWidgets.colorsFor(settings.widgetTheme)
    val locContext = SalahWidgets.localizedContext(context, settings)
    val locale = SalahWidgets.effectiveLocale(settings)
    val isBandLayout = size == Size.LARGE || size == Size.TALL_NARROW
    val isTallNarrow = size == Size.TALL_NARROW

    val views = RemoteViews(
      context.packageName,
      when (size) {
        Size.SMALL -> R.layout.salah_widget_prayer_small
        Size.MEDIUM -> R.layout.salah_widget_prayer_medium
        Size.TALL_NARROW, Size.LARGE -> R.layout.salah_widget_prayer_large
      }
    )
    views.setInt(R.id.st_root, "setBackgroundResource", colors.bgRes)
    views.setOnClickPendingIntent(
      R.id.st_root,
      SalahWidgets.openAppIntent(context, OPEN_REQUEST_CODE, SalahWidgets.TAB_PRAYER_TIMES)
    )

    val hijriMonth = HijriCalendar.hijriMonthName(state.hijri.month1Based, locale)
    val hijriText = if (size == Size.SMALL || isTallNarrow) {
      "${state.hijri.day} $hijriMonth"
    } else {
      "${state.hijri.day} $hijriMonth ${state.hijri.year}"
    }
    views.setTextViewText(R.id.st_hijri, hijriText)
    views.setTextColor(R.id.st_hijri, colors.hijri)
    if (isTallNarrow) {
      views.setTextViewTextSize(R.id.st_hijri, TypedValue.COMPLEX_UNIT_SP, 11f)
    }

    if (size != Size.SMALL) {
      if (isTallNarrow) {
        views.setViewVisibility(R.id.st_city, View.GONE)
        val gregorian = SalahWidgets.formatPattern("EEEdMMM", state.dayMillis, state.timeZoneId, locale)
        views.setViewVisibility(R.id.st_date, View.VISIBLE)
        views.setTextViewText(
          R.id.st_date,
          gregorian
        )
        views.setTextColor(R.id.st_date, colors.secondary)
        views.setTextViewTextSize(R.id.st_date, TypedValue.COMPLEX_UNIT_SP, 11f)
      } else {
        val gregorian = SalahWidgets.formatPattern("EEEdMMM", state.dayMillis, state.timeZoneId, locale)
        views.setViewVisibility(R.id.st_date, View.VISIBLE)
        views.setTextViewText(
          R.id.st_date,
          gregorian
        )
        views.setTextColor(R.id.st_date, colors.secondary)
        if (size == Size.LARGE) {
          views.setViewVisibility(R.id.st_city, View.VISIBLE)
          views.setTextViewText(R.id.st_city, state.cityName.uppercase(locale))
          views.setTextColor(R.id.st_city, colors.secondary)
        }
      }
      if (isBandLayout) {
        views.setInt(R.id.st_header_div, "setBackgroundColor", colors.divider)
        DIVIDER_IDS.forEach { divId ->
          views.setInt(divId, "setBackgroundColor", colors.divider)
        }
        views.setInt(R.id.st_last_third_div, "setBackgroundColor", colors.divider)
      }
    }

    val activeIqama = state.activeIqama
    if (isTallNarrow) {
      views.setViewVisibility(R.id.st_next_name, View.GONE)
      views.setViewVisibility(R.id.st_next_time, View.GONE)
      val (targetMillis, formatStr, tintColor) = if (activeIqama != null) {
        Triple(
          activeIqama.iqamaEndMillis,
          locContext.getString(R.string.iqama_short_fmt),
          colors.nowText
        )
      } else {
        val nextName = SalahWidgets.slotName(locContext, state.next.slot)
        Triple(
          state.next.atMillis,
          locContext.getString(R.string.widget_prayer_in_fmt, nextName, "%s"),
          colors.accent
        )
      }
      val remaining = (targetMillis - System.currentTimeMillis()).coerceAtLeast(0L)
      views.setChronometer(R.id.st_countdown, SystemClock.elapsedRealtime() + remaining, formatStr, true)
      views.setChronometerCountDown(R.id.st_countdown, true)
      views.setTextColor(R.id.st_countdown, tintColor)
      views.setTextViewTextSize(R.id.st_countdown, TypedValue.COMPLEX_UNIT_SP, if (activeIqama != null) 16f else 14f)
    } else if (activeIqama != null) {
      views.setViewVisibility(R.id.st_next_name, View.VISIBLE)
      views.setViewVisibility(R.id.st_next_time, if (isBandLayout) View.GONE else View.VISIBLE)
      views.setTextViewText(R.id.st_next_name, SalahWidgets.slotName(locContext, activeIqama.slot))
      views.setTextColor(R.id.st_next_name, colors.nowText)
      if (!isBandLayout) {
        views.setTextViewText(
          R.id.st_next_time,
          SalahWidgets.formatTime(context, activeIqama.adhanMillis, state.timeZoneId, locale)
        )
        views.setTextColor(R.id.st_next_time, colors.secondary)
      }
      val remaining = (activeIqama.iqamaEndMillis - System.currentTimeMillis()).coerceAtLeast(0L)
      views.setChronometer(
        R.id.st_countdown,
        SystemClock.elapsedRealtime() + remaining,
        locContext.getString(R.string.iqama_short_fmt),
        true
      )
      views.setChronometerCountDown(R.id.st_countdown, true)
      views.setTextColor(R.id.st_countdown, colors.nowText)
    } else {
      views.setViewVisibility(R.id.st_next_name, View.VISIBLE)
      views.setViewVisibility(R.id.st_next_time, if (isBandLayout) View.GONE else View.VISIBLE)
      views.setTextViewText(R.id.st_next_name, SalahWidgets.slotName(locContext, state.next.slot))
      views.setTextColor(R.id.st_next_name, colors.text)
      if (!isBandLayout) {
        views.setTextViewText(
          R.id.st_next_time,
          SalahWidgets.formatTime(context, state.next.atMillis, state.timeZoneId, locale)
        )
        views.setTextColor(R.id.st_next_time, colors.secondary)
      }
      val remaining = (state.next.atMillis - System.currentTimeMillis()).coerceAtLeast(0L)
      views.setChronometer(R.id.st_countdown, SystemClock.elapsedRealtime() + remaining, null, true)
      views.setChronometerCountDown(R.id.st_countdown, true)
      views.setTextColor(R.id.st_countdown, colors.accent)
    }

    // Prayer Times widget only: while the iqama counts down, sit it on a soft pill in the
    // same "now" tint as the current prayer's row, so the two read as one.
    if (isBandLayout) {
      if (activeIqama != null) {
        val density = context.resources.displayMetrics.density
        val h = (10 * density).toInt()
        val v = (3 * density).toInt()
        views.setInt(R.id.st_countdown, "setBackgroundResource", colors.cellNowRes)
        views.setViewPadding(R.id.st_countdown, h, v, h, v)
      } else {
        views.setInt(R.id.st_countdown, "setBackgroundResource", 0)
        views.setViewPadding(R.id.st_countdown, 0, 0, 0, 0)
      }
    }

    if (size == Size.SMALL) return views

    if (isBandLayout) {
      if (isTallNarrow) {
        views.setViewVisibility(R.id.st_last_third_div, View.GONE)
        views.setViewVisibility(R.id.st_last_third_row, View.GONE)
      } else {
        views.setViewVisibility(R.id.st_last_third_div, View.VISIBLE)
        views.setViewVisibility(R.id.st_last_third_row, View.VISIBLE)
        // lastThirdMillis is always the current or coming night's: past it means in it (until Fajr).
        val inLastThird = state.nowMillis >= state.lastThirdMillis
        val ltColor = if (inLastThird) colors.hijri else colors.secondary
        views.setTextViewText(R.id.st_last_third_label, locContext.getString(R.string.last_third_short))
        views.setTextViewText(
          R.id.st_last_third_time,
          SalahWidgets.formatTime(context, state.lastThirdMillis, state.timeZoneId, locale)
        )
        views.setTextColor(R.id.st_last_third_label, ltColor)
        views.setTextColor(R.id.st_last_third_time, ltColor)
      }
    }

    state.rows.forEachIndexed { index, row ->
      val ids = ROW_IDS[index]
      val color = when (row.status) {
        SalahWidgetRowStatus.NEXT -> colors.accent
        SalahWidgetRowStatus.NOW -> colors.nowText
        SalahWidgetRowStatus.PAST -> colors.past
        SalahWidgetRowStatus.UPCOMING -> colors.text
      }
      if (isBandLayout) {
        val bandColor = when (row.status) {
          SalahWidgetRowStatus.NEXT -> colors.bandNext
          SalahWidgetRowStatus.NOW -> colors.bandNow
          else -> if (index % 2 == 0) colors.bandEven else Color.TRANSPARENT
        }
        views.setInt(ids.container, "setBackgroundColor", bandColor)
      } else {
        views.setInt(
          ids.container,
          "setBackgroundResource",
          when (row.status) {
            SalahWidgetRowStatus.NEXT -> colors.cellNextRes
            SalahWidgetRowStatus.NOW -> colors.cellNowRes
            else -> colors.cellRes
          }
        )
      }
      views.setTextViewText(ids.name, SalahWidgets.slotName(locContext, row.slot))
      views.setTextViewText(
        ids.time,
        SalahWidgets.formatTime(
          context,
          row.atMillis,
          state.timeZoneId,
          locale,
          compact = size == Size.MEDIUM
        )
      )
      views.setTextColor(ids.name, color)
      views.setTextColor(ids.time, color)
      if (isTallNarrow) {
        views.setTextViewTextSize(ids.name, TypedValue.COMPLEX_UNIT_SP, 13f)
        views.setTextViewTextSize(ids.time, TypedValue.COMPLEX_UNIT_SP, 13f)
        views.setViewVisibility(ids.status, View.GONE)
      } else if (size == Size.LARGE) {
        views.setViewVisibility(ids.status, View.VISIBLE)
        views.setTextViewText(
          ids.status,
          when (row.status) {
            SalahWidgetRowStatus.NOW -> locContext.getString(R.string.widget_now)
            SalahWidgetRowStatus.NEXT -> locContext.getString(R.string.widget_next)
            else -> ""
          }
        )
        views.setTextColor(ids.status, color)
      }
    }
    return views
  }

  private data class RowIds(val container: Int, val name: Int, val time: Int, val status: Int)

  private val DIVIDER_IDS = listOf(
    R.id.st_div_0,
    R.id.st_div_1,
    R.id.st_div_2,
    R.id.st_div_3,
    R.id.st_div_4
  )

  private val ROW_IDS = listOf(
    RowIds(R.id.st_row_0, R.id.st_row_name_0, R.id.st_row_time_0, R.id.st_row_status_0),
    RowIds(R.id.st_row_1, R.id.st_row_name_1, R.id.st_row_time_1, R.id.st_row_status_1),
    RowIds(R.id.st_row_2, R.id.st_row_name_2, R.id.st_row_time_2, R.id.st_row_status_2),
    RowIds(R.id.st_row_3, R.id.st_row_name_3, R.id.st_row_time_3, R.id.st_row_status_3),
    RowIds(R.id.st_row_4, R.id.st_row_name_4, R.id.st_row_time_4, R.id.st_row_status_4),
    RowIds(R.id.st_row_5, R.id.st_row_name_5, R.id.st_row_time_5, R.id.st_row_status_5)
  )
}

class SalahPrayerTimesWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    SalahPrayerTimesWidget.requestUpdate(context)
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle?
  ) {
    SalahPrayerTimesWidget.requestUpdate(context)
  }

  override fun onDisabled(context: Context) {
    SalahPrayerTimesWidget.cancelTick(context)
  }

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      SalahPrayerTimesWidget.ACTION_TICK,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_DATE_CHANGED -> SalahPrayerTimesWidget.requestUpdate(context)
      else -> super.onReceive(context, intent)
    }
  }
}
