package com.hisnulmuslimdua.reels

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The Recitations card on Today: every recitation routine in one place, to play any time (Ruqyah
 * and My routines only live here). Tapping a row opens its settings; Play starts it. iOS: VQRecitationsCard.
 */
@Composable
internal fun RecitationsHomeCard(
  palette: ReelsUiPalette,
  nightRevision: Int,
  onPlayNight: () -> Unit,
  onOpenNight: () -> Unit,
  onPlayProtection: () -> Unit,
  onOpenProtection: () -> Unit,
  onPlayRuqyah: () -> Unit,
  onOpenRuqyah: () -> Unit,
  onPlayCustom: (String) -> Unit,
  /** null: a new routine. */
  onOpenCustom: (String?) -> Unit
) {
  val context = LocalContext.current
  val protectionRevision by ReelsProtection.revision.collectAsState()
  val ruqyahRevision by ReelsRuqyah.revision.collectAsState()
  val nightItems = remember(nightRevision) { ReelsNightRecitation.getSelectedItems(context) }
  val protectionItems = remember(protectionRevision) { ReelsProtection.getSelectedItems(context) }
  val ruqyahEntries = remember(ruqyahRevision) { ReelsRuqyah.getEntries(context) }
  val customRevision by ReelsCustomRoutines.revision.collectAsState()
  val customRoutines = remember(customRevision) { ReelsCustomRoutines.getAll(context) }

  fun count(n: Int) = context.resources.getQuantityString(R.plurals.reels_recitation_count, n, n)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.background)
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = palette.cardSurface,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(bottom = 4.dp)) {
        Row(
          modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Filled.MenuBook, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(16.dp))
          Text(
            text = stringResource(R.string.reels_recitations_label).uppercase(),
            color = palette.goldAccent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
          )
        }
        RecitationsRow(
          icon = Icons.Filled.Bedtime,
          title = stringResource(R.string.reels_night_card_label),
          subtitle = "${count(nightItems.size)} · ~${ReelsNightRecitation.totalApproxMinutes(nightItems)} min",
          palette = palette,
          onOpen = onOpenNight,
          onPlay = onPlayNight
        )
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp, modifier = Modifier.padding(start = 58.dp))
        RecitationsRow(
          icon = ProtectionPeriod.MORNING.icon,
          title = stringResource(R.string.reels_protection_sheet_title),
          subtitle = stringResource(
            R.string.reels_recitations_protection_subtitle,
            protectionItems.joinToString(" & ") {
              context.getString(if (it == ProtectionItem.AYAT_AL_KURSI) R.string.reels_night_item_kursi else R.string.reels_ruqyah_the_quls)
            },
            ReelsProtection.totalApproxMinutes(protectionItems)
          ),
          palette = palette,
          onOpen = onOpenProtection,
          onPlay = onPlayProtection
        )
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp, modifier = Modifier.padding(start = 58.dp))
        RecitationsRow(
          icon = ReelsRuqyah.routine(context, ruqyahEntries).icon,
          title = stringResource(R.string.reels_ruqyah_title),
          subtitle = stringResource(
            R.string.reels_recitations_ruqyah_subtitle,
            count(ruqyahEntries.size),
            ReelsRuqyah.totalMinutes(ruqyahEntries)
          ),
          palette = palette,
          onOpen = onOpenRuqyah,
          onPlay = onPlayRuqyah
        )
        customRoutines.forEach { routine ->
          HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp, modifier = Modifier.padding(start = 58.dp))
          RecitationsRow(
            icon = Icons.AutoMirrored.Filled.ListAlt,
            title = routine.name,
            subtitle = stringResource(R.string.reels_recitations_custom_subtitle, count(routine.items.size), routine.minutes),
            palette = palette,
            onOpen = { onOpenCustom(routine.id) },
            onPlay = { onPlayCustom(routine.id) }
          )
        }
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp, modifier = Modifier.padding(start = 58.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenCustom(null) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Box(
            modifier = Modifier
              .size(32.dp)
              .background(palette.goldAccent.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(18.dp))
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.reels_routine_new_row), color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.reels_routine_new_row_subtitle), color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

