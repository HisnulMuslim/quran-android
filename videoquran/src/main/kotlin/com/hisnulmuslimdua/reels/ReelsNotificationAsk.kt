package com.hisnulmuslimdua.reels

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/**
 * Reaching people who never turn on a reminder, so Ramadan / Eid / Friday pushes still arrive
 * (iOS VQNotificationAsk). Android 13+ only: older Android allows notifications by default.
 * Once the person has had a day with the Qur'an, Today shows one row that asks for
 * POST_NOTIFICATIONS. "Not now", or an answer either way, hides it for good.
 * iOS also gets quiet (provisional) notifications from launch; Android has no equivalent.
 */
internal object ReelsNotificationAsk {
  private const val PREFS = "reels_notification_ask"
  private const val KEY_DONE = "done"

  fun isGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

  fun shouldAsk(context: Context): Boolean =
    !isGranted(context) && !prefs(context).getBoolean(KEY_DONE, false) && ReelsQuranDays.totalDays(context) > 0

  fun markDone(context: Context, result: String) {
    prefs(context).edit().putBoolean(KEY_DONE, true).apply()
    ReelsAnalytics.logEvent(context, "notification_ask", mapOf("result" to result))
  }

  private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Today row: why notifications help, with Turn On and Not now. Hides itself once answered. */
@Composable
internal fun NotificationAskHomeRow(palette: ReelsUiPalette) {
  val context = LocalContext.current
  val revision by ReelsQuranDays.revision.collectAsState()
  var answered by remember { mutableStateOf(false) }
  val visible = remember(revision, answered) { !answered && ReelsNotificationAsk.shouldAsk(context) }
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    ReelsNotificationAsk.markDone(context, if (granted) "allowed" else "denied")
    answered = true
  }
  if (!visible) return

  val tint = if (palette.isDark) ReelsGold else palette.emeraldAccent
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.cardSurface,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
  ) {
    Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
      Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "Stay close to the Qur’an", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
          Text(
            text = "A gentle nudge for Ramadan, Friday Al-Kahf and new recitations",
            fontSize = 12.sp,
            color = palette.textSecondary
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
        Button(
          onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) },
          colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldAccent, contentColor = Color.White)
        ) { Text("Turn On", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        TextButton(onClick = {
          ReelsNotificationAsk.markDone(context, "not_now")
          answered = true
        }) { Text("Not now", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary) }
      }
    }
  }
}
