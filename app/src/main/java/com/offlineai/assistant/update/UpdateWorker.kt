package com.offlineai.assistant.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.model.Models
import com.offlineai.assistant.readUpTo
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads the small update list (a few kilobytes of text) and remembers what it offers.
 * It sends nothing about the person: it is a plain request for a public file.
 * It never downloads a model or any code by itself.
 */
class UpdateWorker(context: Context, params: WorkerParameters) :
  CoroutineWorker(context, params) {

  override suspend fun doWork(): Result =
    withContext(Dispatchers.IO) {
      val app = applicationContext as OfflineAiApp
      val now = System.currentTimeMillis()
      val text = fetch()
      val offer = text?.let { UpdateManifest.parse(it, Models.builtIn.map { m -> m.id }.toSet()) }
      if (offer == null) {
        app.updates.recordFailure(now)
        return@withContext Result.success()
      }
      app.updates.record(offer, now)
      Models.setExtra(app.updates.models.value)
      Result.success()
    }

  private fun fetch(): String? =
    try {
      val conn = URL(AppConfig.UPDATE_URL).openConnection() as HttpURLConnection
      conn.connectTimeout = 15_000
      conn.readTimeout = 15_000
      conn.instanceFollowRedirects = false
      conn.setRequestProperty("User-Agent", "OfflineAI-update-check")
      if (conn.responseCode != 200) null
      else
        conn.inputStream.use { it.readUpTo(UpdateManifest.MAX_BYTES + 1) }
          .toString(Charsets.UTF_8)
    } catch (e: Exception) {
      null
    }

  companion object {
    private const val WEEKLY = "weekly_update_check"
    private const val NOW = "update_check_now"

    /** Turns the once-a-week check on (Wi-Fi only) or off. */
    fun schedule(context: Context, enabled: Boolean) {
      val wm = WorkManager.getInstance(context)
      if (!enabled) {
        wm.cancelUniqueWork(WEEKLY)
        return
      }
      val request =
        PeriodicWorkRequestBuilder<UpdateWorker>(7, TimeUnit.DAYS)
          .setConstraints(
            Constraints.Builder()
              .setRequiredNetworkType(NetworkType.UNMETERED)
              .setRequiresBatteryNotLow(true)
              .build()
          )
          .build()
      wm.enqueueUniquePeriodicWork(WEEKLY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Runs one check right now, because the person pressed "Check now". */
    fun checkNow(context: Context) {
      val request =
        OneTimeWorkRequestBuilder<UpdateWorker>()
          .setConstraints(
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
          )
          .build()
      WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
    }
  }
}
