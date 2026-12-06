package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.annotation.VisibleForTesting
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ReelsDailyVerseEntry(
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int,
  val tag: String? = null,
  val backgroundId: String? = null,
  val qariId: Int? = null
)

data class ReelsDailyVerseFeed(
  val version: Int = 1,
  val cacheTtlHours: Int? = null,
  val pinned: ReelsDailyVerseEntry? = null,
  val pinnedExpiresAt: String? = null,
  val fridayEntry: ReelsDailyVerseEntry? = null,
  val dateSchedule: Map<String, ReelsDailyVerseEntry> = emptyMap(),
  val verses: List<ReelsDailyVerseEntry> = emptyList(),
  val previewVerses: List<ReelsDailyVerseEntry> = emptyList()
)

object ReelsDailyVerseCatalog {
  private const val ASSET_FILE_NAME = "daily_verses.json"
  private const val CACHE_FILE_NAME = "daily_verses_cache.json"

  private const val CDN_RELEASE_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api/daily_verses.json"
  private const val CDN_TEST_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api-test/daily_verses.json"

  private val builtInFallbackVerses = listOf(
    ReelsDailyVerseEntry(sura = 94, startAyah = 5, endAyah = 6),
    ReelsDailyVerseEntry(sura = 2, startAyah = 286, endAyah = 286),
    ReelsDailyVerseEntry(sura = 13, startAyah = 28, endAyah = 28),
    ReelsDailyVerseEntry(sura = 14, startAyah = 7, endAyah = 7),
    ReelsDailyVerseEntry(sura = 2, startAyah = 152, endAyah = 152),
    ReelsDailyVerseEntry(sura = 39, startAyah = 53, endAyah = 53),
    ReelsDailyVerseEntry(sura = 2, startAyah = 255, endAyah = 255),
    ReelsDailyVerseEntry(sura = 65, startAyah = 3, endAyah = 3)
  )

