package com.quran.myprayers.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat
import androidx.core.os.LocaleListCompat
import com.quran.myprayers.BuildConfig
import com.quran.myprayers.R
import com.quran.myprayers.core.AppLanguage
import com.quran.myprayers.core.AsrMadhab
import com.quran.myprayers.core.HijriCalendar
import com.quran.myprayers.core.PrayerCalcMethod
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.PrayerSlot
import com.quran.myprayers.core.PrayerTimeCalculator
import com.quran.myprayers.notifications.PrayerNotificationScheduler
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  settings: PrayerSettings,
  onOpenWidgets: () -> Unit,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val locale = Locale.getDefault()

  var showLanguageDialog by remember { mutableStateOf(false) }
  var showMethodDialog by remember { mutableStateOf(false) }
  var showRamadanIshaDialog by remember { mutableStateOf(false) }
  var showAsrDialog by remember { mutableStateOf(false) }
  var showHijriDialog by remember { mutableStateOf(false) }
  var showIqamaDialog by remember { mutableStateOf(false) }
  var showExactAlarmAsk by remember { mutableStateOf(false) }
  // Re-read on resume so the "Exact Prayer Timing" row updates after the system screen.
  var exactGranted by remember { mutableStateOf(PrayerNotificationScheduler.canScheduleExactAlarms(context)) }
  var batteryUnrestricted by remember { mutableStateOf(isBatteryUnrestricted(context)) }
  LifecycleResumeEffect(Unit) {
    exactGranted = PrayerNotificationScheduler.canScheduleExactAlarms(context)
    batteryUnrestricted = isBatteryUnrestricted(context)
    onPauseOrDispose { }
  }

  val notificationPermLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    PrayerPreferences.update(context) { it.copy(notificationsEnabled = granted) }
    PrayerNotificationScheduler.rescheduleAll(context)
    if (granted && ExactAlarmPrompt.shouldAsk(context)) showExactAlarmAsk = true
  }

  val ringtoneLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      @Suppress("DEPRECATION")
      val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
      val title = if (uri == null) {
        context.getString(R.string.settings_ringtone_silent)
      } else {
        RingtoneManager.getRingtone(context, uri)?.getTitle(context)
          ?: context.getString(R.string.settings_ringtone_default)
      }
      PrayerPreferences.update(context) {
        it.copy(
          ringtoneUri = uri?.toString() ?: "",
          ringtoneTitle = title
        )
      }
      PrayerNotificationScheduler.rescheduleAll(context)
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.settings_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = null
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface
        )
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
    ) {
      // Language Section
      SettingsSectionHeader(stringResource(R.string.settings_section_language))
      SettingsItem(
        title = stringResource(R.string.settings_display_language),
        subtitle = when (settings.language) {
          AppLanguage.SYSTEM -> stringResource(R.string.language_system)
          AppLanguage.ENGLISH -> stringResource(R.string.language_english)
          AppLanguage.ARABIC -> stringResource(R.string.language_arabic)
        },
        onClick = { showLanguageDialog = true }
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      // Prayer Time Settings
      SettingsSectionHeader(stringResource(R.string.settings_section_prayer))
      SettingsItem(
        title = stringResource(R.string.settings_calc_method),
        subtitle = settings.calcMethod.displayName(locale),
        onClick = { showMethodDialog = true }
      )
      if (settings.calcMethod == PrayerCalcMethod.UMM_AL_QURA) {
        SettingsItem(
          title = stringResource(R.string.settings_ramadan_isha),
          subtitle = stringResource(R.string.ramadan_isha_minutes, settings.ramadanIshaMinutes),
          onClick = { showRamadanIshaDialog = true }
        )
      }
      SettingsItem(
        title = stringResource(R.string.settings_asr_method),
        subtitle = when (settings.asrMadhab) {
          AsrMadhab.SHAFI -> stringResource(R.string.asr_shafi)
          AsrMadhab.HANAFI -> stringResource(R.string.asr_hanafi)
        },
        onClick = { showAsrDialog = true }
      )
      SettingsItem(
        title = stringResource(R.string.settings_hijri_offset),
        subtitle = if (settings.hijriOffsetDays == 0) {
          stringResource(R.string.hijri_offset_none)
        } else {
          stringResource(R.string.hijri_offset_days, settings.hijriOffsetDays)
        },
        onClick = { showHijriDialog = true }
      )
      SettingsToggleItem(
        title = stringResource(R.string.settings_hijri_maghrib_title),
        subtitle = stringResource(R.string.settings_hijri_maghrib_desc),
        checked = settings.hijriStartsAtMaghrib,
        onCheckedChange = { enabled ->
          PrayerPreferences.update(context) { it.copy(hijriStartsAtMaghrib = enabled) }
        }
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      // Notifications
      SettingsSectionHeader(stringResource(R.string.settings_section_notifications))
      SettingsToggleItem(
        title = stringResource(R.string.settings_notifications_title),
        subtitle = stringResource(R.string.settings_notifications_desc),
        checked = settings.notificationsEnabled,
        onCheckedChange = { enabled ->
          if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PrayerNotificationScheduler.hasNotificationPermission(context)
          ) {
            val activity = context.findActivity()
            val canAsk = !PrayerPreferences.wasNotificationPermissionAsked(context) || activity == null ||
              ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
            if (canAsk) {
              PrayerPreferences.markNotificationPermissionAsked(context)
              notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              // Android no longer shows the prompt after repeated refusals; only its settings can allow it.
              openNotificationSettings(context)
            }
          } else {
            PrayerPreferences.update(context) { it.copy(notificationsEnabled = enabled) }
            PrayerNotificationScheduler.rescheduleAll(context)
            if (enabled && ExactAlarmPrompt.shouldAsk(context)) showExactAlarmAsk = true
          }
        }
      )
      SettingsItem(
        title = stringResource(R.string.settings_iqama_title),
        subtitle = if (settings.iqamaEnabled) {
          stringResource(R.string.settings_iqama_enabled)
        } else {
          stringResource(R.string.settings_iqama_disabled)
        },
        onClick = { showIqamaDialog = true }
      )
      SettingsItem(
        title = stringResource(R.string.settings_ringtone_title),
        subtitle = settings.ringtoneTitle ?: stringResource(R.string.settings_ringtone_default),
        onClick = {
          val currentUri: Uri? = when (settings.ringtoneUri) {
            "" -> null
            null -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            else -> Uri.parse(settings.ringtoneUri)
          }
          val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
          }
          ringtoneLauncher.launch(intent)
        }
      )
      SettingsToggleItem(
        title = stringResource(R.string.settings_vibrate_title),
        subtitle = null,
        checked = settings.vibrateEnabled,
        onCheckedChange = { vibrate ->
          PrayerPreferences.update(context) { it.copy(vibrateEnabled = vibrate) }
          PrayerNotificationScheduler.rescheduleAll(context)
        }
      )
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        SettingsItem(
          title = stringResource(R.string.settings_exact_alarm_title),
          subtitle = if (exactGranted) {
            stringResource(R.string.settings_exact_alarm_granted)
          } else {
            stringResource(R.string.settings_exact_alarm_needed)
          },
          onClick = { ExactAlarmPrompt.openSystemScreen(context) }
        )
      }
      // Samsung and others put rarely-opened apps to sleep, which can delay the adhan alert even
      // with exact alarms. Only a shortcut to the system battery screen: no permission needed
      // (we deliberately do not use REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, a Play-sensitive one).
      if (settings.notificationsEnabled && !batteryUnrestricted) {
        SettingsItem(
          title = stringResource(R.string.settings_battery_title),
          subtitle = stringResource(R.string.settings_battery_desc),
          onClick = { openBatterySettings(context) }
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      // Home Screen Widgets
      SettingsSectionHeader(stringResource(R.string.widgets_settings_section))
      SettingsItem(
        title = stringResource(R.string.widgets_settings_item),
        subtitle = stringResource(R.string.widgets_settings_desc),
        onClick = onOpenWidgets
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      // About
      SettingsSectionHeader(stringResource(R.string.settings_section_about))
      SettingsItem(
        title = stringResource(R.string.settings_about_title),
        subtitle = stringResource(R.string.settings_about_subtitle, BuildConfig.VERSION_NAME),
        onClick = null
      )

      Spacer(modifier = Modifier.height(24.dp))
    }
  }

  // Language Picker Dialog
  if (showLanguageDialog) {
    SingleChoiceDialog(
      title = stringResource(R.string.settings_display_language),
      options = listOf(
        AppLanguage.SYSTEM to stringResource(R.string.language_system),
        AppLanguage.ENGLISH to stringResource(R.string.language_english),
        AppLanguage.ARABIC to stringResource(R.string.language_arabic)
      ),
      selected = settings.language,
      onSelect = { lang ->
        PrayerPreferences.update(context) { it.copy(language = lang) }
        val locales = if (lang.tag.isEmpty()) {
          LocaleListCompat.getEmptyLocaleList()
        } else {
          LocaleListCompat.forLanguageTags(lang.tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
        showLanguageDialog = false
      },
      onDismiss = { showLanguageDialog = false }
    )
  }

  // Calculation Method Dialog
  if (showMethodDialog) {
    SingleChoiceDialog(
      title = stringResource(R.string.settings_calc_method),
      options = PrayerCalcMethod.entries.map { it to it.displayName(locale) },
      selected = settings.calcMethod,
      onSelect = { method ->
        PrayerPreferences.update(context) { it.copy(calcMethod = method, calcMethodIsManual = true) }
        PrayerNotificationScheduler.rescheduleAll(context)
        showMethodDialog = false
      },
      onDismiss = { showMethodDialog = false }
    )
  }

  // Ramadan Isha Dialog (Umm Al-Qura only)
  if (showRamadanIshaDialog) {
    SingleChoiceDialog(
      title = stringResource(R.string.settings_ramadan_isha),
      options = PrayerTimeCalculator.RAMADAN_ISHA_OPTIONS.map {
        it to stringResource(R.string.ramadan_isha_minutes, it)
      },
      selected = settings.ramadanIshaMinutes,
      onSelect = { minutes ->
        PrayerPreferences.update(context) { it.copy(ramadanIshaMinutes = minutes) }
        PrayerNotificationScheduler.rescheduleAll(context)
        showRamadanIshaDialog = false
      },
      onDismiss = { showRamadanIshaDialog = false }
    )
  }

  // Asr Madhab Dialog
  if (showAsrDialog) {
    SingleChoiceDialog(
      title = stringResource(R.string.settings_asr_method),
      options = listOf(
        AsrMadhab.SHAFI to stringResource(R.string.asr_shafi),
        AsrMadhab.HANAFI to stringResource(R.string.asr_hanafi)
      ),
      selected = settings.asrMadhab,
      onSelect = { madhab ->
        PrayerPreferences.update(context) { it.copy(asrMadhab = madhab) }
        PrayerNotificationScheduler.rescheduleAll(context)
        showAsrDialog = false
      },
      onDismiss = { showAsrDialog = false }
    )
  }

  // Hijri Offset Dialog
  if (showHijriDialog) {
    SingleChoiceDialog(
      title = stringResource(R.string.settings_hijri_offset),
      options = HijriCalendar.OFFSET_RANGE.map { offset ->
        offset to if (offset == 0) {
          stringResource(R.string.hijri_offset_none)
        } else {
          stringResource(R.string.hijri_offset_days, offset)
        }
      },
      selected = settings.hijriOffsetDays,
      onSelect = { offset ->
        PrayerPreferences.update(context) { it.copy(hijriOffsetDays = offset) }
        showHijriDialog = false
      },
      onDismiss = { showHijriDialog = false }
    )
  }

  // Iqama Notifications Dialog
  if (showExactAlarmAsk) {
    ExactAlarmDialog(onDismiss = { showExactAlarmAsk = false })
  }

  if (showIqamaDialog) {
    IqamaSettingsDialog(
      settings = settings,
      onToggle = { enabled ->
        PrayerPreferences.update(context) { it.copy(iqamaEnabled = enabled) }
        PrayerNotificationScheduler.rescheduleAll(context)
      },
      onAdjustMinutes = { slot, delta ->
        PrayerPreferences.update(context) { current ->
          val nextMin = (current.iqamaMinutesFor(slot) + delta).coerceIn(5, 60)
          current.copy(iqamaMinutes = current.iqamaMinutes + (slot to nextMin))
        }
        PrayerNotificationScheduler.rescheduleAll(context)
      },
      onDismiss = { showIqamaDialog = false }
    )
  }
}

private fun Context.findActivity(): Activity? {
  var current: Context? = this
  while (current is ContextWrapper) {
    if (current is Activity) return current
    current = current.baseContext
  }
  return null
}

@RequiresApi(Build.VERSION_CODES.O)
private fun openNotificationSettings(context: Context) {
  val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
  runCatching { context.startActivity(intent) }
}

@Composable
private fun SettingsSectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
    fontWeight = FontWeight.Medium,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp)
  )
}

