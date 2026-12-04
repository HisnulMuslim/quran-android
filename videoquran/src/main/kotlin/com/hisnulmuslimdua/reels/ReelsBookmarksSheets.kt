package com.hisnulmuslimdua.reels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun resolveTagAccentColor(colorKey: String, palette: ReelsUiPalette): Color {
  return when (colorKey) {
    "emerald" -> if (palette.isDark) Color(0xFF3E8E72) else Color(0xFF0E4A38)
    "gold" -> if (palette.isDark) Color(0xFFC9A66B) else Color(0xFFA67822)
    "teal" -> if (palette.isDark) Color(0xFF56A99F) else Color(0xFF00897B)
    "rose" -> if (palette.isDark) Color(0xFFC97887) else Color(0xFFC25E70)
    else -> if (palette.isDark) Color(0xFF8396A6) else Color(0xFF5C6F7E)
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReelsTagPickerSheet(
  sura: Int,
  startAyah: Int,
  endAyah: Int,
  surahName: String,
  onDismiss: () -> Unit,
  onSaved: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val snapshot by ReelsBookmarksStore.observe(context).collectAsState()
  val normStart = minOf(startAyah, endAyah).coerceAtLeast(1)
  val normEnd = maxOf(startAyah, endAyah).coerceAtLeast(normStart)
  val existing = remember(snapshot, sura, normStart, normEnd) {
    snapshot.items.firstOrNull {
      it.sura == sura && it.startAyah == normStart && it.endAyah == normEnd
    }
  }

  val selectedTagIds = remember(existing?.id, sura, normStart, normEnd) {
    mutableStateListOf<String>().apply {
      addAll(existing?.tagIds?.ifEmpty { listOf(ReelsBookmarksStore.TAG_READ_LATER) }
        ?: listOf(ReelsBookmarksStore.TAG_READ_LATER))
    }
  }
  var isSoftDefaultReadLater by remember(existing?.id, sura, normStart, normEnd) {
    mutableStateOf(existing == null)
  }
  var noteText by remember(existing?.id, sura, normStart, normEnd) {
    mutableStateOf(existing?.note.orEmpty())
  }
  var showAddCustomField by remember { mutableStateOf(false) }
  var customTagInput by remember { mutableStateOf("") }
  val colorKeys = remember { listOf("emerald", "gold", "teal", "rose", "slate") }
  var newTagColorKey by remember { mutableStateOf("emerald") }
  var duplicateTagError by remember { mutableStateOf(false) }

  val refLabel = if (normEnd > normStart) "$sura:$normStart-$normEnd" else "$sura:$normStart"
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
        .padding(horizontal = 18.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Bookmark,
          contentDescription = null,
          tint = palette.goldAccent,
          modifier = Modifier.size(20.dp)
        )
        Column {
          Text(
            text = stringResource(R.string.reels_saved_tags_entry),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          Text(
            text = "$surahName • $refLabel",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textSecondary
          )
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        snapshot.tags.forEach { tag ->
          val isSelected = tag.id in selectedTagIds
          val accent = resolveTagAccentColor(tag.colorKey, palette)
          val selectedBg = if (palette.isDark) accent.copy(alpha = 0.24f) else accent
          val selectedContent = if (palette.isDark) palette.textPrimary else Color.White
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isSelected) selectedBg else palette.surfaceElevated,
            border = BorderStroke(
              width = if (isSelected) 1.2.dp else 1.dp,
              color = if (isSelected) accent.copy(alpha = if (palette.isDark) 0.75f else 1f) else palette.cardStroke
            ),
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .clickable {
                if (isSelected) {
                  if (selectedTagIds.size > 1) {
                    selectedTagIds.remove(tag.id)
                  }
                } else {
                  if (isSoftDefaultReadLater && tag.id != ReelsBookmarksStore.TAG_READ_LATER) {
                    selectedTagIds.clear()
                  }
                  selectedTagIds.add(tag.id)
                }
                isSoftDefaultReadLater = false
              }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              if (isSelected) {
                Icon(
                  Icons.Filled.Check,
                  contentDescription = null,
                  tint = if (palette.isDark) accent else Color.White,
                  modifier = Modifier.size(14.dp)
                )
              }
              Text(
                text = tag.name,
                color = if (isSelected) selectedContent else palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
              )
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(999.dp),
          color = palette.badgeBg,
          border = BorderStroke(1.dp, palette.cardStroke),
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable { showAddCustomField = !showAddCustomField }
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              Icons.Filled.Add,
              contentDescription = null,
              tint = palette.goldAccent,
              modifier = Modifier.size(14.dp)
            )
            Text(
              text = stringResource(R.string.reels_saved_tags_new_tag),
              color = palette.badgeText,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      if (showAddCustomField) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedTextField(
              value = customTagInput,
              onValueChange = {
                customTagInput = it.take(ReelsBookmarksStore.MAX_TAG_NAME_LENGTH)
                duplicateTagError = false
              },
              placeholder = { Text(stringResource(R.string.reels_saved_tags_new_tag_hint), fontSize = 13.sp) },
              singleLine = true,
              isError = duplicateTagError,
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.emeraldAccent,
                unfocusedBorderColor = palette.cardStroke,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
              ),
              modifier = Modifier.weight(1f)
            )
            Button(
              enabled = customTagInput.trim().isNotEmpty(),
              onClick = {
                val created = ReelsBookmarksStore.createCustomTag(
                  context = context,
                  name = customTagInput,
                  colorKey = newTagColorKey
                )
                if (created != null) {
                  if (isSoftDefaultReadLater) {
                    selectedTagIds.clear()
                  }
                  isSoftDefaultReadLater = false
                  selectedTagIds.add(created.id)
                  customTagInput = ""
                  duplicateTagError = false
                  showAddCustomField = false
                } else {
                  duplicateTagError = true
                }
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.accentFill,
                contentColor = palette.onAccentFill
              )
            ) {
              Text(stringResource(R.string.reels_saved_tags_add_tag))
            }
          }
          if (duplicateTagError) {
            Text(
              text = stringResource(R.string.reels_saved_tags_duplicate_error),
              color = Color(0xFFD9534F),
              fontSize = 11.5.sp
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = stringResource(R.string.reels_saved_tags_color_label),
              fontSize = 11.5.sp,
              color = palette.textSecondary
            )
            colorKeys.forEach { key ->
              val accent = resolveTagAccentColor(key, palette)
              val selected = newTagColorKey == key
              Surface(
                shape = CircleShape,
                color = accent,
                border = if (selected) BorderStroke(2.dp, palette.textPrimary) else null,
                modifier = Modifier
                  .size(20.dp)
                  .clip(CircleShape)
                  .clickable { newTagColorKey = key }
              ) {
                if (selected) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.Filled.Check,
                      contentDescription = null,
                      tint = Color.White,
                      modifier = Modifier.size(12.dp)
                    )
                  }
                }
              }
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(R.string.reels_saved_tags_note_label),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textSecondary
        )
        OutlinedTextField(
          value = noteText,
          onValueChange = { noteText = it.take(ReelsBookmarksStore.MAX_NOTE_LENGTH) },
          placeholder = {
            Text(
              text = stringResource(R.string.reels_saved_tags_note_hint),
              fontSize = 12.5.sp,
              color = palette.textSecondary.copy(alpha = 0.7f)
            )
          },
          maxLines = 3,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.emeraldAccent,
            unfocusedBorderColor = palette.cardStroke,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary
          ),
          modifier = Modifier.fillMaxWidth()
        )
        if (noteText.isNotEmpty()) {
          Text(
            text = "${noteText.length}/${ReelsBookmarksStore.MAX_NOTE_LENGTH}",
            fontSize = 10.5.sp,
            color = palette.textSecondary,
            modifier = Modifier.align(Alignment.End)
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (existing != null) {
          TextButton(
            onClick = {
              ReelsBookmarksStore.removeBookmark(context, existing.id)
              onDismiss()
            }
          ) {
            Text(
              text = stringResource(R.string.reels_saved_tags_remove),
              color = Color(0xFFD9534F),
              fontWeight = FontWeight.SemiBold
            )
          }
        } else {
          Spacer(modifier = Modifier.width(4.dp))
        }

        Button(
          onClick = {
            ReelsBookmarksStore.upsertBookmark(
              context = context,
              sura = sura,
              startAyah = normStart,
              endAyah = normEnd,
              tagIds = selectedTagIds.toList(),
              note = noteText
            )
            onSaved?.invoke()
            onDismiss()
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accentFill,
            contentColor = palette.onAccentFill
          ),
          shape = RoundedCornerShape(12.dp)
        ) {
          Text(
            text = stringResource(R.string.reels_saved_tags_save),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp)
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReelsSavedTagsScreen(
  surahs: List<ReelsSurahInfo>,
  onOpenRead: (sura: Int, ayah: Int) -> Unit,
  onPracticeVideoMode: (sura: Int, startAyah: Int, endAyah: Int) -> Unit,
  onCreateVideo: (sura: Int, startAyah: Int, endAyah: Int) -> Unit,
  onEditItem: (ReelsSavedAyah) -> Unit,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val snapshot by ReelsBookmarksStore.observe(context).collectAsState()
  var selectedTagId by remember { mutableStateOf<String?>(null) }
  var query by remember { mutableStateOf("") }
  var expandAllTags by remember { mutableStateOf(false) }
  var showManageTagsSheet by remember { mutableStateOf(false) }

  val surahNamesByNumber = remember(surahs) {
    surahs.associate { it.number to it.name }
  }
  val tagsById = remember(snapshot.tags) {
    snapshot.tags.associateBy { it.id }
  }
  val filteredItems = remember(snapshot, selectedTagId, query, surahNamesByNumber) {
    ReelsBookmarksStore.filterItems(
      snapshot = snapshot,
      selectedTagId = selectedTagId,
      query = query,
      surahNamesByNumber = surahNamesByNumber
    )
  }

  val arabicFont = remember { ReelsComposeFonts.arabicFontFamily(context) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(palette.background)
  ) {
    Surface(color = palette.toolbarBg) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .height(56.dp)
          .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
          Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.reels_about_close),
            tint = palette.textPrimary
          )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            Icons.Filled.Bookmark,
            contentDescription = null,
            tint = palette.goldAccent,
            modifier = Modifier.size(20.dp)
          )
          Text(
            text = stringResource(R.string.reels_saved_tags_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.badgeBg
          ) {
            Text(
              text = snapshot.items.size.toString(),
              color = palette.badgeText,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, palette.cardStroke),
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable { showManageTagsSheet = true }
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              Icons.Filled.Edit,
              contentDescription = stringResource(R.string.reels_saved_tags_manage),
              tint = palette.emeraldAccent,
              modifier = Modifier.size(14.dp)
            )
            Text(
              text = stringResource(R.string.reels_saved_tags_manage_short),
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.textPrimary
            )
          }
        }
      }
    }

    HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      if (snapshot.items.isNotEmpty()) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = {
            Text(
              text = stringResource(R.string.reels_saved_tags_search_hint),
              fontSize = 13.sp
            )
          },
          leadingIcon = {
            Icon(Icons.Filled.Search, contentDescription = null, tint = palette.textSecondary)
          },
          trailingIcon = if (query.isNotEmpty()) {
            {
              IconButton(onClick = { query = "" }) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = palette.textSecondary)
              }
            }
          } else null,
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.emeraldAccent,
            unfocusedBorderColor = palette.cardStroke,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary
          ),
          modifier = Modifier.fillMaxWidth()
        )
      }

      if (expandAllTags) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          TagFilterChip(
            label = "${stringResource(R.string.reels_saved_tags_all)} (${snapshot.items.size})",
            selected = selectedTagId == null,
            accentColor = palette.emeraldAccent,
            palette = palette,
            onClick = { selectedTagId = null }
          )
          snapshot.tags.forEach { tag ->
            val count = snapshot.items.count { tag.id in it.tagIds }
            val accent = resolveTagAccentColor(tag.colorKey, palette)
            TagFilterChip(
              label = if (count > 0) "${tag.name} ($count)" else tag.name,
              selected = selectedTagId == tag.id,
              accentColor = accent,
              palette = palette,
              onClick = {
                selectedTagId = if (selectedTagId == tag.id) null else tag.id
              }
            )
          }
          TagActionChip(
            label = stringResource(R.string.reels_saved_tags_collapse_tags),
            icon = Icons.Filled.ExpandLess,
            palette = palette,
            onClick = { expandAllTags = false }
          )
          TagActionChip(
            label = stringResource(R.string.reels_saved_tags_new_tag),
            icon = Icons.Filled.Add,
            palette = palette,
            accent = palette.emeraldAccent,
            onClick = { showManageTagsSheet = true }
          )
        }
      } else {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          TagFilterChip(
            label = "${stringResource(R.string.reels_saved_tags_all)} (${snapshot.items.size})",
            selected = selectedTagId == null,
            accentColor = palette.emeraldAccent,
            palette = palette,
            onClick = { selectedTagId = null }
          )
          snapshot.tags.forEach { tag ->
            val count = snapshot.items.count { tag.id in it.tagIds }
            val accent = resolveTagAccentColor(tag.colorKey, palette)
            TagFilterChip(
              label = if (count > 0) "${tag.name} ($count)" else tag.name,
              selected = selectedTagId == tag.id,
              accentColor = accent,
              palette = palette,
              onClick = {
                selectedTagId = if (selectedTagId == tag.id) null else tag.id
              }
            )
          }
          if (snapshot.tags.size > 4) {
            TagActionChip(
              label = stringResource(R.string.reels_saved_tags_show_all_tags, snapshot.tags.size),
              icon = Icons.Filled.ExpandMore,
              palette = palette,
              onClick = { expandAllTags = true }
            )
          }
          TagActionChip(
            label = stringResource(R.string.reels_saved_tags_new_tag),
            icon = Icons.Filled.Add,
            palette = palette,
            accent = palette.emeraldAccent,
            onClick = { showManageTagsSheet = true }
          )
        }
      }
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
    ) {
      if (snapshot.items.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(
              Icons.Outlined.BookmarkBorder,
              contentDescription = null,
              tint = palette.goldAccent,
              modifier = Modifier.size(40.dp)
            )
            Text(
              text = stringResource(R.string.reels_saved_tags_empty_title),
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary
            )
            Text(
              text = stringResource(R.string.reels_saved_tags_empty_body),
              fontSize = 13.sp,
              color = palette.textSecondary,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
          }
        }
      } else if (filteredItems.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = stringResource(R.string.reels_saved_tags_no_matches),
              fontSize = 13.5.sp,
              color = palette.textSecondary
            )
            TextButton(
              onClick = {
                selectedTagId = null
                query = ""
              }
            ) {
              Text(
                text = stringResource(R.string.reels_saved_tags_clear_filter),
                color = palette.emeraldAccent,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
          contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 20.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(filteredItems, key = { it.id }) { item ->
            val surahName = surahNamesByNumber[item.sura] ?: "Surah ${item.sura}"
            val arabicSnippet by produceState(initialValue = "", key1 = item.sura, key2 = item.startAyah) {
              value = withContext(Dispatchers.IO) {
                ReelsQuranRepository.loadAyahArabicSnippet(context, item.sura, item.startAyah)
              }
            }
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = palette.cardSurface,
              border = BorderStroke(1.dp, palette.cardStroke),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(
                    text = "$surahName • ${item.rangeLabel()}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.surfaceElevated,
                    border = BorderStroke(0.8.dp, palette.cardStroke),
                    modifier = Modifier
                      .clip(RoundedCornerShape(8.dp))
                      .clickable { onEditItem(item) }
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                      Icon(
                        Icons.Filled.Edit,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(12.dp)
                      )
                      Text(
                        text = stringResource(R.string.reels_saved_tags_action_edit),
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                        fontWeight = FontWeight.Medium
                      )
                    }
                  }
                }

                if (arabicSnippet.isNotEmpty()) {
                  Text(
                    text = arabicSnippet,
                    fontFamily = arabicFont,
                    fontSize = 17.sp,
                    lineHeight = 28.sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Rtl),
                    modifier = Modifier.fillMaxWidth()
                  )
                }

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                  item.tagIds.forEach { tid ->
                    val tag = tagsById[tid] ?: return@forEach
                    val accent = resolveTagAccentColor(tag.colorKey, palette)
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = accent.copy(alpha = 0.16f),
                      border = BorderStroke(0.75.dp, accent.copy(alpha = 0.50f))
                    ) {
                      Text(
                        text = tag.name,
                        color = accent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                      )
                    }
                  }
                }

                if (item.note.isNotBlank()) {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.surfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = item.note,
                      fontSize = 12.sp,
                      color = palette.textSecondary,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  SavedActionPill(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    label = stringResource(R.string.reels_saved_tags_action_read),
                    tint = palette.textPrimary,
                    bg = palette.surfaceElevated,
                    onClick = { onOpenRead(item.sura, item.startAyah) },
                    modifier = Modifier.weight(1f)
                  )
                  SavedActionPill(
                    icon = Icons.Filled.OndemandVideo,
                    label = stringResource(R.string.reels_saved_tags_action_practice),
                    tint = palette.emeraldAccent,
                    bg = palette.emeraldAccent.copy(alpha = 0.12f),
                    onClick = { onPracticeVideoMode(item.sura, item.startAyah, item.endAyah) },
                    modifier = Modifier.weight(1f)
                  )
                  SavedActionPill(
                    icon = Icons.Filled.Videocam,
                    label = stringResource(R.string.reels_saved_tags_action_video),
                    tint = palette.goldAccent,
                    bg = palette.goldAccent.copy(alpha = 0.14f),
                    onClick = { onCreateVideo(item.sura, item.startAyah, item.endAyah) },
                    modifier = Modifier.weight(1f)
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showManageTagsSheet) {
    ManageTagsModalSheet(
      snapshot = snapshot,
      onTagDeleted = { deletedId ->
        if (selectedTagId == deletedId) {
          selectedTagId = null
        }
      },
      onDismiss = { showManageTagsSheet = false }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageTagsModalSheet(
  snapshot: ReelsBookmarksSnapshot,
  onTagDeleted: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var newTagName by remember { mutableStateOf("") }
  val colorKeys = remember { listOf("emerald", "gold", "teal", "rose", "slate") }
  var selectedColorKey by remember { mutableStateOf("emerald") }
  var createError by remember { mutableStateOf(false) }
  var renamingTagId by remember { mutableStateOf<String?>(null) }
  var renameText by remember { mutableStateOf("") }
  var renameError by remember { mutableStateOf(false) }
  var pendingDeleteTag by remember { mutableStateOf<Pair<ReelsTag, Int>?>(null) }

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
        .padding(horizontal = 18.dp)
        .padding(bottom = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = stringResource(R.string.reels_saved_tags_manage),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
          Icon(
            Icons.Filled.Close,
            contentDescription = stringResource(R.string.reels_about_close),
            tint = palette.textSecondary
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = newTagName,
          onValueChange = {
            newTagName = it.take(ReelsBookmarksStore.MAX_TAG_NAME_LENGTH)
            createError = false
          },
          placeholder = {
            Text(stringResource(R.string.reels_saved_tags_new_tag_hint), fontSize = 13.sp)
          },
          singleLine = true,
          isError = createError,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.emeraldAccent,
            unfocusedBorderColor = palette.cardStroke,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary
          ),
          modifier = Modifier.weight(1f)
        )
        Button(
          onClick = {
            val created = ReelsBookmarksStore.createCustomTag(
              context = context,
              name = newTagName,
              colorKey = selectedColorKey
            )
            if (created != null) {
              newTagName = ""
              createError = false
            } else {
              createError = true
            }
          },
          enabled = newTagName.isNotBlank(),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accentFill,
            contentColor = palette.onAccentFill
          ),
          shape = RoundedCornerShape(10.dp)
        ) {
          Text(
            text = stringResource(R.string.reels_saved_tags_add_tag),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
      if (createError) {
        Text(
          text = stringResource(R.string.reels_saved_tags_duplicate_error),
          color = Color(0xFFD9534F),
          fontSize = 11.5.sp
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(R.string.reels_saved_tags_color_label),
          fontSize = 12.sp,
          color = palette.textSecondary
        )
        colorKeys.forEach { key ->
          val accent = resolveTagAccentColor(key, palette)
          val selected = selectedColorKey == key
          Surface(
            shape = CircleShape,
            color = accent,
            border = if (selected) BorderStroke(2.dp, palette.textPrimary) else null,
            modifier = Modifier
              .size(22.dp)
              .clip(CircleShape)
              .clickable { selectedColorKey = key }
          ) {
            if (selected) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  Icons.Filled.Check,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(13.dp)
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        items(snapshot.tags, key = { it.id }) { tag ->
          val count = snapshot.items.count { tag.id in it.tagIds }
          val accent = resolveTagAccentColor(tag.colorKey, palette)
          val isRenaming = renamingTagId == tag.id
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(0.8.dp, palette.cardStroke),
            modifier = Modifier.fillMaxWidth()
          ) {
            if (isRenaming) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  OutlinedTextField(
                    value = renameText,
                    onValueChange = {
                      renameText = it.take(ReelsBookmarksStore.MAX_TAG_NAME_LENGTH)
                      renameError = false
                    },
                    placeholder = {
                      Text(stringResource(R.string.reels_saved_tags_rename_hint), fontSize = 12.sp)
                    },
                    singleLine = true,
                    isError = renameError,
                    modifier = Modifier.weight(1f)
                  )
                  TextButton(
                    onClick = {
                      if (ReelsBookmarksStore.renameCustomTag(context, tag.id, renameText)) {
                        renamingTagId = null
                        renameError = false
                      } else {
                        renameError = true
                      }
                    },
                    enabled = renameText.isNotBlank()
                  ) {
                    Text(
                      text = stringResource(R.string.reels_saved_tags_save_name),
                      color = palette.emeraldAccent,
                      fontWeight = FontWeight.Bold
                    )
                  }
                  IconButton(
                    onClick = {
                      renamingTagId = null
                      renameError = false
                    },
                    modifier = Modifier.size(28.dp)
                  ) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = palette.textSecondary)
                  }
                }
                if (renameError) {
                  Text(
                    text = stringResource(R.string.reels_saved_tags_duplicate_error),
                    color = Color(0xFFD9534F),
                    fontSize = 11.5.sp
                  )
                }
              }
            } else {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent)
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = tag.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = stringResource(R.string.reels_saved_tags_summary_count, count),
                    fontSize = 11.sp,
                    color = palette.textSecondary
                  )
                }
                if (tag.isDefault) {
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(0.75.dp, palette.cardStroke)
                  ) {
                    Text(
                      text = stringResource(R.string.reels_saved_tags_default_badge),
                      fontSize = 10.5.sp,
                      color = palette.textSecondary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                } else {
                  IconButton(
                    onClick = {
                      renamingTagId = tag.id
                      renameText = tag.name
                      renameError = false
                    },
                    modifier = Modifier.size(32.dp)
                  ) {
                    Icon(
                      Icons.Filled.Edit,
                      contentDescription = stringResource(R.string.reels_saved_tags_action_edit),
                      tint = palette.textSecondary,
                      modifier = Modifier.size(17.dp)
                    )
                  }
                  IconButton(
                    onClick = {
                      if (count > 0) {
                        pendingDeleteTag = tag to count
                      } else if (ReelsBookmarksStore.deleteCustomTag(context, tag.id)) {
                        onTagDeleted(tag.id)
                      }
                    },
                    modifier = Modifier.size(32.dp)
                  ) {
                    Icon(
                      Icons.Filled.Delete,
                      contentDescription = stringResource(R.string.reels_saved_tags_delete_tag),
                      tint = Color(0xFFD9534F),
                      modifier = Modifier.size(17.dp)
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

  val deletePair = pendingDeleteTag
  if (deletePair != null) {
    val (deleteTag, verseCount) = deletePair
    AlertDialog(
      onDismissRequest = { pendingDeleteTag = null },
      containerColor = palette.cardSurface,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = {
        Text(
          text = stringResource(R.string.reels_saved_tags_delete_confirm_title, deleteTag.name),
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(text = stringResource(R.string.reels_saved_tags_delete_confirm_body, verseCount))
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (ReelsBookmarksStore.deleteCustomTag(context, deleteTag.id)) {
              onTagDeleted(deleteTag.id)
            }
            pendingDeleteTag = null
          }
        ) {
          Text(
            text = stringResource(R.string.reels_saved_tags_delete_confirm_btn),
            color = Color(0xFFD9534F),
            fontWeight = FontWeight.Bold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteTag = null }) {
          Text(
            text = stringResource(R.string.reels_saved_tags_cancel),
            color = palette.textSecondary
          )
        }
      }
    )
  }
}

@Composable
private fun TagFilterChip(
  label: String,
  selected: Boolean,
  accentColor: Color,
  palette: ReelsUiPalette,
  onClick: () -> Unit
) {
  val selectedBg = if (palette.isDark) accentColor.copy(alpha = 0.24f) else accentColor
  val selectedContent = if (palette.isDark) palette.textPrimary else Color.White
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = if (selected) selectedBg else palette.surfaceElevated,
    border = BorderStroke(
      width = if (selected) 1.2.dp else 1.dp,
      color = if (selected) accentColor.copy(alpha = if (palette.isDark) 0.75f else 1f) else palette.cardStroke
    ),
    modifier = Modifier
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
  ) {
    Text(
      text = label,
      color = if (selected) selectedContent else palette.textPrimary,
      fontSize = 12.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
    )
  }
}

@Composable
private fun TagActionChip(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  palette: ReelsUiPalette,
  accent: Color = palette.textSecondary,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = palette.cardSurface,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    modifier = Modifier
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
      Text(
        text = label,
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

@Composable
private fun SavedActionPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  tint: Color,
  bg: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = bg,
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = label,
        color = tint,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}
