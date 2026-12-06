package com.hisnulmuslimdua.reels

import android.content.Context
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsTodayWidgetTest {

  private lateinit var context: Context
  private val riyadh = TimeZone.getTimeZone("Asia/Riyadh")
  private var savedZone: TimeZone? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    savedZone = TimeZone.getDefault()
    TimeZone.setDefault(riyadh)
    ReelsKhatmahStore.clearForTests(context)
    context.getSharedPreferences("reels_night_recitation_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    context.getSharedPreferences("reels_protection_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    context.getSharedPreferences(ReelsPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
  }

  @After
  fun tearDown() {
    ReelsKhatmahReminderManager.cancelReminders(context)
    ReelsKhatmahStore.clearForTests(context)
    savedZone?.let { TimeZone.setDefault(it) }
  }

  /** Riyadh (the default plan city), Dec 5 2026 at hh:mm local time. */
  private fun at(hour: Int, minute: Int = 0): Calendar = Calendar.getInstance(riyadh).apply {
    clear()
    set(2026, Calendar.DECEMBER, 5, hour, minute)
  }

  @Test
  fun nextPrayer_isTheFirstOneStillAhead_thenTomorrowsFajr() {
    val afternoon = ReelsTodayWidget.computeState(context, at(13, 0))
    assertThat(afternoon.next.slot).isEqualTo(PrayerSlot.ASR)
    assertThat(afternoon.today.map { it.slot }).containsExactlyElementsIn(PrayerSlot.entries).inOrder()

    val lateNight = ReelsTodayWidget.computeState(context, at(23, 30))
    assertThat(lateNight.next.slot).isEqualTo(PrayerSlot.FAJR)
    assertThat(lateNight.next.atMillis).isGreaterThan(at(23, 59).timeInMillis)
  }

  @Test
  fun noPlan_showsContinueReading_orStartPlan() {
    assertThat(ReelsTodayWidget.computeState(context, at(13)).focus).isEqualTo(TodayWidgetFocus.StartPlan)

    ReelsPreferences.saveLastRead(context, 2, 255)
    val focus = ReelsTodayWidget.computeState(context, at(13)).focus
    assertThat(focus).isInstanceOf(TodayWidgetFocus.ContinueReading::class.java)
    focus as TodayWidgetFocus.ContinueReading
    assertThat(focus.sura).isEqualTo(2)
    assertThat(focus.page).isEqualTo(42)
  }

  @Test
  fun plan_showsNextPendingBlock() {
    ReelsKhatmahStore.createAndActivatePlan(
      context, KhatmahPace.MONTHLY_30, KhatmahScheduleStyle.FIVE_SALAH, startPage = 5, now = at(6)
    )
    val focus = ReelsTodayWidget.computeState(context, at(13)).focus
    assertThat(focus).isInstanceOf(TodayWidgetFocus.Block::class.java)
    assertThat((focus as TodayWidgetFocus.Block).block.startPage).isEqualTo(5)
  }

  @Test
  fun beforeSleep_leadsWhileOpen_andStepsAsideOnceRecited() {
    ReelsNightRecitation.setScheduleMode(context, NightScheduleMode.FIXED_TIME)
    ReelsNightRecitation.setFixedMinutes(context, 22 * 60)
    val night = at(22, 30)
    assertThat(ReelsTodayWidget.computeState(context, night).focus).isInstanceOf(TodayWidgetFocus.Night::class.java)

    ReelsNightRecitation.markCompleted(context, ReelsNightRecitation.currentNightKey(context, night)!!)
    assertThat(ReelsTodayWidget.computeState(context, night).focus).isNotInstanceOf(TodayWidgetFocus.Night::class.java)
  }

  @Test
  fun nextChange_isNoLaterThanTheNextPrayer_orBeforeSleepOpening() {
    val now = at(13)
    val state = ReelsTodayWidget.computeState(context, now)
    val change = ReelsTodayWidget.nextChangeMillis(context, now)
    assertThat(change).isGreaterThan(now.timeInMillis)
    assertThat(change).isAtMost(state.next.atMillis)

    ReelsNightRecitation.setScheduleMode(context, NightScheduleMode.FIXED_TIME)
    ReelsNightRecitation.setFixedMinutes(context, 21 * 60 + 15)
    assertThat(ReelsTodayWidget.nextChangeMillis(context, at(20, 50))).isEqualTo(at(21, 15).timeInMillis)
  }

  @Test
  fun everyLayout_rendersEveryFocus() {
    ReelsPreferences.saveLastRead(context, 2, 255)
    val states = mutableListOf(ReelsTodayWidget.computeState(context, at(13)))
    ReelsKhatmahStore.createAndActivatePlan(
      context, KhatmahPace.MONTHLY_30, KhatmahScheduleStyle.FIVE_SALAH, startPage = 5, now = at(6)
    )
    states += ReelsTodayWidget.computeState(context, at(13))
    ReelsNightRecitation.setScheduleMode(context, NightScheduleMode.FIXED_TIME)
    ReelsNightRecitation.setFixedMinutes(context, 22 * 60)
    states += ReelsTodayWidget.computeState(context, at(22, 30))
    val base = states.first()
    states += base.copy(focus = TodayWidgetFocus.StartPlan)
    states += base.copy(focus = TodayWidgetFocus.PlanDone(pagesToday = 20), juz = 1)

    states.forEach { state ->
      ReelsTodayWidget.Size.entries.forEach { size ->
        val view = ReelsTodayWidget.views(context, state, size).apply(context, FrameLayout(context))
        assertThat(view).isNotNull()
      }
    }
  }

  @Test
  fun morningAndEvening_leadInTheirWindows_untilRecitedOrTurnedOff() {
    val morning = ReelsTodayWidget.computeState(context, at(7)).focus
    assertThat(morning).isEqualTo(TodayWidgetFocus.Protection(ProtectionPeriod.MORNING, "Kursi & 3 Quls", 4))
    assertThat((ReelsTodayWidget.computeState(context, at(16)).focus as TodayWidgetFocus.Protection).period)
      .isEqualTo(ProtectionPeriod.EVENING)
    // Between Dhuhr and Asr: nothing to recite.
    assertThat(ReelsTodayWidget.computeState(context, at(13)).focus).isEqualTo(TodayWidgetFocus.StartPlan)

    ReelsProtection.markCompleted(context, "2026-12-05:morning")
    assertThat(ReelsTodayWidget.computeState(context, at(7)).focus).isEqualTo(TodayWidgetFocus.StartPlan)
    assertThat(ReelsTodayWidget.computeState(context, at(16)).focus).isInstanceOf(TodayWidgetFocus.Protection::class.java)

    ReelsProtection.setEnabled(context, false)
    assertThat(ReelsTodayWidget.computeState(context, at(16)).focus).isEqualTo(TodayWidgetFocus.StartPlan)
  }

  @Test
  fun protectionCard_rendersInEverySize() {
    val state = ReelsTodayWidget.computeState(context, at(7))
    val parent = FrameLayout(context)
    ReelsTodayWidget.Size.entries.forEach { ReelsTodayWidget.views(context, state, it).apply(context, parent) }
    val medium = ReelsTodayWidget.views(context, state, ReelsTodayWidget.Size.MEDIUM).apply(context, parent)
    fun text(id: Int) = medium.findViewById<android.widget.TextView>(id).text.toString()
    assertThat(text(R.id.widget_focus_label)).isEqualTo("MORNING")
    assertThat(text(R.id.widget_focus_title)).isEqualTo("Morning Protection")
    assertThat(text(R.id.widget_focus_status)).isEqualTo("Until Dhuhr")
    assertThat(text(R.id.widget_focus_action)).isEqualTo("Recite")
  }
}
