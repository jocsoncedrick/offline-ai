package com.offlineai.assistant

import android.content.Context
import com.offlineai.assistant.R

/**
 * A short list of what changed, shown once on the new-chat screen after the app is updated, so
 * new features are not missed. Raise [VERSION] and change [ITEMS] when there is something new.
 */
object WhatsNew {
  const val VERSION = 3

  val ITEMS =
    listOf(
      R.string.new_backup_password,
      R.string.new_whatsapp,
      R.string.new_remember,
      R.string.new_long_chats,
      R.string.new_find,
      R.string.new_saved,
      R.string.new_scanned_pdf,
      R.string.new_undo,
      R.string.new_faster,
    )

  private const val PREFS = "whats_new"
  private const val SEEN = "seen"

  /**
   * Whether to show the list. A fresh install never sees it, because everything is new then:
   * it is marked as seen straight away.
   */
  fun shouldShow(context: Context): Boolean {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (!prefs.contains(SEEN)) {
      if (!wasUpdated(context)) {
        markSeen(context)
        return false
      }
      return true
    }
    return prefs.getInt(SEEN, 0) < VERSION
  }

  fun markSeen(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(SEEN, VERSION).apply()
  }

  private fun wasUpdated(context: Context): Boolean =
    try {
      val info = context.packageManager.getPackageInfo(context.packageName, 0)
      info.lastUpdateTime > info.firstInstallTime
    } catch (e: Exception) {
      false
    }
}
