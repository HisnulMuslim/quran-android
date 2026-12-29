package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class JournalDaySummary(
  val dateKey: String,
  val dayShortLabel: String,
  val activeSeconds: Int,
  val isToday: Boolean
)

data class ReadingJournalSnapshot(
  val todaySeconds: Int = 0,
  val totalActiveSeconds: Int = 0,
  val totalActiveDays: Int = 0,
  val fridayActiveSeconds: Int = 0,
  val dailyGoalMinutes: Int = RecitationMilestoneTracker.DEFAULT_DAILY_GOAL_MINUTES,
  val last7Days: List<JournalDaySummary> = emptyList(),
  val isTodayGoalMet: Boolean = false
) {
  val todayGoalProgress: Float
    get() {
      val goalSeconds = (dailyGoalMinutes.coerceAtLeast(1) * 60).toFloat()
      return (todaySeconds.toFloat() / goalSeconds).coerceIn(0f, 1f)
    }
}

data class RecitationMilestoneSnapshot(
  val milestonePoints: Int = 0,
  val selectedWatermarkMode: AyahCardWatermarkMode = AyahCardWatermarkMode.FULL_BADGE,
  val effectiveWatermarkMode: AyahCardWatermarkMode = AyahCardWatermarkMode.FULL_BADGE,
  val isMinimalUnlocked: Boolean = false,
  val isCleanUnlocked: Boolean = false,
  val isFridayMultiplierActive: Boolean = false,
  val isDebugFridayForced: Boolean = false,
  val closingDuaConfig: ClosingDuaConfig = ClosingDuaConfig(),
  val newlyUnlockedMinimal: Boolean = false,
  val newlyUnlockedClean: Boolean = false
) {
  val nextTargetPoints: Int?
    get() = when {
      !isMinimalUnlocked -> RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS
      !isCleanUnlocked -> RecitationMilestoneTracker.CLEAN_UNLOCK_POINTS
      else -> null
    }

  val progressFractionToNext: Float
    get() = when {
      !isMinimalUnlocked -> {
        (milestonePoints.toFloat() / RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS.toFloat())
          .coerceIn(0f, 1f)
      }
      !isCleanUnlocked -> {
        val span = (RecitationMilestoneTracker.CLEAN_UNLOCK_POINTS -
          RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS).coerceAtLeast(1)
        val num = (milestonePoints - RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS).coerceAtLeast(0)
        (num.toFloat() / span.toFloat()).coerceIn(0f, 1f)
      }
      else -> 1f
    }
}

/**
 * Tracks active Quran recitation/reading engagement locally without ads or payments, applying a
 * 2x multiplier on Fridays (Jumu'ah) and persisting watermark unlock tiers + Closing Du'a choices.
 */
object RecitationMilestoneTracker {
  const val PREFS_NAME = "video_quran_milestones"

  const val MINIMAL_UNLOCK_POINTS = 45 * 60 // 2,700 active seconds (45m standard / 22.5m on Friday)
  const val CLEAN_UNLOCK_POINTS = 3 * 60 * 60 // 10,800 active seconds (3h standard / 1.5h on Friday)
  const val DEFAULT_DAILY_GOAL_MINUTES = 10
  val DAILY_GOAL_OPTIONS_MINUTES = listOf(5, 10, 15, 30)
  const val IDLE_TIMEOUT_MS = 60_000L
  private const val FLUSH_CADENCE_TICKS = 15
  private const val MAX_RETAINED_JOURNAL_DAYS = 366

