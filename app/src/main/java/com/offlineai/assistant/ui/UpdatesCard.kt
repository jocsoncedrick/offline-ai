package com.offlineai.assistant.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.Models
import com.offlineai.assistant.update.UpdateWorker

/**
 * The weekly update check: an opt-in switch, a "Check now" button, new prompt templates
 * to add with one tap, and newer models that download only after the person taps.
 */
@Composable
fun UpdatesCard(app: OfflineAiApp) {
  val context = LocalContext.current
  val enabled by app.updates.enabled.collectAsStateWithLifecycle()
  val last by app.updates.lastChecked.collectAsStateWithLifecycle()
  val result by app.updates.lastResult.collectAsStateWithLifecycle()
  val templates by app.updates.templates.collectAsStateWithLifecycle()
  val models by app.updates.models.collectAsStateWithLifecycle()
  val version by app.modelStore.version.collectAsStateWithLifecycle()
  val active by app.modelStore.active.collectAsStateWithLifecycle()

  Card(modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text("Updates", style = MaterialTheme.typography.titleMedium)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
          Text("Check for updates weekly", style = MaterialTheme.typography.bodyLarge)
          Text(
            "Once a week on Wi-Fi the app looks for new prompt templates and newer AI " +
              "models. It only reads a small public list and sends nothing about you. " +
              "Nothing big is downloaded unless you tap Download. Off by default.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = enabled,
          onCheckedChange = {
            app.updates.setEnabled(it)
            UpdateWorker.schedule(context, it)
          },
        )
      }
      if (last > 0) {
        Text(
          "Last checked ${DateUtils.getRelativeTimeSpanString(last)}. $result",
          style = MaterialTheme.typography.bodySmall,
        )
      }
      OutlinedButton(onClick = { UpdateWorker.checkNow(context) }) { Text("Check now") }

      if (templates.isNotEmpty()) {
        Text("New templates", style = MaterialTheme.typography.titleSmall)
        for (t in templates) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t.title, style = MaterialTheme.typography.labelLarge)
            Text(
              t.text,
              maxLines = 3,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = {
                  app.templates.add(t.text)
                  app.updates.resolveTemplate(t)
                }
              ) {
                Text("Add")
              }
              TextButton(onClick = { app.updates.resolveTemplate(t) }) { Text("Not now") }
            }
          }
        }
      }

      for (m in models) {
        val installed = remember(version) { app.modelStore.isInstalled(m) }
        Text("Newer model: ${m.displayName}", style = MaterialTheme.typography.titleSmall)
        if (!Device.hasRamFor(context, m)) {
          Text("This phone does not have enough memory for it (needs ${m.minRamGb} GB).")
        } else if (!installed) {
          Text(
            "${Device.formatSize(m.sizeBytes)} download. Your current model stays in place " +
              "until the new one has been downloaded and checked."
          )
          DownloadPanel(app, m)
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Use ${m.displayName}", modifier = Modifier.weight(1f))
            Switch(
              checked = active?.id == m.id,
              onCheckedChange = { on -> app.modelStore.setPreferred(if (on) m else Models.E2B) },
            )
          }
          OutlinedButton(onClick = { app.modelStore.delete(m) }) { Text("Delete ${m.displayName}") }
        }
      }
    }
  }
}
