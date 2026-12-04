package com.hisnulmuslimdua.reels

import android.content.Context
import android.database.DefaultDatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.util.LruCache
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToLong

data class AyahWordTiming(
  val wordNumber: Int,
  val startMs: Long,
  val endMs: Long
)

/**
 * Resolves gapless schema-v2 word timings (`timings.words`), `word_alignment.db` audio-to-glyph
 * mappings, and Uthmani character `IntRange`s across all 6,236 ayahs in `:videoquran`.
 */
object ReelsWordTimingEngine {

  private const val WORD_ALIGNMENT_ASSET = "word_alignment.db"
  private const val MAX_SMOOTH_GAP_HOLD_MS = 280L
  private const val QURAN_FILES_AUDIO_DB_PREFIX =
    "https://quran-files.hisnulmuslimdua.com/data/databases/audio/"
  private const val QURAN_APP_AUDIO_DB_PREFIX =
    "https://files.quran.app/hafs/databases/audio/"
  private const val MIN_UPSTREAM_WBW_ZIP_BYTES = 250_000L

  // Reciters whose upstream gapless timing DB zip on files.quran.app includes schema-v2 `timings.words`.
  private val UPSTREAM_WBW_DB_STEMS = setOf(
    "idrees_abkar",
    "minshawi_murattal",
    "yasser_dussary",
    "shatri",
    "husary_muallim",
    "nabil_rifa3i",
    "tawfeeq_as_sawaigh",
    "khalid_jalil",
    "muhammad_al_luhaidan"
  )

  // QDC v4 reciters whose word-segment timing DBs are generated with QDC chapter sync.
  internal val QDC_WBW_RECITER_IDS: Map<String, Int> = mapOf(
    "mishari_alafasy_wbw" to 7,
    "husary_wbw" to 6,
    "sudais_murattal_wbw" to 3,
    "abdulbaset_wbw" to 2,
    "shuraym_wbw" to 10,
    "hani_rifai_wbw" to 5,
    "khalifa_taniji_wbw" to 161,
    "minshawi_kids_repeat_wbw" to 168
  )

  private val KNOWN_WORD_SYNC_DB_NAMES = UPSTREAM_WBW_DB_STEMS + QDC_WBW_RECITER_IDS.keys

  private val dbSupportsWordsCache = ConcurrentHashMap<String, Boolean>()
  private val surahWordTimingsCache = object : LruCache<String, Map<Int, List<AyahWordTiming>>>(24) {}
  private val surahAlignmentCache = object : LruCache<Int, Map<Int, Map<Int, List<Int>>>>(16) {}

  fun clearInMemoryCaches() {
    dbSupportsWordsCache.clear()
    surahWordTimingsCache.evictAll()
    surahAlignmentCache.evictAll()
  }

  fun isKnownWordSyncDbName(dbName: String?): Boolean {
    val clean = dbName?.trim()?.lowercase().orEmpty()
    return clean in KNOWN_WORD_SYNC_DB_NAMES
  }

  fun isKnownWordSyncQari(qari: ShareStudioQari?): Boolean {
    if (qari == null || !qari.isGapless) return false
    return isKnownWordSyncDbName(qari.databaseName)
  }

  fun needsSchemaV2Upgrade(dbFile: File?, dbName: String?): Boolean {
    if (dbFile == null || !dbFile.exists() || !isKnownWordSyncDbName(dbName)) return false
    return !hasWordTimingsSupport(dbFile)
  }

  fun purgeStaleTimingDbIfNeeded(context: Context, qari: ShareStudioQari?) {
    if (qari == null || !isKnownWordSyncQari(qari)) return
    val configured = qari.databasePath?.takeIf { it.isNotBlank() }?.let(::File)
    if (configured != null && needsSchemaV2Upgrade(configured, qari.databaseName)) {
      configured.delete()
    }
    val dbName = qari.databaseName?.takeIf { it.isNotBlank() }
    if (dbName != null && qari.localDirPath.isNotBlank()) {
      val local = File(qari.localDirPath, "$dbName.db")
      if (needsSchemaV2Upgrade(local, dbName)) {
        local.delete()
      }
    }
    val previewCached = File(context.cacheDir, "preview_timing_dbs/qari_${qari.id}.db")
    if (needsSchemaV2Upgrade(previewCached, qari.databaseName)) {
      previewCached.delete()
    }
  }

