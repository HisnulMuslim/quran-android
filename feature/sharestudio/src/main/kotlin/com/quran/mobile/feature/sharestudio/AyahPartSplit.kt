package com.quran.mobile.feature.sharestudio

/**
 * Long ayahs in parts, shared by the Studio's video slides and Video Quran's Video Mode (iOS
 * AyahPartSplit in QuranViewFeature). An ayah whose Arabic does not fit is cut into balanced parts,
 * preferring the waqf (pause) marks where the meaning breaks and reciters stop. Keep in step with iOS.
 */
object AyahPartSplit {
  /** A part never has fewer words than this, so no part is a lone word. */
  const val MIN_WORDS_PER_PART = 3

  /** Waqf marks (U+06D6…U+06DB: ۖ ۗ ۘ ۙ ۚ ۛ) attached to a word mean a pause after it. */
  fun isPauseWord(word: CharSequence): Boolean = word.any { it.code in 0x06D6..0x06DB }

  /** How many parts an ayah needs: its Arabic height over the height one part may take. */
  fun partCount(arabicHeight: Float, room: Float): Int {
    if (room <= 40f || arabicHeight <= room) return 1
    return kotlin.math.ceil(arabicHeight / room).toInt()
  }

  /**
   * Parts needed for an ayah measured at its display size: none when Arabic and translation fit
   * [room]. The translation shows with the last part; when it is short every part leaves it room,
   * else a part may take 85% of the room and the last one scrolls or shrinks.
   */
  fun partCount(arabicHeight: Float, translationHeight: Float, room: Float): Int {
    if (arabicHeight + translationHeight <= room) return 1
    val perPart = if (translationHeight <= room * 0.45f) room - translationHeight else room * 0.85f
    return partCount(arabicHeight, perPart)
  }

  /**
   * Start word (0-based) of each of [requested] balanced parts; `[0]` when one part is asked for.
   * Each break goes to the pause mark nearest its balanced position (within 30% of a part), else to
   * the nearest word.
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

  /** The part holding word [wordIndex] (0-based). */
  fun partOfWord(wordIndex: Int, starts: List<Int>): Int =
    starts.indexOfLast { it <= wordIndex }.coerceAtLeast(0)

  /** The part being recited [progress] (0…1) of the way through the ayah's audio. */
  fun partAtProgress(progress: Float, fractions: List<Float>): Int =
    fractions.indexOfLast { it <= progress + 0.0001f }.coerceAtLeast(0)

  /** Whitespace-separated words of [text] as char ranges (inclusive). */
  fun words(text: CharSequence): List<IntRange> {
    val out = ArrayList<IntRange>()
    var i = 0
    while (i < text.length) {
      while (i < text.length && text[i].isWhitespace()) i++
      if (i >= text.length) break
      val start = i
      while (i < text.length && !text[i].isWhitespace()) i++
      out += start until i
    }
    return out
  }

  /**
   * Char ranges (end exclusive) of [parts] balanced parts of [text], split between words; the
   * last part runs to the end of the text (an ayah-number ornament stays with it).
   */
  fun partRanges(text: String, parts: Int): List<IntRange> {
    val words = words(text)
    if (parts <= 1 || words.isEmpty()) return listOf(0 until text.length)
    val starts = partStarts(
      wordLengths = words.map { it.last - it.first + 1 },
      pauseAfter = words.map { isPauseWord(text.subSequence(it.first, it.last + 1)) },
      requested = parts
    )
    return starts.mapIndexed { index, start ->
      val first = if (index == 0) 0 else words[start].first
      val end = if (index + 1 < starts.size) words[starts[index + 1] - 1].last + 1 else text.length
      first until end
    }
  }
}
