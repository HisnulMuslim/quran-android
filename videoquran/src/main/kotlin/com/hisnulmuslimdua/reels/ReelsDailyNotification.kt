package com.hisnulmuslimdua.reels

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

object ReelsDailyNotificationManager {
  const val CHANNEL_ID = "reels_daily_verse"
  const val NOTIFICATION_ID = 4401
  private const val UNIQUE_WORK_NAME = "reels_daily_verse_work"
  private const val ACTION_DAILY_REMINDER = "com.hisnulmuslimdua.reels.ACTION_DAILY_REMINDER"
  private const val ALARM_REQUEST_CODE = 4402
  private const val EXTRA_TRIGGER_AT_MS = "reels_notif_trigger_at_ms"
  private const val FALLBACK_WORK_DELAY_MS = 2L * 60_000L
  private const val INEXACT_GRACE_WINDOW_MS = 75L * 60_000L

  const val EXTRA_NOTIFICATION_ACTION = "reels_notif_action"
  const val EXTRA_SURA = "reels_notif_sura"
  const val EXTRA_START_AYAH = "reels_notif_start_ayah"
  const val EXTRA_END_AYAH = "reels_notif_end_ayah"
  const val EXTRA_QARI_ID = "reels_notif_qari_id"
  const val EXTRA_TAG = "reels_notif_tag"
  const val EXTRA_BACKGROUND_ID = "reels_notif_background_id"

  const val ACTION_PREVIEW = "preview"
  const val ACTION_READ = "read"
  const val ACTION_SHARE_VIDEO = "share_video"
  const val ACTION_SHARE_IMAGE = "share_image"

  fun hasNotificationPermission(context: Context): Boolean {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
  }

  fun computeInitialDelayMillis(
    targetHour: Int,
    targetMinute: Int,
    now: Calendar = Calendar.getInstance()
  ): Long {
    val safeHour = targetHour.coerceIn(0, 23)
    val safeMinute = targetMinute.coerceIn(0, 59)
    val next = (now.clone() as Calendar).apply {
      set(Calendar.HOUR_OF_DAY, safeHour)
      set(Calendar.MINUTE, safeMinute)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      if (timeInMillis <= now.timeInMillis + 1_000L) {
        add(Calendar.DAY_OF_YEAR, 1)
      }
    }
    return (next.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
  }

  fun formatReminderTime(hour: Int, minute: Int): String {
    val safeHour = hour.coerceIn(0, 23)
    val safeMinute = minute.coerceIn(0, 59)
    val amPm = if (safeHour < 12) "AM" else "PM"
    val hour12 = when (val h = safeHour % 12) {
      0 -> 12
      else -> h
    }
    return String.format(Locale.US, "%d:%02d %s", hour12, safeMinute, amPm)
  }

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return
    val channel = NotificationChannel(
      CHANNEL_ID,
      context.getString(R.string.reels_daily_notif_channel_name),
      NotificationManager.IMPORTANCE_DEFAULT
    ).apply {
      description = context.getString(R.string.reels_daily_notif_channel_desc)
    }
    manager.createNotificationChannel(channel)
  }

  @JvmOverloads
  fun ensureDailyReminderScheduled(
    context: Context,
    nowMs: Long = System.currentTimeMillis()
  ) {
    val appContext = context.applicationContext
    if (!ReelsPreferences.isDailyNotificationEnabled(appContext)) {
      cancelDailyReminder(appContext)
      return
    }
    val existingAlarm = buildAlarmPendingIntent(
      context = appContext,
      triggerAtMillis = 0L,
      flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    )
    val nextTriggerMs = ReelsPreferences.getDailyNotificationNextTriggerMs(appContext)
    if (existingAlarm == null || nextTriggerMs <= 0L || nowMs > nextTriggerMs + INEXACT_GRACE_WINDOW_MS) {
      scheduleDailyReminder(appContext, fromTimeMs = nowMs)
    }
  }

