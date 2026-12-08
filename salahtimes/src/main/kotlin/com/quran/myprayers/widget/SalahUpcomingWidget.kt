package com.quran.myprayers.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.quran.myprayers.R
import com.quran.myprayers.core.PrayerPreferences
import java.util.Calendar
import java.util.concurrent.Executors

object SalahUpcomingWidget {
  internal const val ACTION_TICK = "com.quran.myprayers.ACTION_SALAH_UPCOMING_WIDGET_TICK"
  private const val TICK_REQUEST_CODE = 5620
  private const val OPEN_REQUEST_CODE = 5621
  private val worker = Executors.newSingleThreadExecutor()

  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching {
      manager.getAppWidgetIds(ComponentName(appContext, SalahUpcomingWidgetProvider::class.java))
    }.getOrNull() ?: return
    if (ids.isEmpty()) return
    worker.execute { runCatching { update(appContext, manager, ids) } }
  }

  private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val now = Calendar.getInstance()
    val state = SalahWidgets.computeState(context, now)
    val views = views(context, state)
    ids.forEach { id -> manager.updateAppWidget(id, views) }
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
    Intent(context, SalahUpcomingWidgetProvider::class.java).setAction(ACTION_TICK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
  )

  fun requestPin(context: Context): Boolean =
    SalahWidgets.requestPin(context, SalahUpcomingWidgetProvider::class.java)

  internal fun views(context: Context, state: SalahWidgetState): RemoteViews {
    val settings = PrayerPreferences.load(context)
    val colors = SalahWidgets.colorsFor(settings.widgetTheme)
    val locContext = SalahWidgets.localizedContext(context, settings)
    val locale = SalahWidgets.effectiveLocale(settings)

    val views = RemoteViews(context.packageName, R.layout.salah_widget_upcoming)
    views.setInt(R.id.st_upcoming_root, "setBackgroundResource", colors.bgRes)
    views.setOnClickPendingIntent(
      R.id.st_upcoming_root,
      SalahWidgets.openAppIntent(context, OPEN_REQUEST_CODE, SalahWidgets.TAB_PRAYER_TIMES)
    )
    views.setTextViewText(R.id.st_upcoming_label, locContext.getString(R.string.widget_next_salah_label))
    views.setTextColor(R.id.st_upcoming_label, colors.hijri)
    views.setTextViewText(R.id.st_upcoming_city, state.cityName.uppercase(locale))
    views.setTextColor(R.id.st_upcoming_city, colors.secondary)
    views.setInt(R.id.st_upcoming_div, "setBackgroundColor", colors.divider)

    val activeIqama = state.activeIqama
    if (activeIqama != null) {
      views.setTextViewText(R.id.st_upcoming_name, SalahWidgets.slotName(locContext, activeIqama.slot))
      views.setTextColor(R.id.st_upcoming_name, colors.nowText)
      views.setTextViewText(
        R.id.st_upcoming_time,
        SalahWidgets.formatTime(context, activeIqama.adhanMillis, state.timeZoneId, locale)
      )
      views.setTextColor(R.id.st_upcoming_time, colors.secondary)
      views.setInt(R.id.st_upcoming_band, "setBackgroundColor", colors.bandNow)
      val remaining = (activeIqama.iqamaEndMillis - System.currentTimeMillis()).coerceAtLeast(0L)
      views.setChronometer(
        R.id.st_upcoming_countdown,
        SystemClock.elapsedRealtime() + remaining,
        locContext.getString(R.string.iqama_short_fmt),
        true
      )
      views.setChronometerCountDown(R.id.st_upcoming_countdown, true)
      views.setTextColor(R.id.st_upcoming_countdown, colors.nowText)
    } else {
      views.setTextViewText(R.id.st_upcoming_name, SalahWidgets.slotName(locContext, state.next.slot))
      views.setTextColor(R.id.st_upcoming_name, colors.text)
      views.setTextViewText(
        R.id.st_upcoming_time,
        SalahWidgets.formatTime(context, state.next.atMillis, state.timeZoneId, locale)
      )
      views.setTextColor(R.id.st_upcoming_time, colors.secondary)
      views.setInt(R.id.st_upcoming_band, "setBackgroundColor", colors.bandNext)
      val remaining = (state.next.atMillis - System.currentTimeMillis()).coerceAtLeast(0L)
      views.setChronometer(
        R.id.st_upcoming_countdown,
        SystemClock.elapsedRealtime() + remaining,
        null,
        true
      )
      views.setChronometerCountDown(R.id.st_upcoming_countdown, true)
      views.setTextColor(R.id.st_upcoming_countdown, colors.accent)
    }
    return views
  }
}

class SalahUpcomingWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    SalahUpcomingWidget.requestUpdate(context)
  }

  override fun onDisabled(context: Context) {
    SalahUpcomingWidget.cancelTick(context)
  }

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      SalahUpcomingWidget.ACTION_TICK,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_DATE_CHANGED -> SalahUpcomingWidget.requestUpdate(context)
      else -> super.onReceive(context, intent)
    }
  }
}
