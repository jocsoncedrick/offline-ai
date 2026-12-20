package com.offlineai.assistant

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which colours the app uses. */
enum class ThemeMode(val label: String) {
  SYSTEM("Follow phone"),
  LIGHT("Light"),
  DARK("Dark"),
}

/** How big the text in the chat screen is, on top of the phone's own font size. */
enum class TextSize(val label: String, val scale: Float) {
  SMALL("Small", 0.9f),
  NORMAL("Normal", 1.0f),
  LARGE("Large", 1.15f),
  LARGEST("Largest", 1.3f);

  companion object {
    fun fromName(name: String?): TextSize = entries.firstOrNull { it.name == name } ?: NORMAL
  }
}

/** Remembers the chosen [ThemeMode] and [TextSize] on the phone. */
class ThemeStore(context: Context) {
  private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

  private val _mode =
    MutableStateFlow(
      ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM
    )
  val mode: StateFlow<ThemeMode> = _mode

  private val _textSize = MutableStateFlow(TextSize.fromName(prefs.getString("text_size", null)))
  val textSize: StateFlow<TextSize> = _textSize

  fun setTextSize(size: TextSize) {
    prefs.edit().putString("text_size", size.name).apply()
    _textSize.value = size
  }

  fun set(mode: ThemeMode) {
    prefs.edit().putString("theme", mode.name).commit()
    _mode.value = mode
  }
}
