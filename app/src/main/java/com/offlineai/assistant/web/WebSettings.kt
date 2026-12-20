package com.offlineai.assistant.web

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The person's web search choices, kept on the phone. */
class WebSettings(context: Context) {
  private val prefs = context.getSharedPreferences("web_options", Context.MODE_PRIVATE)
  // Opened only when a key is read or saved, since it starts Android's keystore.
  private val secrets by lazy { SecretStore(context.applicationContext) }

  private val _braveKeySet = MutableStateFlow(prefs.getBoolean(KEY_BRAVE_SET, false))
  /** Whether the person has saved a Brave Search key. The key itself is kept encrypted. */
  val braveKeySet: StateFlow<Boolean> = _braveKeySet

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

  /** Saves the person's Brave Search key, or removes it when [key] is blank. */
  fun setBraveKey(key: String?) {
    val k = key?.trim().orEmpty()
    secrets.put(SECRET_BRAVE, k.ifEmpty { null })
    _braveKeySet.value = k.isNotEmpty()
    prefs.edit().putBoolean(KEY_BRAVE_SET, k.isNotEmpty()).apply()
  }

  /**
   * The full web search to add to the free sources, or null to use only those. Reads the
   * saved key, so call it off the main thread.
   */
  fun searchProvider(): SearchProvider? {
    if (!_braveKeySet.value) return null
    return SearchProviders.create(SearchProviders.BRAVE, runCatching { secrets.get(SECRET_BRAVE) }.getOrNull())
  }

  private companion object {
    const val KEY_BRAVE_SET = "brave_key_set"
    const val SECRET_BRAVE = "brave_search_key"
    const val KEY_AUTO = "auto_search"
    const val KEY_MOBILE_DATA = "mobile_data_search"
  }
}
