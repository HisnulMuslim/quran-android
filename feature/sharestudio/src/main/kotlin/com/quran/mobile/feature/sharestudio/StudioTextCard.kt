package com.quran.mobile.feature.sharestudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * The Studio's Text card (iOS AyahStudioTextCard): one Arabic | Translation switch at the top,
 * then that text's own Show switch, size (20–200%), font and colour. Each text keeps its own size;
 * a hidden text's controls are hidden with it. Font tiles show a sample in each font, as Video
 * Quran's Reading settings do. Reset resets only the text being edited.
 */
@Composable
internal fun StudioTextCard(
  colorTarget: AyahCardTextColorTarget,
  onSelectColorTarget: (AyahCardTextColorTarget) -> Unit,
  showArabic: Boolean,
  onShowArabicChange: (Boolean) -> Unit,
  showTranslation: Boolean,
  onShowTranslationChange: (Boolean) -> Unit,
  hasFootnotes: Boolean,
  showFootnotes: Boolean,
  onShowFootnotesChange: (Boolean) -> Unit,
  arabicSizeScale: Float,
  onArabicSizeChange: (Float) -> Unit,
  translationSizeScale: Float,
  onTranslationSizeChange: (Float) -> Unit,
  selectedArabicFont: AyahCardArabicFont,
  onSelectArabicFont: (AyahCardArabicFont) -> Unit,
  selectedTranslationFont: AyahCardTranslationFont,
  onSelectTranslationFont: (AyahCardTranslationFont) -> Unit,
  translationSample: String,
  arabicColorScheme: AyahCardTextColorScheme,
  onSelectArabicColorScheme: (AyahCardTextColorScheme) -> Unit,
  translationColorScheme: AyahCardTextColorScheme,
  onSelectTranslationColorScheme: (AyahCardTextColorScheme) -> Unit,
  customArabicColorInt: Int,
  customTranslationColorInt: Int,
  onOpenColorPicker: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current
  val isArabic = colorTarget == AyahCardTextColorTarget.ARABIC
  val shown = if (isArabic) showArabic else showTranslation
  val size = if (isArabic) arabicSizeScale else translationSizeScale
  val onSizeChange = if (isArabic) onArabicSizeChange else onTranslationSizeChange
  val activeScheme = if (isArabic) arabicColorScheme else translationColorScheme
  val isSideDefault = if (isArabic) {
    arabicSizeScale == 1f && selectedArabicFont == AyahCardArabicFont.UTHMANIC &&
      arabicColorScheme == AyahCardTextColorScheme.THEME_DEFAULT
  } else {
    translationSizeScale == 1f && selectedTranslationFont == AyahCardTranslationFont.SERIF &&
      translationColorScheme == AyahCardTextColorScheme.THEME_DEFAULT
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surface,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    Column(
      modifier = Modifier.padding(vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      // Header with a Reset for the text being edited
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.share_text_card_title),
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary
        )
        if (!isSideDefault) {
          val resetDescription = stringResource(
            if (isArabic) R.string.share_reset_arabic_style else R.string.share_reset_translation_style
          )
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(palette.accentContent.copy(alpha = if (palette.isDark) 0.18f else 0.12f))
              .clickable {
                if (isArabic) {
                  onArabicSizeChange(1f)
                  onSelectArabicFont(AyahCardArabicFont.UTHMANIC)
                  onSelectArabicColorScheme(AyahCardTextColorScheme.THEME_DEFAULT)
                } else {
                  onTranslationSizeChange(1f)
                  onSelectTranslationFont(AyahCardTranslationFont.SERIF)
                  onSelectTranslationColorScheme(AyahCardTextColorScheme.THEME_DEFAULT)
                }
              }
              .semantics { contentDescription = resetDescription }
              .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = null,
              tint = palette.accentContent,
              modifier = Modifier.size(12.dp)
            )
            Text(
              text = stringResource(R.string.share_reset),
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.accentContent
            )
          }
        }
      }

      StudioTabBand(
        options = AyahCardTextColorTarget.entries.map { it.displayName(context) },
        selectedIndex = if (isArabic) 0 else 1,
        onSelect = { idx ->
          onSelectColorTarget(if (idx == 0) AyahCardTextColorTarget.ARABIC else AyahCardTextColorTarget.TRANSLATION)
        },
        modifier = Modifier.padding(horizontal = 14.dp),
        height = 34.dp,
        fontSize = 12.5.sp
      )

      if (isArabic) {
        ToggleRow(
          label = stringResource(R.string.share_show_arabic),
          checked = showArabic,
          onCheckedChange = onShowArabicChange
        )
      } else {
        ToggleRow(
          label = stringResource(R.string.share_show_translation),
          checked = showTranslation,
          onCheckedChange = onShowTranslationChange
        )
        if (showTranslation && hasFootnotes) {
          ToggleRow(
            label = stringResource(R.string.share_include_footnotes),
            checked = showFootnotes,
            onCheckedChange = onShowFootnotesChange
          )
        }
      }

      if (!shown) {
        Text(
          text = stringResource(if (isArabic) R.string.share_arabic_hidden else R.string.share_translation_hidden),
          fontSize = 12.sp,
          color = palette.textMuted,
          modifier = Modifier.padding(horizontal = 16.dp)
        )
        return@Column
      }

      HorizontalDivider(color = palette.divider, modifier = Modifier.padding(horizontal = 14.dp))

      // Size (20%…200%)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.share_size),
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
          color = palette.textPrimary
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          SizeStepButton(
            icon = Icons.Default.Remove,
            description = stringResource(R.string.share_size_smaller),
            enabled = size > 0.25f,
            onClick = { onSizeChange(((size * 10f).roundToInt() - 1).coerceAtLeast(2) / 10f) }
          )
          Text(
            text = "${(size * 100).roundToInt()}%",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            modifier = Modifier.widthIn(min = 44.dp)
          )
          SizeStepButton(
            icon = Icons.Default.Add,
            description = stringResource(R.string.share_size_larger),
            enabled = size < 1.95f,
            onClick = { onSizeChange(((size * 10f).roundToInt() + 1).coerceAtMost(20) / 10f) }
          )
        }
      }

      // Font tiles with a sample in each font (Video Quran ReaderDisplayControlsSection)
      Text(
        text = stringResource(R.string.share_font),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textMuted,
        modifier = Modifier.padding(horizontal = 14.dp)
      )
      Row(
        modifier = Modifier
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (isArabic) {
          AyahCardArabicFont.entries.forEach { font ->
            val family = remember(font) { FontFamily(font.typeface(context)) }
            FontTile(
              sample = "بِسۡمِ ٱللَّهِ",
              sampleFamily = family,
              sampleSize = 16,
              label = font.displayName(context),
              selected = selectedArabicFont == font,
              onClick = { onSelectArabicFont(font) }
            )
          }
        } else {
          AyahCardTranslationFont.entries.forEach { font ->
            val family = remember(font) { FontFamily(font.typeface()) }
            FontTile(
              sample = translationSample,
              sampleFamily = family,
              sampleSize = 13,
              label = font.displayName(context),
              selected = selectedTranslationFont == font,
              onClick = { onSelectTranslationFont(font) }
            )
          }
        }
      }

      // Colour
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = stringResource(R.string.share_color),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textMuted
        )
        Text(
          text = activeScheme.displayName(context),
          fontSize = 12.sp,
          color = palette.textMuted
        )
      }
      Row(
        modifier = Modifier
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        AyahCardTextColorScheme.presets.forEach { scheme ->
          val isSelected = activeScheme == scheme
          val previewColor = scheme.colorInt?.let { Color(it) } ?: Color(0xFF8C94A6)
          val name = scheme.displayName(context)
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(previewColor)
              .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) palette.accentContent else palette.border,
                shape = CircleShape
              )
              .clickable {
                if (isArabic) onSelectArabicColorScheme(scheme) else onSelectTranslationColorScheme(scheme)
              }
              .semantics {
                contentDescription = name
                selected = isSelected
              },
            contentAlignment = Alignment.Center
          ) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = if (scheme == AyahCardTextColorScheme.PURE_WHITE || scheme == AyahCardTextColorScheme.CLASSIC_GOLD) {
                  Color.Black
                } else {
                  Color.White
                },
                modifier = Modifier.size(14.dp)
              )
            }
          }
        }
        val isCustomSelected = activeScheme == AyahCardTextColorScheme.CUSTOM
        val customPreview = Color(if (isArabic) customArabicColorInt else customTranslationColorInt)
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(customPreview)
            .border(
              width = if (isCustomSelected) 2.5.dp else 1.dp,
              color = if (isCustomSelected) palette.accentContent else palette.border,
              shape = CircleShape
            )
            .clickable(onClick = onOpenColorPicker),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Palette,
            contentDescription = stringResource(R.string.share_custom_color),
            tint = if (customPreview.luminance() < 0.4f) Color.White else Color(0xFF212529),
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun SizeStepButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  description: String,
  enabled: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  Box(
    modifier = Modifier
      .size(34.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(palette.surfaceElevated)
      .clickable(enabled = enabled, onClick = onClick)
      .semantics { contentDescription = description },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (enabled) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f),
      modifier = Modifier.size(16.dp)
    )
  }
}

@Composable
private fun FontTile(
  sample: String,
  sampleFamily: FontFamily,
  sampleSize: Int,
  label: String,
  selected: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalShareStudioPalette.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (selected) palette.accentContent.copy(alpha = if (palette.isDark) 0.18f else 0.09f) else palette.surfaceElevated,
    border = BorderStroke(
      width = if (selected) 1.5.dp else 1.dp,
      color = if (selected) palette.accentContent else palette.subtleBorder
    ),
    modifier = Modifier
      .clickable(onClick = onClick)
      .semantics {
        contentDescription = label
        this.selected = selected
      }
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text(
        text = sample,
        fontFamily = sampleFamily,
        fontSize = sampleSize.sp,
        color = palette.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(min = 64.dp, max = 150.dp)
      )
      Text(
        text = label,
        color = if (selected) palette.accentContent else palette.textMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}
