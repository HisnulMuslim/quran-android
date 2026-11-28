package com.hisnulmuslimdua.reels

import android.content.Context
import android.database.DefaultDatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.provider.BaseColumns
import com.quran.common.search.ArabicSearcher
import com.quran.common.search.DefaultSearcher
import com.quran.mobile.feature.translationview.ArabicBasmallahHelper
import timber.log.Timber
import java.io.File

data class ReelsAyahSearchResult(
  val sura: Int,
  val ayah: Int,
  val surahName: String,
  val arabicSurahName: String,
  val snippet: String,
  val arabicPreview: String,
  val matchedSourceLabel: String,
  val isArabicMatch: Boolean
)

data class ReelsAyahSearchResponse(
  val hits: List<ReelsAyahSearchResult>,
  val hasMore: Boolean
)

object ReelsSearchEngine {
  const val MATCH_START_TOKEN = "\u0001"
  const val MATCH_END_TOKEN = "\u0002"

  private const val ARABIC_DB_ASSET = "quran.ar.uthmani.v2.db"
  private val directRefRegex = """^\s*(\d{1,3})\s*[:.]\s*(\d{1,3})\s*$""".toRegex()
  private val ftsUnsafeRegex = """[^\p{L}\p{N}\s]+""".toRegex()

  fun parseDirectReference(query: String): Pair<Int, Int>? {
    val match = directRefRegex.matchEntire(query.trim()) ?: return null
    val sura = match.groupValues[1].toIntOrNull() ?: return null
    val ayah = match.groupValues[2].toIntOrNull() ?: return null
    if (sura !in 1..114) return null
    val maxAyah = ReelsQuranRepository.quranInfo.getNumberOfAyahs(sura)
    if (ayah !in 1..maxAyah) return null
    return sura to ayah
  }

  fun search(
    context: Context,
    query: String,
    catalog: List<ReelsTranslationItem>,
    surahs: List<ReelsSurahInfo>,
    limit: Int = 50
  ): List<ReelsAyahSearchResult> =
    searchWithSummary(context, query, catalog, surahs, limit).hits

  fun searchWithSummary(
    context: Context,
    query: String,
    catalog: List<ReelsTranslationItem>,
    surahs: List<ReelsSurahInfo>,
    limit: Int = 50
  ): ReelsAyahSearchResponse {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return ReelsAyahSearchResponse(emptyList(), hasMore = false)

    val activeItems = ReelsQuranRepository.resolveActiveTranslationItems(context, catalog)
      .ifEmpty {
        ReelsTranslationCatalog.ensureBundledTranslationExtracted(context)
        listOfNotNull(
          catalog.firstOrNull { it.fileName == ReelsTranslationCatalog.BUNDLED_ENGLISH_DB }
        )
      }

    // 1. Direct "sura:ayah" reference lookup (e.g. "2:255" or "94.5")
    val directRef = parseDirectReference(trimmed)
    if (directRef != null) {
      val hit = loadDirectVerseResult(
        context = context,
        sura = directRef.first,
        ayah = directRef.second,
        surahs = surahs,
        translationItem = activeItems.firstOrNull()
      )
      return ReelsAyahSearchResponse(listOfNotNull(hit), hasMore = false)
    }

    if (trimmed.length < 2) return ReelsAyahSearchResponse(emptyList(), hasMore = false)

    val isArabicQuery = trimmed.any { ch -> ch in '\u0600'..'\u06FF' }
    val rawHits = mutableListOf<ReelsAyahSearchResult>()
    val seenKeys = HashSet<Long>()
    val probeLimit = limit + 1

    if (isArabicQuery) {
      val arabicHits = searchArabicDatabase(context, trimmed, surahs, probeLimit)
      for (hit in arabicHits) {
        val key = hit.sura.toLong() * 1000L + hit.ayah
        if (seenKeys.add(key)) {
          rawHits.add(hit)
        }
      }
    } else {
      for (item in activeItems) {
        if (rawHits.size >= probeLimit) break
        val hits = searchTranslationDatabase(
          context = context,
          item = item,
          query = trimmed,
          surahs = surahs,
          limit = probeLimit - rawHits.size
        )
        for (hit in hits) {
          val key = hit.sura.toLong() * 1000L + hit.ayah
          if (seenKeys.add(key)) {
            rawHits.add(hit)
          }
        }
      }
    }

    val hasMore = rawHits.size > limit
    val bounded = if (hasMore) rawHits.take(limit) else rawHits
    return ReelsAyahSearchResponse(enrichWithArabicPreview(context, bounded), hasMore = hasMore)
  }

