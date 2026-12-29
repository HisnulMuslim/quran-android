package com.quran.myprayers.core

import android.content.Context
import android.content.SharedPreferences
import com.quran.myprayers.widget.SalahWidgets
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val key: String) {
  SYSTEM("system"),
  DARK("dark"),
  LIGHT("light");

  companion object {
    fun fromKey(key: String?): AppThemeMode =
      entries.firstOrNull { it.key == key } ?: DARK
  }
}

enum class WidgetTheme(val key: String) {
  CHARCOAL("charcoal"),
  CHARCOAL_GOLD("charcoal_gold"),
  FROSTED_GLASS("frosted_glass"),
  MIDNIGHT_GOLD("midnight_gold"),
  EMERALD("emerald"),
  LIGHT("light");

  companion object {
    fun fromKey(key: String?): WidgetTheme =
      entries.firstOrNull { it.key == key } ?: CHARCOAL
  }
}

enum class AppLanguage(val key: String, val tag: String) {
  SYSTEM("system", ""),
  ENGLISH("en", "en"),
  ARABIC("ar", "ar");

  companion object {
    fun fromKey(key: String?): AppLanguage =
      entries.firstOrNull { it.key == key } ?: SYSTEM
  }
}

data class PrayerSettings(
  val cityName: String,
  val latitude: Double,
  val longitude: Double,
  val timeZoneId: String,
  val isFromDevice: Boolean,
  val autoUpdateLocation: Boolean,
  val calcMethod: PrayerCalcMethod,
  val asrMadhab: AsrMadhab,
  val hijriOffsetDays: Int,
  val notificationsEnabled: Boolean,
  val mutedPrayers: Set<PrayerSlot>,
  val iqamaEnabled: Boolean,
  val iqamaMinutes: Map<PrayerSlot, Int>,
  val ringtoneUri: String?,
  val ringtoneTitle: String?,
  val vibrateEnabled: Boolean,
  val language: AppLanguage,
  val themeMode: AppThemeMode,
  val widgetTheme: WidgetTheme = WidgetTheme.CHARCOAL,
  val hijriStartsAtMaghrib: Boolean = true,
  /** Umm Al-Qura only: minutes from Maghrib to Isha in Ramadan (90 or 120). */
  val ramadanIshaMinutes: Int = PrayerTimeCalculator.DEFAULT_RAMADAN_ISHA_MINUTES,
  /** The user picked [calcMethod] in Settings, so location updates must not replace it. */
  val calcMethodIsManual: Boolean = false
) {
  fun iqamaMinutesFor(slot: PrayerSlot): Int =
    iqamaMinutes[slot] ?: slot.defaultIqamaMinutes

  fun isPrayerAlertEnabled(slot: PrayerSlot): Boolean =
    slot.isObligatory && notificationsEnabled && slot !in mutedPrayers

  /** A device location keeps a hand-picked method; a searched city brings its own. */
  fun withPlace(place: DetectedPlace, fromDevice: Boolean): PrayerSettings {
    val keepMethod = fromDevice && calcMethodIsManual
    return copy(
      cityName = place.name,
      latitude = place.latitude,
      longitude = place.longitude,
      timeZoneId = place.timeZoneId,
      isFromDevice = fromDevice,
      calcMethod = if (keepMethod) calcMethod else place.suggestedMethod,
      calcMethodIsManual = keepMethod
    )
  }
}

object PrayerPreferences {
  private const val PREFS_NAME = "my_prayers_prefs"

