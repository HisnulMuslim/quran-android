package com.quran.myprayers.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.quran.myprayers.core.WidgetTheme

private val CharcoalColors = darkColorScheme(
  primary = Color(0xFF6FD3B8),
  onPrimary = Color(0xFF0A241D),
  primaryContainer = Color(0xFF1E3B34),
  onPrimaryContainer = Color(0xFFD6F7EE),
  secondary = Color(0xFFE8C987),
  onSecondary = Color(0xFF281F0A),
  background = Color(0xFF141416),
  onBackground = Color(0xFFECEEF2),
  surface = Color(0xFF1C1C1F),
  onSurface = Color(0xFFECEEF2),
  surfaceVariant = Color(0xFF25262B),
  onSurfaceVariant = Color(0xFFA6AAB6),
  outline = Color(0xFF3A3C46),
  outlineVariant = Color(0xFF2A2B32),
  error = Color(0xFFE57373)
)

private val CharcoalGoldColors = darkColorScheme(
  primary = Color(0xFFE8C987),
  onPrimary = Color(0xFF281F0A),
  primaryContainer = Color(0xFF3B321F),
  onPrimaryContainer = Color(0xFFF9EED4),
  secondary = Color(0xFFE8C987),
  onSecondary = Color(0xFF281F0A),
  background = Color(0xFF141416),
  onBackground = Color(0xFFECEEF2),
  surface = Color(0xFF1C1C1F),
  onSurface = Color(0xFFECEEF2),
  surfaceVariant = Color(0xFF25262B),
  onSurfaceVariant = Color(0xFFA6AAB6),
  outline = Color(0xFF3A3C46),
  outlineVariant = Color(0xFF2A2B32),
  error = Color(0xFFE57373)
)

private val FrostedGlassColors = darkColorScheme(
  primary = Color(0xFF7D8CE0),
  onPrimary = Color(0xFF0F1326),
  primaryContainer = Color(0xFF282E4A),
  onPrimaryContainer = Color(0xFFDDE1FF),
  secondary = Color(0xFFE8C987),
  onSecondary = Color(0xFF281F0A),
  background = Color(0xFF101218),
  onBackground = Color(0xFFFFFFFF),
  surface = Color(0xFF181B24),
  onSurface = Color(0xFFFFFFFF),
  surfaceVariant = Color(0xFF232734),
  onSurfaceVariant = Color(0xFFB0B6C8),
  outline = Color(0xFF3A3F52),
  outlineVariant = Color(0xFF2B2F3E),
  error = Color(0xFFE57373)
)

private val MidnightGoldColors = darkColorScheme(
  primary = Color(0xFF7CC4FA),
  onPrimary = Color(0xFF0A2033),
  primaryContainer = Color(0xFF1A3656),
  onPrimaryContainer = Color(0xFFD6EEFF),
  secondary = Color(0xFFE8C987),
  onSecondary = Color(0xFF281F0A),
  background = Color(0xFF0D1628),
  onBackground = Color(0xFFFFFFFF),
  surface = Color(0xFF132038),
  onSurface = Color(0xFFFFFFFF),
  surfaceVariant = Color(0xFF1C2D4D),
  onSurfaceVariant = Color(0xFFA6B8D4),
  outline = Color(0xFF2D4366),
  outlineVariant = Color(0xFF203352),
  error = Color(0xFFE57373)
)

private val EmeraldColors = darkColorScheme(
  primary = Color(0xFF6FD3B8),
  onPrimary = Color(0xFF07221C),
  primaryContainer = Color(0xFF1A4E41),
  onPrimaryContainer = Color(0xFFD6F7EE),
  secondary = Color(0xFFE8C987),
  onSecondary = Color(0xFF281F0A),
  background = Color(0xFF07221C),
  onBackground = Color(0xFFFFFFFF),
  surface = Color(0xFF0D332B),
  onSurface = Color(0xFFFFFFFF),
  surfaceVariant = Color(0xFF15453A),
  onSurfaceVariant = Color(0xFFA8CFC4),
  outline = Color(0xFF285C4E),
  outlineVariant = Color(0xFF1D4A3E),
  error = Color(0xFFE57373)
)

private val LightColors = lightColorScheme(
  primary = Color(0xFF4758B8),
  onPrimary = Color(0xFFFFFFFF),
  primaryContainer = Color(0xFFE1E5FF),
  onPrimaryContainer = Color(0xFF15205C),
  secondary = Color(0xFF9A6B1E),
  onSecondary = Color(0xFFFFFFFF),
  background = Color(0xFFF6F7FA),
  onBackground = Color(0xFF181A20),
  surface = Color(0xFFFFFFFF),
  onSurface = Color(0xFF181A20),
  surfaceVariant = Color(0xFFECEEF5),
  onSurfaceVariant = Color(0xFF5A5F70),
  outline = Color(0xFFC8CCD9),
  outlineVariant = Color(0xFFE2E5EE),
  error = Color(0xFFC62828)
)

@Composable
fun MyPrayersTheme(
  widgetTheme: WidgetTheme = WidgetTheme.CHARCOAL,
  content: @Composable () -> Unit
) {
  val scheme = when (widgetTheme) {
    WidgetTheme.CHARCOAL -> CharcoalColors
    WidgetTheme.CHARCOAL_GOLD -> CharcoalGoldColors
    WidgetTheme.FROSTED_GLASS -> FrostedGlassColors
    WidgetTheme.MIDNIGHT_GOLD -> MidnightGoldColors
    WidgetTheme.EMERALD -> EmeraldColors
    WidgetTheme.LIGHT -> LightColors
  }
  val isLight = widgetTheme == WidgetTheme.LIGHT
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = isLight
      controller.isAppearanceLightNavigationBars = isLight
    }
  }
  MaterialTheme(
    colorScheme = scheme,
    content = content
  )
}
