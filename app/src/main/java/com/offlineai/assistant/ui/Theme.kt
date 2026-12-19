package com.offlineai.assistant.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.ThemeMode

private val LightColors =
  lightColorScheme(
    primary = Color(0xFF2F5DD0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0B2260),
    secondary = Color(0xFF5B6478),
    secondaryContainer = Color(0xFFD3DEFB),
    onSecondaryContainer = Color(0xFF1A2133),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFF8F9FC),
    onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFECEEF4),
    onSurfaceVariant = Color(0xFF494E5C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F4F9),
    surfaceContainer = Color(0xFFEEF0F6),
    surfaceContainerHigh = Color(0xFFE8EBF2),
    surfaceContainerHighest = Color(0xFFE2E6EF),
    outline = Color(0xFF777C8A),
    outlineVariant = Color(0xFFCBCFDB),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
  )

private val DarkColors =
  darkColorScheme(
    primary = Color(0xFFAFC4FF),
    onPrimary = Color(0xFF0B2260),
    primaryContainer = Color(0xFF2A4390),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFC0C7DA),
    secondaryContainer = Color(0xFF34477D),
    onSecondaryContainer = Color(0xFFDCE2F5),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E5EC),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E5EC),
    surfaceVariant = Color(0xFF262A34),
    onSurfaceVariant = Color(0xFFC5C9D6),
    surfaceContainerLowest = Color(0xFF0C0E12),
    surfaceContainerLow = Color(0xFF161920),
    surfaceContainer = Color(0xFF1B1E26),
    surfaceContainerHigh = Color(0xFF242832),
    surfaceContainerHighest = Color(0xFF2E323E),
    outline = Color(0xFF8E93A2),
    outlineVariant = Color(0xFF454A58),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
  )

private val AppShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
  )

/**
 * The app's look: a clean light or dark colour scheme. The person picks Light, Dark or
 * "Follow the phone" in the settings. All text sizes follow the phone's font size
 * setting (large text is supported).
 */
@Composable
fun OfflineAiTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
  val dark =
    when (mode) {
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
  MaterialTheme(
    colorScheme = if (dark) DarkColors else LightColors,
    shapes = AppShapes,
    content = content,
  )
}
