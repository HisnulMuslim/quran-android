package com.hisnulmuslimdua.reels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val NightGold = Color(0xFFE8C987)
private val NightCard = Color(0xFF0B2A23)

/**
 * Between rounds of the three Quls: the Sunnah action and a countdown, so the silence never looks
 * like the end. "Continue" starts the next round straight away. iOS: VQNightPauseCard.
 */
@Composable
internal fun NightQulsPauseCard(round: Int, rounds: Int, endsAtMillis: Long, onContinue: () -> Unit) {
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(endsAtMillis) {
    while (now < endsAtMillis) {
      delay(250)
      now = System.currentTimeMillis()
    }
  }
  val seconds = ((endsAtMillis - now + 999) / 1000).toInt().coerceAtLeast(0)
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = NightCard,
      border = BorderStroke(1.dp, NightGold.copy(alpha = 0.35f)),
      modifier = Modifier
        .padding(horizontal = 28.dp)
        .widthIn(max = 420.dp)
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(Icons.Filled.Bedtime, contentDescription = null, tint = NightGold, modifier = Modifier.size(28.dp))
        Text(
          text = stringResource(R.string.reels_night_pause_title),
          color = Color.White,
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          lineHeight = 22.sp
        )
        Text(
          text = stringResource(R.string.reels_night_pause_countdown, round, rounds, seconds),
          color = Color.White.copy(alpha = 0.75f),
          fontSize = 14.sp,
          textAlign = TextAlign.Center
        )
        TextButton(onClick = onContinue) {
          Text(stringResource(R.string.reels_night_pause_continue), color = NightGold, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

/**
 * After the last recitation: a quiet card with the sleeping dua. Nothing plays and nothing moves on
 * its own; Done closes the reader. iOS: VQNightCompletionCard.
 */
@Composable
internal fun NightCompletionCard(onDone: () -> Unit) {
  BackHandler(onBack = onDone)
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.72f))
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = RoundedCornerShape(26.dp),
      color = NightCard,
      border = BorderStroke(1.dp, NightGold.copy(alpha = 0.35f)),
      modifier = Modifier
        .padding(horizontal = 24.dp)
        .widthIn(max = 440.dp)
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(Icons.Filled.Bedtime, contentDescription = null, tint = NightGold, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.reels_night_done_title),
          color = Color.White,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        Text(
          text = stringResource(R.string.reels_night_done_dua_arabic),
          color = Color.White,
          fontSize = 26.sp,
          textAlign = TextAlign.Center,
          lineHeight = 40.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.reels_night_done_dua_translit),
          color = NightGold,
          fontSize = 14.sp,
          fontStyle = FontStyle.Italic,
          textAlign = TextAlign.Center
        )
        Text(
          text = stringResource(R.string.reels_night_done_dua_meaning),
          color = Color.White.copy(alpha = 0.8f),
          fontSize = 14.sp,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 4.dp)
        )
        Text(
          text = stringResource(R.string.reels_night_done_dua_ref),
          color = Color.White.copy(alpha = 0.5f),
          fontSize = 11.sp,
          modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(22.dp))
        Button(
          onClick = onDone,
          colors = ButtonDefaults.buttonColors(containerColor = NightGold, contentColor = Color(0xFF07221C)),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
          Text(stringResource(R.string.reels_night_done_action), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      }
    }
  }
}
