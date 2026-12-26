package com.offlineai.assistant.model

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.StatFs
import com.offlineai.assistant.AppConfig
import java.io.File
import java.util.Locale

/** Small checks about the phone: memory, free storage and the kind of internet connection. */
object Device {
  private const val GIB = 1024L * 1024L * 1024L

  private fun memoryInfo(context: Context): ActivityManager.MemoryInfo {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    return ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
  }

  fun totalRamBytes(context: Context): Long = memoryInfo(context).totalMem

  /** True when Android itself says the phone is running short of memory right now. */
  fun isLowOnMemory(context: Context): Boolean = memoryInfo(context).lowMemory

  /**
   * Phones sold as "8 GB" report a little less than 8, and "12 GB" phones a little
   * less than 12, so the limits here are set slightly below the advertised sizes.
   */
  fun hasRamFor(context: Context, spec: ModelSpec): Boolean {
    val needed = if (spec.minRamGb >= 12) 10L * GIB else 6L * GIB + GIB / 2
    return totalRamBytes(context) >= needed
  }

  /**
   * How much text (in tokens) [spec] can keep in mind on a phone with [totalRam] bytes of memory.
   *
   * The bigger model needs a 16 GB phone for the larger room. A 12 GB one (Galaxy S24 Ultra) can start
   * it that way, but then Android closes the app on the first question, when the part that reads
   * photos is loaded as well.
   */
  fun contextTokens(totalRam: Long, spec: ModelSpec, savesMemory: Boolean): Int {
    val neededForLarge = if (spec.minRamGb >= 12) 14L * GIB else 10L * GIB
    return if (totalRam >= neededForLarge && !savesMemory) AppConfig.CONTEXT_TOKENS_LARGE
    else AppConfig.CONTEXT_TOKENS_STANDARD
  }

  fun freeStorageBytes(dir: File): Long =
    try {
      StatFs(dir.path).availableBytes
    } catch (e: Exception) {
      0L
    }

  /** Phone tests set this to pretend the phone is on mobile data (true) or Wi-Fi (false). */
  @Volatile var mobileDataForTests: Boolean? = null

  fun isOnline(context: Context): Boolean {
    if (mobileDataForTests != null) return true
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  /** True on mobile data or any other connection where data may cost money. */
  fun isMetered(context: Context): Boolean {
    mobileDataForTests?.let { return it }
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    return cm.isActiveNetworkMetered
  }

  /** Shows a size the way people read it, for example "2.6 GB". */
  fun formatSize(bytes: Long): String =
    when {
      bytes >= 1_000_000_000L -> String.format(Locale.US, "%.1f GB", bytes / 1e9)
      bytes >= 1_000_000L -> String.format(Locale.US, "%.0f MB", bytes / 1e6)
      else -> String.format(Locale.US, "%.0f KB", bytes / 1e3)
    }
}
