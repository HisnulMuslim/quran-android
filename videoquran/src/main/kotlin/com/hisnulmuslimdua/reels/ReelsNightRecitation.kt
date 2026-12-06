package com.hisnulmuslimdua.reels

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import java.util.Calendar
import java.util.TimeZone

/** One contiguous ayah range played as a single Video Mode item. */
data class NightRecitationSegment(
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int
)

/**
 * The Sunnah recitations before sleep, in fixed play order. Users may include or skip any of them,
 * but never reorder: the three Quls always come last (recited lying down, then blowing into the
 * hands and wiping over the body, three times: Bukhari 5017).
 */
enum class NightRecitationItem(
  val key: String,
  @StringRes val labelRes: Int,
  @StringRes val referenceRes: Int,
  val approxMinutes: Int,
  val segments: List<NightRecitationSegment>,
  val passes: Int = 1
) {
  AS_SAJDAH(
    key = "sajdah",
    labelRes = R.string.reels_night_item_sajdah,
    referenceRes = R.string.reels_night_ref_sajdah_mulk,
    approxMinutes = 6,
    segments = listOf(NightRecitationSegment(32, 1, 30))
  ),
  AL_MULK(
    key = "mulk",
    labelRes = R.string.reels_night_item_mulk,
    referenceRes = R.string.reels_night_ref_sajdah_mulk,
    approxMinutes = 6,
    segments = listOf(NightRecitationSegment(67, 1, 30))
  ),
  AYAT_AL_KURSI(
    key = "kursi",
    labelRes = R.string.reels_night_item_kursi,
    referenceRes = R.string.reels_night_ref_kursi,
    approxMinutes = 1,
    segments = listOf(NightRecitationSegment(2, 255, 255))
  ),
  BAQARAH_END(
    key = "baqarah_end",
    labelRes = R.string.reels_night_item_baqarah_end,
    referenceRes = R.string.reels_night_ref_baqarah_end,
    approxMinutes = 2,
    segments = listOf(NightRecitationSegment(2, 285, 286))
  ),
  THREE_QULS(
    key = "quls",
    labelRes = R.string.reels_night_item_quls,
    referenceRes = R.string.reels_night_ref_quls,
    approxMinutes = 3,
    segments = listOf(
      NightRecitationSegment(112, 1, 4),
      NightRecitationSegment(113, 1, 5),
      NightRecitationSegment(114, 1, 6)
    ),
    passes = 3
  );

  companion object {
    fun fromKey(key: String?): NightRecitationItem? = entries.firstOrNull { it.key == key }
  }
}

/**
 * One step of the night playlist, plus whether a short breather should precede it. [item] and
 * [pass] (0-based round) let the reader show "3 of 5 · Ayat al-Kursi · Round 2 of 3".
 */
data class NightPlaylistStep(
  val segment: NightRecitationSegment,
  val pauseBeforeMs: Long = 0L,
  val item: NightRecitationItem? = null,
  val pass: Int = 0
)

/** When the Before Sleep card opens: a buffer after Isha, or a time the user sets. */
enum class NightScheduleMode(val key: String) {
  AFTER_ISHA("after_isha"),
  FIXED_TIME("fixed_time");

  companion object {
    fun fromKey(key: String?): NightScheduleMode = entries.firstOrNull { it.key == key } ?: AFTER_ISHA
  }
}

object ReelsNightRecitation {

  val BUFFER_OPTIONS_MINUTES = listOf(30, 60, 90, 120)
  const val DEFAULT_BUFFER_MINUTES = 60

  /**
   * Gap before each repeat pass of the Quls, leaving time to blow into the hands and wipe over the
   * body. Shown on screen with a countdown and a "Continue" button, so it never looks finished.
   */
  const val QULS_PASS_PAUSE_MS = 8_000L