  fun resolveTimingDbFile(context: Context, qari: ShareStudioQari?): File? {
    if (qari == null) return null
    val configured = qari.databasePath?.takeIf { it.isNotBlank() }?.let(::File)
    if (configured != null && configured.exists() && configured.length() > 0L) {
      return configured
    }
    val dbName = qari.databaseName?.takeIf { it.isNotBlank() }
    if (dbName != null && qari.localDirPath.isNotBlank()) {
      val local = File(qari.localDirPath, "$dbName.db")
      if (local.exists() && local.length() > 0L) {
        return local
      }
    }
    val previewCached = File(context.cacheDir, "preview_timing_dbs/qari_${qari.id}.db")
    if (previewCached.exists() && previewCached.length() > 0L) {
      return previewCached
    }
    return null
  }

  fun supportsWordSync(
    context: Context,
    qari: ShareStudioQari?,
    explicitSupport: Boolean? = null
  ): Boolean {
    if (qari == null || !qari.isGapless) return false
    val localDb = resolveTimingDbFile(context, qari)
    return if (localDb != null) {
      hasWordTimingsSupport(localDb)
    } else {
      explicitSupport ?: isKnownWordSyncQari(qari)
    }
  }

  fun parseWordsCsv(raw: String?): List<AyahWordTiming> {
    if (raw.isNullOrBlank()) return emptyList()
    val parsed = ArrayList<AyahWordTiming>(16)
    val parts = raw.split(',')
    for (part in parts) {
      val trimmed = part.trim()
      if (trimmed.isEmpty()) continue
      val firstColon = trimmed.indexOf(':')
      if (firstColon <= 0) continue
      val secondColon = trimmed.indexOf(':', firstColon + 1)
      if (secondColon <= firstColon + 1 || secondColon >= trimmed.lastIndex) continue
      val wordNum = trimmed.substring(0, firstColon).toIntOrNull() ?: continue
      val startMs = parseTimingMillis(trimmed.substring(firstColon + 1, secondColon)) ?: continue
      val endMs = parseTimingMillis(trimmed.substring(secondColon + 1)) ?: continue
      if (wordNum <= 0 || startMs < 0L) continue
      parsed.add(
        AyahWordTiming(
          wordNumber = wordNum,
          startMs = startMs,
          endMs = maxOf(startMs, endMs)
        )
      )
    }
    if (parsed.size > 1) {
      parsed.sortWith(compareBy<AyahWordTiming> { it.startMs }.thenBy { it.wordNumber })
    }
    return parsed
  }

  private fun parseTimingMillis(raw: String): Long? =
    raw.toLongOrNull() ?: raw.toDoubleOrNull()?.takeIf { it.isFinite() }?.roundToLong()

