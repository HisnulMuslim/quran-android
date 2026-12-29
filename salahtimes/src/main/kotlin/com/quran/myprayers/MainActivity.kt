package com.quran.myprayers

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.quran.myprayers.core.WidgetTheme
import com.quran.myprayers.notifications.PrayerNotificationScheduler
import com.quran.myprayers.ui.CalendarScreen
import com.quran.myprayers.ui.ExactAlarmDialog
import com.quran.myprayers.ui.ExactAlarmPrompt
import com.quran.myprayers.ui.LocationScreen
import com.quran.myprayers.ui.PrayerTimesScreen
import com.quran.myprayers.ui.QiblaScreen
import com.quran.myprayers.ui.SettingsScreen
import com.quran.myprayers.ui.WidgetsScreen
import com.quran.myprayers.ui.theme.MyPrayersTheme
import com.quran.myprayers.widget.SalahWidgets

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

  private var pendingTab by mutableStateOf<MainTab?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    pendingTab = tabFromIntent(intent)
    setContent {
      MyPrayersApp(
        requestedTab = pendingTab,
        onConsumeRequestedTab = { pendingTab = null }
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    tabFromIntent(intent)?.let { pendingTab = it }
  }

  private fun tabFromIntent(intent: Intent?): MainTab? = when (intent?.getStringExtra(SalahWidgets.EXTRA_INITIAL_TAB)) {
    SalahWidgets.TAB_CALENDAR -> MainTab.CALENDAR
    SalahWidgets.TAB_PRAYER_TIMES -> MainTab.PRAYER_TIMES
    else -> null
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyPrayersApp(
  requestedTab: MainTab?,
  onConsumeRequestedTab: () -> Unit
) {
  val context = LocalContext.current
  val settings by PrayerPreferences.observe(context).collectAsState()
  var currentTab by rememberSaveable { mutableStateOf(MainTab.PRAYER_TIMES) }
  var showSettings by rememberSaveable { mutableStateOf(false) }
  var showWidgets by rememberSaveable { mutableStateOf(false) }
  var showThemeSheet by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(requestedTab) {
    if (requestedTab != null) {
      currentTab = requestedTab
      showSettings = false
      showWidgets = false
      onConsumeRequestedTab()
    }
  }

  // Alerts are on by default, so ask for the permission they need on first launch (Android 13+).
  // If it is refused, turn the setting off so the screen never shows alerts that cannot arrive.
  var showExactAlarmAsk by remember { mutableStateOf(false) }
  val notificationPermLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    PrayerPreferences.update(context) { it.copy(notificationsEnabled = granted) }
    PrayerNotificationScheduler.rescheduleAll(context)
    if (granted && ExactAlarmPrompt.shouldAsk(context)) showExactAlarmAsk = true
  }
  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.notificationsEnabled &&
      !PrayerNotificationScheduler.hasNotificationPermission(context)
    ) {
      if (PrayerPreferences.wasNotificationPermissionAsked(context)) {
        PrayerPreferences.update(context) { it.copy(notificationsEnabled = false) }
        PrayerNotificationScheduler.rescheduleAll(context)
      } else {
        PrayerPreferences.markNotificationPermissionAsked(context)
        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  // Silently refresh GPS location on launch when "Always update your current location" is enabled
  LaunchedEffect(settings.autoUpdateLocation) {
    if (settings.autoUpdateLocation && PrayerLocationProvider.hasLocationPermission(context)) {
      val detected = PrayerLocationProvider.detectCurrentPlace(context)
      if (detected != null) {
        PrayerPreferences.update(context) {
          it.withPlace(detected, fromDevice = true)
        }
        PrayerNotificationScheduler.rescheduleAll(context)
      }
    }
  }

  MyPrayersTheme(widgetTheme = settings.widgetTheme) {
    if (showExactAlarmAsk) {
      ExactAlarmDialog(onDismiss = { showExactAlarmAsk = false })
    }
    if (showWidgets) {
      BackHandler { showWidgets = false }
      WidgetsScreen(
        settings = settings,
        onBack = { showWidgets = false }
      )
    } else if (showSettings) {
      BackHandler { showSettings = false }
      SettingsScreen(
        settings = settings,
        onOpenWidgets = {
          showSettings = false
          showWidgets = true
        },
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
              IconButton(onClick = { showThemeSheet = true }) {
                Icon(
                  imageVector = Icons.Outlined.Palette,
                  contentDescription = stringResource(R.string.cd_theme)
                )
              }
              IconButton(onClick = { showWidgets = true }) {
                Icon(
                  imageVector = Icons.Outlined.Widgets,
                  contentDescription = stringResource(R.string.cd_widgets)
                )
              }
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
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = stringResource(tab.labelRes),
                      fontSize = 10.sp,
                      lineHeight = 12.sp,
                      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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

      if (showThemeSheet) {
        ModalBottomSheet(
          onDismissRequest = { showThemeSheet = false },
          containerColor = MaterialTheme.colorScheme.surface
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 20.dp, vertical = 8.dp)
          ) {
            Text(
              text = stringResource(R.string.theme_picker_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            WidgetTheme.entries.forEach { theme ->
              val selected = settings.widgetTheme == theme
              val (swatchBg, swatchAccent) = theme.swatchColors()
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else Color.Transparent
                  )
                  .clickable {
                    PrayerPreferences.update(context) { it.copy(widgetTheme = theme) }
                    showThemeSheet = false
                  }
                  .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                val rimColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                Canvas(modifier = Modifier.size(22.dp)) {
                  drawArc(
                    color = swatchBg,
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = true
                  )
                  drawArc(
                    color = swatchAccent,
                    startAngle = 270f,
                    sweepAngle = 180f,
                    useCenter = true
                  )
                  drawCircle(
                    color = rimColor,
                    style = Stroke(width = 1.dp.toPx())
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = stringResource(theme.labelRes()),
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f)
                )
                if (selected) {
                  Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(16.dp))
          }
        }
      }
    }
  }
}

private fun WidgetTheme.labelRes(): Int = when (this) {
  WidgetTheme.CHARCOAL -> R.string.widget_style_charcoal
  WidgetTheme.CHARCOAL_GOLD -> R.string.widget_style_charcoal_gold
  WidgetTheme.FROSTED_GLASS -> R.string.widget_style_frosted_glass
  WidgetTheme.MIDNIGHT_GOLD -> R.string.widget_style_midnight_gold
  WidgetTheme.EMERALD -> R.string.widget_style_emerald
  WidgetTheme.LIGHT -> R.string.widget_style_light
}

private fun WidgetTheme.swatchColors(): Pair<Color, Color> = when (this) {
  WidgetTheme.CHARCOAL -> Color(0xFF1C1C1F) to Color(0xFF6FD3B8)
  WidgetTheme.CHARCOAL_GOLD -> Color(0xFF1C1C1F) to Color(0xFFE8C987)
  WidgetTheme.FROSTED_GLASS -> Color(0xFF181B24) to Color(0xFF7D8CE0)
  WidgetTheme.MIDNIGHT_GOLD -> Color(0xFF0D1628) to Color(0xFF7CC4FA)
  WidgetTheme.EMERALD -> Color(0xFF0F3D33) to Color(0xFF6FD3B8)
  WidgetTheme.LIGHT -> Color(0xFFFFFFFF) to Color(0xFF4758B8)
}
