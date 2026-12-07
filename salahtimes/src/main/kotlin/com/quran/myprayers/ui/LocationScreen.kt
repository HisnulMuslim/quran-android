package com.quran.myprayers.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quran.myprayers.R
import com.quran.myprayers.core.PrayerCityPreset
import com.quran.myprayers.core.PrayerLocationProvider
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.PrayerTimeCalculator
import com.quran.myprayers.notifications.PrayerNotificationScheduler
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun LocationScreen(
  settings: PrayerSettings,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val locale = Locale.getDefault()

  var searchQuery by remember { mutableStateOf("") }
  var detectingGps by remember { mutableStateOf(false) }
  var searchingOnline by remember { mutableStateOf(false) }

  val detectNow: () -> Unit = {
    detectingGps = true
    scope.launch {
      val detected = PrayerLocationProvider.detectCurrentPlace(context)
      detectingGps = false
      if (detected != null) {
        PrayerPreferences.update(context) {
          it.copy(
            cityName = detected.name,
            latitude = detected.latitude,
            longitude = detected.longitude,
            timeZoneId = detected.timeZoneId,
            isFromDevice = true,
            calcMethod = detected.suggestedMethod
          )
        }
        PrayerNotificationScheduler.rescheduleAll(context)
        Toast.makeText(
          context,
          context.getString(R.string.location_updated, detected.name),
          Toast.LENGTH_SHORT
        ).show()
      } else {
        Toast.makeText(
          context,
          context.getString(R.string.location_failed),
          Toast.LENGTH_SHORT
        ).show()
      }
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { results ->
    val granted = results.values.any { it }
    if (granted) {
      detectNow()
    } else {
      Toast.makeText(
        context,
        context.getString(R.string.location_permission_denied),
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  val requestGps: () -> Unit = {
    if (PrayerLocationProvider.hasLocationPermission(context)) {
      detectNow()
    } else {
      permissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_COARSE_LOCATION,
          Manifest.permission.ACCESS_FINE_LOCATION
        )
      )
    }
  }

  val filteredCities = remember(searchQuery, locale) {
    val q = searchQuery.trim()
    if (q.isEmpty()) {
      PrayerTimeCalculator.CITY_PRESETS
    } else {
      PrayerTimeCalculator.CITY_PRESETS.filter { city ->
        city.nameEn.contains(q, ignoreCase = true) ||
          city.nameAr.contains(q, ignoreCase = true) ||
          city.countryEn.contains(q, ignoreCase = true) ||
          city.countryAr.contains(q, ignoreCase = true)
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp, vertical = 12.dp)
  ) {
    // Current Selected Location Card
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 1.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = settings.cityName,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "${PrayerLocationProvider.coordinatesLabel(settings.latitude, settings.longitude)} · ${settings.calcMethod.displayName(locale)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          if (settings.isFromDevice) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.primaryContainer
            ) {
              Text(
                text = stringResource(R.string.location_gps_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
          onClick = requestGps,
          enabled = !detectingGps,
          modifier = Modifier.fillMaxWidth()
        ) {
          if (detectingGps) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.location_detecting))
          } else {
            Icon(
              imageVector = Icons.Default.MyLocation,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.location_use_gps))
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              val next = !settings.autoUpdateLocation
              PrayerPreferences.update(context) { it.copy(autoUpdateLocation = next) }
              if (next) requestGps()
            }
            .padding(vertical = 4.dp)
        ) {
          Text(
            text = stringResource(R.string.location_auto_update),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
          )
          Checkbox(
            checked = settings.autoUpdateLocation,
            onCheckedChange = { checked ->
              PrayerPreferences.update(context) { it.copy(autoUpdateLocation = checked) }
              if (checked) requestGps()
            }
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    // City Search Field
    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      placeholder = { Text(stringResource(R.string.location_search_hint)) },
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(onClick = { searchQuery = "" }) {
            Icon(Icons.Default.Clear, contentDescription = null)
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(8.dp))

    // Offline City List + Online Geocoder Search Option
    LazyColumn(modifier = Modifier.weight(1f)) {
      if (searchQuery.trim().length >= 2) {
        item(key = "online_search") {
          OutlinedButton(
            onClick = {
              searchingOnline = true
              scope.launch {
                val found = PrayerLocationProvider.searchCityOnline(context, searchQuery)
                searchingOnline = false
                if (found != null) {
                  PrayerPreferences.update(context) {
                    it.copy(
                      cityName = found.name,
                      latitude = found.latitude,
                      longitude = found.longitude,
                      timeZoneId = found.timeZoneId,
                      isFromDevice = false,
                      calcMethod = found.suggestedMethod
                    )
                  }
                  PrayerNotificationScheduler.rescheduleAll(context)
                  searchQuery = ""
                  Toast.makeText(
                    context,
                    context.getString(R.string.location_updated, found.name),
                    Toast.LENGTH_SHORT
                  ).show()
                } else {
                  Toast.makeText(
                    context,
                    context.getString(R.string.location_no_results),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              }
            },
            enabled = !searchingOnline,
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 4.dp)
          ) {
            if (searchingOnline) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
            }
            Text(stringResource(R.string.location_search_online, searchQuery.trim()))
          }
        }
      }

      items(filteredCities, key = { it.id }) { city ->
        CityRow(
          city = city,
          locale = locale,
          isSelected = !settings.isFromDevice &&
            (settings.cityName == city.nameEn || settings.cityName == city.nameAr),
          onClick = {
            PrayerPreferences.update(context) {
              it.copy(
                cityName = city.displayName(locale),
                latitude = city.latitude,
                longitude = city.longitude,
                timeZoneId = city.timeZoneId,
                isFromDevice = false,
                calcMethod = city.defaultMethod,
                asrMadhab = city.defaultMadhab
              )
            }
            PrayerNotificationScheduler.rescheduleAll(context)
          }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
      }
    }
  }
}

@Composable
private fun CityRow(
  city: PrayerCityPreset,
  locale: Locale,
  isSelected: Boolean,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = city.displayName(locale),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
      )
      Text(
        text = city.displayCountry(locale),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    if (isSelected) {
      Icon(
        imageVector = Icons.Default.Check,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary
      )
    }
  }
}
