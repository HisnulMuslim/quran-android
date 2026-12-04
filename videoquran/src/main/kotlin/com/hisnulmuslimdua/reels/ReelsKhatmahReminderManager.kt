package com.hisnulmuslimdua.reels

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.Locale

data class KhatmahReminderTrigger(
  val triggerAtMillis: Long,
  val slotIndex: Int,
  val prayerSlot: PrayerSlot?
)

data class DetectedCityLocation(
  val cityName: String,
  val latitude: Double,
  val longitude: Double,
  val suggestedMethod: PrayerCalcMethod
)

object ReelsKhatmahReminderManager {
  const val CHANNEL_ID = "reels_khatmah_reminder"
  const val NOTIFICATION_ID = 4410
  private const val ALARM_REQUEST_CODE = 4411
  const val RECEIVER_ACTION_KHATMAH_REMINDER = "com.hisnulmuslimdua.reels.ACTION_KHATMAH_REMINDER"
  const val EXTRA_SLOT_INDEX = "reels_khatmah_slot_index"
  const val ACTION_KHATMAH_READ = "khatmah_read"
  const val ACTION_KHATMAH_LISTEN = "khatmah_listen"
  private const val TRIGGER_AT_PREF_KEY = "khatmah_next_trigger_at_ms"
  private const val TRIGGER_PREFS = "reels_khatmah_prefs"

