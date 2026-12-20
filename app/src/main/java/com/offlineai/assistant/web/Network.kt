package com.offlineai.assistant.web

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** How the phone is connected right now. */
enum class NetworkKind {
  OFFLINE,
  /** Wi-Fi or another connection that is not charged by the amount of data. */
  WIFI,
  /** Mobile data, a hotspot or another connection that may cost money per MB. */
  MOBILE,
}

object Network {
  fun current(context: Context): NetworkKind {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return NetworkKind.OFFLINE
    val active = cm.activeNetwork ?: return NetworkKind.OFFLINE
    val caps = cm.getNetworkCapabilities(active) ?: return NetworkKind.OFFLINE
    val online =
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    if (!online) return NetworkKind.OFFLINE
    return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) NetworkKind.WIFI
    else NetworkKind.MOBILE
  }
}
