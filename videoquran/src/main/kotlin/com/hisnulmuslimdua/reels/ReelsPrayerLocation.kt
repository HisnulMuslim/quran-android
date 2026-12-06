package com.hisnulmuslimdua.reels

import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Salah times from where the user actually is (a desert camp, the road to Makkah), not only from a
 * listed city.
 *
 * "Use my location" asks the phone for a fresh position (coarse, about 2 km, plenty for prayer
 * times) and saves its exact coordinates. It runs only when tapped: someone on the move taps it again.
 *
 * Everything lands in the one prayer setting in [ReelsKhatmahStore], which Prayer Times, both
 * widgets, Reading Plan reminders and Before Sleep (after Isha) all read. iOS: VQPrayerLocation.
 */
internal object ReelsPrayerLocation {
  private const val FRESH_FIX_TIMEOUT_MS = 15_000L
  /** A position the phone got this recently is used as is (no wait for a new fix). */
  private const val RECENT_FIX_MS = 2 * 60 * 1000L

  private const val PREFS = "reels_prayer_location_prefs"
  private const val KEY_FROM_DEVICE = "from_device"

  /** A detection outlives the screen that started it (leaving the page mid-way still saves it). */
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  /** [detectAndApply] in the app scope; [onResult] gets the label, or null when it failed. */
  fun detectAsync(context: Context, onResult: (String?) -> Unit) {
    val appContext = context.applicationContext
    appScope.launch { onResult(detectAndApply(appContext)) }
  }

  private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  /** True when the saved place came from the phone's location rather than the city list. */
  fun isFromDevice(context: Context): Boolean = prefs(context).getBoolean(KEY_FROM_DEVICE, false)

  fun hasPermission(context: Context): Boolean = ReelsKhatmahReminderManager.hasCoarseLocationPermission(context)

  /** A city picked from the list replaces the detected place. */
  fun onCityChosenManually(context: Context) {
    prefs(context).edit().putBoolean(KEY_FROM_DEVICE, false).apply()
  }

  /** "Mecca", or "23.90°N, 39.10°E" where the phone has no name for the place (open desert, sea). */
  fun placeLabel(name: String?, latitude: Double, longitude: Double): String =
    name?.takeIf { it.isNotBlank() } ?: coordinatesLabel(latitude, longitude)

  fun coordinatesLabel(latitude: Double, longitude: Double): String {
    val ns = if (latitude >= 0) "N" else "S"
    val ew = if (longitude >= 0) "E" else "W"
    return String.format(Locale.US, "%.2f°%s, %.2f°%s", kotlin.math.abs(latitude), ns, kotlin.math.abs(longitude), ew)
  }

  /**
   * Gets a fresh position and saves it as the prayer location. Returns the place label, or null when
   * there is no permission or no position.
   */
  suspend fun detectAndApply(context: Context): String? {
    val location = currentLocation(context) ?: return null
    return apply(context, location)
  }

  private suspend fun apply(context: Context, location: Location): String {
    val lat = location.latitude
    val lon = location.longitude
    val name = withContext(Dispatchers.IO) { placeName(context, lat, lon) }
    val label = placeLabel(name, lat, lon)
    ReelsKhatmahStore.updatePrayerSettings(
      context = context,
      prayerTimesEnabled = true,
      cityName = label,
      latitude = lat,
      longitude = lon,
      calcMethod = ReelsPrayerTimeCalculator.suggestCalcMethod(lat, lon, java.util.TimeZone.getDefault().id)
    )
    prefs(context).edit().putBoolean(KEY_FROM_DEVICE, true).apply()
    return label
  }

  @Suppress("DEPRECATION")
  private fun placeName(context: Context, lat: Double, lon: Double): String? {
    if (!Geocoder.isPresent()) return null
    return runCatching {
      Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { addr ->
        addr.locality ?: addr.subAdminArea ?: addr.adminArea
      }
    }.getOrNull()
  }

  /**
   * The phone's own position if it is under 2 minutes old; otherwise a fresh fix (up to 15 s), else
   * the newest position it has.
   */
  private suspend fun currentLocation(context: Context): Location? {
    if (!hasPermission(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val lastKnown = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
      addAll(listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER))
    }.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
      .maxByOrNull { it.time }
    if (lastKnown != null && System.currentTimeMillis() - lastKnown.time < RECENT_FIX_MS) return lastKnown

    val provider = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
      add(LocationManager.NETWORK_PROVIDER)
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
