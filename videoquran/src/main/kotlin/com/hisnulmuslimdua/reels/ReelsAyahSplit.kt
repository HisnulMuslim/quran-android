package com.hisnulmuslimdua.reels

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color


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
 * Video Mode: long ayahs in parts (iOS VQAyahSplit). An ayah whose measured Arabic does not fit the
 * stage is cut into balanced parts, preferring the waqf (pause) marks where the meaning breaks and
 * reciters stop. The part on screen follows the recitation: exactly through word timings when the
 * reciter has them, else by how far the ayah's audio has played.
 */
object ReelsAyahSplit {
  /** A part never has fewer words than this, so no part is a lone word. */
  const val MIN_WORDS_PER_PART = 3

  /** Waqf marks (U+06D6…U+06DB: ۖ ۗ ۘ ۙ ۚ ۛ) attached to a word mean a pause after it. */
  fun isPauseWord(word: CharSequence): Boolean = word.any { it.code in 0x06D6..0x06DB }

  /** How many parts an ayah needs: its measured Arabic height over the height one part may take. */
  fun partCount(arabicHeight: Float, room: Float): Int {
    if (room <= 40f || arabicHeight <= room) return 1
    return kotlin.math.ceil(arabicHeight / room).toInt()
  }

  /**
   * Start word (0-based) of each of [requested] balanced parts; `[0]` when one part is asked for.
   * Each break goes to the pause mark nearest its balanced position (within 30% of a part), else to
   * the nearest word. Pure and shared with iOS (`VQAyahSplit.partStarts`): keep the two in step.
   */
  fun partStarts(wordLengths: List<Int>, pauseAfter: List<Boolean>, requested: Int): List<Int> {
    val count = wordLengths.size
    val parts = minOf(requested, count / MIN_WORDS_PER_PART)
    if (parts <= 1) return listOf(0)
    val cumulative = IntArray(count) // characters up to the end of word i, with the spaces between
    var running = 0
    wordLengths.forEachIndexed { i, length ->
      running += length + if (i == 0) 0 else 1
      cumulative[i] = running
    }
    val target = running.toDouble() / parts
    val starts = mutableListOf(0)
    for (k in 1 until parts) {
      val wanted = target * k
      val remainingParts = parts - k
      // A break after word i starts the next part at i + 1.
      val candidates = (0 until count - 1).filter { i ->
        i + 1 - starts.last() >= MIN_WORDS_PER_PART && count - (i + 1) >= MIN_WORDS_PER_PART * remainingParts
      }
      if (candidates.isEmpty()) break
      fun distance(i: Int) = kotlin.math.abs(cumulative[i] - wanted)
      val pause = candidates
        .filter { pauseAfter.getOrElse(it) { false } && distance(it) <= target * 0.3 }
        .minByOrNull(::distance)
      val best = pause ?: candidates.minBy(::distance)
      starts += best + 1
    }
    return starts
  }

  /** Fraction of the ayah's text before each part, for following audio without word timings. */
  fun startFractions(wordLengths: List<Int>, starts: List<Int>): List<Float> {
    val total = maxOf(1, wordLengths.sum()).toFloat()
    return starts.map { start -> wordLengths.take(start).sum() / total }
  }

  /** The part holding word [glyphIndex] (0-based). */
  fun partOfWord(glyphIndex: Int, starts: List<Int>): Int =
    starts.indexOfLast { it <= glyphIndex }.coerceAtLeast(0)

  /** The part being recited [progress] (0…1) of the way through the ayah's audio. */
  fun partAtProgress(progress: Float, fractions: List<Float>): Int =
    fractions.indexOfLast { it <= progress + 0.0001f }.coerceAtLeast(0)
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
