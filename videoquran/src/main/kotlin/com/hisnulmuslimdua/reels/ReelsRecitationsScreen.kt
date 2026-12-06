package com.hisnulmuslimdua.reels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Recitations as pages of their own (not sheets): every routine in one list (Before Sleep, Morning &
// Evening, Ruqyah, My routines) with Play, and each routine's settings opened from it as a page.
// Today's Recitations card shows only the active ones and opens this page. iOS: VQRecitationsPage.

/** One routine as a row. [customId] is set for My routines. */
internal data class RecitationEntry(
  val settings: RecitationSettings,
  val customId: String?,
  val icon: ImageVector,
  val title: String,
  val subtitle: String,
  /** Shown on Today: Before Sleep and Morning & Evening while turned on, and every routine of your own. */
  val isActive: Boolean
) {
  val key: String get() = customId ?: settings.name
}

/** The Sunnah routines and My routines, refreshed when any of them changes. */
@Composable
internal fun rememberRecitationEntries(nightRevision: Int): Pair<List<RecitationEntry>, List<RecitationEntry>> {
  val context = LocalContext.current
  val protectionRevision by ReelsProtection.revision.collectAsState()
  val ruqyahRevision by ReelsRuqyah.revision.collectAsState()
  val customRevision by ReelsCustomRoutines.revision.collectAsState()
  val nightTitle = stringResource(R.string.reels_night_card_label)
  val protectionTitle = stringResource(R.string.reels_protection_sheet_title)
  val ruqyahTitle = stringResource(R.string.reels_ruqyah_title)
  fun count(n: Int) = context.resources.getQuantityString(R.plurals.reels_recitation_count, n, n)

  val sunnah = remember(nightRevision, protectionRevision, ruqyahRevision) {
    val nightItems = ReelsNightRecitation.getSelectedItems(context)
    val protectionItems = ReelsProtection.getSelectedItems(context)
    val ruqyahEntries = ReelsRuqyah.getEntries(context)
    listOf(
      RecitationEntry(
        RecitationSettings.BEFORE_SLEEP, null, Icons.Filled.Bedtime, nightTitle,
        "${count(nightItems.size)} · ~${ReelsNightRecitation.totalApproxMinutes(nightItems)} min",
        ReelsNightRecitation.isEnabled(context)
      ),
      RecitationEntry(
        RecitationSettings.PROTECTION, null, ProtectionPeriod.MORNING.icon, protectionTitle,
        context.getString(
          R.string.reels_recitations_protection_subtitle,
          protectionItems.joinToString(" & ") {
            context.getString(if (it == ProtectionItem.AYAT_AL_KURSI) R.string.reels_night_item_kursi else R.string.reels_ruqyah_the_quls)
          },
          ReelsProtection.totalApproxMinutes(protectionItems)
        ),
        ReelsProtection.isEnabled(context)
      ),
      RecitationEntry(
        RecitationSettings.RUQYAH, null, ReelsRuqyah.routine(context, ruqyahEntries).icon, ruqyahTitle,
        context.getString(
          if (ReelsRuqyah.overWater(context)) R.string.reels_recitations_ruqyah_subtitle_water else R.string.reels_recitations_ruqyah_subtitle,
          count(ruqyahEntries.size),
          ReelsRuqyah.totalMinutes(context, ruqyahEntries)
        ),
        ReelsRuqyah.showOnToday(context)
      )
    )
  }
  val mine = remember(customRevision) {
    ReelsCustomRoutines.getAll(context).map { routine ->
      RecitationEntry(
        RecitationSettings.CUSTOM, routine.id, Icons.AutoMirrored.Filled.ListAlt, routine.name,
        context.getString(R.string.reels_recitations_custom_subtitle, count(routine.items.size), routine.minutes),
        routine.showInCard
      )
    }
  }
  return sunnah to mine
}

/** A recitation settings screen: a full page with a back arrow, or a sheet over Video Mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecitationSheetOrPage(
  asPage: Boolean,
  palette: ReelsUiPalette,
  onDismiss: () -> Unit,
  title: String? = null,
  actions: @Composable RowScope.() -> Unit = {},
  content: @Composable () -> Unit
) {
  if (asPage) {
    BackHandler(onBack = onDismiss)
    // Surface keeps taps from reaching whatever is underneath.
    Surface(modifier = Modifier.fillMaxSize(), color = palette.background, contentColor = palette.textPrimary) {
      Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = palette.toolbarBg) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .height(56.dp)
              .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.reels_about_close), tint = palette.textPrimary)
            }
            if (title != null) {
              Spacer(modifier = Modifier.width(4.dp))
              Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, modifier = Modifier.weight(1f))
            } else {
              Spacer(modifier = Modifier.weight(1f))
            }
            actions()
          }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) { content() }
      }
    }
  } else {
    ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = palette.cardSurface,
      contentColor = palette.textPrimary
    ) { content() }
  }
}

/** Every recitation routine, with Play; a row opens its settings. */
@Composable
internal fun RecitationsScreen(
  palette: ReelsUiPalette,
  nightRevision: Int,
  onPlay: (RecitationEntry) -> Unit,
  onOpen: (RecitationEntry) -> Unit,
  onNewRoutine: () -> Unit,
  onDismiss: () -> Unit
) {
  val (sunnah, mine) = rememberRecitationEntries(nightRevision)
  RecitationSheetOrPage(asPage = true, palette = palette, onDismiss = onDismiss, title = stringResource(R.string.reels_recitations_label)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 14.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      SectionTitle(stringResource(R.string.reels_recitations_sunnah_header), palette)
      RecitationsGroup(palette) {
        sunnah.forEachIndexed { index, entry ->
          if (index > 0) RowDivider(palette)
          RecitationsRow(entry.icon, entry.title, entry.subtitle, palette, { onOpen(entry) }, { onPlay(entry) },
            badge = if (entry.isActive) stringResource(R.string.reels_recitations_on_today) else null)
        }
      }
      Footnote(stringResource(R.string.reels_recitations_sunnah_footer), palette)

      SectionTitle(stringResource(R.string.reels_recitations_mine_header), palette)
      RecitationsGroup(palette) {
        mine.forEach { entry ->
          RecitationsRow(entry.icon, entry.title, entry.subtitle, palette, { onOpen(entry) }, { onPlay(entry) })
          RowDivider(palette)
        }
        LinkRow(
          icon = Icons.Filled.Add,
          title = stringResource(R.string.reels_routine_new_row),
          subtitle = stringResource(R.string.reels_routine_new_row_subtitle),
          palette = palette,
          onClick = onNewRoutine
        )
      }
      if (mine.isNotEmpty()) Footnote(stringResource(R.string.reels_recitations_mine_footer), palette)
    }
  }
}

