package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Shared client cache-TTL policy for remote JSON manifests in `:videoquran`
 * (`translations_reels.json`, `daily_verses.json`, `audio_updates_v*.json`).
 * Persists last fetch timestamp and optional server-supplied `cacheTtlHours` per endpoint key.
 */
internal object ReelsApiCachePolicy {
  const val KEY_TRANSLATIONS = "translations_reels"
  const val KEY_DAILY_VERSES = "daily_verses"
  const val KEY_AUDIO_UPDATES = "audio_updates"

  const val DEFAULT_TTL_HOURS = 24
  const val MIN_TTL_HOURS = 1
  const val MAX_STANDARD_TTL_HOURS = 168
  const val MAX_AUDIO_UPDATES_TTL_HOURS = 720

  private const val PREFS_NAME = "reels_api_cache_policy_prefs"
  private const val PREFIX_LAST_FETCH_MS = "last_fetch_ms_"
  private const val PREFIX_TTL_HOURS = "ttl_hours_"

  private fun prefs(context: Context): SharedPreferences {
    val appCtx = context.applicationContext ?: context
    return appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  }

  fun parseCacheTtlHours(
    root: JSONObject,
    defaultHours: Int = DEFAULT_TTL_HOURS,
    minHours: Int = MIN_TTL_HOURS,
    maxHours: Int = MAX_STANDARD_TTL_HOURS
  ): Int? {
    if (!root.has("cacheTtlHours") || root.isNull("cacheTtlHours")) return null
    return root.optInt("cacheTtlHours", defaultHours).coerceIn(minHours, maxHours)
  }

  fun effectiveTtlMs(
    context: Context,
    apiKey: String,
    defaultHours: Int = DEFAULT_TTL_HOURS,
    minHours: Int = MIN_TTL_HOURS,
    maxHours: Int = MAX_STANDARD_TTL_HOURS
  ): Long {
    val stored = prefs(context).getInt(PREFIX_TTL_HOURS + apiKey, 0)
    val resolvedHours = if (stored > 0) stored else defaultHours
    return resolvedHours.coerceIn(minHours, maxHours) * 3_600_000L
  }

  fun shouldFetch(
    context: Context,
    apiKey: String,
    defaultHours: Int = DEFAULT_TTL_HOURS,
    minHours: Int = MIN_TTL_HOURS,
    maxHours: Int = MAX_STANDARD_TTL_HOURS,
    forceRefresh: Boolean = false,
    nowMs: Long = System.currentTimeMillis()
  ): Boolean {
    if (forceRefresh) return true
    val lastFetchMs = prefs(context).getLong(PREFIX_LAST_FETCH_MS + apiKey, 0L)
    if (lastFetchMs <= 0L || nowMs < lastFetchMs) return true
    val ttlMs = effectiveTtlMs(
      context = context,
      apiKey = apiKey,
      defaultHours = defaultHours,
      minHours = minHours,
      maxHours = maxHours
    )
    return nowMs - lastFetchMs >= ttlMs
  }

  fun recordFetch(
    context: Context,
    apiKey: String,
    cacheTtlHours: Int?,
    defaultHours: Int = DEFAULT_TTL_HOURS,
    minHours: Int = MIN_TTL_HOURS,
    maxHours: Int = MAX_STANDARD_TTL_HOURS,
    preserveExistingTtlWhenNull: Boolean = false,
    nowMs: Long = System.currentTimeMillis()
  ) {
    val editor = prefs(context).edit()
      .putLong(PREFIX_LAST_FETCH_MS + apiKey, nowMs)
    if (cacheTtlHours != null) {
      editor.putInt(PREFIX_TTL_HOURS + apiKey, cacheTtlHours.coerceIn(minHours, maxHours))
    } else if (!preserveExistingTtlWhenNull) {
      editor.putInt(PREFIX_TTL_HOURS + apiKey, defaultHours.coerceIn(minHours, maxHours))
    }
    editor.apply()
  }

  fun resetForTesting(context: Context, apiKey: String? = null) {
    val editor = prefs(context).edit()
    if (apiKey == null) {
      editor.clear()
    } else {
      editor.remove(PREFIX_LAST_FETCH_MS + apiKey)
      editor.remove(PREFIX_TTL_HOURS + apiKey)
    }
    editor.commit()
  }
}
