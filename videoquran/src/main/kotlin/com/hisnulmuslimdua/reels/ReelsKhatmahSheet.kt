package com.hisnulmuslimdua.reels

import android.Manifest
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Calendar
import kotlin.math.ceil
import kotlinx.coroutines.launch

internal fun khatmahSlotLabel(context: Context, slot: PrayerSlot?): String = when (slot) {
  PrayerSlot.FAJR -> context.getString(R.string.reels_khatmah_slot_fajr)
  PrayerSlot.DHUHR -> context.getString(R.string.reels_khatmah_slot_dhuhr)
  PrayerSlot.ASR -> context.getString(R.string.reels_khatmah_slot_asr)
  PrayerSlot.MAGHRIB -> context.getString(R.string.reels_khatmah_slot_maghrib)
  PrayerSlot.ISHA -> context.getString(R.string.reels_khatmah_slot_isha)
  null -> context.getString(R.string.reels_khatmah_daily_block)
}

/** "Fajr", "Fajr & Maghrib". */
internal fun khatmahSalahNames(context: Context, salahs: List<PrayerSlot>): String =
  salahs.joinToString(" & ") { khatmahSlotLabel(context, it) }

/** "Fajr", "Daily Block": the block's short name in toasts, confirmations and the reader. */
internal fun khatmahBlockName(context: Context, block: KhatmahBlock): String =
  khatmahSlotLabel(context, block.prayerSlot)

/**
 * Reader only: ticks [block] (and any earlier pending blocks) and shows "… · Undo" at the top,
 * because there the app counts without asking. Returns whether the Khatmah just completed.
 */
internal fun khatmahMarkDoneWithUndo(context: Context, block: KhatmahBlock, atTop: Boolean = true): Boolean {
  val appContext = context.applicationContext
  val before = ReelsKhatmahStore.getState(appContext)
  val (next, completedAll) = ReelsKhatmahStore.markBlockDone(appContext, block)
  if (next != before) {
    val text = if (block.finishesKhatmah) {
      context.getString(R.string.reels_khatmah_completed_toast)
    } else {
      context.getString(R.string.reels_khatmah_marked_read_fmt, khatmahBlockName(context, block))
    }
    ReelsUndoBus.show(text, context.getString(R.string.reels_undo), atTop) {
      ReelsKhatmahStore.restoreState(appContext, before)
    }
  }
  return completedAll
}

/** "Fajr", "Fajr and Maghrib", "Fajr, Dhuhr and Asr". */
internal fun khatmahBlockNamesList(context: Context, blocks: List<KhatmahBlock>): String {
  val list = blocks.map { khatmahBlockName(context, it) }
  return if (list.size <= 1) {
    list.firstOrNull().orEmpty()
  } else {
    context.getString(R.string.reels_khatmah_names_and, list.dropLast(1).joinToString(", "), list.last())
  }
}

/**
 * Reader only: a forward swipe that finished a block (pages inside a block count silently). The app
 * counted it, so it gets a gentle encouragement + Undo bar.
 */
internal fun khatmahSwipeCompletionMessage(
  context: Context,
  before: KhatmahPlanState,
  after: KhatmahPlanState,
  completedAll: Boolean,
  todayDateKey: String = ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance())
): String? {
  if (after == before) return null
  if (completedAll) return context.getString(R.string.reels_khatmah_completed_toast)
  val normalizedBefore = ReelsKhatmahPlanEngine.normalizeForDate(before, todayDateKey)
  val finishedSlot = (after.completedBlockTimestamps.keys - normalizedBefore.completedBlockTimestamps.keys).maxOrNull()
    ?: return null
  val slotForIndex: (Int) -> PrayerSlot? = { idx ->
    if (after.scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH) after.salahForBlock(idx) else null
  }
  val finishedName = khatmahSlotLabel(context, slotForIndex(finishedSlot))
  val (effectiveDailyPages, _) = ReelsKhatmahPlanEngine.resolveDailyQuota(
    dayStartPage = after.dayStartPage,
    pace = after.pace,
    referenceDateKey = after.activeDateKey.ifBlank { todayDateKey },
    targetEndDateKey = after.targetEndDateKey
  )
  val ranges = ReelsKhatmahPlanEngine.computeDayPageRanges(
    dayStartPage = after.dayStartPage,
    pace = after.pace,
    scheduleStyle = after.scheduleStyle,
    effectiveDailyPagesOverride = if (after.pace == KhatmahPace.TARGET_DATE) effectiveDailyPages else null
  )
  return when {
    after.dayCompletedAll -> context.getString(R.string.reels_khatmah_swipe_done_today_fmt, finishedName)
    finishedSlot + 1 < ranges.size -> {
      val (nextStart, nextEnd) = ranges[finishedSlot + 1]
      val nextName = khatmahSlotLabel(context, slotForIndex(finishedSlot + 1))
      val rangeLabel = khatmahPageRangeLabel(context, nextStart, nextEnd)
      context.getString(R.string.reels_khatmah_swipe_done_next_fmt, finishedName, nextName, rangeLabel)
    }
    else -> context.getString(R.string.reels_khatmah_marked_read_fmt, finishedName)
  }
}

internal fun khatmahOfferSwipeUndo(
  context: Context,
  before: KhatmahPlanState,
  after: KhatmahPlanState,
  completedAll: Boolean
) {
  val text = khatmahSwipeCompletionMessage(context, before, after, completedAll) ?: return
  val appContext = context.applicationContext
  ReelsUndoBus.show(text, context.getString(R.string.reels_undo), atTop = true) {
    ReelsKhatmahStore.restoreState(appContext, before)
  }
}

/**
 * A tick or un-tick on the plan screen. Both always ask first and apply only on confirmation, so
 * there is nothing to undo (the reader is where Undo lives: there the app counts without asking).
 */
internal class KhatmahToggleRequest private constructor(
  val block: KhatmahBlock,
  private val kind: Kind,
  private val others: List<KhatmahBlock>
) {
  private enum class Kind { MARK, MARK_WITH_EARLIER, FINISH_KHATMAH, REOPEN, REOPEN_WITH_LATER }

  fun title(context: Context): String = when (kind) {
    Kind.MARK -> context.getString(R.string.reels_khatmah_confirm_mark_single_title, khatmahBlockName(context, block))
    Kind.MARK_WITH_EARLIER -> context.getString(R.string.reels_khatmah_confirm_mark_earlier_title, names(context, others))
    Kind.FINISH_KHATMAH -> context.getString(R.string.reels_khatmah_confirm_finish_title)
    Kind.REOPEN -> context.getString(R.string.reels_khatmah_confirm_reopen_single_title, khatmahBlockName(context, block))
    Kind.REOPEN_WITH_LATER -> context.getString(R.string.reels_khatmah_confirm_reopen_title, names(context, others))
  }

  fun message(context: Context): String = when (kind) {
    Kind.MARK -> listOf(khatmahPageRangeLabel(context, block.startPage, block.endPage), block.surahSpanLabel)
      .filter { it.isNotBlank() }
      .joinToString(" · ")
    Kind.MARK_WITH_EARLIER -> context.getString(R.string.reels_khatmah_confirm_mark_earlier_body, khatmahBlockName(context, block))
    Kind.FINISH_KHATMAH -> context.getString(
      R.string.reels_khatmah_confirm_finish_body,
      khatmahPageRangeLabel(context, block.startPage, block.endPage)
    )
    Kind.REOPEN -> context.getString(R.string.reels_khatmah_confirm_reopen_single_body, block.startPage)
    Kind.REOPEN_WITH_LATER -> context.getString(R.string.reels_khatmah_confirm_reopen_body, block.startPage)
  }

  fun confirmLabel(context: Context): String = context.getString(
    when (kind) {
      Kind.MARK -> R.string.reels_khatmah_mark_read_action
      Kind.MARK_WITH_EARLIER -> R.string.reels_khatmah_confirm_mark_all
      Kind.FINISH_KHATMAH -> R.string.reels_khatmah_confirm_finish_action
      Kind.REOPEN, Kind.REOPEN_WITH_LATER -> R.string.reels_khatmah_confirm_reopen_action
    }
  )

  fun confirm(context: Context) {
    val appContext = context.applicationContext
    when (kind) {
      Kind.REOPEN, Kind.REOPEN_WITH_LATER -> ReelsKhatmahStore.markBlockNotDone(appContext, block)
      Kind.MARK, Kind.MARK_WITH_EARLIER, Kind.FINISH_KHATMAH -> ReelsKhatmahStore.markBlockDone(appContext, block)
    }
  }

  companion object {
    fun resolve(block: KhatmahBlock, todayBlocks: List<KhatmahBlock>): KhatmahToggleRequest {
      if (block.isCompleted) {
        val later = todayBlocks.filter { it.slotIndex > block.slotIndex && it.isCompleted }
        return KhatmahToggleRequest(block, if (later.isEmpty()) Kind.REOPEN else Kind.REOPEN_WITH_LATER, later)
      }
      if (block.finishesKhatmah) return KhatmahToggleRequest(block, Kind.FINISH_KHATMAH, emptyList())
      val earlier = todayBlocks.filter { it.slotIndex < block.slotIndex && !it.isCompleted }
      return KhatmahToggleRequest(block, if (earlier.isEmpty()) Kind.MARK else Kind.MARK_WITH_EARLIER, earlier)
    }

    private fun names(context: Context, blocks: List<KhatmahBlock>): String =
      khatmahBlockNamesList(context, blocks)
  }
}

/**
 * "I already read …" in the earlier-blocks sheet: ticks every unread block before the target in one
 * step, so it offers Undo like the reader does ("Dhuhr and Asr marked as read · Undo").
 */
internal fun khatmahMarkEarlierDoneWithUndo(context: Context, prompt: KhatmahEarlierBlocksPrompt) {
  val appContext = context.applicationContext
  val before = ReelsKhatmahStore.getState(appContext)
  val (next, _) = ReelsKhatmahStore.markBlockDone(appContext, prompt.lastUnreadBlock)
  if (next == before) return
  val text = context.getString(R.string.reels_khatmah_marked_read_fmt, khatmahBlockNamesList(context, prompt.earlierBlocks))
  ReelsUndoBus.show(text, context.getString(R.string.reels_undo), atTop = true) {
    ReelsKhatmahStore.restoreState(appContext, before)
  }
}

