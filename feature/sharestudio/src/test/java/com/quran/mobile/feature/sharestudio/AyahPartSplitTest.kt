package com.quran.mobile.feature.sharestudio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class AyahPartSplitTest {

  private lateinit var context: Context

  /** Twelve five-letter words: word k (1-based) spans chars (k-1)*6 .. (k-1)*6+4. */
  private val text = List(12) { "abcde" }.joinToString(" ")

  private val card = AyahShareCardData(
    referenceText = "Al-Baqarah 282",
    arabicText = text,
    translationText = "The translation",
    footnotes = listOf("a note"),
    startSura = 2,
    startAyah = 282,
    endSura = 2,
    endAyah = 282
  )

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    ShareStudioHostProvider.setTestDependencies(object : ShareStudioDependencies {
      override val okHttpClient = okhttp3.OkHttpClient()
      override val fileProviderAuthority = "com.test.fp"
      override val useDebugBackgroundCatalog = false
      override fun getAvailableQaris(): List<ShareStudioQari> = emptyList()
      override fun getDefaultQariId(): Int = 7
      override fun clearTimingDatabaseCache(dbPath: String) {}
      override fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>? = null
      override fun supportsWordHighlight(qariId: Int): Boolean = qariId == 7
      override fun queryAyahWordHighlightSpans(
        qariId: Int,
        sura: Int,
        ayah: Int,
        arabicText: String
      ): List<StudioWordTimingSpan> {
        if (qariId != 7) return emptyList()
        return (1..12).map { k ->
          val start = 1000L + (k - 1) * 100L
          StudioWordTimingSpan(k, start, start + 90L, listOf(((k - 1) * 6)..((k - 1) * 6 + 4)))
        }
      }
    })
  }

  @Test
  fun `part ranges cover the text between words`() {
    val ranges = AyahPartSplit.partRanges(text, 3)
    assertThat(ranges).containsExactly(0 until 23, 24 until 47, 48 until 71).inOrder()
    assertThat(AyahPartSplit.partRanges(text, 1)).containsExactly(0 until 71)
  }

  @Test
  fun `part count leaves room for the translation`() {
    assertThat(AyahPartSplit.partCount(arabicHeight = 300f, translationHeight = 100f, room = 500f)).isEqualTo(1)
    // Short translation: each part leaves it room (500 - 100 = 400 per part).
    assertThat(AyahPartSplit.partCount(arabicHeight = 900f, translationHeight = 100f, room = 500f)).isEqualTo(3)
    // Long translation: parts take 85% of the room.
    assertThat(AyahPartSplit.partCount(arabicHeight = 800f, translationHeight = 400f, room = 500f)).isEqualTo(2)
  }

  @Test
  fun `split single ayah follows word timings`() {
    val plans = AyahVideoExporter(context).buildExportSlidePlans(
      resolvedCues = listOf(AyahVideoExporter.AyahAudioCue(2, 282, 0L, 1200L, audioStartMs = 1000L)),
      cardData = card,
      isKannada = false,
      syncMultiAyahSlides = false,
      highlightWords = false,
      qariId = 7,
      splitLongAyahs = true,
      partCountFor = { 3 }
    )
    assertThat(plans.map { it.startMs to it.endMs }).containsExactly(0L to 400L, 400L to 800L, 800L to 1200L).inOrder()
    assertThat(plans.map { it.partIndex }).containsExactly(0, 1, 2).inOrder()
    assertThat(plans.map { it.transitionGroupId }.toSet()).hasSize(3)
    assertThat(plans[0].slideCardData.arabicText).isEqualTo(text.substring(0, 23))
    assertThat(plans[0].slideCardData.translationText).isEmpty()
    assertThat(plans[0].slideCardData.footnotes).isEmpty()
    assertThat(plans[0].slideCardData.referenceText).isEqualTo("Al-Baqarah 282 · 1/3")
    assertThat(plans[2].slideCardData.translationText).isEqualTo("The translation")
    assertThat(plans[2].slideCardData.footnotes).containsExactly("a note")
  }

  @Test
  fun `split highlights are relative to the part`() {
    val plans = AyahVideoExporter(context).buildExportSlidePlans(
      resolvedCues = listOf(AyahVideoExporter.AyahAudioCue(2, 282, 0L, 1200L, audioStartMs = 1000L)),
      cardData = card,
      isKannada = false,
      syncMultiAyahSlides = false,
      highlightWords = true,
      qariId = 7,
      splitLongAyahs = true,
      partCountFor = { 3 }
    )
    // Word 5 (chars 24..28) opens part 2 at 400 ms, highlighted at its start.
    val word5 = plans.first { it.startMs == 400L }
    assertThat(word5.partIndex).isEqualTo(1)
    assertThat(word5.highlightCharRanges).containsExactly(0..4)
    assertThat(plans.all { p -> p.highlightCharRanges.all { it.last < p.slideCardData.arabicText.length } }).isTrue()
  }

  @Test
  fun `split without word timings uses the text share`() {
    val plans = AyahVideoExporter(context).buildExportSlidePlans(
      resolvedCues = listOf(AyahVideoExporter.AyahAudioCue(2, 282, 0L, 1200L, audioStartMs = 1000L)),
      cardData = card,
      isKannada = false,
      syncMultiAyahSlides = false,
      highlightWords = false,
      qariId = 8,
      splitLongAyahs = true,
      partCountFor = { 3 }
    )
    assertThat(plans.map { it.startMs }).containsExactly(0L, 1200L * 24 / 71, 1200L * 48 / 71).inOrder()
  }

  @Test
  fun `no split when it fits or is off`() {
    val exporter = AyahVideoExporter(context)
    val cues = listOf(AyahVideoExporter.AyahAudioCue(2, 282, 0L, 1200L, audioStartMs = 1000L))
    val fits = exporter.buildExportSlidePlans(cues, card, false, false, false, 7, splitLongAyahs = true, partCountFor = { 1 })
    assertThat(fits.map { it.partCount }.toSet()).containsExactly(1)
    val off = exporter.buildExportSlidePlans(cues, card, false, false, false, 7, splitLongAyahs = false, partCountFor = { 3 })
    assertThat(off).hasSize(1)
    assertThat(off.single().slideCardData).isSameInstanceAs(card)
  }
}
