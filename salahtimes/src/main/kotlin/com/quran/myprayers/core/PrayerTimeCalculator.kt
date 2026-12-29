package com.quran.myprayers.core

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class PrayerSlot(
  val key: String,
  val index: Int,
  val isObligatory: Boolean,
  val defaultIqamaMinutes: Int
) {
  FAJR("fajr", 0, true, 20),
  SUNRISE("sunrise", 1, false, 0),
  DHUHR("dhuhr", 2, true, 20),
  ASR("asr", 3, true, 20),
  MAGHRIB("maghrib", 4, true, 10),
  ISHA("isha", 5, true, 20);

  companion object {
    val obligatorySlots: List<PrayerSlot> = entries.filter { it.isObligatory }
    fun fromKey(key: String?): PrayerSlot? = entries.firstOrNull { it.key == key }
  }
}

enum class PrayerCalcMethod(
  val key: String,
  val displayNameEn: String,
  val displayNameAr: String,
  val fajrAngle: Double,
  val ishaAngle: Double?,
  val ishaIntervalMinutes: Int?,
  val maghribOffsetMinutes: Int = 0
) {
  UMM_AL_QURA("umm_al_qura", "Umm Al-Qura Calendar", "تقويم أم القرى", 18.5, null, 90),
  MWL("mwl", "Muslim World League", "رابطة العالم الإسلامي", 18.0, 17.0, null),
  KARACHI("karachi", "University of Islamic Sciences, Karachi", "جامعة العلوم الإسلامية بكراتشي", 18.0, 18.0, null),
  ISNA("isna", "ISNA (North America)", "الجمعية الإسلامية لأمريكا الشمالية", 15.0, 15.0, null),
  EGYPTIAN("egyptian", "Egyptian General Authority", "الهيئة المصرية العامة للمساحة", 19.5, 17.5, null),
  SINGAPORE("singapore", "MUIS / JAKIM (SE Asia)", "سنغافورة وماليزيا", 20.0, 18.0, null),
  TURKEY("turkey", "Diyanet (Turkey)", "رئاسة الشؤون الدينية التركية", 18.0, 17.0, null),
  DUBAI("dubai", "Dubai (UAE)", "دبي (الإمارات)", 18.2, 18.2, null),
  KUWAIT("kuwait", "Kuwait", "الكويت", 18.0, 17.5, null),
  QATAR("qatar", "Qatar", "قطر", 18.0, null, 90);

  fun displayName(locale: Locale = Locale.getDefault()): String =
    if (locale.language == "ar") displayNameAr else displayNameEn

  companion object {
    fun fromKey(key: String?): PrayerCalcMethod =
      entries.firstOrNull { it.key == key } ?: UMM_AL_QURA
  }
}

enum class AsrMadhab(
  val key: String,
  val shadowFactor: Int
) {
  SHAFI("shafi", 1),
  HANAFI("hanafi", 2);

  companion object {
    fun fromKey(key: String?): AsrMadhab =
      entries.firstOrNull { it.key == key } ?: SHAFI
  }
}

data class PrayerCityPreset(
  val id: String,
  val nameEn: String,
  val nameAr: String,
  val countryEn: String,
  val countryAr: String,
  val latitude: Double,
  val longitude: Double,
  val timeZoneId: String,
  val defaultMethod: PrayerCalcMethod,
  val defaultMadhab: AsrMadhab = AsrMadhab.SHAFI
) {
  fun displayName(locale: Locale = Locale.getDefault()): String =
    if (locale.language == "ar") nameAr else nameEn

  fun displayCountry(locale: Locale = Locale.getDefault()): String =
    if (locale.language == "ar") countryAr else countryEn
}

/** Minutes from local midnight. Isha can be past 1440 when it falls after midnight. */
data class DailyPrayerSchedule(
  val fajrMinutes: Int,
  val sunriseMinutes: Int,
  val dhuhrMinutes: Int,
  val asrMinutes: Int,
  val maghribMinutes: Int,
  val ishaMinutes: Int
) {
  fun minutesFor(slot: PrayerSlot): Int = when (slot) {
    PrayerSlot.FAJR -> fajrMinutes
    PrayerSlot.SUNRISE -> sunriseMinutes
    PrayerSlot.DHUHR -> dhuhrMinutes
    PrayerSlot.ASR -> asrMinutes
    PrayerSlot.MAGHRIB -> maghribMinutes
    PrayerSlot.ISHA -> ishaMinutes
  }
}

