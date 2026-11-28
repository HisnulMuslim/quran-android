package com.quran.mobile.feature.sharestudio

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
internal data class ShareStudioPalette(
  val isDark: Boolean,
  val windowBackground: Color,
  val surface: Color,
  val surfaceElevated: Color,
  val segmentedTrack: Color,
  val segmentedThumb: Color,
  val border: Color,
  val subtleBorder: Color,
  val previewPillBorder: Color,
  val divider: Color,
  val stageDivider: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val textMuted: Color,
  val iconDisabled: Color,
  val accentSolid: Color,
  val accentContent: Color,
  val primaryCta: Color,
  val thumbPlaceholder: Color
)

internal val LightShareStudioPalette = ShareStudioPalette(
  isDark = false,
  windowBackground = Color(0xFFF2F2F7),
  surface = Color.White,
  surfaceElevated = Color(0xFFF1F3F5),
  segmentedTrack = Color(0xFFE5E5EA),
  segmentedThumb = Color.White,
  border = Color(0xFFCED4DA),
  subtleBorder = Color(0xFFDEE2E6),
  previewPillBorder = Color(0xFFD0D5DD),
  divider = Color(0xFFE9ECEF),
  stageDivider = Color(0xFFE2E6EA),
  textPrimary = Color(0xFF212529),
  textSecondary = Color(0xFF495057),
  textMuted = Color(0xFF6C757D),
  iconDisabled = Color(0xFFADB5BD),
  accentSolid = Color(0xFF0E5A47),
  accentContent = Color(0xFF0E5A47),
  primaryCta = Color(0xFF1FA661),
  thumbPlaceholder = Color(0xFFE9ECEF)
)

internal val DarkShareStudioPalette = ShareStudioPalette(
  isDark = true,
  windowBackground = Color(0xFF121212),
  surface = Color(0xFF1E1E1E),
  surfaceElevated = Color(0xFF282828),
  segmentedTrack = Color(0xFF242424),
  segmentedThumb = Color(0xFF343A38),
  border = Color(0xFF3A3A3C),
  subtleBorder = Color(0xFF2E2E2E),
  previewPillBorder = Color(0xFF3A3A3C),
  divider = Color(0xFF2A2A2A),
  stageDivider = Color(0xFF262626),
  textPrimary = Color(0xFFECECEC),
  textSecondary = Color(0xFFB5BEBB),
  textMuted = Color(0xFF939E9A),
  iconDisabled = Color(0xFF5A5E5D),
  accentSolid = Color(0xFF0E5A47),
  accentContent = Color(0xFF6DD5B0),
  primaryCta = Color(0xFF1FA661),
  thumbPlaceholder = Color(0xFF262626)
)

internal val LocalShareStudioPalette = staticCompositionLocalOf { LightShareStudioPalette }

internal fun resolveShareStudioColorScheme(palette: ShareStudioPalette): ColorScheme {
  return if (palette.isDark) {
    darkColorScheme(
      primary = palette.accentContent,
      onPrimary = Color(0xFF022B24),
      secondary = palette.primaryCta,
      onSecondary = Color.White,
      surface = palette.surface,
      onSurface = palette.textPrimary,
      surfaceVariant = palette.surfaceElevated,
      onSurfaceVariant = palette.textSecondary,
      background = palette.windowBackground,
      onBackground = palette.textPrimary,
      outline = palette.border,
      outlineVariant = palette.subtleBorder
    )
  } else {
    lightColorScheme(
      primary = palette.accentSolid,
      onPrimary = Color.White,
      secondary = palette.primaryCta,
      onSecondary = Color.White,
      surface = palette.surface,
      onSurface = palette.textPrimary,
      surfaceVariant = palette.surfaceElevated,
      onSurfaceVariant = palette.textSecondary,
      background = palette.windowBackground,
      onBackground = palette.textPrimary,
      outline = palette.border,
      outlineVariant = palette.subtleBorder
    )
  }
}

@Composable
internal fun ShareStudioTheme(
  darkTheme: Boolean,
  content: @Composable () -> Unit
) {
  val palette = if (darkTheme) DarkShareStudioPalette else LightShareStudioPalette
  CompositionLocalProvider(LocalShareStudioPalette provides palette) {
    MaterialTheme(
      colorScheme = resolveShareStudioColorScheme(palette),
      content = content
    )
  }
}
