package com.quran.myprayers

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.myprayers.core.PrayerLocationProvider
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.notifications.PrayerNotificationScheduler
import com.quran.myprayers.ui.CalendarScreen
import com.quran.myprayers.ui.LocationScreen
import com.quran.myprayers.ui.PrayerTimesScreen
import com.quran.myprayers.ui.QiblaScreen
import com.quran.myprayers.ui.SettingsScreen
import com.quran.myprayers.ui.theme.MyPrayersTheme

private enum class MainTab(
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector
) {
  PRAYER_TIMES(R.string.tab_prayer_times, Icons.Filled.NightsStay, Icons.Outlined.NightsStay),
  CALENDAR(R.string.tab_calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
  QIBLA(R.string.tab_qibla, Icons.Filled.Explore, Icons.Outlined.Explore),
  LOCATION(R.string.tab_location, Icons.Filled.LocationOn, Icons.Outlined.LocationOn)
}

class MainActivity : AppCompatActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyPrayersApp()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyPrayersApp() {
  val context = LocalContext.current
  val settings by PrayerPreferences.observe(context).collectAsState()
  var currentTab by rememberSaveable { mutableStateOf(MainTab.PRAYER_TIMES) }
  var showSettings by rememberSaveable { mutableStateOf(false) }

  // Silently refresh GPS location on launch when "Always update your current location" is enabled
  LaunchedEffect(settings.autoUpdateLocation) {
    if (settings.autoUpdateLocation && PrayerLocationProvider.hasLocationPermission(context)) {
      val detected = PrayerLocationProvider.detectCurrentPlace(context)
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
      }
    }
  }

  MyPrayersTheme(themeMode = settings.themeMode) {
    if (showSettings) {
      BackHandler { showSettings = false }
      SettingsScreen(
        settings = settings,
        onBack = { showSettings = false }
      )
    } else {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
          TopAppBar(
            title = { Text(stringResource(R.string.app_name)) },
            actions = {
              IconButton(onClick = { showSettings = true }) {
                Icon(
                  imageVector = Icons.Default.MoreVert,
                  contentDescription = stringResource(R.string.cd_settings)
                )
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface,
              titleContentColor = MaterialTheme.colorScheme.onSurface,
              actionIconContentColor = MaterialTheme.colorScheme.onSurface
            )
          )
        },
        bottomBar = {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
          ) {
            Column(modifier = Modifier.navigationBarsPadding()) {
              HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
              )
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(54.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                MainTab.entries.forEach { tab ->
                  val selected = currentTab == tab
                  val tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  }
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { currentTab = tab }
                      )
                      .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                  ) {
                    if (tab == MainTab.QIBLA) {
                      Icon(
                        painter = painterResource(R.drawable.ic_nav_qibla),
                        contentDescription = stringResource(tab.labelRes),
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                      )
                    } else {
                      Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = stringResource(tab.labelRes),
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                      )
                    }
                    if (selected) {
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = stringResource(tab.labelRes),
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }
                }
              }
            }
          }
        }
      ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (currentTab) {
          MainTab.PRAYER_TIMES -> PrayerTimesScreen(
            settings = settings,
            onLocationClick = { currentTab = MainTab.LOCATION },
            modifier = contentModifier
          )
          MainTab.CALENDAR -> CalendarScreen(
            settings = settings,
            modifier = contentModifier
          )
          MainTab.QIBLA -> QiblaScreen(
            settings = settings,
            modifier = contentModifier
          )
          MainTab.LOCATION -> LocationScreen(
            settings = settings,
            modifier = contentModifier
          )
        }
      }
    }
  }
}
