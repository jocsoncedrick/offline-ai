package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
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
      AppLanguageSetting()
      Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium)
      Text(
        stringResource(R.string.welcome_text),
        style = MaterialTheme.typography.bodyLarge,
      )

      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(stringResource(R.string.one_time_download), style = MaterialTheme.typography.titleMedium)
          Text(
            stringResource(R.string.one_time_text, Device.formatSize(spec.sizeBytes))
          )
          Text(stringResource(R.string.free_space, Device.formatSize(free)))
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
            stringResource(R.string.low_ram),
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
          Text(stringResource(R.string.please_remember), style = MaterialTheme.typography.titleMedium)
          Text(
            stringResource(R.string.remember_text)
          )
        }
      }
    }
  }
}
