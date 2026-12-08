package com.quran.myprayers.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import com.quran.myprayers.R
import com.quran.myprayers.core.HijriCalendar
import com.quran.myprayers.core.PrayerPreferences
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

object SalahDateTimeWidget {
  internal const val ACTION_TICK = "com.quran.myprayers.ACTION_SALAH_DATETIME_WIDGET_TICK"
  private const val TICK_REQUEST_CODE = 5630
  private const val OPEN_REQUEST_CODE = 5631
  private val worker = Executors.newSingleThreadExecutor()

  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching {
      manager.getAppWidgetIds(ComponentName(appContext, SalahDateTimeWidgetProvider::class.java))
    }.getOrNull() ?: return
    if (ids.isEmpty()) return
    worker.execute { runCatching { update(appContext, manager, ids) } }
  }

  private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val now = Calendar.getInstance()
    val settings = PrayerPreferences.load(context)
    val views = views(context, now)
    ids.forEach { id -> manager.updateAppWidget(id, views) }
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    runCatching {
      alarmManager.setWindow(
        AlarmManager.RTC,
        SalahWidgets.nextDateTimeUpdateMillis(settings, now),
        60_000L,
        tickIntent(context)
      )
    }
  }

  internal fun cancelTick(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.cancel(tickIntent(context))
  }

  private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context,
    TICK_REQUEST_CODE,
    Intent(context, SalahDateTimeWidgetProvider::class.java).setAction(ACTION_TICK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
  )

  fun requestPin(context: Context): Boolean =
    SalahWidgets.requestPin(context, SalahDateTimeWidgetProvider::class.java)

  internal fun views(context: Context, now: Calendar = Calendar.getInstance()): RemoteViews {
    val settings = PrayerPreferences.load(context)
    val locale = SalahWidgets.effectiveLocale(settings)
    val tz = TimeZone.getTimeZone(settings.timeZoneId)
    val localNow = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis }

    val hijri = SalahWidgets.hijriDateAt(settings, localNow)
    val hijriLabel = "${hijri.day} ${HijriCalendar.hijriMonthName(hijri.month1Based, locale)} ${hijri.year}"
    val gregorianLabel = SalahWidgets.formatPattern(
      skeleton = "EEEdMMMyyyy",
      millis = localNow.timeInMillis,
      timeZoneId = settings.timeZoneId,
      locale = locale
    )

    val colors = SalahWidgets.colorsFor(settings.widgetTheme)
    val views = RemoteViews(context.packageName, R.layout.salah_widget_datetime)
    views.setInt(R.id.st_dt_root, "setBackgroundResource", colors.bgRes)
    views.setOnClickPendingIntent(
      R.id.st_dt_root,
      SalahWidgets.openAppIntent(context, OPEN_REQUEST_CODE, SalahWidgets.TAB_CALENDAR)
    )
    views.setString(R.id.st_dt_clock, "setTimeZone", settings.timeZoneId)
    views.setTextColor(R.id.st_dt_clock, colors.text)
    views.setString(R.id.st_dt_ampm, "setTimeZone", settings.timeZoneId)
    views.setTextColor(R.id.st_dt_ampm, colors.secondary)
    views.setViewVisibility(R.id.st_dt_ampm, if (DateFormat.is24HourFormat(context)) View.GONE else View.VISIBLE)
    views.setInt(R.id.st_dt_div, "setBackgroundColor", colors.divider)
    views.setTextViewText(R.id.st_dt_hijri, hijriLabel)
    views.setTextColor(R.id.st_dt_hijri, colors.hijri)
    views.setTextViewText(R.id.st_dt_gregorian, gregorianLabel)
    views.setTextColor(R.id.st_dt_gregorian, colors.secondary)
    return views
  }
}

class SalahDateTimeWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    SalahDateTimeWidget.requestUpdate(context)
  }

  override fun onDisabled(context: Context) {
    SalahDateTimeWidget.cancelTick(context)
  }

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      SalahDateTimeWidget.ACTION_TICK,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_DATE_CHANGED -> SalahDateTimeWidget.requestUpdate(context)
      else -> super.onReceive(context, intent)
    }
  }
}
