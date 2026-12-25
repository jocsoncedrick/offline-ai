package com.offlineai.assistant.llm

import android.content.SharedPreferences

/**
 * Gives the model less room for long chats on a phone where Android closed the app for memory while
 * it was in use. Half the room takes clearly less memory, and slightly shorter chats are better than
 * an app that closes in the middle of an answer. Each new version of the app starts afresh, because
 * it may need more or less memory than the one before.
 */
class MemorySaver(private val prefs: SharedPreferences, private val appVersion: Int) {
  /**
   * True when the model should get by with less. Ask at each start of the app.
   *
   * @param lastClosed when Android last closed the app for memory while it was in use, or 0.
   */
  fun shouldSave(lastClosed: Long): Boolean {
    if (prefs.getInt(VERSION, NEVER) != appVersion) {
      // Anything up to now happened to an older version.
      prefs.edit().putInt(VERSION, appVersion).putLong(CLOSED, lastClosed).putBoolean(SAVING, false).commit()
      return false
    }
    if (lastClosed > prefs.getLong(CLOSED, 0)) {
      prefs.edit().putLong(CLOSED, lastClosed).putBoolean(SAVING, true).commit()
    }
    return prefs.getBoolean(SAVING, false)
  }

  private companion object {
    const val VERSION = "memory_saver_version"
    const val CLOSED = "memory_saver_closed"
    const val SAVING = "memory_saver_on"
    const val NEVER = -1
  }
}
