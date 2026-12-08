package com.quran.myprayers.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.quran.myprayers.R
import com.quran.myprayers.notifications.PrayerNotificationScheduler

/**
 * Android 14+ turns "Alarms & reminders" off for new installs, and without it adhan/iqama alerts
 * may arrive late (and widget countdowns can briefly run past zero). We ask right after the user
 * turns alerts on, with the reason, at most once per app session so a declined ask never nags.
 * Uses SCHEDULE_EXACT_ALARM (user-granted, allowed by Play) — not the restricted USE_EXACT_ALARM.
 */
object ExactAlarmPrompt {
  private var askedThisSession = false

  /** True when the ask should be shown now; marks it as asked. */
  fun shouldAsk(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    if (askedThisSession || PrayerNotificationScheduler.canScheduleExactAlarms(context)) return false
    askedThisSession = true
    return true
  }

  fun openSystemScreen(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
      data = Uri.parse("package:${context.packageName}")
    }
    runCatching { context.startActivity(intent) }
  }
}

@Composable
fun ExactAlarmDialog(onDismiss: () -> Unit) {
  val context = LocalContext.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.exact_alarm_ask_title)) },
    text = { Text(stringResource(R.string.exact_alarm_ask_body)) },
    confirmButton = {
      TextButton(onClick = {
        onDismiss()
        ExactAlarmPrompt.openSystemScreen(context)
      }) { Text(stringResource(R.string.exact_alarm_ask_allow)) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.exact_alarm_ask_later)) }
    }
  )
}
