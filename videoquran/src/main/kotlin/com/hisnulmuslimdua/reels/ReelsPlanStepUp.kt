package com.hisnulmuslimdua.reels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.ceil

/**
 * Today, after the plan card: once the whole portion was read on 7 days at this pace and today's
 * is done, a gentle offer of the next step on the survey's ladder, starting tomorrow. "Not now"
 * waits 30 days. Staying is presented as just as good (Bukhari 6464).
 */
@Composable
internal fun PlanStepUpCard(snapshot: KhatmahDaySnapshot, next: KhatmahPace, palette: ReelsUiPalette) {
  val context = LocalContext.current
  val plan = snapshot.state
  val current = ReelsKhatmahStore.stepUpLabel(plan.pace, plan.scheduleStyle)
  val nextLabel = ReelsKhatmahStore.stepUpLabel(next, plan.scheduleStyle)
  fun finish(pagesPerDay: Int): String {
    val remaining = (ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES - snapshot.completedPagesTotal).coerceAtLeast(1)
    val days = ceil(remaining / pagesPerDay.coerceAtLeast(1).toDouble()).toInt()
    val today = ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance())
    return ReelsPlanSurvey.finishLabel(ReelsHijriCalendar.addDaysToDateKey(today, days))
  }
  val nowFinish = finish(plan.pace.pagesPerDay)
  val nextFinish = finish(next.pagesPerDay)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.cardSurface,
    border = BorderStroke(1.dp, ReelsGold.copy(alpha = 0.45f)),
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
  ) {
    Column(
      modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text("A BIT MORE?", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = ReelsGold)
      Text(
        "${plan.paceFullDays.size} days on $current, MashaAllah",
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary
      )
      Text(
        if (nowFinish == nextFinish) "Ready for $nextLabel? Starts tomorrow."
        else "Ready for $nextLabel? Khatmah by ~$nextFinish instead of ~$nowFinish. Starts tomorrow.",
        fontSize = 13.sp, color = palette.textSecondary
      )
      Text(
        "Staying at $current is good too. Consistency matters most.",
        fontSize = 12.sp, fontStyle = FontStyle.Italic, color = palette.textSecondary
      )
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
          onClick = {
            ReelsKhatmahStore.scheduleStepUp(context, next)
            ReelsUndoBus.show(
              text = "From tomorrow: $nextLabel",
              actionLabel = context.getString(R.string.reels_undo)
            ) { ReelsKhatmahStore.scheduleStepUp(context, null) }
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldAccent, contentColor = Color.White)
        ) { Text("Try $nextLabel", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        TextButton(onClick = { ReelsKhatmahStore.snoozeStepUp(context) }) {
          Text("Not now", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
        }
      }
    }
  }
}
