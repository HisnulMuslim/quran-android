package com.quran.labs.androidquran.share

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import androidx.preference.PreferenceManager
import com.quran.data.core.QuranInfo
import com.quran.data.model.QuranText
import com.quran.data.model.SuraAyah
import com.quran.data.model.SuraAyahIterator
import com.quran.data.model.VerseRange
import com.quran.data.pageinfo.mapper.IdentityAyahMapper
import com.quran.labs.androidquran.BuildConfig
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.QuranAyahInfo
import com.quran.labs.androidquran.common.TranslationMetadata
import com.quran.labs.androidquran.common.audio.repository.CurrentQariManager
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.database.SuraTimingDatabaseHandler
import com.quran.labs.androidquran.database.TranslationsDBAdapter
import com.quran.labs.androidquran.model.translation.TranslationModel
import com.quran.labs.androidquran.ui.util.TypefaceManager
import com.quran.labs.androidquran.util.AudioUtils
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.labs.androidquran.util.TranslationUtil
import com.quran.mobile.di.qualifier.ApplicationContext
import com.quran.mobile.feature.sharestudio.AyahShareCardData
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import com.quran.mobile.feature.sharestudio.ShareStudioSurah
import com.quran.mobile.feature.translationview.TranslationCardDataBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppShareStudioDependencies @Inject constructor(
  @ApplicationContext private val appContext: Context,
  private val audioUtils: AudioUtils,
  private val quranFileUtils: QuranFileUtils,
  private val currentQariManager: CurrentQariManager,
  private val quranInfo: QuranInfo,
  private val quranDisplayData: QuranDisplayData,
  private val translationsDBAdapter: TranslationsDBAdapter,
  override val okHttpClient: OkHttpClient
) : ShareStudioDependencies {

  private val translationUtil by lazy { TranslationUtil(quranInfo) }
  private val translationModel by lazy {
    TranslationModel(appContext, quranFileUtils, IdentityAyahMapper())
  }

  override val fileProviderAuthority: String
    get() = appContext.getString(R.string.file_authority)

  override val useDebugBackgroundCatalog: Boolean = BuildConfig.DEBUG

  override val brandIconResId: Int = R.mipmap.icon
  override val brandDisplayName: String
    get() = appContext.getString(R.string.app_name)

  override fun getAvailableQaris(): List<ShareStudioQari> {
    return audioUtils.getQariList(appContext).map { qari ->
      val localDirPath = audioUtils.getLocalQariUrl(qari)
        ?: appContext.cacheDir.resolve("share_audio/${qari.path}").absolutePath + File.separator
      val dbName = qari.databaseName
      ShareStudioQari(
        id = qari.id,
        name = qari.name,
        url = audioUtils.getQariUrl(qari),
        localDirPath = localDirPath,
        isGapless = qari.isGapless,
        databaseName = dbName,
        databasePath = audioUtils.getQariDatabasePathIfGapless(qari),
        gaplessDatabaseZipUrl = qari.databaseZipUrl ?: dbName?.let {
          quranFileUtils.gaplessDatabaseRootUrl + it + AudioUtils.ZIP_EXTENSION
        }
      )
    }
  }

  override fun getDefaultQariId(): Int = currentQariManager.currentQariId()

  override fun clearTimingDatabaseCache(dbPath: String) {
    SuraTimingDatabaseHandler.clearDatabaseHandlerIfExists(dbPath)
  }

  override fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>? {
    val handler = SuraTimingDatabaseHandler.getDatabaseHandler(dbPath)
    val cursor = handler.getAyahTimings(sura) ?: return null
    val rows = mutableListOf<Pair<Int, Long>>()
    cursor.use { c ->
      while (c.moveToNext()) {
        rows.add(c.getInt(1) to c.getLong(2))
      }
    }
    return rows.takeIf { it.isNotEmpty() }
  }

  override fun getSurahAyahCount(sura: Int): Int {
    return if (sura in 1..114) quranInfo.getNumberOfAyahs(sura) else 0
  }

  override fun getSurahCatalog(): List<ShareStudioSurah> {
    return (1..114).map { sura ->
      ShareStudioSurah(
        number = sura,
        name = quranDisplayData.getSuraName(appContext, sura, false),
        ayahCount = quranInfo.getNumberOfAyahs(sura)
      )
    }
  }

  override suspend fun loadAyahRangeCardData(
    context: Context,
    sura: Int,
    startAyah: Int,
    endAyah: Int
  ): AyahShareCardData? = withContext(Dispatchers.IO) {
    if (sura !in 1..114 || !quranFileUtils.hasArabicSearchDatabase()) {
      return@withContext null
    }
    val maxAyah = quranInfo.getNumberOfAyahs(sura).coerceAtLeast(1)
    val safeStart = startAyah.coerceIn(1, maxAyah)
    val safeEnd = endAyah.coerceIn(safeStart, maxAyah)
    val verseRange = VerseRange(sura, safeStart, sura, safeEnd, safeEnd - safeStart + 1)

    val arabicTexts = runCatching {
      translationModel.getArabicFromDatabase(verseRange)
    }.getOrDefault(emptyList())
    if (arabicTexts.isEmpty()) {
      return@withContext null
    }

    val allTranslations = runCatching {
      translationsDBAdapter.getTranslations().first().sortedBy { it.displayOrder }
    }.getOrDefault(emptyList())
    val activeFileNames = QuranSettings.getInstance(context).activeTranslations
    val orderedTranslations = if (activeFileNames.isNotEmpty()) {
      allTranslations.filter { it.filename in activeFileNames }
    } else {
      allTranslations
    }

    val translationTexts = orderedTranslations.map { translation ->
      val raw = runCatching {
        translationModel.getTranslationFromDatabase(verseRange, translation.filename)
      }.getOrDefault(emptyList())
      ensureProperTranslations(verseRange, raw)
    }

    val verses = ArrayList<QuranAyahInfo>(arabicTexts.size)
    for (i in arabicTexts.indices) {
      val arabic = arabicTexts[i]
      val ayahTranslations = translationTexts.mapIndexed { index, list ->
        val translation = orderedTranslations.getOrNull(index)
        val minVersion = translation?.minimumVersion ?: 0
        val translationId = translation?.id?.toInt() ?: -1
        val text = list.getOrNull(i) ?: QuranText(arabic.sura, arabic.ayah, "")
        if (minVersion >= TranslationUtil.MINIMUM_PROCESSING_VERSION) {
          translationUtil.parseTranslationText(text, translationId)
        } else {
          TranslationMetadata(arabic.sura, arabic.ayah, text.text, translationId)
        }
      }
      verses.add(
        QuranAyahInfo(
          arabic.sura,
          arabic.ayah,
          arabic.text,
          ayahTranslations,
          quranInfo.getAyahId(arabic.sura, arabic.ayah)
        )
      )
    }

    TranslationCardDataBuilder.buildAyahShareCardData(
      context = context,
      verses = verses,
      verseRange = verseRange,
      suraNameProvider = { s -> quranDisplayData.getSuraName(context, s, true) }
    )
  }

  private fun ensureProperTranslations(
    verseRange: VerseRange,
    inputTexts: List<QuranText>
  ): List<QuranText> {
    val expectedVerses = verseRange.versesInRange
    val texts = inputTexts.toMutableList()
    if (texts.isEmpty() || texts.size == expectedVerses) {
      return texts
    }
    val iterator = SuraAyahIterator(
      quranInfo,
      SuraAyah(verseRange.startSura, verseRange.startAyah),
      SuraAyah(verseRange.endingSura, verseRange.endingAyah)
    )
    var i = 0
    while (iterator.next()) {
      val item = texts.getOrNull(i)
      if (item == null || item.sura != iterator.sura || item.ayah != iterator.ayah) {
        texts.add(i, QuranText(iterator.sura, iterator.ayah, ""))
      }
      i++
    }
    return texts
  }

  override fun loadUthmaniFallbackTypeface(context: Context): Typeface =
    TypefaceManager.getUthmaniTypeface(context)

  override fun loadHafsAyahNumberTypeface(context: Context): Typeface =
    TypefaceManager.getHafsAyahNumberTypeface(context)

  override fun loadTafseerFallbackTypeface(context: Context): Typeface =
    TypefaceManager.getTafseerTypeface(context)

  override fun refreshLocale(activity: Activity) {
    (appContext as? QuranApplication)?.refreshLocale(activity, false)
  }

  override fun isDarkTheme(context: Context): Boolean {
    val prefTheme = PreferenceManager.getDefaultSharedPreferences(context)
      .getString(Constants.PREF_APP_THEME, "dark")
    return when (prefTheme) {
      "dark" -> true
      "light" -> false
      else -> {
        val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        nightFlags == Configuration.UI_MODE_NIGHT_YES
      }
    }
  }
}
