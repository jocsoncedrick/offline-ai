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

/** Remembers the chosen [ThemeMode] on the phone. */
class ThemeStore(context: Context) {
  private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

  private val _mode =
    MutableStateFlow(
      ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM
    )
  val mode: StateFlow<ThemeMode> = _mode

  fun set(mode: ThemeMode) {
    prefs.edit().putString("theme", mode.name).commit()
    _mode.value = mode
  }
}
