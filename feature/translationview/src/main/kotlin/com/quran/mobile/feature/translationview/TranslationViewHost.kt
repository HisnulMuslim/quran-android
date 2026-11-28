package com.quran.mobile.feature.translationview

import android.content.Context
import android.graphics.Typeface
import com.quran.data.model.SuraAyah
import com.quran.data.model.VerseRange
import com.quran.data.model.highlight.HighlightType
import com.quran.labs.androidquran.common.QuranAyahInfo
import com.quran.mobile.feature.sharestudio.AyahShareCardData
import com.quran.mobile.feature.sharestudio.AyahSlideData
import java.text.DecimalFormat
import java.util.Locale

data class TranslationViewStyleSettings(
  val ayahTextSize: Int = 22,
  val translationTextSize: Int = 16,
  val isNightMode: Boolean = false,
  val readingTheme: Int = THEME_LIGHT,
  val nightModeTextBrightness: Int = 220,
  val nightModeBackgroundBrightness: Int = 18,
  val arabicFont: String = FONT_HAFS_BOLD,
  val isIncludeTranslation: Boolean = true,
  val wantArabicInTranslationView: Boolean = true,
  val translationLineSpacing: Float = 1.25f,
  val isArabicNames: Boolean = false,
  val isMadani1439: Boolean = false,
  val uthmaniTypeface: Typeface = Typeface.DEFAULT,
  val hafsAyahNumberTypeface: Typeface = Typeface.DEFAULT,
  val tafseerTypeface: Typeface = Typeface.DEFAULT,
  val translationTypeface: Typeface = Typeface.DEFAULT,
  val translationBlockStyle: Int = BLOCK_STYLE_CLASSIC
) {
  companion object {
    const val THEME_LIGHT = 0
    const val THEME_SEPIA = 1
    const val THEME_NIGHT = 2
    const val THEME_SAGE = 3
    const val THEME_SLATE = 4

    const val FONT_HAFS_BOLD = "uthmanic_hafs_ver13.ttf"
    const val FONT_HAFS_CLASSIC = "uthmanic_hafs_ver12.otf"
    const val FONT_KITAB = "kitab.ttf"
    const val FONT_NASKH = "UthmanTN1Ver10.otf"
    const val FONT_SYSTEM = "system"

    const val BLOCK_STYLE_CLASSIC = 0
    const val BLOCK_STYLE_BANDS = 1
    const val BLOCK_STYLE_CARDS = 2
    const val BLOCK_STYLE_LEFT_ACCENT = 3
  }
}

object TranslationHighlightTypes {
  @JvmField
  val SELECTION = HighlightType(
    1,
    android.R.color.transparent,
    HighlightType.Mode.HIGHLIGHT,
    isSingle = true
  )

  @JvmField
  val AUDIO = HighlightType(
    2,
    android.R.color.transparent,
    HighlightType.Mode.HIGHLIGHT,
    isSingle = true,
    isTransitionAnimated = true
  )
}

interface TranslationSelectionController {
  fun onScrollChanged(y: Float) {}
  fun onVisibleAyahChanged(suraAyah: SuraAyah) {}
  fun onBottomStateChanged(isAtBottom: Boolean) {}
  fun handleSingleTap(suraAyah: SuraAyah)
  fun handleAyahRange(start: SuraAyah, end: SuraAyah)
  fun endAyahMode()
}

interface TranslationViewDependencies {
  fun currentStyleSettings(context: Context): TranslationViewStyleSettings
  fun updateTextSizes(context: Context, ayahTextSize: Int, translationTextSize: Int)
  fun resetTextSizes(context: Context)
  fun getSuraName(context: Context, sura: Int, wantPrefix: Boolean): String
  fun getSuraListMetaString(context: Context, sura: Int): String
  fun getPageFromSuraAyah(sura: Int, ayah: Int): Int
  fun onJumpToAyah(context: Context, target: SuraAyah, page: Int)
  fun onRefreshPages(context: Context)
  fun isSelectionHighlight(type: HighlightType): Boolean
  fun isAudioHighlight(type: HighlightType): Boolean
}

interface TranslationViewHost {
  val translationViewDependencies: TranslationViewDependencies
}

object TranslationViewHostProvider {
  fun resolve(context: Context): TranslationViewDependencies {
    val app = context.applicationContext
    if (app is TranslationViewHost) {
      return app.translationViewDependencies
    }
    return DefaultTranslationViewDependencies
  }

  private object DefaultTranslationViewDependencies : TranslationViewDependencies {
    override fun currentStyleSettings(context: Context): TranslationViewStyleSettings =
      TranslationViewStyleSettings(
        uthmaniTypeface = loadAssetFont(context, TranslationViewStyleSettings.FONT_HAFS_BOLD),
        hafsAyahNumberTypeface = loadAssetFont(context, TranslationViewStyleSettings.FONT_HAFS_BOLD),
        tafseerTypeface = loadAssetFont(context, TranslationViewStyleSettings.FONT_KITAB)
      )

    override fun updateTextSizes(context: Context, ayahTextSize: Int, translationTextSize: Int) {}
    override fun resetTextSizes(context: Context) {}
    override fun getSuraName(context: Context, sura: Int, wantPrefix: Boolean): String = "Surah $sura"
    override fun getSuraListMetaString(context: Context, sura: Int): String = ""
    override fun getPageFromSuraAyah(sura: Int, ayah: Int): Int = 0
    override fun onJumpToAyah(context: Context, target: SuraAyah, page: Int) {}
    override fun onRefreshPages(context: Context) {}
    override fun isSelectionHighlight(type: HighlightType): Boolean =
      type.mode == HighlightType.Mode.HIGHLIGHT && !type.isTransitionAnimated

