package com.offlineai.assistant.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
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
        title = { Text(stringResource(R.string.ai_model)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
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
          Text(stringResource(R.string.in_use), style = MaterialTheme.typography.titleMedium)
          Text(active?.displayName ?: stringResource(R.string.no_model))
          when (val s = engineState) {
            is LlmEngine.State.Ready ->
              if (s.onGpu) {
                Text(stringResource(R.string.fast_mode))
              } else {
                Text(stringResource(R.string.slow_mode))
                OutlinedButton(
                  onClick = {
                    app.engine.resetGpuChoice()
                    scope.launch {
                      app.engine.unload()
                      app.loadModel()
                    }
                  }
                ) {
                  Text(stringResource(R.string.try_fast_again))
                }
              }
            is LlmEngine.State.Loading -> Text(stringResource(R.string.loading))
            is LlmEngine.State.Failed -> Text(engineProblem(s))
            is LlmEngine.State.NotLoaded -> Text(stringResource(R.string.not_loaded))
          }
        }
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          val big = Models.E4B
          Text(stringResource(R.string.bigger_model), style = MaterialTheme.typography.titleMedium)
          if (!Device.hasRamFor(context, big)) {
            Text(
              stringResource(R.string.bigger_no_memory)
            )
          } else {
            Text(
              stringResource(R.string.bigger_detail, big.displayName, Device.formatSize(big.sizeBytes))
            )
            val installed = remember(version) { app.modelStore.isInstalled(big) }
            if (!installed) {
              DownloadPanel(app, big)
            } else {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(stringResource(R.string.use_bigger), modifier = Modifier.weight(1f))
                Switch(
                  checked = active?.id == big.id,
                  onCheckedChange = { on ->
                    app.modelStore.setPreferred(if (on) big else Models.E2B)
                  },
                )
              }
              OutlinedButton(onClick = { confirmDelete = true }) {
                Text(stringResource(R.string.delete_bigger))
              }
            }
          }
        }
      }

      FasterAnswersCard(app)

      UpdatesCard(app)

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
          Text(
            stringResource(R.string.about_wrong)
          )
          Text(
            stringResource(R.string.about_private)
          )
          Text(
            stringResource(R.string.version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    }
  }

  if (confirmDelete) {
    AlertDialog(
      onDismissRequest = { confirmDelete = false },
      title = { Text(stringResource(R.string.delete_bigger_title)) },
      text = { Text(stringResource(R.string.delete_bigger_text)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmDelete = false
            app.modelStore.delete(Models.E4B)
          }
        ) {
          Text(stringResource(R.string.delete))
        }
      },
      dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
    )
  }
}

/** The "Faster answers" test switch. It is off until the person tries it on their phone. */
@Composable
private fun FasterAnswersCard(app: OfflineAiApp) {
  val scope = rememberCoroutineScope()
  var on by remember { mutableStateOf(app.engine.fasterAnswers) }
  val unsupported = !on && app.engine.fasterAnswersUnsupported
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier =
          Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch) { value ->
            on = value
            scope.launch { app.engine.setFasterAnswers(value) }
          },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.faster_answers), style = MaterialTheme.typography.titleMedium)
          Text(stringResource(R.string.faster_answers_detail), style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = on, onCheckedChange = null)
      }
      if (unsupported) {
        Text(stringResource(R.string.faster_answers_unsupported), color = MaterialTheme.colorScheme.error)
      }
    }
  }
}