  private const val PREFS_NAME = "reels_night_recitation_prefs"
  private const val KEY_ENABLED = "enabled"
  private const val KEY_BUFFER_MINUTES = "buffer_minutes"
  private const val KEY_SELECTED_ITEMS = "selected_items"
  private const val KEY_COMPLETED_NIGHT = "completed_night_key"
  private const val KEY_SCHEDULE_MODE = "schedule_mode"
  private const val KEY_FIXED_MINUTES = "fixed_minutes"
  private const val KEY_REMINDER_ENABLED = "reminder_enabled"
  private const val KEY_HIDDEN_NIGHT = "hidden_night_key"
  const val DEFAULT_FIXED_MINUTES = 22 * 60

  private fun prefs(context: Context): SharedPreferences =
    (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

  fun setEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    ReelsNightReminder.ensureScheduled(context)
  }

  fun getScheduleMode(context: Context): NightScheduleMode =
    NightScheduleMode.fromKey(prefs(context).getString(KEY_SCHEDULE_MODE, null))

  fun setScheduleMode(context: Context, mode: NightScheduleMode) {
    prefs(context).edit().putString(KEY_SCHEDULE_MODE, mode.key).apply()
    ReelsNightReminder.ensureScheduled(context)
  }

  /** "Set time" start, minutes after midnight (may fall after midnight, e.g. 00:30). */
  fun getFixedMinutes(context: Context): Int =
    prefs(context).getInt(KEY_FIXED_MINUTES, DEFAULT_FIXED_MINUTES).coerceIn(0, MINUTES_PER_DAY - 1)

  fun setFixedMinutes(context: Context, minutes: Int) {
    prefs(context).edit().putInt(KEY_FIXED_MINUTES, minutes.coerceIn(0, MINUTES_PER_DAY - 1)).apply()
    ReelsNightReminder.ensureScheduled(context)
  }