internal data class KhatmahEarlierBlocksPrompt(
  val targetBlock: KhatmahBlock,
  val earlierBlocks: List<KhatmahBlock>
) {
  val firstUnreadBlock: KhatmahBlock get() = earlierBlocks.first()
  val lastUnreadBlock: KhatmahBlock get() = earlierBlocks.last()
  val unreadStartPage: Int get() = firstUnreadBlock.resumePage
  val unreadEndPage: Int get() = lastUnreadBlock.endPage
  val isSingleUnreadPage: Boolean get() = unreadStartPage == unreadEndPage

  companion object {
    fun resolve(targetBlock: KhatmahBlock, todayBlocks: List<KhatmahBlock>): KhatmahEarlierBlocksPrompt? {
      if (targetBlock.isCompleted) return null
      val earlier = todayBlocks.filter { it.slotIndex < targetBlock.slotIndex && !it.isCompleted }
      if (earlier.isEmpty()) return null
      return KhatmahEarlierBlocksPrompt(targetBlock, earlier)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KhatmahEarlierBlocksSheet(
  prompt: KhatmahEarlierBlocksPrompt,
  palette: ReelsUiPalette,
  onStartFromFirstUnread: (KhatmahBlock) -> Unit,
  onMarkEarlierAndReadTarget: (KhatmahEarlierBlocksPrompt) -> Unit,
  onJustOpenTarget: (KhatmahBlock) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val unreadRangeLabel = khatmahPageRangeLabel(context, prompt.unreadStartPage, prompt.unreadEndPage)
  val title = if (prompt.isSingleUnreadPage) {
    stringResource(R.string.reels_khatmah_earlier_first_title_single, unreadRangeLabel)
  } else {
    stringResource(R.string.reels_khatmah_earlier_first_title, unreadRangeLabel)
  }
  val subtitle = stringResource(R.string.reels_khatmah_earlier_first_subtitle, prompt.unreadStartPage)
  val firstBlockName = khatmahBlockName(context, prompt.firstUnreadBlock)
  val targetBlockName = khatmahBlockName(context, prompt.targetBlock)
  val startBody = if (prompt.earlierBlocks.size == 1 && prompt.targetBlock.slotIndex == prompt.lastUnreadBlock.slotIndex + 1) {
    stringResource(R.string.reels_khatmah_earlier_start_body_single, firstBlockName, targetBlockName)
  } else {
    stringResource(R.string.reels_khatmah_earlier_start_body_multi, firstBlockName)
  }
  val earlierNames = khatmahBlockNamesList(context, prompt.earlierBlocks)
  val targetRangeLabel = khatmahPageRangeLabel(context, prompt.targetBlock.startPage, prompt.targetBlock.endPage)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = palette.cardSurface,
    contentColor = palette.textPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = title,
          color = palette.textPrimary,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = subtitle,
          color = palette.textSecondary,
          fontSize = 13.sp,
          lineHeight = 18.sp
        )
      }

      Spacer(modifier = Modifier.height(2.dp))

      // Option 1: Start from first unread page (primary)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.accentFill,
        border = if (palette.isDark) BorderStroke(0.8.dp, palette.activeBorder) else null,
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .clickable { onStartFromFirstUnread(prompt.firstUnreadBlock) }
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Text(
            text = stringResource(R.string.reels_khatmah_earlier_start_title, prompt.unreadStartPage),
            color = palette.onAccentFill,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = startBody,
            color = palette.onAccentFill.copy(alpha = 0.85f),
            fontSize = 12.sp,
            lineHeight = 16.sp
          )
        }
      }

      // Option 2: Already read earlier pages (secondary)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.surfaceElevated,
        border = BorderStroke(0.8.dp, palette.cardStroke),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .clickable { onMarkEarlierAndReadTarget(prompt) }
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Text(
            text = stringResource(R.string.reels_khatmah_earlier_already_read_title, unreadRangeLabel),
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = stringResource(
              R.string.reels_khatmah_earlier_already_read_body,
              earlierNames,
              targetBlockName,
              targetRangeLabel
            ),
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp
          )
        }
      }

      // Option 3: Just open target page without counting (quiet text action)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .clickable { onJustOpenTarget(prompt.targetBlock) }
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Text(
            text = stringResource(R.string.reels_khatmah_earlier_just_open_title, prompt.targetBlock.startPage),
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
          )
          Text(
            text = stringResource(R.string.reels_khatmah_earlier_just_open_body),
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp
          )
        }
      }
    }
  }
}

internal fun khatmahPageRangeLabel(context: Context, startPage: Int, endPage: Int): String =
  if (startPage == endPage) {
    context.getString(R.string.reels_khatmah_page_single, startPage)
  } else {
    context.getString(R.string.reels_khatmah_pages_range, startPage, endPage)
  }

@Composable
fun KhatmahHomeCard(
  snapshot: KhatmahDaySnapshot,
  palette: ReelsUiPalette,
  onOpenPlanSheet: () -> Unit,
  onReadBlock: (KhatmahBlock) -> Unit,
  onListenBlock: (KhatmahBlock) -> Unit
) {
  val context = LocalContext.current
  val nextBlock = snapshot.nextPendingBlock ?: snapshot.blocks.lastOrNull()
  val readinessColor = if (palette.isDark) Color(0xFF4FB38E) else palette.emeraldAccent
  var earlierBlocksPrompt by remember { mutableStateOf<KhatmahEarlierBlocksPrompt?>(null) }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.background)
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = if (palette.isDark) palette.cardSurface else palette.continueBg,
      border = BorderStroke(
        0.8.dp,
        if (palette.isDark) palette.cardStroke else palette.continueStroke
      ),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onOpenPlanSheet)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Header row: Plan + Juz/Pages + Manage
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = stringResource(R.string.reels_khatmah_card_label).uppercase(),
              color = palette.textSecondary,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.8.sp
            )
            Text(
              text = "•",
              color = palette.textSecondary.copy(alpha = 0.55f),
              fontSize = 10.5.sp
            )
            Text(
              text = stringResource(
                R.string.reels_khatmah_card_juz_page,
                snapshot.currentJuz,
                snapshot.state.currentPage,
                snapshot.totalPages
              ),
              color = palette.textPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Text(
              text = stringResource(R.string.reels_khatmah_manage),
              color = palette.textSecondary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium
            )
            Icon(
              imageVector = Icons.Filled.ChevronRight,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(15.dp)
            )
          }
        }

        // This week and the month's days with the Qur'an (a count that never resets).
        val daysRevision by ReelsQuranDays.revision.collectAsState()
        val daysThisMonth = remember(daysRevision, snapshot) { ReelsQuranDays.daysThisMonth(context) }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          ReelsWeekDots(palette = palette, compact = true)
          Text(
            text = if (daysThisMonth == 1) "1 day with the Qur’an\nthis month" else "$daysThisMonth days with the Qur’an\nthis month",
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            lineHeight = 13.sp
          )
        }

        // Option B main context line: "After Dhuhr · 12:18 PM · Pages 5–8 (Al-Baqarah)"
        val mainLine = when {
          snapshot.isAllTodayDone -> {
            val fajrMin = snapshot.tomorrowFajrReminderMinutes
            if (fajrMin != null) {
              val nextSalah = if (snapshot.state.scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH) {
                snapshot.state.readingSalahs.firstOrNull() ?: PrayerSlot.FAJR
              } else {
                snapshot.state.dailyAnchor
              }
              val time = ReelsPrayerTimeCalculator.formatMinutes12h(fajrMin)
              "${stringResource(R.string.reels_khatmah_today_complete)} · ${
                if (nextSalah != null) {
                  stringResource(R.string.reels_khatmah_next_after_fajr, khatmahSlotLabel(LocalContext.current, nextSalah), time)
                } else {
                  stringResource(R.string.reels_khatmah_next_daily_block, time)
                }
              }"
            } else {
              stringResource(R.string.reels_khatmah_today_complete)
            }
          }
          nextBlock != null -> {
            val slotPart = if (nextBlock.prayerSlot != null) {
              if (snapshot.state.prayerTimesEnabled) {
                stringResource(
                  R.string.reels_khatmah_after_salah,
                  khatmahSlotLabel(context, nextBlock.prayerSlot)
                )
              } else {
                khatmahSlotLabel(context, nextBlock.prayerSlot)
              }
            } else {
              stringResource(R.string.reels_khatmah_daily_block)
            }
            val timePart = when {
              !snapshot.state.prayerTimesEnabled -> null
              snapshot.isNextBlockReadyNow -> stringResource(R.string.reels_khatmah_ready_now)
              nextBlock.reminderMinutes != null ->
                ReelsPrayerTimeCalculator.formatMinutes12h(nextBlock.reminderMinutes)
              else -> null
            }
            val rangePart = khatmahPageRangeLabel(context, nextBlock.resumePage, nextBlock.endPage)
            val surahPart = if (nextBlock.surahSpanLabel.isNotBlank()) {
              " (${nextBlock.surahSpanLabel})"
            } else {
              ""
            }
            listOfNotNull(slotPart, timePart, "$rangePart$surahPart").joinToString(" · ")
          }
          else -> stringResource(R.string.reels_khatmah_today_complete)
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
          if (!snapshot.isAllTodayDone && snapshot.isNextBlockReadyNow) {
            Box(
              modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(readinessColor)
            )
          }
          Text(
            text = mainLine,
            color = palette.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
        }

        // 5-Salah micro-pills OR custom progress bar for 1 Daily Block
        if (snapshot.state.scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH && snapshot.blocks.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            snapshot.blocks.forEach { block ->
              val isDone = block.isCompleted
              val isCurrent = !isDone && block.slotIndex == nextBlock?.slotIndex
              Surface(
                shape = RoundedCornerShape(9.dp),
                color = when {
                  isDone -> palette.accentFill
                  isCurrent -> palette.surfaceElevated
                  else -> if (palette.isDark) palette.background else palette.cardSurface
                },
                border = BorderStroke(
                  0.8.dp,
                  when {
                    isDone -> palette.activeBorder
                    isCurrent -> palette.activeBorder.copy(alpha = 0.7f)
                    else -> palette.cardStroke
                  }
                ),
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(9.dp))
                  .clickable {
                    val prompt = KhatmahEarlierBlocksPrompt.resolve(block, snapshot.blocks)
                    if (prompt != null) {
                      earlierBlocksPrompt = prompt
                    } else {
                      onReadBlock(block)
                    }
                  }
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                  horizontalArrangement = Arrangement.Center,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = khatmahSlotLabel(context, block.prayerSlot),
                    color = when {
                      isDone -> palette.onAccentFill
                      isCurrent -> palette.textPrimary
                      else -> palette.textSecondary
                    },
                    fontSize = 10.5.sp,
                    fontWeight = if (isDone || isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                  )
                  if (isDone) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                      imageVector = Icons.Filled.Check,
                      contentDescription = null,
                      tint = palette.onAccentFill,
                      modifier = Modifier.size(10.dp)
                    )
                  }
                }
              }
            }
          }
        } else {
          val fraction = snapshot.progressFraction.coerceIn(0f, 1f)
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(5.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(if (palette.isDark) palette.surfaceElevated else palette.cardSurface)
          ) {
            if (fraction > 0f) {
              Box(
                modifier = Modifier
                  .fillMaxWidth(fraction)
                  .fillMaxHeight()
                  .clip(RoundedCornerShape(999.dp))
                  .background(palette.sliderTrackActive)
              )
            }
          }
        }

        // Action row: Read + Listen
        if (nextBlock != null && !snapshot.isAllTodayDone) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = palette.accentFill,
              border = if (palette.isDark) BorderStroke(0.8.dp, palette.activeBorder) else null,
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onReadBlock(nextBlock) }
            ) {
              Row(
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.MenuBook,
                  contentDescription = null,
                  tint = palette.onAccentFill,
                  modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (nextBlock.startPage == nextBlock.endPage) {
                    stringResource(R.string.reels_khatmah_read_single_page, nextBlock.startPage)
                  } else {
                    stringResource(R.string.reels_khatmah_read_pages, nextBlock.startPage, nextBlock.endPage)
                  },
                  color = palette.onAccentFill,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(10.dp),
              color = palette.surfaceElevated,
              border = BorderStroke(0.8.dp, palette.cardStroke),
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onListenBlock(nextBlock) }
            ) {
              Row(
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(
                  imageVector = Icons.Filled.Headphones,
                  contentDescription = null,
                  tint = palette.iconNeutral,
                  modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.reels_khatmah_listen_action),
                  color = palette.textPrimary,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1
                )
              }
            }
          }
        }

        KhatmahMotivationLines(snapshot = snapshot, palette = palette)
      }
    }
  }

  val prompt = earlierBlocksPrompt
  if (prompt != null) {
    KhatmahEarlierBlocksSheet(
      prompt = prompt,
      palette = palette,
      onStartFromFirstUnread = { first ->
        earlierBlocksPrompt = null
        onReadBlock(first)
      },
      onMarkEarlierAndReadTarget = { p ->
        khatmahMarkEarlierDoneWithUndo(context, p)
        earlierBlocksPrompt = null
        onReadBlock(p.targetBlock)
      },
      onJustOpenTarget = { target ->
        earlierBlocksPrompt = null
        onReadBlock(target)
      },
      onDismiss = { earlierBlocksPrompt = null }
    )
  }
}