  private const val KEY_CITY_NAME = "city_name"
  private const val KEY_LAT = "latitude"
  private const val KEY_LON = "longitude"
  private const val KEY_TZ_ID = "timezone_id"
  private const val KEY_FROM_DEVICE = "from_device"
  private const val KEY_AUTO_UPDATE_LOCATION = "auto_update_location"
  private const val KEY_CALC_METHOD = "calc_method"
  private const val KEY_ASR_MADHAB = "asr_madhab"
  private const val KEY_HIJRI_OFFSET = "hijri_offset"
  private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
  private const val KEY_MUTED_PRAYERS = "muted_prayers"
  private const val KEY_IQAMA_ENABLED = "iqama_enabled"
  private const val KEY_RINGTONE_URI = "ringtone_uri"
  private const val KEY_RINGTONE_TITLE = "ringtone_title"
  private const val KEY_VIBRATE = "vibrate_enabled"
  private const val KEY_LANGUAGE = "language"
  private const val KEY_THEME_MODE = "theme_mode"
  private const val KEY_WIDGET_THEME = "widget_theme"
  private const val KEY_HIJRI_AT_MAGHRIB = "hijri_starts_at_maghrib"
  private const val KEY_RAMADAN_ISHA = "ramadan_isha_minutes"
  private const val KEY_CALC_METHOD_MANUAL = "calc_method_manual"
  private const val KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked"
  private const val KEY_IQAMA_PREFIX = "iqama_min_"

  @Volatile
  private var stateFlow: MutableStateFlow<PrayerSettings>? = null

  private fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun observe(context: Context): StateFlow<PrayerSettings> {
    val existing = stateFlow
    if (existing != null) return existing.asStateFlow()
    return synchronized(this) {
      stateFlow ?: MutableStateFlow(load(context)).also { stateFlow = it }
    }.asStateFlow()
  }

