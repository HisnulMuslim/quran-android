package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.annotation.ColorInt
import androidx.appcompat.app.AppCompatDelegate
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings

enum class PreviewLoopMode(val prefValue: String, val loopTargetCount: Int) {
  AUTO_NEXT_1X("auto_next_1x", 1),
  LOOP_3X_NEXT("loop_3x_next", 3),
  LOOP_INFINITE("loop_infinite", -1);

  fun next(): PreviewLoopMode = when (this) {
    AUTO_NEXT_1X -> LOOP_3X_NEXT
    LOOP_3X_NEXT -> LOOP_INFINITE
    LOOP_INFINITE -> AUTO_NEXT_1X
  }

  companion object {
    fun fromPrefValue(raw: String?): PreviewLoopMode? = entries.firstOrNull { it.prefValue == raw }
  }
}

object ReelsPreferences {
  const val PREFS_NAME = "reels_prefs"

  const val APP_THEME_SYSTEM = 0
  const val APP_THEME_LIGHT = 1
  const val APP_THEME_DARK = 2

  const val DARK_STYLE_OBSIDIAN_EMERALD = 0
  const val DARK_STYLE_SMOKED_ESPRESSO = 1

  private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
  private const val KEY_SELECTED_LANGUAGE = "selected_language"
  private const val KEY_ACTIVE_TRANSLATIONS = "active_translations"
  private const val KEY_APP_THEME = "app_theme"
  private const val KEY_DARK_THEME_STYLE = "dark_theme_style"
  private const val KEY_READING_THEME = "reading_theme"
  private const val KEY_TRANSLATION_BLOCK_STYLE = "translation_block_style"
  private const val KEY_AYAH_TEXT_SIZE = "ayah_text_size"
  private const val KEY_TRANSLATION_TEXT_SIZE = "translation_text_size"
  private const val KEY_VIDEO_ARABIC_TEXT_SIZE = "video_arabic_text_size"
  private const val KEY_VIDEO_TRANSLATION_TEXT_SIZE = "video_translation_text_size"
  private const val KEY_ARABIC_FONT = "arabic_font"
  private const val KEY_INCLUDE_TRANSLATION = "include_translation"
  private const val KEY_WANT_ARABIC = "want_arabic_in_translation"
  private const val KEY_DEFAULT_QARI_ID = "default_qari_id"
  private const val KEY_PREVIEW_OVERRIDE_QARI_ID = "preview_override_qari_id"
  private const val KEY_LAST_READ_SURA = "last_read_sura"
  private const val KEY_LAST_READ_AYAH = "last_read_ayah"
  private const val KEY_DAILY_NOTIF_ENABLED = "daily_notif_enabled"
  private const val KEY_DAILY_NOTIF_HOUR = "daily_notif_hour"
  private const val KEY_DAILY_NOTIF_MINUTE = "daily_notif_minute"
  private const val KEY_DAILY_NOTIF_NEXT_TRIGGER_MS = "daily_notif_next_trigger_ms"
  private const val KEY_DAILY_NOTIF_LAST_HANDLED_MS = "daily_notif_last_handled_ms"
  private const val KEY_PREVIEW_AUTO_NEXT = "preview_auto_next"
  private const val KEY_PREVIEW_LOOP_MODE = "preview_loop_mode"
  private const val KEY_PLAYBACK_SPEED = "reader_playback_speed"
  private const val KEY_PREVIEW_SHOW_TRANSLATION = "preview_show_translation"
  private const val KEY_PREVIEW_MUTED = "preview_muted"
  private const val KEY_PREVIEW_MID_AYAH_HINT_MS = "preview_mid_ayah_hint_ms"
  private const val KEY_VIDEO_MODE_SHOW_TRANSLATION = "video_mode_show_translation"
  private const val KEY_VIDEO_MODE_BACKGROUND_ID = "video_mode_background_id"
  private const val KEY_VIDEO_MODE_IMAGE_MOTION = "video_mode_image_motion"
  private const val KEY_VIDEO_SILENT_FOCUS_MODE = "reels_video_silent_focus_mode"
  private const val KEY_VIDEO_HIFZ_BLUR = "reels_video_hifz_blur"
  private const val KEY_WORD_BY_WORD_HIGHLIGHT = "word_by_word_highlight"
  private const val KEY_WORD_HIGHLIGHT_COLOR = "word_highlight_color"
  private const val KEY_SPLIT_LONG_AYAHS = "video_split_long_ayahs"
  private const val KEY_TRANSLATION_VERSION_PREFIX = "translation_installed_ver_"
  private const val KEY_AUDIO_UPDATE_REVISION = "audio_update_revision"
  private const val KEY_AUDIO_UPDATE_LAST_CHECK_MS = "audio_update_last_check_ms"
  private const val MID_AYAH_HINT_COOLDOWN_MS = 24L * 60L * 60L * 1000L

