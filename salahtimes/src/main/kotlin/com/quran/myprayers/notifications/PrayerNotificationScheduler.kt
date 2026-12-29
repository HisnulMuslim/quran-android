package com.quran.myprayers.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.quran.myprayers.R
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.PrayerSlot
import com.quran.myprayers.core.PrayerTimeCalculator
import com.quran.myprayers.widget.SalahWidgets
import java.util.Calendar
import java.util.TimeZone

data class ScheduledPrayerEvent(
  val slot: PrayerSlot,
  val isIqama: Boolean,
  val triggerAtMillis: Long,
  val prayerMinutesOfDay: Int
)

/**
 * Schedules exact (or inexact fallback) alarms for the next upcoming Prayer (Adhan) and Iqama.
 */
object PrayerNotificationScheduler {

  const val ACTION_PRAYER_ALARM = "com.quran.myprayers.ACTION_PRAYER_ALARM"
  const val EXTRA_PRAYER_KEY = "extra_prayer_key"
  const val EXTRA_IS_IQAMA = "extra_is_iqama"
  const val EXTRA_MINUTES_OF_DAY = "extra_minutes_of_day"

  const val CHANNEL_PRAYER_PREFIX = "myprayers_prayer_v1"
  const val CHANNEL_IQAMA_PREFIX = "myprayers_iqama_v1"

  private const val REQUEST_CODE_PRAYER = 7101
  private const val REQUEST_CODE_IQAMA = 7102

  fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
  }

  fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return alarmManager.canScheduleExactAlarms()
  }

  /**
   * Channel IDs incorporate ringtone/vibrate state so changing sound or vibration takes effect
   * immediately on Android 8+ (where existing channel sound/vibration settings are immutable).
   */
  fun channelIdFor(settings: PrayerSettings, isIqama: Boolean): String {
    val prefix = if (isIqama) CHANNEL_IQAMA_PREFIX else CHANNEL_PRAYER_PREFIX
    val soundHash = (settings.ringtoneUri ?: "default").hashCode()
    val vibFlag = if (settings.vibrateEnabled) "v1" else "v0"
    return "${prefix}_${vibFlag}_${soundHash}"
  }

  fun ensureChannels(context: Context, settings: PrayerSettings = PrayerPreferences.load(context)) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val strings = SalahWidgets.localizedContext(context, settings)

    val soundUri: Uri? = when (settings.ringtoneUri) {
      "" -> null // Silent
      null -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
      else -> Uri.parse(settings.ringtoneUri)
    }
    val audioAttrs = AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_NOTIFICATION)
      .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
      .build()

    val prayerChannelId = channelIdFor(settings, isIqama = false)
    if (nm.getNotificationChannel(prayerChannelId) == null) {
      val channel = NotificationChannel(
        prayerChannelId,
        strings.getString(R.string.notif_channel_prayer_name),
        NotificationManager.IMPORTANCE_HIGH
      ).apply {
        description = strings.getString(R.string.notif_channel_prayer_desc)
        enableVibration(settings.vibrateEnabled)
        if (soundUri != null) setSound(soundUri, audioAttrs) else setSound(null, null)
      }
      nm.createNotificationChannel(channel)
    }

    val iqamaChannelId = channelIdFor(settings, isIqama = true)
    if (nm.getNotificationChannel(iqamaChannelId) == null) {
      val channel = NotificationChannel(
        iqamaChannelId,
        strings.getString(R.string.notif_channel_iqama_name),
        NotificationManager.IMPORTANCE_HIGH
      ).apply {
        description = strings.getString(R.string.notif_channel_iqama_desc)
        enableVibration(settings.vibrateEnabled)
        if (soundUri != null) setSound(soundUri, audioAttrs) else setSound(null, null)
      }
      nm.createNotificationChannel(channel)
    }
  }

  fun rescheduleAll(context: Context, nowMillis: Long = System.currentTimeMillis()) {
    val appContext = context.applicationContext
    val settings = PrayerPreferences.load(appContext)
    cancelAll(appContext)
    if (!settings.notificationsEnabled) return

    ensureChannels(appContext, settings)

    computeNextEvent(settings, nowMillis, isIqama = false)?.let { event ->
      scheduleAlarm(appContext, event, REQUEST_CODE_PRAYER)
    }
    if (settings.iqamaEnabled) {
      computeNextEvent(settings, nowMillis, isIqama = true)?.let { event ->
        scheduleAlarm(appContext, event, REQUEST_CODE_IQAMA)
      }
    }
  }

  fun cancelAll(context: Context) {
    val appContext = context.applicationContext
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    listOf(REQUEST_CODE_PRAYER, REQUEST_CODE_IQAMA).forEach { reqCode ->
      val intent = Intent(appContext, PrayerAlarmReceiver::class.java).apply {
        action = ACTION_PRAYER_ALARM
      }
      val pi = PendingIntent.getBroadcast(
        appContext,
        reqCode,
        intent,
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      )
      if (pi != null) {
        alarmManager.cancel(pi)
        pi.cancel()
      }
    }
  }

  fun computeNextEvent(
    settings: PrayerSettings,
    nowMillis: Long,
    isIqama: Boolean
  ): ScheduledPrayerEvent? {
    val tz = TimeZone.getTimeZone(settings.timeZoneId)
    val baseCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }

    // Yesterday (Isha or its Iqama can fall after midnight) to two days ahead.
    var next: ScheduledPrayerEvent? = null
    for (dayOffset in -1..2) {
      val dayCal = (baseCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, dayOffset)
      }
      val schedule = PrayerTimeCalculator.calculateForDate(
        year = dayCal.get(Calendar.YEAR),
        month1Based = dayCal.get(Calendar.MONTH) + 1,
        dayOfMonth = dayCal.get(Calendar.DAY_OF_MONTH),
        latitude = settings.latitude,
        longitude = settings.longitude,
        timeZone = tz,
        method = settings.calcMethod,
        madhab = settings.asrMadhab,
        ramadanIshaMinutes = settings.ramadanIshaMinutes,
        hijriOffsetDays = settings.hijriOffsetDays
      )

      for (slot in PrayerSlot.obligatorySlots) {
        if (slot in settings.mutedPrayers) continue
        val baseMin = schedule.minutesFor(slot)
        val totalMin = if (isIqama) baseMin + settings.iqamaMinutesFor(slot) else baseMin
        val triggerCal = (dayCal.clone() as Calendar).apply {
          set(Calendar.HOUR_OF_DAY, 0)
          // Clock time, not minutes added to midnight: right on clock-change days too.
          set(Calendar.MINUTE, totalMin)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }
        val triggerAt = triggerCal.timeInMillis
        if (triggerAt > nowMillis + 1_000L && triggerAt < (next?.triggerAtMillis ?: Long.MAX_VALUE)) {
          next = ScheduledPrayerEvent(
            slot = slot,
            isIqama = isIqama,
            triggerAtMillis = triggerAt,
            prayerMinutesOfDay = totalMin % 1440
          )
        }
      }
    }
    return next
  }

  @SuppressLint("MissingPermission")
  private fun scheduleAlarm(context: Context, event: ScheduledPrayerEvent, requestCode: Int) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
      action = ACTION_PRAYER_ALARM
      putExtra(EXTRA_PRAYER_KEY, event.slot.key)
      putExtra(EXTRA_IS_IQAMA, event.isIqama)
      putExtra(EXTRA_MINUTES_OF_DAY, event.prayerMinutesOfDay)
    }
    val pi = PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
    if (canExact) {
      alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.triggerAtMillis, pi)
    } else {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.triggerAtMillis, pi)
    }
  }
}
