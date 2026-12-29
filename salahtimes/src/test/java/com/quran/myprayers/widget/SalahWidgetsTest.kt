package com.quran.myprayers.widget

import android.content.Context
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerSlot
import com.quran.myprayers.core.WidgetTheme
import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class SalahWidgetsTest {

  private lateinit var context: Context
  private val riyadh = TimeZone.getTimeZone("Asia/Riyadh")
  private var savedZone: TimeZone? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    savedZone = TimeZone.getDefault()
    TimeZone.setDefault(riyadh)
    context.getSharedPreferences("my_prayers_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    PrayerPreferences.update(context) {
      it.copy(
        cityName = "Riyadh",
        latitude = 24.7136,
        longitude = 46.6753,
        timeZoneId = "Asia/Riyadh"
      )
    }
  }

  @After
  fun tearDown() {
    savedZone?.let { TimeZone.setDefault(it) }
  }

  private fun at(hour: Int, minute: Int = 0, day: Int = 7): Calendar = Calendar.getInstance(riyadh).apply {
    clear()
    set(2026, Calendar.DECEMBER, day, hour, minute)
  }

  @Test
  fun afternoon_marksNextAndPastRowsProperly() {
    val state = SalahWidgets.computeState(context, at(13, 0))
    assertThat(state.rows.map { it.slot }).containsExactlyElementsIn(PrayerSlot.entries).inOrder()
    assertThat(state.next.slot).isEqualTo(PrayerSlot.ASR)
    assertThat(state.rows.first { it.slot == PrayerSlot.ASR }.status).isEqualTo(SalahWidgetRowStatus.NEXT)
    assertThat(state.rows.first { it.slot == PrayerSlot.FAJR }.status).isEqualTo(SalahWidgetRowStatus.PAST)
    assertThat(state.rows.first { it.slot == PrayerSlot.ISHA }.status).isEqualTo(SalahWidgetRowStatus.UPCOMING)
  }

  @Test
  fun afterIsha_keepsTodayUntilMidnight() {
    val state = SalahWidgets.computeState(context, at(23, 0))
    // Still today's list late at night: every time past, the next is tomorrow's Fajr.
    assertThat(state.next.slot).isEqualTo(PrayerSlot.FAJR)
    assertThat(state.next.atMillis).isGreaterThan(at(23, 0).timeInMillis)
    assertThat(state.rows.map { it.status }.toSet()).containsExactly(SalahWidgetRowStatus.PAST)
    assertThat(state.dayMillis).isEqualTo(SalahWidgets.computeState(context, at(13, 0)).dayMillis)
  }

  @Test
  fun nextChangeMillis_coversUpcomingPrayer() {
    val now = at(13, 0)
    val state = SalahWidgets.computeState(context, now)
    assertThat(SalahWidgets.nextChangeMillis(context, now)).isEqualTo(state.next.atMillis)
  }

  @Test
  fun allThreeWidgets_inflateCleanly_forAllWidgetThemes() {
    assertThat(PrayerPreferences.load(context).widgetTheme).isEqualTo(WidgetTheme.CHARCOAL)

    val now = at(15, 45)
    WidgetTheme.entries.forEach { theme ->
      PrayerPreferences.update(context) { it.copy(widgetTheme = theme) }
      assertThat(PrayerPreferences.load(context).widgetTheme).isEqualTo(theme)

      val state = SalahWidgets.computeState(context, now)
      SalahPrayerTimesWidget.Size.entries.forEach { size ->
        val view = SalahPrayerTimesWidget.views(context, state, size).apply(context, FrameLayout(context))
        assertThat(view).isNotNull()
      }

      val upcomingView = SalahUpcomingWidget.views(context, state).apply(context, FrameLayout(context))
      assertThat(upcomingView).isNotNull()

      val dateTimeView = SalahDateTimeWidget.views(context, now).apply(context, FrameLayout(context))
      assertThat(dateTimeView).isNotNull()
    }
  }

  @Test
  fun iqamaWindow_marksNowDuringIqamaAndPastAfter_andAdvancesHijriAtMaghrib() {
    val morning = at(10, 0)
    val morningState = SalahWidgets.computeState(context, morning)
    val dhuhrAt = morningState.rows.first { it.slot == PrayerSlot.DHUHR }.atMillis
    val iqamaMinutes = PrayerPreferences.load(context).iqamaMinutesFor(PrayerSlot.DHUHR)

    val duringIqama = Calendar.getInstance(riyadh).apply { timeInMillis = dhuhrAt + 60_000L }
    val duringState = SalahWidgets.computeState(context, duringIqama)
    assertThat(duringState.activeIqama?.slot).isEqualTo(PrayerSlot.DHUHR)
    assertThat(duringState.rows.first { it.slot == PrayerSlot.DHUHR }.status).isEqualTo(SalahWidgetRowStatus.NOW)

    val afterIqama = Calendar.getInstance(riyadh).apply {
      timeInMillis = dhuhrAt + iqamaMinutes * 60_000L + 60_000L
    }
    val afterState = SalahWidgets.computeState(context, afterIqama)
    assertThat(afterState.activeIqama).isNull()
    assertThat(afterState.rows.first { it.slot == PrayerSlot.DHUHR }.status).isEqualTo(SalahWidgetRowStatus.PAST)

    // Hijri date advances at Maghrib
    val maghribAt = morningState.rows.first { it.slot == PrayerSlot.MAGHRIB }.atMillis
    val afterMaghrib = Calendar.getInstance(riyadh).apply { timeInMillis = maghribAt + 60_000L }
    val maghribState = SalahWidgets.computeState(context, afterMaghrib)
    assertThat(maghribState.hijri).isNotEqualTo(morningState.hijri)

    // Last third lies between Maghrib and tomorrow's Fajr
    assertThat(maghribState.lastThirdMillis).isGreaterThan(maghribAt)
  }

  @Test
  fun lateIshaStaysNextAfterMidnight() {
    PrayerPreferences.update(context) {
      it.copy(
        cityName = "Paris", latitude = 48.8566, longitude = 2.3522, timeZoneId = "Europe/Paris",
        calcMethod = com.quran.myprayers.core.PrayerCalcMethod.MWL
      )
    }
    val now = Calendar.getInstance(TimeZone.getTimeZone("Europe/Paris")).apply { clear(); set(2027, Calendar.JULY, 21, 0, 1) }
    val state = SalahWidgets.computeState(context, now)
    assertThat(state.next.slot).isEqualTo(PrayerSlot.ISHA)
    assertThat(state.rows.last().status).isEqualTo(SalahWidgetRowStatus.NEXT)
    assertThat(SalahWidgets.nextChangeMillis(context, now)).isEqualTo(state.next.atMillis)
  }
}
