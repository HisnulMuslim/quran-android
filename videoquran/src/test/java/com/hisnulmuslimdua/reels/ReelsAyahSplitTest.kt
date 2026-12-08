package com.hisnulmuslimdua.reels

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReelsAyahSplitTest {

  @Test
  fun `fits in one part when one is asked for or too few words`() {
    assertThat(ReelsAyahSplit.partStarts(List(20) { 8 }, List(20) { false }, 1)).containsExactly(0)
    // Five words cannot make two parts of at least three words.
    assertThat(ReelsAyahSplit.partStarts(List(5) { 8 }, List(5) { false }, 2)).containsExactly(0)
  }

  @Test
  fun `balanced parts without pause marks`() {
    val starts = ReelsAyahSplit.partStarts(List(12) { 9 }, List(12) { false }, 3)
    assertThat(starts).containsExactly(0, 4, 8).inOrder()
  }

  @Test
  fun `breaks prefer a nearby pause mark`() {
    val pauses = List(12) { it == 4 } // a waqf mark after word 5
    val starts = ReelsAyahSplit.partStarts(List(12) { 9 }, pauses, 2)
    // Balanced would be after word 6; the pause after word 5 is within 30% of a part.
    assertThat(starts).containsExactly(0, 5).inOrder()
  }

  @Test
  fun `a far pause mark is ignored`() {
    val pauses = List(12) { it == 1 }
    val starts = ReelsAyahSplit.partStarts(List(12) { 9 }, pauses, 2)
    assertThat(starts).containsExactly(0, 6).inOrder()
  }

  @Test
  fun `every part keeps at least three words`() {
    val starts = ReelsAyahSplit.partStarts(List(9) { 5 }, List(9) { false }, 6)
    assertThat(starts).containsExactly(0, 3, 6).inOrder()
  }

  @Test
  fun `part count from measured heights`() {
    assertThat(ReelsAyahSplit.partCount(arabicHeight = 300f, room = 400f)).isEqualTo(1)
    assertThat(ReelsAyahSplit.partCount(arabicHeight = 900f, room = 400f)).isEqualTo(3)
    assertThat(ReelsAyahSplit.partCount(arabicHeight = 900f, room = 20f)).isEqualTo(1)
  }

  @Test
  fun `following words and progress`() {
    val starts = listOf(0, 4, 8)
    assertThat(ReelsAyahSplit.partOfWord(0, starts)).isEqualTo(0)
    assertThat(ReelsAyahSplit.partOfWord(5, starts)).isEqualTo(1)
    assertThat(ReelsAyahSplit.partOfWord(11, starts)).isEqualTo(2)
    val fractions = ReelsAyahSplit.startFractions(List(12) { 10 }, starts)
    assertThat(ReelsAyahSplit.partAtProgress(0f, fractions)).isEqualTo(0)
    assertThat(ReelsAyahSplit.partAtProgress(0.5f, fractions)).isEqualTo(1)
    assertThat(ReelsAyahSplit.partAtProgress(0.7f, fractions)).isEqualTo(2)
  }

  @Test
  fun `pause words are recognised`() {
    assertThat(ReelsAyahSplit.isPauseWord("فَٱكۡتُبُوهُۚ")).isTrue()
    assertThat(ReelsAyahSplit.isPauseWord("ٱلَّذِينَ")).isFalse()
  }

  @Test
  fun `highlight colour defaults to soft gold`() {
    assertThat(ReelsWordHighlightColor.fromId(null)).isEqualTo(ReelsWordHighlightColor.SOFT_GOLD)
    assertThat(ReelsWordHighlightColor.fromId("mint")).isEqualTo(ReelsWordHighlightColor.MINT)
  }
}
