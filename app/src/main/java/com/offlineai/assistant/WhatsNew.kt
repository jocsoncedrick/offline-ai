package com.offlineai.assistant

import android.content.Context
import com.offlineai.assistant.R

/**
 * A short list of what changed, shown once on the new-chat screen after the app is updated, so
 * new features are not missed. Raise [VERSION] and change [ITEMS] when there is something new.
 */
object WhatsNew {
  const val VERSION = 1

  val ITEMS =
    listOf(
      R.string.new_background,
      R.string.new_buttons,
      R.string.new_links,
      R.string.new_look,
      R.string.new_files,
      R.string.new_widget,
      R.string.new_calculator,
      R.string.new_offline_rates,
      R.string.new_picture,
      R.string.new_assistant,
      R.string.new_links_read,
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
