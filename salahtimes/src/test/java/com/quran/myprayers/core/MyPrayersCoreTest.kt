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

  // --- Regressions ---

  private fun settingsFor(city: String, method: PrayerCalcMethod? = null): PrayerSettings {
    val p = PrayerTimeCalculator.CITY_PRESETS.first { it.id == city }
    return PrayerSettings(
      cityName = p.nameEn, latitude = p.latitude, longitude = p.longitude, timeZoneId = p.timeZoneId,
      isFromDevice = false, autoUpdateLocation = false, calcMethod = method ?: p.defaultMethod,
      asrMadhab = AsrMadhab.SHAFI, hijriOffsetDays = 0, notificationsEnabled = true,
      mutedPrayers = emptySet(), iqamaEnabled = false, iqamaMinutes = emptyMap(), ringtoneUri = null,
      ringtoneTitle = null, vibrateEnabled = true, language = AppLanguage.ENGLISH, themeMode = AppThemeMode.DARK
    )
  }

  private fun schedule(s: PrayerSettings, y: Int, m: Int, d: Int) = PrayerTimeCalculator.calculateForDate(
    y, m, d, s.latitude, s.longitude, TimeZone.getTimeZone(s.timeZoneId), s.calcMethod, s.asrMadhab,
    s.ramadanIshaMinutes, s.hijriOffsetDays
  )

  private fun at(tz: String, y: Int, m: Int, d: Int, h: Int, min: Int): Long =
    Calendar.getInstance(TimeZone.getTimeZone(tz)).apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis

  @Test
  fun ishaAfterMidnightIsNotSqueezedAgainstMaghrib() {
    for (city in listOf("paris", "london", "amsterdam", "berlin", "birmingham", "stockholm")) {
      for (method in listOf(PrayerCalcMethod.MWL, PrayerCalcMethod.ISNA)) {
        val s = settingsFor(city, method)
        val cal = Calendar.getInstance(TimeZone.getTimeZone(s.timeZoneId)).apply { clear(); set(2027, 0, 1, 12, 0) }
        repeat(365) {
          val today = schedule(s, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
          cal.add(Calendar.DAY_OF_YEAR, 1)
          val tomorrow = schedule(s, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
          assertThat(today.ishaMinutes - today.maghribMinutes).isGreaterThan(45)
          assertThat(today.ishaMinutes).isLessThan(tomorrow.fajrMinutes + 1440)
        }
      }
    }
    assertThat(schedule(settingsFor("paris"), 2027, 7, 26).ishaMinutes).isGreaterThan(1440)
  }

  @Test
  fun lateIshaIsNextAfterMidnight() {
    val s = settingsFor("paris")
    val isha = schedule(s, 2027, 7, 20).ishaMinutes - 1440
    assertThat(isha).isGreaterThan(5)
    val event = PrayerNotificationScheduler.computeNextEvent(s, at(s.timeZoneId, 2027, 7, 21, 0, 1), isIqama = false)!!
    assertThat(event.slot).isEqualTo(PrayerSlot.ISHA)
    assertThat(event.triggerAtMillis).isEqualTo(at(s.timeZoneId, 2027, 7, 21, 0, isha))

    val rows = PrayerTimeCalculator.buildRowCountdowns(
      schedule(s, 2027, 7, 21), schedule(s, 2027, 7, 22), 1, schedule(s, 2027, 7, 20)
    )
    assertThat(rows.first { it.isNext }.slot).isEqualTo(PrayerSlot.ISHA)
    assertThat(rows.first { it.isNext }.minutesUntil).isEqualTo(isha - 1)
  }

  @Test
  fun alertsUseClockTimeOnClockChangeDays() {
    val s = settingsFor("newyork")
    for ((m, d) in listOf(3 to 14, 11 to 7)) {
      val dhuhr = schedule(s, 2027, m, d).dhuhrMinutes
      val event = PrayerNotificationScheduler.computeNextEvent(s, at(s.timeZoneId, 2027, m, d, 9, 0), isIqama = false)!!
      assertThat(event.slot).isEqualTo(PrayerSlot.DHUHR)
      assertThat(event.triggerAtMillis).isEqualTo(at(s.timeZoneId, 2027, m, d, dhuhr / 60, dhuhr % 60))
    }
  }

  @Test
  fun ramadanIshaOptionDefaultsTo90AndOnlyAffectsUmmAlQuraInRamadan() {
    fun gap(s: PrayerSettings, m: Int, d: Int) = schedule(s, 2027, m, d).let { it.ishaMinutes - it.maghribMinutes }
    val s = settingsFor("riyadh")
    assertThat(gap(s, 2, 20)).isEqualTo(90) // Ramadan 1448
    val longer = s.copy(ramadanIshaMinutes = 120)
    assertThat(gap(longer, 2, 20)).isEqualTo(120)
    assertThat(gap(longer, 1, 20)).isEqualTo(90)
    assertThat(gap(longer, 3, 20)).isEqualTo(90)
    assertThat(gap(settingsFor("doha").copy(ramadanIshaMinutes = 120), 2, 20)).isEqualTo(90)
  }

  @Test
  fun locationUpdateKeepsHandPickedMethod() {
    val place = DetectedPlace("Mumbai", 19.07, 72.88, "Asia/Kolkata", PrayerCalcMethod.KARACHI)
    val picked = settingsFor("riyadh").copy(calcMethod = PrayerCalcMethod.MWL, calcMethodIsManual = true)
    assertThat(picked.withPlace(place, fromDevice = true).calcMethod).isEqualTo(PrayerCalcMethod.MWL)
    assertThat(picked.withPlace(place, fromDevice = false).calcMethod).isEqualTo(PrayerCalcMethod.KARACHI)
    assertThat(settingsFor("riyadh").withPlace(place, fromDevice = true).calcMethod).isEqualTo(PrayerCalcMethod.KARACHI)
  }

  @Test
  fun firstLaunchCityFollowsThePhoneTimeZone() {
    assertThat(PrayerTimeCalculator.findPresetByTimeZone("Asia/Calcutta").timeZoneId).isEqualTo("Asia/Kolkata")
    assertThat(PrayerTimeCalculator.findPresetByTimeZone("Asia/Riyadh").id).isEqualTo("riyadh")
    assertThat(PrayerTimeCalculator.findPresetByTimeZone("Asia/Baghdad").nameEn).isEqualTo("Baghdad")
    assertThat(PrayerTimeCalculator.findPresetByTimeZone("America/Denver").nameEn).isEqualTo("Denver")
  }

  @Test
  fun searchedCityGetsItsOwnTimeZone() {
    fun zone(country: String, lat: Double, lon: Double, state: String? = null) =
      TimeZoneCities.timeZoneFor(country, state, lat, lon)
    assertThat(zone("GB", 53.48, -2.24)).isEqualTo("Europe/London")
    assertThat(zone("IN", 26.85, 80.95)).isEqualTo("Asia/Kolkata")
    assertThat(zone("US", 32.78, -96.80, "Texas")).isEqualTo("America/Chicago")
    assertThat(zone("US", 31.76, -106.49, "Texas")).isEqualTo("America/Denver")
    assertThat(zone("US", 33.45, -112.07, "Arizona")).isEqualTo("America/Phoenix")
    assertThat(zone("CA", 51.05, -114.07, "Alberta")).isEqualTo("America/Edmonton")
    assertThat(zone("AU", -31.95, 115.86, "Western Australia")).isEqualTo("Australia/Perth")
    assertThat(zone("ID", -8.65, 115.22)).isEqualTo("Asia/Makassar")
    assertThat(zone("ID", -7.26, 112.75)).isEqualTo("Asia/Jakarta")
    assertThat(zone("CN", 43.83, 87.62)).isEqualTo("Asia/Shanghai")
  }
}