  @JvmOverloads
  fun scheduleDailyReminder(
    context: Context,
    fromTimeMs: Long = System.currentTimeMillis()
  ) {
    val appContext = context.applicationContext
    if (!ReelsPreferences.isDailyNotificationEnabled(appContext)) {
      cancelDailyReminder(appContext)
      return
    }
    ensureChannel(appContext)
    val hour = ReelsPreferences.getDailyNotificationHour(appContext)
    val minute = ReelsPreferences.getDailyNotificationMinute(appContext)
    val referenceCal = Calendar.getInstance().apply { timeInMillis = fromTimeMs }
    val delayMs = computeInitialDelayMillis(hour, minute, referenceCal)
    val triggerAtMillis = fromTimeMs + delayMs
    ReelsPreferences.setDailyNotificationNextTriggerMs(appContext, triggerAtMillis)

    scheduleWakeupAlarm(appContext, triggerAtMillis)
    val backupDelayMs =
      (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(1_000L) + FALLBACK_WORK_DELAY_MS
    scheduleBackupWork(appContext, backupDelayMs, triggerAtMillis)
  }

  @SuppressLint("MissingPermission")
  private fun scheduleWakeupAlarm(context: Context, triggerAtMillis: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pendingIntent = buildAlarmPendingIntent(
      context = context,
      triggerAtMillis = triggerAtMillis,
      flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ) ?: return
    runCatching { alarmManager.cancel(pendingIntent) }
    runCatching {
      AlarmManagerCompat.setAndAllowWhileIdle(
        alarmManager,
        AlarmManager.RTC_WAKEUP,
        triggerAtMillis,
        pendingIntent
      )
    }
  }

  private fun scheduleBackupWork(
    context: Context,
    backupDelayMs: Long,
    triggerAtMillis: Long
  ) {
    val request = OneTimeWorkRequestBuilder<ReelsDailyNotificationWorker>()
      .setInitialDelay(backupDelayMs.coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
      .setInputData(workDataOf(EXTRA_TRIGGER_AT_MS to triggerAtMillis))
      .build()
    runCatching {
      WorkManager.getInstance(context).enqueueUniqueWork(
        UNIQUE_WORK_NAME,
        ExistingWorkPolicy.REPLACE,
        request
      )
    }
  }

  private fun buildAlarmPendingIntent(
    context: Context,
    triggerAtMillis: Long,
    flags: Int
  ): PendingIntent? {
    val intent = Intent(context, ReelsDailyNotificationReceiver::class.java).apply {
      action = ACTION_DAILY_REMINDER
      putExtra(EXTRA_TRIGGER_AT_MS, triggerAtMillis)
    }
    return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
  }

  fun cancelDailyReminder(context: Context) {
    val appContext = context.applicationContext
    ReelsPreferences.setDailyNotificationNextTriggerMs(appContext, 0L)
    ReelsPreferences.clearDailyNotificationLastHandledMs(appContext)
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    val existing = buildAlarmPendingIntent(
      context = appContext,
      triggerAtMillis = 0L,
      flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    )
    if (existing != null) {
      runCatching { alarmManager?.cancel(existing) }
      existing.cancel()
    }
    runCatching {
      WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
  }

  internal suspend fun executeScheduledReminder(
    context: Context,
    scheduledTriggerMs: Long,
    allowNetworkRefresh: Boolean = false
  ): Boolean {
    val appContext = context.applicationContext
    if (!ReelsPreferences.isDailyNotificationEnabled(appContext)) {
      cancelDailyReminder(appContext)
      return false
    }
    if (scheduledTriggerMs > 0L &&
      !ReelsPreferences.tryMarkDailyNotificationTriggerHandled(appContext, scheduledTriggerMs)
    ) {
      ensureDailyReminderScheduled(appContext)
      return false
    }

    // Schedule next day first so any downstream error never breaks tomorrow's reminder.
    val nextBaselineMs = maxOf(System.currentTimeMillis(), scheduledTriggerMs) + 120_000L
    scheduleDailyReminder(appContext, fromTimeMs = nextBaselineMs)

    // Post immediately using cached/bundled SQLite DB so Doze network restrictions never block it.
    val posted = runCatching {
      showDailyVerseNotificationNow(context = appContext, refreshRemoteFeed = false)
    }.onFailure { err ->
      Timber.w(err, "Failed showing scheduled daily verse notification")
    }.getOrDefault(false)

    // Refresh remote feed only in WorkManager (never inside BroadcastReceiver.goAsync()).
    val app = appContext as? ReelsApplication
    if (allowNetworkRefresh && posted && app != null) {
      withTimeoutOrNull(3_000L) {
        runCatching { ReelsDailyVerseCatalog.fetchAndCacheFeed(appContext, app.okHttpClient) }
      }
    }
    return posted
  }

  fun showDailyVerseNotificationNow(
    context: Context,
    refreshRemoteFeed: Boolean = true
  ): Boolean {
    val appContext = context.applicationContext
    if (!hasNotificationPermission(appContext)) return false
    ensureChannel(appContext)

    val app = appContext as? ReelsApplication
    val feed = if (refreshRemoteFeed && app != null) {
      ReelsDailyVerseCatalog.fetchAndCacheFeed(appContext, app.okHttpClient)
    } else {
      ReelsDailyVerseCatalog.loadCachedOrBundledFeed(appContext)
    }
    val entry = ReelsDailyVerseCatalog.resolvePrimaryEntry(feed, fridayCardOn = ReelsFriday.isEnabled(appContext))
    val catalog = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(appContext)
    ReelsTranslationCatalog.ensureBundledTranslationExtracted(appContext)
    val cardData = ReelsQuranRepository.buildShareCardDataForRange(
      context = appContext,
      sura = entry.sura,
      startAyah = entry.startAyah,
      endAyah = entry.endAyah,
      catalog = catalog
    )
    val surahName = app?.reelsTranslationViewDependencies
      ?.getSuraName(appContext, entry.sura, wantPrefix = false)
      ?: "Surah ${entry.sura}"
    val verseRef = if (entry.startAyah == entry.endAyah) {
      "$surahName ${entry.sura}:${entry.startAyah}"
    } else {
      "$surahName ${entry.sura}:${entry.startAyah}–${entry.endAyah}"
    }
    val titleRes = if (entry.tag == "friday") {
      R.string.reels_friday_reminder
    } else {
      R.string.reels_daily_verse
    }
    val title = "${appContext.getString(titleRes)} • $verseRef"

    val cleanTranslation = ReelsQuranRepository.stripInlineFootnoteMarkers(cardData.translationText)
    val previewSummary = cleanTranslation.ifBlank { cardData.arabicText }
    val expandedBody = buildString {
      if (cardData.arabicText.isNotBlank()) {
        append(cardData.arabicText)
      }
      if (cleanTranslation.isNotBlank()) {
        if (isNotEmpty()) append("\n\n")
        append(cleanTranslation)
      }
    }

    val previewIntent = createActionPendingIntent(appContext, 101, ACTION_PREVIEW, entry)
    val videoIntent = createActionPendingIntent(appContext, 102, ACTION_SHARE_VIDEO, entry)
    val imageIntent = createActionPendingIntent(appContext, 103, ACTION_SHARE_IMAGE, entry)

    val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notif_daily_verse)
      .setColor(0xFF032B23.toInt())
      .setContentTitle(title)
      .setContentText(previewSummary)
      .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setAutoCancel(true)
      .setContentIntent(previewIntent)
      .addAction(0, appContext.getString(R.string.reels_create_video), videoIntent)
      .addAction(0, appContext.getString(R.string.reels_create_card), imageIntent)
      .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      return false
    }
    NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
    return true
  }

  internal fun buildActionIntent(
    context: Context,
    action: String,
    entry: ReelsDailyVerseEntry
  ): Intent = Intent(context, ReelsMainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    putExtra(EXTRA_NOTIFICATION_ACTION, action)
    putExtra(EXTRA_SURA, entry.sura)
    putExtra(EXTRA_START_AYAH, entry.startAyah)
    putExtra(EXTRA_END_AYAH, entry.endAyah)
    entry.qariId?.let { putExtra(EXTRA_QARI_ID, it) }
    entry.tag?.let { putExtra(EXTRA_TAG, it) }
    entry.backgroundId?.let { putExtra(EXTRA_BACKGROUND_ID, it) }
  }

  private fun createActionPendingIntent(
    context: Context,
    requestCode: Int,
    action: String,
    entry: ReelsDailyVerseEntry
  ): PendingIntent {
    val intent = buildActionIntent(context, action, entry)
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }
  internal const val RECEIVER_ACTION_DAILY_REMINDER = ACTION_DAILY_REMINDER
  internal const val WORK_EXTRA_TRIGGER_AT_MS = EXTRA_TRIGGER_AT_MS
}

class ReelsDailyNotificationReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val appContext = context.applicationContext
    val action = intent?.action ?: return

