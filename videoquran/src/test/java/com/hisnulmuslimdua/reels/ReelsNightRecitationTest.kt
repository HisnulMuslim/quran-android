package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsNightRecitationTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("reels_night_recitation_prefs", Context.MODE_PRIVATE)
      .edit().clear().commit()
  }

  private fun nightKey(now: Int, isha: Int = 20 * 60, fajr: Int = 5 * 60, buffer: Int = 60) =
    ReelsNightRecitation.resolveNightKey(
      nowMinutes = now,
      todayIshaMinutes = isha,
      todayFajrMinutes = fajr,
      bufferMinutes = buffer,
      todayKey = "today",
      yesterdayKey = "yesterday"
    )

  @Test
  fun nightWindow_opensAfterIshaPlusBuffer() {
    assertThat(nightKey(now = 20 * 60 + 59)).isNull()
    assertThat(nightKey(now = 21 * 60)).isEqualTo("today")
    assertThat(nightKey(now = 23 * 60 + 59)).isEqualTo("today")
  }

  @Test
  fun nightWindow_afterMidnightBelongsToPreviousEvening_untilFajr() {
    assertThat(nightKey(now = 0)).isEqualTo("yesterday")
    assertThat(nightKey(now = 4 * 60 + 59)).isEqualTo("yesterday")
    assertThat(nightKey(now = 5 * 60)).isNull()
    assertThat(nightKey(now = 13 * 60)).isNull()
  }

  @Test
  fun nightWindow_lateIshaPastMidnightStillOpensBeforeMidnight() {
    // High-latitude summer: Isha 23:30 + 90 min would wrap; window opens at 23:59 instead.
    assertThat(nightKey(now = 23 * 60 + 58, isha = 23 * 60 + 30, buffer = 90)).isNull()
    assertThat(nightKey(now = 23 * 60 + 59, isha = 23 * 60 + 30, buffer = 90)).isEqualTo("today")
  }

  @Test
  fun playlist_keepsFixedOrder_andRepeatsQulsThreeTimes() {
    val steps = ReelsNightRecitation.buildPlaylist(NightRecitationItem.entries)
    val refs = steps.map { "${it.segment.sura}:${it.segment.startAyah}-${it.segment.endAyah}" }
    assertThat(refs).containsExactly(
      "32:1-30", "67:1-30", "2:255-255", "2:285-286",
      "112:1-4", "113:1-5", "114:1-6",
      "112:1-4", "113:1-5", "114:1-6",
      "112:1-4", "113:1-5", "114:1-6"
    ).inOrder()
    val pausedIndexes = steps.indices.filter { steps[it].pauseBeforeMs > 0L }
    assertThat(pausedIndexes).containsExactly(7, 10)
  }

  @Test
  fun stepTitle_showsPosition_andQulsRound() {
    val steps = ReelsNightRecitation.buildPlaylist(NightRecitationItem.entries)
    assertThat(ReelsNightRecitation.stepTitle(context, steps, 2)).isEqualTo("Before Sleep · 3 of 5 · Ayat al-Kursi")
    assertThat(ReelsNightRecitation.stepTitle(context, steps, 8)).isEqualTo("Before Sleep · 5 of 5 · The three Quls · Round 2 of 3")
    assertThat(ReelsNightRecitation.stepTitle(context, steps, -1)).isNull()

    val two = ReelsNightRecitation.buildPlaylist(listOf(NightRecitationItem.AYAT_AL_KURSI, NightRecitationItem.THREE_QULS))
    assertThat(ReelsNightRecitation.stepTitle(context, two, 0)).isEqualTo("Before Sleep · 1 of 2 · Ayat al-Kursi")
    assertThat(two.last().pass).isEqualTo(2)
  }

  @Test
  fun playlist_ignoresSelectionOrder() {
    val steps = ReelsNightRecitation.buildPlaylist(
      listOf(NightRecitationItem.BAQARAH_END, NightRecitationItem.AYAT_AL_KURSI)
    )
    assertThat(steps.map { it.segment.startAyah }).containsExactly(255, 285).inOrder()
  }

  @Test
  fun selection_defaultsToAll_andPersistsSubset() {
    assertThat(ReelsNightRecitation.getSelectedItems(context))
      .containsExactlyElementsIn(NightRecitationItem.entries)

    ReelsNightRecitation.setSelectedItems(
      context,
      setOf(NightRecitationItem.THREE_QULS, NightRecitationItem.AYAT_AL_KURSI)
    )
    assertThat(ReelsNightRecitation.getSelectedItems(context))
      .containsExactly(NightRecitationItem.AYAT_AL_KURSI, NightRecitationItem.THREE_QULS).inOrder()

    // An empty selection is never stored.
    ReelsNightRecitation.setSelectedItems(context, emptySet())
    assertThat(ReelsNightRecitation.getSelectedItems(context)).hasSize(2)
  }

  @Test
  fun selection_unknownKeysFallBackToAll() {
    assertThat(ReelsNightRecitation.parseSelection("bogus,"))
      .containsExactlyElementsIn(NightRecitationItem.entries)
  }

  @Test
  fun completion_isTrackedPerNight() {
    ReelsNightRecitation.markCompleted(context, "2026-12-04")
    assertThat(ReelsNightRecitation.isCompleted(context, "2026-12-04")).isTrue()
    assertThat(ReelsNightRecitation.isCompleted(context, "2026-12-05")).isFalse()
  }

  @Test
  fun disabled_hidesCardEntirely() {
    ReelsNightRecitation.setEnabled(context, false)
    assertThat(ReelsNightRecitation.currentNightKey(context)).isNull()
  }

  private fun windowKey(now: Int, opensAt: Int, fajr: Int = 5 * 60) =
    ReelsNightRecitation.resolveNightKeyForWindow(now, opensAt, fajr, "today", "yesterday")

  @Test
  fun setTime_eveningOpensAtThatTime_untilFajr() {
    assertThat(windowKey(now = 22 * 60 + 29, opensAt = 22 * 60 + 30)).isNull()
    assertThat(windowKey(now = 22 * 60 + 30, opensAt = 22 * 60 + 30)).isEqualTo("today")
    assertThat(windowKey(now = 3 * 60, opensAt = 22 * 60 + 30)).isEqualTo("yesterday")
    assertThat(windowKey(now = 5 * 60, opensAt = 22 * 60 + 30)).isNull()
  }

  @Test
  fun setTime_afterMidnight_belongsToPreviousEvening() {
    // 00:30 opens after midnight: nothing in the evening, then yesterday's night until Fajr.
    assertThat(windowKey(now = 23 * 60, opensAt = 30)).isNull()
    assertThat(windowKey(now = 29, opensAt = 30)).isNull()
    assertThat(windowKey(now = 30, opensAt = 30)).isEqualTo("yesterday")
    assertThat(windowKey(now = 4 * 60 + 59, opensAt = 30)).isEqualTo("yesterday")
    assertThat(windowKey(now = 5 * 60, opensAt = 30)).isNull()
  }

  @Test
  fun schedule_defaultsToAfterIsha_andPersistsSetTime() {
    assertThat(ReelsNightRecitation.getScheduleMode(context)).isEqualTo(NightScheduleMode.AFTER_ISHA)
    assertThat(ReelsNightRecitation.getFixedMinutes(context)).isEqualTo(ReelsNightRecitation.DEFAULT_FIXED_MINUTES)
    assertThat(ReelsNightRecitation.isReminderEnabled(context)).isFalse()

    ReelsNightRecitation.setScheduleMode(context, NightScheduleMode.FIXED_TIME)
    ReelsNightRecitation.setFixedMinutes(context, 22 * 60 + 30)
    assertThat(ReelsNightRecitation.getScheduleMode(context)).isEqualTo(NightScheduleMode.FIXED_TIME)
    assertThat(ReelsNightRecitation.getFixedMinutes(context)).isEqualTo(22 * 60 + 30)
  }

  @Test
  fun hideForTonight_hidesOnlyTheCurrentNight() {
    // A set time of 00:00 keeps the window open from midnight to Fajr; use 12:00 so "now" is inside
    // it whatever the test clock says (12:00 → Fajr covers the afternoon and evening).
    ReelsNightRecitation.setScheduleMode(context, NightScheduleMode.FIXED_TIME)
    val now = java.util.Calendar.getInstance().apply {
      set(java.util.Calendar.HOUR_OF_DAY, 21)
      set(java.util.Calendar.MINUTE, 0)
    }
    ReelsNightRecitation.setFixedMinutes(context, 12 * 60)
    val key = ReelsNightRecitation.currentNightKey(context, now)
    assertThat(key).isNotNull()
    assertThat(ReelsNightRecitation.visibleNightKey(context, now)).isEqualTo(key)

    ReelsNightRecitation.hideForTonight(context)
    // hideForTonight uses the real clock; hide the same night explicitly when they differ.
    if (ReelsNightRecitation.visibleNightKey(context, now) != null) {
      assertThat(ReelsNightRecitation.currentNightKey(context)).isNotEqualTo(key)
    } else {
      assertThat(ReelsNightRecitation.visibleNightKey(context, now)).isNull()
      ReelsNightRecitation.unhide(context)
      assertThat(ReelsNightRecitation.visibleNightKey(context, now)).isEqualTo(key)
    }
  }

  @Test
  fun reminder_skipsNightsAlreadyRecited() {
    ReelsNightRecitation.setScheduleMode(context, NightScheduleMode.FIXED_TIME)
    ReelsNightRecitation.setFixedMinutes(context, 22 * 60)
    val now = java.util.Calendar.getInstance().apply {
      set(java.util.Calendar.HOUR_OF_DAY, 18)
      set(java.util.Calendar.MINUTE, 0)
    }
    val tonight = ReelsKhatmahPlanEngine.formatDateKey(now)
    assertThat(ReelsNightReminder.nextTrigger(context, now)?.first).isEqualTo(tonight)

    ReelsNightRecitation.markCompleted(context, tonight)
    val next = ReelsNightReminder.nextTrigger(context, now)
    assertThat(next?.first).isNotEqualTo(tonight)
    assertThat(next!!.second).isGreaterThan(now.timeInMillis)
  }
}