  /**
   * Falls back seamlessly if `quran-files.hisnulmuslimdua.com` still hosts a legacy schema-v1 DB
   * or has not synced a newly added word-timing archive yet.
   */
  fun createTimingDbFallbackInterceptor(
    fallbackClient: OkHttpClient = qdcFallbackHttpClient,
    upstreamAudioDbPrefix: String = QURAN_APP_AUDIO_DB_PREFIX
  ): Interceptor = Interceptor { chain ->
    val request = chain.request()
    val url = request.url.toString()
    if (!url.startsWith(QURAN_FILES_AUDIO_DB_PREFIX) || !url.endsWith(".zip", ignoreCase = true)) {
      return@Interceptor chain.proceed(request)
    }
    val stem = url.removePrefix(QURAN_FILES_AUDIO_DB_PREFIX)
      .removeSuffix(".zip")
      .trim()
      .lowercase()
    val isUpstreamWbw = stem in UPSTREAM_WBW_DB_STEMS
    val qdcReciterId = QDC_WBW_RECITER_IDS[stem]
    if (!isUpstreamWbw && qdcReciterId == null) {
      return@Interceptor chain.proceed(request)
    }

    val primaryResponse = chain.proceed(request)
    val contentLength = primaryResponse.body?.contentLength() ?: -1L
    val looksLikeLegacyV1 = isUpstreamWbw && contentLength in 1L until MIN_UPSTREAM_WBW_ZIP_BYTES
    if (primaryResponse.isSuccessful && !looksLikeLegacyV1) {
      return@Interceptor primaryResponse
    }

    if (isUpstreamWbw) {
      val fallbackReq = Request.Builder()
        .url("$upstreamAudioDbPrefix$stem.zip")
        .header("Accept-Encoding", "identity")
        .build()
      val upstreamResp = try {
        fallbackClient.newCall(fallbackReq).execute()
      } catch (e: Exception) {
        Timber.w(e, "Upstream WBW timing DB fallback request failed for %s", stem)
        null
      }
      if (upstreamResp != null && upstreamResp.isSuccessful) {
        primaryResponse.close()
        return@Interceptor upstreamResp
      }
      if (upstreamResp != null) {
        Timber.w("Upstream WBW timing DB fallback HTTP %d for %s", upstreamResp.code, stem)
        upstreamResp.close()
      }
      return@Interceptor primaryResponse
    }

    if (qdcReciterId != null) {
      val synthesizedZip = try {
        buildQdcTimingDbZipBytes(stem, qdcReciterId)
      } catch (e: Exception) {
        Timber.w(e, "QDC timing DB synthesis failed for %s (%d)", stem, qdcReciterId)
        null
      }
      if (synthesizedZip != null && synthesizedZip.size > 4096) {
        primaryResponse.close()
        return@Interceptor Response.Builder()
          .request(request)
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(synthesizedZip.toResponseBody("application/zip".toMediaType()))
          .build()
      }
    }
    primaryResponse
  }

