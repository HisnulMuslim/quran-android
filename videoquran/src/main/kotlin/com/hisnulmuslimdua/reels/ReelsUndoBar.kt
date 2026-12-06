package com.hisnulmuslimdua.reels

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App-wide "… · Undo" bar (iOS VQToast with an action). Reading-plan ticks, un-ticks and automatic
 * block completion all offer Undo, so a mistaken tap costs nothing.
 *
 * Raised from the reader it sits at the top, clear of the reader's controls; raised from a
 * full-screen sheet it sits at the bottom, clear of the sheet's top bar.
 */
object ReelsUndoBus {
  data class Message(
    val id: Long,
    val text: String,
    val actionLabel: String,
    val atTop: Boolean,
    val onAction: () -> Unit
  )

  private const val DURATION_MS = 5_000L
  private val state = MutableStateFlow<Message?>(null)
  val message: StateFlow<Message?> = state.asStateFlow()

  fun show(text: String, actionLabel: String, atTop: Boolean = false, onAction: () -> Unit) {
    state.value = Message(System.nanoTime(), text, actionLabel, atTop, onAction)
  }

  fun dismiss(id: Long) {
    if (state.value?.id == id) state.value = null
  }

  internal fun perform(message: Message) {
    dismiss(message.id)
    message.onAction()
  }

  internal val durationMs: Long get() = DURATION_MS
}

@Composable
fun ReelsUndoBarHost(modifier: Modifier = Modifier) {
  val message by ReelsUndoBus.message.collectAsState()
  LaunchedEffect(message?.id) {
    val current = message ?: return@LaunchedEffect
    delay(ReelsUndoBus.durationMs)
    ReelsUndoBus.dismiss(current.id)
  }
  val atTop = message?.atTop ?: false
  Box(modifier = modifier.fillMaxSize()) {
    AnimatedVisibility(
      visible = message != null,
      enter = fadeIn() + slideInVertically { if (atTop) -it else it },
      exit = fadeOut() + slideOutVertically { if (atTop) -it else it },
      modifier = Modifier
        .align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
        .then(if (atTop) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding())
        .padding(horizontal = 16.dp, vertical = if (atTop) 8.dp else 24.dp)
    ) {
      val shown = message ?: return@AnimatedVisibility
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(Color.Black.copy(alpha = 0.86f))
          .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = shown.text,
          color = Color.White,
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(vertical = 8.dp)
        )
        Text(
          text = shown.actionLabel,
          color = Color(0xFF6FD3B8),
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { ReelsUndoBus.perform(shown) }
            .padding(horizontal = 12.dp, vertical = 10.dp)
        )
      }
    }
  }
}
