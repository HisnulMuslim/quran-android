package com.quran.myprayers.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Great-circle initial bearing from any coordinate to the Kaaba in Makkah.
 */
object QiblaCalculator {
  private const val KAABA_LAT_DEG = 21.422487
  private const val KAABA_LON_DEG = 39.826206

  /**
   * Returns Qibla bearing in degrees clockwise from True North in [0.0, 360.0).
   */
  fun bearingDegrees(latitude: Double, longitude: Double): Double {
    val lat1 = latitude * PI / 180.0
    val lat2 = KAABA_LAT_DEG * PI / 180.0
    val dLon = (KAABA_LON_DEG - longitude) * PI / 180.0

    val y = sin(dLon) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
    val rawDeg = atan2(y, x) * 180.0 / PI
    return ((rawDeg % 360.0) + 360.0) % 360.0
  }

  /**
   * Smallest signed angular difference in degrees in (-180, 180].
   */
  fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
    var diff = (toDeg - fromDeg) % 360f
    if (diff > 180f) diff -= 360f
    if (diff <= -180f) diff += 360f
    return diff
  }

  fun isAlignedWithQibla(deviceAzimuthDeg: Float, qiblaBearingDeg: Float, toleranceDeg: Float = 5f): Boolean {
    return abs(shortestAngleDelta(deviceAzimuthDeg, qiblaBearingDeg)) <= toleranceDeg
  }
}