  /** One notification when the card opens (off by default). */
  fun isReminderEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_REMINDER_ENABLED, false)

  fun setReminderEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply()
    ReelsNightReminder.ensureScheduled(context)
  }

  /** "Hide for tonight": hides the card for the night in progress only. */
  fun hideForTonight(context: Context) {
    val key = currentNightKey(context) ?: return
    prefs(context).edit().putString(KEY_HIDDEN_NIGHT, key).apply()
    ReelsNightReminder.ensureScheduled(context)
  }

  fun unhide(context: Context) {
    prefs(context).edit().remove(KEY_HIDDEN_NIGHT).apply()
    ReelsNightReminder.ensureScheduled(context)
  }

  internal fun isHidden(context: Context, nightKey: String): Boolean =
    prefs(context).getString(KEY_HIDDEN_NIGHT, null) == nightKey

  fun getBufferMinutes(context: Context): Int {
    val stored = prefs(context).getInt(KEY_BUFFER_MINUTES, DEFAULT_BUFFER_MINUTES)
    return if (stored in BUFFER_OPTIONS_MINUTES) stored else DEFAULT_BUFFER_MINUTES
  }

  fun setBufferMinutes(context: Context, minutes: Int) {
    prefs(context).edit().putInt(KEY_BUFFER_MINUTES, minutes).apply()
    ReelsNightReminder.ensureScheduled(context)
  }

  /** Selected items in fixed play order. Defaults to all; never empty. */
  fun getSelectedItems(context: Context): List<NightRecitationItem> {
    val raw = prefs(context).getString(KEY_SELECTED_ITEMS, null)
      ?: return NightRecitationItem.entries.toList()
    return parseSelection(raw)
  }

  fun setSelectedItems(context: Context, items: Collection<NightRecitationItem>) {
    if (items.isEmpty()) return
    prefs(context).edit().putString(KEY_SELECTED_ITEMS, items.joinToString(",") { it.key }).apply()
    ReelsNightReminder.ensureScheduled(context) // the reminder lists what will be recited
  }

  internal fun parseSelection(raw: String): List<NightRecitationItem> {
    val keys = raw.split(',').map { it.trim() }.toSet()
    val parsed = NightRecitationItem.entries.filter { it.key in keys }
    return parsed.ifEmpty { NightRecitationItem.entries.toList() }
  }

  fun isCompleted(context: Context, nightKey: String): Boolean =
    prefs(context).getString(KEY_COMPLETED_NIGHT, null) == nightKey

  fun markCompleted(context: Context, nightKey: String) {
    prefs(context).edit().putString(KEY_COMPLETED_NIGHT, nightKey).apply()
    ReelsQuranDays.markToday(context)
    ReelsNightReminder.ensureScheduled(context) // no reminder for a night already recited
  }

  fun totalApproxMinutes(items: Collection<NightRecitationItem>): Int =
    items.sumOf { it.approxMinutes }

  /** "Before Sleep · 3 of 5 · Ayat al-Kursi · Round 2 of 3" for the step at [index]. */
  fun stepTitle(context: Context, playlist: List<NightPlaylistStep>, index: Int): String? {
    val step = playlist.getOrNull(index) ?: return null
    val item = step.item ?: return null
    val items = playlist.mapNotNull { it.item }.distinct()
    val parts = mutableListOf(
      context.getString(R.string.reels_night_session_title),
      context.getString(R.string.reels_night_session_position, items.indexOf(item) + 1, items.size),
      context.getString(if (item.passes > 1) R.string.reels_night_session_quls else item.labelRes)
    )
    if (item.passes > 1) {
      parts += context.getString(R.string.reels_night_session_round, step.pass + 1, item.passes)
    }
    return parts.joinToString(" · ")
  }

  /** Expands the selection into play steps, in fixed order, repeating multi-pass items. */
  fun buildPlaylist(items: Collection<NightRecitationItem>): List<NightPlaylistStep> {
    val selected = items.toSet()
    val steps = mutableListOf<NightPlaylistStep>()
    NightRecitationItem.entries.filter { it in selected }.forEach { item ->
      repeat(item.passes) { pass ->
        item.segments.forEachIndexed { index, segment ->
          val pause = if (pass > 0 && index == 0) QULS_PASS_PAUSE_MS else 0L
          steps += NightPlaylistStep(segment, pause, item, pass)
        }
      }
    }
    return steps
  }

  /**
   * Returns the date key of the night that is in progress, or null outside the window.
   * The window opens at Isha + [bufferMinutes] and closes at the next Fajr; after midnight it
   * still belongs to the previous evening's night.
   */
  internal fun resolveNightKey(
    nowMinutes: Int,
    todayIshaMinutes: Int,
    todayFajrMinutes: Int,
    bufferMinutes: Int,
    todayKey: String,
    yesterdayKey: String
  ): String? {
    val opensAt = (todayIshaMinutes + bufferMinutes).coerceAtMost(MINUTES_PER_DAY - 1)
    return resolveNightKeyForWindow(nowMinutes, opensAt, todayFajrMinutes, todayKey, yesterdayKey)
  }

  /**
   * The night (keyed by its evening's date) that [nowMinutes] falls in, or null outside the window.
   * A set time before Fajr (e.g. 00:30) opens after midnight and still belongs to the previous evening.
   */
  internal fun resolveNightKeyForWindow(
    nowMinutes: Int,
    opensAtMinutes: Int,
    fajrMinutes: Int,
    todayKey: String,
    yesterdayKey: String
  ): String? = if (opensAtMinutes >= fajrMinutes) {
    when {
      nowMinutes >= opensAtMinutes -> todayKey
      nowMinutes < fajrMinutes -> yesterdayKey
      else -> null
    }
  } else {
    if (nowMinutes in opensAtMinutes until fajrMinutes) yesterdayKey else null
  }

  /** Opening minute for the evening of [day] and the Fajr minute that closes the card. */
  internal fun windowFor(context: Context, day: Calendar): Pair<Int, Int> {
    val settings = ReelsKhatmahStore.getState(context)
    val tz = day.timeZone ?: TimeZone.getDefault()
    val schedule = runCatching {
      ReelsPrayerTimeCalculator.calculateDailySchedule(
        year = day.get(Calendar.YEAR),
        month1Based = day.get(Calendar.MONTH) + 1,
        dayOfMonth = day.get(Calendar.DAY_OF_MONTH),
        latitude = settings.latitude,
        longitude = settings.longitude,
        timeZoneOffsetHours = tz.getOffset(day.timeInMillis) / 3_600_000.0,
        method = settings.calcMethod,
        madhab = settings.asrMadhab
      )
    }.getOrNull()
    val ishaMinutes = schedule?.ishaMinutes ?: FALLBACK_ISHA_MINUTES
    val fajrMinutes = schedule?.fajrMinutes ?: FALLBACK_FAJR_MINUTES
    val opensAt = when (getScheduleMode(context)) {
      NightScheduleMode.AFTER_ISHA -> (ishaMinutes + getBufferMinutes(context)).coerceAtMost(MINUTES_PER_DAY - 1)
      NightScheduleMode.FIXED_TIME -> getFixedMinutes(context)
    }
    return opensAt to fajrMinutes
  }

  /** The night the Home card shows for: the current one unless hidden for tonight. */
  fun visibleNightKey(context: Context, now: Calendar = Calendar.getInstance()): String? =
    currentNightKey(context, now)?.takeUnless { isHidden(context, it) }

  /** "From Isha + 60 min until Fajr" / "From 10:30 PM until Fajr". */
  fun scheduleSummary(context: Context): String = when (getScheduleMode(context)) {
    NightScheduleMode.AFTER_ISHA -> context.getString(R.string.reels_night_summary_after_isha, getBufferMinutes(context))
    NightScheduleMode.FIXED_TIME -> context.getString(
      R.string.reels_night_summary_fixed,
      ReelsPrayerTimeCalculator.formatMinutes12h(getFixedMinutes(context))
    )
  }

  /** "Tonight: 9:47 PM until Fajr (5:02 AM)". */
  fun tonightSummary(context: Context, now: Calendar = Calendar.getInstance()): String {
    val (opensAt, fajr) = windowFor(context, now)
    return context.getString(
      R.string.reels_night_tonight_fmt,
      ReelsPrayerTimeCalculator.formatMinutes12h(opensAt),
      ReelsPrayerTimeCalculator.formatMinutes12h(fajr)
    )
  }

  /** Night key for "now" using the prayer location & method shared with the Reading Plan. */
  fun currentNightKey(context: Context, now: Calendar = Calendar.getInstance()): String? {
    if (!isEnabled(context)) return null
    val (opensAt, fajr) = windowFor(context, now)
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return resolveNightKeyForWindow(
      nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE),
      opensAtMinutes = opensAt,
      fajrMinutes = fajr,
      todayKey = ReelsKhatmahPlanEngine.formatDateKey(now),
      yesterdayKey = ReelsKhatmahPlanEngine.formatDateKey(yesterday)
    )
  }

  internal const val MINUTES_PER_DAY = 24 * 60
  private const val FALLBACK_ISHA_MINUTES = 20 * 60
  private const val FALLBACK_FAJR_MINUTES = 5 * 60
}