  private fun loadDirectVerseResult(
    context: Context,
    sura: Int,
    ayah: Int,
    surahs: List<ReelsSurahInfo>,
    translationItem: ReelsTranslationItem?
  ): ReelsAyahSearchResult? {
    val surah = surahs.getOrNull(sura - 1) ?: return null
    val arabicPreview = querySingleArabicText(context, sura, ayah).orEmpty()
    val translationSnippet = translationItem?.let { item ->
      val dbFile = ReelsTranslationCatalog.getDatabaseFile(context, item.fileName)
      ReelsQuranRepository.queryTranslationSuraMap(dbFile, sura, item.id)[ayah]?.text
    }.orEmpty()
      .let(::cleanSnippetText)

    return ReelsAyahSearchResult(
      sura = sura,
      ayah = ayah,
      surahName = surah.name,
      arabicSurahName = surah.arabicName,
      snippet = translationSnippet,
      arabicPreview = arabicPreview,
      matchedSourceLabel = translationItem?.languageNative ?: "Arabic",
      isArabicMatch = translationSnippet.isBlank()
    )
  }

  private fun searchArabicDatabase(
    context: Context,
    query: String,
    surahs: List<ReelsSurahInfo>,
    limit: Int
  ): List<ReelsAyahSearchResult> {
    val dbFile = ReelsQuranRepository.ensureDatabaseAssetExtracted(context, ARABIC_DB_ASSET)
    if (!dbFile.exists() || dbFile.length() == 0L) return emptyList()

    val results = mutableListOf<ReelsAyahSearchResult>()
    try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        val defaultSearcher = DefaultSearcher(MATCH_START_TOKEN, MATCH_END_TOKEN, "…")
        val arabicSearcher = ArabicSearcher(defaultSearcher, MATCH_START_TOKEN, MATCH_END_TOKEN)
        val sql = arabicSearcher.getQuery(
          withSnippets = true,
          hasFTS = false,
          table = "verses",
          columns = "rowid as ${BaseColumns._ID}, sura, ayah",
          searchColumn = "text"
        )
        val searchArg = arabicSearcher.processSearchText(query, hasFTS = false)
        val columns = arrayOf(BaseColumns._ID, "sura", "ayah", "text")
        arabicSearcher.runQuery(db, sql, searchArg, query, true, columns).use { cursor ->
          while (cursor.moveToNext() && results.size < limit) {
            val sura = cursor.getInt(1)
            val ayah = cursor.getInt(2)
            val snippet = cleanSnippetText(cursor.getString(3).orEmpty())
            val surah = surahs.getOrNull(sura - 1) ?: continue
            results.add(
              ReelsAyahSearchResult(
                sura = sura,
                ayah = ayah,
                surahName = surah.name,
                arabicSurahName = surah.arabicName,
                snippet = snippet,
                arabicPreview = "",
                matchedSourceLabel = "العربية",
                isArabicMatch = true
              )
            )
          }
        }
      }
    } catch (e: Exception) {
      Timber.w(e, "Arabic search failed for query: %s", query)
    }
    return results
  }

  private fun searchTranslationDatabase(
    context: Context,
    item: ReelsTranslationItem,
    query: String,
    surahs: List<ReelsSurahInfo>,
    limit: Int
  ): List<ReelsAyahSearchResult> {
    val dbFile = ReelsTranslationCatalog.getDatabaseFile(context, item.fileName)
    if (!dbFile.exists() || dbFile.length() == 0L) return emptyList()

    val results = mutableListOf<ReelsAyahSearchResult>()
    try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        val defaultSearcher = DefaultSearcher(MATCH_START_TOKEN, MATCH_END_TOKEN, "…")
        val sanitizedFts = sanitizeFtsQuery(query)
        val sqlLimit = limit * 3
        var foundViaFts = false

        if (sanitizedFts.isNotBlank()) {
          runCatching {
            val ftsSql = defaultSearcher.getQuery(
              withSnippets = false,
              hasFTS = true,
              table = "verses",
              columns = "rowid as ${BaseColumns._ID}, sura, ayah",
              searchColumn = "text"
            ) + " LIMIT $sqlLimit"
            val matchArg = defaultSearcher.processSearchText(sanitizedFts, hasFTS = true)
            db.rawQuery(ftsSql, arrayOf(matchArg)).use { cursor ->
              while (cursor.moveToNext() && results.size < limit) {
                foundViaFts = true
                val sura = cursor.getInt(1)
                val ayah = cursor.getInt(2)
                val raw = cursor.getString(3).orEmpty()
                val snippet = buildCleanSearchSnippet(raw, query) ?: continue
                val surah = surahs.getOrNull(sura - 1) ?: continue
                results.add(
                  ReelsAyahSearchResult(
                    sura = sura,
                    ayah = ayah,
                    surahName = surah.name,
                    arabicSurahName = surah.arabicName,
                    snippet = snippet,
                    arabicPreview = "",
                    matchedSourceLabel = item.languageNative,
                    isArabicMatch = false
                  )
                )
              }
            }
          }
        }

        // Fallback LIKE scan for Indic/non-ASCII combining scripts or punctuation phrases
        if (!foundViaFts && results.isEmpty()) {
          val likeSql = defaultSearcher.getQuery(
            withSnippets = false,
            hasFTS = false,
            table = "verses",
            columns = "rowid as ${BaseColumns._ID}, sura, ayah",
            searchColumn = "text"
          ) + " LIMIT $sqlLimit"
          val likeArg = defaultSearcher.processSearchText(query, hasFTS = false)
          db.rawQuery(likeSql, arrayOf(likeArg)).use { cursor ->
            while (cursor.moveToNext() && results.size < limit) {
              val sura = cursor.getInt(1)
              val ayah = cursor.getInt(2)
              val raw = cursor.getString(3).orEmpty()
              val snippet = buildCleanSearchSnippet(raw, query) ?: continue
              val surah = surahs.getOrNull(sura - 1) ?: continue
              results.add(
                ReelsAyahSearchResult(
                  sura = sura,
                  ayah = ayah,
                  surahName = surah.name,
                  arabicSurahName = surah.arabicName,
                  snippet = snippet,
                  arabicPreview = "",
                  matchedSourceLabel = item.languageNative,
                  isArabicMatch = false
                )
              )
            }
          }
        }
      }
    } catch (e: Exception) {
      Timber.w(e, "Translation search failed for %s", item.fileName)
    }
    return results
  }

  private fun enrichWithArabicPreview(
    context: Context,
    hits: List<ReelsAyahSearchResult>
  ): List<ReelsAyahSearchResult> {
    if (hits.isEmpty()) return hits
    val dbFile = ReelsQuranRepository.ensureDatabaseAssetExtracted(context, ARABIC_DB_ASSET)
    if (!dbFile.exists() || dbFile.length() == 0L) return hits

    return try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        hits.map { hit ->
          if (hit.arabicPreview.isNotEmpty()) {
            hit
          } else {
            val preview = queryArabicRow(db, hit.sura, hit.ayah).orEmpty()
            hit.copy(arabicPreview = preview)
          }
        }
      }
    } catch (_: Exception) {
      hits
    }
  }

  private fun querySingleArabicText(context: Context, sura: Int, ayah: Int): String? {
    val dbFile = ReelsQuranRepository.ensureDatabaseAssetExtracted(context, ARABIC_DB_ASSET)
    if (!dbFile.exists() || dbFile.length() == 0L) return null
    return try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        queryArabicRow(db, sura, ayah)
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun queryArabicRow(db: SQLiteDatabase, sura: Int, ayah: Int): String? {
    db.query(
      "arabic_text",
      arrayOf("text"),
      "sura = $sura AND ayah = $ayah",
      null,
      null,
      null,
      null,
      "1"
    ).use { cursor ->
      if (cursor.moveToFirst()) {
        val raw = cursor.getString(0).orEmpty().trim()
        return ArabicBasmallahHelper.getAyahWithoutBasmallah(sura, ayah, raw)
      }
    }
    return null
  }

  internal fun cleanSnippetText(raw: String): String {
    return ReelsQuranRepository.stripInlineFootnoteMarkers(raw)
      .replace(Regex("[ \\t\\n]+"), " ")
      .trim()
  }

  /**
   * Strips inline `[[...]]` footnotes before excerpting/highlighting so footnote commentary
   * never leaks into search results and footnote-only FTS hits are skipped.
   */
  internal fun buildCleanSearchSnippet(
    rawText: String,
    query: String,
    maxLength: Int = 190
  ): String? {
    val cleaned = cleanSnippetText(rawText)
    if (cleaned.isEmpty()) return null
    val trimmedQuery = query.trim()
    val tokens = sanitizeFtsQuery(trimmedQuery)
      .split(' ')
      .filter { it.length >= 2 }
      .ifEmpty { if (trimmedQuery.isNotEmpty()) listOf(trimmedQuery) else emptyList() }
    if (tokens.isEmpty() || tokens.any { tok -> !cleaned.contains(tok, ignoreCase = true) }) {
      return null
    }

    val firstIdx = tokens
      .mapNotNull { tok -> cleaned.indexOf(tok, ignoreCase = true).takeIf { it >= 0 } }
      .minOrNull() ?: 0

    val windowText = if (cleaned.length <= maxLength) {
      cleaned
    } else {
      val rawStart = (firstIdx - maxLength / 3).coerceAtLeast(0)
      val snappedStart = if (rawStart > 0) {
        cleaned.indexOf(' ', rawStart).takeIf { it in rawStart until (firstIdx + 1) }?.plus(1) ?: rawStart
      } else {
        0
      }
      val rawEnd = (snappedStart + maxLength).coerceAtMost(cleaned.length)
      val snappedEnd = if (rawEnd < cleaned.length) {
        cleaned.lastIndexOf(' ', rawEnd).takeIf { it > snappedStart + maxLength / 2 } ?: rawEnd
      } else {
        cleaned.length
      }
      buildString {
        if (snappedStart > 0) append("… ")
        append(cleaned.substring(snappedStart, snappedEnd).trim())
        if (snappedEnd < cleaned.length) append(" …")
      }
    }

    return highlightTokensCaseInsensitive(windowText, tokens)
  }

  internal fun sanitizeFtsQuery(raw: String): String {
    return ftsUnsafeRegex.replace(raw, " ")
      .trim()
      .replace(Regex("\\s+"), " ")
  }

  private fun highlightTokensCaseInsensitive(text: String, tokens: List<String>): String {
    if (tokens.isEmpty()) return text
    val pattern = tokens
      .distinctBy { it.lowercase() }
      .sortedByDescending { it.length }
      .joinToString("|") { Regex.escape(it) }
    val regex = Regex(pattern, RegexOption.IGNORE_CASE)
    return regex.replace(text) { m -> "$MATCH_START_TOKEN${m.value}$MATCH_END_TOKEN" }
  }
}
