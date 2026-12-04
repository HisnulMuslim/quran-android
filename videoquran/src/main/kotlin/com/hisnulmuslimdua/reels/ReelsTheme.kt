package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.compose.material3.ColorScheme
import java.util.concurrent.ConcurrentHashMap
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
  val searchFieldBg: Color,
  val accentFill: Color = emeraldAccent,
  val onAccentFill: Color = Color.White,
  val iconNeutral: Color = textSecondary,
  val sliderTrackActive: Color = accentFill,
  val sliderThumb: Color = onAccentFill,
  val activeBorder: Color = emeraldAccent,
  val sheetTopRim: Color = cardStroke,
  val pillActionBg: Color = badgeBg,
  val pillActionBorder: Color = cardStroke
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
  background = Color(0xFFF6F4EE),
  toolbarBg = Color(0xFFFDFBF6),
  tabStripBg = Color(0xFF08221B),
  tabIndicator = Color(0xFF0E4A38),
  headerRowBg = Color(0xFFEEEAE0),
  rowSurface = Color(0xFFF6F4EE),
  cardSurface = Color(0xFFFFFFFF),
  surfaceElevated = Color(0xFFF1EDE2),
  continueBg = Color(0xFFEEF4F1),
  continueStroke = Color(0x330E4A38),
  emeraldDeep = Color(0xFF08221B),
  emeraldMid = Color(0xFF0E3F30),
  emeraldAccent = Color(0xFF0E4A38),
  goldAccent = Color(0xFF0E4A38),
  badgeBg = Color(0xFFE7EFEA),
  badgeText = Color(0xFF0E4A38),
  textPrimary = Color(0xFF0C1F19),
  textSecondary = Color(0xFF475B53),
  cardStroke = Color(0x1F0E3F30),
  rowDivider = Color(0x140C1F19),
  searchFieldBg = Color(0xFFEEEAE0),
  accentFill = Color(0xFF0E3F30),
  onAccentFill = Color.White,
  iconNeutral = Color(0xFF0E4A38),
  sliderTrackActive = Color(0xFF0E3F30),
  sliderThumb = Color(0xFF0E3F30),
  activeBorder = Color(0xFF0E4A38),
  sheetTopRim = Color(0x240E3F30),
  pillActionBg = Color(0xFFE7EFEA),
  pillActionBorder = Color(0x2E0E3F30)
)

val ObsidianEmeraldDarkPalette = ReelsUiPalette(
  isDark = true,
  background = Color(0xFF101212),
  toolbarBg = Color(0xFF141515),
  tabStripBg = Color(0xFF0A241B),
  tabIndicator = Color(0xFFECECEC),
  headerRowBg = Color(0xFF151616),
  rowSurface = Color(0xFF101212),
  cardSurface = Color(0xFF1A1B1B),
  surfaceElevated = Color(0xFF232425),
  continueBg = Color(0xFF1A1C1B),
  continueStroke = Color(0xFF2D2E30),
  emeraldDeep = Color(0xFF0A2A20),
  emeraldMid = Color(0xFF0E4738),
  emeraldAccent = Color(0xFFECECEC),
  goldAccent = Color(0xFFE4E5E5),
  badgeBg = Color(0xFF242626),
  badgeText = Color(0xFFD4D7D6),
  textPrimary = Color(0xFFECECEC),
  textSecondary = Color(0xFFA0A5A3),
  cardStroke = Color(0xFF2E3032),
  rowDivider = Color(0xFF232526),
  searchFieldBg = Color(0xFF1F2021),
  accentFill = Color(0xFF0E5A47),
  onAccentFill = Color(0xFFF4F7F6),
  iconNeutral = Color(0xFFB3B8B6),
  sliderTrackActive = Color(0xFF146B55),
  sliderThumb = Color(0xFFF4F7F6),
  activeBorder = Color(0xFF1C755E),
  sheetTopRim = Color(0xFF3A3D40),
  pillActionBg = Color(0xFF2B2E30),
  pillActionBorder = Color(0xFF3E4245)
)