@Composable
private fun RecitationsRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  palette: ReelsUiPalette,
  onOpen: () -> Unit,
  onPlay: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      modifier = Modifier
        .weight(1f)
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onOpen)
        .padding(vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(32.dp)
          .background(palette.goldAccent.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(17.dp))
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    IconButton(
      onClick = onPlay,
      modifier = Modifier
        .size(34.dp)
        .background(palette.accentFill, CircleShape)
    ) {
      Icon(
        Icons.Filled.PlayArrow,
        contentDescription = stringResource(R.string.reels_recitations_play_cd, title),
        tint = palette.onAccentFill,
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

/** Choose ayat, how many times, what follows each, and the order. iOS: VQRuqyahSheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuqyahSheet(palette: ReelsUiPalette, onRecite: () -> Unit, onDismiss: () -> Unit) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var entries by remember { mutableStateOf(ReelsRuqyah.getEntries(context)) }
  var expandedKey by remember { mutableStateOf<String?>(null) }

  fun save(next: List<RuqyahEntry>) {
    entries = next
    ReelsRuqyah.setEntries(context, next)
  }

  fun update(entry: RuqyahEntry, transform: (RuqyahEntry) -> RuqyahEntry) =
    save(entries.map { if (it.ayat == entry.ayat) transform(it) else it })

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.cardSurface,
    contentColor = palette.textPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = stringResource(R.string.reels_ruqyah_title),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary,
          modifier = Modifier.weight(1f)
        )
        Button(
          onClick = onRecite,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill)
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Text(
            text = stringResource(R.string.reels_ruqyah_recite_fmt, ReelsRuqyah.totalMinutes(entries)),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp)
          )
        }
      }
      Text(
        text = stringResource(R.string.reels_ruqyah_intro),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = palette.textSecondary
      )

      HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
      Text(
        text = stringResource(R.string.reels_ruqyah_yours),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textSecondary
      )
      entries.forEachIndexed { index, entry ->
        val expanded = expandedKey == entry.ayat.key
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, if (expanded) palette.activeBorder else palette.cardStroke)
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { expandedKey = if (expanded) null else entry.ayat.key }
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(entry.ayat.title(context), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                Text(
                  text = stringResource(
                    if (entry.pause == RuqyahPause.NONE) R.string.reels_ruqyah_summary_straight else R.string.reels_ruqyah_summary_after,
                    entry.repeats,
                    stringResource(entry.pause.labelRes).lowercase(),
                    ReelsRuqyah.minutes(entry)
                  ),
                  fontSize = 12.sp,
                  color = palette.textSecondary
                )
              }
              IconButton(enabled = index > 0, onClick = {
                save(entries.toMutableList().apply { add(index - 1, removeAt(index)) })
              }) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.reels_ruqyah_move_up), tint = palette.iconNeutral)
              }
              IconButton(enabled = index < entries.lastIndex, onClick = {
                save(entries.toMutableList().apply { add(index + 1, removeAt(index)) })
              }) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.reels_ruqyah_move_down), tint = palette.iconNeutral)
              }
            }
            if (expanded) {
              Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Text(stringResource(entry.ayat.referenceRes), fontSize = 11.sp, lineHeight = 14.sp, color = palette.textSecondary)
                Text(stringResource(R.string.reels_ruqyah_times), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  RecitationItem.REPEAT_OPTIONS.forEach { times ->
                    RuqyahChip("×$times", entry.repeats == times, palette) { update(entry) { it.copy(repeats = times) } }
                  }
                }
                Text(stringResource(R.string.reels_ruqyah_after_each), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  RuqyahPause.entries.forEach { pause ->
                    RuqyahChip(stringResource(pause.labelRes), entry.pause == pause, palette) { update(entry) { it.copy(pause = pause) } }
                  }
                }
                Text(stringResource(R.string.reels_ruqyah_odd_note), fontSize = 11.sp, lineHeight = 14.sp, color = palette.textSecondary)
                TextButton(onClick = {
                  if (entries.size <= 1) {
                    Toast.makeText(context, R.string.reels_night_sheet_min_one, Toast.LENGTH_SHORT).show()
                  } else {
                    expandedKey = null
                    save(entries.filterNot { it.ayat == entry.ayat })
                  }
                }) {
                  Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                  Text(stringResource(R.string.reels_ruqyah_remove), color = palette.textSecondary, modifier = Modifier.padding(start = 4.dp))
                }
              }
            }
          }
        }
      }

      val available = RuqyahAyat.entries.filter { ayat -> entries.none { it.ayat == ayat } }
      if (available.isNotEmpty()) {
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        Text(
          text = stringResource(R.string.reels_ruqyah_add),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        available.forEach { ayat ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .clickable { save(entries + RuqyahEntry(ayat, 1, RuqyahPause.BLOW)) }
              .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(Icons.Filled.AddCircle, contentDescription = null, tint = palette.accentFill, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(ayat.title(context), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
              Text(stringResource(ayat.referenceRes), fontSize = 11.sp, lineHeight = 14.sp, color = palette.textSecondary)
            }
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        if (entries != ReelsRuqyah.defaultEntries) {
          TextButton(onClick = {
            ReelsRuqyah.reset(context)
            entries = ReelsRuqyah.getEntries(context)
          }) {
            Text(stringResource(R.string.reels_ruqyah_reset), color = palette.textSecondary)
          }
        }
        Button(
          onClick = onDismiss,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill)
        ) {
          Text(text = stringResource(R.string.reels_night_sheet_done), fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun RuqyahChip(label: String, selected: Boolean, palette: ReelsUiPalette, onClick: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) palette.accentFill else palette.badgeBg,
    border = BorderStroke(1.dp, if (selected) palette.activeBorder else palette.cardStroke),
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
  ) {
    Text(
      text = label,
      color = if (selected) palette.onAccentFill else palette.textPrimary,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
    )
  }
}