@Composable
private fun SectionTitle(text: String, palette: ReelsUiPalette) {
  Text(text, color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
}

@Composable
private fun Footnote(text: String, palette: ReelsUiPalette) {
  Text(text, color = palette.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 6.dp))
}

@Composable
private fun RecitationsGroup(palette: ReelsUiPalette, content: @Composable () -> Unit) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.cardSurface,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) { content() }
  }
}

@Composable
internal fun RowDivider(palette: ReelsUiPalette) {
  HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp, modifier = Modifier.padding(start = 58.dp))
}

/** A row that opens something: icon, title, subtitle and a chevron. */
@Composable
internal fun LinkRow(icon: ImageVector, title: String, subtitle: String, palette: ReelsUiPalette, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    RecitationIcon(icon, palette)
    Column(modifier = Modifier.weight(1f)) {
      Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
      Text(subtitle, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
  }
}

@Composable
private fun RecitationIcon(icon: ImageVector, palette: ReelsUiPalette) {
  Box(
    modifier = Modifier
      .size(32.dp)
      .background(palette.goldAccent.copy(alpha = 0.12f), CircleShape),
    contentAlignment = Alignment.Center
  ) {
    Icon(icon, contentDescription = null, tint = palette.goldAccent, modifier = Modifier.size(17.dp))
  }
}

@Composable
internal fun RecitationsRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  palette: ReelsUiPalette,
  onOpen: () -> Unit,
  onPlay: () -> Unit,
  badge: String? = null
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
      RecitationIcon(icon, palette)
      Column(modifier = Modifier.weight(1f)) {
        Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = palette.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (badge != null) Text(badge, color = palette.goldAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
    }
    // Not IconButton: its 48 dp minimum touch size drew the filled circle at 48 dp in a 34 dp slot,
    // spilling into the card's end padding. Same 34 dp circle as iOS.
    Box(
      modifier = Modifier
        .size(34.dp)
        .clip(CircleShape)
        .background(palette.accentFill)
        .clickable(role = Role.Button, onClick = onPlay),
      contentAlignment = Alignment.Center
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
