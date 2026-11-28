package com.hisnulmuslimdua.reels

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings

@Immutable
data class ReelsUiPalette(
  val isDark: Boolean,
  val background: Color,
  val toolbarBg: Color,
  val tabStripBg: Color,
  val tabIndicator: Color,
  val headerRowBg: Color,
  val rowSurface: Color,
  val cardSurface: Color,
  val surfaceElevated: Color,
  val continueBg: Color,
  val continueStroke: Color,
  val emeraldDeep: Color,
  val emeraldMid: Color,
  val emeraldAccent: Color,
  val goldAccent: Color,
  val badgeBg: Color,
  val badgeText: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val cardStroke: Color,
  val rowDivider: Color,
  val searchFieldBg: Color
)

@Immutable
data class ReaderChromeColors(
  val canvasBg: Color,
  val topBarBg: Color,
  val bottomBarBg: Color,
  val onBarText: Color,
  val onBarSecondary: Color,
  val barBorder: Color,
  val accent: Color,
  val chipBg: Color,
  val isDarkCanvas: Boolean
)

val LightReelsPalette = ReelsUiPalette(
  isDark = false,
  background = Color(0xFFF4F3ED),
  toolbarBg = Color(0xFFFFFDF9),
  tabStripBg = Color(0xFF022B24),
  tabIndicator = Color(0xFFFFAF00),
  headerRowBg = Color(0xFFEBEAE3),
  rowSurface = Color(0xFFF4F3ED),
  cardSurface = Color(0xFFFFFDF9),
  surfaceElevated = Color(0xFFECEAE2),
  continueBg = Color(0xFFEAF3EE),
  continueStroke = Color(0x260D423A),
  emeraldDeep = Color(0xFF022B24),
  emeraldMid = Color(0xFF0D423A),
  emeraldAccent = Color(0xFF022B24),
  goldAccent = Color(0xFFA67C52),
  badgeBg = Color(0x140D423A),
  badgeText = Color(0xFF022B24),
  textPrimary = Color(0xFF022B24),
  textSecondary = Color(0xFF0D423A),
  cardStroke = Color(0x260D423A),
  rowDivider = Color(0x180D423A),
  searchFieldBg = Color(0xFFECEAE2)
)

val DarkReelsPalette = ReelsUiPalette(
  isDark = true,
  background = Color(0xFF121212),
  toolbarBg = Color(0xFF0A1A14),
  tabStripBg = Color(0xFF022B24),
  tabIndicator = Color(0xFFFFAF00),
  headerRowBg = Color(0xFF181818),
  rowSurface = Color(0xFF121212),
  cardSurface = Color(0xFF1E1E1E),
  surfaceElevated = Color(0xFF242424),
  continueBg = Color(0xFF1C1C1C),
  continueStroke = Color(0xFF2E2E2E),
  emeraldDeep = Color(0xFF022B24),
  emeraldMid = Color(0xFF0D423A),
  emeraldAccent = Color(0xFF80CBC4),
  goldAccent = Color(0xFFDAB470),
  badgeBg = Color(0xFF1F1F1F),
  badgeText = Color(0xFF80CBC4),
  textPrimary = Color(0xFFECECEC),
  textSecondary = Color(0xFFA5B8B3),
  cardStroke = Color(0xFF2E2E2E),
  rowDivider = Color(0xFF242424),
  searchFieldBg = Color(0xFF1E1E1E)
)

val LocalReelsPalette = staticCompositionLocalOf { LightReelsPalette }

fun resolveReelsColorScheme(palette: ReelsUiPalette): ColorScheme {
  return if (palette.isDark) {
    darkColorScheme(
      primary = palette.emeraldAccent,
      onPrimary = Color(0xFF022B24),
      secondary = palette.goldAccent,
      background = palette.background,
      onBackground = palette.textPrimary,
      surface = palette.cardSurface,
      onSurface = palette.textPrimary,
      surfaceVariant = palette.surfaceElevated,
      onSurfaceVariant = palette.textSecondary,
      outlineVariant = palette.cardStroke
    )
  } else {
    lightColorScheme(
      primary = palette.emeraldAccent,
      onPrimary = Color.White,
      secondary = palette.goldAccent,
      background = palette.background,
      onBackground = palette.textPrimary,
      surface = palette.cardSurface,
      onSurface = palette.textPrimary,
      surfaceVariant = palette.surfaceElevated,
      onSurfaceVariant = palette.textSecondary,
      outlineVariant = palette.cardStroke
    )
  }
}

