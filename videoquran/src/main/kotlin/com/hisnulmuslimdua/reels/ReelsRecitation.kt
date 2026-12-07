package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/*
 * The recitation-routine engine (iOS VQRecitation): a routine is an ordered list of items, each one
 * or more ayah ranges recited an odd number of times, with an optional pause between rounds (blow
 * into the hands and wipe, or a plain breather). Video Mode follows the expanded playlist step by
 * step. Before Sleep is the first routine; presets and user routines build on it.
 */

/** One contiguous ayah range, played as a single Video Mode step. */
data class RecitationSegment(
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int
)

/** What happens between one round of an item and the next. */
sealed class RecitationPause(val seconds: Int, @StringRes val noteRes: Int?) {
  /** Straight on to the next round. */
  data object None : RecitationPause(0, null)

  /** Blow into the hands and wipe over the body (the Quls before sleep, ruqyah), with a countdown. */
  class Blow(seconds: Int = BLOW_SECONDS) : RecitationPause(seconds, R.string.reels_recitation_pause_blow)

  /** Blow lightly (nafth) into water, for ruqyah recited over water. */
  class BlowWater(seconds: Int) : RecitationPause(seconds, R.string.reels_recitation_pause_blow_water)

  /** A quiet breather with a countdown. */
  class Breather(seconds: Int) : RecitationPause(seconds, R.string.reels_recitation_pause_breather)

  val millis: Long get() = seconds * 1_000L

  companion object {
    const val BLOW_SECONDS = 8
  }
}

/** One entry of a routine: what to recite, how many times, and what happens between rounds. */
data class RecitationItem(
  /** Stable key ("kursi", "quls", or a generated one for user ranges). */
  val key: String,
  val title: String,
  /** Shown in place of the title while the item repeats ("The three Quls · Round 2 of 3"). */
  val roundTitle: String? = null,
  val reference: String? = null,
  /** Minutes for all rounds together. */
  val approxMinutes: Int,
  val segments: List<RecitationSegment>,
  /** Odd counts (1, 3, 5, 7, 9, …); anything else is played as [rounds]. */
  val repeats: Int = 1,
  /**
   * After each round but the last (the Quls before sleep), or after every round with [pauseAfterLast]
   * (ruqyah: blow after each recitation, the last one included).
   */
  val pause: RecitationPause = RecitationPause.None,
  val pauseAfterLast: Boolean = false
) {
  /** How many times it is recited: [repeats] rounded up to an odd count (1, 3, 5, 7, 9, …). */
  val rounds: Int get() = oddRepeats(repeats)

  companion object {
    const val MAX_REPEATS = 999
    val REPEAT_OPTIONS = listOf(1, 3, 5, 7)

    /** Clamps to 1…[MAX_REPEATS] and rounds an even count up to the next odd one. */
    fun oddRepeats(count: Int): Int {
      val clamped = count.coerceIn(1, MAX_REPEATS)
      return if (clamped % 2 == 0) clamped + 1 else clamped
    }
  }
}

/** A du'a shown when a routine ends. */
enum class RecitationDua(
  @StringRes val arabicRes: Int,
  @StringRes val transliterationRes: Int,
  @StringRes val meaningRes: Int,
  @StringRes val referenceRes: Int
) {
  /** Before Sleep. */
  SLEEP(
    R.string.reels_night_done_dua_arabic,
    R.string.reels_night_done_dua_translit,
    R.string.reels_night_done_dua_meaning,
    R.string.reels_night_done_dua_ref
  ),
  /** Ruqyah: the Prophet's ﷺ du'a for the sick. */
  HEALING(
    R.string.reels_ruqyah_dua_arabic,
    R.string.reels_ruqyah_dua_translit,
    R.string.reels_ruqyah_dua_meaning,
    R.string.reels_ruqyah_dua_ref
  )
}

/** How a routine closes once its last step ends. */
sealed class RecitationCompletion {
  /** "<Name> complete" with a du'a (Before Sleep, Ruqyah). */
  data class Dua(val dua: RecitationDua) : RecitationCompletion()
  /** "<Name> complete". */
  data object Plain : RecitationCompletion()
  /** "<Name> complete" with a closing line (a hadith and its source). */
  data class Line(val text: String) : RecitationCompletion()
}

/** A routine as Video Mode plays it. */
data class RecitationRoutine(
  val name: String,
  val icon: ImageVector,
  val items: List<RecitationItem>,
  val completion: RecitationCompletion
) {
  /** Each item's estimate already covers all its rounds. */
  val totalMinutes: Int get() = items.sumOf { it.approxMinutes }
}