    override fun isAudioHighlight(type: HighlightType): Boolean = type.isTransitionAnimated

    private fun loadAssetFont(context: Context, asset: String): Typeface {
      return try {
        Typeface.createFromAsset(context.assets, asset)
      } catch (_: Exception) {
        Typeface.DEFAULT
      }
    }
  }
}

object ArabicBasmallahHelper {
  const val AR_BASMALLAH: String = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"
  const val AR_BASMALLAH_IN_TEXT: String = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَـٰنِ ٱلرَّحِیمِ"

  @JvmStatic
  fun getAyahWithoutBasmallah(sura: Int, ayah: Int, ayahText: String): String {
    if (ayah == 1 && sura != 9 && sura != 1) {
      if (ayahText.startsWith(AR_BASMALLAH_IN_TEXT)) {
        return ayahText.substring(AR_BASMALLAH_IN_TEXT.length + 1)
      } else if (ayahText.startsWith(AR_BASMALLAH)) {
        return ayahText.substring(AR_BASMALLAH.length + 1)
      }
    }
    return ayahText
  }

  @JvmStatic
  fun formatLocalizedNumber(number: Int, isArabicNames: Boolean): String {
    val locale = if (isArabicNames) Locale("ar") else Locale.getDefault()
    return DecimalFormat.getIntegerInstance(locale).format(number)
  }
}

object TranslationCardDataBuilder {
  private val footnoteRegex = "\\[\\[(.+?)]]".toRegex(RegexOption.DOT_MATCHES_ALL)

  fun buildAyahShareCardData(
    context: Context,
    verses: List<QuranAyahInfo>,
    verseRange: VerseRange,
    isKannada: Boolean = context.resources.configuration.locales[0]?.language == "kn",
    suraNameProvider: (Int) -> String = { sura ->
      TranslationViewHostProvider.resolve(context).getSuraName(context, sura, true)
    }
  ): AyahShareCardData {
    val footnotes = mutableListOf<String>()
    val arabicBuilder = StringBuilder()
    val translationBuilder = StringBuilder()
    val ayahSlides = mutableListOf<AyahSlideData>()

    verses.forEach { ayahInfo ->
      val slideArabic = ayahInfo.arabicText?.let { rawArabic ->
        val cleaned = ArabicBasmallahHelper.getAyahWithoutBasmallah(
          ayahInfo.sura,
          ayahInfo.ayah,
          rawArabic.trim()
        )
        if (cleaned.isNotBlank()) {
          "$cleaned\u00A0${toArabicIndicDigits(ayahInfo.ayah)}"
        } else {
          ""
        }
      }.orEmpty()

      if (slideArabic.isNotEmpty()) {
        if (arabicBuilder.isNotEmpty()) arabicBuilder.append(" ")
        arabicBuilder.append(slideArabic)
      }

      val slideFootnotes = mutableListOf<String>()
      val slideTranslationBuilder = StringBuilder()
      ayahInfo.texts.forEach { translation ->
        val text = translation.text
        if (text.isNotEmpty()) {
          val processedText = footnoteRegex.replace(text) { match ->
            val note = match.groupValues[1].trim()
            footnotes.add(note)
            "[${footnotes.size}]"
          }
          if (translationBuilder.isNotEmpty()) translationBuilder.append("\n")
          translationBuilder.append(processedText.trim())

          val slideProcessedText = footnoteRegex.replace(text) { match ->
            val note = match.groupValues[1].trim()
            slideFootnotes.add(note)
            "[${slideFootnotes.size}]"
          }
          if (slideTranslationBuilder.isNotEmpty()) slideTranslationBuilder.append("\n")
          slideTranslationBuilder.append(slideProcessedText.trim())
        }
      }

      ayahSlides.add(
        AyahSlideData(
          sura = ayahInfo.sura,
          ayah = ayahInfo.ayah,
          referenceText = "${suraNameProvider(ayahInfo.sura)}: ${ayahInfo.ayah}",
          arabicText = slideArabic,
          translationText = slideTranslationBuilder.toString(),
          footnotes = slideFootnotes
        )
      )
    }

    val reference = buildString {
      append(suraNameProvider(verseRange.startSura))
      append(": ")
      append(verseRange.startAyah)
      if (verseRange.versesInRange > 1) {
        if (verseRange.startSura != verseRange.endingSura) {
          append(" - ")
          append(suraNameProvider(verseRange.endingSura))
          append(": ")
        } else {
          append("-")
        }
        append(verseRange.endingAyah)
      }
    }

    return AyahShareCardData(
      referenceText = reference,
      arabicText = arabicBuilder.toString(),
      translationText = translationBuilder.toString(),
      footnotes = footnotes,
      isKannada = isKannada,
      startSura = verseRange.startSura,
      startAyah = verseRange.startAyah,
      endSura = verseRange.endingSura,
      endAyah = verseRange.endingAyah,
      ayahSlides = ayahSlides
    )
  }

  private fun toArabicIndicDigits(number: Int): String {
    val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return number.toString().map { ch ->
      if (ch in '0'..'9') digits[ch - '0'] else ch
    }.joinToString("")
  }
}
