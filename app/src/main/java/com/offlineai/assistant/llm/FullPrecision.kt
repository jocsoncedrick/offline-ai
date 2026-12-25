package com.offlineai.assistant.llm

import android.content.SharedPreferences

/**
 * Whether this phone's graphics chip can run a model at full precision, remembered for each model.
 *
 * The engine normally works at half precision there, and Gemma 4 then mixes up digits ("8500" becomes
 * "80000"), even in a short chat, because the app's instructions already fill much of the text it holds.
 * Full precision keeps them right (see .github/workflows/precision-check.yml). A few graphics chips
 * can't start with it, or start and then fail on the first answer, so what happened is written down and
 * those phones go back to half precision. Each new version of the app tries again, because the engine
 * may have changed.
 */
class FullPrecision(private val prefs: SharedPreferences, private val appVersion: Int) {
  /**
   * True when [modelId] should be started at full precision. Ask once before each start: a try that
   * is still open means the app was closed suddenly in the middle of it, and that counts against it.
   */
  fun shouldTry(modelId: String): Boolean {
    if (prefs.getBoolean(TRYING + modelId, false)) strike(modelId)
    return prefs.getInt(FAILED + modelId, NEVER) != appVersion
  }

  /** True once the model has written something at full precision in this version of the app. */
  fun works(modelId: String): Boolean = prefs.getInt(WORKED + modelId, NEVER) == appVersion

  /** Call before a step that could close the app: starting the model, or its first answer. */
  fun trying(modelId: String) {
    prefs.edit().putBoolean(TRYING + modelId, true).commit()
  }

  /** That step ended and the app is still running, whatever came of it. */
  fun survived(modelId: String) {
    val e = prefs.edit().remove(TRYING + modelId)
    if (works(modelId)) e.remove(STRIKES + modelId)
    e.commit()
  }

  /** The model wrote something at full precision. */
  fun worked(modelId: String) {
    prefs.edit().remove(TRYING + modelId).remove(STRIKES + modelId).putInt(WORKED + modelId, appVersion).apply()
  }

  /** There was no memory for it. That can pass, so it only counts as not working the second time. */
  fun ranOutOfMemory(modelId: String) = strike(modelId)

  /** It doesn't work here, so half precision is used until the app is updated. */
  fun failed(modelId: String) {
    prefs.edit()
      .remove(TRYING + modelId)
      .remove(STRIKES + modelId)
      .remove(WORKED + modelId)
      .putInt(FAILED + modelId, appVersion)
      .commit()
  }

  /** Forgets what happened with every model, so full precision is tried again. */
  fun forget() {
    val e = prefs.edit()
    for (key in prefs.all.keys) if (key.startsWith(PREFIX)) e.remove(key)
    e.commit()
  }

  private fun strike(modelId: String) {
    val strikes = prefs.getInt(STRIKES + modelId, 0) + 1
    prefs.edit().remove(TRYING + modelId).putInt(STRIKES + modelId, strikes).commit()
    if (strikes >= MAX_STRIKES) failed(modelId)
  }

  companion object {
    private const val PREFIX = "full_precision_"
    private const val TRYING = PREFIX + "trying_"
    private const val STRIKES = PREFIX + "strikes_"
    private const val WORKED = PREFIX + "worked_"
    private const val FAILED = PREFIX + "failed_"
    private const val NEVER = -1

    /** Two in a row, so that closing the app at a bad moment once doesn't count as a fault. */
    private const val MAX_STRIKES = 2

    /** The ways to start the model, in order: at full precision first where it [canTry]. */
    fun attempts(canTry: Boolean): List<Boolean> = if (canTry) listOf(true, false) else listOf(false)
  }
}
