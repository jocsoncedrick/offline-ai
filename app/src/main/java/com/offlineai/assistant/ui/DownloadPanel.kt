package com.offlineai.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.download.DownloadEta
import com.offlineai.assistant.download.DownloadState
import com.offlineai.assistant.download.DownloadWorker
import com.offlineai.assistant.download.Downloads
import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.ModelSpec

/**
 * The download controls for one model: the Download button, progress bar,
 * Pause and Resume, and clear messages when something goes wrong.
 */
@Composable
fun DownloadPanel(app: OfflineAiApp, spec: ModelSpec, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val flow = remember(spec) { Downloads.observe(context, app.modelStore, spec) }
  val state by flow.collectAsStateWithLifecycle(initialValue = DownloadState.NotStarted)

  var askMobileData by remember { mutableStateOf(false) }
  var storageProblem by remember { mutableStateOf<String?>(null) }

  // Decides between starting on Wi-Fi and asking about mobile data.
  val chooseConnection = {
    if (Device.isOnline(context) && Device.isMetered(context)) {
      askMobileData = true
    } else {
      Downloads.start(context, spec, allowMobileData = false)
    }
  }

  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      // The download works with or without the notification.
      chooseConnection()
    }

  val startOrResume = {
    val saved = app.modelStore.partFile(spec).length()
    val needed = (spec.sizeBytes - saved).coerceAtLeast(0L) + AppConfig.STORAGE_MARGIN_BYTES
    val free = Device.freeStorageBytes(app.modelStore.dir)
    if (free < needed) {
      storageProblem =
        "Not enough free storage. This phone has ${Device.formatSize(free)} free and the " +
          "download needs about ${Device.formatSize(needed)}. Please free up at least " +
          "${Device.formatSize(needed - free)} and try again."
    } else {
      storageProblem = null
      val needsPermission =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
      if (needsPermission) {
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
      } else {
        chooseConnection()
      }
    }
  }

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    when (val s = state) {
      is DownloadState.NotStarted -> {
        Button(onClick = startOrResume, modifier = Modifier.fillMaxWidth()) {
          Text("Download (${Device.formatSize(spec.sizeBytes)})")
        }
      }
      is DownloadState.Paused -> {
        ProgressLine(s.done, s.total)
        Text("Paused. ${progressText(s.done, s.total)}")
        Button(onClick = startOrResume, modifier = Modifier.fillMaxWidth()) { Text("Resume") }
      }
      is DownloadState.Waiting -> {
        if (s.done > 0) ProgressLine(s.done, s.total)
        val onMobileData = Device.isOnline(context) && Device.isMetered(context)
        Text(
          when {
            s.wifiOnly && onMobileData ->
              "Waiting for Wi-Fi. The download starts by itself when Wi-Fi is connected."
            !Device.isOnline(context) ->
              "Waiting for an internet connection. The download starts by itself."
            else -> "Starting the download…"
          }
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { Downloads.pause(context, spec) }) { Text("Pause") }
          if (s.wifiOnly && onMobileData) {
            TextButton(onClick = { askMobileData = true }) { Text("Use mobile data instead") }
          }
        }
      }
      is DownloadState.Running -> {
        if (s.verifying) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          Text("Checking the downloaded file…")
        } else {
          ProgressLine(s.done, s.total)
          var speed by remember { mutableStateOf<Double?>(null) }
          var reading by remember { mutableStateOf<Pair<Long, Long>?>(null) }
          LaunchedEffect(s.done) {
            val now = SystemClock.elapsedRealtime()
            val before = reading
            if (before == null) {
              reading = s.done to now
            } else if (now - before.second >= 500) {
              speed = DownloadEta.speed(speed, before.first, before.second, s.done, now)
              reading = s.done to now
            }
          }
          val left = DownloadEta.text(s.total - s.done, speed)
          Text(progressText(s.done, s.total) + (left?.let { ". $it" } ?: ""))
          OutlinedButton(onClick = { Downloads.pause(context, spec) }) { Text("Pause") }
        }
      }
      is DownloadState.Failed -> {
        Text(failureText(s.error), color = MaterialTheme.colorScheme.error)
        Button(onClick = startOrResume, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
      }
      is DownloadState.Done -> Text("Downloaded and checked.")
    }
    storageProblem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
  }

  if (askMobileData) {
    val saved = app.modelStore.partFile(spec).length()
    val remaining = (spec.sizeBytes - saved).coerceAtLeast(0L)
    AlertDialog(
      onDismissRequest = { askMobileData = false },
      title = { Text("Use mobile data?") },
      text = {
        Text(
          "You are not on Wi-Fi. This download is ${Device.formatSize(remaining)}. On mobile " +
            "data it may use up your data allowance or cost money."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            askMobileData = false
            Downloads.start(context, spec, allowMobileData = true)
          }
        ) {
          Text("Download on mobile data")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            askMobileData = false
            Downloads.start(context, spec, allowMobileData = false)
          }
        ) {
          Text("Wait for Wi-Fi")
        }
      },
    )
  }
}

@Composable
private fun ProgressLine(done: Long, total: Long) {
  val fraction = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
  LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
}

private fun progressText(done: Long, total: Long): String {
  val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
  return "${Device.formatSize(done)} of ${Device.formatSize(total)} ($percent%)"
}

private fun failureText(error: String): String =
  when (error) {
    DownloadWorker.ERR_STORAGE ->
      "The phone ran out of free storage. Free up some space and try again. " +
        "The part already downloaded is kept."
    DownloadWorker.ERR_NETWORK ->
      "The download could not be completed. Check your internet connection and try again. " +
        "The part already downloaded is kept."
    DownloadWorker.ERR_VERIFY ->
      "The downloaded file was damaged, so it was removed. Please download it again."
    DownloadWorker.ERR_LOGIN ->
      "The download site asked for a login, so the model could not be downloaded. " +
        "Please report this to ${AppConfig.SUPPORT_EMAIL}."
    DownloadWorker.ERR_NOT_FOUND ->
      "The model file could not be found on the download site. " +
        "Please report this to ${AppConfig.SUPPORT_EMAIL}."
    else -> "Something went wrong with the download. Please try again."
  }
