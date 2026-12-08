package com.hisnulmuslimdua.reels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Settings › Reading › Video Mode (iOS VQVideoDisplaySection): word-by-word highlight on/off, its
 * colour, and Split long ayahs, saved as they change. Video Mode's Display sheet shows the same rows.
 */
@Composable
fun ReelsVideoDisplaySettings(onStyleChanged: () -> Unit) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  var highlightOn by remember { mutableStateOf(ReelsPreferences.isWordByWordHighlightEnabled(context)) }
  var highlightColor by remember { mutableStateOf(ReelsPreferences.getWordHighlightColor(context)) }
  var splitLongAyahs by remember { mutableStateOf(ReelsPreferences.isSplitLongAyahsEnabled(context)) }
  Column(modifier = Modifier.padding(top = 16.dp)) {
    Text(
      text = stringResource(R.string.reels_video_mode_section),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary,
      modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
    ReelsVideoDisplayRows(
      highlightOn = highlightOn,
      highlightColor = highlightColor,
      splitLongAyahs = splitLongAyahs,
      onHighlightOn = {
        highlightOn = it
        ReelsPreferences.setWordByWordHighlightEnabled(context, it)
        onStyleChanged()
      },
      onHighlightColor = {
        highlightColor = it
        ReelsPreferences.setWordHighlightColor(context, it)
        onStyleChanged()
      },
      onSplitLongAyahs = {
        splitLongAyahs = it
        ReelsPreferences.setSplitLongAyahsEnabled(context, it)
        onStyleChanged()
      }
    )
  }
}

@Composable
fun ReelsVideoDisplayRows(
  highlightOn: Boolean,
  highlightColor: ReelsWordHighlightColor,
  splitLongAyahs: Boolean,
  onHighlightOn: (Boolean) -> Unit,
  onHighlightColor: (ReelsWordHighlightColor) -> Unit,
  onSplitLongAyahs: (Boolean) -> Unit
) {
  val palette = LocalReelsPalette.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.surfaceElevated,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column {
      DisplaySwitchRow(
        title = stringResource(R.string.reels_word_highlight_title),
        subtitle = stringResource(R.string.reels_word_highlight_subtitle),
        checked = highlightOn,
        onCheckedChange = onHighlightOn
      )
      if (highlightOn) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
          Text(
            text = stringResource(R.string.reels_highlight_color_title),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(modifier = Modifier.fillMaxWidth()) {
            ReelsWordHighlightColor.entries.forEach { option ->
              HighlightSwatch(
                option = option,
                selected = option == highlightColor,
                onClick = { onHighlightColor(option) },
                modifier = Modifier.weight(1f)
              )
            }
          }
        }
      }
      HorizontalDivider(color = palette.cardStroke, thickness = 0.6.dp)
      DisplaySwitchRow(
        title = stringResource(R.string.reels_split_long_ayahs_title),
        subtitle = stringResource(R.string.reels_split_long_ayahs_subtitle),
        checked = splitLongAyahs,
        onCheckedChange = onSplitLongAyahs
      )
    }
  }
}

@Composable
private fun DisplaySwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  val palette = LocalReelsPalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
      Text(text = subtitle, fontSize = 11.sp, lineHeight = 14.5.sp, color = palette.textSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(
        checkedThumbColor = palette.onAccentFill,
        checkedTrackColor = palette.accentFill,
        checkedBorderColor = palette.activeBorder,
        uncheckedThumbColor = palette.textSecondary,
        uncheckedTrackColor = if (palette.isDark) palette.background else palette.cardSurface,
        uncheckedBorderColor = palette.cardStroke
      )
    )
  }
}

/** A colour choice: the word "ٱللَّهِ" in that colour on the Video Mode's dark stage. */
@Composable
private fun HighlightSwatch(
  option: ReelsWordHighlightColor,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalReelsPalette.current
  Column(
    modifier = modifier
      .clickable(role = Role.RadioButton, onClick = onClick)
      .semantics { this.selected = selected },
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(
      modifier = Modifier
        .size(44.dp)
        .background(Color(0xFF0B1A16), CircleShape)
        .border(if (selected) 2.5.dp else 1.dp, if (selected) option.color else palette.cardStroke, CircleShape),
      contentAlignment = Alignment.Center
    ) {
      Text(text = "ٱللَّهِ", color = option.color, fontSize = 14.sp)
    }
    Text(
      text = stringResource(option.titleRes),
      fontSize = 10.5.sp,
      color = if (selected) palette.textPrimary else palette.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(top = 6.dp)
    )
  }
}