val SmokedEspressoDarkPalette = ReelsUiPalette(
  isDark = true,
  background = Color(0xFF110F0D),
  toolbarBg = Color(0xFF151310),
  tabStripBg = Color(0xFF0A241B),
  tabIndicator = Color(0xFFF2EFE9),
  headerRowBg = Color(0xFF161411),
  rowSurface = Color(0xFF110F0D),
  cardSurface = Color(0xFF191614),
  surfaceElevated = Color(0xFF221F1C),
  continueBg = Color(0xFF1B1F1B),
  continueStroke = Color(0xFF2E433B),
  emeraldDeep = Color(0xFF0A241B),
  emeraldMid = Color(0xFF113A2D),
  emeraldAccent = Color(0xFFF2EFE9),
  goldAccent = Color(0xFFEAE5DC),
  badgeBg = Color(0xFF24211D),
  badgeText = Color(0xFFDBD5CB),
  textPrimary = Color(0xFFF2EFE9),
  textSecondary = Color(0xFFA6A096),
  cardStroke = Color(0xFF332E29),
  rowDivider = Color(0xFF23201D),
  searchFieldBg = Color(0xFF1D1A17),
  accentFill = Color(0xFF0E5A47),
  onAccentFill = Color(0xFFF5F2EC),
  iconNeutral = Color(0xFFB8B2A8),
  sliderTrackActive = Color(0xFF146B55),
  sliderThumb = Color(0xFFF5F2EC),
  activeBorder = Color(0xFF1C755E),
  sheetTopRim = Color(0xFF423C36),
  pillActionBg = Color(0xFF2D2824),
  pillActionBorder = Color(0xFF423B35)
)

val DarkReelsPalette = ObsidianEmeraldDarkPalette

fun resolveDarkReelsPalette(darkStyle: Int): ReelsUiPalette = when (darkStyle) {
  ReelsPreferences.DARK_STYLE_SMOKED_ESPRESSO -> SmokedEspressoDarkPalette
  else -> ObsidianEmeraldDarkPalette
}

val LocalReelsPalette = staticCompositionLocalOf { LightReelsPalette }

fun resolveReelsColorScheme(palette: ReelsUiPalette): ColorScheme {
  return if (palette.isDark) {
    darkColorScheme(
      primary = palette.emeraldAccent,
      onPrimary = Color(0xFF0D231C),
      primaryContainer = palette.accentFill,
      onPrimaryContainer = palette.onAccentFill,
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

fun resolveReaderChromeColors(
  readingTheme: Int,
  darkStyle: Int = ReelsPreferences.DARK_STYLE_OBSIDIAN_EMERALD
): ReaderChromeColors {
  return when (readingTheme) {
    TranslationViewStyleSettings.THEME_NIGHT -> {
      if (darkStyle == ReelsPreferences.DARK_STYLE_SMOKED_ESPRESSO) {
        ReaderChromeColors(
          canvasBg = Color(0xFF110F0D),
          topBarBg = Color(0xFF151310),
          bottomBarBg = Color(0xFF181614),
          onBarText = Color(0xFFF2EFE9),
          onBarSecondary = Color(0xFFA6A096),
          barBorder = Color(0xFF2E2A26),
          accent = Color(0xFFF2EFE9),
          chipBg = Color(0xFF211E1B),
          isDarkCanvas = true
        )
      } else {
        ReaderChromeColors(
          canvasBg = Color(0xFF101212),
          topBarBg = Color(0xFF141515),
          bottomBarBg = Color(0xFF1A1B1B),
          onBarText = Color(0xFFECECEC),
          onBarSecondary = Color(0xFFA0A5A3),
          barBorder = Color(0xFF2C2E30),
          accent = Color(0xFFECECEC),
          chipBg = Color(0xFF232425),
          isDarkCanvas = true
        )
      }
    }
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
  private val cache = ConcurrentHashMap<String, FontFamily>()

  fun arabicFontFamily(
    context: Context,
    assetName: String = TranslationViewStyleSettings.FONT_HAFS_BOLD
  ): FontFamily {
    if (assetName == TranslationViewStyleSettings.FONT_SYSTEM) return FontFamily.Default
    val assets = (context.applicationContext ?: context).assets
    return cache.computeIfAbsent(assetName) {
      runCatching {
        FontFamily(Font(path = assetName, assetManager = assets))
      }.getOrElse { FontFamily.Default }
    }
  }
}

@Composable
fun ReelsAppTheme(
  darkTheme: Boolean,
  darkStyle: Int = ReelsPreferences.DARK_STYLE_OBSIDIAN_EMERALD,
  content: @Composable () -> Unit
) {
  val palette = if (darkTheme) resolveDarkReelsPalette(darkStyle) else LightReelsPalette
  androidx.compose.runtime.CompositionLocalProvider(LocalReelsPalette provides palette) {
    MaterialTheme(
      colorScheme = resolveReelsColorScheme(palette),
      content = content
    )
  }
}
