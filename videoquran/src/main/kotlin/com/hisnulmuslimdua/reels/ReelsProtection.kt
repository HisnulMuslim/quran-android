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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.app.NotificationCompat
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * Morning & Evening Protection (iOS VQProtection): Ayat al-Kursi and the three Quls ×3, a Today card
 * from Fajr until Dhuhr and from Asr until Isha. A preset on the recitation engine (ReelsRecitation):
 * the same Quls as Before Sleep, recited without blowing (Abu Dawud 5082 says recite).
 */

enum class ProtectionPeriod(
  val key: String,
  @StringRes val titleRes: Int,
  @StringRes val headlineRes: Int,
  @StringRes val doneRes: Int,
  @StringRes val untilRes: Int,
  @StringRes val hideRes: Int
) {
  MORNING(
    "morning",
    R.string.reels_protection_morning,
    R.string.reels_protection_morning_headline,
    R.string.reels_protection_morning_done,
    R.string.reels_protection_until_dhuhr,
    R.string.reels_protection_hide_morning
  ),
  EVENING(
    "evening",
    R.string.reels_protection_evening,
    R.string.reels_protection_evening_headline,
    R.string.reels_protection_evening_done,
    R.string.reels_protection_until_isha,
    R.string.reels_protection_hide_evening
  );

  /** Sunrise and dusk (Friday's card has the sun; Before Sleep the moon). */
  val icon: ImageVector get() = if (this == MORNING) Icons.Filled.WbTwilight else Icons.Filled.NightsStay

  companion object {
    fun fromKey(key: String?): ProtectionPeriod? = entries.firstOrNull { it.key == key }
  }
}

enum class ProtectionItem(
  val key: String,
  @StringRes val labelRes: Int,
  @StringRes val referenceRes: Int,
  val approxMinutes: Int
) {
  AYAT_AL_KURSI("kursi", R.string.reels_night_item_kursi, R.string.reels_protection_ref_kursi, 1),
  THREE_QULS("quls", R.string.reels_night_item_quls, R.string.reels_protection_ref_quls, 3);

  /** Recited straight through: no blowing between rounds in the morning and evening. */
  fun toRecitationItem(context: Context): RecitationItem = when (this) {
    AYAT_AL_KURSI -> RecitationItem(
      key = key,
      title = context.getString(labelRes),
      reference = context.getString(referenceRes),
      approxMinutes = approxMinutes,
      segments = listOf(RecitationSegment(2, 255, 255))
    )
    THREE_QULS -> RecitationItem(
      key = key,
      title = context.getString(labelRes),
      roundTitle = context.getString(R.string.reels_night_session_quls),
      reference = context.getString(referenceRes),
      approxMinutes = approxMinutes,
      segments = listOf(
        RecitationSegment(112, 1, 4),
        RecitationSegment(113, 1, 5),
        RecitationSegment(114, 1, 6)
      ),
      repeats = 3
    )
  }
}

/** The period in progress, its key ("2026-12-06:morning") and when it closes (minutes of day). */
data class ProtectionWindow(val period: ProtectionPeriod, val key: String, val closesAt: Int)

object ReelsProtection {

  private const val PREFS_NAME = "reels_protection_prefs"
  private const val KEY_ENABLED = "enabled"
  private const val KEY_REMINDER = "reminder_enabled"
  private const val KEY_ITEMS = "selected_items"
  private const val KEY_COMPLETED = "completed_keys"
  private const val KEY_HIDDEN = "hidden_key"

  private const val FALLBACK_FAJR = 5 * 60
  private const val FALLBACK_DHUHR = 12 * 60
  private const val FALLBACK_ASR = 15 * 60 + 30
  private const val FALLBACK_ISHA = 20 * 60

  private val _revision = MutableStateFlow(0)
  /** Bumped on every change, so Today re-evaluates the card. */
  val revision: StateFlow<Int> = _revision

  private fun prefs(context: Context): SharedPreferences =
    (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private fun changed(context: Context) {
    _revision.value++
    ReelsProtectionReminder.ensureScheduled(context)
    // Today widget (its Morning & Evening card) and, through it, the Recitations widget.
    ReelsTodayWidget.requestUpdate(context)
  }

  fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

  fun setEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    changed(context)
  }

