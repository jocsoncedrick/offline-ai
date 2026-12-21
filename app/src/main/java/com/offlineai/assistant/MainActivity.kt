package com.offlineai.assistant

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineai.assistant.chat.SharedFile
import com.offlineai.assistant.chat.SharedText
import com.offlineai.assistant.ui.ChatScreen
import com.offlineai.assistant.ui.LockScreen
import com.offlineai.assistant.ui.ModelScreen
import com.offlineai.assistant.ui.OfflineAiTheme
import com.offlineai.assistant.ui.ProfileScreen
import com.offlineai.assistant.ui.SetupScreen

/** The app's single window. It shows first-run setup until a model is on the phone. */
class MainActivity : FragmentActivity() {
  /** Shows the app's labels in the language chosen in Settings. */
  override fun attachBaseContext(newBase: android.content.Context) {
    super.attachBaseContext(Languages.wrap(newBase))
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    readSelectedText(intent)
    readShared(intent)
    readShortcut(intent)
  }

  /**
   * Picks up the "New chat", "Ask by voice" and "Record a voice note" shortcuts on the app icon,
   * and the assistant button.
   */
  private fun readShortcut(intent: Intent?) {
    var action = intent?.action ?: return
    // Opened as the phone's assistant (side or home button held): start a new chat.
    if (action == Intent.ACTION_ASSIST) action = OfflineAiApp.SHORTCUT_NEW_CHAT
    if (action in OfflineAiApp.SHORTCUTS) {
      (application as OfflineAiApp).shortcut.value = action
    }
  }

  /** Picks up text, a photo or a file sent from another app's Share menu. */
  private fun readShared(intent: Intent?) {
    if (intent?.action != Intent.ACTION_SEND && intent?.action != Intent.ACTION_SEND_MULTIPLE) return
    val app = application as OfflineAiApp
    val files = SharedFile.fromIntent(intent) { runCatching { contentResolver.getType(it) }.getOrNull() }
    if (files.isNotEmpty()) {
      app.sharedFiles.value = files
      // A caption sent with a photo or file goes into the message box too.
      SharedText.compose(null, intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
        ?.takeIf { caption -> files.none { it.uri.toString() == caption } }
        ?.let { app.sharedText.value = it }
      return
    }
    val text =
      SharedText.compose(
        intent.getStringExtra(Intent.EXTRA_SUBJECT),
        intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
        askAboutPage = getString(R.string.share_page_prompt),
      )
    if (text != null) app.sharedText.value = text
  }

  /** Picks up text sent from the "Rewrite with Off-Grid AI" item in other apps' text menus. */
  private fun readSelectedText(intent: Intent?) {
    if (intent?.action != Intent.ACTION_PROCESS_TEXT) return
    val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
    if (text.isNotEmpty()) (application as OfflineAiApp).incomingText.value = text.take(8000)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as OfflineAiApp
    readSelectedText(intent)
    if (savedInstanceState == null) {
      readShared(intent)
      readShortcut(intent)
    }
    setContent {
      val themeMode by app.theme.mode.collectAsStateWithLifecycle()
      val dark =
        when (themeMode) {
          ThemeMode.LIGHT -> false
          ThemeMode.DARK -> true
          ThemeMode.SYSTEM -> isSystemInDarkTheme()
        }
      // Keep the status and navigation bar icons readable in the chosen theme.
      DisposableEffect(dark) {
        val bar = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        onDispose {}
      }
      OfflineAiTheme(themeMode) {
        val activeModel by app.modelStore.active.collectAsStateWithLifecycle()
        var showModelScreen by rememberSaveable { mutableStateOf(false) }
        var showProfileScreen by rememberSaveable { mutableStateOf(false) }
        val lockOn by app.lock.enabled.collectAsStateWithLifecycle()
        val locked by app.lock.locked.collectAsStateWithLifecycle()
        val hideScreens by app.lock.hideScreens.collectAsStateWithLifecycle()
        val secure = lockOn || hideScreens
        // While the lock or "Hide from screenshots" is on, keep the app's contents out of
        // screenshots, screen recordings and the recent-apps list.
        LaunchedEffect(secure) {
          if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
          else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        when {
          lockOn && locked ->
            LockScreen(this@MainActivity, onUnlocked = { app.lock.unlock() })
          activeModel == null -> SetupScreen(app)
          showModelScreen -> ModelScreen(app, onBack = { showModelScreen = false })
          showProfileScreen -> ProfileScreen(app, onBack = { showProfileScreen = false })
          else -> {
            // The chosen text size scales the chat on top of the phone's own font size.
            val textSize by app.theme.textSize.collectAsStateWithLifecycle()
            val density = LocalDensity.current
            CompositionLocalProvider(
              LocalDensity provides Density(density.density, density.fontScale * textSize.scale)
            ) {
              ChatScreen(
                app,
                onOpenModel = { showModelScreen = true },
                onOpenProfile = { showProfileScreen = true },
              )
            }
          }
        }
      }
    }
  }
}
