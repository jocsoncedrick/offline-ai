package com.offlineai.assistant.ui

import androidx.compose.ui.platform.LocalResources
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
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
        context.getString(
          R.string.not_enough_storage,
          Device.formatSize(free),
          Device.formatSize(needed),
          Device.formatSize(needed - free),
        )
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
          Text(stringResource(R.string.download_size, Device.formatSize(spec.sizeBytes)))
        }
      }
      is DownloadState.Paused -> {
        ProgressLine(s.done, s.total)
        Text(stringResource(R.string.paused, progressText(s.done, s.total)))
        Button(onClick = startOrResume, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.resume)) }
      }
      is DownloadState.Waiting -> {
        if (s.done > 0) ProgressLine(s.done, s.total)
        val onMobileData = Device.isOnline(context) && Device.isMetered(context)
        Text(
          when {
            s.wifiOnly && onMobileData ->
              stringResource(R.string.waiting_wifi)
            !Device.isOnline(context) ->
              stringResource(R.string.waiting_internet)
            else -> stringResource(R.string.starting_download)
          }
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { Downloads.pause(context, spec) }) { Text(stringResource(R.string.pause)) }
          if (s.wifiOnly && onMobileData) {
            TextButton(onClick = { askMobileData = true }) { Text(stringResource(R.string.use_mobile_instead)) }
          }
        }
      }
      is DownloadState.Running -> {
        if (s.verifying) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          Text(stringResource(R.string.checking_file))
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
          val left = etaText(s.total - s.done, speed)
          val progress = progressText(s.done, s.total)
          Text(if (left == null) progress else stringResource(R.string.progress_eta, progress, left))
          OutlinedButton(onClick = { Downloads.pause(context, spec) }) { Text(stringResource(R.string.pause)) }
        }
      }
      is DownloadState.Failed -> {
        Text(failureText(s.error), color = MaterialTheme.colorScheme.error)
        Button(onClick = startOrResume, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.try_again)) }
      }
      is DownloadState.Done -> Text(stringResource(R.string.downloaded_checked))
    }
    storageProblem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
  }

  if (askMobileData) {
    val saved = app.modelStore.partFile(spec).length()
    val remaining = (spec.sizeBytes - saved).coerceAtLeast(0L)
    AlertDialog(
      onDismissRequest = { askMobileData = false },
      title = { Text(stringResource(R.string.use_mobile_title)) },
      text = {
        Text(
          stringResource(R.string.use_mobile_text, Device.formatSize(remaining))
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            askMobileData = false
            Downloads.start(context, spec, allowMobileData = true)
          }
        ) {
          Text(stringResource(R.string.download_mobile))
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            askMobileData = false
            Downloads.start(context, spec, allowMobileData = false)
          }
        ) {
          Text(stringResource(R.string.wait_wifi))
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

@Composable
private fun progressText(done: Long, total: Long): String {
  val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
  return stringResource(R.string.progress, Device.formatSize(done), Device.formatSize(total), percent.toString())
}

/** "About 12 minutes left" and so on, in the app's language, or null before the speed is known. */
@Composable
private fun etaText(remaining: Long, bytesPerSecond: Double?): String? =
  etaText(LocalResources.current, DownloadEta.minutesLeft(remaining, bytesPerSecond))

/** The words for [minutes] left; numbers stay in Western digits. */
fun etaText(res: android.content.res.Resources, minutes: Long?): String? {
  if (minutes == null) return null
  fun plural(id: Int, count: Long): String {
    val n = count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    return res.getQuantityString(id, n, n.toString())
  }
  return when {
    minutes == 0L -> res.getString(R.string.eta_less_minute)
    minutes < 60 -> res.getString(R.string.eta_about, plural(R.plurals.eta_minutes, minutes))
    minutes >= 24 * 60 -> res.getString(R.string.eta_day)
    else -> {
      val hours = plural(R.plurals.eta_hours, minutes / 60)
      val rest = minutes % 60
      if (rest == 0L) res.getString(R.string.eta_about, hours)
      else res.getString(R.string.eta_about_two, hours, plural(R.plurals.eta_minutes, rest))
    }
  }
}

/** Where to report a problem with the download, when there is an address for it. */
@Composable
private fun reportTo(): String =
  if (AppConfig.SUPPORT_EMAIL.isEmpty()) "" else " " + stringResource(R.string.err_report_to, AppConfig.SUPPORT_EMAIL)

@Composable
private fun failureText(error: String): String =
  when (error) {
    DownloadWorker.ERR_STORAGE -> stringResource(R.string.err_storage)
    DownloadWorker.ERR_NETWORK -> stringResource(R.string.err_network)
    DownloadWorker.ERR_VERIFY -> stringResource(R.string.err_verify)
    DownloadWorker.ERR_LOGIN -> stringResource(R.string.err_login) + reportTo()
    DownloadWorker.ERR_NOT_FOUND -> stringResource(R.string.err_not_found) + reportTo()
    else -> stringResource(R.string.err_other)
  }
