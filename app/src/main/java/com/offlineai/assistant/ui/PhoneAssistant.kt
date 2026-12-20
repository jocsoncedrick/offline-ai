package com.offlineai.assistant.ui

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * The phone's "Digital assistant app" setting. Android doesn't let an app ask for this role
 * directly, so the app opens the default-apps screen where the person picks it.
 */
object PhoneAssistant {
  fun isHeld(context: Context): Boolean =
    try {
      context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    } catch (e: Exception) {
      false
    }

  /** The screens to try, best first: default apps, then voice input, then all settings. */
  val SCREENS =
    listOf(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_SETTINGS)

  fun openSettings(context: Context) {
    for (action in SCREENS) {
      try {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
      } catch (e: ActivityNotFoundException) {
        // Try the next screen.
      }
    }
  }
}
