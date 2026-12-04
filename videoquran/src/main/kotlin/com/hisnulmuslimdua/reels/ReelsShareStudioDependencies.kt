package com.hisnulmuslimdua.reels

import android.content.Context
import android.database.DefaultDatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.graphics.Typeface
import com.quran.data.model.audio.Qari
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.common.audio.R as AudioR
import com.quran.labs.androidquran.common.audio.defaultQaris
import com.quran.labs.androidquran.common.audio.util.resolveDisplayName
import com.quran.mobile.feature.sharestudio.AyahShareCardData
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import com.quran.mobile.feature.sharestudio.ShareStudioSurah
import com.quran.mobile.feature.sharestudio.StudioWordTimingSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File

class ReelsShareStudioDependencies(
  private val appContext: Context,
  override val okHttpClient: OkHttpClient,
  override val useDebugBackgroundCatalog: Boolean = BuildConfig.DEBUG
) : ShareStudioDependencies {

  override val fileProviderAuthority: String
    get() = appContext.getString(R.string.file_authority)

  override val brandIconResId: Int = R.drawable.ic_brand_logo

  private val audioRootDir: File by lazy { File(appContext.filesDir, "audio") }

  private data class VideoQariCatalogEntry(
    val id: Int,
    val nameResId: Int,
    val urlPattern: String,
    val localFolder: String,
    val dbName: String
  )

  override fun getAvailableQaris(): List<ShareStudioQari> {
    val baseQaris = buildBaseVideoQaris()
    val snapshot = DynamicQariCatalog.loadCachedSnapshot(appContext)
    val mergedQaris = DynamicQariCatalog.applyCatalogToBaseQaris(
      baseQaris = baseQaris,
      snapshot = snapshot,
      target = DynamicQariCatalog.TARGET_VIDEO
    )
    return mergedQaris.map(::toShareStudioQari)
  }

  private fun buildBaseVideoQaris(): List<Qari> {
    val overriddenBase = defaultQaris.map { qari ->
      val override = QDC_QARI_OVERRIDES[qari.id]
      override?.toQari() ?: qari
    }
    return overriddenBase + EXTRA_WORD_SYNC_QARIS.map { it.toQari() }
  }

  private fun VideoQariCatalogEntry.toQari(): Qari {
    val baseUrl = urlPattern.substringBeforeLast('/') + "/"
    return Qari(
      id = id,
      nameResource = nameResId,
      url = baseUrl,
      path = localFolder,
      hasGaplessAlternative = false,
      db = dbName,
      customDatabaseZipUrl = "${GAPLESS_DB_ROOT_URL}${dbName}.zip",
      customUrlPattern = urlPattern
    )
  }

  private fun toShareStudioQari(qari: Qari): ShareStudioQari {
    val localDirPath = File(audioRootDir, qari.path).absolutePath + File.separator
    val dbName = qari.databaseName
    val isGapless = dbName != null
    return ShareStudioQari(
      id = qari.id,
      name = qari.resolveDisplayName(appContext),
      url = qari.urlPattern(),
      localDirPath = localDirPath,
      isGapless = isGapless,
      databaseName = dbName,
      databasePath = dbName?.let { File(localDirPath, "$it.db").absolutePath },
      gaplessDatabaseZipUrl = qari.customDatabaseZipUrl ?: dbName?.let { "${GAPLESS_DB_ROOT_URL}$it.zip" }
    )
  }

  override fun getDefaultQariId(): Int {
    val availableIds = getAvailableQaris().map { it.id }
    val explicitSaved = ReelsPreferences.getExplicitDefaultQariId(appContext)
    if (explicitSaved != null && explicitSaved in availableIds) {
      return explicitSaved
    }
    val snapshot = DynamicQariCatalog.loadCachedSnapshot(appContext)
    return DynamicQariCatalog.resolveDefaultQariId(
      target = DynamicQariCatalog.TARGET_VIDEO,
      availableIds = availableIds,
      fallbackDefaultId = ReelsPreferences.DEFAULT_QARI_ID,
      snapshot = snapshot
    )
  }

  override fun isDarkTheme(context: Context): Boolean = ReelsPreferences.isAppDarkTheme(context)

  override fun clearTimingDatabaseCache(dbPath: String) {
    // Timing queries open read-only per lookup and close immediately, so no handle cache lingers.
  }

  override fun getSurahAyahCount(sura: Int): Int {
    return ReelsQuranRepository.quranInfo.getNumberOfAyahs(sura).coerceAtLeast(0)
  }

  override fun getSurahCatalog(): List<ShareStudioSurah> {
    return ReelsQuranRepository.loadSurahList(appContext).map { s ->
      ShareStudioSurah(
        number = s.number,
        name = s.name,
        arabicName = s.arabicName,
        ayahCount = s.ayahCount
      )
    }
  }

  override fun getPreferredInitialVideoVerse(): Pair<Int, Int>? =
    ReelsPreferences.getLastRead(appContext) ?: (2 to 255)

  override fun supportsWordHighlight(qariId: Int): Boolean {
    val qari = getAvailableQaris().firstOrNull { it.id == qariId } ?: return false
    val dynamicWordSupport = DynamicQariCatalog.resolveWordTimingSupport(
      context = appContext,
      qariId = qariId,
      target = DynamicQariCatalog.TARGET_VIDEO
    )
    return ReelsWordTimingEngine.supportsWordSync(appContext, qari, dynamicWordSupport)
  }

  override fun queryAyahWordHighlightSpans(
    qariId: Int,
    sura: Int,
    ayah: Int,
    arabicText: String
  ): List<StudioWordTimingSpan> {
    if (sura !in 1..114 || ayah <= 0 || arabicText.isBlank()) return emptyList()
    val qari = getAvailableQaris().firstOrNull { it.id == qariId } ?: return emptyList()
    val dbFile = ReelsWordTimingEngine.resolveTimingDbFile(appContext, qari) ?: return emptyList()
    val timings = ReelsWordTimingEngine.loadSurahWordTimings(dbFile, sura)[ayah].orEmpty()
    if (timings.isEmpty()) return emptyList()

    // Exclude trailing "\u00A0<arabic-ayah-digits>" marker while keeping exact prefix char indices.
    val verseText = TRAILING_AYAH_MARKER_REGEX.find(arabicText)?.let { match ->
      arabicText.substring(0, match.range.first)
    } ?: arabicText
    val alignmentMap = ReelsWordTimingEngine.loadSurahWordAlignment(appContext, sura)[ayah].orEmpty()
    val wordRanges = ReelsWordTimingEngine.buildAudioWordCharRanges(sura, ayah, verseText, alignmentMap)
    if (wordRanges.isEmpty()) return emptyList()

    return timings.mapNotNull { timing ->
      val ranges = wordRanges[timing.wordNumber].orEmpty()
      if (ranges.isEmpty()) null else StudioWordTimingSpan(
        wordNumber = timing.wordNumber,
        startMs = timing.startMs,
        endMs = timing.endMs,
        charRanges = ranges
      )
    }
  }

  override suspend fun loadAyahRangeCardData(
    context: Context,
    sura: Int,
    startAyah: Int,
    endAyah: Int
  ): AyahShareCardData? = withContext(Dispatchers.IO) {
    ReelsQuranRepository.buildShareCardDataForRange(
      context = context,
      sura = sura,
      startAyah = startAyah,
      endAyah = endAyah
    )
  }

  override fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>? {
    val dbFile = File(dbPath)
    if (!dbFile.exists() || dbFile.length() == 0L) return null
    return try {
      SQLiteDatabase.openDatabase(
        dbPath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        val rows = mutableListOf<Pair<Int, Long>>()
        db.query(
          "timings",
          arrayOf("ayah", "time"),
          "sura = ?",
          arrayOf(sura.toString()),
          null,
          null,
          "ayah ASC"
        ).use { cursor ->
          while (cursor.moveToNext()) {
            rows.add(cursor.getInt(0) to cursor.getLong(1))
          }
        }
        if (rows.isNotEmpty() && rows.none { it.first >= 999 }) {
          val hasWordsCol = db.rawQuery("PRAGMA table_info(timings)", null).use { colCursor ->
            var found = false
            while (colCursor.moveToNext()) {
              if (colCursor.getString(1).equals("words", ignoreCase = true)) {
                found = true
                break
              }
            }
            found
          }
          if (hasWordsCol) {
            val (lastAyah, lastAyahTime) = rows.last()
            if (lastAyah > 0) {
              db.query(
                "timings",
                arrayOf("words"),
                "sura = ? AND ayah = ?",
                arrayOf(sura.toString(), lastAyah.toString()),
                null,
                null,
                null,
                "1"
              ).use { wordsCursor ->
                if (wordsCursor.moveToFirst()) {
                  val parsed = ReelsWordTimingEngine.parseWordsCsv(wordsCursor.getString(0))
                  val maxWordEnd = parsed.maxOfOrNull { it.endMs }
                  if (maxWordEnd != null && maxWordEnd > lastAyahTime) {
                    rows.add(999 to (maxWordEnd + 600L))
                  }
                }
              }
            }
          }
        }
        rows.takeIf { it.isNotEmpty() }
      }
    } catch (e: Exception) {
      Timber.w(e, "Failed to query timing DB at %s for sura %d", dbPath, sura)
      null
    }
  }

  override fun loadUthmaniFallbackTypeface(context: Context): Typeface =
    loadFontOrDefault(context, "uthmanic_hafs_ver13.ttf")

  override fun loadHafsAyahNumberTypeface(context: Context): Typeface =
    loadFontOrDefault(context, "uthmanic_hafs_ver13.ttf")

  override fun loadTafseerFallbackTypeface(context: Context): Typeface =
    loadFontOrDefault(context, "kitab.ttf")

  private fun loadFontOrDefault(context: Context, assetName: String): Typeface {
    return try {
      Typeface.createFromAsset(context.assets, assetName)
    } catch (_: Exception) {
      Typeface.DEFAULT
    }
  }

  companion object {
    private val TRAILING_AYAH_MARKER_REGEX = Regex("\u00A0[٠-٩]+$")
    private const val GAPLESS_DB_ROOT_URL = "https://quran-files.hisnulmuslimdua.com/data/databases/audio/"

    // Use separate `_wbw` folders/DBs for QDC-synced reciters so existing `:app` `/quran/` caches stay untouched.
    private val QDC_QARI_OVERRIDES = mapOf(
      1 to VideoQariCatalogEntry(
        id = 1,
        nameResId = AudioR.string.qari_husary_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/khalil_al_husary/murattal/%d.mp3",
        localFolder = "husary_wbw",
        dbName = "husary_wbw"
      ),
      3 to VideoQariCatalogEntry(
        id = 3,
        nameResId = AudioR.string.qari_sudais_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/abdurrahmaan_as_sudais/murattal/%d.mp3",
        localFolder = "sudais_murattal_wbw",
        dbName = "sudais_murattal_wbw"
      ),
      4 to VideoQariCatalogEntry(
        id = 4,
        nameResId = AudioR.string.qari_shuraym_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/saud_ash-shuraym/murattal/%03d.mp3",
        localFolder = "shuraym_wbw",
        dbName = "shuraym_wbw"
      ),
      8 to VideoQariCatalogEntry(
        id = 8,
        nameResId = AudioR.string.qari_afasy_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/%d.mp3",
        localFolder = "mishari_alafasy_wbw",
        dbName = "mishari_alafasy_wbw"
      )
    )

    private val EXTRA_WORD_SYNC_QARIS = listOf(
      VideoQariCatalogEntry(
        id = 12,
        nameResId = AudioR.string.qari_shatri_gapless,
        urlPattern = "https://download.quranicaudio.com/quran/abu_bakr_ash-shaatree/%03d.mp3",
        localFolder = "shatri",
        dbName = "shatri"
      ),
      VideoQariCatalogEntry(
        id = 13,
        nameResId = AudioR.string.qari_abdulbaset_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/abdul_baset/murattal/%d.mp3",
        localFolder = "abdulbaset_wbw",
        dbName = "abdulbaset_wbw"
      ),
      VideoQariCatalogEntry(
        id = 14,
        nameResId = AudioR.string.qari_khalid_jalil_gapless,
        urlPattern = "https://mirrors.quranicaudio.com/tvquran/khalid_jalil/%03d.mp3",
        localFolder = "khalid_jalil",
        dbName = "khalid_jalil"
      ),
      VideoQariCatalogEntry(
        id = 15,
        nameResId = AudioR.string.qari_hani_rifai_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/hani_ar_rifai/murattal/%d.mp3",
        localFolder = "hani_rifai_wbw",
        dbName = "hani_rifai_wbw"
      ),
      VideoQariCatalogEntry(
        id = 16,
        nameResId = AudioR.string.qari_nabil_rifa3i_gapless,
        urlPattern = "https://download.quranicaudio.com/quran/nabil_rifa3i/%03d.mp3",
        localFolder = "nabil_rifa3i",
        dbName = "nabil_rifa3i"
      ),
      VideoQariCatalogEntry(
        id = 17,
        nameResId = AudioR.string.qari_tawfeeq_as_sawaigh_gapless,
        urlPattern = "https://download.quranicaudio.com/quran/tawfeeq_bin_saeed-as-sawaaigh/%03d.mp3",
        localFolder = "tawfeeq_as_sawaigh",
        dbName = "tawfeeq_as_sawaigh"
      ),
      VideoQariCatalogEntry(
        id = 18,
        nameResId = AudioR.string.qari_khalifa_taniji_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/khalifah_taniji/murattal/%d.mp3",
        localFolder = "khalifa_taniji_wbw",
        dbName = "khalifa_taniji_wbw"
      ),
      VideoQariCatalogEntry(
        id = 19,
        nameResId = AudioR.string.qari_husary_muallim_gapless,
        urlPattern = "https://download.quranicaudio.com/quran/husary_muallim/%03d.mp3",
        localFolder = "husary_muallim",
        dbName = "husary_muallim"
      ),
      // ID 20 intentionally retired (previously Dr. Ayman Suwaid) so old prefs fall back cleanly.
      VideoQariCatalogEntry(
        id = 21,
        nameResId = R.string.qari_muhammad_al_luhaidan_gapless,
        urlPattern = "https://mirrors.quranicaudio.com/qurancentral/muhammad_al_luhaidan/mp3/%03d.mp3",
        localFolder = "muhammad_al_luhaidan",
        dbName = "muhammad_al_luhaidan"
      ),
      VideoQariCatalogEntry(
        id = 22,
        nameResId = R.string.qari_minshawi_kids_repeat_gapless,
        urlPattern = "https://download.quranicaudio.com/qdc/siddiq_minshawi/kids_repeat/%d.mp3",
        localFolder = "minshawi_kids_repeat_wbw",
        dbName = "minshawi_kids_repeat_wbw"
      )
    )
  }
}
