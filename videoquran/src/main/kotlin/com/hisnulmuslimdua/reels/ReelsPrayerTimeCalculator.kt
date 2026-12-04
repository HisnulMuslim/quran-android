package com.hisnulmuslimdua.reels

import java.util.Locale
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
  val defaultIqamahMinutes: Int
) {
  FAJR("fajr", 0, 20),
  DHUHR("dhuhr", 1, 20),
  ASR("asr", 2, 20),
  MAGHRIB("maghrib", 3, 10),
  ISHA("isha", 4, 20);

  companion object {
    fun fromKey(key: String?): PrayerSlot? = entries.firstOrNull { it.key == key }
  }
}

enum class PrayerCalcMethod(
  val key: String,
  val displayName: String,
  val fajrAngle: Double,
  val ishaAngle: Double?,
  val ishaIntervalMinutes: Int?,
  val maghribOffsetMinutes: Int = 0
) {
  UMM_AL_QURA("umm_al_qura", "Umm al-Qura (Makkah)", 18.5, null, 90),
  MWL("mwl", "Muslim World League", 18.0, 17.0, null),
  KARACHI("karachi", "Karachi (South Asia)", 18.0, 18.0, null),
  ISNA("isna", "ISNA (North America)", 15.0, 15.0, null),
  EGYPTIAN("egyptian", "Egyptian General Authority", 19.5, 17.5, null),
  SINGAPORE("singapore", "MUIS / JAKIM (SE Asia)", 20.0, 18.0, null),
  TURKEY("turkey", "Diyanet (Turkey)", 18.0, 17.0, null),
  DUBAI("dubai", "Dubai (UAE)", 18.2, 18.2, null),
  KUWAIT("kuwait", "Kuwait", 18.0, 17.5, null),
  QATAR("qatar", "Qatar", 18.0, null, 90);

  companion object {
    fun fromKey(key: String?): PrayerCalcMethod? = entries.firstOrNull { it.key == key }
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
  val name: String,
  val country: String,
  val latitude: Double,
  val longitude: Double,
  val timeZoneId: String,
  val defaultMethod: PrayerCalcMethod,
  val defaultMadhab: AsrMadhab = AsrMadhab.SHAFI
)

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
    PrayerSlot.DHUHR -> dhuhrMinutes
    PrayerSlot.ASR -> asrMinutes
    PrayerSlot.MAGHRIB -> maghribMinutes
    PrayerSlot.ISHA -> ishaMinutes
  }
}

object ReelsPrayerTimeCalculator {

