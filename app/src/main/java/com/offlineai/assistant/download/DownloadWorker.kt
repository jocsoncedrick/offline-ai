package com.offlineai.assistant.download

import com.offlineai.assistant.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.MainActivity
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.ModelSpec
import com.offlineai.assistant.model.ModelStore
import com.offlineai.assistant.model.Models
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads one AI model file in the background.
 *
 * - The file is saved under a temporary name and only replaces the real model
 *   after it has been checked, so an older working model is never lost.
 * - If the download is interrupted it carries on from where it stopped.
 * - Only a data file is downloaded. The app never downloads program code.
 */
class DownloadWorker(context: Context, params: WorkerParameters) :
  CoroutineWorker(context, params) {

  /** A problem that trying again will not fix. */
  private class FatalDownloadException(val code: String, message: String) : IOException(message)

  private var lastProgressAt = 0L
  private var lastNotificationAt = 0L

  override suspend fun doWork(): Result =
    withContext(Dispatchers.IO) {
      val spec = Models.byId(inputData.getString(KEY_MODEL)) ?: return@withContext fail(ERR_OTHER)
      val store = (applicationContext as OfflineAiApp).modelStore
      val part = store.partFile(spec)
      val target = store.file(spec)

      showNotification(spec, part.length(), spec.sizeBytes, force = true)

      try {
        val remaining = (spec.sizeBytes - part.length()).coerceAtLeast(0L)
        if (Device.freeStorageBytes(store.dir) < remaining + AppConfig.STORAGE_MARGIN_BYTES / 5) {
          return@withContext fail(ERR_STORAGE)
        }

        val total = download(spec, store, part)

        report(part.length(), total, PHASE_VERIFYING, force = true)
        if (!verify(spec, store, part, total)) {
          part.delete()
          return@withContext fail(ERR_VERIFY)
        }

        // The new file is complete and checked. Only now replace the old one.
        if (target.exists() && !target.delete()) return@withContext fail(ERR_STORAGE)
        if (!part.renameTo(target)) return@withContext fail(ERR_STORAGE)
        store.markInstalled(spec)
        Result.success()
      } catch (e: CancellationException) {
        throw e
      } catch (e: FatalDownloadException) {
        Log.w(TAG, "Download failed: ${e.message}")
        fail(e.code)
      } catch (e: IOException) {
        Log.w(TAG, "Download interrupted: ${e.message}")
        val message = e.message.orEmpty()
        when {
          message.contains("ENOSPC") || message.contains("No space left") -> fail(ERR_STORAGE)
          runAttemptCount < MAX_ATTEMPTS -> Result.retry()
          else -> fail(ERR_NETWORK)
        }
      } catch (e: Exception) {
        Log.e(TAG, "Download failed unexpectedly", e)
        fail(ERR_OTHER)
      }
    }

  private fun fail(code: String): Result = Result.failure(workDataOf(KEY_ERROR to code))

  /** Downloads into [part], continuing from where it stopped. Returns the full file size. */
  private suspend fun download(spec: ModelSpec, store: ModelStore, part: File): Long {
    var existing = part.length()
    val connection = openFollowingRedirects(spec, store, existing)
    val code = connection.responseCode

    try {
      val total: Long
      when (code) {
        HttpURLConnection.HTTP_OK -> {
          // The server sent the whole file from the start.
          existing = 0
          total = connection.contentLengthLong
        }
        HttpURLConnection.HTTP_PARTIAL -> {
          val range = connection.getHeaderField("Content-Range").orEmpty()
          val start = range.substringAfter("bytes ", "").substringBefore("-").trim().toLongOrNull()
          if (start != existing) throw IOException("Unexpected range: $range")
          total =
            range.substringAfter("/", "").trim().toLongOrNull()
              ?: (existing + connection.contentLengthLong)
        }
        416 -> {
          // Nothing left to fetch: the file was already fully downloaded earlier.
          val known = store.expectedSize(spec).takeIf { it > 0 } ?: spec.sizeBytes
          if (existing == known) return existing
          part.delete()
          throw IOException("Saved part did not match, starting again")
        }
        HttpURLConnection.HTTP_UNAUTHORIZED,
        HttpURLConnection.HTTP_FORBIDDEN ->
          throw FatalDownloadException(ERR_LOGIN, "The server asked for a login (HTTP $code)")
        HttpURLConnection.HTTP_NOT_FOUND ->
          throw FatalDownloadException(ERR_NOT_FOUND, "The file was not found (HTTP 404)")
        else -> throw IOException("Server replied HTTP $code")
      }

      val expectedTotal = store.expectedSize(spec).takeIf { it > 0 } ?: total
      if (expectedTotal <= 0) throw IOException("The server did not say how big the file is")
      if (Device.freeStorageBytes(store.dir) < expectedTotal - existing) {
        throw FatalDownloadException(ERR_STORAGE, "Not enough free storage")
      }

      RandomAccessFile(part, "rw").use { out ->
        out.setLength(existing)
        out.seek(existing)
        connection.inputStream.use { input ->
          val buffer = ByteArray(256 * 1024)
          var done = existing
          while (true) {
            if (isStopped) throw CancellationException("Download paused")
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            done += read
            report(done, expectedTotal, PHASE_DOWNLOADING)
            showNotification(spec, done, expectedTotal)
          }
        }
      }

      if (part.length() != expectedTotal) {
        throw IOException("Download ended early at ${part.length()} of $expectedTotal bytes")
      }
      return expectedTotal
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Opens the download address. Hugging Face first answers with the file's checksum
   * and size, then points to the server that holds the file; this follows that pointer.
   */
  private fun openFollowingRedirects(
    spec: ModelSpec,
    store: ModelStore,
    resumeFrom: Long,
  ): HttpURLConnection {
    var url = URL(spec.url)
    repeat(8) {
      val connection = url.openConnection() as HttpURLConnection
      connection.instanceFollowRedirects = false
      connection.connectTimeout = 30_000
      connection.readTimeout = 30_000
      connection.setRequestProperty("User-Agent", "OfflineAI-Android")
      connection.setRequestProperty("Accept-Encoding", "identity")
      if (resumeFrom > 0) connection.setRequestProperty("Range", "bytes=$resumeFrom-")
      val code = connection.responseCode

      val etag = connection.getHeaderField("X-Linked-Etag")?.trim()?.trim('"')?.lowercase()
      val linkedSize = connection.getHeaderField("X-Linked-Size")?.trim()?.toLongOrNull()
      if (etag != null || linkedSize != null) {
        store.rememberExpected(spec, etag?.takeIf { SHA256_PATTERN.matches(it) }, linkedSize)
      }

      if (code !in REDIRECT_CODES) return connection
      val location = connection.getHeaderField("Location")
      connection.disconnect()
      if (location == null) throw IOException("Redirect without an address")
      url = URL(url, location)
    }
    throw IOException("Too many redirects")
  }

  /** Checks the finished file: exact size, and its SHA-256 checksum when the server gave one. */
  private suspend fun verify(spec: ModelSpec, store: ModelStore, part: File, total: Long): Boolean {
    if (part.length() != total) return false
    val expected = spec.sha256 ?: store.expectedSha256(spec) ?: return true
    val digest = MessageDigest.getInstance("SHA-256")
    FileInputStream(part).use { input ->
      val buffer = ByteArray(1024 * 1024)
      var done = 0L
      while (true) {
        if (isStopped) throw CancellationException("Download paused")
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
        done += read
        report(done, total, PHASE_VERIFYING)
      }
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it) }
    if (actual != expected) Log.w(TAG, "Checksum mismatch: expected $expected but got $actual")
    return actual == expected
  }

  private suspend fun report(done: Long, total: Long, phase: String, force: Boolean = false) {
    val now = System.currentTimeMillis()
    if (!force && now - lastProgressAt < 400) return
    lastProgressAt = now
    setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total, KEY_PHASE to phase))
  }

  /** Shows the ongoing download in the notification bar. It is fine if Android refuses. */
  private suspend fun showNotification(
    spec: ModelSpec,
    done: Long,
    total: Long,
    force: Boolean = false,
  ) {
    val now = System.currentTimeMillis()
    if (!force && now - lastNotificationAt < 1500) return
    lastNotificationAt = now
    try {
      setForeground(foregroundInfo(spec, done, total))
    } catch (e: Exception) {
      // Android does not always allow this when the app is in the background.
      // The download still runs, just without the notification.
    }
  }

  private fun foregroundInfo(spec: ModelSpec, done: Long, total: Long): ForegroundInfo {
    val context = applicationContext
    val open =
      PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val percent = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
    val words = com.offlineai.assistant.Languages.wrap(context)
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setContentTitle(words.getString(R.string.n_downloading))
        .setContentText(words.getString(R.string.n_download_progress, percent.toString(), Device.formatSize(total)))
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setProgress(100, percent, false)
        .setContentIntent(open)
        .build()
    val id = NOTIFICATION_ID + Models.all.indexOf(spec).coerceAtLeast(0)
    return ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
  }

  companion object {
    private const val TAG = "OfflineAiDownload"
    private const val MAX_ATTEMPTS = 6
    private const val NOTIFICATION_ID = 4100
    const val CHANNEL_ID = "downloads"

    const val KEY_MODEL = "model"
    const val KEY_DONE = "done"
    const val KEY_TOTAL = "total"
    const val KEY_PHASE = "phase"
    const val KEY_ERROR = "error"

    const val PHASE_DOWNLOADING = "downloading"
    const val PHASE_VERIFYING = "verifying"

    const val ERR_STORAGE = "storage"
    const val ERR_NETWORK = "network"
    const val ERR_VERIFY = "verify"
    const val ERR_LOGIN = "login"
    const val ERR_NOT_FOUND = "not_found"
    const val ERR_OTHER = "other"

    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    private val SHA256_PATTERN = Regex("[0-9a-f]{64}")

    fun createNotificationChannel(context: Context) {
      val manager = context.getSystemService(NotificationManager::class.java)
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          com.offlineai.assistant.Languages.wrap(context).getString(R.string.ch_downloads),
          NotificationManager.IMPORTANCE_LOW,
        )
      )
    }
  }
}