data class PrayerRowCountdown(
  val slot: PrayerSlot,
  val minutesOfDay: Int,
  val minutesUntil: Int,
  val isNext: Boolean
)

/**
 * Pure astronomical prayer time engine adapted from the proven calculator in :videoquran.
 * Completely offline, zero external dependencies.
 */
object PrayerTimeCalculator {

  /** Umm Al-Qura Isha in Ramadan: the usual 90 minutes unless the user chooses 120. */
  const val DEFAULT_RAMADAN_ISHA_MINUTES = 90
  val RAMADAN_ISHA_OPTIONS = listOf(90, 120)
  private const val RAMADAN = 9

  val CITY_PRESETS: List<PrayerCityPreset> = listOf(
    // Saudi Arabia & Gulf
    PrayerCityPreset("riyadh", "Riyadh", "الرياض", "Saudi Arabia", "السعودية", 24.7136, 46.6753, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("makkah", "Makkah", "مكة المكرمة", "Saudi Arabia", "السعودية", 21.3891, 39.8579, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("madinah", "Madinah", "المدينة المنورة", "Saudi Arabia", "السعودية", 24.5247, 39.5692, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("jeddah", "Jeddah", "جدة", "Saudi Arabia", "السعودية", 21.4858, 39.1925, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("dammam", "Dammam", "الدمام", "Saudi Arabia", "السعودية", 26.4207, 50.0888, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("abha", "Abha", "أبها", "Saudi Arabia", "السعودية", 18.2164, 42.5053, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("dubai", "Dubai", "دبي", "UAE", "الإمارات", 25.2048, 55.2708, "Asia/Dubai", PrayerCalcMethod.DUBAI),
    PrayerCityPreset("abudhabi", "Abu Dhabi", "أبو ظبي", "UAE", "الإمارات", 24.4539, 54.3773, "Asia/Dubai", PrayerCalcMethod.DUBAI),
    PrayerCityPreset("doha", "Doha", "الدوحة", "Qatar", "قطر", 25.2854, 51.5310, "Asia/Qatar", PrayerCalcMethod.QATAR),
    PrayerCityPreset("kuwait", "Kuwait City", "الكويت", "Kuwait", "الكويت", 29.3759, 47.9774, "Asia/Kuwait", PrayerCalcMethod.KUWAIT),
    PrayerCityPreset("muscat", "Muscat", "مسقط", "Oman", "عمان", 23.5880, 58.3829, "Asia/Muscat", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("manama", "Manama", "المنامة", "Bahrain", "البحرين", 26.2285, 50.5860, "Asia/Bahrain", PrayerCalcMethod.UMM_AL_QURA),
    // South Asia
    PrayerCityPreset("bengaluru", "Bengaluru", "بنغالور", "India", "الهند", 12.9716, 77.5946, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("mangaluru", "Mangaluru", "مانغالور", "India", "الهند", 12.9141, 74.8560, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("hyderabad", "Hyderabad", "حيدر آباد", "India", "الهند", 17.3850, 78.4867, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("mumbai", "Mumbai", "مومباي", "India", "الهند", 19.0760, 72.8777, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("delhi", "New Delhi", "نيودلهي", "India", "الهند", 28.6139, 77.2090, "Asia/Kolkata", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("lucknow", "Lucknow", "لكناو", "India", "الهند", 26.8467, 80.9462, "Asia/Kolkata", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("chennai", "Chennai", "تشيناي", "India", "الهند", 13.0827, 80.2707, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("kochi", "Kochi", "كوتشي", "India", "الهند", 9.9312, 76.2673, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("kolkata", "Kolkata", "كولكاتا", "India", "الهند", 22.5726, 88.3639, "Asia/Kolkata", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("karachi", "Karachi", "كراتشي", "Pakistan", "باكستان", 24.8607, 67.0011, "Asia/Karachi", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("lahore", "Lahore", "لاهور", "Pakistan", "باكستان", 31.5204, 74.3587, "Asia/Karachi", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("islamabad", "Islamabad", "إسلام آباد", "Pakistan", "باكستان", 33.6844, 73.0479, "Asia/Karachi", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("dhaka", "Dhaka", "دكا", "Bangladesh", "بنغلاديش", 23.8103, 90.4125, "Asia/Dhaka", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    // Southeast Asia
    PrayerCityPreset("singapore", "Singapore", "سنغافورة", "Singapore", "سنغافورة", 1.3521, 103.8198, "Asia/Singapore", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("kualalumpur", "Kuala Lumpur", "كوالالمبور", "Malaysia", "ماليزيا", 3.1390, 101.6869, "Asia/Kuala_Lumpur", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("jakarta", "Jakarta", "جاكرتا", "Indonesia", "إندونيسيا", -6.2088, 106.8456, "Asia/Jakarta", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("surabaya", "Surabaya", "سورابايا", "Indonesia", "إندونيسيا", -7.2575, 112.7521, "Asia/Jakarta", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("brunei", "Bandar Seri Begawan", "بندر سري بكاوان", "Brunei", "بروناي", 4.9031, 114.9398, "Asia/Brunei", PrayerCalcMethod.SINGAPORE),
    // Levant, North Africa & Turkey
    PrayerCityPreset("istanbul", "Istanbul", "إسطنبول", "Turkey", "تركيا", 41.0082, 28.9784, "Europe/Istanbul", PrayerCalcMethod.TURKEY),
    PrayerCityPreset("ankara", "Ankara", "أنقرة", "Turkey", "تركيا", 39.9334, 32.8597, "Europe/Istanbul", PrayerCalcMethod.TURKEY),
    PrayerCityPreset("cairo", "Cairo", "القاهرة", "Egypt", "مصر", 30.0444, 31.2357, "Africa/Cairo", PrayerCalcMethod.EGYPTIAN),
    PrayerCityPreset("alexandria", "Alexandria", "الإسكندرية", "Egypt", "مصر", 31.2001, 29.9187, "Africa/Cairo", PrayerCalcMethod.EGYPTIAN),
    PrayerCityPreset("amman", "Amman", "عمّان", "Jordan", "الأردن", 31.9454, 35.9284, "Asia/Amman", PrayerCalcMethod.MWL),
    PrayerCityPreset("jerusalem", "Al-Quds", "القدس", "Palestine", "فلسطين", 31.7683, 35.2137, "Asia/Jerusalem", PrayerCalcMethod.MWL),
    PrayerCityPreset("casablanca", "Casablanca", "الدار البيضاء", "Morocco", "المغرب", 33.5731, -7.5898, "Africa/Casablanca", PrayerCalcMethod.MWL),
    PrayerCityPreset("tunis", "Tunis", "تونس", "Tunisia", "تونس", 36.8065, 10.1815, "Africa/Tunis", PrayerCalcMethod.MWL),
    PrayerCityPreset("algiers", "Algiers", "الجزائر", "Algeria", "الجزائر", 36.7538, 3.0588, "Africa/Algiers", PrayerCalcMethod.MWL),
    // Europe
    PrayerCityPreset("london", "London", "لندن", "UK", "المملكة المتحدة", 51.5074, -0.1278, "Europe/London", PrayerCalcMethod.MWL),
    PrayerCityPreset("birmingham", "Birmingham", "برمنغهام", "UK", "المملكة المتحدة", 52.4862, -1.8904, "Europe/London", PrayerCalcMethod.MWL),
    PrayerCityPreset("paris", "Paris", "باريس", "France", "فرنسا", 48.8566, 2.3522, "Europe/Paris", PrayerCalcMethod.MWL),
    PrayerCityPreset("berlin", "Berlin", "برلين", "Germany", "ألمانيا", 52.5200, 13.4050, "Europe/Berlin", PrayerCalcMethod.MWL),
    PrayerCityPreset("amsterdam", "Amsterdam", "أمستردام", "Netherlands", "هولندا", 52.3676, 4.9041, "Europe/Amsterdam", PrayerCalcMethod.MWL),
    PrayerCityPreset("stockholm", "Stockholm", "ستوكهولم", "Sweden", "السويد", 59.3293, 18.0686, "Europe/Stockholm", PrayerCalcMethod.MWL),
    // Americas & Oceania
    PrayerCityPreset("newyork", "New York", "نيويورك", "USA", "الولايات المتحدة", 40.7128, -74.0060, "America/New_York", PrayerCalcMethod.ISNA),
    PrayerCityPreset("chicago", "Chicago", "شيكاغو", "USA", "الولايات المتحدة", 41.8781, -87.6298, "America/Chicago", PrayerCalcMethod.ISNA),
    PrayerCityPreset("houston", "Houston", "هيوستن", "USA", "الولايات المتحدة", 29.7604, -95.3698, "America/Chicago", PrayerCalcMethod.ISNA),
    PrayerCityPreset("losangeles", "Los Angeles", "لوس أنجلوس", "USA", "الولايات المتحدة", 34.0522, -118.2437, "America/Los_Angeles", PrayerCalcMethod.ISNA),
    PrayerCityPreset("toronto", "Toronto", "تورنتو", "Canada", "كندا", 43.6532, -79.3832, "America/Toronto", PrayerCalcMethod.ISNA),
    PrayerCityPreset("sydney", "Sydney", "سيدني", "Australia", "أستراليا", -33.8688, 151.2093, "Australia/Sydney", PrayerCalcMethod.MWL),
    PrayerCityPreset("melbourne", "Melbourne", "ملبورن", "Australia", "أستراليا", -37.8136, 144.9631, "Australia/Melbourne", PrayerCalcMethod.MWL),
    // Africa
    PrayerCityPreset("lagos", "Lagos", "لاغوس", "Nigeria", "نيجيريا", 6.5244, 3.3792, "Africa/Lagos", PrayerCalcMethod.EGYPTIAN),
    PrayerCityPreset("capetown", "Cape Town", "كيب تاون", "South Africa", "جنوب أفريقيا", -33.9249, 18.4241, "Africa/Johannesburg", PrayerCalcMethod.MWL),
    PrayerCityPreset("nairobi", "Nairobi", "نيروبي", "Kenya", "كينيا", -1.2921, 36.8219, "Africa/Nairobi", PrayerCalcMethod.EGYPTIAN)
  )

  /** First-launch city for the phone's time zone: a preset city, else the zone's own main city. */
  fun findPresetByTimeZone(tzId: String): PrayerCityPreset {
    val id = TimeZoneCities.canonicalId(tzId)
    CITY_PRESETS.firstOrNull { it.timeZoneId.equals(id, ignoreCase = true) }?.let { return it }
    TimeZoneCities.find(id)?.let { zone ->
      return PrayerCityPreset(
        id = "zone_$tzId",
        nameEn = zone.cityName,
        nameAr = zone.cityName,
        countryEn = "",
        countryAr = "",
        latitude = zone.latitude,
        longitude = zone.longitude,
        timeZoneId = tzId, // the phone's own spelling, so it is always a valid id there
        defaultMethod = suggestCalcMethod(zone.latitude, zone.longitude, id)
      )
    }
    return CITY_PRESETS.first { it.id == "riyadh" }
  }

  fun suggestCalcMethod(
    latitude: Double,
    longitude: Double,
    timeZoneId: String
  ): PrayerCalcMethod {
    if (timeZoneId.contains("Dubai", ignoreCase = true)) return PrayerCalcMethod.DUBAI
    if (timeZoneId.contains("Kuwait", ignoreCase = true)) return PrayerCalcMethod.KUWAIT
    if (timeZoneId.contains("Qatar", ignoreCase = true)) return PrayerCalcMethod.QATAR
    if (timeZoneId.contains("Istanbul", ignoreCase = true)) return PrayerCalcMethod.TURKEY
    if (timeZoneId.contains("Cairo", ignoreCase = true)) return PrayerCalcMethod.EGYPTIAN
    if (timeZoneId.startsWith("America/")) return PrayerCalcMethod.ISNA
    if (timeZoneId.contains("Riyadh", ignoreCase = true) ||
      (latitude in 16.0..32.5 && longitude in 34.0..56.0)
    ) {
      return PrayerCalcMethod.UMM_AL_QURA
    }
    if (latitude in 5.0..37.0 && longitude in 60.0..95.0) {
      return PrayerCalcMethod.KARACHI
    }
    if (latitude in -11.0..10.0 && longitude in 95.0..141.0) {
      return PrayerCalcMethod.SINGAPORE
    }
    return PrayerCalcMethod.MWL
  }

  fun formatMinutes(minutesOfDay: Int, is24Hour: Boolean = false): String {
    val wrapped = ((minutesOfDay % 1440) + 1440) % 1440
    val hour24 = wrapped / 60
    val minute = wrapped % 60
    if (is24Hour) {
      return String.format(Locale.US, "%02d:%02d", hour24, minute)
    }
    val amPm = if (hour24 < 12) "AM" else "PM"
    val hour12 = when (val h = hour24 % 12) {
      0 -> 12
      else -> h
    }
    return String.format(Locale.US, "%02d:%02d %s", hour12, minute, amPm)
  }

  fun calculateForDate(
    year: Int,
    month1Based: Int,
    dayOfMonth: Int,
    latitude: Double,
    longitude: Double,
    timeZone: TimeZone,
    method: PrayerCalcMethod,
    madhab: AsrMadhab,
    ramadanIshaMinutes: Int = DEFAULT_RAMADAN_ISHA_MINUTES,
    hijriOffsetDays: Int = 0
  ): DailyPrayerSchedule {
    val noon = Calendar.getInstance(timeZone).apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, month1Based - 1)
      set(Calendar.DAY_OF_MONTH, dayOfMonth)
      set(Calendar.HOUR_OF_DAY, 12)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val offsetHours = timeZone.getOffset(noon.timeInMillis) / 3_600_000.0
    val useRamadanInterval = method == PrayerCalcMethod.UMM_AL_QURA &&
      ramadanIshaMinutes != method.ishaIntervalMinutes &&
      HijriCalendar.gregorianToHijri(year, month1Based, dayOfMonth, hijriOffsetDays).month1Based == RAMADAN
    return calculateDailySchedule(
      year = year,
      month1Based = month1Based,
      dayOfMonth = dayOfMonth,
      latitude = latitude,
      longitude = longitude,
      timeZoneOffsetHours = offsetHours,
      method = method,
      madhab = madhab,
      ishaIntervalMinutes = if (useRamadanInterval) ramadanIshaMinutes else method.ishaIntervalMinutes
    )
  }

  /**
   * Computes countdowns for each of the 6 daily prayer rows relative to [nowMinutesOfDay].
   * For prayers already passed today, uses tomorrow's schedule so every circle badge shows
   * the exact time remaining until the next occurrence (matching My Prayers UI).
   */
  fun buildRowCountdowns(
    today: DailyPrayerSchedule,
    tomorrow: DailyPrayerSchedule,
    nowMinutesOfDay: Int,
    yesterday: DailyPrayerSchedule? = null
  ): List<PrayerRowCountdown> {
    val rawDiffs = PrayerSlot.entries.map { slot ->
      val todayMin = today.minutesFor(slot)
      // Last night's Isha when it falls after midnight and is still to come.
      val carriedMin = yesterday?.let { it.minutesFor(slot) - 1440 }?.takeIf { it > nowMinutesOfDay }
      when {
        carriedMin != null -> Triple(slot, carriedMin, carriedMin - nowMinutesOfDay)
        todayMin > nowMinutesOfDay -> Triple(slot, todayMin, todayMin - nowMinutesOfDay)
        else -> Triple(slot, todayMin, (1440 - nowMinutesOfDay) + tomorrow.minutesFor(slot))
      }
    }
    val nextSlot = rawDiffs.minByOrNull { it.third }?.first ?: PrayerSlot.FAJR
    return rawDiffs.map { (slot, minutes, diff) ->
      PrayerRowCountdown(
        slot = slot,
        minutesOfDay = minutes,
        minutesUntil = diff,
        isNext = slot == nextSlot
      )
    }
  }

  fun calculateDailySchedule(
    year: Int,
    month1Based: Int,
    dayOfMonth: Int,
    latitude: Double,
    longitude: Double,
    timeZoneOffsetHours: Double,
    method: PrayerCalcMethod,
    madhab: AsrMadhab,
    ishaIntervalMinutes: Int? = method.ishaIntervalMinutes
  ): DailyPrayerSchedule {
    var y = year
    var m = month1Based
    if (m <= 2) {
      y -= 1
      m += 12
    }
    val a = floor(y / 100.0)
    val b = 2.0 - a + floor(a / 4.0)
    val jd0 = floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + dayOfMonth + b - 1524.5
    val jd = jd0 + 0.5 - timeZoneOffsetHours / 24.0
    val d = jd - 2451545.0

    val g = fixAngle(357.529 + 0.98560028 * d)
    val q = fixAngle(280.459 + 0.98564736 * d)
    val eclipticLon = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
    val obliquity = 23.439 - 0.00000036 * d
    val raHours = fixHours(atan2Deg(cosDeg(obliquity) * sinDeg(eclipticLon), cosDeg(eclipticLon)) / 15.0)
    val decl = asinDeg(sinDeg(obliquity) * sinDeg(eclipticLon))
    val eqtHours = fixHourSigned(q / 15.0 - raHours)

    val clampedLat = latitude.coerceIn(-65.0, 65.0)
    val transit = fixHours(12.0 + timeZoneOffsetHours - longitude / 15.0 - eqtHours)

    val sunHorizonT = hourAngleForSunDepression(clampedLat, decl, 0.8333) ?: 6.0
    val sunriseHours = transit - sunHorizonT
    val sunsetHours = transit + sunHorizonT
    val maghribHours = sunsetHours + method.maghribOffsetMinutes / 60.0
    val nightDuration = (sunriseHours + 24.0) - sunsetHours

    val fajrT = hourAngleForSunDepression(clampedLat, decl, method.fajrAngle)
    val fajrHours = if (fajrT != null) {
      transit - fajrT
    } else {
      sunriseHours - nightDuration / 7.0
    }

    val asrElevation = atanDeg(
      1.0 / (madhab.shadowFactor.toDouble() + tan(abs(clampedLat - decl) * PI / 180.0))
    )
    val asrT = hourAngleForSunAltitude(clampedLat, decl, asrElevation) ?: 3.5
    val asrHours = transit + asrT

    val ishaHours = when {
      ishaIntervalMinutes != null -> maghribHours + ishaIntervalMinutes / 60.0
      method.ishaAngle != null -> {
        val ishaT = hourAngleForSunDepression(clampedLat, decl, method.ishaAngle)
        if (ishaT != null) transit + ishaT else sunsetHours + nightDuration / 7.0
      }
      else -> maghribHours + 1.5
    }

    val fajrMin = toMinute(fajrHours)
    val sunriseMin = toMinute(sunriseHours).coerceAtLeast(fajrMin + 10)
    val dhuhrMin = toMinute(transit).coerceAtLeast(sunriseMin + 10)
    val asrMin = toMinute(asrHours).coerceAtLeast(dhuhrMin + 10)
    val maghribMin = toMinute(maghribHours).coerceAtLeast(asrMin + 10)
    val ishaMin = toMinute(ishaHours).coerceAtLeast(maghribMin + 15)

    return DailyPrayerSchedule(
      fajrMinutes = fajrMin,
      sunriseMinutes = sunriseMin,
      dhuhrMinutes = dhuhrMin,
      asrMinutes = asrMin,
      maghribMinutes = maghribMin,
      ishaMinutes = ishaMin
    )
  }

  private fun hourAngleForSunDepression(
    latitudeDeg: Double,
    declinationDeg: Double,
    depressionDeg: Double
  ): Double? = hourAngleForSunAltitude(latitudeDeg, declinationDeg, -depressionDeg)

  private fun hourAngleForSunAltitude(
    latitudeDeg: Double,
    declinationDeg: Double,
    altitudeDeg: Double
  ): Double? {
    val denom = cosDeg(latitudeDeg) * cosDeg(declinationDeg)
    if (abs(denom) < 1e-9) return null
    val cosH = (sinDeg(altitudeDeg) - sinDeg(latitudeDeg) * sinDeg(declinationDeg)) / denom
    if (cosH < -1.0 || cosH > 1.0) return null
    return acos(cosH) * 180.0 / PI / 15.0
  }

  /** Not wrapped at midnight: a summer Isha at 00:30 is minute 1470 of the day it belongs to. */
  private fun toMinute(hours: Double): Int {
    return (hours * 60.0).roundToInt()
  }

  private fun fixAngle(deg: Double): Double {
    val r = deg % 360.0
    return if (r < 0.0) r + 360.0 else r
  }

  private fun fixHours(hours: Double): Double {
    val r = hours % 24.0
    return if (r < 0.0) r + 24.0 else r
  }

  private fun fixHourSigned(hours: Double): Double {
    var r = hours % 24.0
    if (r > 12.0) r -= 24.0
    if (r < -12.0) r += 24.0
    return r
  }

  private fun sinDeg(deg: Double): Double = sin(deg * PI / 180.0)
  private fun cosDeg(deg: Double): Double = cos(deg * PI / 180.0)
  private fun asinDeg(x: Double): Double = asin(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
  private fun atanDeg(x: Double): Double = atan(x) * 180.0 / PI
  private fun atan2Deg(y: Double, x: Double): Double = atan2(y, x) * 180.0 / PI
}
