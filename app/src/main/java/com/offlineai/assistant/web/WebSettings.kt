package com.offlineai.assistant.web

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The person's web search choices, kept on the phone. */
class WebSettings(context: Context) {
  private val prefs = context.getSharedPreferences("web_options", Context.MODE_PRIVATE)

  private val _auto = MutableStateFlow(prefs.getBoolean(KEY_AUTO, true))
  /** Search by itself, when online, for questions about news, weather, prices and the like. */
  val auto: StateFlow<Boolean> = _auto

  private val _mobileData = MutableStateFlow(prefs.getBoolean(KEY_MOBILE_DATA, true))
  /** Search on mobile data when there is no Wi-Fi (on by default). If off, the app asks first. */
  val mobileData: StateFlow<Boolean> = _mobileData

  fun setAuto(on: Boolean) {
    _auto.value = on
    prefs.edit().putBoolean(KEY_AUTO, on).apply()
  }

  fun setMobileData(on: Boolean) {
    _mobileData.value = on
    prefs.edit().putBoolean(KEY_MOBILE_DATA, on).apply()
  }

  private companion object {
    const val KEY_AUTO = "auto_search"
    const val KEY_MOBILE_DATA = "mobile_data_search"
  }
}