  /** One notification at Fajr and at Asr (off by default). */
  fun isReminderEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_REMINDER, false)

  fun setReminderEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_REMINDER, enabled).apply()
    changed(context)
  }

  /** Selected items in fixed order. Defaults to all; never empty. */
  fun getSelectedItems(context: Context): List<ProtectionItem> {
    val keys = prefs(context).getString(KEY_ITEMS, null)?.split(',')?.map { it.trim() }?.toSet()
      ?: return ProtectionItem.entries.toList()
    return ProtectionItem.entries.filter { it.key in keys }.ifEmpty { ProtectionItem.entries.toList() }
  }

  fun setSelectedItems(context: Context, items: Collection<ProtectionItem>) {
    if (items.isEmpty()) return
    prefs(context).edit().putString(KEY_ITEMS, items.joinToString(",") { it.key }).apply()
    changed(context)
  }

  fun totalApproxMinutes(items: Collection<ProtectionItem>): Int = items.sumOf { it.approxMinutes }

  internal fun key(dateKey: String, period: ProtectionPeriod) = "$dateKey:${period.key}"

  private fun completedKeys(context: Context): List<String> =
    prefs(context).getString(KEY_COMPLETED, null)?.split(',')?.filter { it.isNotBlank() }.orEmpty()

  fun isCompleted(context: Context, key: String): Boolean = key in completedKeys(context)

  fun markCompleted(context: Context, key: String) {
    val keys = completedKeys(context)
    if (key in keys) return
    // Only the last few are kept.
    prefs(context).edit().putString(KEY_COMPLETED, (keys + key).takeLast(4).joinToString(",")).apply()
    ReelsQuranDays.markToday(context)
    changed(context)
  }

  internal fun isHidden(context: Context, key: String): Boolean = prefs(context).getString(KEY_HIDDEN, null) == key

  fun hideCurrent(context: Context) {
    val key = currentWindow(context)?.key ?: return
    prefs(context).edit().putString(KEY_HIDDEN, key).apply()
    changed(context)
  }

  fun unhide(context: Context) {
    prefs(context).edit().remove(KEY_HIDDEN).apply()
    changed(context)
  }

  /** Fajr–Dhuhr and Asr–Isha on [day] (minutes of day), from the Reading Plan's prayer location. */
  internal fun windowsFor(context: Context, day: Calendar): List<Triple<ProtectionPeriod, Int, Int>> {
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
    return listOf(
      Triple(ProtectionPeriod.MORNING, schedule?.fajrMinutes ?: FALLBACK_FAJR, schedule?.dhuhrMinutes ?: FALLBACK_DHUHR),
      Triple(ProtectionPeriod.EVENING, schedule?.asrMinutes ?: FALLBACK_ASR, schedule?.ishaMinutes ?: FALLBACK_ISHA)
    )
  }

  /** The window [nowMinutes] falls in, or null outside both. */
  internal fun resolveWindow(
    nowMinutes: Int,
    windows: List<Triple<ProtectionPeriod, Int, Int>>,
    todayKey: String
  ): ProtectionWindow? = windows.firstOrNull { (_, opens, closes) -> nowMinutes in opens until closes }
    ?.let { (period, _, closes) -> ProtectionWindow(period, key(todayKey, period), closes) }

  /** The period in progress, or null outside both windows (or when the card is off). */
  fun currentWindow(context: Context, now: Calendar = Calendar.getInstance()): ProtectionWindow? {
    if (!isEnabled(context)) return null
    return resolveWindow(
      nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE),
      windows = windowsFor(context, now),
      todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
    )
  }

  /** The window the Today card shows for: the current one unless hidden. */
  fun visibleWindow(context: Context, now: Calendar = Calendar.getInstance()): ProtectionWindow? =
    currentWindow(context, now)?.takeUnless { isHidden(context, it.key) }

  /** "Morning: Fajr 5:02 AM until Dhuhr 11:58 AM · Evening: Asr 3:10 PM until Isha 6:45 PM". */
  fun todaySummary(context: Context, now: Calendar = Calendar.getInstance()): String {
    val (morning, evening) = windowsFor(context, now)
    return context.getString(
      R.string.reels_protection_today_fmt,
      ReelsPrayerTimeCalculator.formatMinutes12h(morning.second),
      ReelsPrayerTimeCalculator.formatMinutes12h(morning.third),
      ReelsPrayerTimeCalculator.formatMinutes12h(evening.second),
      ReelsPrayerTimeCalculator.formatMinutes12h(evening.third)
    )
  }

  fun routine(context: Context, period: ProtectionPeriod): RecitationRoutine = RecitationRoutine(
    name = context.getString(period.titleRes),
    icon = period.icon,
    items = getSelectedItems(context).map { it.toRecitationItem(context) },
    completion = RecitationCompletion.Line(context.getString(R.string.reels_protection_done_line))
  )

  /**
   * The session for [period] (or the period in progress). Reciting it marks the period done only
   * inside its own window.
   */
  fun session(context: Context, period: ProtectionPeriod? = null, now: Calendar = Calendar.getInstance()): RecitationSession {
    val window = currentWindow(context, now)
    val resolved = period ?: window?.period
      ?: if (now.get(Calendar.HOUR_OF_DAY) < 14) ProtectionPeriod.MORNING else ProtectionPeriod.EVENING
    val key = window?.takeIf { it.period == resolved }?.key
    val appContext = context.applicationContext ?: context
    return RecitationSession(routine(context, resolved), RecitationSettings.PROTECTION) {
      key?.let { markCompleted(appContext, it) }
    }
  }
}