  const val VIDEO_MODE_BG_GRADIENT_ONLY = "__gradient_only__"

  private const val NONE_SENTINEL = "__none__"
  private const val DEFAULT_AYAH_TEXT_SIZE = 24
  private const val DEFAULT_TRANSLATION_TEXT_SIZE = 16
  const val DEFAULT_QARI_ID = 9 // Abdulaziz Az-Zahrani
  const val RETIRED_QARI_AYMAN_SUWAID_ID = 20
  const val PREVIEW_QARI_AUTO = -1
  const val DEFAULT_AUDIO_UPDATE_REVISION = 40
  const val DEFAULT_DAILY_NOTIF_HOUR = 8
  const val DEFAULT_DAILY_NOTIF_MINUTE = 0

  private fun prefs(context: Context): SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun hasCompletedOnboarding(context: Context): Boolean =
    prefs(context).getBoolean(KEY_ONBOARDING_COMPLETED, false)

  fun setOnboardingCompleted(context: Context, completed: Boolean = true) {
    prefs(context).edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
  }

  fun getSelectedLanguageCode(context: Context): String =
    prefs(context).getString(KEY_SELECTED_LANGUAGE, "en") ?: "en"

  fun setSelectedLanguageCode(context: Context, languageCode: String) {
    prefs(context).edit().putString(KEY_SELECTED_LANGUAGE, languageCode).apply()
  }

  fun getActiveTranslationFileNames(context: Context): List<String> {
    val raw = prefs(context).getString(KEY_ACTIVE_TRANSLATIONS, null)
    return when {
      raw == null -> listOf(ReelsTranslationCatalog.BUNDLED_ENGLISH_DB)
      raw == NONE_SENTINEL || raw.isBlank() -> emptyList()
      else -> raw.split('|').filter { it.isNotBlank() }.distinct()
    }
  }

  fun setActiveTranslationFileNames(context: Context, fileNames: List<String>) {
    val distinct = fileNames.filter { it.isNotBlank() }.distinct()
    val encoded = if (distinct.isEmpty()) NONE_SENTINEL else distinct.joinToString("|")
    prefs(context).edit()
      .putString(KEY_ACTIVE_TRANSLATIONS, encoded)
      .putBoolean(KEY_INCLUDE_TRANSLATION, distinct.isNotEmpty())
      .apply()
  }

  fun selectSingleTranslation(context: Context, fileName: String, languageCode: String) {
    setSelectedLanguageCode(context, languageCode)
    setActiveTranslationFileNames(context, listOf(fileName))
    setIsIncludeTranslation(context, true)
  }

  fun selectArabicOnly(context: Context) {
    setSelectedLanguageCode(context, "ar")
    setActiveTranslationFileNames(context, emptyList())
    setWantArabicInTranslationView(context, true)
  }

  fun getAppThemeMode(context: Context): Int =
    prefs(context).getInt(KEY_APP_THEME, APP_THEME_SYSTEM)

  fun setAppThemeMode(context: Context, mode: Int, syncReadingTheme: Boolean = true) {
    val editor = prefs(context).edit().putInt(KEY_APP_THEME, mode)
    if (syncReadingTheme) {
      val targetReadingTheme = when (mode) {
        APP_THEME_DARK -> TranslationViewStyleSettings.THEME_NIGHT
        APP_THEME_LIGHT -> {
          val current = getReadingTheme(context)
          if (current == TranslationViewStyleSettings.THEME_NIGHT) {
            TranslationViewStyleSettings.THEME_SEPIA
          } else {
            current
          }
        }
        else -> {
          if (isSystemInDarkMode(context)) {
            TranslationViewStyleSettings.THEME_NIGHT
          } else {
            val current = getReadingTheme(context)
            if (current == TranslationViewStyleSettings.THEME_NIGHT) {
              TranslationViewStyleSettings.THEME_SEPIA
            } else {
              current
            }
          }
        }
      }
      editor.putInt(KEY_READING_THEME, targetReadingTheme)
    }
    editor.apply()
    syncAppCompatNightMode(context)
  }

