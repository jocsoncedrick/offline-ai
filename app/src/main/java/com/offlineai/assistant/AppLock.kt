package com.offlineai.assistant

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Remembers whether the person asked for the app to be locked, and whether it is
 * locked right now. The check itself is done by the phone (fingerprint, face or
 * screen lock) in [com.offlineai.assistant.ui.authenticate].
 */
class AppLock(context: Context) {
  private val prefs = context.getSharedPreferences("lock", Context.MODE_PRIVATE)

  private val _enabled = MutableStateFlow(prefs.getBoolean("enabled", false))
  val enabled: StateFlow<Boolean> = _enabled

  private val _hideScreens = MutableStateFlow(prefs.getBoolean("hide_screens", false))

  /**
   * True when the person asked to keep the app out of screenshots, screen recordings and
   * the recent-apps preview, even with the lock off. The lock always hides them too.
   */
  val hideScreens: StateFlow<Boolean> = _hideScreens

  /** True when the lock screen must be shown. Starts locked if the lock is on. */
  private val _locked = MutableStateFlow(_enabled.value)
  val locked: StateFlow<Boolean> = _locked

  fun setEnabled(on: Boolean) {
    prefs.edit().putBoolean("enabled", on).commit()
    _enabled.value = on
    _locked.value = false // the person has just proven who they are, or turned it off
  }

  fun setHideScreens(on: Boolean) {
    prefs.edit().putBoolean("hide_screens", on).apply()
    _hideScreens.value = on
  }

  /** Called when the app goes to the background. */
  fun lockIfEnabled() {
    if (_enabled.value) _locked.value = true
  }

  fun unlock() {
    _locked.value = false
  }
}
