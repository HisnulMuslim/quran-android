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
class ReelsProtectionTest {

  private lateinit var context: Context

  private val windows = listOf(
    Triple(ProtectionPeriod.MORNING, 5 * 60, 12 * 60),
    Triple(ProtectionPeriod.EVENING, 15 * 60 + 30, 19 * 60)
  )

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("reels_protection_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun window_morningFromFajrUntilDhuhr_eveningFromAsrUntilIsha() {
    fun at(minutes: Int) = ReelsProtection.resolveWindow(minutes, windows, "2026-12-06")
    assertThat(at(4 * 60 + 59)).isNull()
    assertThat(at(5 * 60)).isEqualTo(ProtectionWindow(ProtectionPeriod.MORNING, "2026-12-06:morning", 12 * 60))
    assertThat(at(11 * 60 + 59)?.period).isEqualTo(ProtectionPeriod.MORNING)
    assertThat(at(12 * 60)).isNull()
    assertThat(at(15 * 60 + 30)?.key).isEqualTo("2026-12-06:evening")
    assertThat(at(19 * 60)).isNull()
  }

  @Test
  fun routine_recitesKursiThenQulsThreeTimes_withoutBlowing() {
    val session = ReelsProtection.session(context, ProtectionPeriod.MORNING)
    val refs = session.steps.map { "${it.segment.sura}:${it.segment.startAyah}-${it.segment.endAyah}" }
    assertThat(refs).containsExactly(
      "2:255-255",
      "112:1-4", "113:1-5", "114:1-6",
      "112:1-4", "113:1-5", "114:1-6",
      "112:1-4", "113:1-5", "114:1-6"
    ).inOrder()
    // Abu Dawud 5082 says recite: no blow-and-wipe pause between rounds, unlike Before Sleep.
    assertThat(session.steps.all { it.pauseBefore == RecitationPause.None }).isTrue()
    assertThat(session.title(context, 4)).isEqualTo("Morning Protection · 2 of 2 · The three Quls · Round 2 of 3")
    assertThat(session.routine.completion).isInstanceOf(RecitationCompletion.Line::class.java)
  }

  @Test
  fun completion_isKeptPerPeriod_andSelectionNeverEmpty() {
    ReelsProtection.markCompleted(context, "2026-12-06:morning")
    assertThat(ReelsProtection.isCompleted(context, "2026-12-06:morning")).isTrue()
    assertThat(ReelsProtection.isCompleted(context, "2026-12-06:evening")).isFalse()

    ReelsProtection.setSelectedItems(context, listOf(ProtectionItem.THREE_QULS))
    assertThat(ReelsProtection.getSelectedItems(context)).containsExactly(ProtectionItem.THREE_QULS)
    ReelsProtection.setSelectedItems(context, emptyList())
    assertThat(ReelsProtection.getSelectedItems(context)).containsExactly(ProtectionItem.THREE_QULS)
  }

  @Test
  fun today_leadsWithTheWindowClosingSoonest() {
    val today = "2026-12-04" // a Friday
    val morning = ProtectionWindow(ProtectionPeriod.MORNING, "$today:morning", 12 * 60)
    val evening = ProtectionWindow(ProtectionPeriod.EVENING, "$today:evening", 19 * 60)
    fun order(now: Int, night: String? = null, friday: String? = null, protection: ProtectionWindow? = null) =
      ReelsSunnahOrder.order(now, today, night, 5 * 60, friday, 17 * 60 + 30, protection).map { it.id }

    // Friday morning: Morning closes at Dhuhr, before Friday's Maghrib.
    assertThat(order(7 * 60, friday = today, protection = morning)).containsExactly("protection", "friday").inOrder()
    // Friday after Asr: Friday closes at Maghrib, before Evening's Isha.
    assertThat(order(16 * 60, friday = today, protection = evening)).containsExactly("friday", "protection").inOrder()
    // Thursday night: Before Sleep closes at Fajr, before Friday's Maghrib.
    assertThat(order(22 * 60, night = today, friday = "2026-12-05")).containsExactly("night", "friday").inOrder()
    // After midnight the night still closes at today's Fajr.
    assertThat(order(60, night = "2026-12-03", friday = today)).containsExactly("night", "friday").inOrder()
  }
}