  private const val KEY_MILESTONE_POINTS = "milestone_points"
  private const val KEY_SELECTED_WATERMARK_MODE = "selected_watermark_mode"
  private const val KEY_MINIMAL_NOTIFIED = "milestone_minimal_notified"
  private const val KEY_CLEAN_NOTIFIED = "milestone_clean_notified"
  private const val KEY_DEBUG_FRIDAY_FORCED = "debug_friday_forced"
  private const val KEY_CLOSING_DUA_MODE = "closing_dua_mode"
  private const val KEY_CLOSING_DUA_PRESET = "closing_dua_preset"
  private const val KEY_CLOSING_DUA_NAME = "closing_dua_name"
  private const val KEY_CLOSING_DUA_GENDER = "closing_dua_gender"
  private const val KEY_CLOSING_DUA_TEMPLATE = "closing_dua_template"
  private const val KEY_JOURNAL_TOTAL_SECONDS = "journal_total_seconds"
  private const val KEY_JOURNAL_FRIDAY_SECONDS = "journal_friday_seconds"
  private const val KEY_JOURNAL_DAILY_LOG = "journal_daily_log"
  private const val KEY_JOURNAL_DAILY_GOAL_MINUTES = "journal_daily_goal_minutes"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val activeAudioSources = ConcurrentHashMap.newKeySet<String>()
  private val lock = Any()
  private val dailyLogSeconds = LinkedHashMap<String, Int>()
  private var journalTotalSeconds: Int = 0
  private var journalFridaySeconds: Int = 0
  private var journalDailyGoalMinutes: Int = DEFAULT_DAILY_GOAL_MINUTES

  @Volatile
  private var initialized = false
  @Volatile
  private var appContext: Context? = null
  @Volatile
  private var isAppForeground = false
  @Volatile
  private var isReadingSurfaceActive = true
  @Volatile
  private var lastInteractionElapsedMs = 0L
  @Volatile
  private var dirtyTicksSinceFlush = 0
  private var tickerJob: Job? = null

  private val _state = MutableStateFlow(RecitationMilestoneSnapshot())
  val state: StateFlow<RecitationMilestoneSnapshot> = _state.asStateFlow()
  private val _journalState = MutableStateFlow(ReadingJournalSnapshot())
  val journalState: StateFlow<ReadingJournalSnapshot> = _journalState.asStateFlow()

