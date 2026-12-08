package com.hisnulmuslimdua.reels

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.quran.mobile.feature.sharestudio.AyahPartSplit


/**
 * Word-highlight colours (iOS VQHighlightColor). Soft gold replaces the old bright amber as the
 * default; amber stays for those who liked it.
 */
enum class ReelsWordHighlightColor(val id: String, @StringRes val titleRes: Int, val color: Color) {
  SOFT_GOLD("softGold", R.string.reels_highlight_color_soft_gold, Color(0xFFF3CF72)),
  MINT("mint", R.string.reels_highlight_color_mint, Color(0xFF7FE0C4)),
  SKY("sky", R.string.reels_highlight_color_sky, Color(0xFF8EC9FF)),
  ROSE("rose", R.string.reels_highlight_color_rose, Color(0xFFF4A7B9)),
  AMBER("amber", R.string.reels_highlight_color_amber, Color(0xFFFFC107));

  companion object {
    fun fromId(id: String?): ReelsWordHighlightColor = entries.firstOrNull { it.id == id } ?: SOFT_GOLD
  }
}

/**
 * Video Mode: long ayahs in parts (iOS VQAyahSplit), on the algorithm shared with the Studio
 * ([AyahPartSplit]). An ayah whose measured Arabic does not fit the stage is cut into balanced
 * parts at its waqf marks. The part on screen follows the recitation: exactly through word timings
 * when the reciter has them, else by how far the ayah's audio has played.
 */
object ReelsAyahSplit {
  const val MIN_WORDS_PER_PART = AyahPartSplit.MIN_WORDS_PER_PART

  fun isPauseWord(word: CharSequence): Boolean = AyahPartSplit.isPauseWord(word)

  fun partCount(arabicHeight: Float, room: Float): Int = AyahPartSplit.partCount(arabicHeight, room)

  fun partStarts(wordLengths: List<Int>, pauseAfter: List<Boolean>, requested: Int): List<Int> =
    AyahPartSplit.partStarts(wordLengths, pauseAfter, requested)

  fun startFractions(wordLengths: List<Int>, starts: List<Int>): List<Float> =
    AyahPartSplit.startFractions(wordLengths, starts)

  fun partOfWord(glyphIndex: Int, starts: List<Int>): Int = AyahPartSplit.partOfWord(glyphIndex, starts)

  fun partAtProgress(progress: Float, fractions: List<Float>): Int =
    AyahPartSplit.partAtProgress(progress, fractions)
}

/** One ayah laid out for Video Mode: its glyph words and the parts they fall into. */
data class VideoAyahParts(
  /** Char ranges (inclusive) of the glyph words in the ayah text. */
  val words: List<IntRange>,
  val starts: List<Int>,
  val fractions: List<Float>
) {
  val count: Int get() = starts.size
  val isSplit: Boolean get() = starts.size > 1

  /** The part holding the word that starts at or before [charIndex] in the ayah text. */
  fun partOfChar(charIndex: Int): Int {
    val word = words.indexOfLast { it.first <= charIndex }.coerceAtLeast(0)
    return ReelsAyahSplit.partOfWord(word, starts)
  }

  /** Char range (end exclusive) of part [index] in the ayah text: its first word through its last. */
  fun charRange(index: Int): IntRange? {
    if (!isSplit || index !in starts.indices || words.isEmpty()) return null
    val first = words[starts[index].coerceAtMost(words.lastIndex)]
    val lastWord = if (index + 1 < starts.size) starts[index + 1] - 1 else words.lastIndex
    val last = words[lastWord.coerceIn(0, words.lastIndex)]
    return first.first until (last.last + 1)
  }

  companion object {
    fun of(sura: Int, ayah: Int, text: String, parts: Int): VideoAyahParts {
      val words = ReelsWordTimingEngine.tokenizeUthmaniGlyphWords(sura, ayah, text)
      val lengths = words.map { it.last - it.first + 1 }
      val pauses = words.map { ReelsAyahSplit.isPauseWord(text.substring(it.first, it.last + 1)) }
      val starts = if (parts > 1) ReelsAyahSplit.partStarts(lengths, pauses, parts) else listOf(0)
      return VideoAyahParts(words, starts, ReelsAyahSplit.startFractions(lengths, starts))
    }
  }
}
