package com.quran.myprayers.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import com.quran.myprayers.MainActivity
import com.quran.myprayers.R
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerSlot
import com.quran.myprayers.core.PrayerTimeCalculator
import com.quran.myprayers.widget.SalahWidgets

class PrayerAlarmReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val appContext = context.applicationContext

    when (action) {
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_MY_PACKAGE_REPLACED,
      // "Alarms & reminders" just granted: move notifications and widget refreshes onto exact alarms.
      AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
        PrayerNotificationScheduler.rescheduleAll(appContext)
        runCatching { SalahWidgets.updateAll(appContext) }
      }

      PrayerNotificationScheduler.ACTION_PRAYER_ALARM -> {
        val slot = PrayerSlot.fromKey(intent.getStringExtra(PrayerNotificationScheduler.EXTRA_PRAYER_KEY))
        val isIqama = intent.getBooleanExtra(PrayerNotificationScheduler.EXTRA_IS_IQAMA, false)
        val minutesOfDay = intent.getIntExtra(PrayerNotificationScheduler.EXTRA_MINUTES_OF_DAY, 0)
        if (slot != null) {
          postNotification(appContext, slot, isIqama, minutesOfDay)
        }
        // Advance to the next upcoming prayer/Iqama
        PrayerNotificationScheduler.rescheduleAll(appContext, System.currentTimeMillis() + 5_000L)
      }
    }
  }

  private fun postNotification(
    context: Context,
    slot: PrayerSlot,
    isIqama: Boolean,
    minutesOfDay: Int
  ) {
    val settings = PrayerPreferences.load(context)
    if (!settings.notificationsEnabled) return
    if (isIqama && !settings.iqamaEnabled) return
    if (!PrayerNotificationScheduler.hasNotificationPermission(context)) return

    PrayerNotificationScheduler.ensureChannels(context, settings)

    // Before Android 13 a receiver's context does not carry the app's chosen language.
    val strings = SalahWidgets.localizedContext(context, settings)
    val prayerName = strings.getString(slot.labelResId())
    val formattedTime = PrayerTimeCalculator.formatMinutes(
      minutesOfDay,
      is24Hour = DateFormat.is24HourFormat(context)
    )
    val title = if (isIqama) {
      strings.getString(R.string.notif_iqama_title, prayerName)
    } else {
      strings.getString(R.string.notif_prayer_title, prayerName)
    }
    val body = if (isIqama) {
      strings.getString(R.string.notif_iqama_body, prayerName, formattedTime)
    } else {
      strings.getString(R.string.notif_prayer_body, prayerName, formattedTime)
    }

    val launchIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentIntent = PendingIntent.getActivity(
      context,
      slot.index + if (isIqama) 100 else 0,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val channelId = PrayerNotificationScheduler.channelIdFor(settings, isIqama)
    val notification = NotificationCompat.Builder(context, channelId)
      .setSmallIcon(R.drawable.ic_notification_prayer)
      .setContentTitle(title)
      .setContentText(body)
      .setContentIntent(contentIntent)
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .build()

    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    val notificationId = 8000 + slot.index * 2 + if (isIqama) 1 else 0
    nm?.notify(notificationId, notification)
  }

  private fun PrayerSlot.labelResId(): Int = when (this) {
    PrayerSlot.FAJR -> R.string.prayer_fajr
    PrayerSlot.SUNRISE -> R.string.prayer_sunrise
    PrayerSlot.DHUHR -> R.string.prayer_dhuhr
    PrayerSlot.ASR -> R.string.prayer_asr
    PrayerSlot.MAGHRIB -> R.string.prayer_maghrib
    PrayerSlot.ISHA -> R.string.prayer_isha
  }
}
