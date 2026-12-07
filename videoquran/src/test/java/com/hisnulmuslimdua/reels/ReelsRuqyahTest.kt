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
class ReelsRuqyahTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("reels_ruqyah_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun defaults_areTheSunnahFour_withQulsThreeTimes_andBlowingAfterEveryRecitation() {
    val session = ReelsRuqyah.session(context)
    assertThat(session.routine.items.map { it.key }).containsExactly("fatihah", "kursi", "baqarah_end", "quls").inOrder()
    // Fatihah, Kursi, 2:285-286, then the Quls x3 (3 segments each): 3 + 9 steps.
    assertThat(session.steps).hasSize(12)
    // A blow-and-wipe pause after each recitation, the last one included.
    val paused = session.steps.indices.filter { session.steps[it].pauseAfter is RecitationPause.Blow }
    assertThat(paused).containsExactly(0, 1, 2, 5, 8, 11).inOrder()
    assertThat(ReelsRecitationEngine.countdown(context, session.routine, session.steps, 0, 8)).isEqualTo("Next: Ayat al-Kursi in 8")
    assertThat(ReelsRecitationEngine.countdown(context, session.routine, session.steps, 5, 8)).isEqualTo("Round 2 of 3 starts in 8")
    assertThat(ReelsRecitationEngine.countdown(context, session.routine, session.steps, 11, 8)).isEqualTo("Finishing in 8")
    assertThat(session.routine.completion).isEqualTo(RecitationCompletion.Dua(RecitationDua.HEALING))
  }

  @Test
  fun entries_persistOrderRepeatsAndPause_withOddRepeatsOnly() {
    ReelsRuqyah.setEntries(
      context,
      listOf(
        RuqyahEntry(RuqyahAyat.QULS, 11, RuqyahPause.NONE),
        RuqyahEntry(RuqyahAyat.BAQARAH_102, 4, RuqyahPause.BREATHER)
      )
    )
    val entries = ReelsRuqyah.getEntries(context)
    assertThat(entries.map { it.ayat }).containsExactly(RuqyahAyat.QULS, RuqyahAyat.BAQARAH_102).inOrder()
    assertThat(entries.map { it.repeats }).containsExactly(11, 5).inOrder() // 4 is stored as 5
    assertThat(entries.map { it.pause }).containsExactly(RuqyahPause.NONE, RuqyahPause.BREATHER).inOrder()

    ReelsRuqyah.setEntries(context, emptyList()) // never stored empty
    assertThat(ReelsRuqyah.getEntries(context)).hasSize(2)
    ReelsRuqyah.reset(context)
    assertThat(ReelsRuqyah.getEntries(context)).isEqualTo(ReelsRuqyah.defaultEntries)
  }
}
