package com.offlineai.assistant.ui

import androidx.compose.ui.platform.LocalResources
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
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
      Text(stringResource(R.string.updates), style = MaterialTheme.typography.titleMedium)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
          Text(stringResource(R.string.updates_weekly), style = MaterialTheme.typography.bodyLarge)
          Text(
            stringResource(R.string.updates_detail),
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
          stringResource(R.string.last_checked, DateUtils.getRelativeTimeSpanString(last).toString(), updateResultText(result)),
          style = MaterialTheme.typography.bodySmall,
        )
      }
      OutlinedButton(onClick = { UpdateWorker.checkNow(context) }) { Text(stringResource(R.string.check_now)) }

      if (templates.isNotEmpty()) {
        Text(stringResource(R.string.new_templates), style = MaterialTheme.typography.titleSmall)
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
                Text(stringResource(R.string.add))
              }
              TextButton(onClick = { app.updates.resolveTemplate(t) }) { Text(stringResource(R.string.not_now)) }
            }
          }
        }
      }

      for (m in models) {
        val installed = remember(version) { app.modelStore.isInstalled(m) }
        Text(stringResource(R.string.newer_model, m.displayName), style = MaterialTheme.typography.titleSmall)
        if (!Device.hasRamFor(context, m)) {
          Text(stringResource(R.string.needs_memory, m.minRamGb.toString()))
        } else if (!installed) {
          Text(
            stringResource(R.string.newer_download, Device.formatSize(m.sizeBytes))
          )
          DownloadPanel(app, m)
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.use_named, m.displayName), modifier = Modifier.weight(1f))
            Switch(
              checked = active?.id == m.id,
              onCheckedChange = { on -> app.modelStore.setPreferred(if (on) m else Models.E2B) },
            )
          }
          OutlinedButton(onClick = { app.modelStore.delete(m) }) { Text(stringResource(R.string.delete_named, m.displayName)) }
        }
      }
    }
  }
}

/** How the last check went, in the app's language. Results saved by older versions show as they are. */
@Composable
private fun updateResultText(result: String): String {
  if (result == com.offlineai.assistant.update.UpdateStore.FAILED) return stringResource(R.string.update_failed)
  val (templates, models) = com.offlineai.assistant.update.UpdateStore.counts(result) ?: return result
  if (templates == 0 && models == 0) return stringResource(R.string.update_nothing)
  val res = LocalResources.current
  return stringResource(
    R.string.update_found,
    res.getQuantityString(R.plurals.new_templates_count, templates, templates.toString()),
    res.getQuantityString(R.plurals.models_count, models, models.toString()),
  )
}