  private val isoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}""")

  @Volatile
  private var memoryFeed: ReelsDailyVerseFeed? = null

  fun peekMemoryFeed(): ReelsDailyVerseFeed? = memoryFeed

  @VisibleForTesting
  internal fun clearMemoryFeedForTesting() {
    memoryFeed = null
  }

  fun defaultFeed(): ReelsDailyVerseFeed = ReelsDailyVerseFeed(
    version = 1,
    fridayEntry = ReelsDailyVerseEntry(sura = 18, startAyah = 10, endAyah = 10, tag = "friday"),
    verses = builtInFallbackVerses
  )

  private fun loadCachedOnly(context: Context): ReelsDailyVerseFeed? {
    val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
    if (cacheFile.exists() && cacheFile.length() > 0L) {
      val parsed = runCatching { parseFeedJson(cacheFile.readText()) }.getOrNull()
      if (parsed != null && (parsed.verses.isNotEmpty() || parsed.pinned != null || parsed.previewVerses.isNotEmpty())) {
        return parsed
      }
    }
    return null
  }

  fun loadCachedOrBundledFeed(context: Context): ReelsDailyVerseFeed {
    val bundled = loadBundledAssetFeed(context)
    val resolved = loadCachedOnly(context)?.let { cached ->
      cached.withNonEmptyVerses().withBundledPreviewFallback(bundled)
    } ?: if (bundled != null && (bundled.verses.isNotEmpty() || bundled.pinned != null || bundled.previewVerses.isNotEmpty())) {
      bundled.withNonEmptyVerses()
    } else {
      defaultFeed()
    }
    memoryFeed = resolved
    return resolved
  }

  private fun loadBundledAssetFeed(context: Context): ReelsDailyVerseFeed? {
    return runCatching {
      context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
    }.getOrNull()?.let { parseFeedJson(it) }
  }

  fun fetchAndCacheFeed(
    context: Context,
    okHttpClient: OkHttpClient,
    forceRefresh: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    urlsOverride: List<String>? = null
  ): ReelsDailyVerseFeed {
    val bundled = loadBundledAssetFeed(context)
    if (!forceRefresh) {
      val cached = loadCachedOnly(context)
      if (cached != null && !ReelsApiCachePolicy.shouldFetch(
          context = context,
          apiKey = ReelsApiCachePolicy.KEY_DAILY_VERSES,
          forceRefresh = false,
          nowMs = nowMs
        )
      ) {
        return cached.withNonEmptyVerses().withBundledPreviewFallback(bundled).also {
          memoryFeed = it
        }
      }
    }

    val urls = urlsOverride ?: if (BuildConfig.DEBUG) {
      listOf(CDN_TEST_URL, CDN_RELEASE_URL)
    } else {
      listOf(CDN_RELEASE_URL)
    }

    for (url in urls) {
      try {
        val request = Request.Builder().url(url).build()
        okHttpClient.newCall(request).execute().use { response ->
          if (response.isSuccessful) {
            val body = response.body?.string().orEmpty()
            val parsed = parseFeedJson(body)
            if (parsed != null && (parsed.verses.isNotEmpty() || parsed.pinned != null)) {
              writeCacheAtomically(File(context.filesDir, CACHE_FILE_NAME), body)
              ReelsApiCachePolicy.recordFetch(
                context = context,
                apiKey = ReelsApiCachePolicy.KEY_DAILY_VERSES,
                cacheTtlHours = parsed.cacheTtlHours,
                nowMs = nowMs
              )
              return parsed.withNonEmptyVerses().withBundledPreviewFallback(bundled).also {
                memoryFeed = it
              }
            }
          }
        }
      } catch (e: Exception) {
        Timber.d(e, "Daily verse feed fetch skipped for %s", url)
      }
    }
    return loadCachedOrBundledFeed(context)
  }

  internal fun parseFeedJson(rawJson: String): ReelsDailyVerseFeed? {
    if (rawJson.isBlank()) return null
    return try {
      val root = JSONObject(rawJson)
      val version = root.optInt("version", 1)
      val cacheTtlHours = ReelsApiCachePolicy.parseCacheTtlHours(root)

      val pinnedObj = root.optJSONObject("pinned")
      val pinned = pinnedObj?.takeIf { it.optBoolean("active", true) }
        ?.let { parseValidatedEntry(it, defaultTag = "featured") }
      val pinnedExpiresAt = pinnedObj?.optString("expiresAt", "")?.takeIf { it.isNotBlank() }

      var fridayEntry: ReelsDailyVerseEntry? = null
      val dateSchedule = mutableMapOf<String, ReelsDailyVerseEntry>()
      val scheduleObj = root.optJSONObject("schedule")
      if (scheduleObj != null) {
        val keys = scheduleObj.keys()
        while (keys.hasNext()) {
          val key = keys.next().trim()
          val entryObj = scheduleObj.optJSONObject(key) ?: continue
          if (key.equals("friday", ignoreCase = true)) {
            fridayEntry = parseValidatedEntry(entryObj, defaultTag = "friday")
          } else if (isoDateRegex.matches(key)) {
            parseValidatedEntry(entryObj, defaultTag = "featured")?.let { entry ->
              dateSchedule[key] = entry
            }
          }
        }
      }

      val verses = mutableListOf<ReelsDailyVerseEntry>()
      val arr = root.optJSONArray("verses")
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val itemObj = arr.optJSONObject(i) ?: continue
          parseValidatedEntry(itemObj)?.let { verses.add(it) }
        }
      }

      val previewVerses = mutableListOf<ReelsDailyVerseEntry>()
      val previewArr = root.optJSONArray("preview")
      if (previewArr != null) {
        for (i in 0 until previewArr.length()) {
          val itemObj = previewArr.optJSONObject(i) ?: continue
          parseValidatedEntry(itemObj)?.let { previewVerses.add(it) }
        }
      }

      ReelsDailyVerseFeed(
        version = version,
        cacheTtlHours = cacheTtlHours,
        pinned = pinned,
        pinnedExpiresAt = pinnedExpiresAt,
        fridayEntry = fridayEntry,
        dateSchedule = dateSchedule,
        verses = verses,
        previewVerses = previewVerses
      )
    } catch (e: Exception) {
      Timber.w(e, "Failed parsing daily_verses.json")
      null
    }
  }

  private fun parseValidatedEntry(
    obj: JSONObject,
    defaultTag: String? = null
  ): ReelsDailyVerseEntry? {
    val quranInfo = ReelsQuranRepository.quranInfo
    val sura = obj.optInt("sura", -1)
    if (sura !in 1..114) return null
    val maxAyah = quranInfo.getNumberOfAyahs(sura)
    val startAyah = obj.optInt("startAyah", -1)
    if (startAyah !in 1..maxAyah) return null
    val endAyah = obj.optInt("endAyah", startAyah)
    if (endAyah !in startAyah..maxAyah) return null
    val rawTag = obj.optString("tag", "").trim().lowercase(Locale.US)
    val tag = rawTag.takeIf { it.isNotEmpty() } ?: defaultTag
    val backgroundId = obj.optString("backgroundId", "").trim().takeIf { it.isNotEmpty() }
    val qariId = if (obj.has("qariId") && !obj.isNull("qariId")) {
      obj.optInt("qariId", -1).takeIf { it >= 0 }
    } else {
      null
    }
    return ReelsDailyVerseEntry(
      sura = sura,
      startAyah = startAyah,
      endAyah = endAyah,
      tag = tag,
      backgroundId = backgroundId,
      qariId = qariId
    )
  }

  /**
   * [fridayCardOn]: the Jumu'ah card (ReelsFriday) takes over Friday's Al-Kahf reminder, so the
   * daily verse stays an ordinary one that day.
   */
  fun resolvePrimaryEntry(
    feed: ReelsDailyVerseFeed,
    now: Calendar = Calendar.getInstance(),
    fridayCardOn: Boolean = false
  ): ReelsDailyVerseEntry {
    val safeFeed = feed.withNonEmptyVerses()
    val todayIso = formatIsoDate(now)

    val pinned = safeFeed.pinned
    if (pinned != null && !isExpired(safeFeed.pinnedExpiresAt, todayIso)) {
      return if (pinned.tag == null) pinned.copy(tag = "featured") else pinned
    }

    safeFeed.dateSchedule[todayIso]?.let { scheduled ->
      return if (scheduled.tag == null) scheduled.copy(tag = "featured") else scheduled
    }

    if (!fridayCardOn && now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY && safeFeed.fridayEntry != null) {
      val friday = safeFeed.fridayEntry
      return if (friday.tag == null) friday.copy(tag = "friday") else friday
    }

    val dayOfYear = now.get(Calendar.DAY_OF_YEAR).coerceAtLeast(1)
    return safeFeed.verses[(dayOfYear - 1) % safeFeed.verses.size]
  }

  fun buildDeck(
    feed: ReelsDailyVerseFeed,
    now: Calendar = Calendar.getInstance(),
    fridayCardOn: Boolean = false
  ): List<ReelsDailyVerseEntry> {
    val safeFeed = feed.withNonEmptyVerses()
    val primary = resolvePrimaryEntry(safeFeed, now, fridayCardOn)
    val rest = safeFeed.verses.filterNot {
      it.sura == primary.sura && it.startAyah == primary.startAyah && it.endAyah == primary.endAyah
    }
    return listOf(primary) + rest
  }

  internal fun isExpired(expiresAt: String?, todayIsoDate: String): Boolean {
    if (expiresAt.isNullOrBlank()) return false
    val match = isoDateRegex.find(expiresAt.trim()) ?: return false
    return todayIsoDate > match.value
  }

  internal fun formatIsoDate(calendar: Calendar): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
      timeZone = calendar.timeZone
    }.format(calendar.time)
  }

  private fun writeCacheAtomically(targetFile: File, content: String) {
    targetFile.parentFile?.mkdirs()
    val tempFile = File.createTempFile("${targetFile.name}.", ".tmp", targetFile.parentFile)
    try {
      tempFile.writeText(content)
      if (!tempFile.renameTo(targetFile)) {
        targetFile.writeText(content)
      }
    } finally {
      tempFile.delete()
    }
  }

  private fun ReelsDailyVerseFeed.withNonEmptyVerses(): ReelsDailyVerseFeed {
    return if (verses.isNotEmpty()) this else copy(verses = builtInFallbackVerses)
  }

  private fun ReelsDailyVerseFeed.withBundledPreviewFallback(
    bundled: ReelsDailyVerseFeed?
  ): ReelsDailyVerseFeed {
    if (bundled == null) return this
    val hasTopicTaggedVerses = verses.any { entry ->
      val t = entry.tag?.lowercase(Locale.US)
      !t.isNullOrBlank() && t != "friday" && t != "featured"
    }
    val withPreview = if (previewVerses.isEmpty() && !hasTopicTaggedVerses && bundled.previewVerses.isNotEmpty()) {
      copy(previewVerses = bundled.previewVerses)
    } else {
      this
    }
    val remoteDefinesQaris = pinned?.qariId != null ||
      fridayEntry?.qariId != null ||
      dateSchedule.values.any { it.qariId != null } ||
      previewVerses.any { it.qariId != null } ||
      verses.any { it.qariId != null }
    if (remoteDefinesQaris) return withPreview

    val bundledQariByRef = buildMap {
      bundled.verses.forEach { entry ->
        if (entry.qariId != null) put(Triple(entry.sura, entry.startAyah, entry.endAyah), entry.qariId)
      }
      bundled.previewVerses.forEach { entry ->
        if (entry.qariId != null) put(Triple(entry.sura, entry.startAyah, entry.endAyah), entry.qariId)
      }
      bundled.fridayEntry?.let { entry ->
        if (entry.qariId != null) put(Triple(entry.sura, entry.startAyah, entry.endAyah), entry.qariId)
      }
    }
    if (bundledQariByRef.isEmpty()) return withPreview

    fun ReelsDailyVerseEntry.withBundledQariIfMissing(): ReelsDailyVerseEntry =
      if (qariId != null) this else copy(qariId = bundledQariByRef[Triple(sura, startAyah, endAyah)])

    return withPreview.copy(
      pinned = withPreview.pinned?.withBundledQariIfMissing(),
      fridayEntry = withPreview.fridayEntry?.withBundledQariIfMissing(),
      dateSchedule = withPreview.dateSchedule.mapValues { (_, entry) -> entry.withBundledQariIfMissing() },
      previewVerses = withPreview.previewVerses.map { it.withBundledQariIfMissing() },
      verses = withPreview.verses.map { it.withBundledQariIfMissing() }
    )
  }
}