/** One step of the expanded playlist. */
data class RecitationStep(
  val segment: RecitationSegment,
  /** Pause after this step (after a round of an item). */
  val pauseAfter: RecitationPause = RecitationPause.None,
  /** Index into the routine's items. */
  val itemIndex: Int,
  /** 0-based round. */
  val pass: Int = 0
)

object ReelsRecitationEngine {

  /**
   * About 6 seconds an ayah (at least 25 a range, for long ayat like Al-Kursi), plus the pauses, for
   * every round. iOS: VQRecitationEngine.estimateMinutes.
   */
  fun estimateMinutes(segments: List<RecitationSegment>, repeats: Int, pauseSeconds: Int): Int {
    val round = segments.sumOf { maxOf(25, (it.endAyah - it.startAyah + 1) * 6) }
    val seconds = RecitationItem.oddRepeats(repeats) * (round + pauseSeconds)
    return maxOf(1, (seconds + 59) / 60)
  }

  /**
   * Expands items into play steps in order, repeating each item's segments [RecitationItem.rounds]
   * times with its pause after every round but the last (or after every round with
   * [RecitationItem.pauseAfterLast]).
   */
  fun playlist(items: List<RecitationItem>): List<RecitationStep> =
    items.flatMapIndexed { itemIndex, item ->
      (0 until item.rounds).flatMap { pass ->
        item.segments.mapIndexed { index, segment ->
          val roundEnds = index == item.segments.lastIndex
          val pauses = roundEnds && (pass < item.rounds - 1 || item.pauseAfterLast)
          RecitationStep(
            segment = segment,
            pauseAfter = if (pauses) item.pause else RecitationPause.None,
            itemIndex = itemIndex,
            pass = pass
          )
        }
      }
    }

  /** The countdown line on the pause card after [index]: the next round, the next item, or the end. */
  fun countdown(context: Context, routine: RecitationRoutine, steps: List<RecitationStep>, index: Int, seconds: Int): String {
    val next = steps.getOrNull(index + 1)
      ?: return context.getString(R.string.reels_recitation_pause_finishing, seconds)
    val item = routine.items[next.itemIndex]
    return if (next.itemIndex == steps.getOrNull(index)?.itemIndex) {
      context.getString(R.string.reels_recitation_pause_countdown, next.pass + 1, item.rounds, seconds)
    } else {
      context.getString(R.string.reels_recitation_pause_next, item.title, seconds)
    }
  }

  /** "Before Sleep · 3 of 5 · Ayat al-Kursi" / "Before Sleep · 5 of 5 · The three Quls · Round 2 of 3". */
  fun title(context: Context, routine: RecitationRoutine, step: RecitationStep): String {
    val item = routine.items[step.itemIndex]
    val parts = mutableListOf(
      routine.name,
      context.getString(R.string.reels_recitation_position, step.itemIndex + 1, routine.items.size)
    )
    if (item.rounds > 1) {
      parts += item.roundTitle ?: item.title
      parts += context.getString(R.string.reels_recitation_round, step.pass + 1, item.rounds)
    } else {
      parts += item.title
    }
    return parts.joinToString(" · ")
  }
}

/** Routine settings the reader can open from the step chip (CUSTOM: [RecitationSession.customId]). */
enum class RecitationSettings { BEFORE_SLEEP, PROTECTION, RUQYAH, CUSTOM }

/** The playlist Video Mode follows; ends when the user plays something else. */
class RecitationSession(
  val routine: RecitationRoutine,
  /** Opens the routine's settings from the step chip, if it has any. */
  val settings: RecitationSettings? = null,
  /** Which of My routines this is, with [RecitationSettings.CUSTOM]. */
  val customId: String? = null,
  /** Called once when the last step ends (Before Sleep marks the night done). */
  val onComplete: () -> Unit = {}
) {
  val steps: List<RecitationStep> = ReelsRecitationEngine.playlist(routine.items)

  fun title(context: Context, index: Int): String? =
    steps.getOrNull(index)?.let { ReelsRecitationEngine.title(context, routine, it) }

  fun item(index: Int): RecitationItem? = steps.getOrNull(index)?.let { routine.items[it.itemIndex] }
}

// region Video Mode cards

private val RecitationGold = Color(0xFFE8C987)
private val RecitationCard = Color(0xFF0B2A23)

/**
 * Between rounds of an item: the note (e.g. blow and wipe) and a countdown, so the silence never
 * looks like the end. "Continue" starts the next round straight away. iOS: VQRecitationPauseCard.
 */