  private fun prefs(context: Context): SharedPreferences =
    (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun initialize(context: Context) {
    val appCtx = context.applicationContext ?: context
    if (initialized) return
    synchronized(lock) {
      if (initialized) return
      appContext = appCtx
      val p = prefs(appCtx)
      val points = p.getInt(KEY_MILESTONE_POINTS, 0).coerceAtLeast(0)
      clearLegacyTransientPreferences(p)
      val isDebuggable = (appCtx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
      val debugFriday = isDebuggable && p.getBoolean(KEY_DEBUG_FRIDAY_FORCED, false)
      loadJournalLocked(p)
      _state.value = buildSnapshot(
        points = points,
        selectedMode = AyahCardWatermarkMode.FULL_BADGE,
        debugFriday = debugFriday,
        duaConfig = ClosingDuaConfig(),
        minimalNotified = p.getBoolean(KEY_MINIMAL_NOTIFIED, false),
        cleanNotified = p.getBoolean(KEY_CLEAN_NOTIFIED, false)
      )
      _journalState.value = buildJournalSnapshot(Calendar.getInstance())
      initialized = true
    }
  }

  fun currentSnapshot(context: Context): RecitationMilestoneSnapshot {
    initialize(context)
    return _state.value
  }

  fun setReadingSurfaceActive(context: Context, active: Boolean) {
    initialize(context)
    isReadingSurfaceActive = active
    if (active) {
      lastInteractionElapsedMs = SystemClock.elapsedRealtime()
      if (isAppForeground) {
        ensureTickerRunning()
      }
    } else {
      flushNow()
      stopTickerIfUnneeded()
    }
  }

  fun setAppForeground(context: Context, foreground: Boolean) {
    initialize(context)
    isAppForeground = foreground
    if (foreground) {
      lastInteractionElapsedMs = SystemClock.elapsedRealtime()
      if (isReadingSurfaceActive || activeAudioSources.isNotEmpty()) {
        ensureTickerRunning()
      }
    } else {
      flushNow()
      updateFridayStateOnly()
      stopTickerIfUnneeded()
    }
  }

  fun recordUserInteraction(context: Context) {
    initialize(context)
    lastInteractionElapsedMs = SystemClock.elapsedRealtime()
    if (isAppForeground && (isReadingSurfaceActive || activeAudioSources.isNotEmpty())) {
      ensureTickerRunning()
    }
  }

  fun setAudioPlaying(context: Context, sourceId: String, playing: Boolean) {
    initialize(context)
    if (playing) {
      activeAudioSources.add(sourceId)
      ensureTickerRunning()
    } else {
      activeAudioSources.remove(sourceId)
      flushNow()
      stopTickerIfUnneeded()
    }
  }

  fun selectWatermarkMode(context: Context, mode: AyahCardWatermarkMode): Boolean {
    initialize(context)
    val cur = _state.value
    val allowed = when (mode) {
      AyahCardWatermarkMode.FULL_BADGE -> true
      AyahCardWatermarkMode.MINIMAL_TEXT -> cur.isMinimalUnlocked
      AyahCardWatermarkMode.NONE -> cur.isCleanUnlocked
    }
    if (!allowed) return false
    _state.value = cur.copy(
      selectedWatermarkMode = mode,
      effectiveWatermarkMode = resolveEffectiveWatermarkMode(mode, cur.milestonePoints)
    )
    return true
  }

  /**
   * Resets attribution watermark to Full Badge and Closing Du'a to Off so each Share Studio
   * session starts with clean defaults without remembering prior session toggles.
   */
  fun resetSessionStudioChoices(context: Context) {
    initialize(context)
    val cur = _state.value
    val defaultDua = ClosingDuaConfig()
    if (cur.selectedWatermarkMode == AyahCardWatermarkMode.FULL_BADGE &&
      cur.effectiveWatermarkMode == AyahCardWatermarkMode.FULL_BADGE &&
      cur.closingDuaConfig == defaultDua
    ) {
      return
    }
    _state.value = cur.copy(
      selectedWatermarkMode = AyahCardWatermarkMode.FULL_BADGE,
      effectiveWatermarkMode = AyahCardWatermarkMode.FULL_BADGE,
      closingDuaConfig = defaultDua
    )
  }

  private fun clearLegacyTransientPreferences(p: SharedPreferences) {
    if (p.contains(KEY_SELECTED_WATERMARK_MODE) || p.contains(KEY_CLOSING_DUA_MODE)) {
      p.edit()
        .remove(KEY_SELECTED_WATERMARK_MODE)
        .remove(KEY_CLOSING_DUA_MODE)
        .remove(KEY_CLOSING_DUA_PRESET)
        .remove(KEY_CLOSING_DUA_NAME)
        .remove(KEY_CLOSING_DUA_GENDER)
        .remove(KEY_CLOSING_DUA_TEMPLATE)
        .apply()
    }
  }

  fun updateClosingDuaConfig(context: Context, config: ClosingDuaConfig) {
    initialize(context)
    val normalized = config.copy(deceasedName = ClosingDuaConfig.sanitizeDeceasedName(config.deceasedName))
    _state.value = _state.value.copy(closingDuaConfig = normalized)
  }

  fun consumePendingCelebrations(context: Context) {
    initialize(context)
    val cur = _state.value
    if (!cur.newlyUnlockedMinimal && !cur.newlyUnlockedClean) return
    val p = prefs(context)
    p.edit().apply {
      if (cur.isMinimalUnlocked) putBoolean(KEY_MINIMAL_NOTIFIED, true)
      if (cur.isCleanUnlocked) putBoolean(KEY_CLEAN_NOTIFIED, true)
    }.apply()
    _state.value = cur.copy(newlyUnlockedMinimal = false, newlyUnlockedClean = false)
  }

  fun addDebugBonusPoints(context: Context, bonusPoints: Int) {
    initialize(context)
    applyAddedPoints(bonusPoints, flushImmediately = true)
  }

  fun toggleDebugFridayForced(context: Context) {
    initialize(context)
    val nextForced = !_state.value.isDebugFridayForced
    prefs(context).edit().putBoolean(KEY_DEBUG_FRIDAY_FORCED, nextForced).apply()
    val cur = _state.value
    _state.value = cur.copy(
      isDebugFridayForced = nextForced,
      isFridayMultiplierActive = nextForced || isCalendarFriday()
    )
  }

  fun resetDebugProgress(context: Context) {
    initialize(context)
    val p = prefs(context)
    p.edit()
      .putInt(KEY_MILESTONE_POINTS, 0)
      .putBoolean(KEY_MINIMAL_NOTIFIED, false)
      .putBoolean(KEY_CLEAN_NOTIFIED, false)
      .putBoolean(KEY_DEBUG_FRIDAY_FORCED, false)
      .apply()
    clearLegacyTransientPreferences(p)
    _state.value = buildSnapshot(
      points = 0,
      selectedMode = AyahCardWatermarkMode.FULL_BADGE,
      debugFriday = false,
      duaConfig = ClosingDuaConfig(),
      minimalNotified = false,
      cleanNotified = false
    )
  }

  private fun ensureTickerRunning() {
    if (tickerJob?.isActive == true) return
    tickerJob = scope.launch {
      while (isActive) {
        delay(1_000L)
        val shouldContinue = tickOneSecond()
        if (!shouldContinue) {
          tickerJob = null
          break
        }
      }
    }
  }

  private fun stopTickerIfUnneeded() {
    val nowElapsed = SystemClock.elapsedRealtime()
    if (!shouldKeepTickerRunning(isAppForeground && isReadingSurfaceActive, nowElapsed, lastInteractionElapsedMs, activeAudioSources.size)) {
      tickerJob?.cancel()
      tickerJob = null
    }
  }

  private fun tickOneSecond(): Boolean {
    val nowElapsed = SystemClock.elapsedRealtime()
    val isFriday = _state.value.isDebugFridayForced || isCalendarFriday()
    val foregroundReading = isAppForeground && isReadingSurfaceActive
    val increment = computeIncrementForTick(
      isForeground = foregroundReading,
      nowElapsedMs = nowElapsed,
      lastInteractionElapsedMs = lastInteractionElapsedMs,
      activeAudioSourceCount = activeAudioSources.size,
      isFriday = isFriday
    )
    if (increment > 0) {
      recordJournalSecondsInternal(actualSeconds = 1, now = Calendar.getInstance())
      applyAddedPoints(increment, flushImmediately = false)
    } else {
      updateFridayStateOnly()
      if (dirtyTicksSinceFlush > 0) {
        flushNow()
      }
    }
    return shouldKeepTickerRunning(
      isForeground = foregroundReading,
      nowElapsedMs = nowElapsed,
      lastInteractionElapsedMs = lastInteractionElapsedMs,
      activeAudioSourceCount = activeAudioSources.size
    )
  }

  private fun applyAddedPoints(increment: Int, flushImmediately: Boolean) {
    if (increment <= 0) return
    val ctx = appContext ?: return
    val p = prefs(ctx)
    val prev = _state.value
    val nextPoints = (prev.milestonePoints + increment).coerceAtLeast(0)
    val minimalNotified = p.getBoolean(KEY_MINIMAL_NOTIFIED, false)
    val cleanNotified = p.getBoolean(KEY_CLEAN_NOTIFIED, false)
    val updated = buildSnapshot(
      points = nextPoints,
      selectedMode = prev.selectedWatermarkMode,
      debugFriday = prev.isDebugFridayForced,
      duaConfig = prev.closingDuaConfig,
      minimalNotified = minimalNotified,
      cleanNotified = cleanNotified
    )
    _state.value = updated

    dirtyTicksSinceFlush++
    if (flushImmediately || dirtyTicksSinceFlush >= FLUSH_CADENCE_TICKS ||
      (!prev.isMinimalUnlocked && updated.isMinimalUnlocked) ||
      (!prev.isCleanUnlocked && updated.isCleanUnlocked)
    ) {
      flushNow()
    }
  }

  private fun updateFridayStateOnly() {
    val cur = _state.value
    val active = cur.isDebugFridayForced || isCalendarFriday()
    if (cur.isFridayMultiplierActive != active) {
      _state.value = cur.copy(isFridayMultiplierActive = active)
    }
  }

  fun flushNow() {
    val ctx = appContext ?: return
    val serializedLog: String
    val totalSec: Int
    val fridaySec: Int
    synchronized(lock) {
      serializedLog = serializeDailyLog(dailyLogSeconds)
      totalSec = journalTotalSeconds
      fridaySec = journalFridaySeconds
    }
    prefs(ctx).edit()
      .putInt(KEY_MILESTONE_POINTS, _state.value.milestonePoints)
      .putInt(KEY_JOURNAL_TOTAL_SECONDS, totalSec)
      .putInt(KEY_JOURNAL_FRIDAY_SECONDS, fridaySec)
      .putString(KEY_JOURNAL_DAILY_LOG, serializedLog)
      .apply()
    dirtyTicksSinceFlush = 0
  }

  fun currentJournalSnapshot(
    context: Context,
    now: Calendar = Calendar.getInstance()
  ): ReadingJournalSnapshot {
    initialize(context)
    val snapshot = synchronized(lock) { buildJournalSnapshot(now) }
    _journalState.value = snapshot
    return snapshot
  }

  fun setDailyGoalMinutes(context: Context, minutes: Int) {
    initialize(context)
    val clamped = minutes.coerceIn(1, 180)
    prefs(context).edit().putInt(KEY_JOURNAL_DAILY_GOAL_MINUTES, clamped).apply()
    val snapshot = synchronized(lock) {
      journalDailyGoalMinutes = clamped
      buildJournalSnapshot(Calendar.getInstance())
    }
    _journalState.value = snapshot
  }

  /**
   * Clears the user's private on-device reading journal without modifying milestone points or
   * unlocked watermark tiers.
   */
  fun clearReadingJournal(context: Context) {
    initialize(context)
    synchronized(lock) {
      dailyLogSeconds.clear()
      journalTotalSeconds = 0
      journalFridaySeconds = 0
    }
    prefs(context).edit()
      .remove(KEY_JOURNAL_TOTAL_SECONDS)
      .remove(KEY_JOURNAL_FRIDAY_SECONDS)
      .remove(KEY_JOURNAL_DAILY_LOG)
      .apply()
    _journalState.value = synchronized(lock) { buildJournalSnapshot(Calendar.getInstance()) }
  }

  internal fun recordActiveJournalSecondsForTesting(
    context: Context,
    seconds: Int,
    now: Calendar = Calendar.getInstance()
  ) {
    initialize(context)
    recordJournalSecondsInternal(actualSeconds = seconds, now = now)
    flushNow()
  }

  private fun recordJournalSecondsInternal(actualSeconds: Int, now: Calendar) {
    if (actualSeconds <= 0) return
    val key = formatDateKey(now)
    val snapshot = synchronized(lock) {
      journalTotalSeconds += actualSeconds
      dailyLogSeconds[key] = (dailyLogSeconds[key] ?: 0) + actualSeconds
      if (isCalendarFriday(now)) {
        journalFridaySeconds += actualSeconds
      }
      pruneDailyLogLocked()
      buildJournalSnapshot(now)
    }
    _journalState.value = snapshot
  }

  private fun loadJournalLocked(p: SharedPreferences) {
    dailyLogSeconds.clear()
    parseDailyLogInto(p.getString(KEY_JOURNAL_DAILY_LOG, null), dailyLogSeconds)
    pruneDailyLogLocked()
    val logSum = dailyLogSeconds.values.sum()
    journalTotalSeconds = p.getInt(KEY_JOURNAL_TOTAL_SECONDS, 0).coerceAtLeast(logSum)
    journalFridaySeconds = p.getInt(KEY_JOURNAL_FRIDAY_SECONDS, 0).coerceAtLeast(0)
    journalDailyGoalMinutes = p.getInt(KEY_JOURNAL_DAILY_GOAL_MINUTES, DEFAULT_DAILY_GOAL_MINUTES)
      .coerceIn(1, 180)
  }

  /** Days ("2026-12-06") with at least [minSeconds] in the journal: Video Quran's days with the Qur'an. */
  fun journalDayKeys(minSeconds: Int): Set<String> = synchronized(lock) {
    dailyLogSeconds.filterValues { it >= minSeconds }.keys.toSet()
  }

  private fun pruneDailyLogLocked() {
    if (dailyLogSeconds.size <= MAX_RETAINED_JOURNAL_DAYS) return
    val sortedKeys = dailyLogSeconds.keys.sorted()
    val toRemoveCount = dailyLogSeconds.size - MAX_RETAINED_JOURNAL_DAYS
    for (i in 0 until toRemoveCount) {
      dailyLogSeconds.remove(sortedKeys[i])
    }
  }

  private fun buildJournalSnapshot(now: Calendar): ReadingJournalSnapshot {
    val todayKey = formatDateKey(now)
    val todaySeconds = dailyLogSeconds[todayKey] ?: 0
    val days = ArrayList<JournalDaySummary>(7)
    val cursor = (now.clone() as Calendar)
    cursor.add(Calendar.DAY_OF_YEAR, -6)
    for (offset in 0 until 7) {
      val key = formatDateKey(cursor)
      days.add(
        JournalDaySummary(
          dateKey = key,
          dayShortLabel = formatShortDayLabel(cursor),
          activeSeconds = dailyLogSeconds[key] ?: 0,
          isToday = offset == 6
        )
      )
      cursor.add(Calendar.DAY_OF_YEAR, 1)
    }
    val goalSeconds = journalDailyGoalMinutes.coerceAtLeast(1) * 60
    return ReadingJournalSnapshot(
      todaySeconds = todaySeconds,
      totalActiveSeconds = journalTotalSeconds,
      totalActiveDays = dailyLogSeconds.values.count { it > 0 },
      fridayActiveSeconds = journalFridaySeconds,
      dailyGoalMinutes = journalDailyGoalMinutes,
      last7Days = days,
      isTodayGoalMet = todaySeconds >= goalSeconds
    )
  }

  private fun formatDateKey(cal: Calendar): String {
    return String.format(
      Locale.US,
      "%04d-%02d-%02d",
      cal.get(Calendar.YEAR),
      cal.get(Calendar.MONTH) + 1,
      cal.get(Calendar.DAY_OF_MONTH)
    )
  }

  private fun formatShortDayLabel(cal: Calendar): String {
    return SimpleDateFormat("EEE", Locale.getDefault()).format(cal.time)
  }

  private fun parseDailyLogInto(raw: String?, out: MutableMap<String, Int>) {
    if (raw.isNullOrBlank()) return
    for (token in raw.split(',')) {
      val idx = token.indexOf(':')
      if (idx <= 0 || idx >= token.lastIndex) continue
      val key = token.substring(0, idx).trim()
      val sec = token.substring(idx + 1).trim().toIntOrNull() ?: continue
      if (key.length == 10 && sec > 0) {
        out[key] = sec
      }
    }
  }

  private fun serializeDailyLog(map: Map<String, Int>): String {
    if (map.isEmpty()) return ""
    return map.entries
      .filter { it.value > 0 }
      .sortedBy { it.key }
      .joinToString(",") { "${it.key}:${it.value}" }
  }

  internal fun shouldKeepTickerRunning(
    isForeground: Boolean,
    nowElapsedMs: Long,
    lastInteractionElapsedMs: Long,
    activeAudioSourceCount: Int
  ): Boolean {
    if (activeAudioSourceCount > 0) return true
    return isForeground &&
      lastInteractionElapsedMs > 0L &&
      (nowElapsedMs - lastInteractionElapsedMs) <= IDLE_TIMEOUT_MS
  }

  internal fun computeIncrementForTick(
    isForeground: Boolean,
    nowElapsedMs: Long,
    lastInteractionElapsedMs: Long,
    activeAudioSourceCount: Int,
    isFriday: Boolean
  ): Int {
    if (!shouldKeepTickerRunning(isForeground, nowElapsedMs, lastInteractionElapsedMs, activeAudioSourceCount)) {
      return 0
    }
    return if (isFriday) 2 else 1
  }

  internal fun resolveUnlockedModes(points: Int): Pair<Boolean, Boolean> {
    return (points >= MINIMAL_UNLOCK_POINTS) to (points >= CLEAN_UNLOCK_POINTS)
  }

  internal fun resolveEffectiveWatermarkMode(
    selected: AyahCardWatermarkMode,
    points: Int
  ): AyahCardWatermarkMode {
    val (minimalUnlocked, cleanUnlocked) = resolveUnlockedModes(points)
    return when (selected) {
      AyahCardWatermarkMode.NONE -> when {
        cleanUnlocked -> AyahCardWatermarkMode.NONE
        minimalUnlocked -> AyahCardWatermarkMode.MINIMAL_TEXT
        else -> AyahCardWatermarkMode.FULL_BADGE
      }
      AyahCardWatermarkMode.MINIMAL_TEXT -> if (minimalUnlocked) {
        AyahCardWatermarkMode.MINIMAL_TEXT
      } else {
        AyahCardWatermarkMode.FULL_BADGE
      }
      AyahCardWatermarkMode.FULL_BADGE -> AyahCardWatermarkMode.FULL_BADGE
    }
  }

  fun formatDurationCompact(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val hours = safe / 3600
    val mins = (safe % 3600) / 60
    return when {
      hours > 0 && mins > 0 -> "${hours}h ${mins}m"
      hours > 0 -> "${hours}h"
      mins > 0 -> "${mins}m"
      else -> "${safe}s"
    }
  }

  private fun isCalendarFriday(calendar: Calendar = Calendar.getInstance()): Boolean {
    return calendar.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
  }

  private fun buildSnapshot(
    points: Int,
    selectedMode: AyahCardWatermarkMode,
    debugFriday: Boolean,
    duaConfig: ClosingDuaConfig,
    minimalNotified: Boolean,
    cleanNotified: Boolean
  ): RecitationMilestoneSnapshot {
    val (minimalUnlocked, cleanUnlocked) = resolveUnlockedModes(points)
    return RecitationMilestoneSnapshot(
      milestonePoints = points,
      selectedWatermarkMode = selectedMode,
      effectiveWatermarkMode = resolveEffectiveWatermarkMode(selectedMode, points),
      isMinimalUnlocked = minimalUnlocked,
      isCleanUnlocked = cleanUnlocked,
      isFridayMultiplierActive = debugFriday || isCalendarFriday(),
      isDebugFridayForced = debugFriday,
      closingDuaConfig = duaConfig,
      newlyUnlockedMinimal = minimalUnlocked && !minimalNotified,
      newlyUnlockedClean = cleanUnlocked && !cleanNotified
    )
  }

  internal fun resetForTesting(context: Context) {
    tickerJob?.cancel()
    tickerJob = null
    activeAudioSources.clear()
    isAppForeground = false
    lastInteractionElapsedMs = 0L
    dirtyTicksSinceFlush = 0
    synchronized(lock) {
      initialized = false
      appContext = context.applicationContext ?: context
      dailyLogSeconds.clear()
      journalTotalSeconds = 0
      journalFridaySeconds = 0
      journalDailyGoalMinutes = DEFAULT_DAILY_GOAL_MINUTES
      prefs(context).edit().clear().commit()
      _state.value = RecitationMilestoneSnapshot()
      _journalState.value = ReadingJournalSnapshot()
    }
  }
}
