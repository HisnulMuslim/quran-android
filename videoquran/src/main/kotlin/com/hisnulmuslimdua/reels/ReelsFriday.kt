package com.hisnulmuslimdua.reels

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Jumu'ah card (port of iOS VQFriday): Surah Al-Kahf from Thursday Maghrib until Friday Maghrib,
 * recited along in Video Mode and marked done when the recitation reaches the last ayah. Same
 * pattern as Before Sleep: first on Home while pending, a quiet line once done.
 */
object ReelsFriday {
  const val KAHF = 18
  const val KAHF_AYAHS = 110
  const val PART_COUNT = 5
  const val KAHF_VIRTUE = "“Whoever reads Surah Al-Kahf on Friday, a light will shine for him between the two Fridays.” · Sahih al-Jami’ 6470"
  const val SALAWAT_LINE = "Send abundant salawat upon the Prophet ﷺ on Friday · Abu Dawud 1047"
  const val DUA_HOUR_LINE = "The last hour before Maghrib on Friday is a time when du’a is answered · Abu Dawud 1048"

  /** Notification tap: open Al-Kahf in Video Mode. */
  const val ACTION_FRIDAY_KAHF = "friday_kahf"
  const val RECEIVER_ACTION_KAHF = "com.hisnulmuslimdua.reels.ACTION_FRIDAY_KAHF_REMINDER"
  const val RECEIVER_ACTION_DUA = "com.hisnulmuslimdua.reels.ACTION_FRIDAY_DUA_REMINDER"
  private const val CHANNEL_ID = "reels_friday_reminder"
  private const val KAHF_ALARM_CODE = 4611
  private const val DUA_ALARM_CODE = 4612
  private const val OPEN_REQUEST_CODE = 4613
  private const val KAHF_NOTIFICATION_ID = 4614
  private const val DUA_NOTIFICATION_ID = 4615

  private const val PREFS = "reels_friday"
  private const val KEY_ENABLED = "enabled"
  private const val KEY_REMINDER = "reminder"
  private const val KEY_DUA_REMINDER = "dua_reminder"
  private const val KEY_IN_PARTS = "in_parts"
  private const val KEY_COMPLETED = "completed"
  private const val KEY_HIDDEN = "hidden"
  private const val KEY_PARTS = "parts"

  private val _revision = MutableStateFlow(0)
  val revision: StateFlow<Int> = _revision.asStateFlow()

  private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
  private fun bump() { _revision.value = _revision.value + 1 }

  // region Settings