  fun syncAppCompatNightMode(context: Context) {
    val nightMode = when (getAppThemeMode(context)) {
      APP_THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
      APP_THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
      else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }
    if (AppCompatDelegate.getDefaultNightMode() != nightMode) {
      AppCompatDelegate.setDefaultNightMode(nightMode)
    }
  }

  fun isAppDarkTheme(context: Context): Boolean {
    return when (getAppThemeMode(context)) {
      APP_THEME_DARK -> true
      APP_THEME_LIGHT -> false
      else -> isSystemInDarkMode(context)
    }
  }

  fun getDarkThemeStyle(context: Context): Int =
    prefs(context).getInt(KEY_DARK_THEME_STYLE, DARK_STYLE_OBSIDIAN_EMERALD).let { style ->
      if (style == DARK_STYLE_SMOKED_ESPRESSO) {
        DARK_STYLE_SMOKED_ESPRESSO
      } else {
        DARK_STYLE_OBSIDIAN_EMERALD
      }
    }

  fun setDarkThemeStyle(context: Context, style: Int) {
    val normalized = if (style == DARK_STYLE_SMOKED_ESPRESSO) {
      DARK_STYLE_SMOKED_ESPRESSO
    } else {
      DARK_STYLE_OBSIDIAN_EMERALD
    }
    prefs(context).edit().putInt(KEY_DARK_THEME_STYLE, normalized).apply()
  }

  fun getReadingTheme(context: Context): Int =
    prefs(context).getInt(
      KEY_READING_THEME,
      if (isSystemInDarkMode(context)) {
        TranslationViewStyleSettings.THEME_NIGHT
      } else {
        TranslationViewStyleSettings.THEME_SEPIA
      }
    )

  fun setReadingTheme(context: Context, theme: Int) {
    prefs(context).edit().putInt(KEY_READING_THEME, theme).apply()
  }

  fun getTranslationBlockStyle(context: Context): Int =
    prefs(context).getInt(
      KEY_TRANSLATION_BLOCK_STYLE,
      TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC
    ).coerceIn(
      TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC,
      TranslationViewStyleSettings.BLOCK_STYLE_LEFT_ACCENT
    )

  fun setTranslationBlockStyle(context: Context, style: Int) {
    prefs(context).edit().putInt(
      KEY_TRANSLATION_BLOCK_STYLE,
      style.coerceIn(
        TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC,
        TranslationViewStyleSettings.BLOCK_STYLE_LEFT_ACCENT
      )
    ).apply()
  }

  const val MIN_VIDEO_ARABIC_TEXT_SIZE = 18
  const val DEFAULT_VIDEO_ARABIC_TEXT_SIZE = 28
  const val MAX_VIDEO_ARABIC_TEXT_SIZE = 64
  const val MIN_VIDEO_TRANSLATION_TEXT_SIZE = 12
  const val MAX_VIDEO_TRANSLATION_TEXT_SIZE = 28

  fun getAyahTextSize(context: Context): Int =
    prefs(context).getInt(KEY_AYAH_TEXT_SIZE, DEFAULT_AYAH_TEXT_SIZE).coerceIn(14, 48)

  fun getTranslationTextSize(context: Context): Int =
    prefs(context).getInt(KEY_TRANSLATION_TEXT_SIZE, DEFAULT_TRANSLATION_TEXT_SIZE).coerceIn(12, 36)

  fun setTextSizes(context: Context, ayahTextSize: Int, translationTextSize: Int) {
    prefs(context).edit()
      .putInt(KEY_AYAH_TEXT_SIZE, ayahTextSize.coerceIn(14, 48))
      .putInt(KEY_TRANSLATION_TEXT_SIZE, translationTextSize.coerceIn(12, 36))
      .apply()
  }

