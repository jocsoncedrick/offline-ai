package com.offlineai.assistant.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.offlineai.assistant.model.ModelSpec
import com.offlineai.assistant.model.ModelStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** What a model download is doing right now, in a form the screens can show. */
sealed interface DownloadState {
  /** Nothing downloaded yet. */
  data object NotStarted : DownloadState

  /** Queued. [wifiOnly] is true when it is waiting for a Wi-Fi connection. */
  data class Waiting(val done: Long, val total: Long, val wifiOnly: Boolean) : DownloadState

  data class Running(val done: Long, val total: Long, val verifying: Boolean) : DownloadState

  data class Paused(val done: Long, val total: Long) : DownloadState

  data class Failed(val error: String) : DownloadState

  data object Done : DownloadState
}

/** Starts, pauses and watches model downloads. The work itself is done by WorkManager. */
object Downloads {
  internal const val TAG_WIFI_ONLY = "wifi_only"

  private fun workName(spec: ModelSpec) = "download_${spec.id}"

  /**
   * Starts or resumes a download.
   *
   * @param allowMobileData false (the default) waits for Wi-Fi or another unmetered
   *   connection. true is used only after the person has seen the size and agreed.
   */
  fun start(context: Context, spec: ModelSpec, allowMobileData: Boolean) {
    val constraints =
      Constraints.Builder()
        .setRequiredNetworkType(
          if (allowMobileData) NetworkType.CONNECTED else NetworkType.UNMETERED
        )
        .build()
    val builder =
      OneTimeWorkRequestBuilder<DownloadWorker>()
        .setInputData(workDataOf(DownloadWorker.KEY_MODEL to spec.id))
        .setConstraints(constraints)
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
    if (!allowMobileData) builder.addTag(TAG_WIFI_ONLY)
    WorkManager.getInstance(context)
      .enqueueUniqueWork(workName(spec), ExistingWorkPolicy.REPLACE, builder.build())
  }

  /** Pauses a download. The part already downloaded is kept. */
  fun pause(context: Context, spec: ModelSpec) {
    WorkManager.getInstance(context).cancelUniqueWork(workName(spec))
  }

  /** Follows a download so a screen can show its progress. */
  fun observe(context: Context, store: ModelStore, spec: ModelSpec): Flow<DownloadState> =
    combine(
      WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(workName(spec)),
      store.version,
    ) { infos, _ ->
      toState(infos.lastOrNull(), store, spec)
    }

  private fun toState(info: WorkInfo?, store: ModelStore, spec: ModelSpec): DownloadState {
    if (store.isInstalled(spec)) return DownloadState.Done
    val saved = store.partFile(spec).length()
    val knownTotal = store.expectedSize(spec).takeIf { it > 0 } ?: spec.sizeBytes
    if (info == null) {
      return if (saved > 0) DownloadState.Paused(saved, knownTotal) else DownloadState.NotStarted
    }
    return when (info.state) {
      WorkInfo.State.ENQUEUED,
      WorkInfo.State.BLOCKED ->
        DownloadState.Waiting(saved, knownTotal, info.tags.contains(TAG_WIFI_ONLY))
      WorkInfo.State.RUNNING -> {
        val total = info.progress.getLong(DownloadWorker.KEY_TOTAL, knownTotal)
        val done = info.progress.getLong(DownloadWorker.KEY_DONE, saved)
        val phase = info.progress.getString(DownloadWorker.KEY_PHASE)
        DownloadState.Running(done, total, phase == DownloadWorker.PHASE_VERIFYING)
      }
      // Finished earlier, but the file has since been removed.
      WorkInfo.State.SUCCEEDED -> DownloadState.NotStarted
      WorkInfo.State.FAILED ->
        DownloadState.Failed(
          info.outputData.getString(DownloadWorker.KEY_ERROR) ?: DownloadWorker.ERR_OTHER
        )
      WorkInfo.State.CANCELLED ->
        if (saved > 0) DownloadState.Paused(saved, knownTotal) else DownloadState.NotStarted
    }
  }
}
