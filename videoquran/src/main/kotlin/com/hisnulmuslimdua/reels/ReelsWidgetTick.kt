package com.hisnulmuslimdua.reels

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.AlarmManagerCompat

/**
 * Refresh a widget when its countdown reaches 0 (a Chronometer runs on past zero into "−0:42"
 * until then), without the exact-alarm permission:
 * - a 1-minute repeating alarm started at that moment: Android gives it a ~45 s window, whereas
 *   a one-shot window is stretched to ~10 min;
 * - plus an allow-while-idle backup, because Battery Saver holds plain alarms back indefinitely.
 * Whichever fires first refreshes the widget, which re-schedules (replaces) both. RTC: never
 * wakes a sleeping phone; it fires as soon as the screen is back on.
 */
internal object ReelsWidgetTick {
  fun schedule(context: Context, atMillis: Long, intent: PendingIntent, backupIntent: PendingIntent) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    runCatching {
      alarmManager.setRepeating(AlarmManager.RTC, atMillis, 60_000L, intent)
      AlarmManagerCompat.setAndAllowWhileIdle(alarmManager, AlarmManager.RTC, atMillis, backupIntent)
    }
  }
}