  fun wasNotificationPermissionAsked(context: Context): Boolean =
    prefs(context).getBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, false)

  fun markNotificationPermissionAsked(context: Context) {
    prefs(context).edit().putBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, true).apply()
  }

  fun load(context: Context): PrayerSettings {
    val p = prefs(context)
    val defaultPreset = PrayerTimeCalculator.findPresetByTimeZone(TimeZone.getDefault().id)
    val cityName = p.getString(KEY_CITY_NAME, null) ?: defaultPreset.displayName()
    val lat = p.getFloat(KEY_LAT, defaultPreset.latitude.toFloat()).toDouble()
    val lon = p.getFloat(KEY_LON, defaultPreset.longitude.toFloat()).toDouble()
    val tzId = p.getString(KEY_TZ_ID, null) ?: defaultPreset.timeZoneId
    val calcMethod = p.getString(KEY_CALC_METHOD, null)?.let { PrayerCalcMethod.fromKey(it) }
      ?: defaultPreset.defaultMethod
    val madhab = p.getString(KEY_ASR_MADHAB, null)?.let { AsrMadhab.fromKey(it) }
      ?: defaultPreset.defaultMadhab

    val iqamaMap = PrayerSlot.obligatorySlots.associateWith { slot ->
      p.getInt(KEY_IQAMA_PREFIX + slot.key, slot.defaultIqamaMinutes).coerceIn(1, 60)
    }
    val mutedKeys = p.getStringSet(KEY_MUTED_PRAYERS, emptySet()).orEmpty()
    val mutedSet = mutedKeys.mapNotNull { PrayerSlot.fromKey(it) }.toSet()

    // Installs from before this flag: a stored method that differs from the suggestion was chosen.
    val methodIsManual = p.getBoolean(
      KEY_CALC_METHOD_MANUAL,
      p.contains(KEY_CALC_METHOD) && calcMethod != PrayerTimeCalculator.suggestCalcMethod(lat, lon, tzId)
    )

    return PrayerSettings(
      cityName = cityName,
      latitude = lat,
      longitude = lon,
      timeZoneId = tzId,
      isFromDevice = p.getBoolean(KEY_FROM_DEVICE, false),
      autoUpdateLocation = p.getBoolean(KEY_AUTO_UPDATE_LOCATION, false),
      calcMethod = calcMethod,
      asrMadhab = madhab,
      hijriOffsetDays = p.getInt(KEY_HIJRI_OFFSET, 0).coerceIn(HijriCalendar.OFFSET_RANGE),
      notificationsEnabled = p.getBoolean(KEY_NOTIFICATIONS_ENABLED, true),
      mutedPrayers = mutedSet,
      iqamaEnabled = p.getBoolean(KEY_IQAMA_ENABLED, false),
      iqamaMinutes = iqamaMap,
      ringtoneUri = p.getString(KEY_RINGTONE_URI, null),
      ringtoneTitle = p.getString(KEY_RINGTONE_TITLE, null),
      vibrateEnabled = p.getBoolean(KEY_VIBRATE, true),
      language = AppLanguage.fromKey(p.getString(KEY_LANGUAGE, null)),
      themeMode = AppThemeMode.fromKey(p.getString(KEY_THEME_MODE, null)),
      widgetTheme = WidgetTheme.fromKey(p.getString(KEY_WIDGET_THEME, null)),
      hijriStartsAtMaghrib = p.getBoolean(KEY_HIJRI_AT_MAGHRIB, true),
      ramadanIshaMinutes = p.getInt(KEY_RAMADAN_ISHA, PrayerTimeCalculator.DEFAULT_RAMADAN_ISHA_MINUTES)
        .takeIf { it in PrayerTimeCalculator.RAMADAN_ISHA_OPTIONS }
        ?: PrayerTimeCalculator.DEFAULT_RAMADAN_ISHA_MINUTES,
      calcMethodIsManual = methodIsManual
    )
  }

  fun update(context: Context, transform: (PrayerSettings) -> PrayerSettings): PrayerSettings {
    val current = stateFlow?.value ?: load(context)
    val updated = transform(current)
    save(context, updated)
    synchronized(this) {
      val flow = stateFlow
      if (flow != null) {
        flow.value = updated
      } else {
        stateFlow = MutableStateFlow(updated)
      }
    }
    runCatching { SalahWidgets.updateAll(context) }
    return updated
  }

  private fun save(context: Context, s: PrayerSettings) {
    prefs(context).edit().apply {
      putString(KEY_CITY_NAME, s.cityName)
      putFloat(KEY_LAT, s.latitude.toFloat())
      putFloat(KEY_LON, s.longitude.toFloat())
      putString(KEY_TZ_ID, s.timeZoneId)
      putBoolean(KEY_FROM_DEVICE, s.isFromDevice)
      putBoolean(KEY_AUTO_UPDATE_LOCATION, s.autoUpdateLocation)
      putString(KEY_CALC_METHOD, s.calcMethod.key)
      putString(KEY_ASR_MADHAB, s.asrMadhab.key)
      putInt(KEY_HIJRI_OFFSET, s.hijriOffsetDays.coerceIn(HijriCalendar.OFFSET_RANGE))
      putBoolean(KEY_NOTIFICATIONS_ENABLED, s.notificationsEnabled)
      putStringSet(KEY_MUTED_PRAYERS, s.mutedPrayers.map { it.key }.toSet())
      putBoolean(KEY_IQAMA_ENABLED, s.iqamaEnabled)
      s.iqamaMinutes.forEach { (slot, mins) ->
        putInt(KEY_IQAMA_PREFIX + slot.key, mins.coerceIn(1, 60))
      }
      if (s.ringtoneUri != null) putString(KEY_RINGTONE_URI, s.ringtoneUri) else remove(KEY_RINGTONE_URI)
      if (s.ringtoneTitle != null) putString(KEY_RINGTONE_TITLE, s.ringtoneTitle) else remove(KEY_RINGTONE_TITLE)
      putBoolean(KEY_VIBRATE, s.vibrateEnabled)
      putString(KEY_LANGUAGE, s.language.key)
      putString(KEY_THEME_MODE, s.themeMode.key)
      putString(KEY_WIDGET_THEME, s.widgetTheme.key)
      putBoolean(KEY_HIJRI_AT_MAGHRIB, s.hijriStartsAtMaghrib)
      putInt(KEY_RAMADAN_ISHA, s.ramadanIshaMinutes)
      putBoolean(KEY_CALC_METHOD_MANUAL, s.calcMethodIsManual)
      apply()
    }
  }
}