/**
 * Optional reminder: one notification when each window opens (Fajr, Asr). Prayer times move every
 * day, so only the next one is scheduled; each alarm schedules the one after it. Periods already
 * recited or hidden are skipped.
 */
object ReelsProtectionReminder {
  const val CHANNEL_ID = "reels_protection_reminder"
  private const val NOTIFICATION_ID = 4520
  private const val ALARM_REQUEST_CODE = 4521
  private const val OPEN_REQUEST_CODE = 4522
  const val RECEIVER_ACTION = "com.hisnulmuslimdua.reels.ACTION_PROTECTION_REMINDER"
  const val EXTRA_KEY = "reels_protection_key"
  const val EXTRA_PERIOD = "reels_protection_period"
  /** Notification tap: recite the period in Video Mode. */
  const val ACTION_PROTECTION_RECITE = "protection_recite"

  fun ensureScheduled(context: Context, now: Calendar = Calendar.getInstance()) {
    val appContext = context.applicationContext ?: context
    cancel(appContext)
    if (!ReelsProtection.isEnabled(appContext) || !ReelsProtection.isReminderEnabled(appContext)) return
    val (key, period, triggerAt) = nextTrigger(appContext, now) ?: return
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.setAndAllowWhileIdle(
      AlarmManager.RTC_WAKEUP,
      triggerAt,
      alarmIntent(appContext, key, period, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) ?: return
    )
  }

  /** The next window to remind about and when, within a week. */
  internal fun nextTrigger(context: Context, now: Calendar): Triple<String, ProtectionPeriod, Long>? {
    for (offset in 0..7) {
      val day = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, offset)
      }
      val dateKey = ReelsKhatmahPlanEngine.formatDateKey(day)
      for ((period, opensAt, _) in ReelsProtection.windowsFor(context, day)) {
        val key = ReelsProtection.key(dateKey, period)
        if (ReelsProtection.isCompleted(context, key) || ReelsProtection.isHidden(context, key)) continue
        val fire = (day.clone() as Calendar).apply {
          set(Calendar.HOUR_OF_DAY, opensAt / 60)
          set(Calendar.MINUTE, opensAt % 60)
        }
        if (fire.timeInMillis > now.timeInMillis) return Triple(key, period, fire.timeInMillis)
      }
    }
    return null
  }

  /** Called by the alarm: posts the reminder if the period still needs it, then schedules the next. */
  fun onAlarm(context: Context, key: String?, period: ProtectionPeriod?) {
    val appContext = context.applicationContext ?: context
    val stillWanted = key != null && period != null &&
      ReelsProtection.isEnabled(appContext) &&
      ReelsProtection.isReminderEnabled(appContext) &&
      !ReelsProtection.isCompleted(appContext, key) &&
      !ReelsProtection.isHidden(appContext, key)
    if (stillWanted && period != null) post(appContext, period)
    // Schedule from a minute later so the window that just opened is not picked again.
    ensureScheduled(appContext, Calendar.getInstance().apply { add(Calendar.MINUTE, 1) })
  }

  fun cancel(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val existing = alarmIntent(context, null, null, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
    alarmManager.cancel(existing)
    existing.cancel()
  }

  private fun post(context: Context, period: ProtectionPeriod) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.reels_protection_notif_channel_name),
          NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = context.getString(R.string.reels_protection_notif_channel_desc) }
      )
    }
    val items = ReelsProtection.getSelectedItems(context).joinToString(" · ") { context.getString(it.labelRes) }
    val openIntent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, ACTION_PROTECTION_RECITE)
      // The period rides in the tag; notification requests carry a surah, which the routine ignores.
      putExtra(ReelsDailyNotificationManager.EXTRA_TAG, period.key)
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, 2)
    }
    val contentIntent = PendingIntent.getActivity(
      context,
      OPEN_REQUEST_CODE,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val body = context.getString(R.string.reels_protection_notif_body, items)
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(context.getString(period.titleRes))
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setContentIntent(contentIntent)
      .setAutoCancel(true)
      .addAction(0, context.getString(R.string.reels_night_card_play), contentIntent)
      .build()
    runCatching { manager.notify(NOTIFICATION_ID, notification) }
  }

  private fun alarmIntent(context: Context, key: String?, period: ProtectionPeriod?, flags: Int): PendingIntent? {
    val intent = Intent(context, ReelsDailyNotificationReceiver::class.java).apply {
      action = RECEIVER_ACTION
      if (key != null) putExtra(EXTRA_KEY, key)
      if (period != null) putExtra(EXTRA_PERIOD, period.key)
    }
    return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
  }
}

