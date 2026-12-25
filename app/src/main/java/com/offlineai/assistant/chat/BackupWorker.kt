package com.offlineai.assistant.chat

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.offlineai.assistant.OfflineAiApp
import java.util.concurrent.TimeUnit

/**
 * Looks once a day whether an automatic backup is due (see [AutoBackup.isDue]) and makes it. It
 * works without the internet and writes only to the folder the person picked.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    val fine = (applicationContext as OfflineAiApp).backups.saveIfDue()
    return if (fine || runAttemptCount >= MOST_TRIES) Result.success() else Result.retry()
  }

  companion object {
    private const val DAILY = "automatic_backup"
    private const val MOST_TRIES = 3

    fun schedule(context: Context, on: Boolean) {
      val work = WorkManager.getInstance(context)
      if (!on) {
        work.cancelUniqueWork(DAILY)
        return
      }
      val request =
        PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
          .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
          .build()
      work.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
    }
  }
}