/** The next landmark and one line of plan math (Tirmidhi / Bukhari references included). */
@Composable
private fun KhatmahMotivationLines(snapshot: KhatmahDaySnapshot, palette: ReelsUiPalette) {
  val context = LocalContext.current
  if (snapshot.state.isPaused || snapshot.state.justCompletedKhatmah) return
  val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
  val milestone = remember(snapshot) { ReelsMilestones.line(snapshot) }
  val line = remember(snapshot, hour) { ReelsMotivation.line(snapshot, ReelsHasanat.isShown(context)) }
  val intention = remember(snapshot.state.planId) { ReelsPlanIntention.get(context, snapshot.state.planId) }
  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    if (intention != null) {
      Text(
        text = "“$intention” · your intention",
        color = palette.textSecondary,
        fontSize = 11.5.sp,
        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
    if (milestone != null) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(
          imageVector = Icons.Filled.Flag,
          contentDescription = null,
          tint = reelsGoldText(palette),
          modifier = Modifier.size(13.dp)
        )
        Text(text = milestone, color = reelsGoldText(palette), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
      }
    }
    if (line != null) {
      Text(text = line, color = palette.textSecondary, fontSize = 11.5.sp, lineHeight = 15.sp)
    }
    ReelsCommunityLine(palette = palette)
  }
}