/** A time-bound Sunnah recitation pending on Today. */
sealed class SunnahCard(val id: String) {
  data class Night(val key: String) : SunnahCard("night")
  data class Friday(val key: String) : SunnahCard("friday")
  data class Protection(val window: ProtectionWindow) : SunnahCard("protection")
}

/**
 * Today shows one pending Sunnah card at a time: the one whose window closes soonest (Before Sleep
 * at Fajr, Morning at Dhuhr, Evening at Isha, Friday at Maghrib); the rest follow as lines.
 * iOS: VQQuranHomeView.pendingSunnah.
 */
object ReelsSunnahOrder {

  /** Minutes until each pending card closes, sorted soonest first. */
  internal fun order(
    nowMinutes: Int,
    todayKey: String,
    nightKey: String?,
    fajrMinutes: Int,
    fridayKey: String?,
    maghribMinutes: Int,
    protection: ProtectionWindow?
  ): List<SunnahCard> {
    val cards = mutableListOf<Pair<SunnahCard, Int>>()
    if (nightKey != null) {
      // The evening part of a night closes at tomorrow's Fajr; after midnight, at today's.
      val left = if (nightKey == todayKey && nowMinutes >= fajrMinutes) MINUTES_PER_DAY - nowMinutes + fajrMinutes else fajrMinutes - nowMinutes
      cards += SunnahCard.Night(nightKey) to left
    }
    if (fridayKey != null) {
      // Thursday night belongs to the coming Friday, which closes at its Maghrib.
      val left = if (fridayKey == todayKey) maghribMinutes - nowMinutes else MINUTES_PER_DAY - nowMinutes + maghribMinutes
      cards += SunnahCard.Friday(fridayKey) to left
    }
    if (protection != null) cards += SunnahCard.Protection(protection) to (protection.closesAt - nowMinutes)
    return cards.sortedBy { it.second }.map { it.first }
  }

  fun pending(
    context: Context,
    nightKey: String?,
    fridayKey: String?,
    protection: ProtectionWindow?,
    now: Calendar = Calendar.getInstance()
  ): List<SunnahCard> {
    if (nightKey == null && fridayKey == null && protection == null) return emptyList()
    val settings = ReelsKhatmahStore.getState(context)
    val tz = now.timeZone ?: TimeZone.getDefault()
    val schedule = runCatching {
      ReelsPrayerTimeCalculator.calculateDailySchedule(
        year = now.get(Calendar.YEAR),
        month1Based = now.get(Calendar.MONTH) + 1,
        dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
        latitude = settings.latitude,
        longitude = settings.longitude,
        timeZoneOffsetHours = tz.getOffset(now.timeInMillis) / 3_600_000.0,
        method = settings.calcMethod,
        madhab = settings.asrMadhab
      )
    }.getOrNull()
    return order(
      nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE),
      todayKey = ReelsKhatmahPlanEngine.formatDateKey(now),
      nightKey = nightKey,
      fajrMinutes = schedule?.fajrMinutes ?: 5 * 60,
      fridayKey = fridayKey,
      maghribMinutes = schedule?.maghribMinutes ?: 18 * 60,
      protection = protection
    )
  }

  private const val MINUTES_PER_DAY = 24 * 60
}