  fun getVideoArabicTextSize(context: Context): Int {
    val p = prefs(context)
    val raw = if (p.contains(KEY_VIDEO_ARABIC_TEXT_SIZE)) {
      p.getInt(KEY_VIDEO_ARABIC_TEXT_SIZE, DEFAULT_AYAH_TEXT_SIZE)
    } else {
      getAyahTextSize(context)
    }
    return raw.coerceIn(MIN_VIDEO_ARABIC_TEXT_SIZE, MAX_VIDEO_ARABIC_TEXT_SIZE)
  }

  fun getVideoTranslationTextSize(context: Context): Int {
    val p = prefs(context)
    val raw = if (p.contains(KEY_VIDEO_TRANSLATION_TEXT_SIZE)) {
      p.getInt(KEY_VIDEO_TRANSLATION_TEXT_SIZE, DEFAULT_TRANSLATION_TEXT_SIZE)
    } else {
      getTranslationTextSize(context)
    }
    return raw.coerceIn(MIN_VIDEO_TRANSLATION_TEXT_SIZE, MAX_VIDEO_TRANSLATION_TEXT_SIZE)
  }

  fun setVideoTextSizes(context: Context, arabicTextSize: Int, translationTextSize: Int) {
    prefs(context).edit()
      .putInt(
        KEY_VIDEO_ARABIC_TEXT_SIZE,
        arabicTextSize.coerceIn(MIN_VIDEO_ARABIC_TEXT_SIZE, MAX_VIDEO_ARABIC_TEXT_SIZE)
      )
      .putInt(
        KEY_VIDEO_TRANSLATION_TEXT_SIZE,
        translationTextSize.coerceIn(MIN_VIDEO_TRANSLATION_TEXT_SIZE, MAX_VIDEO_TRANSLATION_TEXT_SIZE)
      )
      .apply()
  }

  fun resetTextSizes(context: Context) {
    setTextSizes(context, DEFAULT_AYAH_TEXT_SIZE, DEFAULT_TRANSLATION_TEXT_SIZE)
  }

  fun getArabicFont(context: Context): String =
    prefs(context).getString(KEY_ARABIC_FONT, TranslationViewStyleSettings.FONT_HAFS_BOLD)
      ?: TranslationViewStyleSettings.FONT_HAFS_BOLD

  fun setArabicFont(context: Context, fontAssetName: String) {
    prefs(context).edit().putString(KEY_ARABIC_FONT, fontAssetName).apply()
  }

  fun getWantArabicInTranslationView(context: Context): Boolean =
    prefs(context).getBoolean(KEY_WANT_ARABIC, true)

  fun setWantArabicInTranslationView(context: Context, wantArabic: Boolean) {
    prefs(context).edit().putBoolean(KEY_WANT_ARABIC, wantArabic).apply()
  }

  fun getIsIncludeTranslation(context: Context): Boolean =
    prefs(context).getBoolean(KEY_INCLUDE_TRANSLATION, true)

  fun setIsIncludeTranslation(context: Context, includeTranslation: Boolean) {
    prefs(context).edit().putBoolean(KEY_INCLUDE_TRANSLATION, includeTranslation).apply()
  }

  /**
   * Returns the user-saved default Qari ID only when explicitly chosen and not retired; returns null
   * so callers can honor dynamic remote defaults until the user makes a manual selection.
   */
  fun getExplicitDefaultQariId(context: Context): Int? {
    val p = prefs(context)
    if (!p.contains(KEY_DEFAULT_QARI_ID)) return null
    val saved = p.getInt(KEY_DEFAULT_QARI_ID, -1)
    if (saved < 0 || saved == RETIRED_QARI_AYMAN_SUWAID_ID) return null
    return saved
  }

  fun getDefaultQariId(context: Context): Int {
    val host = context.applicationContext as? ShareStudioHost
    if (host != null) {
      return host.shareStudioDependencies.getDefaultQariId()
    }
    val snapshot = DynamicQariCatalog.loadCachedSnapshot(context)
    val dynamicDefault = snapshot?.videoDefaultQariId ?: snapshot?.defaultQariId ?: DEFAULT_QARI_ID
    return getExplicitDefaultQariId(context) ?: dynamicDefault
  }

  fun setDefaultQariId(context: Context, qariId: Int) {
    prefs(context).edit().putInt(KEY_DEFAULT_QARI_ID, qariId).apply()
  }