@Composable
fun KhatmahJournalEntryCard(
  state: KhatmahPlanState,
  blocksCompletedToday: Int,
  totalBlocksToday: Int,
  palette: ReelsUiPalette,
  onClick: () -> Unit
) {
  val currentJuz = remember(state.currentPage) {
    ReelsQuranRepository.quranInfo.getJuzForDisplayFromPage(
      state.currentPage.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
    )
  }
  val subtitle = when {
    state.isActive -> stringResource(
      R.string.reels_khatmah_journal_entry_active,
      currentJuz,
      state.currentPage,
      blocksCompletedToday,
      totalBlocksToday.coerceAtLeast(1)
    )
    state.isPaused && state.planId.isNotBlank() -> stringResource(
      R.string.reels_khatmah_journal_entry_paused,
      currentJuz,
      state.currentPage
    )
    else -> stringResource(R.string.reels_khatmah_journal_entry_inactive)
  }
  val titleText = if ((state.isActive || state.isPaused) && state.planName.isNotBlank()) {
    state.planName
  } else {
    stringResource(R.string.reels_khatmah_journal_entry_title)
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(if (state.isActive) palette.accentFill else palette.badgeBg),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Filled.CalendarMonth,
          contentDescription = null,
          tint = if (state.isActive) palette.onAccentFill else palette.iconNeutral,
          modifier = Modifier.size(18.dp)
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = titleText,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary
        )
        Text(
          text = subtitle,
          fontSize = 11.5.sp,
          color = palette.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Icon(
        imageVector = Icons.Filled.ChevronRight,
        contentDescription = null,
        tint = palette.textSecondary,
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

private enum class KhatmahPageScreen { MAIN, CREATE_PLAN }

/** "Once a day": the survey's Read After choice goes into the existing anchor / reminder time. */
private fun applySurveyReadAfter(context: Context, result: PlanSurveyResult) {
  if (result.style != KhatmahScheduleStyle.SINGLE_DAILY) return
  val time = result.customTimeMinutes
  if (result.anchor != null) {
    ReelsKhatmahStore.updateDailyAnchor(context, result.anchor)
  } else if (time != null) {
    ReelsKhatmahStore.updateDailyAnchor(context, null)
    ReelsKhatmahStore.updateDailyReminderTime(context, time / 60, time % 60)
  }
}

private enum class KhatmahMainTab { TODAY, PLANS }

@Composable
fun ReelsKhatmahSheet(
  surahs: List<ReelsSurahInfo>,
  onOpenBlock: (KhatmahBlock, Boolean) -> Unit,
  onSystemBarStylesRequested: ((Boolean, Boolean) -> Unit)? = null,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val planState by ReelsKhatmahStore.observe(context).collectAsState()
  val savedPlans by ReelsKhatmahStore.observePlans(context).collectAsState()
  var revision by remember { mutableIntStateOf(0) }

  val surahsByNumber = remember(surahs) { surahs.associateBy { it.number } }
  val surahNameForPage: (Int) -> String = remember(surahsByNumber) {
    { page ->
      val suraNum = ReelsQuranRepository.quranInfo.getSuraOnPage(
        page.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
      )
      surahsByNumber[suraNum]?.name ?: "Surah $suraNum"
    }
  }

  val snapshot = remember(planState, revision) {
    ReelsKhatmahStore.buildSnapshot(context, surahNameForPage)
  }

  val hasAnyPlan = savedPlans.isNotEmpty() || planState.isActive || planState.isPaused
  var currentScreen by remember { mutableStateOf(KhatmahPageScreen.MAIN) }
  var selectedTab by remember { mutableStateOf(KhatmahMainTab.TODAY) }
  val effectiveScreen = if (!hasAnyPlan) KhatmahPageScreen.CREATE_PLAN else currentScreen

  var draftPace by remember(planState.planId, effectiveScreen) {
    mutableStateOf(if (effectiveScreen == KhatmahPageScreen.CREATE_PLAN) KhatmahPace.MONTHLY_30 else planState.pace)
  }
  var draftStyle by remember(planState.planId, effectiveScreen) {
    mutableStateOf(if (effectiveScreen == KhatmahPageScreen.CREATE_PLAN) KhatmahScheduleStyle.FIVE_SALAH else planState.scheduleStyle)
  }
  /** Gentle paces: the Salahs picked, in tap order (KhatmahPace.resolveSalahs keeps the latest). */
  var draftSalahs by remember(planState.planId, effectiveScreen) { mutableStateOf<List<PrayerSlot>>(emptyList()) }
  var draftStartPage by remember(planState.planId, effectiveScreen) {
    mutableIntStateOf(if (effectiveScreen == KhatmahPageScreen.CREATE_PLAN) 1 else planState.currentPage)
  }
  var draftTargetEndDateKey by remember(effectiveScreen == KhatmahPageScreen.CREATE_PLAN) {
    mutableStateOf(
      ReelsHijriCalendar.addDaysToDateKey(
        ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance()),
        29
      )
    )
  }
  var draftPlanName by remember(effectiveScreen == KhatmahPageScreen.CREATE_PLAN) { mutableStateOf("") }
  // A new plan starts with the short survey; "Set it up myself" / "Adjust details" open the form.
  var showSurvey by remember(effectiveScreen == KhatmahPageScreen.CREATE_PLAN) { mutableStateOf(true) }
  var draftIntention by remember(effectiveScreen == KhatmahPageScreen.CREATE_PLAN) { mutableStateOf("") }
  var editPlanName by remember(planState.planId, planState.planName) { mutableStateOf(planState.planName) }
  var showCityPicker by remember { mutableStateOf(false) }
  var pendingToggle by remember { mutableStateOf<KhatmahToggleRequest?>(null) }
  var earlierBlocksPrompt by remember { mutableStateOf<KhatmahEarlierBlocksPrompt?>(null) }
  var showMethodPicker by remember { mutableStateOf(false) }
  var planPendingDelete by remember { mutableStateOf<SavedKhatmahPlan?>(null) }

  val detectScope = androidx.compose.runtime.rememberCoroutineScope()
  val applyDetectedCity: () -> Unit = { detectScope.launch {
    // A fresh position, saved as exact coordinates (shared with the Prayer Times page).
    val label = ReelsPrayerLocation.detectAndApply(context)
    if (label != null) {
      revision++
      Toast.makeText(
        context,
        context.getString(R.string.reels_khatmah_city_detected, label),
        Toast.LENGTH_SHORT
      ).show()
    } else {
      Toast.makeText(
        context,
        R.string.reels_khatmah_city_detect_failed,
        Toast.LENGTH_SHORT
      ).show()
      showCityPicker = true
    }
  } }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      applyDetectedCity()
    } else {
      Toast.makeText(
        context,
        R.string.reels_khatmah_city_detect_failed,
        Toast.LENGTH_SHORT
      ).show()
      showCityPicker = true
    }
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      ReelsKhatmahStore.setRemindersEnabled(context, true)
      revision++
    } else {
      Toast.makeText(context, R.string.reels_daily_notif_permission_needed, Toast.LENGTH_SHORT).show()
    }
  }

  val requestDetectCity: () -> Unit = {
    if (ReelsKhatmahReminderManager.hasCoarseLocationPermission(context)) {
      applyDetectedCity()
    } else {
      locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
  }

  val handleBack: () -> Unit = {
    if (effectiveScreen == KhatmahPageScreen.MAIN &&
      editPlanName.trim().isNotBlank() &&
      editPlanName.trim() != planState.planName
    ) {
      ReelsKhatmahStore.updatePlanName(context, editPlanName)
      revision++
    }
    if (hasAnyPlan && currentScreen == KhatmahPageScreen.CREATE_PLAN) {
      currentScreen = KhatmahPageScreen.MAIN
    } else {
      onDismiss()
    }
  }

  if (onSystemBarStylesRequested != null) {
    SideEffect {
      val useDarkIcons = !palette.isDark
      onSystemBarStylesRequested(useDarkIcons, useDarkIcons)
    }
  }

  BackHandler {
    handleBack()
  }

  Surface(
    color = palette.background,
    modifier = Modifier
      .fillMaxSize()
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {}
      )
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding()
    ) {
      // Full-screen Top App Bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = handleBack) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.reels_khatmah_back_cd),
            tint = palette.textPrimary
          )
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 4.dp),
          verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
          val headerTitle = when (effectiveScreen) {
            KhatmahPageScreen.CREATE_PLAN -> if (hasAnyPlan) {
              stringResource(R.string.reels_khatmah_new_plan_title)
            } else {
              stringResource(R.string.reels_khatmah_title)
            }
            KhatmahPageScreen.MAIN -> planState.planName.ifBlank {
              stringResource(R.string.reels_khatmah_title)
            }
          }
          Text(
            text = headerTitle,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (effectiveScreen == KhatmahPageScreen.MAIN && planState.completedKhatmahCount > 0) {
            Text(
              text = stringResource(R.string.reels_khatmah_khatmah_count_badge, planState.completedKhatmahCount),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)
            )
          }
        }
      }

      if (effectiveScreen == KhatmahPageScreen.MAIN) {
        // 2-Tab Pill Switch: Today · My Plans (N)
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
          border = BorderStroke(0.8.dp, palette.cardStroke),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 12.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            listOf(
              KhatmahMainTab.TODAY to stringResource(R.string.reels_khatmah_tab_today),
              KhatmahMainTab.PLANS to if (savedPlans.isNotEmpty()) {
                stringResource(R.string.reels_khatmah_tab_plans_count, savedPlans.size)
              } else {
                stringResource(R.string.reels_khatmah_tab_plans)
              }
            ).forEach { (tab, label) ->
              val selected = tab == selectedTab
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) palette.accentFill else Color.Transparent,
                border = if (selected && palette.isDark) BorderStroke(0.8.dp, palette.activeBorder) else null,
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { selectedTab = tab }
              ) {
                Text(
                  text = label,
                  color = if (selected) palette.onAccentFill else palette.textSecondary,
                  fontSize = 13.sp,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(vertical = 8.dp)
                )
              }
            }
          }
        }
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        when {
          effectiveScreen == KhatmahPageScreen.CREATE_PLAN && showSurvey -> {
            ReelsPlanSurveyFlow(
              palette = palette,
              onStart = { result, intention ->
                val created = ReelsKhatmahStore.createAndActivatePlan(
                  context = context,
                  pace = result.pace,
                  scheduleStyle = result.style,
                  startPage = 1,
                  targetEndDateKey = result.targetEndDateKey,
                  salahs = result.salahs
                )
                ReelsPlanIntention.set(context, created.planId, intention)
                applySurveyReadAfter(context, result)
                ReelsTodayWidget.offerAfterPlanCreated(context)
                currentScreen = KhatmahPageScreen.MAIN
                selectedTab = KhatmahMainTab.TODAY
                revision++
              },
              onAdjust = { result, intention ->
                if (result != null) {
                  applySurveyReadAfter(context, result)
                  draftPace = result.pace
                  draftStyle = result.style
                  draftSalahs = result.salahs
                  if (result.pace == KhatmahPace.TARGET_DATE) draftTargetEndDateKey = result.targetEndDateKey
                }
                draftIntention = intention
                showSurvey = false
              }
            )
          }

          effectiveScreen == KhatmahPageScreen.CREATE_PLAN -> {
            Text(
              text = stringResource(R.string.reels_khatmah_setup_subtitle),
              fontSize = 12.5.sp,
              lineHeight = 17.sp,
              color = palette.textSecondary
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = stringResource(R.string.reels_khatmah_plan_name_label),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textSecondary
              )
              OutlinedTextField(
                value = draftPlanName,
                onValueChange = { if (it.length <= 40) draftPlanName = it },
                singleLine = true,
                placeholder = {
                  Text(
                    text = stringResource(R.string.reels_khatmah_plan_name_hint),
                    color = palette.textSecondary.copy(alpha = 0.7f),
                    fontSize = 13.sp
                  )
                },
                colors = OutlinedTextFieldDefaults.colors(
                  focusedTextColor = palette.textPrimary,
                  unfocusedTextColor = palette.textPrimary,
                  focusedBorderColor = palette.activeBorder,
                  unfocusedBorderColor = palette.cardStroke,
                  cursorColor = palette.emeraldAccent
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
              )
            }

            PaceSelectorSection(
              selectedPace = draftPace,
              scheduleStyle = draftStyle,
              salahs = draftSalahs,
              palette = palette,
              onSelectPace = { next ->
                draftPace = next
                if (next == KhatmahPace.TARGET_DATE && draftTargetEndDateKey.isBlank()) {
                  draftTargetEndDateKey = ReelsHijriCalendar.addDaysToDateKey(
                    ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance()),
                    29
                  )
                }
              }
            )

            if (draftPace == KhatmahPace.TARGET_DATE) {
              val todayKey = remember { ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance()) }
              val (draftDailyPages, _) = remember(draftStartPage, draftTargetEndDateKey) {
                ReelsKhatmahPlanEngine.resolveDailyQuota(
                  dayStartPage = draftStartPage,
                  pace = KhatmahPace.TARGET_DATE,
                  referenceDateKey = todayKey,
                  targetEndDateKey = draftTargetEndDateKey
                )
              }
              TargetDateConfigCard(
                targetDateKey = draftTargetEndDateKey,
                dailyPagesPreview = draftDailyPages,
                remainingPages = (ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES - draftStartPage + 1).coerceAtLeast(1),
                todayDateKey = todayKey,
                palette = palette,
                onChangeTargetDateKey = { draftTargetEndDateKey = it }
              )
            }

            ScheduleStyleSelectorSection(
              selectedStyle = draftStyle,
              palette = palette,
              onSelectStyle = { draftStyle = it }
            )

            if (draftStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
              DailyAnchorSection(state = planState, palette = palette, onChanged = { revision++ })
            } else if (draftPace.isGentle) {
              GentleSalahSection(
                pace = draftPace,
                selected = draftPace.resolveSalahs(draftSalahs),
                palette = palette,
                onChange = { draftSalahs = it }
              )
            }

            val draftPaceLine = remember(draftPace, draftStyle, draftStartPage, draftTargetEndDateKey) {
              val todayKey = ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance())
              val (pages, _) = ReelsKhatmahPlanEngine.resolveDailyQuota(
                dayStartPage = draftStartPage,
                pace = draftPace,
                referenceDateKey = todayKey,
                targetEndDateKey = draftTargetEndDateKey
              )
              val finish = if (draftPace == KhatmahPace.TARGET_DATE) {
                ReelsHijriCalendar.formatTentativeFinishLabel(draftTargetEndDateKey)
              } else {
                ""
              }
              ReelsMotivation.paceLine(draftPace, draftStyle, pages, finish)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = reelsGoldText(palette),
                modifier = Modifier.size(14.dp)
              )
              Text(text = draftPaceLine, color = reelsGoldText(palette), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            StartingPageCard(
              page = draftStartPage,
              surahName = surahNameForPage(draftStartPage),
              palette = palette,
              onPageChange = { draftStartPage = it.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES) }
            )

            PrayerAndIqamahCard(
              state = planState,
              palette = palette,
              onDetectCity = requestDetectCity,
              onPickCity = { showCityPicker = true },
              onPickMethod = { showMethodPicker = true },
              onToggleMadhab = { next ->
                ReelsKhatmahStore.updatePrayerSettings(context, asrMadhab = next)
                revision++
              },
              onTogglePrayerTimes = { enabled ->
                ReelsKhatmahStore.updatePrayerSettings(context, prayerTimesEnabled = enabled)
                revision++
              },
              onIqamahPreset = { mins ->
                ReelsKhatmahStore.updateIqamahPreset(context, mins)
                revision++
              },
              onAdjustBuffer = { mins ->
                ReelsKhatmahStore.updatePrayerSettings(context, salahBufferMinutes = mins)
                revision++
              },
              onToggleReminders = { nextEnabled ->
                if (nextEnabled && !ReelsDailyNotificationManager.hasNotificationPermission(context) &&
                  Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                  notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  ReelsKhatmahStore.setRemindersEnabled(context, nextEnabled)
                  revision++
                }
              }
            )

            Surface(
              shape = RoundedCornerShape(14.dp),
              color = palette.accentFill,
              border = if (palette.isDark) BorderStroke(0.8.dp, palette.activeBorder) else null,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                  val created = ReelsKhatmahStore.createAndActivatePlan(
                    context = context,
                    pace = draftPace,
                    scheduleStyle = draftStyle,
                    startPage = draftStartPage,
                    name = draftPlanName,
                    targetEndDateKey = if (draftPace == KhatmahPace.TARGET_DATE) draftTargetEndDateKey else "",
                    salahs = draftSalahs
                  )
                  ReelsPlanIntention.set(context, created.planId, draftIntention)
                  ReelsTodayWidget.offerAfterPlanCreated(context)
                  currentScreen = KhatmahPageScreen.MAIN
                  selectedTab = KhatmahMainTab.TODAY
                  draftPlanName = ""
                  revision++
                }
            ) {
              Box(
                modifier = Modifier.padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = stringResource(R.string.reels_khatmah_start_action),
                  color = palette.onAccentFill,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }

          selectedTab == KhatmahMainTab.PLANS -> {
            KhatmahPlansTabContent(
              plans = savedPlans,
              activePlanId = planState.planId,
              activeIsPaused = planState.isPaused,
              palette = palette,
              onSwitchPlan = { target ->
                ReelsKhatmahStore.switchActivePlan(context, target.id)
                selectedTab = KhatmahMainTab.TODAY
                revision++
              },
              onPauseActivePlan = {
                ReelsKhatmahStore.pausePlan(context)
                revision++
              },
              onDeletePlan = { target ->
                planPendingDelete = target
              },
              onCreateNewPlan = {
                draftPlanName = ""
                currentScreen = KhatmahPageScreen.CREATE_PLAN
              }
            )
          }

          else -> {
            // TODAY tab (focused daily checklist)
        if (planState.isPaused) {
          val pausedAmber = if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
            border = BorderStroke(1.dp, pausedAmber.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = Icons.Filled.Pause,
                  contentDescription = null,
                  tint = pausedAmber,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = stringResource(R.string.reels_khatmah_paused_title),
                  color = pausedAmber,
                  fontSize = 14.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }
              Text(
                text = stringResource(
                  R.string.reels_khatmah_paused_body,
                  snapshot.state.currentPage,
                  snapshot.completedBlocksToday,
                  snapshot.blocks.size.coerceAtLeast(1)
                ),
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
              )
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.accentFill,
                modifier = Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    ReelsKhatmahStore.resumePlan(context)
                    revision++
                  }
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = palette.onAccentFill,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = stringResource(R.string.reels_khatmah_resume_plan),
                    color = palette.onAccentFill,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }
        }

        if (planState.justCompletedKhatmah) {
          val celebrationGold = if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (palette.isDark) palette.cardSurface else palette.continueBg,
            border = BorderStroke(1.dp, celebrationGold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = stringResource(R.string.reels_khatmah_complete_title),
                color = celebrationGold,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = stringResource(R.string.reels_khatmah_complete_body),
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
              )
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.accentFill,
                modifier = Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    ReelsKhatmahStore.acknowledgeKhatmahCompleted(context)
                    revision++
                  }
              ) {
                Text(
                  text = stringResource(R.string.reels_khatmah_start_new_khatmah),
                  color = palette.onAccentFill,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
              }
            }
          }
        }

        // Hero Progress Summary
        val heroPaceLabel = when (planState.pace) {
          KhatmahPace.MONTHLY_30 -> stringResource(R.string.reels_khatmah_pace_monthly_title)
          KhatmahPace.STEADY_60 -> stringResource(R.string.reels_khatmah_pace_steady_title)
          KhatmahPace.YEAR_ROUND_120 -> stringResource(R.string.reels_khatmah_pace_year_title)
          KhatmahPace.TWO_PAGES_DAILY -> stringResource(R.string.reels_khatmah_pace_two_title)
          KhatmahPace.ONE_PAGE_DAILY -> stringResource(R.string.reels_khatmah_pace_one_title)
          KhatmahPace.TARGET_DATE -> stringResource(R.string.reels_khatmah_pace_target_title)
        }
        val heroStyleLabel = when (planState.scheduleStyle) {
          KhatmahScheduleStyle.FIVE_SALAH -> stringResource(R.string.reels_khatmah_style_five_salah)
          KhatmahScheduleStyle.SINGLE_DAILY -> stringResource(R.string.reels_khatmah_style_single_daily)
        }
        val heroMeta = buildString {
          append(heroPaceLabel)
          append(" · ")
          append(heroStyleLabel)
          if (planState.pace == KhatmahPace.TARGET_DATE && planState.targetEndDateKey.isNotBlank()) {
            append(" · ")
            append(ReelsHijriCalendar.formatTentativeFinishLabel(planState.targetEndDateKey))
          } else if (planState.prayerTimesEnabled && planState.cityName.isNotBlank()) {
            append(" · ")
            append(planState.cityName)
          }
        }
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = if (palette.isDark) palette.cardSurface else palette.continueBg,
          border = BorderStroke(
            0.8.dp,
            if (palette.isDark) palette.cardStroke else palette.continueStroke
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = stringResource(
                  R.string.reels_khatmah_card_juz_page,
                  snapshot.currentJuz,
                  snapshot.state.currentPage,
                  snapshot.totalPages
                ),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = stringResource(R.string.reels_khatmah_est_days, snapshot.estimatedDaysRemaining),
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
            val prog = snapshot.progressFraction.coerceIn(0f, 1f)
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (palette.isDark) palette.surfaceElevated else palette.cardSurface)
            ) {
              if (prog > 0f) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(prog)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.sliderTrackActive)
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = heroMeta,
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
              )
              if (snapshot.tentativeFinishLabel.isNotBlank()) {
                Text(
                  text = stringResource(R.string.reels_khatmah_est_finish_fmt, snapshot.tentativeFinishLabel),
                  color = palette.emeraldAccent,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  modifier = Modifier.padding(start = 8.dp)
                )
              }
            }
          }
        }

        val overCapRequired = snapshot.requiredTargetDailyPages
        if (overCapRequired != null && !planState.isPaused && !planState.justCompletedKhatmah) {
          val capAmber = if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)
          val formattedTarget = ReelsHijriCalendar.formatTentativeFinishLabel(planState.targetEndDateKey)
            .ifBlank { planState.targetEndDateKey }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
            border = BorderStroke(1.dp, capAmber.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = stringResource(R.string.reels_khatmah_target_cap_title, overCapRequired),
                color = capAmber,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = stringResource(R.string.reels_khatmah_target_cap_body, formattedTarget, overCapRequired),
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = palette.accentFill,
                  modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      ReelsKhatmahStore.extendTargetEndDate(context, 7)
                      revision++
                    }
                ) {
                  Text(
                    text = stringResource(R.string.reels_khatmah_target_extend_7d),
                    color = palette.onAccentFill,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp)
                  )
                }
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = palette.cardSurface,
                  border = BorderStroke(0.8.dp, palette.cardStroke),
                  modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      ReelsKhatmahStore.updatePace(context, KhatmahPace.MONTHLY_30)
                      revision++
                    }
                ) {
                  Text(
                    text = stringResource(R.string.reels_khatmah_target_switch_30d),
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp)
                  )
                }
              }
            }
          }
        }

        // Today's Blocks Checklist
        if (snapshot.blocks.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = stringResource(R.string.reels_khatmah_today_blocks_label),
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.textSecondary
            )
            snapshot.blocks.forEach { block ->
              val isNext = !block.isCompleted && block.slotIndex == snapshot.nextPendingBlock?.slotIndex
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
                border = BorderStroke(
                  if (isNext) 1.2.dp else 0.8.dp,
                  if (isNext) palette.activeBorder else palette.cardStroke
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable(enabled = !planState.isPaused) {
                    val prompt = KhatmahEarlierBlocksPrompt.resolve(block, snapshot.blocks)
                    if (prompt != null) {
                      earlierBlocksPrompt = prompt
                    } else {
                      onDismiss()
                      onOpenBlock(block, false)
                    }
                  }
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(22.dp)
                      .clip(CircleShape)
                      .background(if (block.isCompleted) palette.accentFill else Color.Transparent)
                      .border(
                        1.5.dp,
                        if (block.isCompleted) palette.activeBorder else palette.cardStroke,
                        CircleShape
                      )
                      .clickable(
                        enabled = !planState.isPaused,
                        onClickLabel = if (block.isCompleted) {
                          stringResource(R.string.reels_khatmah_confirm_reopen_action)
                        } else {
                          stringResource(R.string.reels_khatmah_mark_read_action)
                        }
                      ) {
                        // The circle is the tick: tap to mark read, tap again to mark unread.
                        pendingToggle = KhatmahToggleRequest.resolve(block, snapshot.blocks)
                        revision++
                      }
                      .semantics {
                        contentDescription = context.getString(
                          if (block.isCompleted) R.string.reels_khatmah_block_read_cd else R.string.reels_khatmah_block_unread_cd,
                          khatmahSlotLabel(context, block.prayerSlot)
                        )
                      },
                    contentAlignment = Alignment.Center
                  ) {
                    if (block.isCompleted) {
                      Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.reels_khatmah_completed_label),
                        tint = palette.onAccentFill,
                        modifier = Modifier.size(13.dp)
                      )
                    }
                  }

                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val slotText = khatmahSlotLabel(context, block.prayerSlot)
                    val rangeText = khatmahPageRangeLabel(
                      context,
                      if (block.isCompleted) block.startPage else block.resumePage,
                      block.endPage
                    )
                    Text(
                      text = "$slotText · $rangeText",
                      color = if (block.isCompleted || planState.isPaused) palette.textSecondary else palette.textPrimary,
                      fontSize = 13.sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    if (block.surahSpanLabel.isNotBlank()) {
                      Text(
                        text = block.surahSpanLabel,
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                    val timeLine = when {
                      block.isCompleted -> {
                        val doneAt = block.completedAtMillis
                        if (doneAt != null) {
                          stringResource(
                            R.string.reels_khatmah_done_at_fmt,
                            ReelsKhatmahPlanEngine.formatCompletedTime(doneAt)
                          )
                        } else {
                          stringResource(R.string.reels_khatmah_completed_label)
                        }
                      }
                      planState.prayerTimesEnabled && block.adhanMinutes != null && block.reminderMinutes != null ->
                        stringResource(
                          R.string.reels_khatmah_adhan_read_fmt,
                          ReelsPrayerTimeCalculator.formatMinutes12h(block.adhanMinutes),
                          ReelsPrayerTimeCalculator.formatMinutes12h(block.reminderMinutes)
                        )
                      else -> null
                    }
                    if (timeLine != null) {
                      Text(
                        text = timeLine,
                        color = if (block.isCompleted) palette.emeraldAccent else palette.textSecondary.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }

                  Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    if (isNext && !planState.isPaused) {
                      Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = palette.accentFill,
                        modifier = Modifier
                          .clip(RoundedCornerShape(9.dp))
                          .clickable {
                            onDismiss()
                            onOpenBlock(block, false)
                          }
                      ) {
                        Text(
                          text = stringResource(R.string.reels_khatmah_read_action_short),
                          color = palette.onAccentFill,
                          fontSize = 11.5.sp,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                      }
                    }
                    Surface(
                      shape = RoundedCornerShape(9.dp),
                      color = palette.surfaceElevated,
                      border = BorderStroke(0.8.dp, palette.cardStroke),
                      modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable {
                          onDismiss()
                          onOpenBlock(block, true)
                        }
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                      ) {
                        Icon(
                          imageVector = Icons.Filled.Headphones,
                          contentDescription = stringResource(R.string.reels_khatmah_listen_action),
                          tint = palette.iconNeutral,
                          modifier = Modifier.size(15.dp)
                        )
                      }
                    }
                    // No Read button here: the chevron shows the card itself opens (or asks first).
                    if (!isNext && !planState.isPaused) {
                      Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = palette.textSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  }
                }
              }
            }
          }
        }

        if (snapshot.isAllTodayDone && !planState.isPaused && !planState.justCompletedKhatmah) {
          val nextDayRanges = ReelsKhatmahPlanEngine.computeDayPageRanges(
            dayStartPage = planState.currentPage,
            pace = planState.pace,
            scheduleStyle = planState.scheduleStyle,
            effectiveDailyPagesOverride = if (planState.pace == KhatmahPace.TARGET_DATE) {
              snapshot.effectivePagesPerDay
            } else {
              null
            }
          )
          val nextStart = nextDayRanges.firstOrNull()?.first ?: planState.currentPage
          val nextEnd = nextDayRanges.lastOrNull()?.second ?: planState.currentPage
          val earlyActionLabel = if (nextStart == nextEnd) {
            stringResource(R.string.reels_khatmah_start_next_day_single_action, nextStart)
          } else {
            stringResource(R.string.reels_khatmah_start_next_day_action, nextStart, nextEnd)
          }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (palette.isDark) palette.cardSurface else palette.continueBg,
            border = BorderStroke(1.dp, palette.activeBorder.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Text(
                text = stringResource(R.string.reels_khatmah_start_next_day_title),
                color = palette.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
              )
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.accentFill,
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    ReelsKhatmahStore.startNextDayEarly(context)
                    revision++
                  }
              ) {
                Text(
                  text = earlyActionLabel,
                  color = palette.onAccentFill,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
              }
            }
          }
        }

        PaceSelectorSection(
          selectedPace = planState.pace,
          scheduleStyle = planState.scheduleStyle,
          salahs = planState.salahs,
          palette = palette,
          onSelectPace = { nextPace ->
            val targetKey = if (nextPace == KhatmahPace.TARGET_DATE && planState.targetEndDateKey.isBlank()) {
              ReelsHijriCalendar.addDaysToDateKey(
                ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance()),
                29
              )
            } else {
              null
            }
            ReelsKhatmahStore.updatePace(context, nextPace, targetEndDateKey = targetKey)
            revision++
          }
        )

        if (planState.pace == KhatmahPace.TARGET_DATE) {
          val todayKey = remember(revision) { ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance()) }
          val activeTargetKey = planState.targetEndDateKey.ifBlank {
            ReelsHijriCalendar.addDaysToDateKey(todayKey, 29)
          }
          TargetDateConfigCard(
            targetDateKey = activeTargetKey,
            dailyPagesPreview = snapshot.effectivePagesPerDay,
            remainingPages = (ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES - planState.dayStartPage + 1).coerceAtLeast(1),
            todayDateKey = todayKey,
            palette = palette,
            onChangeTargetDateKey = { nextKey ->
              ReelsKhatmahStore.updateTargetEndDate(context, nextKey)
              revision++
            }
          )
        }

        ScheduleStyleSelectorSection(
          selectedStyle = planState.scheduleStyle,
          palette = palette,
          onSelectStyle = { nextStyle ->
            ReelsKhatmahStore.updateScheduleStyle(context, nextStyle)
            revision++
          }
        )

        if (planState.scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
          DailyAnchorSection(state = planState, palette = palette, onChanged = { revision++ })
        } else if (planState.pace.isGentle) {
          GentleSalahSection(
            pace = planState.pace,
            selected = planState.readingSalahs,
            palette = palette,
            onChange = {
              ReelsKhatmahStore.updateSalahs(context, it)
              revision++
            }
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = stringResource(R.string.reels_khatmah_plan_name_label),
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.textSecondary
            )
            val trimmedName = editPlanName.trim()
            if (trimmedName.isNotBlank() && trimmedName != planState.planName) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.accentFill,
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .clickable {
                    ReelsKhatmahStore.updatePlanName(context, trimmedName)
                    revision++
                  }
              ) {
                Text(
                  text = stringResource(R.string.reels_khatmah_save_name),
                  color = palette.onAccentFill,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
              }
            }
          }
          OutlinedTextField(
            value = editPlanName,
            onValueChange = { if (it.length <= 40) editPlanName = it },
            singleLine = true,
            placeholder = {
              Text(
                text = stringResource(R.string.reels_khatmah_plan_name_hint),
                color = palette.textSecondary.copy(alpha = 0.7f),
                fontSize = 13.sp
              )
            },
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = palette.textPrimary,
              unfocusedTextColor = palette.textPrimary,
              focusedBorderColor = palette.activeBorder,
              unfocusedBorderColor = palette.cardStroke,
              cursorColor = palette.emeraldAccent
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          )
        }

        Text(
          text = stringResource(R.string.reels_khatmah_shared_prayer_caption),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )

        PrayerAndIqamahCard(
          state = planState,
          palette = palette,
          onDetectCity = requestDetectCity,
          onPickCity = { showCityPicker = true },
          onPickMethod = { showMethodPicker = true },
          onToggleMadhab = { next ->
            ReelsKhatmahStore.updatePrayerSettings(context, asrMadhab = next)
            revision++
          },
          onTogglePrayerTimes = { enabled ->
            ReelsKhatmahStore.updatePrayerSettings(context, prayerTimesEnabled = enabled)
            revision++
          },
          onIqamahPreset = { mins ->
            ReelsKhatmahStore.updateIqamahPreset(context, mins)
            revision++
          },
          onAdjustBuffer = { mins ->
            ReelsKhatmahStore.updatePrayerSettings(context, salahBufferMinutes = mins)
            revision++
          },
          onToggleReminders = { nextEnabled ->
            if (nextEnabled && !ReelsDailyNotificationManager.hasNotificationPermission(context) &&
              Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
              notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              ReelsKhatmahStore.setRemindersEnabled(context, nextEnabled)
              revision++
            }
          }
        )

        // Pause / Resume action at the bottom of Today tab
        if (planState.isPaused) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.accentFill,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable {
                ReelsKhatmahStore.resumePlan(context)
                revision++
              }
          ) {
            Text(
              text = stringResource(R.string.reels_khatmah_resume_plan),
              color = palette.onAccentFill,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(vertical = 11.dp)
            )
          }
        } else {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(0.8.dp, palette.cardStroke),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable {
                ReelsKhatmahStore.pausePlan(context)
                revision++
              }
          ) {
            Text(
              text = stringResource(R.string.reels_khatmah_pause_plan),
              color = palette.textSecondary,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(vertical = 11.dp)
            )
          }
        }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showCityPicker) {
    PrayerCityPickerDialog(
      currentCity = planState.cityName,
      palette = palette,
      onSelectCity = { preset ->
        ReelsKhatmahStore.updatePrayerSettings(
          context = context,
          prayerTimesEnabled = true,
          cityName = preset.name,
          latitude = preset.latitude,
          longitude = preset.longitude,
          calcMethod = preset.defaultMethod,
          asrMadhab = preset.defaultMadhab
        )
        ReelsPrayerLocation.onCityChosenManually(context)
        revision++
        showCityPicker = false
      },
      onDismiss = { showCityPicker = false }
    )
  }

  if (showMethodPicker) {
    PrayerMethodPickerDialog(
      selected = planState.calcMethod,
      palette = palette,
      onSelect = { method ->
        ReelsKhatmahStore.updatePrayerSettings(context, calcMethod = method)
        revision++
        showMethodPicker = false
      },
      onDismiss = { showMethodPicker = false }
    )
  }

  val toggle = pendingToggle
  if (toggle != null) {
    AlertDialog(
      onDismissRequest = { pendingToggle = null },
      containerColor = palette.surfaceElevated,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = { Text(text = toggle.title(context), fontWeight = FontWeight.Bold) },
      text = { Text(text = toggle.message(context), fontSize = 13.5.sp, lineHeight = 19.sp) },
      confirmButton = {
        TextButton(
          onClick = {
            toggle.confirm(context)
            pendingToggle = null
            revision++
          }
        ) {
          Text(text = toggle.confirmLabel(context), color = palette.emeraldAccent, fontWeight = FontWeight.SemiBold)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingToggle = null }) {
          Text(text = stringResource(android.R.string.cancel), color = palette.textSecondary)
        }
      }
    )
  }

  val pendingDelete = planPendingDelete
  if (pendingDelete != null) {
    AlertDialog(
      onDismissRequest = { planPendingDelete = null },
      containerColor = palette.surfaceElevated,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = {
        Text(
          text = stringResource(R.string.reels_khatmah_delete_plan_title),
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          text = stringResource(R.string.reels_khatmah_delete_plan_body, pendingDelete.name),
          fontSize = 13.5.sp,
          lineHeight = 19.sp
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            ReelsKhatmahStore.deletePlan(context, pendingDelete.id)
            planPendingDelete = null
            revision++
          }
        ) {
          Text(
            text = stringResource(R.string.reels_khatmah_plan_delete),
            color = Color(0xFFE05A5A),
            fontWeight = FontWeight.SemiBold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { planPendingDelete = null }) {
          Text(
            text = stringResource(android.R.string.cancel),
            color = palette.textSecondary
          )
        }
      }
    )
  }

  val prompt = earlierBlocksPrompt
  if (prompt != null) {
    KhatmahEarlierBlocksSheet(
      prompt = prompt,
      palette = palette,
      onStartFromFirstUnread = { first ->
        earlierBlocksPrompt = null
        onDismiss()
        onOpenBlock(first, false)
      },
      onMarkEarlierAndReadTarget = { p ->
        khatmahMarkEarlierDoneWithUndo(context, p)
        earlierBlocksPrompt = null
        revision++
        onDismiss()
        onOpenBlock(p.targetBlock, false)
      },
      onJustOpenTarget = { target ->
        earlierBlocksPrompt = null
        onDismiss()
        onOpenBlock(target, false)
      },
      onDismiss = { earlierBlocksPrompt = null }
    )
  }
}

