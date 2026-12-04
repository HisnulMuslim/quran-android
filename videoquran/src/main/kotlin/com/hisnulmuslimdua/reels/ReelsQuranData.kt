package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.res.Configuration
import android.database.DefaultDatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import java.util.Locale

import com.quran.common.search.SearchTextUtil
import com.quran.data.core.QuranConstants
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.data.model.VerseRange
import com.quran.labs.androidquran.common.QuranAyahInfo
import com.quran.labs.androidquran.common.TranslationMetadata
import com.quran.labs.androidquran.pages.data.madani.MadaniDataSource
import com.quran.mobile.common.ui.core.R as CoreUiR
import com.quran.mobile.feature.sharestudio.AyahShareCardData
import com.quran.mobile.feature.sharestudio.AyahSlideData
import com.quran.mobile.feature.translationview.ArabicBasmallahHelper
import com.quran.mobile.feature.translationview.TranslationCardDataBuilder
import com.quran.mobile.translation.model.LocalTranslation
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

data class ReelsSurahInfo(
  val number: Int,
  val name: String,
  val meaningName: String,
  val ayahCount: Int,
  val isMakki: Boolean,
  val arabicName: String = ""
)

sealed interface ReelsIndexEntry {
  val key: String

  data class JuzHeader(
    val juzNumber: Int,
    val startPage: Int,
    val startSura: Int,
    val startAyah: Int,
    val startSurahName: String
  ) : ReelsIndexEntry {
    override val key: String = "juz_hdr_$juzNumber"
  }

  data class SurahItem(
    val surah: ReelsSurahInfo,
    val startPage: Int,
    val startJuz: Int
  ) : ReelsIndexEntry {
    override val key: String = "sura_${surah.number}"
  }
}

data class ReelsAyahItem(
  val sura: Int,
  val ayah: Int,
  val arabicText: String
)

data class ReelsQuickPick(
  val title: String,
  val subtitle: String,
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int,
  val arabicSnippet: String = ""
)

data class ReelsSurahVersesResult(
  val translations: Array<LocalTranslation>,
  val items: List<ReelsTranslationItem>,
  val verses: List<QuranAyahInfo>
)

object ReelsQuranRepository {
  private const val ARABIC_DB_ASSET = "quran.ar.uthmani.v2.db"
  private val assetExtractLocks = ConcurrentHashMap<String, Any>()
  private val madaniDataSource = MadaniDataSource()
  val quranInfo = QuranInfo(madaniDataSource)

  private val footnoteRegex = """\[\[[\s\S]*?]]""".toRegex()
  private val inlineFootnoteNumberRegex = """\s*\[\d+]""".toRegex()
  private val multiSpaceRegex = """ {2,}""".toRegex()
  private val ayahLinkRegex = """\((\d+):(\d+)\)""".toRegex()

  fun stripInlineFootnoteMarkers(text: String): String {
    if (text.isBlank()) return text
    return footnoteRegex.replace(text, "")
      .let { inlineFootnoteNumberRegex.replace(it, "") }
      .replace(multiSpaceRegex, " ")
      .trim()
  }

  val quickPicks: List<ReelsQuickPick> = listOf(
    ReelsQuickPick(
      "Al-Fatihah",
      "1:1–7 • The Opening",
      1,
      1,
      7,
      "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
    ),
    ReelsQuickPick(
      "Ayat al-Kursi",
      "2:255 • Al-Baqarah",
      2,
      255,
      255,
      "ٱللَّهُ لَا إِلَـٰهَ إِلَّا هُوَ ٱلْحَىُّ ٱلْقَيُّومُ"
    ),
    ReelsQuickPick(
      "Al-Kahf Opening",
      "18:1–10 • Friday Reminder",
      18,
      1,
      10,
      "ٱلْحَمْدُ لِلَّهِ ٱلَّذِى أَنزَلَ عَلَىٰ عَبْدِهِ ٱلْكِتَـٰبَ"
    ),
    ReelsQuickPick(
      "Ar-Rahman",
      "55:1–13 • Most Merciful",
      55,
      1,
      13,
      "ٱلرَّحْمَـٰنُ ۝ عَلَّمَ ٱلْقُرْءَانَ"
    ),
    ReelsQuickPick(
      "Al-Ikhlas",
      "112:1–4 • Pure Tawheed",
      112,
      1,
      4,
      "قُلْ هُوَ ٱللَّهُ أَحَدٌ ۝ ٱللَّهُ ٱلصَّمَدُ"
    )
  )

