package com.offlineai.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineai.assistant.BuildConfig
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.Models
import kotlinx.coroutines.launch

/** Shows which AI model is in use and offers the optional bigger model on capable phones. */
@Composable
fun ModelScreen(app: OfflineAiApp, onBack: () -> Unit) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val active by app.modelStore.active.collectAsStateWithLifecycle()
  val version by app.modelStore.version.collectAsStateWithLifecycle()
  val engineState by app.engine.state.collectAsStateWithLifecycle()
  var confirmDelete by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("AI model") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { inner ->
    Column(
      modifier =
        Modifier.padding(inner)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("In use", style = MaterialTheme.typography.titleMedium)
          Text(active?.displayName ?: "No model")
          when (val s = engineState) {
            is LlmEngine.State.Ready ->
              if (s.onGpu) {
                Text("Running in fast mode (using the phone's graphics chip).")
              } else {
                Text("Running in slower mode. Fast mode could not be started on this phone.")
                OutlinedButton(
                  onClick = {
                    app.engine.resetGpuChoice()
                    scope.launch {
                      app.engine.unload()
                      app.loadModel()
                    }
                  }
                ) {
                  Text("Try fast mode again")
                }
              }
            is LlmEngine.State.Loading -> Text("Loading…")
            is LlmEngine.State.Failed -> Text("The model could not be loaded: ${s.detail}")
            is LlmEngine.State.NotLoaded -> Text("Not loaded.")
          }
        }
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          val big = Models.E4B
          Text("Bigger model (optional)", style = MaterialTheme.typography.titleMedium)
          if (!Device.hasRamFor(context, big)) {
            Text(
              "A bigger, more capable model is available for phones with 12 GB of memory or " +
                "more. This phone does not have enough memory for it."
            )
          } else {
            Text(
              "${big.displayName} gives better answers but is slower and needs an extra " +
                "${Device.formatSize(big.sizeBytes)} of storage. Your current model stays in " +
                "place until the new one has been downloaded and checked."
            )
            val installed = remember(version) { app.modelStore.isInstalled(big) }
            if (!installed) {
              DownloadPanel(app, big)
            } else {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Use the bigger model", modifier = Modifier.weight(1f))
                Switch(
                  checked = active?.id == big.id,
                  onCheckedChange = { on ->
                    app.modelStore.setPreferred(if (on) big else Models.E2B)
                  },
                )
              }
              OutlinedButton(onClick = { confirmDelete = true }) {
                Text("Delete the bigger model")
              }
            }
          }
        }
      }

      UpdatesCard(app)

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("About", style = MaterialTheme.typography.titleMedium)
          Text(
            "AI answers can be wrong or out of date. Check anything important with a " +
              "trusted source."
          )
          Text(
            "Your chats are stored only on this phone and are not included in backups. " +
              "The internet is used only to download the AI model and, if you switch it on, " +
              "to check for updates."
          )
          Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    }
  }

  if (confirmDelete) {
    AlertDialog(
      onDismissRequest = { confirmDelete = false },
      title = { Text("Delete the bigger model?") },
      text = { Text("This frees up storage. You can download it again later.") },
      confirmButton = {
        TextButton(
          onClick = {
            confirmDelete = false
            app.modelStore.delete(Models.E4B)
          }
        ) {
          Text("Delete")
        }
      },
      dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
  }
}