@Composable
private fun PaceSelectorSection(
  selectedPace: KhatmahPace,
  scheduleStyle: KhatmahScheduleStyle,
  palette: ReelsUiPalette,
  salahs: List<PrayerSlot>? = null,
  onSelectPace: (KhatmahPace) -> Unit
) {
  val context = LocalContext.current
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.reels_khatmah_pace_label),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
      border = BorderStroke(0.8.dp, palette.cardStroke)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        KhatmahPace.entries.chunked(2).forEach { rowPaces ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            rowPaces.forEach { pace ->
              val selected = pace == selectedPace
              val titleRes = when (pace) {
                KhatmahPace.MONTHLY_30 -> R.string.reels_khatmah_pace_monthly_title
                KhatmahPace.STEADY_60 -> R.string.reels_khatmah_pace_steady_title
                KhatmahPace.YEAR_ROUND_120 -> R.string.reels_khatmah_pace_year_title
                KhatmahPace.TWO_PAGES_DAILY -> R.string.reels_khatmah_pace_two_title
                KhatmahPace.ONE_PAGE_DAILY -> R.string.reels_khatmah_pace_one_title
                KhatmahPace.TARGET_DATE -> R.string.reels_khatmah_pace_target_title
              }
              val subRes = when (pace) {
                KhatmahPace.MONTHLY_30 -> if (scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
                  R.string.reels_khatmah_pace_monthly_daily_sub
                } else {
                  R.string.reels_khatmah_pace_monthly_sub
                }
                KhatmahPace.STEADY_60 -> if (scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
                  R.string.reels_khatmah_pace_steady_daily_sub
                } else {
                  R.string.reels_khatmah_pace_steady_sub
                }
                KhatmahPace.YEAR_ROUND_120 -> if (scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
                  R.string.reels_khatmah_pace_year_daily_sub
                } else {
                  R.string.reels_khatmah_pace_year_sub
                }
                KhatmahPace.TWO_PAGES_DAILY -> if (scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
                  R.string.reels_khatmah_pace_gentle_daily_sub_two
                } else {
                  R.string.reels_khatmah_pace_two_sub
                }
                KhatmahPace.ONE_PAGE_DAILY -> if (scheduleStyle == KhatmahScheduleStyle.SINGLE_DAILY) {
                  R.string.reels_khatmah_pace_gentle_daily_sub_one
                } else {
                  R.string.reels_khatmah_pace_one_sub
                }
                KhatmahPace.TARGET_DATE -> R.string.reels_khatmah_pace_target_sub
              }
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) palette.accentFill else Color.Transparent,
                border = if (selected && palette.isDark) BorderStroke(0.8.dp, palette.activeBorder) else null,
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { onSelectPace(pace) }
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                  Text(
                    text = stringResource(titleRes),
                    color = if (selected) palette.onAccentFill else palette.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                  )
                  Text(
                    text = if (pace.isGentle && scheduleStyle == KhatmahScheduleStyle.FIVE_SALAH) {
                      stringResource(subRes, khatmahSalahNames(context, pace.resolveSalahs(salahs ?: pace.defaultSalahs)))
                    } else {
                      stringResource(subRes)
                    },
                    color = if (selected) palette.onAccentFill.copy(alpha = 0.8f) else palette.textSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TargetDateConfigCard(
  targetDateKey: String,
  dailyPagesPreview: Int,
  remainingPages: Int,
  todayDateKey: String,
  palette: ReelsUiPalette,
  onChangeTargetDateKey: (String) -> Unit
) {
  var showDatePicker by remember { mutableStateOf(false) }
  val displayLabel = remember(targetDateKey) {
    ReelsHijriCalendar.formatTentativeFinishLabel(targetDateKey).ifBlank { targetDateKey }
  }
  val isIntensePace = dailyPagesPreview > ReelsKhatmahPlanEngine.TARGET_DATE_SOFT_CAP_PAGES_PER_DAY
  val intenseAmber = if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable { showDatePicker = true }
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.reels_khatmah_target_date_label),
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        Text(
          text = displayLabel,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        Text(
          text = stringResource(R.string.reels_khatmah_target_pace_preview, dailyPagesPreview),
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (isIntensePace) intenseAmber else palette.emeraldAccent
        )
        if (isIntensePace) {
          Text(
            text = stringResource(R.string.reels_khatmah_intense_pace_hint),
            fontSize = 10.5.sp,
            color = intenseAmber.copy(alpha = 0.85f)
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.accentFill,
        modifier = Modifier
          .clip(RoundedCornerShape(10.dp))
          .clickable { showDatePicker = true }
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.CalendarMonth,
            contentDescription = null,
            tint = palette.onAccentFill,
            modifier = Modifier.size(15.dp)
          )
          Text(
            text = stringResource(R.string.reels_khatmah_pick_date),
            color = palette.onAccentFill,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }

  if (showDatePicker) {
    DualCalendarDatePickerDialog(
      initialDateKey = targetDateKey,
      todayDateKey = todayDateKey,
      remainingPages = remainingPages,
      palette = palette,
      onDismiss = { showDatePicker = false },
      onConfirm = { pickedKey ->
        onChangeTargetDateKey(pickedKey)
        showDatePicker = false
      }
    )
  }
}

@Composable
private fun DualCalendarDatePickerDialog(
  initialDateKey: String,
  todayDateKey: String,
  remainingPages: Int,
  palette: ReelsUiPalette,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit
) {
  var selectedDateKey by remember(initialDateKey, todayDateKey) {
    val clamped = if (ReelsHijriCalendar.daysBetweenDateKeys(todayDateKey, initialDateKey) < 0) {
      todayDateKey
    } else {
      initialDateKey
    }
    mutableStateOf(clamped)
  }
  var useHijriCalendar by remember { mutableStateOf(false) }

  val initialGreg = remember(selectedDateKey) {
    ReelsHijriCalendar.parseDateKey(selectedDateKey) ?: Triple(2026, 12, 3)
  }
  val initialHijri = remember(initialGreg) {
    ReelsHijriCalendar.gregorianToHijri(initialGreg.first, initialGreg.second, initialGreg.third)
  }

  var displayGregYear by remember { mutableIntStateOf(initialGreg.first) }
  var displayGregMonth by remember { mutableIntStateOf(initialGreg.second) }
  var displayHijriYear by remember { mutableIntStateOf(initialHijri.year) }
  var displayHijriMonth by remember { mutableIntStateOf(initialHijri.month1Based) }

  val selectedGreg = remember(selectedDateKey) {
    ReelsHijriCalendar.parseDateKey(selectedDateKey) ?: initialGreg
  }
  val selectedHijri = remember(selectedGreg) {
    ReelsHijriCalendar.gregorianToHijri(selectedGreg.first, selectedGreg.second, selectedGreg.third)
  }
  val daysInclusive = remember(todayDateKey, selectedDateKey) {
    (ReelsHijriCalendar.daysBetweenDateKeys(todayDateKey, selectedDateKey) + 1).coerceAtLeast(1)
  }
  val previewPagesPerDay = remember(remainingPages, daysInclusive) {
    ceil(remainingPages.toDouble() / daysInclusive.toDouble()).toInt().coerceAtLeast(1)
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = palette.cardSurface,
      border = BorderStroke(0.8.dp, palette.cardStroke),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = stringResource(R.string.reels_khatmah_target_date_label),
          color = palette.textSecondary,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold
        )

        // Calendar mode toggle: Gregorian | Hijri (Umm al-Qura)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (palette.isDark) palette.surfaceElevated else palette.cardStroke.copy(alpha = 0.25f))
            .padding(3.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          listOf(
            false to stringResource(R.string.reels_khatmah_calendar_gregorian),
            true to stringResource(R.string.reels_khatmah_calendar_hijri)
          ).forEach { (isHijriMode, label) ->
            val active = useHijriCalendar == isHijriMode
            Surface(
              shape = RoundedCornerShape(9.dp),
              color = if (active) palette.accentFill else Color.Transparent,
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(9.dp))
                .clickable {
                  useHijriCalendar = isHijriMode
                  if (isHijriMode) {
                    displayHijriYear = selectedHijri.year
                    displayHijriMonth = selectedHijri.month1Based
                  } else {
                    displayGregYear = selectedGreg.first
                    displayGregMonth = selectedGreg.second
                  }
                }
            ) {
              Text(
                text = label,
                color = if (active) palette.onAccentFill else palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
              )
            }
          }
        }

        // Synced dual-calendar summary + live pace preview
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "${selectedHijri.day} ${ReelsHijriCalendar.hijriMonthName(selectedHijri.month1Based)} ${selectedHijri.year} AH · " +
              "${ReelsHijriCalendar.gregorianMonthName(selectedGreg.second)} ${selectedGreg.third}, ${selectedGreg.first}",
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "$daysInclusive ${if (daysInclusive == 1) "day" else "days"} · ~$previewPagesPerDay pages/day",
            color = if (previewPagesPerDay > ReelsKhatmahPlanEngine.TARGET_DATE_SOFT_CAP_PAGES_PER_DAY) {
              if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)
            } else {
              palette.emeraldAccent
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }

        HorizontalDivider(color = palette.cardStroke.copy(alpha = 0.6f))

        // Month navigation header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = {
              if (useHijriCalendar) {
                if (displayHijriMonth == 1) {
                  displayHijriMonth = 12
                  displayHijriYear -= 1
                } else {
                  displayHijriMonth -= 1
                }
              } else {
                if (displayGregMonth == 1) {
                  displayGregMonth = 12
                  displayGregYear -= 1
                } else {
                  displayGregMonth -= 1
                }
              }
            },
            modifier = Modifier.size(34.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.ChevronLeft,
              contentDescription = null,
              tint = palette.textPrimary
            )
          }

          Text(
            text = if (useHijriCalendar) {
              "${ReelsHijriCalendar.hijriMonthName(displayHijriMonth)} $displayHijriYear"
            } else {
              "${ReelsHijriCalendar.gregorianMonthName(displayGregMonth, full = true)} $displayGregYear"
            },
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
          )

          IconButton(
            onClick = {
              if (useHijriCalendar) {
                if (displayHijriMonth == 12) {
                  displayHijriMonth = 1
                  displayHijriYear += 1
                } else {
                  displayHijriMonth += 1
                }
              } else {
                if (displayGregMonth == 12) {
                  displayGregMonth = 1
                  displayGregYear += 1
                } else {
                  displayGregMonth += 1
                }
              }
            },
            modifier = Modifier.size(34.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.ChevronRight,
              contentDescription = null,
              tint = palette.textPrimary
            )
          }
        }

        // Weekday headers
        Row(modifier = Modifier.fillMaxWidth()) {
          listOf("S", "M", "T", "W", "T", "F", "S").forEach { wd ->
            Text(
              text = wd,
              color = palette.textSecondary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1f)
            )
          }
        }

        // Calendar grid (42 cells max)
        val daysInMonth = if (useHijriCalendar) {
          ReelsHijriCalendar.hijriMonthLength(displayHijriYear, displayHijriMonth)
        } else {
          ReelsHijriCalendar.gregorianMonthLength(displayGregYear, displayGregMonth)
        }
        val leadingEmpty = if (useHijriCalendar) {
          ReelsHijriCalendar.firstDayOfWeekForHijriMonth(displayHijriYear, displayHijriMonth)
        } else {
          ReelsHijriCalendar.firstDayOfWeekForGregorianMonth(displayGregYear, displayGregMonth)
        }
        val totalCells = leadingEmpty + daysInMonth
        val rowCount = ((totalCells + 6) / 7).coerceAtLeast(1)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          for (row in 0 until rowCount) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              for (col in 0 until 7) {
                val cellIndex = row * 7 + col
                val dayNum = cellIndex - leadingEmpty + 1
                if (dayNum !in 1..daysInMonth) {
                  Spacer(modifier = Modifier.weight(1f).height(34.dp))
                } else {
                  val cellDateKey = if (useHijriCalendar) {
                    ReelsHijriCalendar.hijriToGregorianDateKey(displayHijriYear, displayHijriMonth, dayNum)
                  } else {
                    String.format(java.util.Locale.US, "%04d-%02d-%02d", displayGregYear, displayGregMonth, dayNum)
                  }
                  val isEnabled = ReelsHijriCalendar.daysBetweenDateKeys(todayDateKey, cellDateKey) >= 0
                  val isSelected = cellDateKey == selectedDateKey
                  val isToday = cellDateKey == todayDateKey

                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .weight(1f)
                      .height(34.dp)
                      .clip(CircleShape)
                      .background(if (isSelected) palette.accentFill else Color.Transparent)
                      .then(
                        if (isToday && !isSelected) {
                          Modifier.border(1.dp, palette.emeraldAccent, CircleShape)
                        } else {
                          Modifier
                        }
                      )
                      .clickable(enabled = isEnabled) { selectedDateKey = cellDateKey }
                  ) {
                    Text(
                      text = dayNum.toString(),
                      fontSize = 12.5.sp,
                      fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                      color = when {
                        isSelected -> palette.onAccentFill
                        !isEnabled -> palette.textSecondary.copy(alpha = 0.35f)
                        isToday -> palette.emeraldAccent
                        else -> palette.textPrimary
                      }
                    )
                  }
                }
              }
            }
          }
        }

        // Actions
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onDismiss) {
            Text(
              text = stringResource(android.R.string.cancel),
              color = palette.textSecondary
            )
          }
          TextButton(onClick = { onConfirm(selectedDateKey) }) {
            Text(
              text = stringResource(android.R.string.ok),
              color = palette.emeraldAccent,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ScheduleStyleSelectorSection(
  selectedStyle: KhatmahScheduleStyle,
  palette: ReelsUiPalette,
  onSelectStyle: (KhatmahScheduleStyle) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.reels_khatmah_schedule_label),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
      border = BorderStroke(0.8.dp, palette.cardStroke)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        listOf(
          KhatmahScheduleStyle.FIVE_SALAH to R.string.reels_khatmah_style_five_salah,
          KhatmahScheduleStyle.SINGLE_DAILY to R.string.reels_khatmah_style_single_daily
        ).forEach { (style, labelRes) ->
          val selected = style == selectedStyle
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (selected) palette.accentFill else Color.Transparent,
            border = if (selected && palette.isDark) BorderStroke(0.8.dp, palette.activeBorder) else null,
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .clickable { onSelectStyle(style) }
          ) {
            Box(
              modifier = Modifier.padding(vertical = 8.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = stringResource(labelRes),
                color = if (selected) palette.onAccentFill else palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StartingPageCard(
  page: Int,
  surahName: String,
  palette: ReelsUiPalette,
  onPageChange: (Int) -> Unit
) {
  val juz = remember(page) { ReelsQuranRepository.quranInfo.getJuzForDisplayFromPage(page) }
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.reels_khatmah_start_page_label),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        Text(
          text = "${stringResource(R.string.reels_khatmah_page_single, page)} · $surahName · ${stringResource(R.string.reels_juz_title, juz)}",
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = CircleShape,
          color = palette.surfaceElevated,
          border = BorderStroke(0.8.dp, palette.cardStroke),
          modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .clickable(enabled = page > 1) { onPageChange(page - 1) }
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Remove, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
          }
        }
        Surface(
          shape = CircleShape,
          color = palette.surfaceElevated,
          border = BorderStroke(0.8.dp, palette.cardStroke),
          modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .clickable(enabled = page < ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES) { onPageChange(page + 1) }
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun PrayerAndIqamahCard(
  state: KhatmahPlanState,
  palette: ReelsUiPalette,
  onDetectCity: () -> Unit,
  onPickCity: () -> Unit,
  onPickMethod: () -> Unit,
  onToggleMadhab: (AsrMadhab) -> Unit,
  onTogglePrayerTimes: (Boolean) -> Unit,
  onIqamahPreset: (Int) -> Unit,
  onAdjustBuffer: (Int) -> Unit,
  onToggleReminders: (Boolean) -> Unit
) {
  val dhuhrIqamah = state.iqamahOffsets[PrayerSlot.DHUHR] ?: 20
  val themedSwitchColors = SwitchDefaults.colors(
    checkedThumbColor = palette.onAccentFill,
    checkedTrackColor = palette.accentFill,
    checkedBorderColor = palette.activeBorder,
    uncheckedThumbColor = palette.textSecondary,
    uncheckedTrackColor = if (palette.isDark) palette.background else palette.cardSurface,
    uncheckedBorderColor = palette.cardStroke
  )

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = stringResource(R.string.reels_khatmah_prayer_settings_label),
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = stringResource(R.string.reels_khatmah_prayer_times_toggle),
            fontSize = 12.sp,
            color = palette.textSecondary,
            modifier = Modifier
              .weight(1f)
              .padding(end = 8.dp)
          )
          Switch(
            checked = state.prayerTimesEnabled,
            onCheckedChange = onTogglePrayerTimes,
            colors = themedSwitchColors
          )
        }
      }

      if (state.prayerTimesEnabled) {
        // City + Detect row
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.LocationOn,
            contentDescription = null,
            tint = palette.iconNeutral,
            modifier = Modifier.size(17.dp)
          )
          Text(
            text = state.cityName,
            color = palette.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .weight(1f)
              .clickable(onClick = onPickCity)
          )
          Surface(
            shape = RoundedCornerShape(9.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(0.8.dp, palette.cardStroke),
            modifier = Modifier
              .clip(RoundedCornerShape(9.dp))
              .clickable(onClick = onPickCity)
          ) {
            Text(
              text = stringResource(R.string.reels_khatmah_choose_city),
              color = palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
          }
          Surface(
            shape = RoundedCornerShape(9.dp),
            color = palette.badgeBg,
            border = BorderStroke(0.8.dp, palette.cardStroke),
            modifier = Modifier
              .clip(RoundedCornerShape(9.dp))
              .clickable(onClick = onDetectCity)
          ) {
            Text(
              text = stringResource(R.string.reels_khatmah_detect_city),
              color = palette.emeraldAccent,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
          }
        }

        // Method & Asr row
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(0.8.dp, palette.cardStroke),
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onPickMethod)
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
              Text(
                text = stringResource(R.string.reels_khatmah_calc_method_label),
                fontSize = 10.sp,
                color = palette.textSecondary
              )
              Text(
                text = state.calcMethod.displayName,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(0.8.dp, palette.cardStroke),
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .clickable {
                onToggleMadhab(
                  if (state.asrMadhab == AsrMadhab.SHAFI) AsrMadhab.HANAFI else AsrMadhab.SHAFI
                )
              }
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
              Text(
                text = stringResource(R.string.reels_khatmah_asr_label),
                fontSize = 10.sp,
                color = palette.textSecondary
              )
              Text(
                text = stringResource(
                  if (state.asrMadhab == AsrMadhab.HANAFI) {
                    R.string.reels_khatmah_asr_hanafi
                  } else {
                    R.string.reels_khatmah_asr_shafi
                  }
                ),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
              )
            }
          }
        }

        // Iqamah presets
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(R.string.reels_khatmah_iqamah_preset_label),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            listOf(
              20 to R.string.reels_khatmah_iqamah_preset_20,
              10 to R.string.reels_khatmah_iqamah_preset_10,
              5 to R.string.reels_khatmah_iqamah_preset_5
            ).forEach { (mins, labelRes) ->
              val selected = dhuhrIqamah == mins
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) palette.accentFill else palette.surfaceElevated,
                border = BorderStroke(0.8.dp, if (selected) palette.activeBorder else palette.cardStroke),
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { onIqamahPreset(mins) }
              ) {
                Box(
                  modifier = Modifier.padding(vertical = 7.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = stringResource(labelRes),
                    color = if (selected) palette.onAccentFill else palette.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                  )
                }
              }
            }
          }
        }

        // Salah buffer +/- row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.reels_khatmah_salah_buffer_label),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.textPrimary
            )
            Text(
              text = stringResource(R.string.reels_khatmah_buffer_fmt, state.salahBufferMinutes),
              fontSize = 11.sp,
              color = palette.textSecondary
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
              shape = CircleShape,
              color = palette.surfaceElevated,
              border = BorderStroke(0.8.dp, palette.cardStroke),
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(enabled = state.salahBufferMinutes >= 2) {
                  onAdjustBuffer((state.salahBufferMinutes - 2).coerceAtLeast(0))
                }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Remove, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(14.dp))
              }
            }
            Surface(
              shape = CircleShape,
              color = palette.surfaceElevated,
              border = BorderStroke(0.8.dp, palette.cardStroke),
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(enabled = state.salahBufferMinutes <= 28) {
                  onAdjustBuffer((state.salahBufferMinutes + 2).coerceAtMost(30))
                }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(14.dp))
              }
            }
          }
        }

        HorizontalDivider(color = palette.rowDivider, thickness = 0.7.dp)

        // Post-Salah Reminders Switch
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.NotificationsActive,
            contentDescription = null,
            tint = palette.iconNeutral,
            modifier = Modifier.size(19.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.reels_khatmah_reminders_toggle_title),
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.textPrimary
            )
            Text(
              text = stringResource(R.string.reels_khatmah_reminders_toggle_sub),
              fontSize = 11.sp,
              lineHeight = 14.5.sp,
              color = palette.textSecondary
            )
          }
          Switch(
            checked = state.postSalahRemindersEnabled,
            onCheckedChange = onToggleReminders,
            colors = themedSwitchColors
          )
        }

        Text(
          text = stringResource(R.string.reels_khatmah_disclaimer),
          fontSize = 10.5.sp,
          lineHeight = 14.sp,
          color = palette.textSecondary.copy(alpha = 0.85f)
        )
      }
    }
  }
}

