package com.quran.myprayers.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.quran.myprayers.core.AppThemeMode

private val DarkColors = darkColorScheme(
  primary = Color(0xFF7D8CE0),
  onPrimary = Color(0xFF0F1326),
  primaryContainer = Color(0xFF282E4A),
  onPrimaryContainer = Color(0xFFDDE1FF),
  secondary = Color(0xFF9EA6C8),
  onSecondary = Color(0xFF171A26),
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

private val LightColors = lightColorScheme(
  primary = Color(0xFF4758B8),
  onPrimary = Color(0xFFFFFFFF),
  primaryContainer = Color(0xFFE1E5FF),
  onPrimaryContainer = Color(0xFF15205C),
  secondary = Color(0xFF5A627A),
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
  themeMode: AppThemeMode = AppThemeMode.DARK,
  content: @Composable () -> Unit
) {
  val isDark = when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }
  MaterialTheme(
    colorScheme = if (isDark) DarkColors else LightColors,
    content = content
  )
}
