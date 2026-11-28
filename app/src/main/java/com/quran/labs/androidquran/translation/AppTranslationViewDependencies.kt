package com.quran.labs.androidquran.translation

import android.content.Context
import android.content.Intent
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightType
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.ui.PagerActivity
import com.quran.labs.androidquran.ui.helpers.HighlightTypes
import com.quran.labs.androidquran.ui.util.TypefaceManager
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.di.qualifier.ApplicationContext
import com.quran.mobile.feature.translationview.TranslationHighlightTypes
import com.quran.mobile.feature.translationview.TranslationViewDependencies
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppTranslationViewDependencies @Inject constructor(
  @ApplicationContext private val appContext: Context,
  private val quranDisplayData: QuranDisplayData
) : TranslationViewDependencies {

  override fun currentStyleSettings(context: Context): TranslationViewStyleSettings {
    val settings = QuranSettings.getInstance(context)
    return TranslationViewStyleSettings(
      ayahTextSize = settings.ayahTextSize,
      translationTextSize = settings.translationTextSize,
      isNightMode = settings.isNightMode,
      readingTheme = settings.readingTheme,
      nightModeTextBrightness = settings.nightModeTextBrightness,
      nightModeBackgroundBrightness = settings.nightModeBackgroundBrightness,
      arabicFont = settings.arabicFont,
      isIncludeTranslation = settings.isIncludeTranslation,
      wantArabicInTranslationView = settings.wantArabicInTranslationView(),
      translationLineSpacing = settings.translationLineSpacing,
      isArabicNames = settings.isArabicNames,
      isMadani1439 = settings.pageType?.contains("1439") == true,
      uthmaniTypeface = TypefaceManager.getUthmaniTypeface(context),
      hafsAyahNumberTypeface = TypefaceManager.getHafsAyahNumberTypeface(context),
      tafseerTypeface = TypefaceManager.getTafseerTypeface(context),
      translationTypeface = TypefaceManager.getTranslationTypeface(context)
    )
  }

  override fun updateTextSizes(context: Context, ayahTextSize: Int, translationTextSize: Int) {
    val settings = QuranSettings.getInstance(context)
    settings.setAyahTextSize(ayahTextSize)
    settings.setTranslationTextSize(translationTextSize)
  }

  override fun resetTextSizes(context: Context) {
    val settings = QuranSettings.getInstance(context)
    settings.setAyahTextSize(Constants.DEFAULT_TEXT_SIZE)
    settings.setTranslationTextSize(Constants.DEFAULT_TRANSLATION_TEXT_SIZE)
  }

  override fun getSuraName(context: Context, sura: Int, wantPrefix: Boolean): String =
    quranDisplayData.getSuraName(context, sura, wantPrefix)

  override fun getSuraListMetaString(context: Context, sura: Int): String =
    quranDisplayData.getSuraListMetaString(context, sura)

  override fun getPageFromSuraAyah(sura: Int, ayah: Int): Int =
    quranDisplayData.getPageFromSuraAyah(sura, ayah)

  override fun onJumpToAyah(context: Context, target: SuraAyah, page: Int) {
    val intent = Intent(context, PagerActivity::class.java).apply {
      putExtra("page", page)
      putExtra(PagerActivity.EXTRA_HIGHLIGHT_SURA, target.sura)
      putExtra(PagerActivity.EXTRA_HIGHLIGHT_AYAH, target.ayah)
    }
    context.startActivity(intent)
  }

  override fun onRefreshPages(context: Context) {
    (context as? PagerActivity)?.refreshQuranPages()
  }

  override fun isSelectionHighlight(type: HighlightType): Boolean =
    type == HighlightTypes.SELECTION || type == TranslationHighlightTypes.SELECTION

  override fun isAudioHighlight(type: HighlightType): Boolean =
    type == HighlightTypes.AUDIO || type == TranslationHighlightTypes.AUDIO
}