@Composable
internal fun PrayerCityPickerDialog(
  currentCity: String,
  palette: ReelsUiPalette,
  onSelectCity: (PrayerCityPreset) -> Unit,
  onDismiss: () -> Unit
) {
  var query by remember { mutableStateOf("") }
  val filtered = remember(query) {
    val q = query.trim()
    if (q.isEmpty()) {
      ReelsPrayerTimeCalculator.CITY_PRESETS
    } else {
      ReelsPrayerTimeCalculator.CITY_PRESETS.filter {
        it.name.contains(q, ignoreCase = true) || it.country.contains(q, ignoreCase = true)
      }
    }
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = palette.cardSurface,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 520.dp)
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(R.string.reels_khatmah_choose_city),
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          singleLine = true,
          placeholder = {
            Text(stringResource(R.string.reels_khatmah_search_city_hint), color = palette.textSecondary, fontSize = 13.sp)
          },
          leadingIcon = {
            Icon(Icons.Filled.Search, contentDescription = null, tint = palette.iconNeutral, modifier = Modifier.size(18.dp))
          },
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.activeBorder,
            unfocusedBorderColor = palette.cardStroke,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false),
          contentPadding = PaddingValues(vertical = 2.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(filtered, key = { it.id }) { preset ->
            val selected = preset.name.equals(currentCity, ignoreCase = true)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) palette.accentFill else palette.surfaceElevated,
              border = BorderStroke(0.8.dp, if (selected) palette.activeBorder else palette.cardStroke),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelectCity(preset) }
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = preset.name,
                    color = if (selected) palette.onAccentFill else palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                  Text(
                    text = preset.country,
                    color = if (selected) palette.onAccentFill.copy(alpha = 0.78f) else palette.textSecondary,
                    fontSize = 11.5.sp
                  )
                }
                if (selected) {
                  Icon(Icons.Filled.Check, contentDescription = null, tint = palette.onAccentFill, modifier = Modifier.size(16.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun PrayerMethodPickerDialog(
  selected: PrayerCalcMethod,
  palette: ReelsUiPalette,
  onSelect: (PrayerCalcMethod) -> Unit,
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = palette.cardSurface,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 500.dp)
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(R.string.reels_khatmah_calc_method_label),
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(PrayerCalcMethod.entries, key = { it.key }) { method ->
            val active = method == selected
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (active) palette.accentFill else palette.surfaceElevated,
              border = BorderStroke(0.8.dp, if (active) palette.activeBorder else palette.cardStroke),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelect(method) }
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = method.displayName,
                  color = if (active) palette.onAccentFill else palette.textPrimary,
                  fontSize = 13.sp,
                  fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                  modifier = Modifier.weight(1f)
                )
                if (active) {
                  Icon(Icons.Filled.Check, contentDescription = null, tint = palette.onAccentFill, modifier = Modifier.size(16.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun KhatmahPlansTabContent(
  plans: List<SavedKhatmahPlan>,
  activePlanId: String,
  activeIsPaused: Boolean,
  palette: ReelsUiPalette,
  onSwitchPlan: (SavedKhatmahPlan) -> Unit,
  onPauseActivePlan: () -> Unit,
  onDeletePlan: (SavedKhatmahPlan) -> Unit,
  onCreateNewPlan: () -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      text = stringResource(R.string.reels_khatmah_plans_subtitle),
      fontSize = 12.sp,
      lineHeight = 16.5.sp,
      color = palette.textSecondary
    )

    if (plans.isEmpty()) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
        border = BorderStroke(0.8.dp, palette.cardStroke),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = stringResource(R.string.reels_khatmah_plans_empty),
          color = palette.textSecondary,
          fontSize = 13.sp,
          modifier = Modifier.padding(16.dp)
        )
      }
    } else {
      plans.forEach { plan ->
        val isPinnedActive = plan.id == activePlanId && !activeIsPaused && !plan.isPaused
        val juz = remember(plan.currentPage) {
          ReelsQuranRepository.quranInfo.getJuzForDisplayFromPage(
            plan.currentPage.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
          )
        }
        val completedPages = if (plan.dayCompletedAll && plan.justCompletedKhatmah) {
          ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES
        } else {
          (plan.currentPage - 1).coerceIn(0, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES)
        }
        val progressFraction = (completedPages.toFloat() / ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES.toFloat())
          .coerceIn(0f, 1f)
        val paceLabel = when (plan.pace) {
          KhatmahPace.MONTHLY_30 -> stringResource(R.string.reels_khatmah_pace_monthly_title)
          KhatmahPace.STEADY_60 -> stringResource(R.string.reels_khatmah_pace_steady_title)
          KhatmahPace.YEAR_ROUND_120 -> stringResource(R.string.reels_khatmah_pace_year_title)
          KhatmahPace.TWO_PAGES_DAILY -> stringResource(R.string.reels_khatmah_pace_two_title)
          KhatmahPace.ONE_PAGE_DAILY -> stringResource(R.string.reels_khatmah_pace_one_title)
          KhatmahPace.TARGET_DATE -> stringResource(R.string.reels_khatmah_pace_target_title)
        }
        val styleLabel = when (plan.scheduleStyle) {
          KhatmahScheduleStyle.FIVE_SALAH -> stringResource(R.string.reels_khatmah_style_five_salah)
          KhatmahScheduleStyle.SINGLE_DAILY -> stringResource(R.string.reels_khatmah_style_single_daily)
        }
        val statusLabel = when {
          isPinnedActive -> stringResource(R.string.reels_khatmah_plan_active_badge)
          plan.completedKhatmahCount > 0 && plan.justCompletedKhatmah ->
            stringResource(R.string.reels_khatmah_plan_completed_badge)
          else -> stringResource(R.string.reels_khatmah_plan_paused_badge)
        }
        val statusColor = when {
          isPinnedActive -> palette.emeraldAccent
          plan.completedKhatmahCount > 0 && plan.justCompletedKhatmah ->
            if (palette.isDark) Color(0xFFD2B57B) else Color(0xFF9C6E1F)
          else -> palette.textSecondary
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
          border = BorderStroke(
            if (isPinnedActive) 1.2.dp else 0.8.dp,
            if (isPinnedActive) palette.activeBorder else palette.cardStroke
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = plan.name,
                  color = palette.textPrimary,
                  fontSize = 14.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "$paceLabel · $styleLabel · " + stringResource(
                    R.string.reels_khatmah_card_juz_page,
                    juz,
                    plan.currentPage,
                    ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES
                  ),
                  color = palette.textSecondary,
                  fontSize = 11.5.sp
                )
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = statusColor.copy(alpha = 0.14f)
              ) {
                Text(
                  text = statusLabel,
                  color = statusColor,
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
              }
            }

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (palette.isDark) palette.surfaceElevated else palette.cardSurface)
            ) {
              if (progressFraction > 0f) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(progressFraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.sliderTrackActive)
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (!isPinnedActive) {
                Surface(
                  shape = RoundedCornerShape(9.dp),
                  color = palette.accentFill,
                  modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onSwitchPlan(plan) }
                ) {
                  Text(
                    text = stringResource(R.string.reels_khatmah_plan_set_active),
                    color = palette.onAccentFill,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                  )
                }
              } else {
                Surface(
                  shape = RoundedCornerShape(9.dp),
                  color = if (palette.isDark) palette.surfaceElevated else palette.cardSurface,
                  border = BorderStroke(0.8.dp, palette.cardStroke),
                  modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onPauseActivePlan() }
                ) {
                  Text(
                    text = stringResource(R.string.reels_khatmah_pause_plan),
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                  )
                }
              }

              Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (palette.isDark) palette.surfaceElevated else palette.cardSurface,
                border = BorderStroke(0.8.dp, palette.cardStroke),
                modifier = Modifier
                  .clip(RoundedCornerShape(9.dp))
                  .clickable { onDeletePlan(plan) }
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.reels_khatmah_plan_delete),
                    tint = Color(0xFFE05A5A),
                    modifier = Modifier.size(14.dp)
                  )
                  Text(
                    text = stringResource(R.string.reels_khatmah_plan_delete),
                    color = Color(0xFFE05A5A),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }
            }
          }
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = palette.accentFill,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable { onCreateNewPlan() }
    ) {
      Text(
        text = stringResource(R.string.reels_khatmah_new_plan_btn),
        color = palette.onAccentFill,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 12.dp)
      )
    }
  }
}

