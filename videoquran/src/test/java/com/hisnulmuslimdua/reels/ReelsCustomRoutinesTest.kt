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
class ReelsCustomRoutinesTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("reels_custom_routines_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  private fun mulk() = CustomRoutine(
    id = "r1",
    name = "  Daily Al-Mulk ",
    items = listOf(
      CustomItem.range("Al-Mulk", 67, 1, 30),
      CustomItem.range("Al-Baqarah", 2, 255, 255).copy(repeats = 3, pause = RuqyahPause.BLOW)
    )
  )

  @Test
  fun save_trimsName_roundTrips_andNeedsNameAndItems() {
    ReelsCustomRoutines.save(context, mulk())
    val saved = ReelsCustomRoutines.get(context, "r1")!!
    assertThat(saved.name).isEqualTo("Daily Al-Mulk")
    assertThat(saved.items.map { it.title }).containsExactly("Al-Mulk 1–30", "Al-Baqarah 255").inOrder()
    assertThat(saved.items[1].repeats).isEqualTo(3)
    assertThat(saved.items[1].pause).isEqualTo(RuqyahPause.BLOW)

    ReelsCustomRoutines.save(context, CustomRoutine("r2", " ", mulk().items))
    ReelsCustomRoutines.save(context, CustomRoutine("r3", "Empty", emptyList()))
    assertThat(ReelsCustomRoutines.getAll(context).map { it.id }).containsExactly("r1")
  }

  @Test
  fun duplicate_insertsCopyAfterOriginal_withNewIds_andDeleteRemovesOnlyOne() {
    ReelsCustomRoutines.save(context, mulk())
    ReelsCustomRoutines.save(context, mulk().copy(id = "r2", name = "Other"))
    val copyId = ReelsCustomRoutines.duplicate(context, "r1", "(copy)")!!
    val all = ReelsCustomRoutines.getAll(context)
    assertThat(all.map { it.name }).containsExactly("Daily Al-Mulk", "Daily Al-Mulk (copy)", "Other").inOrder()
    assertThat(all[1].items.map { it.id }).containsNoneIn(all[0].items.map { it.id })

    ReelsCustomRoutines.delete(context, copyId)
    assertThat(ReelsCustomRoutines.getAll(context).map { it.id }).containsExactly("r1", "r2").inOrder()
  }

  @Test
  fun session_followsEachRange_withItsRoundsAndPauseAfterLast() {
    ReelsCustomRoutines.save(context, mulk())
    val session = ReelsCustomRoutines.session(context, "r1")!!
    assertThat(session.settings).isEqualTo(RecitationSettings.CUSTOM)
    assertThat(session.customId).isEqualTo("r1")
    val refs = session.steps.map { "${it.segment.sura}:${it.segment.startAyah}-${it.segment.endAyah}" }
    assertThat(refs).containsExactly("67:1-30", "2:255-255", "2:255-255", "2:255-255").inOrder()
    assertThat(session.steps[0].pauseAfter).isEqualTo(RecitationPause.None)
    // Blow after every recitation, the last one included (like ruqyah).
    assertThat(session.steps.drop(1).all { it.pauseAfter is RecitationPause.Blow }).isTrue()
    assertThat(session.routine.completion).isEqualTo(RecitationCompletion.Plain)
  }

  @Test
  fun overWater_roundTrips_blowsIntoWater_withItsTime_andOldRoutinesDefaultToHands() {
    ReelsCustomRoutines.save(context, mulk().copy(overWater = true, blowSeconds = 20))
    val saved = ReelsCustomRoutines.get(context, "r1")!!
    assertThat(saved.overWater).isTrue()
    assertThat(saved.blowSeconds).isEqualTo(20)
    val pauses = ReelsCustomRoutines.session(context, "r1")!!.steps.drop(1).map { it.pauseAfter }
    assertThat(pauses.all { it is RecitationPause.BlowWater && it.seconds == 20 }).isTrue()

    // Saved before the water option: no overWater / blowSeconds keys.
    val old = ReelsCustomRoutines.encode(listOf(mulk())).apply {
      getJSONObject(0).remove("overWater")
      getJSONObject(0).remove("blowSeconds")
    }
    val decoded = ReelsCustomRoutines.decode(old).single()
    assertThat(decoded.overWater).isFalse()
    assertThat(decoded.blowSeconds).isEqualTo(RecitationPause.BLOW_SECONDS)
  }

  @Test
  fun showInCard_offForNew_roundTrips_andOldRoutinesStayInTheCard() {
    assertThat(mulk().showInCard).isFalse()
    ReelsCustomRoutines.save(context, mulk().copy(showInCard = true))
    assertThat(ReelsCustomRoutines.get(context, "r1")!!.showInCard).isTrue()

    val old = ReelsCustomRoutines.encode(listOf(mulk())).apply { getJSONObject(0).remove("showInCard") }
    assertThat(ReelsCustomRoutines.decode(old).single().showInCard).isTrue()
  }

  @Test
  fun blowSeconds_followsTheDefaultOnlyWhenUnchanged() {
    assertThat(ReelsRuqyah.blowSeconds(8, switchingFrom = false, to = true)).isEqualTo(15)
    assertThat(ReelsRuqyah.blowSeconds(15, switchingFrom = true, to = false)).isEqualTo(8)
    assertThat(ReelsRuqyah.blowSeconds(30, switchingFrom = false, to = true)).isEqualTo(30)
    assertThat(ReelsRuqyah.blowSeconds(8, switchingFrom = true, to = true)).isEqualTo(8)
  }

  @Test
  fun templateBeforeSleep_keepsQulsThreeTimesWithBlowing() {
    val items = RoutineTemplate.BEFORE_SLEEP.items(context)
    val quls = items.first { item -> item.segments.map { it.sura } == listOf(112, 113, 114) }
    assertThat(quls.repeats).isEqualTo(3)
    assertThat(quls.pause).isEqualTo(RuqyahPause.BLOW)

    val protection = RoutineTemplate.PROTECTION.items(context)
    assertThat(protection.map { it.segments.first().sura }).containsExactly(2, 112).inOrder()
    assertThat(protection.all { it.pause == RuqyahPause.NONE }).isTrue()
  }

  @Test
  fun estimate_matchesRuqyahFormula() {
    // Al-Kursi once: at least 25 s a range → 1 min; Al-Mulk (30 ayat × 6 s = 180 s) → 3 min.
    assertThat(ReelsRecitationEngine.estimateMinutes(listOf(RecitationSegment(2, 255, 255)), 1, 0)).isEqualTo(1)
    assertThat(ReelsRecitationEngine.estimateMinutes(listOf(RecitationSegment(67, 1, 30)), 1, 0)).isEqualTo(3)
    // Even counts are played as the next odd one.
    assertThat(ReelsRecitationEngine.estimateMinutes(listOf(RecitationSegment(67, 1, 30)), 2, 0)).isEqualTo(9)
  }
}
