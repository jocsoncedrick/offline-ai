package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
          .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      AppCard(stringResource(R.string.in_use), spacing = 8.dp) {
        Text(active?.displayName ?: stringResource(R.string.no_model), style = MaterialTheme.typography.bodyLarge)
        if (app.engine.savesMemory) SettingNote(stringResource(R.string.saves_memory))
        when (val s = engineState) {
          is LlmEngine.State.Ready ->
            if (s.onGpu) {
              SettingNote(stringResource(R.string.fast_mode))
              // Half precision is quicker but gets some figures wrong, so it is said here.
              if (!app.engine.fullPrecisionInUse) SettingNote(stringResource(R.string.half_precision))
            } else {
              SettingNote(stringResource(R.string.slow_mode))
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
          is LlmEngine.State.Loading -> SettingNote(stringResource(R.string.loading))
          is LlmEngine.State.Failed -> SettingNote(engineProblem(s))
          is LlmEngine.State.NotLoaded -> SettingNote(stringResource(R.string.not_loaded))
        }
      }

      AppCard(stringResource(R.string.bigger_model)) {
        val big = Models.E4B
        if (!Device.hasRamFor(context, big)) {
          SettingNote(stringResource(R.string.bigger_no_memory))
        } else {
          SettingNote(stringResource(R.string.bigger_detail, big.displayName, Device.formatSize(big.sizeBytes)))
          val installed = remember(version) { app.modelStore.isInstalled(big) }
          if (!installed) {
            DownloadPanel(app, big)
          } else {
            SettingSwitch(
              title = stringResource(R.string.use_bigger),
              detail = "",
              checked = active?.id == big.id,
              onChange = { on -> app.modelStore.setPreferred(if (on) big else Models.E2B) },
            )
            OutlinedButton(onClick = { confirmDelete = true }) {
              Text(stringResource(R.string.delete_bigger))
            }
          }
        }
      }

      FasterAnswersCard(app)

      UpdatesCard(app)

      AppCard(stringResource(R.string.about), spacing = 8.dp) {
        SettingNote(stringResource(R.string.about_wrong))
        SettingNote(stringResource(R.string.about_private))
        SettingNote(stringResource(R.string.version, BuildConfig.VERSION_NAME))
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
  AppCard(title = null) {
    SettingSwitch(
      title = stringResource(R.string.faster_answers),
      detail = stringResource(R.string.faster_answers_detail),
      checked = on,
      onChange = { value ->
        on = value
        scope.launch { app.engine.setFasterAnswers(value) }
      },
    )
    if (unsupported) {
      Text(
        stringResource(R.string.faster_answers_unsupported),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }
  }
}