/**
 * Gentle paces after each Salah: pick which Salah(s) to read 1 page after. Tap a Salah to add or
 * remove it; the choice is saved once the count matches pages a day. Tapping another Salah when the
 * count is full swaps out the one picked longest ago (a plain choice for 1 page a day).
 */
@Composable
internal fun GentleSalahSection(
  pace: KhatmahPace,
  selected: List<PrayerSlot>,
  palette: ReelsUiPalette,
  onChange: (List<PrayerSlot>) -> Unit
) {
  val context = LocalContext.current
  // Picks in tap order while choosing; null shows [selected].
  var picks by remember(pace, selected) { mutableStateOf<List<PrayerSlot>?>(null) }
  val current = picks ?: selected
  val needed = pace.pagesPerDay
  val missing = needed - current.size
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = when {
        missing > 0 -> stringResource(R.string.reels_khatmah_gentle_salah_pick_more, missing)
        needed == 1 -> stringResource(R.string.reels_khatmah_gentle_salah_one)
        else -> stringResource(R.string.reels_khatmah_gentle_salah_many, needed)
      },
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
      border = BorderStroke(0.8.dp, palette.cardStroke)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        PrayerSlot.entries.forEach { slot ->
          val on = slot in current
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (on) palette.accentFill else Color.Transparent,
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .clickable {
                val next = current.toMutableList()
                if (on) {
                  if (needed == 1) return@clickable // 1 page: always one Salah; tap another to switch
                  next.remove(slot)
                } else {
                  if (next.size >= needed) next.removeAt(0)
                  next += slot
                }
                if (next.size == needed) {
                  picks = null
                  onChange(next)
                } else {
                  picks = next
                }
              }
          ) {
            Text(
              text = khatmahSlotLabel(context, slot),
              color = if (on) palette.onAccentFill else palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              maxLines = 1,
              modifier = Modifier.padding(vertical = 9.dp)
            )
          }
        }
      }
    }
  }
}

