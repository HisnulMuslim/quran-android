package com.hisnulmuslimdua.reels

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsKhatmahPlanTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    ReelsKhatmahReminderManager.cancelReminders(context)
    ReelsKhatmahStore.clearForTests(context)
  }

  @After
  fun tearDown() {
    ReelsKhatmahReminderManager.cancelReminders(context)
    ReelsKhatmahStore.clearForTests(context)
  }

  @Test
  fun prayerCalculator_riyadhDec1_andBengaluruMadhabAndLondonSolstice() {
    // 1. Riyadh Dec 1 (Umm al-Qura)
    val riyadh = ReelsPrayerTimeCalculator.calculateDailySchedule(
      year = 2026,
      month1Based = 12,
      dayOfMonth = 1,
      latitude = 24.7136,
      longitude = 46.6753,
      timeZoneOffsetHours = 3.0,
      method = PrayerCalcMethod.UMM_AL_QURA,
      madhab = AsrMadhab.SHAFI
    )
    assertThat(riyadh.fajrMinutes).isIn(285..320)      // ~4:45 - 5:20 AM
    assertThat(riyadh.dhuhrMinutes).isIn(695..720)     // ~11:35 - 12:00 PM
    assertThat(riyadh.asrMinutes).isGreaterThan(riyadh.dhuhrMinutes + 120)
    assertThat(riyadh.maghribMinutes).isIn(990..1040)  // ~4:30 - 5:20 PM
    assertThat(riyadh.ishaMinutes).isEqualTo((riyadh.maghribMinutes + 90) % 1440)

    // 2. Bengaluru (Karachi): Hanafi Asr must be significantly later than Shafi'i Asr
    val blrShafi = ReelsPrayerTimeCalculator.calculateDailySchedule(
      year = 2026,
      month1Based = 6,
      dayOfMonth = 15,
      latitude = 12.9716,
      longitude = 77.5946,
      timeZoneOffsetHours = 5.5,
      method = PrayerCalcMethod.KARACHI,
      madhab = AsrMadhab.SHAFI
    )
    val blrHanafi = ReelsPrayerTimeCalculator.calculateDailySchedule(
      year = 2026,
      month1Based = 6,
      dayOfMonth = 15,
      latitude = 12.9716,
      longitude = 77.5946,
      timeZoneOffsetHours = 5.5,
      method = PrayerCalcMethod.KARACHI,
      madhab = AsrMadhab.HANAFI
    )
    assertThat(blrHanafi.asrMinutes - blrShafi.asrMinutes).isAtLeast(35)

    // 3. London summer solstice: high-latitude fallback returns finite ordered times
    val londonSolstice = ReelsPrayerTimeCalculator.calculateDailySchedule(
      year = 2026,
      month1Based = 6,
      dayOfMonth = 21,
      latitude = 51.5074,
      longitude = -0.1278,
      timeZoneOffsetHours = 1.0,
      method = PrayerCalcMethod.MWL,
      madhab = AsrMadhab.SHAFI
    )
    assertThat(londonSolstice.fajrMinutes).isLessThan(londonSolstice.sunriseMinutes)
    assertThat(londonSolstice.sunriseMinutes).isLessThan(londonSolstice.dhuhrMinutes)
    assertThat(londonSolstice.dhuhrMinutes).isLessThan(londonSolstice.asrMinutes)
    assertThat(londonSolstice.asrMinutes).isLessThan(londonSolstice.maghribMinutes)
    assertThat(londonSolstice.maghribMinutes).isLessThan(londonSolstice.ishaMinutes)

    // 4. New York ISNA winter
    val nyc = ReelsPrayerTimeCalculator.calculateDailySchedule(
      year = 2026,
      month1Based = 12,
      dayOfMonth = 1,
      latitude = 40.7128,
      longitude = -74.0060,
      timeZoneOffsetHours = -5.0,
      method = PrayerCalcMethod.ISNA,
      madhab = AsrMadhab.SHAFI
    )
    assertThat(nyc.fajrMinutes).isLessThan(nyc.dhuhrMinutes)
    assertThat(nyc.maghribMinutes).isLessThan(nyc.ishaMinutes)
  }

  @Test
  fun khatmahEngine_slices604PagesAcrossPacesAndFoldsTailCleanly() {
    val schedule = ReelsPrayerTimeCalculator.calculateDailySchedule(
      2026, 12, 1, 24.7136, 46.6753, 3.0, PrayerCalcMethod.UMM_AL_QURA, AsrMadhab.SHAFI
    )

    // Monthly 30-day: 4 pages per Salah (5 blocks = 20 pages)
    val startState = ReelsKhatmahPlanEngine.startPlan(
      previous = KhatmahPlanState(),
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      todayDateKey = "2026-12-01"
    )
    val day1 = ReelsKhatmahPlanEngine.buildBlocksForDay(
      rawState = startState,
      todayDateKey = "2026-12-01",
      prayerSchedule = schedule,
      tomorrowPrayerSchedule = schedule,
      nowMinutes = 10 * 60,
      surahNameForPage = { "Page $it" }
    )
    assertThat(day1.blocks).hasSize(5)
    assertThat(day1.blocks[0].startPage to day1.blocks[0].endPage).isEqualTo(1 to 4)
    assertThat(day1.blocks[4].startPage to day1.blocks[4].endPage).isEqualTo(17 to 20)

    // Steady 60-day: 2 pages per Salah
    val steady = ReelsKhatmahPlanEngine.updatePace(startState, KhatmahPace.STEADY_60, "2026-12-01")
    val daySteady = ReelsKhatmahPlanEngine.buildBlocksForDay(
      steady, "2026-12-01", schedule, schedule, 10 * 60, { "P$it" }
    )
    assertThat(daySteady.blocks).hasSize(5)
    assertThat(daySteady.blocks[0].pageCount).isEqualTo(2)
    assertThat(daySteady.blocks[4].endPage).isEqualTo(10)

    // Single daily block: 20 pages/day
    val singleDaily = ReelsKhatmahPlanEngine.updateScheduleStyle(
      startState,
      KhatmahScheduleStyle.SINGLE_DAILY,
      "2026-12-01"
    )
    val singleSnap = ReelsKhatmahPlanEngine.buildBlocksForDay(
      singleDaily, "2026-12-01", schedule, schedule, 10 * 60, { "P$it" }
    )
    assertThat(singleSnap.blocks).hasSize(1)
    assertThat(singleSnap.blocks[0].startPage to singleSnap.blocks[0].endPage).isEqualTo(1 to 20)

    // Day 30 tail-folding: starting at 581 leaves 24 pages; final 4 pages fold into Isha (600 -> 604)
    val day30State = ReelsKhatmahPlanEngine.jumpCurrentPage(startState, 581, "2026-12-30")
    val day30Snap = ReelsKhatmahPlanEngine.buildBlocksForDay(
      day30State, "2026-12-30", schedule, schedule, 10 * 60, { "P$it" }
    )
    assertThat(day30Snap.blocks).hasSize(5)
    assertThat(day30Snap.blocks[4].endPage).isEqualTo(604)
  }

  @Test
  fun postSalahReminderMath_andOptionBReadyNowState() {
    val schedule = DailyPrayerSchedule(
      fajrMinutes = 300,   // 5:00 AM
      sunriseMinutes = 375,
      dhuhrMinutes = 708,  // 11:48 AM
      asrMinutes = 890,    // 2:50 PM
      maghribMinutes = 1025, // 5:05 PM
      ishaMinutes = 1115   // 6:35 PM
    )
    val state = ReelsKhatmahPlanEngine.startPlan(
      previous = KhatmahPlanState(
        prayerTimesEnabled = true,
        salahBufferMinutes = 10,
        iqamahOffsets = mapOf(
          PrayerSlot.FAJR to 20,    // rem 5:30 AM (330)
          PrayerSlot.DHUHR to 20,   // rem 12:18 PM (738)
          PrayerSlot.ASR to 20,     // rem 3:20 PM (920)
          PrayerSlot.MAGHRIB to 10, // rem 5:25 PM (1045)
          PrayerSlot.ISHA to 20     // rem 7:05 PM (1145)
        )
      ),
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      todayDateKey = "2026-12-01"
    )
    // Mark Fajr done (through page 4) so next pending is Dhuhr (Pages 5-8)
    val (afterFajr, _) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(state, 4, "2026-12-01")

    // Before 12:18 PM -> Dhuhr is upcoming, NOT ready now
    val beforeDhuhr = ReelsKhatmahPlanEngine.buildBlocksForDay(
      afterFajr, "2026-12-01", schedule, schedule, nowMinutes = 730, { "Al-Baqarah" }
    )
    assertThat(beforeDhuhr.nextPendingBlock?.prayerSlot).isEqualTo(PrayerSlot.DHUHR)
    assertThat(beforeDhuhr.nextPendingBlock?.reminderMinutes).isEqualTo(738)
    assertThat(beforeDhuhr.isNextBlockReadyNow).isFalse()

    // At 12:20 PM -> Ready now = true
    val afterDhuhrReadTime = ReelsKhatmahPlanEngine.buildBlocksForDay(
      afterFajr, "2026-12-01", schedule, schedule, nowMinutes = 740, { "Al-Baqarah" }
    )
    assertThat(afterDhuhrReadTime.isNextBlockReadyNow).isTrue()
  }

  @Test
  fun zeroGuiltDateRollover_midDayPaceSwitch_and604WrapAround() {
    val schedule = ReelsPrayerTimeCalculator.calculateDailySchedule(
      2026, 12, 1, 24.7136, 46.6753, 3.0, PrayerCalcMethod.UMM_AL_QURA, AsrMadhab.SHAFI
    )
    val day1Start = ReelsKhatmahPlanEngine.startPlan(
      KhatmahPlanState(), KhatmahPace.MONTHLY_30, KhatmahScheduleStyle.FIVE_SALAH, 1, "2026-12-01"
    )
    // User only completes 2 blocks (up to page 8 -> currentPage becomes 9)
    val (afterBlock2, _) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(day1Start, 8, "2026-12-01")
    assertThat(afterBlock2.currentPage).isEqualTo(9)

    // Mid-day pace switch preserves currentPage == 9
    val switchedPace = ReelsKhatmahPlanEngine.updatePace(afterBlock2, KhatmahPace.STEADY_60, "2026-12-01")
    assertThat(switchedPace.currentPage).isEqualTo(9)
    assertThat(switchedPace.dayStartPage).isEqualTo(9)

    // Next day rollover starts Fajr cleanly from page 9 without overdue penalty
    val day2Snap = ReelsKhatmahPlanEngine.buildBlocksForDay(
      switchedPace, "2026-12-02", schedule, schedule, nowMinutes = 360, { "Al-Baqarah" }
    )
    assertThat(day2Snap.blocks.first().startPage).isEqualTo(9)
    assertThat(day2Snap.isAllTodayDone).isFalse()

    // Completing page 604 increments completedKhatmahCount and wraps cleanly to page 1
    val nearEnd = ReelsKhatmahPlanEngine.jumpCurrentPage(switchedPace, 600, "2026-12-30")
    val (finished, completedFull) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(nearEnd, 604, "2026-12-30")
    assertThat(completedFull).isTrue()
    assertThat(finished.completedKhatmahCount).isEqualTo(1)
    assertThat(finished.justCompletedKhatmah).isTrue()
    assertThat(finished.currentPage).isEqualTo(1)
  }

  @Test
  fun reopenBlock_unticksBlockAndLaterOnes_keepsEarlierDone() {
    val start = ReelsKhatmahPlanEngine.startPlan(
      KhatmahPlanState(), KhatmahPace.MONTHLY_30, KhatmahScheduleStyle.FIVE_SALAH, 1, "2026-12-01"
    )
    // Ticking Asr (pages 9-12) also completes Fajr and Dhuhr.
    val (afterAsr, _) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(start, 12, "2026-12-01", 1_000L)
    assertThat(afterAsr.currentPage).isEqualTo(13)
    assertThat(afterAsr.completedBlockTimestamps.keys).containsExactly(0, 1, 2)

    // Un-ticking Dhuhr (pages 5-8) reopens Dhuhr and Asr; Fajr stays done.
    val reopened = ReelsKhatmahPlanEngine.reopenBlock(afterAsr, startPage = 5, slotIndex = 1, todayDateKey = "2026-12-01")
    assertThat(reopened.currentPage).isEqualTo(5)
    assertThat(reopened.dayCompletedAll).isFalse()
    assertThat(reopened.completedBlockTimestamps.keys).containsExactly(0)
    val blocks = ReelsKhatmahPlanEngine.buildBlocksForDay(reopened, "2026-12-01", null, null, 600, { "Al-Baqarah" }).blocks
    assertThat(blocks.map { it.isCompleted }).containsExactly(true, false, false, false, false).inOrder()

    // Un-ticking after the whole day was done reopens from that block on.
    val (allDone, _) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(start, 20, "2026-12-01")
    assertThat(allDone.dayCompletedAll).isTrue()
    val isha = ReelsKhatmahPlanEngine.reopenBlock(allDone, startPage = 17, slotIndex = 4, todayDateKey = "2026-12-01")
    assertThat(isha.dayCompletedAll).isFalse()
    assertThat(isha.currentPage).isEqualTo(17)

    // A paused plan is left alone.
    val paused = afterAsr.copy(isPaused = true)
    assertThat(ReelsKhatmahPlanEngine.reopenBlock(paused, 5, 1, "2026-12-01")).isEqualTo(paused)
  }

  @Test
  fun restoreState_undoesTickIncludingKhatmahCount() {
    val start = ReelsKhatmahStore.startPlan(context, KhatmahPace.MONTHLY_30, KhatmahScheduleStyle.FIVE_SALAH, 601)
    val before = ReelsKhatmahStore.getState(context)
    val block = KhatmahBlock(4, PrayerSlot.ISHA, 601, 604, false, null, null, "An-Nas")
    val (_, completedAll) = ReelsKhatmahStore.markBlockDone(context, block)
    assertThat(completedAll).isTrue()
    assertThat(ReelsKhatmahStore.getState(context).completedKhatmahCount).isEqualTo(before.completedKhatmahCount + 1)

    ReelsKhatmahStore.restoreState(context, before)
    val restored = ReelsKhatmahStore.getState(context)
    assertThat(restored.completedKhatmahCount).isEqualTo(before.completedKhatmahCount)
    assertThat(restored.justCompletedKhatmah).isFalse()
    assertThat(restored.currentPage).isEqualTo(601)
    assertThat(start.currentPage).isEqualTo(601)
  }

  @Test
  fun reminderScheduling_schedulesNextPendingAndAutoSkipsCompletedBlock() {
    val app = ApplicationProvider.getApplicationContext<ReelsApplication>()
    val shadowApp = Shadows.shadowOf(app)
    shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Riyadh")).apply {
      set(2026, Calendar.DECEMBER, 1, 10, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    ReelsKhatmahStore.startPlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      now = cal
    )
    ReelsKhatmahStore.updatePrayerSettings(
      context = context,
      prayerTimesEnabled = true,
      cityName = "Riyadh",
      latitude = 24.7136,
      longitude = 46.6753,
      calcMethod = PrayerCalcMethod.UMM_AL_QURA,
      asrMadhab = AsrMadhab.SHAFI
    )
    ReelsKhatmahStore.setRemindersEnabled(context, true)
    val trigger = ReelsKhatmahReminderManager.scheduleNextReminder(context, cal)
    assertThat(trigger).isNotNull()

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val nextAlarm = Shadows.shadowOf(alarmManager).nextScheduledAlarm
    assertThat(nextAlarm).isNotNull()

    // Mark the scheduled block completed BEFORE the alarm fires -> silent auto-skip!
    val snapshot = ReelsKhatmahStore.buildSnapshot(context, { "Surah" }, cal)
    val targetBlock = snapshot.blocks.first { it.slotIndex == trigger!!.slotIndex }
    ReelsKhatmahStore.markBlockDone(context, targetBlock, cal)

    val firedNotification = ReelsKhatmahReminderManager.executeScheduledReminder(
      context = context,
      expectedSlotIndex = targetBlock.slotIndex,
      now = cal
    )
    assertThat(firedNotification).isFalse()

    val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    assertThat(Shadows.shadowOf(notifManager).allNotifications).isEmpty()
  }

  @Test
  fun smartResume_tracksExtraPages_blocksFalseJumps_andCarriesBonusToTomorrow() {
    val schedule = DailyPrayerSchedule(290, 380, 738, 930, 1080, 1170)
    var plan = ReelsKhatmahPlanEngine.startPlan(
      previous = KhatmahPlanState(),
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      todayDateKey = "2026-12-02"
    )

    // Sequentially read Pages 1..5, stopping at Page 6 (1 extra page beyond Fajr 1..4)
    for (p in 1..5) {
      val (next, doneAll) = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(
        previous = plan,
        previousPage = p,
        newPage = p + 1,
        todayDateKey = "2026-12-02"
      )
      assertThat(doneAll).isFalse()
      plan = next
    }
    assertThat(plan.currentPage).isEqualTo(6)

    val snapAfterPage5 = ReelsKhatmahPlanEngine.buildBlocksForDay(
      rawState = plan,
      todayDateKey = "2026-12-02",
      prayerSchedule = schedule,
      tomorrowPrayerSchedule = schedule,
      nowMinutes = 420,
      surahNameForPage = { "Al-Baqarah" }
    )
    assertThat(snapAfterPage5.blocks[0].isCompleted).isTrue() // Fajr 1..4
    val dhuhr = snapAfterPage5.nextPendingBlock!!
    assertThat(dhuhr.prayerSlot).isEqualTo(PrayerSlot.DHUHR)
    assertThat(dhuhr.startPage).isEqualTo(5)
    assertThat(dhuhr.resumePage).isEqualTo(6)
    assertThat(dhuhr.endPage).isEqualTo(8)
    assertThat(dhuhr.remainingPageCount).isEqualTo(3)

    // Sequentially continue 6 -> 7 -> 8 -> 9: Dhuhr completes and Asr resumes at 9
    for (p in 6..8) {
      plan = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(
        previous = plan,
        previousPage = p,
        newPage = p + 1,
        todayDateKey = "2026-12-02"
      ).first
    }
    assertThat(plan.currentPage).isEqualTo(9)
    val snapAfterPage8 = ReelsKhatmahPlanEngine.buildBlocksForDay(
      rawState = plan,
      todayDateKey = "2026-12-02",
      prayerSchedule = schedule,
      tomorrowPrayerSchedule = schedule,
      nowMinutes = 780,
      surahNameForPage = { "Al-Baqarah" }
    )
    assertThat(snapAfterPage8.blocks[1].isCompleted).isTrue()
    assertThat(snapAfterPage8.nextPendingBlock!!.prayerSlot).isEqualTo(PrayerSlot.ASR)
    assertThat(snapAfterPage8.nextPendingBlock!!.resumePage).isEqualTo(9)

    // Jumping out-of-order to Surah Al-Kahf (page 293 -> 294) must NOT falsely advance the Khatmah
    val afterFridayKahf = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(
      previous = plan,
      previousPage = 293,
      newPage = 294,
      todayDateKey = "2026-12-02"
    ).first
    assertThat(afterFridayKahf.currentPage).isEqualTo(9)

    // Reading sequentially past today's Isha end (page 20 -> stop on page 23) carries bonus to tomorrow
    for (p in 9..22) {
      plan = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(
        previous = plan,
        previousPage = p,
        newPage = p + 1,
        todayDateKey = "2026-12-02"
      ).first
    }
    assertThat(plan.currentPage).isEqualTo(23)
    val snapEndDay1 = ReelsKhatmahPlanEngine.buildBlocksForDay(
      rawState = plan,
      todayDateKey = "2026-12-02",
      prayerSchedule = schedule,
      tomorrowPrayerSchedule = schedule,
      nowMinutes = 1200,
      surahNameForPage = { "Al-Baqarah" }
    )
    assertThat(snapEndDay1.isAllTodayDone).isTrue()

    val snapDay2 = ReelsKhatmahPlanEngine.buildBlocksForDay(
      rawState = plan,
      todayDateKey = "2026-12-03",
      prayerSchedule = schedule,
      tomorrowPrayerSchedule = schedule,
      nowMinutes = 360,
      surahNameForPage = { "Al-Baqarah" }
    )
    assertThat(snapDay2.blocks.first().startPage).isEqualTo(23)
    assertThat(snapDay2.blocks.first().resumePage).isEqualTo(23)
  }

  @Test
  fun completedBlockTimestamps_andStartNextDayEarly() {
    val tz = TimeZone.getTimeZone("Asia/Riyadh")
    val morningCal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 2, 6, 15, 0) }
    val afternoonCal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 2, 15, 4, 0) }

    ReelsKhatmahStore.startPlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      now = morningCal,
      name = "Morning Plan"
    )
    val initialSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, morningCal)
    // Mark Fajr done in the morning, then remaining blocks done at 3:04 PM
    ReelsKhatmahStore.markBlockDone(context, initialSnap.blocks[0], morningCal)
    val snapAfterFajr = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, afternoonCal)
    assertThat(snapAfterFajr.blocks[0].completedAtMillis).isEqualTo(morningCal.timeInMillis)
    assertThat(snapAfterFajr.blocks[1].completedAtMillis).isNull()

    ReelsKhatmahStore.markBlockDone(context, snapAfterFajr.blocks[4], afternoonCal)
    val allDoneSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, afternoonCal)
    assertThat(allDoneSnap.isAllTodayDone).isTrue()
    assertThat(allDoneSnap.blocks[0].completedAtMillis).isEqualTo(morningCal.timeInMillis)
    assertThat(allDoneSnap.blocks[4].completedAtMillis).isEqualTo(afternoonCal.timeInMillis)

    // Reader advances past today's quota: startNextDayEarly loads Pages 21-40 immediately on same day
    ReelsKhatmahStore.startNextDayEarly(context, afternoonCal)
    val earlySnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, afternoonCal)
    assertThat(earlySnap.isAllTodayDone).isFalse()
    assertThat(earlySnap.blocks.first().startPage to earlySnap.blocks.last().endPage).isEqualTo(21 to 40)
    assertThat(earlySnap.blocks.all { !it.isCompleted && it.completedAtMillis == null }).isTrue()
  }

  @Test
  fun pauseAndResume_preservesExactBlocksAndReminderPreferenceWithoutSpawningFreshCards() {
    val app = ApplicationProvider.getApplicationContext<ReelsApplication>()
    Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val tz = TimeZone.getTimeZone("Asia/Riyadh")
    val dayCal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 2, 13, 0, 0) }
    val nextDayCal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 3, 9, 0, 0) }

    ReelsKhatmahStore.createAndActivatePlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      name = "Steady Khatmah",
      now = dayCal
    )
    ReelsKhatmahStore.updatePrayerSettings(
      context = context,
      prayerTimesEnabled = true,
      cityName = "Riyadh",
      latitude = 24.7136,
      longitude = 46.6753,
      calcMethod = PrayerCalcMethod.UMM_AL_QURA,
      asrMadhab = AsrMadhab.SHAFI
    )
    ReelsKhatmahStore.setRemindersEnabled(context, true)
    assertThat(ReelsKhatmahReminderManager.scheduleNextReminder(context, dayCal)).isNotNull()
    val snapBeforePause = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, dayCal)
    // Complete Fajr and Dhuhr (Pages 1-8)
    ReelsKhatmahStore.markBlockDone(context, snapBeforePause.blocks[1], dayCal)

    val paused = ReelsKhatmahStore.pausePlan(context)
    assertThat(paused.isActive).isFalse()
    assertThat(paused.isPaused).isTrue()
    assertThat(paused.postSalahRemindersEnabled).isTrue()
    assertThat(ReelsKhatmahReminderManager.scheduleNextReminder(context, dayCal)).isNull()

    // Even if snapshot is inspected on the same day or later while paused, dayStartPage stays frozen
    val frozenSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, nextDayCal)
    assertThat(frozenSnap.state.dayStartPage).isEqualTo(1)
    assertThat(frozenSnap.blocks[0].isCompleted).isTrue()
    assertThat(frozenSnap.blocks[1].isCompleted).isTrue()
    assertThat(frozenSnap.blocks[2].isCompleted).isFalse()

    // Resuming on the same day restores the exact same blocks without resetting completed blocks
    val resumed = ReelsKhatmahStore.resumePlan(context, dayCal)
    assertThat(resumed.isActive).isTrue()
    assertThat(resumed.isPaused).isFalse()
    assertThat(resumed.postSalahRemindersEnabled).isTrue()
    val resumedSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, dayCal)
    assertThat(resumedSnap.blocks[0].isCompleted).isTrue()
    assertThat(resumedSnap.blocks[0].completedAtMillis).isEqualTo(dayCal.timeInMillis)
    assertThat(resumedSnap.blocks[2].isCompleted).isFalse()
    assertThat(ReelsKhatmahReminderManager.scheduleNextReminder(context, dayCal)).isNotNull()
  }

  @Test
  fun multiPlanManagement_keepsSinglePinnedActivePlan_andMigratesLegacySinglePlan() {
    val tz = TimeZone.getTimeZone("Asia/Riyadh")
    val now = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 2, 10, 0, 0) }

    // Legacy prefs migration
    context.getSharedPreferences("reels_khatmah_prefs", Context.MODE_PRIVATE).edit()
      .putBoolean("khatmah_active", true)
      .putString("khatmah_pace", KhatmahPace.STEADY_60.key)
      .putInt("khatmah_current_page", 45)
      .putInt("khatmah_day_start_page", 41)
      .putString("khatmah_active_date", "2026-12-02")
      .commit()

    val migrated = ReelsKhatmahStore.reloadFromPrefs(context)
    assertThat(migrated.isActive).isTrue()
    assertThat(migrated.isPaused).isFalse()
    assertThat(migrated.currentPage).isEqualTo(45)
    val initialPlans = ReelsKhatmahStore.getSavedPlans(context)
    assertThat(initialPlans).hasSize(1)

    // Creating a second plan freezes the first plan instead of erasing its progress
    val second = ReelsKhatmahStore.createAndActivatePlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.SINGLE_DAILY,
      startPage = 100,
      name = "Ramadan Fast",
      now = now
    )
    val allPlansAfterCreate = ReelsKhatmahStore.getSavedPlans(context)
    assertThat(allPlansAfterCreate).hasSize(2)
    assertThat(allPlansAfterCreate.count { !it.isPaused }).isEqualTo(1)
    assertThat(second.planName).isEqualTo("Ramadan Fast")
    assertThat(second.currentPage).isEqualTo(100)
    assertThat(allPlansAfterCreate.first().isPaused).isTrue()
    assertThat(allPlansAfterCreate.first().currentPage).isEqualTo(45)

    // Switch active pin back to legacy plan
    val firstId = allPlansAfterCreate.first().id
    val switched = ReelsKhatmahStore.switchActivePlan(context, firstId, now)
    assertThat(switched.planId).isEqualTo(firstId)
    assertThat(switched.currentPage).isEqualTo(45)
    assertThat(ReelsKhatmahStore.getSavedPlans(context).count { !it.isPaused }).isEqualTo(1)

    // Delete inactive second plan explicitly
    val afterDelete = ReelsKhatmahStore.deletePlan(context, second.planId, now)
    assertThat(afterDelete.planId).isEqualTo(firstId)
    assertThat(ReelsKhatmahStore.getSavedPlans(context)).hasSize(1)

    // Rename active plan and confirm persistence across reloadFromPrefs
    val renamed = ReelsKhatmahStore.updatePlanName(context, "Ramadan Night Plan")
    assertThat(renamed.planName).isEqualTo("Ramadan Night Plan")
    val reloaded = ReelsKhatmahStore.reloadFromPrefs(context)
    assertThat(reloaded.planName).isEqualTo("Ramadan Night Plan")
    assertThat(ReelsKhatmahStore.getSavedPlans(context).first().name).isEqualTo("Ramadan Night Plan")
  }

  @Test
  fun missedEarlierPrayers_maghribReminderCuesNextUnreadBlockWithoutSkippingPages() {
    val app = ApplicationProvider.getApplicationContext<ReelsApplication>()
    Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val tz = TimeZone.getTimeZone("Asia/Riyadh")
    val maghribCal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 2, 17, 25, 0) }

    ReelsKhatmahStore.startPlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      now = maghribCal
    )
    ReelsKhatmahStore.updatePrayerSettings(
      context = context,
      prayerTimesEnabled = true,
      cityName = "Riyadh",
      latitude = 24.7136,
      longitude = 46.6753,
      calcMethod = PrayerCalcMethod.UMM_AL_QURA,
      asrMadhab = AsrMadhab.SHAFI
    )
    ReelsKhatmahStore.setRemindersEnabled(context, true)

    // Fajr, Dhuhr, Asr were missed (currentPage is still 1). Now Maghrib (slotIndex = 3) fires.
    val fired = ReelsKhatmahReminderManager.executeScheduledReminder(
      context = context,
      expectedSlotIndex = PrayerSlot.MAGHRIB.ordinal,
      now = maghribCal
    )
    assertThat(fired).isTrue()

    val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val notifications = Shadows.shadowOf(notifManager).allNotifications
    assertThat(notifications).hasSize(1)
    val title = notifications.first().extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString()
    assertThat(title).isEqualTo("After Maghrib · Pages 1–4")
  }

  @Test
  fun hijriCalendar_tentativeFinishDate_andTargetDateNewDayReplanWithSoftCap() {
    val tz = TimeZone.getTimeZone("Asia/Riyadh")
    val day1Cal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 3, 10, 0, 0) }
    val ramadanEndKey = ReelsHijriCalendar.nextEndOfRamadanDateKey(day1Cal)
    val parsedRamadan = ReelsHijriCalendar.parseDateKey(ramadanEndKey)!!
    val hijriRamadan = ReelsHijriCalendar.gregorianToHijri(
      parsedRamadan.first,
      parsedRamadan.second,
      parsedRamadan.third
    )
    assertThat(hijriRamadan.month1Based).isEqualTo(9)
    assertThat(hijriRamadan.day).isEqualTo(29)
    val finishLabel = ReelsHijriCalendar.formatTentativeFinishLabel(ramadanEndKey)
    assertThat(finishLabel).contains("29 Ramadan")

    // Fixed 30-day plan exposes tentative finish label (~Hijri + Gregorian)
    val fixedState = ReelsKhatmahStore.createAndActivatePlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      name = "Fixed 30",
      now = day1Cal
    )
    assertThat(fixedState.isActive).isTrue()
    val fixedSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, day1Cal)
    assertThat(fixedSnap.estimatedDaysRemaining).isEqualTo(31)
    assertThat(fixedSnap.tentativeFinishLabel).startsWith("~")

    // Target Date plan over 25 days (2026-12-03 .. 2026-12-27): ceil(604 / 25) = 25 pages/day -> 5 per Salah
    val target25DaysKey = ReelsHijriCalendar.addDaysToDateKey("2026-12-03", 24)
    ReelsKhatmahStore.createAndActivatePlan(
      context = context,
      pace = KhatmahPace.TARGET_DATE,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      name = "Ramadan Goal",
      now = day1Cal,
      targetEndDateKey = target25DaysKey
    )
    val day1Snap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, day1Cal)
    assertThat(day1Snap.effectivePagesPerDay).isEqualTo(25)
    assertThat(day1Snap.requiredTargetDailyPages).isNull()
    assertThat(day1Snap.blocks).hasSize(5)
    assertThat(day1Snap.blocks.sumOf { it.pageCount }).isEqualTo(25)

    // Mid-day at Isha (missed earlier prayers): blocks must NOT shift mid-day
    val eveningCal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 3, 21, 0, 0) }
    val eveningSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, eveningCal)
    assertThat(eveningSnap.blocks.first().startPage to eveningSnap.blocks.last().endPage).isEqualTo(1 to 25)

    // Missing all of day 1 -> on 2026-12-13 (15 days left, 604 remaining = 41 pages/day, uncapped with intense-pace notice)
    val lateCal = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 13, 8, 0, 0) }
    val intenseSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, lateCal)
    assertThat(intenseSnap.effectivePagesPerDay).isEqualTo(41)
    assertThat(intenseSnap.requiredTargetDailyPages).isEqualTo(41)
    assertThat(intenseSnap.blocks.sumOf { it.pageCount }).isEqualTo(41)

    // Extending target date by +7 days lowers daily load (604 / 22 = 28 pages/day <= 30 threshold)
    ReelsKhatmahStore.extendTargetEndDate(context, 7, lateCal)
    val extendedSnap = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, lateCal)
    assertThat(extendedSnap.effectivePagesPerDay).isEqualTo(28)
    assertThat(extendedSnap.requiredTargetDailyPages).isNull()
    assertThat(extendedSnap.blocks.sumOf { it.pageCount }).isEqualTo(28)

    // Umm al-Qura round-trip & month length sanity check (1448 AH)
    val ummKey = ReelsHijriCalendar.hijriToGregorianDateKey(1448, 9, 29)
    val parsedUmm = ReelsHijriCalendar.parseDateKey(ummKey)!!
    val roundTripHijri = ReelsHijriCalendar.gregorianToHijri(parsedUmm.first, parsedUmm.second, parsedUmm.third)
    assertThat(roundTripHijri.year).isEqualTo(1448)
    assertThat(roundTripHijri.month1Based).isEqualTo(9)
    assertThat(roundTripHijri.day).isEqualTo(29)
    assertThat(ReelsHijriCalendar.hijriMonthLength(1448, 9)).isIn(listOf(29, 30))
  }

  @Test
  fun gentleSalahs_defaultPicksAndSwapRules() {
    assertThat(KhatmahPace.TWO_PAGES_DAILY.resolveSalahs(emptyList()))
      .containsExactly(PrayerSlot.FAJR, PrayerSlot.MAGHRIB).inOrder()
    assertThat(KhatmahPace.ONE_PAGE_DAILY.resolveSalahs(emptyList())).containsExactly(PrayerSlot.FAJR)
    // Latest picks win, shown in prayer order.
    assertThat(KhatmahPace.TWO_PAGES_DAILY.resolveSalahs(listOf(PrayerSlot.ISHA, PrayerSlot.FAJR, PrayerSlot.ASR)))
      .containsExactly(PrayerSlot.FAJR, PrayerSlot.ASR).inOrder()
    assertThat(KhatmahPace.ONE_PAGE_DAILY.resolveSalahs(listOf(PrayerSlot.FAJR, PrayerSlot.ISHA)))
      .containsExactly(PrayerSlot.ISHA)
    assertThat(KhatmahPace.MONTHLY_30.resolveSalahs(listOf(PrayerSlot.ISHA))).hasSize(5)
  }

  @Test
  fun gentlePlan_blocksFollowChosenSalahs_andSurviveReload() {
    ReelsKhatmahStore.createAndActivatePlan(
      context, KhatmahPace.TWO_PAGES_DAILY, KhatmahScheduleStyle.FIVE_SALAH, startPage = 1,
      salahs = listOf(PrayerSlot.FAJR, PrayerSlot.ISHA)
    )
    var snapshot = ReelsKhatmahStore.buildSnapshot(context, { "Surah" }, Calendar.getInstance())
    assertThat(snapshot.blocks.map { it.prayerSlot }).containsExactly(PrayerSlot.FAJR, PrayerSlot.ISHA).inOrder()

    ReelsKhatmahStore.updateSalahs(context, listOf(PrayerSlot.DHUHR, PrayerSlot.MAGHRIB))
    ReelsKhatmahStore.reloadFromPrefs(context)
    snapshot = ReelsKhatmahStore.buildSnapshot(context, { "Surah" }, Calendar.getInstance())
    assertThat(snapshot.blocks.map { it.prayerSlot }).containsExactly(PrayerSlot.DHUHR, PrayerSlot.MAGHRIB).inOrder()
  }

  @Test
  fun gentlePlanSavedBefore_keepsFajrAndDhuhr() {
    val legacy = KhatmahPlanState(pace = KhatmahPace.TWO_PAGES_DAILY, salahs = null)
    assertThat(legacy.readingSalahs).containsExactly(PrayerSlot.FAJR, PrayerSlot.DHUHR).inOrder()
  }

  @Test
  fun stepUp_countsFullDays_reopenRemoves_pendingAppliesNextDay() {
    var state = ReelsKhatmahPlanEngine.startPlan(
      previous = KhatmahPlanState(),
      pace = KhatmahPace.ONE_PAGE_DAILY,
      scheduleStyle = KhatmahScheduleStyle.SINGLE_DAILY,
      startPage = 1,
      todayDateKey = "2026-12-01"
    )
    // Seven days of the whole portion, not in a row.
    val days = listOf("2026-12-01", "2026-12-02", "2026-12-04", "2026-12-05", "2026-12-07", "2026-12-08", "2026-12-10")
    for (day in days) {
      state = ReelsKhatmahPlanEngine.markPagesCompletedThrough(state, state.currentPage, day).first
    }
    assertThat(state.paceFullDays).containsExactlyElementsIn(days)

    // Un-ticking today's block takes today back out.
    val reopened = ReelsKhatmahPlanEngine.reopenBlock(state, startPage = 7, slotIndex = 0, todayDateKey = "2026-12-10")
    assertThat(reopened.paceFullDays).doesNotContain("2026-12-10")

    // Accepted step up: nothing changes today, the new pace starts the next day with a fresh count.
    val scheduled = state.copy(pendingPace = KhatmahPace.TWO_PAGES_DAILY)
    val tomorrow = ReelsKhatmahPlanEngine.normalizeForDate(scheduled, "2026-12-11")
    assertThat(tomorrow.pace).isEqualTo(KhatmahPace.TWO_PAGES_DAILY)
    assertThat(tomorrow.pendingPace).isNull()
    assertThat(tomorrow.paceFullDays).isEmpty()

    // Changing the pace by hand resets the count and drops a scheduled step.
    val manual = ReelsKhatmahPlanEngine.updatePace(scheduled, KhatmahPace.YEAR_ROUND_120, "2026-12-10")
    assertThat(manual.paceFullDays).isEmpty()
    assertThat(manual.pendingPace).isNull()
  }

  @Test
  fun stepUp_persistsThroughSavedPlans() {
    ReelsKhatmahStore.createAndActivatePlan(context, KhatmahPace.ONE_PAGE_DAILY, KhatmahScheduleStyle.SINGLE_DAILY, startPage = 1)
    ReelsKhatmahStore.scheduleStepUp(context, KhatmahPace.TWO_PAGES_DAILY)
    ReelsKhatmahStore.snoozeStepUp(context)
    val reloaded = ReelsKhatmahStore.reloadFromPrefs(context)
    assertThat(reloaded.pendingPace).isEqualTo(KhatmahPace.TWO_PAGES_DAILY)
    assertThat(reloaded.stepUpSnoozedUntil).isNotEmpty()
  }

  @Test
  fun surveyTimeNote_explainsSpareTime() {
    assertThat(ReelsPlanSurvey.timeNote(planMinutes = 20, chosen = 30)).contains("30+ min, with ~10 min to spare")
    assertThat(ReelsPlanSurvey.timeNote(planMinutes = 9, chosen = 10)).isNull()
    assertThat(ReelsPlanSurvey.timeNote(planMinutes = 15, chosen = 10)).isEqualTo("About 5 min more than the 10 min you planned.")
  }

  @Test
  fun earlierBlocksPrompt_resolvesOnlyWhenEarlierBlocksAreUnread_andRespectsResumePage() {
    val cal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 14, 0, 0) }
    ReelsKhatmahStore.startPlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      now = cal
    )
    // Mark Fajr done (pages 1-4) and read partially through page 5 so Dhuhr resumes at page 6.
    ReelsKhatmahStore.recordReaderPagePassed(context, completedPage = 5, now = cal)
    val snapshot = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, cal)
    val fajr = snapshot.blocks[0]
    val dhuhr = snapshot.blocks[1]
    val asr = snapshot.blocks[2]
    val maghrib = snapshot.blocks[3]

    assertThat(fajr.isCompleted).isTrue()
    assertThat(dhuhr.isCompleted).isFalse()
    assertThat(dhuhr.resumePage).isEqualTo(6)

    // Completed block (Fajr) and active unread block (Dhuhr) open directly without a sheet.
    assertThat(KhatmahEarlierBlocksPrompt.resolve(fajr, snapshot.blocks)).isNull()
    assertThat(KhatmahEarlierBlocksPrompt.resolve(dhuhr, snapshot.blocks)).isNull()

    // Tapping Asr while Dhuhr is unread prompts for Dhuhr (pages 6-8).
    val asrPrompt = KhatmahEarlierBlocksPrompt.resolve(asr, snapshot.blocks)
    assertThat(asrPrompt).isNotNull()
    assertThat(asrPrompt!!.earlierBlocks).containsExactly(dhuhr)
    assertThat(asrPrompt.unreadStartPage).isEqualTo(6)
    assertThat(asrPrompt.unreadEndPage).isEqualTo(8)

    // Tapping Maghrib while Dhuhr & Asr are unread spans pages 6-12 across both blocks.
    val maghribPrompt = KhatmahEarlierBlocksPrompt.resolve(maghrib, snapshot.blocks)
    assertThat(maghribPrompt).isNotNull()
    assertThat(maghribPrompt!!.earlierBlocks).containsExactly(dhuhr, asr).inOrder()
    assertThat(maghribPrompt.unreadStartPage).isEqualTo(6)
    assertThat(maghribPrompt.unreadEndPage).isEqualTo(12)
  }

  @Test
  fun earlierBlocksPrompt_option2_marksEarlierBlocksDoneAndKeepsTargetUnread() {
    val cal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 15, 0, 0) }
    ReelsKhatmahStore.startPlan(
      context = context,
      pace = KhatmahPace.MONTHLY_30,
      scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH,
      startPage = 1,
      now = cal
    )
    ReelsKhatmahStore.recordReaderPagePassed(context, completedPage = 4, now = cal) // Fajr done
    val before = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, cal)
    val asr = before.blocks[2]
    val prompt = KhatmahEarlierBlocksPrompt.resolve(asr, before.blocks)!!

    // Option 2 ("I already read Pages 5-8") marks Dhuhr done, leaving Asr (9-12) as nextPendingBlock.
    ReelsKhatmahStore.markBlockDone(context, prompt.lastUnreadBlock, cal)
    val after = ReelsKhatmahStore.buildSnapshot(context, { "Al-Baqarah" }, cal)
    assertThat(after.blocks[1].isCompleted).isTrue()
    assertThat(after.blocks[2].isCompleted).isFalse()
    assertThat(after.state.currentPage).isEqualTo(9)
    assertThat(after.nextPendingBlock?.prayerSlot).isEqualTo(PrayerSlot.ASR)
  }

  @Test
  fun khatmahSwipeCompletionMessage_showsRolloverNextBlock_todayComplete_andKhatmahComplete() {
    val todayKey = "2026-12-01"
    val start = ReelsKhatmahPlanEngine.startPlan(
      KhatmahPlanState(), KhatmahPace.MONTHLY_30, KhatmahScheduleStyle.FIVE_SALAH, 1, todayKey
    )
    val (afterFajr, _) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(start, 4, todayKey, 1000L)

    // Mid-block swipe (page 5 -> 6): no block finished yet -> null.
    val (afterPage5, _) = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(afterFajr, 5, 6, todayKey, 2000L)
    assertThat(khatmahSwipeCompletionMessage(context, afterFajr, afterPage5, false, todayKey)).isNull()

    // Swiping past Dhuhr's last page (8 -> 9) encourages continuing into Asr (Pages 9-12).
    val (afterPage7, _) = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(afterPage5, 6, 8, todayKey, 3000L)
    val (afterDhuhr, _) = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(afterPage7, 8, 9, todayKey, 4000L)
    val rolloverMsg = khatmahSwipeCompletionMessage(context, afterPage7, afterDhuhr, false, todayKey)
    assertThat(rolloverMsg).isEqualTo("✓ Dhuhr done · Keep going for Asr (Pages 9–12)")

    // Finishing the final block of the day (Isha: 20 -> 21) celebrates today's plan complete.
    val (afterMaghrib, _) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(afterDhuhr, 16, todayKey, 5000L)
    val (afterPage19, _) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(afterMaghrib, 19, todayKey, 6000L)
    val (afterIsha, completedAll) = ReelsKhatmahPlanEngine.advanceSequentialPageTransition(afterPage19, 20, 21, todayKey, 7000L)
    assertThat(completedAll).isFalse()
    val todayDoneMsg = khatmahSwipeCompletionMessage(context, afterPage19, afterIsha, false, todayKey)
    assertThat(todayDoneMsg).isEqualTo("✓ Isha done · Today's plan complete")

    // Completing page 604 shows Khatmah completed.
    val nearEnd = ReelsKhatmahPlanEngine.jumpCurrentPage(start, 600, "2026-12-30")
    val (finished, completedKhatmah) = ReelsKhatmahPlanEngine.markPagesCompletedThrough(nearEnd, 604, "2026-12-30", 8000L)
    assertThat(completedKhatmah).isTrue()
    assertThat(khatmahSwipeCompletionMessage(context, nearEnd, finished, true, "2026-12-30"))
      .isEqualTo("Khatmah completed")
  }
}