  fun hasCoarseLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return
    val channel = NotificationChannel(
      CHANNEL_ID,
      context.getString(R.string.reels_khatmah_notif_channel_name),
      NotificationManager.IMPORTANCE_DEFAULT
    ).apply {
      description = context.getString(R.string.reels_khatmah_notif_channel_desc)
    }
    manager.createNotificationChannel(channel)
  }

  @JvmOverloads
  fun ensureScheduled(
    context: Context,
    now: Calendar = Calendar.getInstance()
  ) {
    val appContext = context.applicationContext
    val state = ReelsKhatmahStore.getState(appContext)
    if (!state.isActive || state.isPaused || !state.postSalahRemindersEnabled) {
      cancelReminders(appContext)
      return
    }
    scheduleNextReminder(appContext, now)
  }

  @JvmOverloads
  fun scheduleNextReminder(
    context: Context,
    now: Calendar = Calendar.getInstance()
  ): KhatmahReminderTrigger? {
    val appContext = context.applicationContext
    val state = ReelsKhatmahStore.getState(appContext)
    if (!state.isActive || state.isPaused || !state.postSalahRemindersEnabled || !state.prayerTimesEnabled) {
      cancelReminders(appContext)
      return null
    }
    val snapshot = ReelsKhatmahStore.buildSnapshot(
      context = appContext,
      surahNameForPage = { page -> surahNameForPage(appContext, page) },
      now = now
    )
    val nextTrigger = computeNextReminderTrigger(snapshot, now)
    if (nextTrigger == null) {
      cancelReminders(appContext)
      return null
    }

    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    val alarmIntent = buildAlarmPendingIntent(
      context = appContext,
      slotIndex = nextTrigger.slotIndex,
      flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    if (alarmManager != null && alarmIntent != null) {
      alarmManager.cancel(alarmIntent)
      alarmManager.setAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP,
        nextTrigger.triggerAtMillis,
        alarmIntent
      )
    }
    appContext.getSharedPreferences(TRIGGER_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putLong(TRIGGER_AT_PREF_KEY, nextTrigger.triggerAtMillis)
      .apply()
    return nextTrigger
  }

  fun cancelReminders(context: Context) {
    val appContext = context.applicationContext
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    val existing = buildAlarmPendingIntent(
      context = appContext,
      slotIndex = 0,
      flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    )
    if (alarmManager != null && existing != null) {
      alarmManager.cancel(existing)
      existing.cancel()
    }
    appContext.getSharedPreferences(TRIGGER_PREFS, Context.MODE_PRIVATE)
      .edit()
      .remove(TRIGGER_AT_PREF_KEY)
      .apply()
  }

  fun getScheduledTriggerAtMillis(context: Context): Long =
    context.applicationContext
      .getSharedPreferences(TRIGGER_PREFS, Context.MODE_PRIVATE)
      .getLong(TRIGGER_AT_PREF_KEY, 0L)

  fun computeNextReminderTrigger(
    snapshot: KhatmahDaySnapshot,
    now: Calendar
  ): KhatmahReminderTrigger? {
    val state = snapshot.state
    if (!state.isActive || state.isPaused || !state.postSalahRemindersEnabled || !state.prayerTimesEnabled) {
      return null
    }
    val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val upcomingToday = snapshot.blocks.firstOrNull { block ->
      val rem = block.reminderMinutes
      !block.isCompleted && rem != null && rem > nowMinutes
    }
    if (upcomingToday != null) {
      val remMin = upcomingToday.reminderMinutes ?: return null
      val targetCal = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, remMin / 60)
        set(Calendar.MINUTE, remMin % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      return KhatmahReminderTrigger(
        triggerAtMillis = targetCal.timeInMillis.coerceAtLeast(now.timeInMillis + 1_000L),
        slotIndex = upcomingToday.slotIndex,
        prayerSlot = upcomingToday.prayerSlot
      )
    }

    val tomorrowMin = snapshot.tomorrowFajrReminderMinutes ?: return null
    val tomorrowCal = (now.clone() as Calendar).apply {
      add(Calendar.DAY_OF_YEAR, 1)
      set(Calendar.HOUR_OF_DAY, tomorrowMin / 60)
      set(Calendar.MINUTE, tomorrowMin % 60)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val tomorrowSlot = if (state.scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH) {
      PrayerSlot.FAJR
    } else {
      null
    }
    return KhatmahReminderTrigger(
      triggerAtMillis = tomorrowCal.timeInMillis,
      slotIndex = 0,
      prayerSlot = tomorrowSlot
    )
  }

  /**
   * Executes a scheduled post-Salah alarm. Silently skips showing any notification if the plan was
   * paused/disabled or the target block has already been completed earlier in the day.
   */
  @JvmOverloads
  fun executeScheduledReminder(
    context: Context,
    expectedSlotIndex: Int = -1,
    now: Calendar = Calendar.getInstance()
  ): Boolean {
    val appContext = context.applicationContext
    val state = ReelsKhatmahStore.getState(appContext)
    if (!state.isActive || state.isPaused || !state.postSalahRemindersEnabled || !state.prayerTimesEnabled) {
      cancelReminders(appContext)
      return false
    }

    val snapshot = ReelsKhatmahStore.buildSnapshot(
      context = appContext,
      surahNameForPage = { page -> surahNameForPage(appContext, page) },
      now = now
    )
    val expectedBlock = if (expectedSlotIndex >= 0) {
      snapshot.blocks.firstOrNull { it.slotIndex == expectedSlotIndex }
    } else {
      null
    }
    // Silent auto-skip when the user already read past this prayer's block earlier in the day.
    if ((expectedBlock != null && expectedBlock.isCompleted) || snapshot.isAllTodayDone) {
      scheduleNextReminder(appContext, now)
      return false
    }

    // Always cue the next sequential unread block so missed earlier prayers never skip pages.
    val targetBlock = snapshot.nextPendingBlock
    if (targetBlock == null) {
      scheduleNextReminder(appContext, now)
      return false
    }

    val cuePrayerSlot = expectedBlock?.prayerSlot ?: targetBlock.prayerSlot
    if (ReelsDailyNotificationManager.hasNotificationPermission(appContext)) {
      postReminderNotification(appContext, snapshot, targetBlock, cuePrayerSlot)
    }
    scheduleNextReminder(appContext, now)
    return true
  }

  private fun postReminderNotification(
    context: Context,
    snapshot: KhatmahDaySnapshot,
    block: KhatmahBlock,
    cuePrayerSlot: PrayerSlot? = block.prayerSlot
  ) {
    ensureChannel(context)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return

    val quranInfo = ReelsQuranRepository.quranInfo
    val openPage = block.resumePage.coerceIn(block.startPage, block.endPage)
    val startSura = quranInfo.getSuraOnPage(openPage).coerceIn(1, 114)
    val startAyah = quranInfo.getFirstAyahOnPage(openPage).coerceAtLeast(1)

    val title = if (cuePrayerSlot != null) {
      context.getString(
        R.string.reels_khatmah_notif_title_salah,
        slotDisplayName(context, cuePrayerSlot),
        openPage,
        block.endPage
      )
    } else {
      context.getString(
        R.string.reels_khatmah_notif_title_daily,
        openPage,
        block.endPage
      )
    }
    val body = context.getString(
      R.string.reels_khatmah_notif_body,
      block.surahSpanLabel,
      snapshot.currentJuz,
      snapshot.state.currentPage,
      snapshot.totalPages
    )

    val readIntent = buildMainActivityPendingIntent(
      context = context,
      requestCode = 4421,
      action = ACTION_KHATMAH_READ,
      sura = startSura,
      ayah = startAyah
    )
    val listenIntent = buildMainActivityPendingIntent(
      context = context,
      requestCode = 4422,
      action = ACTION_KHATMAH_LISTEN,
      sura = startSura,
      ayah = startAyah
    )

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setContentIntent(readIntent)
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .addAction(0, context.getString(R.string.reels_khatmah_read_action_short), readIntent)
      .addAction(0, context.getString(R.string.reels_khatmah_listen_action), listenIntent)
      .build()

    manager.notify(NOTIFICATION_ID, notification)
  }

  private fun buildMainActivityPendingIntent(
    context: Context,
    requestCode: Int,
    action: String,
    sura: Int,
    ayah: Int
  ): PendingIntent {
    val intent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, action)
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, sura)
      putExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, ayah)
      putExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, ayah)
    }
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun buildAlarmPendingIntent(
    context: Context,
    slotIndex: Int,
    flags: Int
  ): PendingIntent? {
    val intent = Intent(context, ReelsDailyNotificationReceiver::class.java).apply {
      action = RECEIVER_ACTION_KHATMAH_REMINDER
      putExtra(EXTRA_SLOT_INDEX, slotIndex)
    }
    return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  fun detectCoarseCity(context: Context): DetectedCityLocation? {
    if (!hasCoarseLocationPermission(context)) return null
    val locManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
      ?: return null
    val candidates = listOf(
      LocationManager.NETWORK_PROVIDER,
      LocationManager.PASSIVE_PROVIDER,
      LocationManager.GPS_PROVIDER
    ).mapNotNull { provider ->
      runCatching { locManager.getLastKnownLocation(provider) }.getOrNull()
    }
    val best: Location = candidates.maxByOrNull { it.time } ?: return null
    val lat = best.latitude
    val lon = best.longitude
    val tzId = java.util.TimeZone.getDefault().id
    val suggestedMethod = ReelsPrayerTimeCalculator.suggestCalcMethod(lat, lon, tzId)

    var resolvedCity: String? = null
    if (Geocoder.isPresent()) {
      resolvedCity = runCatching {
        val list = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
        list?.firstOrNull()?.let { addr ->
          addr.locality ?: addr.subAdminArea ?: addr.adminArea
        }
      }.getOrNull()
    }
    if (resolvedCity.isNullOrBlank()) {
      resolvedCity = ReelsPrayerTimeCalculator.findNearestPreset(lat, lon).name
    }
    return DetectedCityLocation(
      cityName = resolvedCity,
      latitude = lat,
      longitude = lon,
      suggestedMethod = suggestedMethod
    )
  }

  private fun slotDisplayName(context: Context, slot: PrayerSlot): String = when (slot) {
    PrayerSlot.FAJR -> context.getString(R.string.reels_khatmah_slot_fajr)
    PrayerSlot.DHUHR -> context.getString(R.string.reels_khatmah_slot_dhuhr)
    PrayerSlot.ASR -> context.getString(R.string.reels_khatmah_slot_asr)
    PrayerSlot.MAGHRIB -> context.getString(R.string.reels_khatmah_slot_maghrib)
    PrayerSlot.ISHA -> context.getString(R.string.reels_khatmah_slot_isha)
  }

  private fun surahNameForPage(context: Context, page: Int): String {
    val suraNum = ReelsQuranRepository.quranInfo.getSuraOnPage(
      page.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
    )
    return ReelsQuranRepository.loadSurahList(context)
      .firstOrNull { it.number == suraNum }
      ?.name
      ?: "Surah $suraNum"
  }
}
