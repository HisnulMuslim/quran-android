package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsMotivationTest {

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun gentlePaces_putTheirPagesOnTheFirstSalahs() {
    val two = ReelsKhatmahPlanEngine.computeDayPageRanges(
      dayStartPage = 10, pace = KhatmahPace.TWO_PAGES_DAILY, scheduleStyle = KhatmahScheduleStyle.FIVE_SALAH
    )
    assertThat(two).containsExactly(10 to 10, 11 to 11).inOrder()
    val one = ReelsKhatmahPlanEngine.computeDayPageRanges(
      dayStartPage = 1, pace = KhatmahPace.ONE_PAGE_DAILY, scheduleStyle = KhatmahScheduleStyle.SINGLE_DAILY
    )
    assertThat(one).containsExactly(1 to 1)
    assertThat(KhatmahPace.fromKey("daily_2")).isEqualTo(KhatmahPace.TWO_PAGES_DAILY)
    assertThat(ReelsKhatmahPlanEngine.defaultPlanName(KhatmahPace.ONE_PAGE_DAILY)).isEqualTo("Gentle Khatmah")
  }

  @Test
  fun dailyBlock_followsTheAnchorSalahIqamah() {
    val schedule = DailyPrayerSchedule(
      fajrMinutes = 300, sunriseMinutes = 360, dhuhrMinutes = 720, asrMinutes = 930, maghribMinutes = 1050, ishaMinutes = 1140
    )
    val fixed = KhatmahPlanState(dailyReminderHour = 20, dailyReminderMinute = 30)
    assertThat(ReelsKhatmahPlanEngine.dailyBlockMinutes(fixed, schedule)).isEqualTo(20 * 60 + 30)
    val afterMaghrib = fixed.copy(dailyAnchor = PrayerSlot.MAGHRIB)
    assertThat(ReelsKhatmahPlanEngine.dailyBlockMinutes(afterMaghrib, schedule))
      .isEqualTo(ReelsKhatmahPlanEngine.computeReminderMinute(1050, 10, 10))
  }

  @Test
  fun paceLine_matchesIos() {
    assertThat(ReelsMotivation.paceLine(KhatmahPace.MONTHLY_30, KhatmahScheduleStyle.FIVE_SALAH, 20))
      .isEqualTo("4 pages after each Salah = 1 Juz’ a day = the whole Qur’an in a month")
    assertThat(ReelsMotivation.paceLine(KhatmahPace.YEAR_ROUND_120, KhatmahScheduleStyle.FIVE_SALAH, 5))
      .isEqualTo("1 page after each Salah = 3 Khatmahs a year")
    assertThat(ReelsMotivation.paceLine(KhatmahPace.ONE_PAGE_DAILY, KhatmahScheduleStyle.SINGLE_DAILY, 1))
      .isEqualTo("Just 1 page a day = the whole Qur’an in about 20 months")
  }

  @Test
  fun hasanat_countsLettersAsWrittenInTheUthmaniText() {
    ReelsHasanat.load(context)
    assertThat(ReelsHasanat.letters(1, 1)).isEqualTo(19)
    assertThat(ReelsHasanat.letters(2, 1)).isEqualTo(3)
    assertThat(ReelsHasanat.letters(112, 1)).isEqualTo(11)
  }

  @Test
  fun virtues_andLandmarks_comeFromTheMushaf() {
    val info = ReelsQuranRepository.quranInfo
    val kursiPage = info.getPageFromSuraAyah(2, 255)
    assertThat(ReelsVirtue.first(kursiPage..kursiPage)?.line).startsWith("Ayat al-Kursi")
    assertThat(ReelsMilestones.next(kursiPage)?.title).isEqualTo("Ayat al-Kursi")

    val alImranEndPage = info.getPageFromSuraAyah(3, 200)
    assertThat(ReelsMilestones.next(alImranEndPage)?.title).isEqualTo("the end of Al ‘Imran")
    assertThat(ReelsMilestones.next(151)?.title).isEqualTo("a quarter of the Qur’an")

    val yusufPage = info.getPageFromSuraAyah(12, 1)
    assertThat(ReelsMilestones.next(yusufPage)?.title).isEqualTo("Surah Yusuf")

    val israPage = info.getPageFromSuraAyah(17, 1)
    assertThat(ReelsMilestones.next(israPage)?.title).isEqualTo("Surah Al-Isra")
    assertThat(ReelsVirtue.first(israPage..israPage)?.line).contains("Tirmidhi 2920")

    val sajdahPage = info.getPageFromSuraAyah(32, 1)
    assertThat(ReelsMilestones.next(sajdahPage)?.title).isEqualTo("Surah As-Sajdah")
    assertThat(ReelsVirtue.first(sajdahPage..sajdahPage)?.line).contains("Bukhari 891")

    val fathPage = info.getPageFromSuraAyah(48, 1)
    assertThat(ReelsMilestones.next(fathPage)?.title).isEqualTo("Surah Al-Fath")
    assertThat(ReelsVirtue.first(fathPage..fathPage)?.line).contains("Bukhari 4177")

    val jumuahPage = info.getPageFromSuraAyah(62, 1)
    assertThat(ReelsMilestones.next(jumuahPage)?.title).isEqualTo("Surah Al-Jumu‘ah")
    assertThat(ReelsVirtue.first(jumuahPage..jumuahPage)?.line).contains("Muslim 877")
  }

  @Test
  fun kahfParts_coverTheSurahInFiveRuns() {
    ReelsHasanat.load(context)
    val parts = ReelsFriday.parts()
    assertThat(parts).hasSize(5)
    assertThat(parts.first().first).isEqualTo(1)
    assertThat(parts.last().last).isEqualTo(110)
    parts.zipWithNext().forEach { (a, b) -> assertThat(b.first).isEqualTo(a.last + 1) }
  }

  @Test
  fun quranDays_markTodayAndKeepAyahs() {
    ReelsQuranDays.clearJourney(context)
    ReelsQuranDays.markToday(context)
    ReelsQuranDays.markToday(context)
    assertThat(ReelsQuranDays.daysThisMonth(context)).isEqualTo(1)
    assertThat(ReelsQuranDays.week(context).count { it.counts && it.isToday }).isEqualTo(1)
    ReelsQuranDays.keepAyah(context, 94, 6)
    val month = ReelsKhatmahPlanEngine.formatDateKey(java.util.Calendar.getInstance()).take(7)
    assertThat(ReelsQuranDays.keptAyahs(context, month)).containsExactly(94 to 6)
    ReelsQuranDays.recordSurah(context, 67)
    assertThat(ReelsQuranDays.surahs(context, 7)).contains(67)
  }
}
