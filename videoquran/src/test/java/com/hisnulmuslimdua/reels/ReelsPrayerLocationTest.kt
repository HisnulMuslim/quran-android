package com.hisnulmuslimdua.reels

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsPrayerLocationTest {

  @Test
  fun placeLabel_usesName_elseCoordinates() {
    assertEquals("Makkah", ReelsPrayerLocation.placeLabel("Makkah", 21.42, 39.83))
    // Open desert / sea: no place name, so the coordinates themselves.
    assertEquals("24.00°N, 39.60°E", ReelsPrayerLocation.placeLabel(null, 24.0, 39.6))
    assertEquals("33.87°S, 151.21°E", ReelsPrayerLocation.placeLabel("  ", -33.8688, 151.2093))
    assertEquals("40.71°N, 74.01°W", ReelsPrayerLocation.coordinatesLabel(40.7128, -74.0060))
  }

  @Test
  fun pickingACity_replacesDetectedPlace() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    ReelsPrayerLocation.onCityChosenManually(context)
    assertFalse(ReelsPrayerLocation.isFromDevice(context))
  }
}