/**
 * Optional bedtime reminder: one notification when the Before Sleep card opens. Isha moves every
 * day, so only the next night is scheduled; each alarm schedules the one after it. Nights already
 * recited or hidden are skipped.
 */
object ReelsNightReminder {
  const val CHANNEL_ID = "reels_night_reminder"
  private const val NOTIFICATION_ID = 4510
  private const val ALARM_REQUEST_CODE = 4511
  private const val OPEN_REQUEST_CODE = 4512
  const val RECEIVER_ACTION = "com.hisnulmuslimdua.reels.ACTION_NIGHT_REMINDER"
  const val EXTRA_NIGHT_KEY = "reels_night_key"
  /** Notification tap: start the Before Sleep recitations in Video Mode. */
  const val ACTION_NIGHT_RECITE = "night_recite"

  fun ensureScheduled(context: Context, now: Calendar = Calendar.getInstance()) {
    val appContext = context.applicationContext ?: context
    // Every Before Sleep / Reading Plan change lands here: keep the Home Screen widget in step.
    ReelsTodayWidget.requestUpdate(appContext)
    cancel(appContext)
    if (!ReelsNightRecitation.isEnabled(appContext) || !ReelsNightRecitation.isReminderEnabled(appContext)) return
    val (nightKey, triggerAt) = nextTrigger(appContext, now) ?: return
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.setAndAllowWhileIdle(
      AlarmManager.RTC_WAKEUP,
      triggerAt,
      alarmIntent(appContext, nightKey, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) ?: return
    )
  }

