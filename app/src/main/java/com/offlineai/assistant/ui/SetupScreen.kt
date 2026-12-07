package com.offlineai.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.Models

/** The first screen a new user sees: it explains and runs the one-time model download. */
@Composable
fun SetupScreen(app: OfflineAiApp) {
  val context = LocalContext.current
  val spec = Models.E2B
  val version by app.modelStore.version.collectAsStateWithLifecycle()
  val free = remember(version) { Device.freeStorageBytes(app.modelStore.dir) }

  Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { inner ->
    Column(
      modifier =
        Modifier.padding(inner)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text("Welcome to Offline AI", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Offline AI is a private assistant that runs on your phone. After a one-time setup " +
          "it works without the internet, and your chats never leave this phone.",
        style = MaterialTheme.typography.bodyLarge,
      )

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("One-time download", style = MaterialTheme.typography.titleMedium)
          Text(
            "The app needs to download its AI model once. The file is " +
              "${Device.formatSize(spec.sizeBytes)}, so Wi-Fi is best. You can pause and " +
              "continue later, and the download keeps going if you leave the app."
          )
          Text("Free space on this phone: ${Device.formatSize(free)}")
          DownloadPanel(app, spec)
        }
      }

      if (!Device.hasRamFor(context, spec)) {
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors =
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        ) {
          Text(
            "This phone has less than 8 GB of memory. Offline AI may run slowly or may not " +
              "work on it.",
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
        }
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("Please remember", style = MaterialTheme.typography.titleMedium)
          Text(
            "AI answers can be wrong or out of date. Check anything important, such as " +
              "medical, legal or money matters, with a trusted source."
          )
        }
      }
    }
  }
}