  private val qdcFallbackHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .build()
  }

  private fun buildQdcTimingDbZipBytes(dbStem: String, qdcReciterId: Int): ByteArray? {
    val pool = Executors.newFixedThreadPool(8)
    val chapterTimings = try {
      val tasks = (1..114).map { ch ->
        Callable {
          val url = "https://api.qurancdn.com/api/qdc/audio/reciters/$qdcReciterId/audio_files?chapter=$ch&segments=true"
          val req = Request.Builder().url(url).header("Accept", "application/json").build()
          val jsonText = qdcFallbackHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} for QDC $qdcReciterId ch $ch")
            resp.body?.string() ?: error("Empty body for QDC $qdcReciterId ch $ch")
          }
          val af = JSONObject(jsonText).optJSONArray("audio_files")?.optJSONObject(0)
            ?: error("Missing audio_files for QDC $qdcReciterId ch $ch")
          ch to af.optJSONArray("verse_timings")
        }
      }
      val out = HashMap<Int, org.json.JSONArray?>(114)
      for (fut in pool.invokeAll(tasks)) {
        val (ch, arr) = fut.get()
        out[ch] = arr
      }
      out
    } finally {
      pool.shutdown()
    }

    val tmpDb = File.createTempFile(dbStem, ".db")
    return try {
      val db = SQLiteDatabase.openOrCreateDatabase(tmpDb, null)
      try {
        db.execSQL("""CREATE TABLE "timings" ("sura" INTEGER, "ayah" INTEGER, "time" REAL, "words" TEXT)""")
        db.execSQL("CREATE TABLE properties(property text, value text)")
        db.execSQL("INSERT INTO properties(property, value) VALUES ('version', '1'), ('schema_version', '2'), ('wbw', '1')")

        db.beginTransaction()
        try {
          db.compileStatement("INSERT INTO timings(sura, ayah, time, words) VALUES (?, ?, ?, ?)").use { stmt ->
            for (ch in 1..114) {
              val arr = chapterTimings[ch] ?: continue
              var maxTo = 0L
              for (i in 0 until arr.length()) {
                val vt = arr.optJSONObject(i) ?: continue
                val vk = vt.optString("verse_key", "")
                val colonIdx = vk.indexOf(':')
                if (colonIdx <= 0 || colonIdx >= vk.lastIndex) continue
                val sura = vk.substring(0, colonIdx).toIntOrNull() ?: continue
                val ayah = vk.substring(colonIdx + 1).toIntOrNull() ?: continue
                val tsFrom = maxOf(0L, vt.optLong("timestamp_from", 0L))
                val tsTo = maxOf(tsFrom, vt.optLong("timestamp_to", tsFrom))
                if (tsTo > maxTo) maxTo = tsTo

                val cleanSegs = sanitizeQdcVerseSegments(vt.optJSONArray("segments"), tsFrom, tsTo)
                val wordsCsv = cleanSegs.joinToString(",") { "${it.wordNumber}:${it.startMs}:${it.endMs}" }
                stmt.clearBindings()
                stmt.bindLong(1, sura.toLong())
                stmt.bindLong(2, ayah.toLong())
                stmt.bindDouble(3, tsFrom.toDouble())
                stmt.bindString(4, wordsCsv)
                stmt.executeInsert()
              }
              if (maxTo > 0L) {
                stmt.clearBindings()
                stmt.bindLong(1, ch.toLong())
                stmt.bindLong(2, 999L)
                stmt.bindDouble(3, maxTo.toDouble())
                stmt.bindString(4, "")
                stmt.executeInsert()
              }
            }
          }
          db.execSQL("CREATE INDEX IF NOT EXISTS sura_ayah_idx ON timings(sura, ayah)")
          db.setTransactionSuccessful()
        } finally {
          db.endTransaction()
        }
      } finally {
        db.close()
      }

      val dbBytes = tmpDb.readBytes()
      val baos = ByteArrayOutputStream(dbBytes.size / 2)
      ZipOutputStream(baos).use { zos ->
        zos.putNextEntry(ZipEntry("$dbStem.db"))
        zos.write(dbBytes)
        zos.closeEntry()
      }
      baos.toByteArray()
    } finally {
      tmpDb.delete()
      File("${tmpDb.absolutePath}-journal").delete()
      File("${tmpDb.absolutePath}-wal").delete()
      File("${tmpDb.absolutePath}-shm").delete()
    }
  }

  /**
   * Normalizes QDC v4 segment arrays into non-inverted, verse-bounded word timings
   * (fixing upstream reversed-endpoint glitches and out-of-window leading timestamps while
   * preserving repeated passes for Kids Repeat recitations).
   */
  internal fun sanitizeQdcVerseSegments(
    segsArr: org.json.JSONArray?,
    tsFrom: Long,
    tsTo: Long
  ): List<AyahWordTiming> {
    if (segsArr == null || segsArr.length() == 0) return emptyList()
    val raw = ArrayList<AyahWordTiming>(segsArr.length())
    for (j in 0 until segsArr.length()) {
      val seg = segsArr.optJSONArray(j) ?: continue
      if (seg.length() < 3) continue
      val wNum = seg.optInt(0, -1)
      if (wNum <= 0 || seg.isNull(1) || seg.isNull(2)) continue
      val ws = seg.optLong(1, -1L)
      val we = seg.optLong(2, -1L)
      if (ws < 0L || we < 0L) continue
      raw.add(AyahWordTiming(wordNumber = wNum, startMs = ws, endMs = we))
    }
    if (raw.isEmpty()) return emptyList()

    val safeFrom = maxOf(0L, tsFrom)
    val safeTo = maxOf(safeFrom, tsTo)
    var prevEnd = safeFrom
    val cleaned = ArrayList<AyahWordTiming>(raw.size)
    val lastIdx = raw.lastIndex
    for (idx in raw.indices) {
      val entry = raw[idx]
      var ws = entry.startMs
      var we = entry.endMs
      val nextStart = if (idx < lastIdx) raw[idx + 1].startMs else maxOf(safeTo, prevEnd)
      if (ws > we) {
        when {
          idx == 0 && we >= prevEnd -> ws = prevEnd
          idx == lastIdx && ws >= prevEnd && we <= safeFrom + 100L -> we = maxOf(ws, safeTo)
          prevEnd <= we -> ws = prevEnd
          else -> we = maxOf(ws, if (nextStart >= ws) nextStart else safeTo)
        }
      }
      if (ws < safeFrom) {
        ws = safeFrom
      }
      if (ws < prevEnd && prevEnd - ws <= 250L && we >= prevEnd) {
        ws = prevEnd
      }
      if (we < ws) {
        we = maxOf(ws, if (idx == lastIdx) safeTo else nextStart)
      }
      cleaned.add(AyahWordTiming(wordNumber = entry.wordNumber, startMs = ws, endMs = we))
      prevEnd = we
    }
    return cleaned
  }

  fun findActiveWordAtPosition(
    timings: List<AyahWordTiming>,
    positionMs: Long
  ): Int? {
    if (timings.isEmpty()) return null
    val first = timings.first()
    if (positionMs < first.startMs) return null
    val last = timings.last()
    if (positionMs > last.endMs) return null

    // Binary search for the last timing entry with startMs <= positionMs.
    var lo = 0
    var hi = timings.lastIndex
    var candidateIdx = 0
    while (lo <= hi) {
      val mid = (lo + hi) ushr 1
      if (timings[mid].startMs <= positionMs) {
        candidateIdx = mid
        lo = mid + 1
      } else {
        hi = mid - 1
      }
    }

    val current = timings[candidateIdx]
    if (positionMs < current.endMs || (candidateIdx == timings.lastIndex && positionMs <= current.endMs)) {
      return current.wordNumber
    }

    val next = timings.getOrNull(candidateIdx + 1)
    if (next != null && next.startMs - current.endMs <= MAX_SMOOTH_GAP_HOLD_MS) {
      return current.wordNumber
    }
    return null
  }

  fun hasWordTimingsSupport(dbFile: File?): Boolean {
    if (dbFile == null || !dbFile.exists() || dbFile.length() == 0L) return false
    val key = "${dbFile.absolutePath}:${dbFile.length()}:${dbFile.lastModified()}"
    dbSupportsWordsCache[key]?.let { return it }

    val supported = try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        var hasWordsColumn = false
        db.rawQuery("PRAGMA table_info(timings)", null).use { cursor ->
          val nameIdx = cursor.getColumnIndex("name")
          while (cursor.moveToNext()) {
            val colName = if (nameIdx >= 0) cursor.getString(nameIdx) else cursor.getString(1)
            if (colName.equals("words", ignoreCase = true)) {
              hasWordsColumn = true
              break
            }
          }
        }
        if (!hasWordsColumn) {
          false
        } else {
          db.rawQuery(
            "SELECT 1 FROM timings WHERE words IS NOT NULL AND words != '' LIMIT 1",
            null
          ).use { rowCursor ->
            rowCursor.moveToFirst()
          }
        }
      }
    } catch (e: Exception) {
      Timber.w(e, "Failed inspecting word timings support in %s", dbFile.name)
      false
    }

    dbSupportsWordsCache[key] = supported
    return supported
  }

  fun loadSurahWordTimings(dbFile: File?, sura: Int): Map<Int, List<AyahWordTiming>> {
    if (dbFile == null || sura !in 1..114 || !hasWordTimingsSupport(dbFile)) return emptyMap()
    val cacheKey = "${dbFile.absolutePath}:${dbFile.length()}:${dbFile.lastModified()}:$sura"
    surahWordTimingsCache.get(cacheKey)?.let { return it }

    val result = HashMap<Int, List<AyahWordTiming>>()
    try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        db.query(
          "timings",
          arrayOf("ayah", "words"),
          "sura = ? AND words IS NOT NULL AND words != ''",
          arrayOf(sura.toString()),
          null,
          null,
          "ayah ASC"
        ).use { cursor ->
          while (cursor.moveToNext()) {
            val ayah = cursor.getInt(0)
            val parsed = parseWordsCsv(cursor.getString(1))
            if (parsed.isNotEmpty()) {
              result[ayah] = parsed
            }
          }
        }
      }
    } catch (e: Exception) {
      Timber.w(e, "Failed reading surah word timings from %s for sura %d", dbFile.name, sura)
      return emptyMap()
    }

    surahWordTimingsCache.put(cacheKey, result)
    return result
  }

  fun loadSurahWordAlignment(context: Context, sura: Int): Map<Int, Map<Int, List<Int>>> {
    if (sura !in 1..114) return emptyMap()
    surahAlignmentCache.get(sura)?.let { return it }

    val dbFile = try {
      ReelsQuranRepository.ensureDatabaseAssetExtracted(context, WORD_ALIGNMENT_ASSET)
    } catch (e: Exception) {
      Timber.w(e, "Unable to extract %s", WORD_ALIGNMENT_ASSET)
      return emptyMap()
    }

    val loaded = loadSurahWordAlignmentFromFile(dbFile, sura)
    if (loaded.isNotEmpty()) {
      surahAlignmentCache.put(sura, loaded)
    }
    return loaded
  }

  internal fun loadSurahWordAlignmentFromFile(
    dbFile: File,
    sura: Int
  ): Map<Int, Map<Int, List<Int>>> {
    if (!dbFile.exists() || dbFile.length() == 0L || sura !in 1..114) return emptyMap()
    val perAyah = HashMap<Int, MutableMap<Int, List<Int>>>()
    try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        db.query(
          "word_alignment",
          arrayOf("ayah", "audio_word_number", "glyph_word_numbers"),
          "sura = ?",
          arrayOf(sura.toString()),
          null,
          null,
          "ayah ASC, audio_word_number ASC"
        ).use { cursor ->
          while (cursor.moveToNext()) {
            val ayah = cursor.getInt(0)
            val audioWord = cursor.getInt(1)
            val glyphsRaw = cursor.getString(2).orEmpty()
            val glyphs = glyphsRaw.split(',')
              .mapNotNull { it.trim().toIntOrNull() }
              .filter { it > 0 }
            if (glyphs.isNotEmpty()) {
              perAyah.getOrPut(ayah) { HashMap() }[audioWord] = glyphs
            }
          }
        }
      }
    } catch (e: Exception) {
      Timber.w(e, "Failed reading word_alignment for sura %d", sura)
      return emptyMap()
    }
    return perAyah
  }

  /**
   * Splits [arabicText] into Uthmani glyph word `IntRange`s (0-based list matching 1-based
   * `glyph_word_numbers`), stripping any leading Rub El Hizb mark (`\u06DE`) from the highlight
   * range and handling the 5 merged-token ayahs in `quran.ar.uthmani.v2.db`.
   */
  fun tokenizeUthmaniGlyphWords(
    sura: Int,
    ayah: Int,
    arabicText: String
  ): List<IntRange> {
    if (arabicText.isEmpty()) return emptyList()
    val rawRanges = ArrayList<IntRange>(24)
    var i = 0
    val len = arabicText.length
    while (i < len) {
      while (i < len && arabicText[i].isWhitespace()) i++
      if (i >= len) break
      val start = i
      while (i < len && !arabicText[i].isWhitespace()) i++
      val end = i
      val cleanStart = if (start + 1 < end && arabicText[start] == '\u06DE') start + 1 else start
      if (cleanStart < end) {
        rawRanges.add(cleanStart until end)
      }
    }

    val splitIndex = findMergedWordSplitCharIndex(sura, ayah, arabicText, rawRanges) ?: return rawRanges
    val (tokenIdx, splitCharIdx) = splitIndex
    val original = rawRanges[tokenIdx]
    if (splitCharIdx <= original.first || splitCharIdx > original.last) return rawRanges

    val adjusted = ArrayList<IntRange>(rawRanges.size + 1)
    for (idx in rawRanges.indices) {
      if (idx == tokenIdx) {
        adjusted.add(original.first until splitCharIdx)
        adjusted.add(splitCharIdx..original.last)
      } else {
        adjusted.add(rawRanges[idx])
      }
    }
    return adjusted
  }

  fun buildAudioWordCharRanges(
    sura: Int,
    ayah: Int,
    arabicText: String,
    alignmentMap: Map<Int, List<Int>>
  ): Map<Int, List<IntRange>> {
    val glyphTokens = tokenizeUthmaniGlyphWords(sura, ayah, arabicText)
    if (glyphTokens.isEmpty()) return emptyMap()
    if (alignmentMap.isEmpty()) {
      return glyphTokens.mapIndexed { idx, range -> (idx + 1) to listOf(range) }.toMap()
    }
    val out = HashMap<Int, List<IntRange>>(alignmentMap.size)
    for ((audioWord, glyphNumbers) in alignmentMap) {
      val ranges = glyphNumbers.mapNotNull { glyphNum ->
        glyphTokens.getOrNull(glyphNum - 1)
      }
      if (ranges.isNotEmpty()) {
        out[audioWord] = ranges
      }
    }
    return out
  }

  private fun findMergedWordSplitCharIndex(
    sura: Int,
    ayah: Int,
    text: String,
    tokens: List<IntRange>
  ): Pair<Int, Int>? {
    return when {
      // 15:7 -> "لَّوۡمَا" (split before 'م')
      sura == 15 && ayah == 7 && tokens.size == 7 -> {
        val tok = tokens[0]
        val mIdx = (tok.first + 1..tok.last).firstOrNull { text[it] == 'م' }
        mIdx?.let { 0 to it }
      }
      // 27:20 -> token[3] "مَالِيَ" (split before 'ل')
      sura == 27 && ayah == 20 && tokens.size == 11 -> {
        val tok = tokens[3]
        val lIdx = (tok.first + 1..tok.last).firstOrNull { text[it] == 'ل' }
        lIdx?.let { 3 to it }
      }
      // 36:22 -> token[0] "وَمَالِيَ" (split before 'ل')
      sura == 36 && ayah == 22 && tokens.size == 7 -> {
        val tok = tokens[0]
        val lIdx = (tok.first + 1..tok.last).firstOrNull { text[it] == 'ل' }
        lIdx?.let { 0 to it }
      }
      // 37:164 -> token[0] "وَمَامِنَّآ" (split before second 'م')
      sura == 37 && ayah == 164 && tokens.size == 5 -> {
        val tok = tokens[0]
        val secondM = findNthChar(text, tok, 'م', 2)
        secondM?.let { 0 to it }
      }
      // 41:47 -> token[24] "مَامِنَّا" (split before second 'م')
      sura == 41 && ayah == 47 && tokens.size == 27 -> {
        val tok = tokens[24]
        val secondM = findNthChar(text, tok, 'م', 2)
        secondM?.let { 24 to it }
      }
      else -> null
    }
  }

  private fun findNthChar(text: String, range: IntRange, target: Char, occurrence: Int): Int? {
    var count = 0
    for (idx in range) {
      if (text[idx] == target) {
        count++
        if (count == occurrence) return idx
      }
    }
    return null
  }
}