@Composable
internal fun RecitationPauseCard(
  icon: ImageVector,
  @StringRes noteRes: Int,
  /** "Round 2 of 3 starts in 5" / "Next: Ayat al-Kursi in 5" / "Finishing in 5". */
  countdown: (Int) -> String,
  endsAtMillis: Long,
  onContinue: () -> Unit
) {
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
      color = RecitationCard,
      border = BorderStroke(1.dp, RecitationGold.copy(alpha = 0.35f)),
      modifier = Modifier
        .padding(horizontal = 28.dp)
        .widthIn(max = 420.dp)
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(icon, contentDescription = null, tint = RecitationGold, modifier = Modifier.size(28.dp))
        Text(
          text = stringResource(noteRes),
          color = Color.White,
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          lineHeight = 22.sp
        )
        Text(
          text = countdown(seconds),
          color = Color.White.copy(alpha = 0.75f),
          fontSize = 14.sp,
          textAlign = TextAlign.Center
        )
        TextButton(onClick = onContinue) {
          Text(stringResource(R.string.reels_recitation_pause_continue), color = RecitationGold, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

/**
 * After the last step: a quiet card (with the sleeping du'a for Before Sleep). Nothing plays and
 * nothing moves on its own; Done closes the reader. iOS: VQRecitationCompletionCard.
 */
@Composable
internal fun RecitationCompletionCard(routine: RecitationRoutine, onDone: () -> Unit) {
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
      color = RecitationCard,
      border = BorderStroke(1.dp, RecitationGold.copy(alpha = 0.35f)),
      modifier = Modifier
        .padding(horizontal = 24.dp)
        .widthIn(max = 440.dp)
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(routine.icon, contentDescription = null, tint = RecitationGold, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.reels_recitation_done_title, routine.name),
          color = Color.White,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center
        )
        val completion = routine.completion
        if (completion is RecitationCompletion.Line) {
          Text(
            text = completion.text,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
            modifier = Modifier.padding(top = 12.dp)
          )
        }
        if (completion is RecitationCompletion.Dua) {
          val dua = completion.dua
          Spacer(Modifier.height(18.dp))
          Text(
            text = stringResource(dua.arabicRes),
            color = Color.White,
            fontSize = 26.sp,
            textAlign = TextAlign.Center,
            lineHeight = 40.sp
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = stringResource(dua.transliterationRes),
            color = RecitationGold,
            fontSize = 14.sp,
            fontStyle = FontStyle.Italic,
            textAlign = TextAlign.Center
          )
          Text(
            text = stringResource(dua.meaningRes),
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
          )
          Text(
            text = stringResource(dua.referenceRes),
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp)
          )
        }
        Spacer(Modifier.height(22.dp))
        Button(
          onClick = onDone,
          colors = ButtonDefaults.buttonColors(containerColor = RecitationGold, contentColor = Color(0xFF07221C)),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
          Text(stringResource(R.string.reels_recitation_done_action), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      }
    }
  }
}

// endregion

/** The Before Sleep icon, shared by its routine and its cards. */
internal val BeforeSleepIcon: ImageVector get() = Icons.Filled.Bedtime

/** Odd (+2) repeat stepper with quick presets (`×1`, `×3`, `×5`, `×7`) and no cap at 7. */
@Composable
internal fun RecitationRepeatControl(
  repeats: Int,
  palette: ReelsUiPalette,
  onChange: (Int) -> Unit
) {
  val current = RecitationItem.oddRepeats(repeats)
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = stringResource(R.string.reels_ruqyah_times),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textSecondary,
        modifier = Modifier.weight(1f)
      )
      IconButton(
        enabled = current > 1,
        onClick = { onChange(RecitationItem.oddRepeats(current - 2)) }
      ) {
        Icon(
          Icons.Filled.Remove,
          contentDescription = null,
          tint = if (current > 1) palette.iconNeutral else palette.iconNeutral.copy(alpha = 0.35f)
        )
      }
      Text(
        text = "×$current",
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary,
        modifier = Modifier.widthIn(min = 42.dp),
        textAlign = TextAlign.Center
      )
      IconButton(
        enabled = current < RecitationItem.MAX_REPEATS,
        onClick = { onChange(RecitationItem.oddRepeats(current + 2)) }
      ) {
        Icon(
          Icons.Filled.Add,
          contentDescription = null,
          tint = if (current < RecitationItem.MAX_REPEATS) palette.iconNeutral else palette.iconNeutral.copy(alpha = 0.35f)
        )
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      RecitationItem.REPEAT_OPTIONS.forEach { times ->
        val selected = current == times
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (selected) palette.accentFill else palette.badgeBg,
          border = BorderStroke(1.dp, if (selected) palette.activeBorder else palette.cardStroke),
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onChange(times) }
        ) {
          Text(
            text = "×$times",
            color = if (selected) palette.onAccentFill else palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
          )
        }
      }
    }
  }
}