    if (action == ReelsFriday.RECEIVER_ACTION_KAHF || action == ReelsFriday.RECEIVER_ACTION_DUA) {
      ReelsFriday.onAlarm(appContext, action)
      return
    }
    if (action == ReelsProtectionReminder.RECEIVER_ACTION) {
      ReelsProtectionReminder.onAlarm(
        appContext,
        intent.getStringExtra(ReelsProtectionReminder.EXTRA_KEY),
        ProtectionPeriod.fromKey(intent.getStringExtra(ReelsProtectionReminder.EXTRA_PERIOD))
      )
      return
    }
    if (action == ReelsNightReminder.RECEIVER_ACTION) {
      ReelsNightReminder.onAlarm(appContext, intent.getStringExtra(ReelsNightReminder.EXTRA_NIGHT_KEY))
      return
    }

    if (action == ReelsKhatmahReminderManager.RECEIVER_ACTION_KHATMAH_REMINDER) {
      val expectedSlotIndex = intent.getIntExtra(ReelsKhatmahReminderManager.EXTRA_SLOT_INDEX, -1)
      val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
      val wakeLock = runCatching {
        powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videoquran:khatmah_reminder")
          ?.apply { acquire(10_000L) }
      }.getOrNull()
      val pendingResult = goAsync()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          ReelsKhatmahReminderManager.executeScheduledReminder(
            context = appContext,
            expectedSlotIndex = expectedSlotIndex
          )
        } finally {
          runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
          pendingResult.finish()
        }
      }
      return
    }

    if (action == ReelsDailyNotificationManager.RECEIVER_ACTION_DAILY_REMINDER) {
      if (!ReelsPreferences.isDailyNotificationEnabled(appContext)) {
        ReelsDailyNotificationManager.cancelDailyReminder(appContext)
        return
      }
      val scheduledTriggerMs = intent.getLongExtra(
        ReelsDailyNotificationManager.WORK_EXTRA_TRIGGER_AT_MS,
        0L
      )
      val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
      val wakeLock = runCatching {
        powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videoquran:daily_reminder")
          ?.apply { acquire(10_000L) }
      }.getOrNull()
      val pendingResult = goAsync()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          ReelsDailyNotificationManager.executeScheduledReminder(
            context = appContext,
            scheduledTriggerMs = scheduledTriggerMs,
            allowNetworkRefresh = false
          )
        } finally {
          runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
          pendingResult.finish()
        }
      }
      return
    }

    when (action) {
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_MY_PACKAGE_REPLACED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED -> {
        if (ReelsPreferences.isDailyNotificationEnabled(appContext)) {
          ReelsDailyNotificationManager.scheduleDailyReminder(appContext)
        } else {
          ReelsDailyNotificationManager.cancelDailyReminder(appContext)
        }
        ReelsKhatmahReminderManager.ensureScheduled(appContext)
      }
    }
  }
}

class ReelsDailyNotificationWorker(
  appContext: Context,
  workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
  override suspend fun doWork(): Result {
    val scheduledTriggerMs = inputData.getLong(
      ReelsDailyNotificationManager.WORK_EXTRA_TRIGGER_AT_MS,
      0L
    )
    ReelsDailyNotificationManager.executeScheduledReminder(
      context = applicationContext,
      scheduledTriggerMs = scheduledTriggerMs,
      allowNetworkRefresh = true
    )
    return Result.success()
  }
}
