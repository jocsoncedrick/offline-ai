package com.offlineai.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineai.assistant.ui.ChatScreen
import com.offlineai.assistant.ui.ModelScreen
import com.offlineai.assistant.ui.OfflineAiTheme
import com.offlineai.assistant.ui.ProfileScreen
import com.offlineai.assistant.ui.SetupScreen

/** The app's single window. It shows first-run setup until a model is on the phone. */
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as OfflineAiApp
    setContent {
      OfflineAiTheme {
        val activeModel by app.modelStore.active.collectAsStateWithLifecycle()
        var showModelScreen by rememberSaveable { mutableStateOf(false) }
        var showProfileScreen by rememberSaveable { mutableStateOf(false) }
        when {
          activeModel == null -> SetupScreen(app)
          showModelScreen -> ModelScreen(app, onBack = { showModelScreen = false })
          showProfileScreen -> ProfileScreen(app, onBack = { showProfileScreen = false })
          else ->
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