  /** The Home card is on by default; while on it replaces the FRIDAY REMINDER daily verse. */
  fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)
  fun isReminderEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_REMINDER, false)
  fun isDuaReminderEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_DUA_REMINDER, false)
  fun isInParts(context: Context): Boolean = prefs(context).getBoolean(KEY_IN_PARTS, false)

  fun setReminderEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_REMINDER, enabled).apply()
    ensureScheduled(context)
    bump()
  }

  fun setDuaReminderEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_DUA_REMINDER, enabled).apply()
    ensureScheduled(context)
    bump()
  }

  fun setInParts(context: Context, inParts: Boolean) {
    prefs(context).edit().putBoolean(KEY_IN_PARTS, inParts).apply()
    bump()
  }

  // endregion

  // region Window

  private fun schedule(context: Context, day: Calendar): DailyPrayerSchedule? {
    val settings = ReelsKhatmahStore.getState(context)
    val tz = day.timeZone ?: TimeZone.getDefault()
    return runCatching {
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
  }

  private fun minutes(cal: Calendar) = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

  /** The Friday (date key) whose night or day [now] falls in: Thursday after Maghrib until Friday Maghrib. */
  fun currentFridayKey(context: Context, now: Calendar = Calendar.getInstance()): String? {
    if (!isEnabled(context)) return null
    val maghrib = schedule(context, now)?.maghribMinutes?.takeIf { it > 0 } ?: (18 * 60)
    val today = ReelsKhatmahPlanEngine.formatDateKey(now)
    return when (now.get(Calendar.DAY_OF_WEEK)) {
      Calendar.THURSDAY -> if (minutes(now) >= maghrib) ReelsHijriCalendar.addDaysToDateKey(today, 1) else null
      Calendar.FRIDAY -> if (minutes(now) < maghrib) today else null
      else -> null
    }
  }

  fun visibleFridayKey(context: Context, now: Calendar = Calendar.getInstance()): String? =
    currentFridayKey(context, now)?.takeIf { it != prefs(context).getString(KEY_HIDDEN, null) }

  /** Friday after Asr: the du'a hour line replaces the salawat line. */
  fun isDuaHour(context: Context, now: Calendar = Calendar.getInstance()): Boolean {
    if (now.get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) return false
    val s = schedule(context, now) ?: return false
    return s.asrMinutes > 0 && minutes(now) >= s.asrMinutes && minutes(now) < s.maghribMinutes
  }

  fun isDone(context: Context, key: String): Boolean = prefs(context).getString(KEY_COMPLETED, null) == key

  fun markCompleted(context: Context, key: String?) {
    key ?: return
    prefs(context).edit().putString(KEY_COMPLETED, key).apply()
    ReelsQuranDays.markToday(context)
    ensureScheduled(context)
    bump()
  }

  fun hideThisFriday(context: Context) {
    val key = currentFridayKey(context) ?: return
    prefs(context).edit().putString(KEY_HIDDEN, key).apply()
    ensureScheduled(context)
    bump()
  }

  fun unhide(context: Context) {
    prefs(context).edit().remove(KEY_HIDDEN).apply()
    ensureScheduled(context)
    bump()
  }

  // endregion

  // region Parts

  fun partsDone(context: Context, key: String): Int {
    val pieces = (prefs(context).getString(KEY_PARTS, "") ?: "").split(":")
    if (pieces.size != 2 || pieces[0] != key) return 0
    return (pieces[1].toIntOrNull() ?: 0).coerceAtMost(PART_COUNT)
  }

  fun recordPartDone(context: Context, key: String, index: Int) {
    val done = maxOf(partsDone(context, key), index + 1)
    prefs(context).edit().putString(KEY_PARTS, "$key:$done").apply()
    bump()
  }

  /** Five runs of ayahs with about the same number of letters (equal ayah counts before they load). */
  fun parts(): List<IntRange> {
    val weights = (1..KAHF_AYAHS).map { ReelsHasanat.letters(KAHF, it) ?: 1 }
    val total = weights.sum()
    val result = mutableListOf<IntRange>()
    var start = 1
    var running = 0
    for (ayah in 1..KAHF_AYAHS) {
      running += weights[ayah - 1]
      val target = total * (result.size + 1) / PART_COUNT
      val remainingAyahs = KAHF_AYAHS - ayah
      val remainingParts = PART_COUNT - result.size - 1
      if (result.size < PART_COUNT - 1 && (running >= target || remainingAyahs == remainingParts)) {
        result.add(start..ayah)
        start = ayah + 1
      }
    }
    if (start <= KAHF_AYAHS) result.add(start..KAHF_AYAHS)
    return result
  }

  /** The ayahs the next "Recite" plays: the whole surah, or the next part. */
  fun nextRange(context: Context): IntRange {
    val key = currentFridayKey(context)
    if (!isInParts(context) || key == null || isDone(context, key)) return 1..KAHF_AYAHS
    return parts().getOrElse(partsDone(context, key)) { 1..KAHF_AYAHS }
  }

  /**
   * Video Mode finished [range] of Al-Kahf: a part or the whole surah. Returns the message to show,
   * or null when nothing was completed.
   */
  fun onRangeRecited(context: Context, range: IntRange): String? {
    val key = currentFridayKey(context) ?: return null
    if (range.last != KAHF_AYAHS && !isInParts(context)) return null
    if (isInParts(context) && !isDone(context, key)) {
      val index = parts().indexOfFirst { it.last == range.last }
      if (index < 0) return null
      recordPartDone(context, key, index)
      val done = partsDone(context, key)
      if (done < PART_COUNT) {
        ReelsQuranDays.markToday(context)
        return "Part $done of $PART_COUNT recited · MashaAllah"
      }
    } else if (range.last != KAHF_AYAHS) {
      return null
    }
    markCompleted(context, key)
    ReelsCommunity.recordKahfComplete(context)
    return "Al-Kahf complete this Friday · MashaAllah"
  }

  // endregion

  // region Reminders

  /** Al-Kahf after Fajr's Iqamah, and the du'a hour an hour before Maghrib, on the next Friday. */
  fun ensureScheduled(context: Context, now: Calendar = Calendar.getInstance()) {
    val app = context.applicationContext ?: context
    val alarms = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    cancel(app, alarms)
    if (!isEnabled(app)) return
    val state = ReelsKhatmahStore.getState(app)
    val skipped = setOfNotNull(prefs(app).getString(KEY_COMPLETED, null), prefs(app).getString(KEY_HIDDEN, null))
    if (!isReminderEnabled(app) && !isDuaReminderEnabled(app)) return
    var kahfSet = !isReminderEnabled(app)
    var duaSet = !isDuaReminderEnabled(app)
    for (offset in 0..14) {
      if (kahfSet && duaSet) break
      val day = (now.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, offset)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
      }
      if (day.get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) continue
      val key = ReelsKhatmahPlanEngine.formatDateKey(day)
      val s = schedule(app, day)
      if (!kahfSet && key !in skipped) {
        val fajr = s?.fajrMinutes?.takeIf { it > 0 } ?: (5 * 60)
        val iqamah = state.iqamahOffsets[PrayerSlot.FAJR] ?: PrayerSlot.FAJR.defaultIqamahMinutes
        val at = ReelsKhatmahPlanEngine.computeReminderMinute(fajr, iqamah, state.salahBufferMinutes)
        val fire = (day.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, at / 60); set(Calendar.MINUTE, at % 60) }
        val pending = alarm(app, RECEIVER_ACTION_KAHF, KAHF_ALARM_CODE, PendingIntent.FLAG_UPDATE_CURRENT)
        if (fire.after(now) && pending != null) {
          alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire.timeInMillis, pending)
          kahfSet = true
        }
      }
      if (!duaSet) {
        val at = (s?.maghribMinutes?.takeIf { it > 0 } ?: (18 * 60)) - 60
        val fire = (day.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, at / 60); set(Calendar.MINUTE, at % 60) }
        val pending = alarm(app, RECEIVER_ACTION_DUA, DUA_ALARM_CODE, PendingIntent.FLAG_UPDATE_CURRENT)
        if (fire.after(now) && pending != null) {
          alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire.timeInMillis, pending)
          duaSet = true
        }
      }
      // Each alarm, when it fires, schedules the following Friday.
    }
  }

  /** Called by the alarm receiver: posts the reminder, then schedules the next. */
  fun onAlarm(context: Context, action: String) {
    val app = context.applicationContext ?: context
    if (ReelsDailyNotificationManager.hasNotificationPermission(app)) {
      if (action == RECEIVER_ACTION_KAHF) {
        val key = currentFridayKey(app) ?: ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance())
        if (!isDone(app, key)) post(app, KAHF_NOTIFICATION_ID, "Jumu’ah Mubarak · Surah Al-Kahf", "A light between the two Fridays. Recite along in Video Quran.", open = true)
      } else {
        post(app, DUA_NOTIFICATION_ID, "The hour of du’a", DUA_HOUR_LINE, open = false)
      }
    }
    ensureScheduled(app, Calendar.getInstance().apply { add(Calendar.MINUTE, 1) })
  }

  private fun post(context: Context, id: Int, title: String, body: String, open: Boolean) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Friday · Al-Kahf", NotificationManager.IMPORTANCE_DEFAULT))
    }
    val intent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      if (open) {
        putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, ACTION_FRIDAY_KAHF)
        putExtra(ReelsDailyNotificationManager.EXTRA_SURA, KAHF)
      }
    }
    val content = PendingIntent.getActivity(context, OPEN_REQUEST_CODE + id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setContentIntent(content)
      .setAutoCancel(true)
      .build()
    runCatching { manager.notify(id, notification) }
  }

  private fun alarm(context: Context, action: String, code: Int, flag: Int): PendingIntent? {
    val intent = Intent(context, ReelsDailyNotificationReceiver::class.java).apply { this.action = action }
    return PendingIntent.getBroadcast(context, code, intent, flag or PendingIntent.FLAG_IMMUTABLE)
  }

  private fun cancel(context: Context, alarms: AlarmManager) {
    listOf(RECEIVER_ACTION_KAHF to KAHF_ALARM_CODE, RECEIVER_ACTION_DUA to DUA_ALARM_CODE).forEach { (action, code) ->
      alarm(context, action, code, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
    }
  }

  // endregion
}