/** "Read After": the single daily block follows a Salah (after its Iqamah) or a set time. */
@Composable
private fun DailyAnchorSection(
  state: KhatmahPlanState,
  palette: ReelsUiPalette,
  onChanged: () -> Unit
) {
  val context = LocalContext.current
  var showTimePicker by remember { mutableStateOf(false) }
  val options: List<PrayerSlot?> = PrayerSlot.entries + listOf(null)
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.reels_khatmah_read_after),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
      border = BorderStroke(0.8.dp, palette.cardStroke)
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.chunked(3).forEach { row ->
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { slot ->
              val selected = state.dailyAnchor == slot
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) palette.accentFill else Color.Transparent,
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    ReelsKhatmahStore.updateDailyAnchor(context, slot)
                    onChanged()
                  }
              ) {
                Text(
                  text = if (slot == null) stringResource(R.string.reels_khatmah_set_time) else khatmahSlotLabel(context, slot),
                  color = if (selected) palette.onAccentFill else palette.textPrimary,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center,
                  maxLines = 1,
                  modifier = Modifier.padding(vertical = 9.dp)
                )
              }
            }
          }
        }
      }
    }
    if (state.dailyAnchor == null) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
        border = BorderStroke(0.8.dp, palette.cardStroke),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .clickable { showTimePicker = true }
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stringResource(R.string.reels_khatmah_daily_reminder_time),
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
          )
          Text(
            text = ReelsPrayerTimeCalculator.formatMinutes12h(state.dailyReminderHour * 60 + state.dailyReminderMinute),
            color = palette.emeraldAccent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
  if (showTimePicker) {
    ReelsTimePickerDialog(
      title = stringResource(R.string.reels_khatmah_daily_reminder_time),
      initialHour = state.dailyReminderHour,
      initialMinute = state.dailyReminderMinute,
      palette = palette,
      onDismiss = { showTimePicker = false },
      onSet = { hour, minute ->
        ReelsKhatmahStore.updateDailyReminderTime(context, hour, minute)
        showTimePicker = false
        onChanged()
      }
    )
  }
}