  fun loadSurahList(context: Context): List<ReelsSurahInfo> {
    val names = context.resources.getStringArray(CoreUiR.array.sura_names)
    val meanings = context.resources.getStringArray(CoreUiR.array.sura_names_translation)
    val arabicNames = runCatching {
      val arConfig = Configuration(context.resources.configuration).apply {
        setLocale(Locale("ar"))
      }
      context.createConfigurationContext(arConfig).resources.getStringArray(CoreUiR.array.sura_names)
    }.getOrNull()
    val counts = madaniDataSource.numberOfAyahsForSuraArray
    val isMakki = madaniDataSource.isMakkiBySuraArray
    return List(114) { index ->
      ReelsSurahInfo(
        number = index + 1,
        name = names.getOrElse(index) { "Surah ${index + 1}" },
        meaningName = meanings.getOrElse(index) { "" },
        ayahCount = counts[index],
        isMakki = isMakki[index],
        arabicName = arabicNames?.getOrElse(index) { "" }.orEmpty()
      )
    }
  }

  /**
   * Matches a Surah against user input while ignoring Unicode diacritics (macrons/underdots/tashkeel),
   * apostrophes, hyphens, and spaces (e.g., "yasin", "ali imran", "nisa", "36", or "يس").
   */
  fun matchesSurahQuery(info: ReelsSurahInfo, rawQuery: String): Boolean {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return true
    if (info.number.toString() == trimmed) return true

    val queryIsRtl = SearchTextUtil.isRtl(trimmed)
    val normQ = SearchTextUtil.asSearchableString(trimmed, queryIsRtl)
    val compactQ = SearchTextUtil.asCompactSearchableString(trimmed, queryIsRtl)
    val candidates = listOf(info.name, info.meaningName, info.arabicName)
    return candidates.any { candidate ->
      if (candidate.isEmpty()) return@any false
      val candIsRtl = SearchTextUtil.isRtl(candidate)
      SearchTextUtil.asSearchableString(candidate, candIsRtl).contains(normQ) ||
        (compactQ.isNotEmpty() &&
          SearchTextUtil.asCompactSearchableString(candidate, candIsRtl).contains(compactQ))
    }
  }

  /**
   * Interleaves Juz' 1..30 section headers with the Surah list using Madani page boundaries,
   * pairing each Juz' header with its exact starting Surah/Ayah and page for one-tap navigation.
   */
  fun buildJuzInterleavedIndex(surahs: List<ReelsSurahInfo>): List<ReelsIndexEntry> {
    if (surahs.isEmpty()) return emptyList()
    val ordered = if (surahs.zipWithNext().all { (a, b) -> a.number <= b.number }) {
      surahs
    } else {
      surahs.sortedBy { it.number }
    }
    val nameByNumber = ordered.associate { it.number to it.name }
    val entries = ArrayList<ReelsIndexEntry>(ordered.size + QuranConstants.JUZ2_COUNT)
    var surahCursor = 0
    for (juz in 1..QuranConstants.JUZ2_COUNT) {
      val juzStartPage = quranInfo.getStartingPageForJuz(juz)
      val startQuarter = quranInfo.getQuarterByIndex((juz - 1) * 8)
      val startSurahName = nameByNumber[startQuarter.sura] ?: "Surah ${startQuarter.sura}"
      entries.add(
        ReelsIndexEntry.JuzHeader(
          juzNumber = juz,
          startPage = juzStartPage,
          startSura = startQuarter.sura,
          startAyah = startQuarter.ayah,
          startSurahName = startSurahName
        )
      )
      val nextJuzStartPage = if (juz == QuranConstants.JUZ2_COUNT) {
        quranInfo.numberOfPages + 1
      } else {
        quranInfo.getStartingPageForJuz(juz + 1)
      }
      while (surahCursor < ordered.size) {
        val candidate = ordered[surahCursor]
        val startPage = quranInfo.getPageNumberForSura(candidate.number)
        if (startPage >= nextJuzStartPage) break
        entries.add(
          ReelsIndexEntry.SurahItem(
            surah = candidate,
            startPage = startPage,
            startJuz = juz
          )
        )
        surahCursor++
      }
    }
    return entries
  }

  fun getJuzDisplayFromSuraAyah(sura: Int, ayah: Int): Int {
    val page = quranInfo.getPageFromSuraAyah(sura.coerceIn(1, 114), ayah.coerceAtLeast(1))
      .coerceIn(1, quranInfo.numberOfPages)
    return quranInfo.getJuzForDisplayFromPage(page)
  }