  val CITY_PRESETS: List<PrayerCityPreset> = listOf(
    // Saudi Arabia & Gulf
    PrayerCityPreset("riyadh", "Riyadh", "Saudi Arabia", 24.7136, 46.6753, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("makkah", "Makkah", "Saudi Arabia", 21.3891, 39.8579, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("madinah", "Madinah", "Saudi Arabia", 24.5247, 39.5692, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("jeddah", "Jeddah", "Saudi Arabia", 21.4858, 39.1925, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("dammam", "Dammam", "Saudi Arabia", 26.4207, 50.0888, "Asia/Riyadh", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("dubai", "Dubai", "UAE", 25.2048, 55.2708, "Asia/Dubai", PrayerCalcMethod.DUBAI),
    PrayerCityPreset("abudhabi", "Abu Dhabi", "UAE", 24.4539, 54.3773, "Asia/Dubai", PrayerCalcMethod.DUBAI),
    PrayerCityPreset("doha", "Doha", "Qatar", 25.2854, 51.5310, "Asia/Qatar", PrayerCalcMethod.QATAR),
    PrayerCityPreset("kuwait", "Kuwait City", "Kuwait", 29.3759, 47.9774, "Asia/Kuwait", PrayerCalcMethod.KUWAIT),
    PrayerCityPreset("muscat", "Muscat", "Oman", 23.5880, 58.3829, "Asia/Muscat", PrayerCalcMethod.UMM_AL_QURA),
    PrayerCityPreset("manama", "Manama", "Bahrain", 26.2285, 50.5860, "Asia/Bahrain", PrayerCalcMethod.UMM_AL_QURA),
    // South Asia
    PrayerCityPreset("bengaluru", "Bengaluru", "India", 12.9716, 77.5946, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("mangaluru", "Mangaluru", "India", 12.9141, 74.8560, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("hyderabad", "Hyderabad", "India", 17.3850, 78.4867, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("mumbai", "Mumbai", "India", 19.0760, 72.8777, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("delhi", "New Delhi", "India", 28.6139, 77.2090, "Asia/Kolkata", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("lucknow", "Lucknow", "India", 26.8467, 80.9462, "Asia/Kolkata", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("chennai", "Chennai", "India", 13.0827, 80.2707, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("kochi", "Kochi", "India", 9.9312, 76.2673, "Asia/Kolkata", PrayerCalcMethod.KARACHI),
    PrayerCityPreset("kolkata", "Kolkata", "India", 22.5726, 88.3639, "Asia/Kolkata", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("karachi", "Karachi", "Pakistan", 24.8607, 67.0011, "Asia/Karachi", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("lahore", "Lahore", "Pakistan", 31.5204, 74.3587, "Asia/Karachi", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("islamabad", "Islamabad", "Pakistan", 33.6844, 73.0479, "Asia/Karachi", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    PrayerCityPreset("dhaka", "Dhaka", "Bangladesh", 23.8103, 90.4125, "Asia/Dhaka", PrayerCalcMethod.KARACHI, AsrMadhab.HANAFI),
    // Southeast Asia
    PrayerCityPreset("singapore", "Singapore", "Singapore", 1.3521, 103.8198, "Asia/Singapore", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("kualalumpur", "Kuala Lumpur", "Malaysia", 3.1390, 101.6869, "Asia/Kuala_Lumpur", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("jakarta", "Jakarta", "Indonesia", -6.2088, 106.8456, "Asia/Jakarta", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("surabaya", "Surabaya", "Indonesia", -7.2575, 112.7521, "Asia/Jakarta", PrayerCalcMethod.SINGAPORE),
    PrayerCityPreset("brunei", "Bandar Seri Begawan", "Brunei", 4.9031, 114.9398, "Asia/Brunei", PrayerCalcMethod.SINGAPORE),
    // Levant, North Africa & Turkey
    PrayerCityPreset("istanbul", "Istanbul", "Turkey", 41.0082, 28.9784, "Europe/Istanbul", PrayerCalcMethod.TURKEY),
    PrayerCityPreset("ankara", "Ankara", "Turkey", 39.9334, 32.8597, "Europe/Istanbul", PrayerCalcMethod.TURKEY),
    PrayerCityPreset("cairo", "Cairo", "Egypt", 30.0444, 31.2357, "Africa/Cairo", PrayerCalcMethod.EGYPTIAN),
    PrayerCityPreset("alexandria", "Alexandria", "Egypt", 31.2001, 29.9187, "Africa/Cairo", PrayerCalcMethod.EGYPTIAN),
    PrayerCityPreset("amman", "Amman", "Jordan", 31.9454, 35.9284, "Asia/Amman", PrayerCalcMethod.MWL),
    PrayerCityPreset("jerusalem", "Al-Quds", "Palestine", 31.7683, 35.2137, "Asia/Jerusalem", PrayerCalcMethod.MWL),
    PrayerCityPreset("casablanca", "Casablanca", "Morocco", 33.5731, -7.5898, "Africa/Casablanca", PrayerCalcMethod.MWL),
    PrayerCityPreset("tunis", "Tunis", "Tunisia", 36.8065, 10.1815, "Africa/Tunis", PrayerCalcMethod.MWL),
    PrayerCityPreset("algiers", "Algiers", "Algeria", 36.7538, 3.0588, "Africa/Algiers", PrayerCalcMethod.MWL),
    // Europe
    PrayerCityPreset("london", "London", "UK", 51.5074, -0.1278, "Europe/London", PrayerCalcMethod.MWL),
    PrayerCityPreset("birmingham", "Birmingham", "UK", 52.4862, -1.8904, "Europe/London", PrayerCalcMethod.MWL),
    PrayerCityPreset("paris", "Paris", "France", 48.8566, 2.3522, "Europe/Paris", PrayerCalcMethod.MWL),
    PrayerCityPreset("berlin", "Berlin", "Germany", 52.5200, 13.4050, "Europe/Berlin", PrayerCalcMethod.MWL),
    PrayerCityPreset("amsterdam", "Amsterdam", "Netherlands", 52.3676, 4.9041, "Europe/Amsterdam", PrayerCalcMethod.MWL),
    PrayerCityPreset("stockholm", "Stockholm", "Sweden", 59.3293, 18.0686, "Europe/Stockholm", PrayerCalcMethod.MWL),
    // Americas & Oceania
    PrayerCityPreset("newyork", "New York", "USA", 40.7128, -74.0060, "America/New_York", PrayerCalcMethod.ISNA),
    PrayerCityPreset("chicago", "Chicago", "USA", 41.8781, -87.6298, "America/Chicago", PrayerCalcMethod.ISNA),
    PrayerCityPreset("houston", "Houston", "USA", 29.7604, -95.3698, "America/Chicago", PrayerCalcMethod.ISNA),
    PrayerCityPreset("losangeles", "Los Angeles", "USA", 34.0522, -118.2437, "America/Los_Angeles", PrayerCalcMethod.ISNA),
    PrayerCityPreset("toronto", "Toronto", "Canada", 43.6532, -79.3832, "America/Toronto", PrayerCalcMethod.ISNA),
    PrayerCityPreset("sydney", "Sydney", "Australia", -33.8688, 151.2093, "Australia/Sydney", PrayerCalcMethod.MWL),
    PrayerCityPreset("melbourne", "Melbourne", "Australia", -37.8136, 144.9631, "Australia/Melbourne", PrayerCalcMethod.MWL),
    // Africa
    PrayerCityPreset("lagos", "Lagos", "Nigeria", 6.5244, 3.3792, "Africa/Lagos", PrayerCalcMethod.EGYPTIAN),
    PrayerCityPreset("capetown", "Cape Town", "South Africa", -33.9249, 18.4241, "Africa/Johannesburg", PrayerCalcMethod.MWL),
    PrayerCityPreset("nairobi", "Nairobi", "Kenya", -1.2921, 36.8219, "Africa/Nairobi", PrayerCalcMethod.EGYPTIAN)
  )

  fun findPresetByTimeZone(tzId: String): PrayerCityPreset {
    CITY_PRESETS.firstOrNull { it.timeZoneId.equals(tzId, ignoreCase = true) }?.let { return it }
    return when {
      tzId.startsWith("America/") -> CITY_PRESETS.first { it.id == "newyork" }
      tzId.startsWith("Europe/London") -> CITY_PRESETS.first { it.id == "london" }
      tzId.startsWith("Europe/") -> CITY_PRESETS.first { it.id == "paris" }
      tzId.startsWith("Australia/") -> CITY_PRESETS.first { it.id == "sydney" }
      tzId.contains("Kolkata", ignoreCase = true) -> CITY_PRESETS.first { it.id == "bengaluru" }
      tzId.contains("Karachi", ignoreCase = true) -> CITY_PRESETS.first { it.id == "karachi" }
      tzId.contains("Dhaka", ignoreCase = true) -> CITY_PRESETS.first { it.id == "dhaka" }
      tzId.contains("Singapore", ignoreCase = true) -> CITY_PRESETS.first { it.id == "singapore" }
      tzId.contains("Jakarta", ignoreCase = true) -> CITY_PRESETS.first { it.id == "jakarta" }
      tzId.contains("Kuala_Lumpur", ignoreCase = true) -> CITY_PRESETS.first { it.id == "kualalumpur" }
      else -> CITY_PRESETS.first { it.id == "riyadh" }
    }
  }

  fun findNearestPreset(latitude: Double, longitude: Double): PrayerCityPreset {
    return CITY_PRESETS.minBy { preset ->
      val dLat = preset.latitude - latitude
      val dLon = preset.longitude - longitude
      dLat * dLat + dLon * dLon
    }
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

  fun formatMinutes12h(minutesOfDay: Int): String {
    val wrapped = ((minutesOfDay % 1440) + 1440) % 1440
    val hour24 = wrapped / 60
    val minute = wrapped % 60
    val amPm = if (hour24 < 12) "AM" else "PM"
    val hour12 = when (val h = hour24 % 12) {
      0 -> 12
      else -> h
    }
    return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
  }

  fun calculateDailySchedule(
    year: Int,
    month1Based: Int,
    dayOfMonth: Int,
    latitude: Double,
    longitude: Double,
    timeZoneOffsetHours: Double,
    method: PrayerCalcMethod,
    madhab: AsrMadhab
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
    val transit = 12.0 + timeZoneOffsetHours - longitude / 15.0 - eqtHours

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
      method.ishaIntervalMinutes != null -> maghribHours + method.ishaIntervalMinutes / 60.0
      method.ishaAngle != null -> {
        val ishaT = hourAngleForSunDepression(clampedLat, decl, method.ishaAngle)
        if (ishaT != null) transit + ishaT else sunsetHours + nightDuration / 7.0
      }
      else -> maghribHours + 1.5
    }

    val fajrMin = toClampedMinute(fajrHours)
    val sunriseMin = toClampedMinute(sunriseHours).coerceAtLeast(fajrMin + 10)
    val dhuhrMin = toClampedMinute(transit).coerceAtLeast(sunriseMin + 10)
    val asrMin = toClampedMinute(asrHours).coerceAtLeast(dhuhrMin + 10)
    val maghribMin = toClampedMinute(maghribHours).coerceAtLeast(asrMin + 10)
    val ishaMin = toClampedMinute(ishaHours).coerceAtLeast(maghribMin + 15)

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

  private fun toClampedMinute(hours: Double): Int {
    val mins = (hours * 60.0).roundToInt()
    return ((mins % 1440) + 1440) % 1440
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
