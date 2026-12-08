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
class ReelsPrayerTimesWidgetTest {

  private lateinit var context: Context
  private val riyadh = TimeZone.getTimeZone("Asia/Riyadh")
  private var savedZone: TimeZone? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    savedZone = TimeZone.getDefault()
    TimeZone.setDefault(riyadh)
    ReelsKhatmahStore.clearForTests(context)
    context.getSharedPreferences("reels_hijri_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @After
  fun tearDown() {
    ReelsKhatmahStore.clearForTests(context)
    savedZone?.let { TimeZone.setDefault(it) }
  }

  /** Riyadh (the default city), Dec 5 2026 at hh:mm local time. */
  private fun at(hour: Int, minute: Int = 0, day: Int = 5): Calendar = Calendar.getInstance(riyadh).apply {
    clear()
    set(2026, Calendar.DECEMBER, day, hour, minute)
  }

  private fun rowAt(state: PrayerTimesWidgetState, kind: PrayerTimesRowKind) = state.rows.first { it.kind == kind }

  @Test
  fun afternoon_showsSixTimes_withNextHighlighted() {
    val state = ReelsPrayerTimesWidget.computeState(context, at(13))
    assertThat(state.rows.map { it.kind }).containsExactlyElementsIn(PrayerTimesRowKind.entries).inOrder()
    assertThat(state.next.kind).isEqualTo(PrayerTimesRowKind.ASR)
    assertThat(rowAt(state, PrayerTimesRowKind.ASR).status).isEqualTo(PrayerRowStatus.NEXT)
    assertThat(rowAt(state, PrayerTimesRowKind.FAJR).status).isEqualTo(PrayerRowStatus.PAST)
    assertThat(rowAt(state, PrayerTimesRowKind.ISHA).status).isEqualTo(PrayerRowStatus.UPCOMING)
  }

  @Test
  fun prayerThatJustBegan_readsNow_forHalfAnHour() {
    val dhuhr = rowAt(ReelsPrayerTimesWidget.computeState(context, at(6)), PrayerTimesRowKind.DHUHR).atMillis
    val justAfter = Calendar.getInstance(riyadh).apply { timeInMillis = dhuhr + 10 * 60_000L }
    assertThat(rowAt(ReelsPrayerTimesWidget.computeState(context, justAfter), PrayerTimesRowKind.DHUHR).status)
      .isEqualTo(PrayerRowStatus.NOW)

    val later = Calendar.getInstance(riyadh).apply { timeInMillis = dhuhr + 31 * 60_000L }
    assertThat(rowAt(ReelsPrayerTimesWidget.computeState(context, later), PrayerTimesRowKind.DHUHR).status)
      .isEqualTo(PrayerRowStatus.PAST)
  }

  @Test
  fun sunrise_isNeverNow_butCanBeNext() {
    assertThat(ReelsPrayerTimesWidget.computeState(context, at(5, 59)).next.kind).isAnyOf(
      PrayerTimesRowKind.SUNRISE, PrayerTimesRowKind.FAJR
    )
    val sunrise = rowAt(ReelsPrayerTimesWidget.computeState(context, at(1)), PrayerTimesRowKind.SUNRISE).atMillis
    val after = Calendar.getInstance(riyadh).apply { timeInMillis = sunrise + 60_000L }
    val state = ReelsPrayerTimesWidget.computeState(context, after)
    assertThat(rowAt(state, PrayerTimesRowKind.SUNRISE).status).isEqualTo(PrayerRowStatus.PAST)
    assertThat(state.next.kind).isEqualTo(PrayerTimesRowKind.DHUHR)
  }

  @Test
  fun afterIsha_keepsTodayUntilMidnight() {
    val isha = rowAt(ReelsPrayerTimesWidget.computeState(context, at(13)), PrayerTimesRowKind.ISHA).atMillis
    val during = ReelsPrayerTimesWidget.computeState(context, Calendar.getInstance(riyadh).apply { timeInMillis = isha + 5 * 60_000L })
    assertThat(rowAt(during, PrayerTimesRowKind.ISHA).status).isEqualTo(PrayerRowStatus.NOW)
    assertThat(during.next.kind).isEqualTo(PrayerTimesRowKind.FAJR)

    // Late at night the list is still today's: every prayer past, the next is tomorrow's Fajr.
    val night = ReelsPrayerTimesWidget.computeState(context, at(23))
    assertThat(night.rows.map { it.status }.toSet()).containsExactly(PrayerRowStatus.PAST)
    assertThat(night.next.kind).isEqualTo(PrayerTimesRowKind.FAJR)
    // The Hijri date is still today's.
    assertThat(night.hijri).isEqualTo(ReelsPrayerTimesWidget.computeState(context, at(13)).hijri)
  }

  @Test
  fun hijriAdjustment_shiftsTheDate() {
    val base = ReelsPrayerTimesWidget.computeState(context, at(13), hijriOffset = 0).hijri
    val plusOne = ReelsPrayerTimesWidget.computeState(context, at(13), hijriOffset = 1).hijri
    assertThat(plusOne).isEqualTo(ReelsPrayerTimesWidget.computeState(context, at(13, day = 6), hijriOffset = 0).hijri)
    assertThat(plusOne).isNotEqualTo(base)

    ReelsHijriAdjustment.set(context, 5)
    assertThat(ReelsHijriAdjustment.get(context)).isEqualTo(2)
    ReelsHijriAdjustment.set(context, -1)
    assertThat(ReelsPrayerTimesWidget.computeState(context, at(13)).hijri)
      .isEqualTo(ReelsPrayerTimesWidget.computeState(context, at(13, day = 4), hijriOffset = 0).hijri)
  }

  @Test
  fun nextChange_coversEachTime_andTheEndOfNow() {
    val state = ReelsPrayerTimesWidget.computeState(context, at(13))
    assertThat(ReelsPrayerTimesWidget.nextChangeMillis(context, at(13))).isEqualTo(state.next.atMillis)
    val dhuhr = rowAt(state, PrayerTimesRowKind.DHUHR).atMillis
    val now = Calendar.getInstance(riyadh).apply { timeInMillis = dhuhr + 60_000L }
    assertThat(ReelsPrayerTimesWidget.nextChangeMillis(context, now)).isEqualTo(dhuhr + ReelsPrayerTimesWidget.NOW_WINDOW_MILLIS)
  }

  @Test
  fun everyTheme_rendersEveryLayout() {
    val state = ReelsPrayerTimesWidget.computeState(context, at(13))
    ReelsWidgetTheme.entries.forEach { theme ->
      ReelsPrayerTimesWidget.Size.entries.forEach { size ->
        assertThat(ReelsPrayerTimesWidget.views(context, state, size, theme).apply(context, FrameLayout(context))).isNotNull()
      }
      ReelsTodayWidget.Size.entries.forEach { size ->
        val today = ReelsTodayWidget.computeState(context, at(13))
        assertThat(ReelsTodayWidget.views(context, today, size, theme).apply(context, FrameLayout(context))).isNotNull()
        val rows = ReelsRecitationsWidget.rows(context)
        assertThat(ReelsRecitationsWidget.views(context, rows, size, theme).apply(context, FrameLayout(context))).isNotNull()
      }
    }
  }

  @Test
  fun everyLayout_renders() {
    listOf(at(6), at(13), at(23)).forEach { time ->
      val state = ReelsPrayerTimesWidget.computeState(context, time)
      ReelsPrayerTimesWidget.Size.entries.forEach { size ->
        assertThat(ReelsPrayerTimesWidget.views(context, state, size).apply(context, FrameLayout(context))).isNotNull()
      }
    }
  }
}
