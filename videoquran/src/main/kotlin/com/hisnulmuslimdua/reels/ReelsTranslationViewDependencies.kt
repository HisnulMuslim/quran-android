package com.hisnulmuslimdua.reels

import android.content.Context
import android.graphics.Typeface
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightType
import com.quran.labs.androidquran.pages.data.madani.MadaniDataSource
import com.quran.mobile.common.ui.core.R as CoreUiR
import com.quran.mobile.feature.translationview.TranslationHighlightTypes
import com.quran.mobile.feature.translationview.TranslationViewDependencies
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings
import java.util.concurrent.ConcurrentHashMap

class ReelsTranslationViewDependencies : TranslationViewDependencies {
  private val quranInfo = QuranInfo(MadaniDataSource())
  private val typefaceCache = ConcurrentHashMap<String, Typeface>()

  @Volatile
  var onJumpToAyahHandler: ((SuraAyah) -> Unit)? = null

  @Volatile
  var onRefreshPagesHandler: (() -> Unit)? = null

  override fun currentStyleSettings(context: Context): TranslationViewStyleSettings {
    val readingTheme = ReelsPreferences.getReadingTheme(context)
    val fontAsset = ReelsPreferences.getArabicFont(context)
    val activeFiles = ReelsPreferences.getActiveTranslationFileNames(context)
    val includeTranslation =
      ReelsPreferences.getIsIncludeTranslation(context) && activeFiles.isNotEmpty()
    val wantArabic = if (!includeTranslation) true else ReelsPreferences.getWantArabicInTranslationView(context)

    val uthmaniFace = if (fontAsset == TranslationViewStyleSettings.FONT_SYSTEM) {
      Typeface.DEFAULT
    } else {
      loadAssetFont(context, fontAsset)
    }

    return TranslationViewStyleSettings(
      ayahTextSize = ReelsPreferences.getAyahTextSize(context),
      translationTextSize = ReelsPreferences.getTranslationTextSize(context),
      isNightMode = readingTheme == TranslationViewStyleSettings.THEME_NIGHT,
      readingTheme = readingTheme,
      nightModeTextBrightness = 228,
      nightModeBackgroundBrightness = 16,
      arabicFont = fontAsset,
      isIncludeTranslation = includeTranslation,
      wantArabicInTranslationView = wantArabic,
      translationLineSpacing = 1.3f,
      isArabicNames = false,
      isMadani1439 = false,
      uthmaniTypeface = uthmaniFace,
      hafsAyahNumberTypeface = loadAssetFont(context, TranslationViewStyleSettings.FONT_HAFS_BOLD),
      tafseerTypeface = loadAssetFont(context, TranslationViewStyleSettings.FONT_KITAB),
      translationTypeface = Typeface.DEFAULT,
      translationBlockStyle = if (includeTranslation) {
        ReelsPreferences.getTranslationBlockStyle(context)
      } else {
        TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC
      }
    )
  }

  override fun updateTextSizes(context: Context, ayahTextSize: Int, translationTextSize: Int) {
    ReelsPreferences.setTextSizes(context, ayahTextSize, translationTextSize)
  }

  override fun resetTextSizes(context: Context) {
    ReelsPreferences.resetTextSizes(context)
  }

  override fun getSuraName(context: Context, sura: Int, wantPrefix: Boolean): String {
    val names = context.resources.getStringArray(CoreUiR.array.sura_names)
    val rawName = names.getOrElse((sura - 1).coerceIn(0, names.lastIndex)) { "Surah $sura" }
    return if (wantPrefix && !rawName.startsWith("Surah", ignoreCase = true)) {
      "Surah $rawName"
    } else {
      rawName
    }
  }

  override fun getSuraListMetaString(context: Context, sura: Int): String {
    val index = (sura - 1).coerceIn(0, 113)
    val ayahs = quranInfo.getNumberOfAyahs(sura)
    val isMakki = MadaniDataSource().isMakkiBySuraArray.getOrElse(index) { true }
    val origin = if (isMakki) "Makki" else "Madani"
    return "$origin • $ayahs Ayahs"
  }

  override fun getPageFromSuraAyah(sura: Int, ayah: Int): Int {
    return quranInfo.getPageFromSuraAyah(sura, ayah)
  }

  override fun onJumpToAyah(context: Context, target: SuraAyah, page: Int) {
    onJumpToAyahHandler?.invoke(target)
  }

  override fun onRefreshPages(context: Context) {
    onRefreshPagesHandler?.invoke()
  }

  override fun isSelectionHighlight(type: HighlightType): Boolean {
    return type == TranslationHighlightTypes.SELECTION ||
      (type.mode == HighlightType.Mode.HIGHLIGHT && !type.isTransitionAnimated)
  }

  override fun isAudioHighlight(type: HighlightType): Boolean {
    return type == TranslationHighlightTypes.AUDIO || type.isTransitionAnimated
  }

  private fun loadAssetFont(context: Context, assetName: String): Typeface {
    return typefaceCache.getOrPut(assetName) {
      try {
        Typeface.createFromAsset(context.assets, assetName)
      } catch (_: Exception) {
        Typeface.DEFAULT
      }
    }
  }
}