fun resolveReaderChromeColors(readingTheme: Int): ReaderChromeColors {
  return when (readingTheme) {
    TranslationViewStyleSettings.THEME_NIGHT -> ReaderChromeColors(
      canvasBg = Color(0xFF101010),
      topBarBg = Color(0xFF0A1A14),
      bottomBarBg = Color(0xFF181818),
      onBarText = Color(0xFFECECEC),
      onBarSecondary = Color(0xFFA5B8B3),
      barBorder = Color(0xFF262626),
      accent = Color(0xFF80CBC4),
      chipBg = Color(0xFF1E1E1E),
      isDarkCanvas = true
    )
    TranslationViewStyleSettings.THEME_SLATE -> ReaderChromeColors(
      canvasBg = Color(0xFF1E242B),
      topBarBg = Color(0xFF192027),
      bottomBarBg = Color(0xFF232A33),
      onBarText = Color(0xFFF0F4F8),
      onBarSecondary = Color(0xFFA0B0C0),
      barBorder = Color(0xFF333C47),
      accent = Color(0xFF80CBC4),
      chipBg = Color(0xFF2A323D),
      isDarkCanvas = true
    )
    TranslationViewStyleSettings.THEME_SEPIA -> ReaderChromeColors(
      canvasBg = Color(0xFFFFFDF9),
      topBarBg = Color(0xFF022B24),
      bottomBarBg = Color(0xFFFFFDF9),
      onBarText = Color(0xFF022B24),
      onBarSecondary = Color(0xFF0D423A),
      barBorder = Color(0x260D423A),
      accent = Color(0xFF022B24),
      chipBg = Color(0xFFEEF5F2),
      isDarkCanvas = false
    )
    TranslationViewStyleSettings.THEME_SAGE -> ReaderChromeColors(
      canvasBg = Color(0xFFEEF5F0),
      topBarBg = Color(0xFF022B24),
      bottomBarBg = Color(0xFFE7F0EA),
      onBarText = Color(0xFF022B24),
      onBarSecondary = Color(0xFF0D423A),
      barBorder = Color(0xFFCFDFD5),
      accent = Color(0xFF022B24),
      chipBg = Color(0xFFDCEAE1),
      isDarkCanvas = false
    )
    else -> ReaderChromeColors(
      canvasBg = Color(0xFFFFFFFF),
      topBarBg = Color(0xFF022B24),
      bottomBarBg = Color(0xFFFFFFFF),
      onBarText = Color(0xFF022B24),
      onBarSecondary = Color(0xFF0D423A),
      barBorder = Color(0xFFE3E2DC),
      accent = Color(0xFF022B24),
      chipBg = Color(0xFFEEF5F2),
      isDarkCanvas = false
    )
  }
}

object ReelsComposeFonts {
  private val cache = mutableMapOf<String, FontFamily>()

  fun arabicFontFamily(
    context: Context,
    assetName: String = TranslationViewStyleSettings.FONT_HAFS_BOLD
  ): FontFamily {
    if (assetName == TranslationViewStyleSettings.FONT_SYSTEM) return FontFamily.Default
    return cache.getOrPut(assetName) {
      runCatching {
        Typeface.createFromAsset(context.assets, assetName)
        FontFamily(Font(path = assetName, assetManager = context.assets))
      }.getOrElse { FontFamily.Default }
    }
  }
}

@Composable
fun ReelsAppTheme(
  darkTheme: Boolean,
  content: @Composable () -> Unit
) {
  val palette = if (darkTheme) DarkReelsPalette else LightReelsPalette
  androidx.compose.runtime.CompositionLocalProvider(LocalReelsPalette provides palette) {
    MaterialTheme(
      colorScheme = resolveReelsColorScheme(palette),
      content = content
    )
  }
}