  /** The next night to remind about and when, within a week. */
  internal fun nextTrigger(context: Context, now: Calendar): Pair<String, Long>? {
    for (offset in 0..7) {
      val evening = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, offset)
      }
      val key = ReelsKhatmahPlanEngine.formatDateKey(evening)
      if (ReelsNightRecitation.isCompleted(context, key) || ReelsNightRecitation.isHidden(context, key)) continue
      val (opensAt, fajr) = ReelsNightRecitation.windowFor(context, evening)
      val fire = (evening.clone() as Calendar).apply {
        if (opensAt < fajr) add(Calendar.DAY_OF_YEAR, 1) // a set time after midnight
        set(Calendar.HOUR_OF_DAY, opensAt / 60)
        set(Calendar.MINUTE, opensAt % 60)
      }
      if (fire.timeInMillis > now.timeInMillis) return key to fire.timeInMillis
    }
    return null
  }

  /** Called by the alarm: posts the reminder if tonight still needs it, then schedules the next. */
  fun onAlarm(context: Context, nightKey: String?) {
    val appContext = context.applicationContext ?: context
    val stillWanted = nightKey != null &&
      ReelsNightRecitation.isEnabled(appContext) &&
      ReelsNightRecitation.isReminderEnabled(appContext) &&
      !ReelsNightRecitation.isCompleted(appContext, nightKey) &&
      !ReelsNightRecitation.isHidden(appContext, nightKey)
    if (stillWanted) post(appContext)
    // Schedule from a minute later so the night that just opened is not picked again.
    ensureScheduled(appContext, Calendar.getInstance().apply { add(Calendar.MINUTE, 1) })
  }

  fun cancel(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val existing = alarmIntent(context, null, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
    alarmManager.cancel(existing)
    existing.cancel()
  }

  private fun post(context: Context) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.reels_night_notif_channel_name),
          NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = context.getString(R.string.reels_night_notif_channel_desc) }
      )
    }
    val items = ReelsNightRecitation.getSelectedItems(context).joinToString(" · ") { context.getString(it.labelRes) }
    val openIntent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, ACTION_NIGHT_RECITE)
      // Notification requests carry a surah; the Before Sleep playlist ignores it.
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, 67)
    }
    val contentIntent = PendingIntent.getActivity(
      context,
      OPEN_REQUEST_CODE,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val body = context.getString(R.string.reels_night_notif_body, items)
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(context.getString(R.string.reels_night_card_label))
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setContentIntent(contentIntent)
      .setAutoCancel(true)
      .addAction(0, context.getString(R.string.reels_night_card_play), contentIntent)
      .build()
    runCatching { manager.notify(NOTIFICATION_ID, notification) }
  }

  private fun alarmIntent(context: Context, nightKey: String?, flags: Int): PendingIntent? {
    val intent = Intent(context, ReelsDailyNotificationReceiver::class.java).apply {
      action = RECEIVER_ACTION
      if (nightKey != null) putExtra(EXTRA_NIGHT_KEY, nightKey)
    }
    return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
  }
}