  fun resolveActiveTranslationItems(
    context: Context,
    catalog: List<ReelsTranslationItem> = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context)
  ): List<ReelsTranslationItem> {
    if (!ReelsPreferences.getIsIncludeTranslation(context)) {
      return emptyList()
    }
    val activeNames = ReelsPreferences.getActiveTranslationFileNames(context)
    if (activeNames.isEmpty()) return emptyList()

    val byFileName = catalog.associateBy { it.fileName }
    val resolved = activeNames.mapNotNull { fileName ->
      val item = byFileName[fileName] ?: return@mapNotNull null
      if (ReelsTranslationCatalog.isTranslationInstalled(context, item.fileName)) item else null
    }
    return resolved
  }

  fun loadSurahVerses(
    context: Context,
    sura: Int,
    catalog: List<ReelsTranslationItem> = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context),
    forceIncludeArabic: Boolean = false,
    forceIncludeTranslation: Boolean = false
  ): ReelsSurahVersesResult {
    val ayahCount = quranInfo.getNumberOfAyahs(sura).coerceAtLeast(0)
    val ranges = if (ayahCount > 0) listOf(sura to (1..ayahCount)) else emptyList()
    return loadVersesForSuraRanges(
      context = context,
      suraRanges = ranges,
      catalog = catalog,
      forceIncludeArabic = forceIncludeArabic,
      forceIncludeTranslation = forceIncludeTranslation
    )
  }

  fun loadAyahArabicSnippet(context: Context, sura: Int, ayah: Int): String {
    if (sura !in 1..114) return ""
    val ayahCount = quranInfo.getNumberOfAyahs(sura).coerceAtLeast(1)
    val clampedAyah = ayah.coerceIn(1, ayahCount)
    val result = loadVersesForSuraRanges(
      context = context,
      suraRanges = listOf(sura to (clampedAyah..clampedAyah)),
      catalog = emptyList(),
      forceIncludeArabic = true,
      forceIncludeTranslation = false
    )
    return result.verses.firstOrNull()?.arabicText?.trim().orEmpty()
  }

  fun loadPageVerses(
    context: Context,
    page: Int,
    catalog: List<ReelsTranslationItem> = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context),
    forceIncludeArabic: Boolean = false,
    forceIncludeTranslation: Boolean = false
  ): ReelsSurahVersesResult {
    val clampedPage = page.coerceIn(1, quranInfo.numberOfPages)
    val range = quranInfo.getVerseRangeForPage(clampedPage)
    val suraRanges = (range.startSura..range.endingSura).mapNotNull { sura ->
      val maxAyah = quranInfo.getNumberOfAyahs(sura)
      val startAyah = if (sura == range.startSura) range.startAyah else 1
      val endAyah = if (sura == range.endingSura) range.endingAyah else maxAyah
      if (maxAyah > 0 && startAyah <= endAyah) sura to (startAyah..endAyah) else null
    }
    return loadVersesForSuraRanges(
      context = context,
      suraRanges = suraRanges,
      catalog = catalog,
      forceIncludeArabic = forceIncludeArabic,
      forceIncludeTranslation = forceIncludeTranslation
    )
  }

  private fun loadVersesForSuraRanges(
    context: Context,
    suraRanges: List<Pair<Int, IntRange>>,
    catalog: List<ReelsTranslationItem>,
    forceIncludeArabic: Boolean,
    forceIncludeTranslation: Boolean
  ): ReelsSurahVersesResult {
    val activeItems = if (forceIncludeTranslation) {
      val configured = ReelsPreferences.getActiveTranslationFileNames(context)
      val byName = catalog.associateBy { it.fileName }
      configured.mapNotNull { name ->
        val item = byName[name]
        if (item != null && ReelsTranslationCatalog.isTranslationInstalled(context, item.fileName)) {
          item
        } else {
          null
        }
      }
    } else {
      resolveActiveTranslationItems(context, catalog)
    }

    val includeArabic = forceIncludeArabic ||
      activeItems.isEmpty() ||
      ReelsPreferences.getWantArabicInTranslationView(context)

    val localTranslations = activeItems
      .mapIndexed { idx, item -> item.toLocalTranslation(idx + 1) }
      .toTypedArray()

    val verses = ArrayList<QuranAyahInfo>()
    for ((sura, ayahRange) in suraRanges) {
      val arabicMap: Map<Int, String> = if (includeArabic) {
        loadSurahAyahs(context, sura).associate { it.ayah to it.arabicText }
      } else {
        emptyMap()
      }
      val translationMaps = activeItems.map { item ->
        queryTranslationSuraMap(
          dbFile = ReelsTranslationCatalog.getDatabaseFile(context, item.fileName),
          sura = sura,
          localTranslationId = item.id
        )
      }
      for (ayah in ayahRange) {
        val metadataList = translationMaps.map { suraMap ->
          suraMap[ayah] ?: TranslationMetadata(sura = sura, ayah = ayah, text = "")
        }
        verses.add(
          QuranAyahInfo(
            sura,
            ayah,
            arabicMap[ayah],
            metadataList,
            quranInfo.getAyahId(sura, ayah)
          )
        )
      }
    }

    return ReelsSurahVersesResult(
      translations = localTranslations,
      items = activeItems,
      verses = verses
    )
  }

  fun buildShareCardDataForRange(
    context: Context,
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    catalog: List<ReelsTranslationItem> = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context)
  ): AyahShareCardData {
    val result = loadSurahVerses(
      context = context,
      sura = sura,
      catalog = catalog,
      forceIncludeArabic = true,
      forceIncludeTranslation = true
    )
    val ayahCount = quranInfo.getNumberOfAyahs(sura).coerceAtLeast(1)
    val clampedStart = startAyah.coerceIn(1, ayahCount)
    val clampedEnd = endAyah.coerceIn(clampedStart, ayahCount)
    val selectedVerses = result.verses.filter { it.ayah in clampedStart..clampedEnd }
    val range = VerseRange(sura, clampedStart, sura, clampedEnd, clampedEnd - clampedStart + 1)
    val isKannada = result.items.any { it.languageCode == "kn" }
    val deps = TranslationCardDataBuilder
    val hostDeps = (context.applicationContext as? ReelsApplication)?.reelsTranslationViewDependencies
    return deps.buildAyahShareCardData(
      context = context,
      verses = selectedVerses,
      verseRange = range,
      isKannada = isKannada,
      suraNameProvider = { targetSura ->
        hostDeps?.getSuraName(context, targetSura, true) ?: "Surah $targetSura"
      }
    )
  }

  fun formatClipboardText(
    context: Context,
    surahName: String,
    verses: List<QuranAyahInfo>,
    translations: List<ReelsTranslationItem>
  ): String {
    if (verses.isEmpty()) return ""
    return buildString {
      verses.forEachIndexed { idx, info ->
        if (idx > 0) append("\n\n")
        if (!info.arabicText.isNullOrBlank()) {
          append(info.arabicText)
          append(" ")
        }
        append("(${info.sura}:${info.ayah})")
        info.texts.forEachIndexed { tIdx, meta ->
          val clean = meta.text.trim()
          if (clean.isNotEmpty()) {
            append("\n")
            if (translations.size > 1 && tIdx < translations.size) {
              append("[${translations[tIdx].languageNative}] ")
            }
            append(clean)
          }
        }
      }
      append("\n\n— ")
      append(surahName)
      if (verses.size == 1) {
        append(": ${verses.first().ayah}")
      } else {
        append(": ${verses.first().ayah}-${verses.last().ayah}")
      }
    }
  }

  fun loadSurahAyahs(context: Context, sura: Int): List<ReelsAyahItem> {
    val dbFile = ensureDatabaseAssetExtracted(context, ARABIC_DB_ASSET)
    val items = mutableListOf<ReelsAyahItem>()
    SQLiteDatabase.openDatabase(
      dbFile.absolutePath,
      null,
      SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
      DefaultDatabaseErrorHandler()
    ).use { db ->
      db.query(
        "arabic_text",
        arrayOf("ayah", "text"),
        "sura = $sura",
        null,
        null,
        null,
        "ayah ASC"
      ).use { cursor ->
        while (cursor.moveToNext()) {
          val ayahNum = cursor.getInt(0)
          val rawText = cursor.getString(1).orEmpty().trim()
          items.add(
            ReelsAyahItem(
              sura = sura,
              ayah = ayahNum,
              arabicText = stripBasmallahIfNeeded(sura, ayahNum, rawText)
            )
          )
        }
      }
    }
    return items
  }

  fun buildCardData(
    surah: ReelsSurahInfo,
    ayahs: List<ReelsAyahItem>,
    startAyah: Int,
    endAyah: Int
  ): AyahShareCardData {
    val clampedStart = startAyah.coerceIn(1, surah.ayahCount)
    val clampedEnd = endAyah.coerceIn(clampedStart, surah.ayahCount)
    val selected = ayahs.filter { it.ayah in clampedStart..clampedEnd }

    val arabicBuilder = StringBuilder()
    val slides = selected.map { item ->
      val slideArabic = if (item.arabicText.isNotBlank()) {
        "${item.arabicText}\u00A0${toArabicIndicDigits(item.ayah)}"
      } else {
        ""
      }
      if (slideArabic.isNotEmpty()) {
        if (arabicBuilder.isNotEmpty()) arabicBuilder.append(" ")
        arabicBuilder.append(slideArabic)
      }
      AyahSlideData(
        sura = item.sura,
        ayah = item.ayah,
        referenceText = "${surah.name}: ${item.ayah}",
        arabicText = slideArabic,
        translationText = "",
        footnotes = emptyList()
      )
    }

    val rangeRef = if (clampedStart == clampedEnd) {
      "${surah.name}: $clampedStart"
    } else {
      "${surah.name}: $clampedStart-$clampedEnd"
    }

    return AyahShareCardData(
      referenceText = rangeRef,
      arabicText = arabicBuilder.toString(),
      translationText = "",
      footnotes = emptyList(),
      isKannada = false,
      startSura = surah.number,
      startAyah = clampedStart,
      endSura = surah.number,
      endAyah = clampedEnd,
      ayahSlides = slides
    )
  }

  internal fun queryTranslationSuraMap(
    dbFile: File,
    sura: Int,
    localTranslationId: Int
  ): Map<Int, TranslationMetadata> {
    if (!dbFile.exists() || dbFile.length() == 0L) return emptyMap()
    val result = mutableMapOf<Int, TranslationMetadata>()
    try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        db.query(
          "verses",
          arrayOf("ayah", "text"),
          "sura = $sura",
          null,
          null,
          null,
          "ayah ASC"
        ).use { cursor ->
          while (cursor.moveToNext()) {
            val ayah = cursor.getInt(0)
            val text = cursor.getString(1).orEmpty()
            result[ayah] = parseTranslationMetadata(sura, ayah, text, localTranslationId)
          }
        }
      }
    } catch (e: Exception) {
      Timber.w(e, "Failed reading translation DB %s for sura %d", dbFile.name, sura)
    }
    return result
  }

  internal fun parseTranslationMetadata(
    sura: Int,
    ayah: Int,
    rawText: String,
    localTranslationId: Int? = null
  ): TranslationMetadata {
    val footnotes = footnoteRegex.findAll(rawText).map { it.range }.toList()
    val ayatLinks = ayahLinkRegex.findAll(rawText).map { it.range }.toList()

    var link: SuraAyah? = null
    var linkPage: Int? = null
    val firstLink = ayahLinkRegex.find(rawText)
    if (firstLink != null && rawText.length <= 24) {
      val targetSura = firstLink.groupValues[1].toIntOrNull()
      val targetAyah = firstLink.groupValues[2].toIntOrNull()
      if (targetSura != null && targetAyah != null && targetSura in 1..114 && targetAyah >= 1) {
        link = SuraAyah(targetSura, targetAyah)
        linkPage = quranInfo.getPageFromSuraAyah(targetSura, targetAyah)
      }
    }

    return TranslationMetadata(
      sura = sura,
      ayah = ayah,
      text = rawText,
      localTranslationId = localTranslationId,
      link = link,
      linkPageNumber = linkPage,
      ayat = ayatLinks,
      footnotes = footnotes
    )
  }

  internal fun ensureDatabaseAssetExtracted(context: Context, assetName: String): File {
    val dbDir = ReelsTranslationCatalog.getDatabasesDir(context)
    val targetFile = File(dbDir, assetName)
    if (targetFile.exists() && targetFile.length() > 0L) {
      return targetFile
    }
    val lock = assetExtractLocks.computeIfAbsent(assetName) { Any() }
    synchronized(lock) {
      if (targetFile.exists() && targetFile.length() > 0L) {
        return targetFile
      }
      dbDir.mkdirs()
      val tmpFile = File.createTempFile("$assetName.", ".tmp", dbDir)
      try {
        context.assets.open(assetName).use { input ->
          FileOutputStream(tmpFile).use { output ->
            input.copyTo(output)
          }
        }
        if (!tmpFile.renameTo(targetFile)) {
          tmpFile.copyTo(targetFile, overwrite = true)
        }
      } finally {
        tmpFile.delete()
      }
      return targetFile
    }
  }

  internal fun stripBasmallahIfNeeded(sura: Int, ayah: Int, text: String): String =
    ArabicBasmallahHelper.getAyahWithoutBasmallah(sura, ayah, text)

  internal fun toArabicIndicDigits(number: Int): String {
    val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return number.toString().map { ch ->
      if (ch in '0'..'9') digits[ch - '0'] else ch
    }.joinToString("")
  }
}
