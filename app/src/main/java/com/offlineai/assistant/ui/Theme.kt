package com.offlineai.assistant.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offlineai.assistant.ThemeMode

// A calm, warm palette: ivory paper and soft ink, with a terracotta accent.
private val LightColors =
  lightColorScheme(
    primary = Color(0xFFB0552F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF6E3D9),
    onPrimaryContainer = Color(0xFF4A1E0C),
    secondary = Color(0xFF6B6862),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE8DE),
    onSecondaryContainer = Color(0xFF2A2925),
    tertiary = Color(0xFF5C6B4E),
    background = Color(0xFFFAF8F3),
    onBackground = Color(0xFF1E1D1A),
    surface = Color(0xFFFAF8F3),
    onSurface = Color(0xFF1E1D1A),
    surfaceVariant = Color(0xFFEEEAE0),
    onSurfaceVariant = Color(0xFF66635C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F3ED),
    surfaceContainer = Color(0xFFF0EDE6),
    surfaceContainerHigh = Color(0xFFE9E6DE),
    surfaceContainerHighest = Color(0xFFE2DED5),
    inverseSurface = Color(0xFF32312D),
    inverseOnSurface = Color(0xFFF4F1EA),
    outline = Color(0xFF8E8A82),
    outlineVariant = Color(0xFFE0DCD2),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
  )

private val DarkColors =
  darkColorScheme(
    primary = Color(0xFFDB8361),
    onPrimary = Color(0xFF1F0D06),
    primaryContainer = Color(0xFF5B2C1A),
    onPrimaryContainer = Color(0xFFFFDCCD),
    secondary = Color(0xFFBAB6AC),
    onSecondary = Color(0xFF262522),
    secondaryContainer = Color(0xFF3D3B37),
    onSecondaryContainer = Color(0xFFEFECE5),
    tertiary = Color(0xFFB4C4A2),
    background = Color(0xFF252422),
    onBackground = Color(0xFFEFECE5),
    surface = Color(0xFF252422),
    onSurface = Color(0xFFEFECE5),
    surfaceVariant = Color(0xFF363431),
    onSurfaceVariant = Color(0xFFB5B1A7),
    surfaceContainerLowest = Color(0xFF1C1B19),
    surfaceContainerLow = Color(0xFF2A2927),
    surfaceContainer = Color(0xFF2F2E2B),
    surfaceContainerHigh = Color(0xFF363431),
    surfaceContainerHighest = Color(0xFF403E3A),
    inverseSurface = Color(0xFFEFECE5),
    inverseOnSurface = Color(0xFF2A2927),
    outline = Color(0xFF8D8980),
    outlineVariant = Color(0xFF46443F),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
  )

/** A card or box that sits on the page: white in light mode, a lifted grey in dark mode. */
val ColorScheme.raised: Color
  get() = if (background.luminance() > 0.5f) surfaceContainerLowest else surfaceContainerHigh

private val AppShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
  )

/** Answers and the greeting are set in a book-like serif; buttons and labels stay plain. */
val ReadingFont: FontFamily = FontFamily.Serif

private val AppTypography =
  Typography().let { base ->
    base.copy(
      headlineMedium =
        base.headlineMedium.copy(fontFamily = ReadingFont, fontWeight = FontWeight.Normal),
      headlineSmall =
        base.headlineSmall.copy(fontFamily = ReadingFont, fontWeight = FontWeight.Normal),
      titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Medium),
    )
  }

/** The style of an answer's body text. */
val AnswerTextStyle: TextStyle
  @Composable
  get() =
    MaterialTheme.typography.bodyLarge.copy(
      fontFamily = ReadingFont,
      fontSize = 17.sp,
      lineHeight = 26.sp,
    )

/**
 * The app's look: warm, quiet and roomy, in light or dark. The person picks Light, Dark
 * or "Follow the phone" in the settings. All text sizes follow the phone's font size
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
    typography = AppTypography,
    content = content,
  )
}