/** Home card for Surah Al-Kahf on Friday; a single line once done. */
@Composable
internal fun FridayKahfHomeCard(
  fridayKey: String,
  palette: ReelsUiPalette,
  onRecite: () -> Unit,
  onRead: () -> Unit,
  onToast: (String, (() -> Unit)?) -> Unit
) {
  val context = LocalContext.current
  val revision by ReelsFriday.revision.collectAsState()
  val isDone = remember(revision, fridayKey) { ReelsFriday.isDone(context, fridayKey) }
  val inParts = remember(revision) { ReelsFriday.isInParts(context) }
  val partsDone = remember(revision, fridayKey) { ReelsFriday.partsDone(context, fridayKey) }
  val gold = reelsGoldText(palette)
  var menuOpen by remember { mutableStateOf(false) }
  var pendingHide by remember { mutableStateOf(false) }
  val latestOnToast by rememberUpdatedState(onToast)
  LaunchedEffect(menuOpen, pendingHide) {
    if (pendingHide && !menuOpen) {
      withFrameNanos { }
      pendingHide = false
      ReelsFriday.hideThisFriday(context)
      latestOnToast("Al-Kahf hidden this Friday") { ReelsFriday.unhide(context) }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.background)
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = if (palette.isDark) palette.cardSurface else palette.continueBg,
      border = BorderStroke(0.8.dp, ReelsGold.copy(alpha = 0.35f)),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
    ) {
      if (isDone) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Filled.WbSunny, contentDescription = null, tint = gold, modifier = Modifier.size(16.dp))
          Text("Al-Kahf", color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
          Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = palette.emeraldAccent, modifier = Modifier.size(15.dp))
          Text("Done this Friday", color = palette.textSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
          Text(
            "Play again",
            color = gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onRecite).padding(4.dp)
          )
        }
      } else {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.WbSunny, contentDescription = null, tint = gold, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("JUMU’AH", color = gold, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
            Box {
              IconButton(onClick = { if (!pendingHide) menuOpen = true }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.MoreHoriz, contentDescription = "Al-Kahf options", tint = palette.textSecondary)
              }
              if (menuOpen) {
                DropdownMenu(expanded = true, onDismissRequest = { menuOpen = false }) {
                  DropdownMenuItem(
                    text = { Text(if (inParts) "Recite the Whole Surah at Once" else "Recite in 5 Parts Across the Day") },
                    onClick = { menuOpen = false; ReelsFriday.setInParts(context, !inParts) }
                  )
                  val reminderOn = ReelsFriday.isReminderEnabled(context)
                  DropdownMenuItem(
                    text = { Text(if (reminderOn) "Turn Off Friday Reminder" else "Remind Me Every Friday") },
                    onClick = {
                      menuOpen = false
                      ReelsFriday.setReminderEnabled(context, !reminderOn)
                      onToast(if (!reminderOn) "Friday reminder on · after Fajr" else "Friday reminder off", null)
                    }
                  )
                  val duaOn = ReelsFriday.isDuaReminderEnabled(context)
                  DropdownMenuItem(
                    text = { Text(if (duaOn) "Turn Off Du’a Hour Reminder" else "Remind Me of the Du’a Hour") },
                    onClick = {
                      menuOpen = false
                      ReelsFriday.setDuaReminderEnabled(context, !duaOn)
                      onToast(if (!duaOn) "Du’a hour reminder on · an hour before Maghrib" else "Du’a hour reminder off", null)
                    }
                  )
                  DropdownMenuItem(
                    text = { Text("Hide This Friday") },
                    onClick = {
                      pendingHide = true
                      menuOpen = false
                    }
                  )
                }
              }
            }
          }
          Text("Surah Al-Kahf", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Text(ReelsFriday.KAHF_VIRTUE, color = palette.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
          Text(
            if (ReelsFriday.isDuaHour(context)) ReelsFriday.DUA_HOUR_LINE else ReelsFriday.SALAWAT_LINE,
            color = gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp
          )
          ReelsCommunityLine(palette = palette, kahf = true)
          if (inParts) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
              repeat(ReelsFriday.PART_COUNT) { index ->
                Box(
                  modifier = Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (index < partsDone) ReelsGold else palette.surfaceElevated)
                )
              }
            }
            Text(
              "Part ${partsDone + 1} of ${ReelsFriday.PART_COUNT} · one part after each Salah",
              color = palette.textSecondary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            val part = remember(revision) { ReelsFriday.parts().getOrNull(partsDone) }
            Text(
              if (inParts && part != null) "18:${part.first}–${part.last} · ~5 min" else "110 ayahs · ~25 min",
              color = palette.textSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.weight(1f)
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onRead).padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
              Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Read", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = palette.accentFill,
              modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onRecite)
            ) {
              Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = palette.onAccentFill, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                  if (inParts) "Recite part ${partsDone + 1}" else "Recite along",
                  color = palette.onAccentFill,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }
      }
    }
  }
}