  fun getPreviewQariOverrideId(context: Context): Int? {
    val saved = prefs(context).getInt(KEY_PREVIEW_OVERRIDE_QARI_ID, PREVIEW_QARI_AUTO)
    return saved.takeIf { it >= 0 && it != RETIRED_QARI_AYMAN_SUWAID_ID }
  }

  fun setPreviewQariOverrideId(context: Context, qariId: Int?) {
    prefs(context).edit()
      .putInt(KEY_PREVIEW_OVERRIDE_QARI_ID, qariId ?: PREVIEW_QARI_AUTO)
      .apply()
  }

  fun saveLastRead(context: Context, sura: Int, ayah: Int = 1) {
    prefs(context).edit()
      .putInt(KEY_LAST_READ_SURA, sura.coerceIn(1, 114))
      .putInt(KEY_LAST_READ_AYAH, ayah.coerceAtLeast(1))
      .apply()
  }

  fun getLastRead(context: Context): Pair<Int, Int>? {
    val p = prefs(context)
    val sura = p.getInt(KEY_LAST_READ_SURA, -1)
    if (sura !in 1..114) return null
    val ayah = p.getInt(KEY_LAST_READ_AYAH, 1).coerceAtLeast(1)
    return sura to ayah
  }

  fun isDailyNotificationEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_DAILY_NOTIF_ENABLED, false)

  fun setDailyNotificationEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_DAILY_NOTIF_ENABLED, enabled).apply()
  }

  val SUPPORTED_PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f)

  fun getPreviewLoopMode(context: Context): PreviewLoopMode {
    val sp = prefs(context)
    val explicit = PreviewLoopMode.fromPrefValue(sp.getString(KEY_PREVIEW_LOOP_MODE, null))
    if (explicit != null) return explicit
    return if (sp.getBoolean(KEY_PREVIEW_AUTO_NEXT, true)) {
      PreviewLoopMode.AUTO_NEXT_1X
    } else {
      PreviewLoopMode.LOOP_INFINITE
    }
  }

  fun setPreviewLoopMode(context: Context, mode: PreviewLoopMode) {
    prefs(context).edit()
      .putString(KEY_PREVIEW_LOOP_MODE, mode.prefValue)
      .putBoolean(KEY_PREVIEW_AUTO_NEXT, mode != PreviewLoopMode.LOOP_INFINITE)
      .apply()
  }

  fun isPreviewAutoNextEnabled(context: Context): Boolean =
    getPreviewLoopMode(context) != PreviewLoopMode.LOOP_INFINITE

  fun setPreviewAutoNextEnabled(context: Context, enabled: Boolean) {
    setPreviewLoopMode(
      context = context,
      mode = if (enabled) PreviewLoopMode.AUTO_NEXT_1X else PreviewLoopMode.LOOP_INFINITE
    )
  }

  fun normalizePlaybackSpeed(raw: Float): Float {
    return SUPPORTED_PLAYBACK_SPEEDS.minByOrNull { kotlin.math.abs(it - raw) } ?: 1.0f
  }

  fun getPlaybackSpeed(context: Context): Float {
    val saved = prefs(context).getFloat(KEY_PLAYBACK_SPEED, 1.0f)
    return normalizePlaybackSpeed(saved)
  }

  fun setPlaybackSpeed(context: Context, speed: Float) {
    val normalized = normalizePlaybackSpeed(speed)
    prefs(context).edit().putFloat(KEY_PLAYBACK_SPEED, normalized).apply()
  }

  fun isPreviewTranslationEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_PREVIEW_SHOW_TRANSLATION, true)

  fun setPreviewTranslationEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_PREVIEW_SHOW_TRANSLATION, enabled).apply()
  }

  fun isPreviewMuted(context: Context): Boolean =
    prefs(context).getBoolean(KEY_PREVIEW_MUTED, false)

  fun setPreviewMuted(context: Context, muted: Boolean) {
    prefs(context).edit().putBoolean(KEY_PREVIEW_MUTED, muted).apply()
  }

  fun isVideoModeTranslationEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_VIDEO_MODE_SHOW_TRANSLATION, true)

  fun setVideoModeTranslationEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_VIDEO_MODE_SHOW_TRANSLATION, enabled).apply()
  }

  fun getVideoModeBackgroundId(context: Context): String? =
    prefs(context).getString(KEY_VIDEO_MODE_BACKGROUND_ID, null)?.takeIf { it.isNotBlank() }

  fun setVideoModeBackgroundId(context: Context, backgroundId: String?) {
    prefs(context).edit().apply {
      if (backgroundId.isNullOrBlank()) {
        remove(KEY_VIDEO_MODE_BACKGROUND_ID)
      } else {
        putString(KEY_VIDEO_MODE_BACKGROUND_ID, backgroundId)
      }
    }.apply()
  }

  fun isVideoModeImageMotionEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_VIDEO_MODE_IMAGE_MOTION, true)

  fun setVideoModeImageMotionEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_VIDEO_MODE_IMAGE_MOTION, enabled).apply()
  }

  fun isWordByWordHighlightEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_WORD_BY_WORD_HIGHLIGHT, true)

  fun setWordByWordHighlightEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_WORD_BY_WORD_HIGHLIGHT, enabled).apply()
  }

  /** Colour of the recited word in Video Mode and For You (iOS VQSettings.wordHighlightColor). */
  fun getWordHighlightColor(context: Context): ReelsWordHighlightColor =
    ReelsWordHighlightColor.fromId(prefs(context).getString(KEY_WORD_HIGHLIGHT_COLOR, null))

  fun setWordHighlightColor(context: Context, color: ReelsWordHighlightColor) {
    prefs(context).edit().putString(KEY_WORD_HIGHLIGHT_COLOR, color.id).apply()
  }

  /** Video Mode: show an ayah too long for the screen in parts, split at its pause marks. */
  fun isSplitLongAyahsEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_SPLIT_LONG_AYAHS, true)

  fun setSplitLongAyahsEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_SPLIT_LONG_AYAHS, enabled).apply()
  }

  @Volatile
  private var previewMidAyahHintShownInProcess = false
  private val previewMidAyahHintLock = Any()

  /**
   * Returns true at most once per app process launch and no more than once every 24 hours so
   * gentle mid-ayah swipe etiquette hints never repeat across app minimizes or frequent sessions.
   */
  fun consumePreviewMidAyahSwipeHintIfEligible(
    context: Context,
    nowMs: Long = System.currentTimeMillis()
  ): Boolean {
    if (previewMidAyahHintShownInProcess) return false
    synchronized(previewMidAyahHintLock) {
      if (previewMidAyahHintShownInProcess) return false
      val sp = prefs(context)
      val lastShownMs = sp.getLong(KEY_PREVIEW_MID_AYAH_HINT_MS, 0L)
      if (lastShownMs > 0L && nowMs - lastShownMs < MID_AYAH_HINT_COOLDOWN_MS) {
        previewMidAyahHintShownInProcess = true
        return false
      }
      previewMidAyahHintShownInProcess = true
      sp.edit().putLong(KEY_PREVIEW_MID_AYAH_HINT_MS, nowMs).apply()
      return true
    }
  }

  internal fun resetPreviewMidAyahHintProcessStateForTest() {
    synchronized(previewMidAyahHintLock) {
      previewMidAyahHintShownInProcess = false
    }
  }

  fun getDailyNotificationHour(context: Context): Int =
    prefs(context).getInt(KEY_DAILY_NOTIF_HOUR, DEFAULT_DAILY_NOTIF_HOUR).coerceIn(0, 23)

  fun getDailyNotificationMinute(context: Context): Int =
    prefs(context).getInt(KEY_DAILY_NOTIF_MINUTE, DEFAULT_DAILY_NOTIF_MINUTE).coerceIn(0, 59)

  fun setDailyNotificationTime(context: Context, hour: Int, minute: Int) {
    prefs(context).edit()
      .putInt(KEY_DAILY_NOTIF_HOUR, hour.coerceIn(0, 23))
      .putInt(KEY_DAILY_NOTIF_MINUTE, minute.coerceIn(0, 59))
      .remove(KEY_DAILY_NOTIF_LAST_HANDLED_MS)
      .apply()
  }

  fun clearDailyNotificationLastHandledMs(context: Context) {
    synchronized(dailyNotifLock) {
      prefs(context).edit().remove(KEY_DAILY_NOTIF_LAST_HANDLED_MS).apply()
    }
  }

  fun getDailyNotificationNextTriggerMs(context: Context): Long =
    prefs(context).getLong(KEY_DAILY_NOTIF_NEXT_TRIGGER_MS, 0L)

  fun setDailyNotificationNextTriggerMs(context: Context, triggerAtMs: Long) {
    prefs(context).edit()
      .putLong(KEY_DAILY_NOTIF_NEXT_TRIGGER_MS, triggerAtMs)
      .apply()
  }

  private val dailyNotifLock = Any()

  /**
   * Atomically records [triggerAtMs] as handled so AlarmManager and backup WorkManager never
   * double-notify for the same scheduled occurrence.
   */
  fun tryMarkDailyNotificationTriggerHandled(context: Context, triggerAtMs: Long): Boolean {
    if (triggerAtMs <= 0L) return true
    synchronized(dailyNotifLock) {
      val sp = prefs(context)
      val lastHandled = sp.getLong(KEY_DAILY_NOTIF_LAST_HANDLED_MS, 0L)
      if (lastHandled > 0L && triggerAtMs <= lastHandled) {
        return false
      }
      sp.edit().putLong(KEY_DAILY_NOTIF_LAST_HANDLED_MS, triggerAtMs).commit()
      return true
    }
  }

  @ColorInt
  fun resolveReadingBackgroundColor(readingTheme: Int): Int {
    return when (readingTheme) {
      TranslationViewStyleSettings.THEME_NIGHT -> 0xFF101010.toInt()
      TranslationViewStyleSettings.THEME_SEPIA -> 0xFFFFFDF9.toInt()
      TranslationViewStyleSettings.THEME_SAGE -> 0xFFEEF5F0.toInt()
      TranslationViewStyleSettings.THEME_SLATE -> 0xFF1E242B.toInt()
      else -> 0xFFFFFFFF.toInt()
    }
  }

  fun isSystemInDarkMode(context: Context): Boolean {
    val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return nightFlags == Configuration.UI_MODE_NIGHT_YES
  }

  fun getInstalledTranslationVersion(context: Context, fileName: String): Int {
    if (fileName.isBlank()) return 0
    return prefs(context).getInt("$KEY_TRANSLATION_VERSION_PREFIX$fileName", 0).coerceAtLeast(0)
  }

  fun setInstalledTranslationVersion(context: Context, fileName: String, version: Int) {
    if (fileName.isBlank() || version <= 0) return
    prefs(context).edit().putInt("$KEY_TRANSLATION_VERSION_PREFIX$fileName", version).apply()
  }

  fun clearInstalledTranslationVersion(context: Context, fileName: String) {
    if (fileName.isBlank()) return
    prefs(context).edit().remove("$KEY_TRANSLATION_VERSION_PREFIX$fileName").apply()
  }

  fun getAudioUpdateRevision(context: Context): Int =
    prefs(context).getInt(KEY_AUDIO_UPDATE_REVISION, DEFAULT_AUDIO_UPDATE_REVISION).coerceAtLeast(0)

  fun setAudioUpdateRevision(context: Context, revision: Int) {
    prefs(context).edit().putInt(KEY_AUDIO_UPDATE_REVISION, revision.coerceAtLeast(0)).apply()
  }

  fun getAudioUpdateLastCheckMs(context: Context): Long =
    prefs(context).getLong(KEY_AUDIO_UPDATE_LAST_CHECK_MS, 0L).coerceAtLeast(0L)

  fun setAudioUpdateLastCheckMs(context: Context, timestampMs: Long) {
    prefs(context).edit().putLong(KEY_AUDIO_UPDATE_LAST_CHECK_MS, timestampMs.coerceAtLeast(0L)).apply()
  }

  fun isVideoSilentFocusMode(context: Context): Boolean =
    prefs(context).getBoolean(KEY_VIDEO_SILENT_FOCUS_MODE, false)

  fun setVideoSilentFocusMode(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_VIDEO_SILENT_FOCUS_MODE, enabled).apply()
  }

  fun isVideoHifzBlurEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_VIDEO_HIFZ_BLUR, false)

  fun setVideoHifzBlurEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_VIDEO_HIFZ_BLUR, enabled).apply()
  }
}