@Composable
private fun SettingsItem(
  title: String,
  subtitle: String?,
  onClick: (() -> Unit)?
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .padding(horizontal = 20.dp, vertical = 14.dp)
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onBackground
    )
    if (subtitle != null) {
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun SettingsToggleItem(
  title: String,
  subtitle: String?,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
      if (subtitle != null) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun <T> SingleChoiceDialog(
  title: String,
  options: List<Pair<T, String>>,
  selected: T,
  onSelect: (T) -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        options.forEach { (value, label) ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelect(value) }
              .padding(vertical = 8.dp)
          ) {
            RadioButton(selected = value == selected, onClick = { onSelect(value) })
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    }
  )
}

@Composable
private fun IqamaSettingsDialog(
  settings: PrayerSettings,
  onToggle: (Boolean) -> Unit,
  onAdjustMinutes: (PrayerSlot, Int) -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.settings_iqama_title)) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = stringResource(R.string.settings_iqama_title),
            style = MaterialTheme.typography.bodyLarge
          )
          Switch(checked = settings.iqamaEnabled, onCheckedChange = onToggle)
        }
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        PrayerSlot.obligatorySlots.forEach { slot ->
          val mins = settings.iqamaMinutesFor(slot)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(slot.labelRes()),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
              )
              Text(
                text = stringResource(R.string.settings_iqama_minutes_after, mins),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            IconButton(
              onClick = { onAdjustMinutes(slot, -5) },
              enabled = mins > 5
            ) {
              Icon(Icons.Default.Remove, contentDescription = null)
            }
            IconButton(
              onClick = { onAdjustMinutes(slot, 5) },
              enabled = mins < 60
            ) {
              Icon(Icons.Default.Add, contentDescription = null)
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_done))
      }
    }
  )
}

private fun isBatteryUnrestricted(context: Context): Boolean {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
  val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
  return pm.isIgnoringBatteryOptimizations(context.packageName)
}

/** App info (Battery → Unrestricted lives there, notably on Samsung), else the system list. */
private fun openBatterySettings(context: Context) {
  val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
    data = Uri.parse("package:${context.packageName}")
  }
  val opened = runCatching { context.startActivity(appInfo) }.isSuccess
  if (!opened) runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
}
