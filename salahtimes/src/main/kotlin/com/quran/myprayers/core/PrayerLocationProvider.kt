package com.quran.myprayers.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DetectedPlace(
  val name: String,
  val latitude: Double,
  val longitude: Double,
  val timeZoneId: String,
  val suggestedMethod: PrayerCalcMethod
)

/**
 * Lightweight device location + Geocoder city search with zero Play Services dependency.
 */
object PrayerLocationProvider {
  private const val FRESH_FIX_TIMEOUT_MS = 12_000L
  private val STATE_ZONE_COUNTRIES = setOf("US", "CA", "AU")
  private const val RECENT_FIX_MS = 2 * 60 * 1000L

  fun hasLocationPermission(context: Context): Boolean {
    val coarse = ContextCompat.checkSelfPermission(
      context, Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val fine = ContextCompat.checkSelfPermission(
      context, Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return coarse || fine
  }

  fun coordinatesLabel(latitude: Double, longitude: Double): String {
    val ns = if (latitude >= 0) "N" else "S"
    val ew = if (longitude >= 0) "E" else "W"
    return String.format(Locale.US, "%.2f°%s, %.2f°%s", abs(latitude), ns, abs(longitude), ew)
  }

  suspend fun detectCurrentPlace(context: Context): DetectedPlace? {
    val location = currentLocation(context) ?: return null
    val lat = location.latitude
    val lon = location.longitude
    val name = withContext(Dispatchers.IO) { reverseGeocodeName(context, lat, lon) }
      ?: coordinatesLabel(lat, lon)
    val tzId = TimeZone.getDefault().id
    return DetectedPlace(
      name = name,
      latitude = lat,
      longitude = lon,
      timeZoneId = tzId,
      suggestedMethod = PrayerTimeCalculator.suggestCalcMethod(lat, lon, tzId)
    )
  }

  @Suppress("DEPRECATION")
  suspend fun searchCityOnline(context: Context, query: String): DetectedPlace? =
    withContext(Dispatchers.IO) {
      if (query.isBlank() || !Geocoder.isPresent()) return@withContext null
      runCatching {
        val results = Geocoder(context, Locale.getDefault()).getFromLocationName(query.trim(), 1)
        val addr = results?.firstOrNull() ?: return@runCatching null
        val lat = addr.latitude
        val lon = addr.longitude
        val label = listOfNotNull(
          addr.locality ?: addr.subAdminArea ?: addr.featureName,
          addr.countryName
        ).distinct().joinToString(", ").ifBlank { query.trim() }
        val stateEn = if (addr.countryCode in STATE_ZONE_COUNTRIES) englishStateName(context, lat, lon) else null
        val tzId = TimeZoneCities.timeZoneFor(addr.countryCode, stateEn, lat, lon)
        DetectedPlace(
          name = label,
          latitude = lat,
          longitude = lon,
          timeZoneId = tzId,
          suggestedMethod = PrayerTimeCalculator.suggestCalcMethod(lat, lon, tzId)
        )
      }.getOrNull()
    }

  @Suppress("DEPRECATION")
  private fun englishStateName(context: Context, lat: Double, lon: Double): String? = runCatching {
    Geocoder(context, Locale.US).getFromLocation(lat, lon, 1)?.firstOrNull()?.adminArea
  }.getOrNull()

  @Suppress("DEPRECATION")
  private fun reverseGeocodeName(context: Context, lat: Double, lon: Double): String? {
    if (!Geocoder.isPresent()) return null
    return runCatching {
      Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { addr ->
        addr.locality ?: addr.subAdminArea ?: addr.adminArea
      }
    }.getOrNull()
  }

  @SuppressLint("MissingPermission") // checked on the first line
  private suspend fun currentLocation(context: Context): Location? {
    if (!hasLocationPermission(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val lastKnown = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
      addAll(listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER))
    }.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
      .maxByOrNull { it.time }

    if (lastKnown != null && System.currentTimeMillis() - lastKnown.time < RECENT_FIX_MS) {
      return lastKnown
    }

    val provider = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
      add(LocationManager.NETWORK_PROVIDER)
      add(LocationManager.GPS_PROVIDER)
    }.firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

    if (provider != null) {
      val fresh = withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
        suspendCancellableCoroutine<Location?> { cont ->
          val signal = androidx.core.os.CancellationSignal()
          cont.invokeOnCancellation { signal.cancel() }
          try {
            LocationManagerCompat.getCurrentLocation(
              manager, provider, signal, ContextCompat.getMainExecutor(context)
            ) { loc -> if (cont.isActive) cont.resume(loc) }
          } catch (_: SecurityException) {
            if (cont.isActive) cont.resume(null)
          } catch (_: IllegalArgumentException) {
            if (cont.isActive) cont.resume(null)
          }
        }
      }
      if (fresh != null) return fresh
    }
    return lastKnown
  }
}
