package com.offlineai.assistant.chat

import android.content.Context

/**
 * Keeps the unsent text in the message box on the phone, so a long message isn't lost when
 * the app is closed or the phone restarts. Cleared when the message is sent.
 */
class DraftStore(context: Context) {
  private val prefs = context.getSharedPreferences("draft", Context.MODE_PRIVATE)

  val text: String
    get() = prefs.getString(KEY_TEXT, "").orEmpty()

  fun save(text: String) {
    if (text == this.text) return
    if (text.isBlank()) prefs.edit().remove(KEY_TEXT).apply()
    else prefs.edit().putString(KEY_TEXT, text.take(MAX_CHARS)).apply()
  }

  private companion object {
    const val KEY_TEXT = "text"
    const val MAX_CHARS = 20_000
  }
}
