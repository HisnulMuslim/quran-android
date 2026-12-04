package com.quran.labs.androidquran.common.audio

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.quran.data.model.audio.Qari
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class DynamicQariEntry(
  val id: Int,
  val enabled: Boolean = true,
  val targets: Set<String> = emptySet(),
  val names: Map<String, String> = emptyMap(),
  val urlPattern: String? = null,
  val url: String? = null,
  val perAyahBaseUrl: String? = null,
  val path: String? = null,
  val db: String? = null,
  val dbPresent: Boolean = false,
  val hasGaplessAlternative: Boolean? = null,
  val databaseZipUrl: String? = null,
  val wordTimingSupport: Boolean? = null,
  val sortOrder: Int? = null
) {
  fun appliesTo(target: String): Boolean = targets.isEmpty() || target in targets
}

data class DynamicQariCatalogSnapshot(
  val version: Int = 1,
  val rawJson: String = "",
  val cacheTtlHours: Int = DynamicQariCatalog.DEFAULT_CACHE_TTL_HOURS,
  val replaceBaseList: Boolean = false,
  val defaultQariId: Int? = null,
  val videoDefaultQariId: Int? = null,
  val defaultQariByPageType: Map<String, Int> = emptyMap(),
  val entries: List<DynamicQariEntry> = emptyList()
)

data class ResolvedVideoQariMeta(
  val qari: Qari,
  val perAyahBaseUrl: String? = null,
  val wordTimingSupport: Boolean? = null
)

/**
 * Shared dynamic reciter catalog (`qaris.json`) for both `:app` and `:videoquran`.
 * Supports OTA URL updates, timing DB zip overrides, default Qari changes, disabling
 * built-in reciters, reordering, and adding new reciters without an APK release.
 */
object DynamicQariCatalog {
  const val TARGET_APP = "app"
  const val TARGET_VIDEO = "video"

  const val CACHE_FILE_NAME = "dynamic_qaris_catalog_v1.json"
  const val DEFAULT_CACHE_TTL_HOURS = 24
  private const val MIN_CACHE_TTL_HOURS = 1
  private const val MAX_CACHE_TTL_HOURS = 168
  private const val PREFS_NAME = "dynamic_qaris_catalog_prefs"
  private const val KEY_LAST_FETCH_MS = "last_fetch_ms"
  private const val CDN_RELEASE_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api/qaris.json"
  private const val CDN_TEST_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api-test/qaris.json"

  @Volatile
  private var memorySnapshot: DynamicQariCatalogSnapshot? = null

  private val _catalogUpdates = MutableSharedFlow<DynamicQariCatalogSnapshot>(
    replay = 1,
    extraBufferCapacity = 1,
    onBufferOverflow = BufferOverflow.DROP_OLDEST
  )
  val catalogUpdates: SharedFlow<DynamicQariCatalogSnapshot> = _catalogUpdates.asSharedFlow()

  @VisibleForTesting
  fun clearMemoryCacheForTesting() {
    memorySnapshot = null
  }

