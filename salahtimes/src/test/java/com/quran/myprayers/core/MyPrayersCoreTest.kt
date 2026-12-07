package com.quran.myprayers.core

import com.google.common.truth.Truth.assertThat
import com.quran.myprayers.notifications.PrayerNotificationScheduler
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import org.junit.Test

class MyPrayersCoreTest {

  @Test
  fun riyadhDecemberPrayerTimesAreReasonableAndOrdered() {
    val schedule = PrayerTimeCalculator.calculateDailySchedule(
      year = 2026,
      month1Based = 12,
      dayOfMonth = 7,
      latitude = 24.7136,
      longitude = 46.6753,
      timeZoneOffsetHours = 3.0,
      method = PrayerCalcMethod.UMM_AL_QURA,
      madhab = AsrMadhab.SHAFI
    )

    // Strictly ordered throughout the day
    assertThat(schedule.fajrMinutes).isLessThan(schedule.sunriseMinutes)
    assertThat(schedule.sunriseMinutes).isLessThan(schedule.dhuhrMinutes)
    assertThat(schedule.dhuhrMinutes).isLessThan(schedule.asrMinutes)
    assertThat(schedule.asrMinutes).isLessThan(schedule.maghribMinutes)
    assertThat(schedule.maghribMinutes).isLessThan(schedule.ishaMinutes)

    // Umm Al-Qura Isha is 90 minutes after Maghrib
    assertThat(schedule.ishaMinutes - schedule.maghribMinutes).isEqualTo(90)

    // Sanity check around Riyadh winter times (~5:00 AM Fajr, ~11:45 AM Dhuhr, ~5:05 PM Maghrib)
    assertThat(schedule.fajrMinutes).isIn(290..315)
    assertThat(schedule.dhuhrMinutes).isIn(695..715)
    assertThat(schedule.maghribMinutes).isIn(1015..1035)
  }

  @Test
  fun hanafiAsrIsLaterThanShafiAsr() {
    val shafi = PrayerTimeCalculator.calculateDailySchedule(
      year = 2026, month1Based = 6, dayOfMonth = 15,
      latitude = 24.7136, longitude = 46.6753, timeZoneOffsetHours = 3.0,
      method = PrayerCalcMethod.UMM_AL_QURA, madhab = AsrMadhab.SHAFI
    )
    val hanafi = PrayerTimeCalculator.calculateDailySchedule(
      year = 2026, month1Based = 6, dayOfMonth = 15,
      latitude = 24.7136, longitude = 46.6753, timeZoneOffsetHours = 3.0,
      method = PrayerCalcMethod.UMM_AL_QURA, madhab = AsrMadhab.HANAFI
    )
    assertThat(hanafi.asrMinutes).isGreaterThan(shafi.asrMinutes + 30)
  }

  @Test
  fun buildRowCountdownsMarksNextUpcomingPrayer() {
    val schedule = DailyPrayerSchedule(
      fajrMinutes = 300,
      sunriseMinutes = 380,
      dhuhrMinutes = 705,
      asrMinutes = 885,
      maghribMinutes = 1025,
      ishaMinutes = 1115
    )
    val rows = PrayerTimeCalculator.buildRowCountdowns(schedule, schedule, nowMinutesOfDay = 85) // 01:25 AM
    assertThat(rows.first { it.isNext }.slot).isEqualTo(PrayerSlot.FAJR)
    assertThat(rows.first { it.slot == PrayerSlot.FAJR }.minutesUntil).isEqualTo(215)
  }

  @Test
  fun qiblaBearingFromRiyadhIsWestSouthwestAround244Degrees() {
    val bearing = QiblaCalculator.bearingDegrees(24.7136, 46.6753)
    assertThat(abs(bearing - 244.0)).isLessThan(2.5)
  }

  @Test
  fun qiblaBearingFromNewYorkIsNortheastAround58Degrees() {
    val bearing = QiblaCalculator.bearingDegrees(40.7128, -74.0060)
    assertThat(abs(bearing - 58.5)).isLessThan(2.0)
  }

  @Test
  fun hijriConversionAndOffsetWork() {
    val base = HijriCalendar.gregorianToHijri(2026, 12, 7, offsetDays = 0)
    val shifted = HijriCalendar.gregorianToHijri(2026, 12, 7, offsetDays = 1)
    assertThat(base.year).isEqualTo(1448)
    assertThat(base.month1Based).isIn(1..12)
    assertThat(base.day).isIn(1..30)
    assertThat(shifted).isNotEqualTo(base)
  }

  @Test
  fun notificationSchedulerFindsNextPrayerAndIqamaEvents() {
    val settings = PrayerSettings(
      cityName = "Riyadh",
      latitude = 24.7136,
      longitude = 46.6753,
      timeZoneId = "Asia/Riyadh",
      isFromDevice = false,
      autoUpdateLocation = false,
      calcMethod = PrayerCalcMethod.UMM_AL_QURA,
      asrMadhab = AsrMadhab.SHAFI,
      hijriOffsetDays = 0,
      notificationsEnabled = true,
      mutedPrayers = emptySet(),
      iqamaEnabled = true,
      iqamaMinutes = PrayerSlot.obligatorySlots.associateWith { it.defaultIqamaMinutes },
      ringtoneUri = null,
      ringtoneTitle = null,
      vibrateEnabled = true,
      language = AppLanguage.ENGLISH,
      themeMode = AppThemeMode.DARK
    )

    val tz = TimeZone.getTimeZone("Asia/Riyadh")
    val cal = Calendar.getInstance(tz).apply {
      set(2026, Calendar.DECEMBER, 7, 1, 25, 0)
      set(Calendar.MILLISECOND, 0)
    }

    val nextPrayer = PrayerNotificationScheduler.computeNextEvent(settings, cal.timeInMillis, isIqama = false)
    val nextIqama = PrayerNotificationScheduler.computeNextEvent(settings, cal.timeInMillis, isIqama = true)

    assertThat(nextPrayer).isNotNull()
    assertThat(nextPrayer!!.slot).isEqualTo(PrayerSlot.FAJR)
    assertThat(nextIqama).isNotNull()
    assertThat(nextIqama!!.slot).isEqualTo(PrayerSlot.FAJR)
    assertThat(nextIqama.triggerAtMillis - nextPrayer.triggerAtMillis)
      .isEqualTo(PrayerSlot.FAJR.defaultIqamaMinutes * 60_000L)

    // Muting Fajr skips straight to Dhuhr
    val mutedFajr = settings.copy(mutedPrayers = setOf(PrayerSlot.FAJR))
    val nextAfterMute = PrayerNotificationScheduler.computeNextEvent(mutedFajr, cal.timeInMillis, isIqama = false)
    assertThat(nextAfterMute).isNotNull()
    assertThat(nextAfterMute!!.slot).isEqualTo(PrayerSlot.DHUHR)
  }
}
