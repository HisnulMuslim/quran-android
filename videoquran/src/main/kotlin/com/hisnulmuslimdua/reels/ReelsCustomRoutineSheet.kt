package com.hisnulmuslimdua.reels

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * New routine ([routineId] null) or edit one of My routines. Changes are kept until Save.
 * iOS: VQCustomRoutineSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomRoutineSheet(
  palette: ReelsUiPalette,
  routineId: String?,
  onRecite: (String) -> Unit,
  onPracticeHifz: (ReelsHifzRequest.Range) -> Unit,
  onDismiss: () -> Unit,
  /** A full page (Recitations, Today) rather than a sheet (over Video Mode). */
  asPage: Boolean = false
) {
  val context = LocalContext.current
  val surahs = remember { ReelsQuranRepository.loadSurahList(context) }
  val existing = remember(routineId) { routineId?.let { ReelsCustomRoutines.get(context, it) } }
  val isNew = existing == null
  var draft by remember(routineId) { mutableStateOf(existing ?: ReelsCustomRoutines.newRoutine()) }
  var expandedId by remember { mutableStateOf<String?>(null) }
  var confirmDelete by remember { mutableStateOf(false) }
  var addSura by remember { mutableIntStateOf(67) }
  var addFrom by remember { mutableIntStateOf(1) }
  var addTo by remember { mutableIntStateOf(30) }
  var surahMenu by remember { mutableStateOf(false) }

  val canSave = draft.name.isNotBlank() && draft.items.isNotEmpty()
  fun surahName(sura: Int) = surahs.firstOrNull { it.number == sura }?.name ?: "Surah $sura"
  val addCount = surahs.firstOrNull { it.number == addSura }?.ayahCount ?: 1
  fun commit() = ReelsCustomRoutines.save(context, draft)
  fun setItems(items: List<CustomItem>) { draft = draft.copy(items = items) }
  fun update(item: CustomItem, transform: (CustomItem) -> CustomItem) =
    setItems(draft.items.map { if (it.id == item.id) transform(it) else it })

  RecitationSheetOrPage(asPage = asPage, palette = palette, onDismiss = onDismiss) {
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
          text = stringResource(if (isNew) R.string.reels_routine_new_title else R.string.reels_routine_edit_title),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary,
          modifier = Modifier.weight(1f)
        )
        TextButton(enabled = canSave, onClick = {
          commit()
          onDismiss()
        }) {
          Text(stringResource(R.string.reels_routine_save), fontWeight = FontWeight.Bold, color = if (canSave) palette.accentFill else palette.textSecondary)
        }
      }

      OutlinedTextField(
        value = draft.name,
        onValueChange = { draft = draft.copy(name = it.take(40)) },
        singleLine = true,
        placeholder = { Text(stringResource(R.string.reels_routine_name_hint), color = palette.textSecondary) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        colors = OutlinedTextFieldDefaults.colors(
          focusedTextColor = palette.textPrimary,
          unfocusedTextColor = palette.textPrimary,
          focusedBorderColor = palette.activeBorder,
          unfocusedBorderColor = palette.cardStroke,
          cursorColor = palette.accentFill
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
      )
      NightSwitchRow(
        title = stringResource(R.string.reels_routine_show_in_card),
        subtitle = stringResource(R.string.reels_routine_show_in_card_desc),
        checked = draft.showInCard,
        palette = palette,
        onCheckedChange = { draft = draft.copy(showInCard = it) }
      )

      if (isNew && draft.items.isEmpty()) {
        SectionLabel(stringResource(R.string.reels_routine_start_from), palette)
        RoutineTemplate.entries.forEach { template ->
          val title = stringResource(template.titleRes)
          val prefix = stringResource(R.string.reels_routine_my_prefix)
          ActionRow(
            icon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = palette.accentFill, modifier = Modifier.size(20.dp)) },
            title = stringResource(R.string.reels_routine_copy_fmt, title),
            palette = palette
          ) {
            draft = draft.copy(
              name = draft.name.ifBlank { "$prefix $title" },
              items = template.items(context),
              overWater = if (template == RoutineTemplate.RUQYAH) ReelsRuqyah.overWater(context) else draft.overWater,
              blowSeconds = if (template == RoutineTemplate.RUQYAH) ReelsRuqyah.blowSeconds(context) else draft.blowSeconds
            )
          }
        }
        Text(stringResource(R.string.reels_routine_or_add), fontSize = 12.sp, color = palette.textSecondary)
      }

      if (draft.items.isNotEmpty()) {
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        SectionLabel(stringResource(R.string.reels_routine_items_fmt, draft.minutes), palette)
        draft.items.forEachIndexed { index, item ->
          val expanded = expandedId == item.id
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, if (expanded) palette.activeBorder else palette.cardStroke)
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { expandedId = if (expanded) null else item.id }
                  .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                  Text(
                    text = stringResource(
                      if (item.pause == RuqyahPause.NONE) R.string.reels_ruqyah_summary_straight else R.string.reels_ruqyah_summary_after,
                      item.repeats,
                      stringResource(item.pause.labelRes(draft.overWater)).lowercase(),
                      draft.minutes(item)
                    ),
                    fontSize = 12.sp,
                    color = palette.textSecondary
                  )
                }
                IconButton(enabled = index > 0, onClick = {
                  setItems(draft.items.toMutableList().apply { add(index - 1, removeAt(index)) })
                }) {
                  Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.reels_ruqyah_move_up), tint = palette.iconNeutral)
                }
                IconButton(enabled = index < draft.items.lastIndex, onClick = {
                  setItems(draft.items.toMutableList().apply { add(index + 1, removeAt(index)) })
                }) {
                  Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.reels_ruqyah_move_down), tint = palette.iconNeutral)
                }
              }
              if (expanded) {
                Column(
                  modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  SectionLabel(stringResource(R.string.reels_ruqyah_times), palette)
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecitationItem.REPEAT_OPTIONS.forEach { times ->
                      RoutineChip("×$times", item.repeats == times, palette) { update(item) { it.copy(repeats = times) } }
                    }
                  }
                  SectionLabel(stringResource(R.string.reels_ruqyah_after_each), palette)
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RuqyahPause.entries.forEach { pause ->
                      RoutineChip(stringResource(pause.labelRes(draft.overWater)), item.pause == pause, palette) { update(item) { it.copy(pause = pause) } }
                    }
                  }
                  Text(stringResource(R.string.reels_ruqyah_odd_note), fontSize = 11.sp, lineHeight = 14.sp, color = palette.textSecondary)
                  Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                      // Leaving for the reader closes this sheet: keep what was set.
                      if (canSave) commit()
                      val first = item.segments.first()
                      onPracticeHifz(ReelsHifzRequest.Range(first.sura, first.startAyah, first.endAyah))
                    }) {
                      Icon(Icons.Filled.Psychology, contentDescription = null, tint = palette.accentFill, modifier = Modifier.size(18.dp))
                      Text(stringResource(R.string.reels_routine_practice_hifz), color = palette.accentFill, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
                    }
                    Box(modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                      if (draft.items.size <= 1 && !isNew) {
                        Toast.makeText(context, R.string.reels_night_sheet_min_one, Toast.LENGTH_SHORT).show()
                      } else {
                        expandedId = null
                        setItems(draft.items.filterNot { it.id == item.id })
                      }
                    }) {
                      Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                      Text(stringResource(R.string.reels_routine_remove), color = palette.textSecondary, modifier = Modifier.padding(start = 4.dp))
                    }
                  }
                }
              }
            }
          }
        }
      }

      if (draft.hasBlow) {
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        BlowSettings(
          overWater = draft.overWater,
          blowSeconds = draft.blowSeconds,
          palette = palette,
          onOverWater = { water ->
            draft = draft.copy(
              overWater = water,
              blowSeconds = ReelsRuqyah.blowSeconds(draft.blowSeconds, switchingFrom = draft.overWater, to = water)
            )
          },
          onBlowSeconds = { draft = draft.copy(blowSeconds = it) }
        )
      }

      HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
      SectionLabel(stringResource(R.string.reels_routine_add_range), palette)
      Box {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { surahMenu = true }
            .padding(vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(stringResource(R.string.reels_routine_surah), fontSize = 14.sp, color = palette.textPrimary, modifier = Modifier.weight(1f))
          Text("$addSura. ${surahName(addSura)}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.accentFill)
          Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = palette.accentFill)
        }
        DropdownMenu(
          expanded = surahMenu,
          onDismissRequest = { surahMenu = false },
          modifier = Modifier.heightIn(max = 360.dp)
        ) {
          surahs.forEach { surah ->
            DropdownMenuItem(
              text = { Text("${surah.number}. ${surah.name}") },
              onClick = {
                surahMenu = false
                addSura = surah.number
                addFrom = 1
                addTo = surah.ayahCount
              }
            )
          }
        }
      }
      AyahStepper(stringResource(R.string.reels_routine_from), addFrom, 1..addCount, palette) {
        addFrom = it
        if (addTo < it) addTo = it
      }
      AyahStepper(stringResource(R.string.reels_routine_to), addTo, addFrom..addCount, palette) { addTo = it }
      ActionRow(
        icon = { Icon(Icons.Filled.AddCircle, contentDescription = null, tint = palette.accentFill, modifier = Modifier.size(22.dp)) },
        title = stringResource(R.string.reels_routine_add_fmt, CustomItem.title(surahName(addSura), addFrom, addTo)),
        palette = palette
      ) {
        setItems(draft.items + CustomItem.range(surahName(addSura), addSura, addFrom, addTo))
      }

      if (canSave) {
        Button(
          onClick = {
            commit()
            onRecite(draft.id)
          },
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Text(
            text = stringResource(R.string.reels_routine_save_recite_fmt, draft.minutes),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp)
          )
        }
      }

      if (!isNew) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          val copySuffix = stringResource(R.string.reels_routine_copy_suffix)
          TextButton(onClick = {
            if (canSave) commit()
            ReelsCustomRoutines.duplicate(context, draft.id, copySuffix)
            Toast.makeText(context, R.string.reels_routine_duplicated, Toast.LENGTH_SHORT).show()
            onDismiss()
          }) {
            Text(stringResource(R.string.reels_routine_duplicate), color = palette.textSecondary)
          }
          TextButton(onClick = { confirmDelete = true }) {
            Text(stringResource(R.string.reels_routine_delete), color = palette.textSecondary)
          }
        }
      }
    }
  }

  if (confirmDelete) {
    AlertDialog(
      onDismissRequest = { confirmDelete = false },
      title = { Text(stringResource(R.string.reels_routine_delete_confirm_fmt, draft.name.trim())) },
      confirmButton = {
        TextButton(onClick = {
          confirmDelete = false
          ReelsCustomRoutines.delete(context, draft.id)
          onDismiss()
        }) { Text(stringResource(R.string.reels_routine_delete)) }
      },
      dismissButton = {
        TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) }
      }
    )
  }
}

@Composable
private fun SectionLabel(text: String, palette: ReelsUiPalette) {
  Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
}

@Composable
private fun ActionRow(icon: @Composable () -> Unit, title: String, palette: ReelsUiPalette, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    icon()
    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
  }
}

@Composable
private fun AyahStepper(label: String, value: Int, range: IntRange, palette: ReelsUiPalette, onChange: (Int) -> Unit) {
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, fontSize = 14.sp, color = palette.textPrimary, modifier = Modifier.weight(1f))
    IconButton(enabled = value > range.first, onClick = { onChange((value - 1).coerceIn(range)) }) {
      Icon(Icons.Filled.Remove, contentDescription = null, tint = palette.iconNeutral)
    }
    Text("$value", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    IconButton(enabled = value < range.last, onClick = { onChange((value + 1).coerceIn(range)) }) {
      Icon(Icons.Filled.Add, contentDescription = null, tint = palette.iconNeutral)
    }
  }
}

@Composable
private fun RoutineChip(label: String, selected: Boolean, palette: ReelsUiPalette, onClick: () -> Unit) {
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
