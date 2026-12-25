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

// The app's own palette, "sage and stone": a forest-green accent on soft stone neutrals.
private val LightColors =
  lightColorScheme(
    primary = Color(0xFF2F6B4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EADD),
    onPrimaryContainer = Color(0xFF0F3321),
    secondary = Color(0xFF5F6661),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E8E3),
    onSecondaryContainer = Color(0xFF1E2420),
    // Warm sand, for notices that ask for attention without alarming.
    tertiary = Color(0xFF6F5F36),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF3EDDC),
    onTertiaryContainer = Color(0xFF3B321D),
    background = Color(0xFFF8F8F5),
    onBackground = Color(0xFF1B1D1B),
    surface = Color(0xFFF8F8F5),
    onSurface = Color(0xFF1B1D1B),
    surfaceVariant = Color(0xFFECEEE9),
    onSurfaceVariant = Color(0xFF5E635F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F4F0),
    surfaceContainer = Color(0xFFEEEFEA),
    surfaceContainerHigh = Color(0xFFE8E9E4),
    surfaceContainerHighest = Color(0xFFE1E3DD),
    inverseSurface = Color(0xFF2E312F),
    inverseOnSurface = Color(0xFFF1F2EE),
    outline = Color(0xFF878C87),
    outlineVariant = Color(0xFFDDE0DA),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF8E6E2),
    onErrorContainer = Color(0xFF5A1D16),
  )

private val DarkColors =
  darkColorScheme(
    primary = Color(0xFF8FD1AC),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF1F4A35),
    onPrimaryContainer = Color(0xFFC6EFD6),
    secondary = Color(0xFFB8C0BA),
    onSecondary = Color(0xFF232825),
    secondaryContainer = Color(0xFF39403B),
    onSecondaryContainer = Color(0xFFE2E8E3),
    tertiary = Color(0xFFD9C89B),
    onTertiary = Color(0xFF3A3016),
    tertiaryContainer = Color(0xFF3B3628),
    onTertiaryContainer = Color(0xFFEFE5CB),
    background = Color(0xFF1D1F1E),
    onBackground = Color(0xFFE9ECE8),
    surface = Color(0xFF1D1F1E),
    onSurface = Color(0xFFE9ECE8),
    // Not the same as surfaceContainerHigh: Compose picks the text colour by the surface's colour, and
    // would then draw the words on cards in the quieter grey.
    surfaceVariant = Color(0xFF303432),
    onSurfaceVariant = Color(0xFFB4BAB5),
    surfaceContainerLowest = Color(0xFF171918),
    surfaceContainerLow = Color(0xFF222524),
    surfaceContainer = Color(0xFF272A29),
    surfaceContainerHigh = Color(0xFF2F3331),
    surfaceContainerHighest = Color(0xFF3A3E3C),
    inverseSurface = Color(0xFFE9ECE8),
    inverseOnSurface = Color(0xFF242826),
    outline = Color(0xFF8A908B),
    outlineVariant = Color(0xFF414643),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF4A2D2A),
    onErrorContainer = Color(0xFFF6DAD5),
  )

/** A card or box that sits on the page: white in light mode, a lifted grey in dark mode. */
val ColorScheme.raised: Color
  get() = if (background.luminance() > 0.5f) surfaceContainerLowest else surfaceContainerHigh

/** A card on a settings page: white in light mode, one step up from the page in dark mode. */
val ColorScheme.card: Color
  get() = if (background.luminance() > 0.5f) surfaceContainerLowest else surfaceContainer

private val AppShapes =
  Shapes(
    extraSmall = RoundedCornerShape(12.dp),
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
      titleMedium = base.titleMedium.copy(letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold),
      titleSmall = base.titleSmall.copy(letterSpacing = 0.sp),
      // Android's usual letter spacing is wide for reading whole sentences.
      bodyLarge = base.bodyLarge.copy(letterSpacing = 0.1.sp),
      bodyMedium = base.bodyMedium.copy(letterSpacing = 0.1.sp),
      bodySmall = base.bodySmall.copy(letterSpacing = 0.15.sp, lineHeight = 17.sp),
      labelMedium = base.labelMedium.copy(letterSpacing = 0.2.sp),
      labelSmall = base.labelSmall.copy(letterSpacing = 0.2.sp),
    )
  }

/** The style of an answer's body text. */
val AnswerTextStyle: TextStyle
  @Composable
  get() =
    MaterialTheme.typography.bodyLarge.copy(
      fontFamily = ReadingFont,
      fontSize = 17.sp,
      lineHeight = 27.sp,
      letterSpacing = 0.sp,
    )

/**
 * The app's look: quiet and roomy, in light or dark. The person picks Light, Dark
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