  @VisibleForTesting
  fun resetFetchTimestampForTesting(context: Context) {
    val appCtx = context.applicationContext ?: context
    appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_LAST_FETCH_MS)
      .commit()
  }

  internal fun currentMemorySnapshotRaw(): String? = memorySnapshot?.rawJson

  fun effectiveRefreshIntervalMs(snapshot: DynamicQariCatalogSnapshot?): Long {
    val hours = (snapshot?.cacheTtlHours ?: DEFAULT_CACHE_TTL_HOURS)
      .coerceIn(MIN_CACHE_TTL_HOURS, MAX_CACHE_TTL_HOURS)
    return hours * 3_600_000L
  }

  fun shouldAutoFetch(
    context: Context,
    nowMs: Long = System.currentTimeMillis()
  ): Boolean {
    val appCtx = context.applicationContext ?: context
    val cached = loadCachedSnapshot(appCtx) ?: return true
    val lastFetchMs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getLong(KEY_LAST_FETCH_MS, 0L)
    if (lastFetchMs <= 0L || nowMs < lastFetchMs) return true
    return nowMs - lastFetchMs >= effectiveRefreshIntervalMs(cached)
  }

  fun loadCachedSnapshot(context: Context): DynamicQariCatalogSnapshot? {
    memorySnapshot?.let { return it }
    val appCtx = context.applicationContext ?: context
    val cacheFile = File(appCtx.filesDir, CACHE_FILE_NAME)
    val loaded = if (cacheFile.exists() && cacheFile.length() > 0L) {
      runCatching { parseCatalogJson(cacheFile.readText()) }.getOrNull()
    } else {
      null
    }
    if (loaded != null) {
      memorySnapshot = loaded
      _catalogUpdates.tryEmit(loaded)
    }
    return loaded
  }

  /**
   * Fetches `qaris.json` synchronously on a background thread and updates disk + memory caches.
   * Respects the cached `cacheTtlHours` (default 24h) unless [forceRefresh] is true or no
   * cached catalog exists yet. Returns `true` when a valid snapshot was fetched.
   */
  fun fetchAndCache(
    context: Context,
    okHttpClient: OkHttpClient,
    isDebug: Boolean = false,
    forceRefresh: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    urlsOverride: List<String>? = null
  ): Boolean {
    val appCtx = context.applicationContext ?: context
    if (!forceRefresh && !shouldAutoFetch(appCtx, nowMs)) {
      return false
    }
    val previousRaw = loadCachedSnapshot(appCtx)?.rawJson
    val urls = urlsOverride ?: if (isDebug) {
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
            val parsed = parseCatalogJson(body)
            if (parsed != null) {
              writeCacheAtomically(File(appCtx.filesDir, CACHE_FILE_NAME), body)
              appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_FETCH_MS, nowMs)
                .apply()
              memorySnapshot = parsed
              if (body != previousRaw) {
                _catalogUpdates.tryEmit(parsed)
              }
              return true
            }
          }
        }
      } catch (_: Exception) {
        // Continue to next endpoint and keep cached/offline catalog intact.
      }
    }
    return false
  }

  fun parseCatalogJson(rawJson: String): DynamicQariCatalogSnapshot? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return null
    return try {
      val root = JSONObject(trimmed)
      val version = root.optInt("version", 1)
      if (version < 1) return null

      val cacheTtlHours = root.optInt("cacheTtlHours", DEFAULT_CACHE_TTL_HOURS)
        .coerceIn(MIN_CACHE_TTL_HOURS, MAX_CACHE_TTL_HOURS)
      val replaceBaseList = root.optBoolean("replaceBaseList", false)
      val defaultQariId = root.optNullableInt("defaultQariId")
      val videoDefaultQariId = root.optNullableInt("videoDefaultQariId")
      val pageTypeDefaults = parsePageTypeDefaults(root.optJSONObject("defaultQariByPageType"))
      val entries = parseEntries(root.optJSONArray("qaris"))

      DynamicQariCatalogSnapshot(
        version = version,
        rawJson = trimmed,
        cacheTtlHours = cacheTtlHours,
        replaceBaseList = replaceBaseList,
        defaultQariId = defaultQariId,
        videoDefaultQariId = videoDefaultQariId,
        defaultQariByPageType = pageTypeDefaults,
        entries = entries
      )
    } catch (_: Exception) {
      null
    }
  }

  fun applyCatalogToBaseQaris(
    baseQaris: List<Qari>,
    snapshot: DynamicQariCatalogSnapshot?,
    target: String,
    locale: Locale = Locale.getDefault()
  ): List<Qari> {
    if (snapshot == null || snapshot.entries.isEmpty()) {
      return baseQaris
    }
    val relevantEntries = snapshot.entries.filter { it.appliesTo(target) }
    if (relevantEntries.isEmpty()) {
      return baseQaris
    }

    val entryById = LinkedHashMap<Int, DynamicQariEntry>()
    for (entry in relevantEntries) {
      entryById[entry.id] = entry
    }

    data class SortableQari(
      val order: Int,
      val hasExplicitOrder: Boolean,
      val originalIndex: Int,
      val qari: Qari
    )

    if (snapshot.replaceBaseList) {
      val baseById = baseQaris.associateBy { it.id }
      val replaced = ArrayList<SortableQari>(entryById.size)
      var idx = 0
      for (entry in entryById.values) {
        if (!entry.enabled) {
          idx++
          continue
        }
        val base = baseById[entry.id]
        val resolved = if (base != null) {
          mergeEntryOverBase(base, entry, locale)
        } else {
          createNewQari(entry, locale)
        }
        if (resolved != null) {
          replaced.add(
            SortableQari(
              order = entry.sortOrder ?: idx,
              hasExplicitOrder = entry.sortOrder != null,
              originalIndex = idx,
              qari = resolved
            )
          )
        }
        idx++
      }
      if (replaced.isEmpty()) {
        return baseQaris
      }
      return replaced
        .sortedWith(compareBy<SortableQari> { it.order }.thenBy { !it.hasExplicitOrder }.thenBy { it.originalIndex })
        .map { it.qari }
    }

    val merged = ArrayList<SortableQari>(baseQaris.size + relevantEntries.size)
    val baseIds = HashSet<Int>(baseQaris.size * 2)

    baseQaris.forEachIndexed { index, base ->
      baseIds.add(base.id)
      val overrideEntry = entryById[base.id]
      if (overrideEntry == null) {
        merged.add(SortableQari(index, false, index, base))
      } else if (overrideEntry.enabled) {
        val updated = mergeEntryOverBase(base, overrideEntry, locale)
        val hasExplicit = overrideEntry.sortOrder != null
        merged.add(SortableQari(overrideEntry.sortOrder ?: index, hasExplicit, index, updated))
      }
    }

    var additionIndex = 0
    for (entry in entryById.values) {
      if (entry.id in baseIds || !entry.enabled) continue
      val created = createNewQari(entry, locale) ?: continue
      val fallbackOrder = baseQaris.size + additionIndex
      val hasExplicit = entry.sortOrder != null
      merged.add(SortableQari(entry.sortOrder ?: (1000 + additionIndex), hasExplicit, fallbackOrder, created))
      additionIndex++
    }

    return merged
      .sortedWith(compareBy<SortableQari> { it.order }.thenBy { !it.hasExplicitOrder }.thenBy { it.originalIndex })
      .map { it.qari }
  }

  /**
   * Resolves the `:videoquran` Qari list alongside per-Qari dynamic metadata
   * (`perAyahBaseUrl` and `wordTimingSupport`).
   */
  fun resolveVideoQarisWithMeta(
    baseQaris: List<Qari>,
    snapshot: DynamicQariCatalogSnapshot?,
    locale: Locale = Locale.getDefault()
  ): List<ResolvedVideoQariMeta> {
    val mergedQaris = applyCatalogToBaseQaris(
      baseQaris = baseQaris,
      snapshot = snapshot,
      target = TARGET_VIDEO,
      locale = locale
    )
    if (snapshot == null) {
      return mergedQaris.map { ResolvedVideoQariMeta(qari = it) }
    }
    val metaById = snapshot.entries
      .filter { it.appliesTo(TARGET_VIDEO) && it.enabled }
      .associateBy { it.id }

    return mergedQaris.map { qari ->
      val entry = metaById[qari.id]
      ResolvedVideoQariMeta(
        qari = qari,
        perAyahBaseUrl = entry?.perAyahBaseUrl,
        wordTimingSupport = entry?.wordTimingSupport
      )
    }
  }

  fun resolveWordTimingSupport(
    context: Context,
    qariId: Int,
    target: String = TARGET_VIDEO
  ): Boolean? {
    val snapshot = loadCachedSnapshot(context) ?: return null
    return snapshot.entries
      .firstOrNull { it.id == qariId && it.appliesTo(target) && it.enabled }
      ?.wordTimingSupport
  }

  fun resolveMemoryPerAyahBaseUrl(
    qariId: Int,
    target: String = TARGET_VIDEO
  ): String? {
    val snapshot = memorySnapshot ?: return null
    return snapshot.entries
      .firstOrNull { it.id == qariId && it.appliesTo(target) && it.enabled }
      ?.perAyahBaseUrl
  }

  fun resolveDefaultQariId(
    target: String,
    pageType: String? = null,
    availableIds: List<Int>,
    fallbackDefaultId: Int,
    snapshot: DynamicQariCatalogSnapshot?
  ): Int {
    val availableSet = availableIds.toHashSet()
    val configured = when (target) {
      TARGET_VIDEO -> snapshot?.videoDefaultQariId ?: snapshot?.defaultQariId
      else -> {
        val byPage = pageType?.trim()?.lowercase(Locale.US)
          ?.let { snapshot?.defaultQariByPageType?.get(it) }
        byPage ?: snapshot?.defaultQariId
      }
    }
    if (configured != null && configured in availableSet) {
      return configured
    }
    if (fallbackDefaultId in availableSet) {
      return fallbackDefaultId
    }
    return availableIds.firstOrNull() ?: fallbackDefaultId
  }

  fun resolveLocalizedName(
    names: Map<String, String>,
    locale: Locale = Locale.getDefault()
  ): String? {
    if (names.isEmpty()) return null
    val normalized = LinkedHashMap<String, String>(names.size)
    for ((k, v) in names) {
      val cleanKey = k.trim().lowercase(Locale.US)
      val cleanVal = v.trim()
      if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty()) {
        normalized[cleanKey] = cleanVal
      }
    }
    if (normalized.isEmpty()) return null

    val lang = normalizeLanguageCode(locale.language)
    val country = locale.country.trim().lowercase(Locale.US)
    val candidates = buildList {
      if (lang.isNotEmpty() && country.isNotEmpty()) {
        add("$lang-$country")
        add("${lang}_$country")
      }
      if (lang.isNotEmpty()) add(lang)
      add("en")
      add("ar")
    }
    for (key in candidates) {
      normalized[key]?.let { return it }
    }
    return normalized.values.firstOrNull()
  }

  private fun mergeEntryOverBase(base: Qari, entry: DynamicQariEntry, locale: Locale): Qari {
    val resolvedDb = if (entry.dbPresent) entry.db else base.db
    val resolvedIsGapless = !resolvedDb.isNullOrEmpty()
    val explicitPattern = entry.urlPattern ?: entry.url?.let { derivePatternFromBaseOrTemplate(it, resolvedIsGapless) }
    val resolvedUrl = entry.url
      ?.takeIf { '%' !in it && !it.endsWith(".mp3", ignoreCase = true) }
      ?.let(::ensureTrailingSlash)
      ?: entry.url?.let(::deriveBaseUrlFromPattern)
      ?: entry.urlPattern?.let(::deriveBaseUrlFromPattern)
      ?: base.url
    val resolvedPattern = explicitPattern ?: base.customUrlPattern
    val resolvedName = resolveLocalizedName(entry.names, locale) ?: base.customName
    return base.copy(
      url = resolvedUrl,
      path = entry.path ?: base.path,
      hasGaplessAlternative = entry.hasGaplessAlternative ?: base.hasGaplessAlternative,
      db = resolvedDb,
      customName = resolvedName,
      customDatabaseZipUrl = entry.databaseZipUrl ?: base.customDatabaseZipUrl,
      customUrlPattern = resolvedPattern
    )
  }

  private fun createNewQari(entry: DynamicQariEntry, locale: Locale): Qari? {
    val name = resolveLocalizedName(entry.names, locale) ?: return null
    val path = entry.path ?: return null
    val rawUrl = entry.url ?: entry.urlPattern ?: return null
    if (!rawUrl.startsWith("https://")) return null

    val isGapless = !entry.db.isNullOrEmpty()
    val resolvedPattern = entry.urlPattern ?: derivePatternFromBaseOrTemplate(rawUrl, isGapless)
    val resolvedBaseUrl = entry.url?.takeIf { '%' !in it && !it.endsWith(".mp3", ignoreCase = true) }
      ?.let { ensureTrailingSlash(it) }
      ?: deriveBaseUrlFromPattern(resolvedPattern)

    return Qari(
      id = entry.id,
      nameResource = R.string.qari_custom_fallback,
      url = resolvedBaseUrl,
      path = path,
      hasGaplessAlternative = entry.hasGaplessAlternative ?: false,
      db = entry.db,
      customName = name,
      customDatabaseZipUrl = entry.databaseZipUrl,
      customUrlPattern = resolvedPattern
    )
  }

  private fun parseEntries(array: JSONArray?): List<DynamicQariEntry> {
    if (array == null || array.length() == 0) return emptyList()
    val entries = ArrayList<DynamicQariEntry>(array.length())
    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      val id = obj.optInt("id", -1)
      if (id < 0) continue

      val targets = parseTargets(obj.optJSONArray("targets"))
      val names = parseNames(obj.optJSONObject("names"))
      val urlPattern = obj.optHttpsUrl("urlPattern")
      val url = obj.optHttpsUrl("url")
      val perAyahBaseUrl = obj.optHttpsUrl("perAyahBaseUrl")
      val databaseZipUrl = obj.optHttpsUrl("databaseZipUrl")
      val path = obj.optSafeRelativePath("path")
      val dbPresent = obj.has("db")
      val db = if (dbPresent && !obj.isNull("db")) {
        obj.optString("db", "").trim().takeIf { it.isNotEmpty() }
      } else {
        null
      }
      val hasGaplessAlt = if (obj.has("hasGaplessAlternative") && !obj.isNull("hasGaplessAlternative")) {
        obj.optBoolean("hasGaplessAlternative")
      } else {
        null
      }
      val wordTimingSupport = if (obj.has("wordTimingSupport") && !obj.isNull("wordTimingSupport")) {
        obj.optBoolean("wordTimingSupport")
      } else {
        null
      }

      entries.add(
        DynamicQariEntry(
          id = id,
          enabled = obj.optBoolean("enabled", true),
          targets = targets,
          names = names,
          urlPattern = urlPattern,
          url = url,
          perAyahBaseUrl = perAyahBaseUrl,
          path = path,
          db = db,
          dbPresent = dbPresent,
          hasGaplessAlternative = hasGaplessAlt,
          databaseZipUrl = databaseZipUrl,
          wordTimingSupport = wordTimingSupport,
          sortOrder = obj.optNullableInt("sortOrder")
        )
      )
    }
    return entries
  }

  private fun parsePageTypeDefaults(obj: JSONObject?): Map<String, Int> {
    if (obj == null) return emptyMap()
    val result = LinkedHashMap<String, Int>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val rawKey = keys.next().trim().lowercase(Locale.US)
      if (rawKey.isEmpty() || obj.isNull(rawKey)) continue
      val qariId = obj.optInt(rawKey, -1)
      if (qariId >= 0) {
        result[rawKey] = qariId
      }
    }
    return result
  }

  private fun parseTargets(array: JSONArray?): Set<String> {
    if (array == null || array.length() == 0) return emptySet()
    val result = LinkedHashSet<String>()
    for (i in 0 until array.length()) {
      val value = array.optString(i, "").trim().lowercase(Locale.US)
      if (value == TARGET_APP || value == TARGET_VIDEO) {
        result.add(value)
      }
    }
    return result
  }

  private fun parseNames(obj: JSONObject?): Map<String, String> {
    if (obj == null) return emptyMap()
    val names = LinkedHashMap<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      if (obj.isNull(key)) continue
      val value = obj.optString(key, "").trim()
      val cleanKey = key.trim().lowercase(Locale.US)
      if (cleanKey.isNotEmpty() && value.isNotEmpty()) {
        names[cleanKey] = value
      }
    }
    return names
  }

  private fun derivePatternFromBaseOrTemplate(url: String, isGapless: Boolean): String {
    if ('%' in url || url.endsWith(".mp3", ignoreCase = true)) {
      return url
    }
    return ensureTrailingSlash(url) + if (isGapless) "%03d.mp3" else "%03d%03d.mp3"
  }

  private fun deriveBaseUrlFromPattern(urlPattern: String): String {
    val slashIdx = urlPattern.lastIndexOf('/')
    return if (slashIdx >= 0) urlPattern.substring(0, slashIdx + 1) else urlPattern
  }

  private fun ensureTrailingSlash(url: String): String = if (url.endsWith('/')) url else "$url/"

  private fun normalizeLanguageCode(rawLanguage: String): String {
    return when (val clean = rawLanguage.trim().lowercase(Locale.US)) {
      "in" -> "id"
      "iw" -> "he"
      "ji" -> "yi"
      else -> clean
    }
  }

  private fun writeCacheAtomically(targetFile: File, content: String) {
    targetFile.parentFile?.mkdirs()
    val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
    tempFile.writeText(content)
    if (!tempFile.renameTo(targetFile)) {
      targetFile.writeText(content)
      tempFile.delete()
    }
  }

  private fun JSONObject.optNullableInt(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    val value = optInt(key, Int.MIN_VALUE)
    return value.takeIf { it >= 0 }
  }

  private fun JSONObject.optHttpsUrl(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val raw = optString(key, "").trim()
    return raw.takeIf { it.startsWith("https://") }
  }

  private fun JSONObject.optSafeRelativePath(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val raw = optString(key, "").trim().trim('/')
    if (raw.isEmpty() || ".." in raw || raw.contains('\\')) return null
    return raw
  }
}
