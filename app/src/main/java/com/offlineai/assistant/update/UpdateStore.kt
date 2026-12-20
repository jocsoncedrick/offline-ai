package com.offlineai.assistant.update

import android.content.Context
import com.offlineai.assistant.model.ModelSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Remembers the weekly-check setting and what the last check found. All on the phone. */
class UpdateStore(context: Context) {
  private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

  private val _enabled = MutableStateFlow(prefs.getBoolean("enabled", false))
  /** The weekly check is off until the person switches it on. */
  val enabled: StateFlow<Boolean> = _enabled

  private val _lastChecked = MutableStateFlow(prefs.getLong("lastChecked", 0L))
  val lastChecked: StateFlow<Long> = _lastChecked

  private val _lastResult = MutableStateFlow(prefs.getString("lastResult", "").orEmpty())
  /** A short sentence about how the last check went. */
  val lastResult: StateFlow<String> = _lastResult

  private val _templates = MutableStateFlow(readTemplates())
  /** Templates offered and not yet added or dismissed. */
  val templates: StateFlow<List<OfferedTemplate>> = _templates

  private val _models = MutableStateFlow(readModels())
  /** Models offered that are not built into the app. */
  val models: StateFlow<List<ModelSpec>> = _models

  fun setEnabled(on: Boolean) {
    prefs.edit().putBoolean("enabled", on).commit()
    _enabled.value = on
  }

  /** Saves what a check found. Templates already added or dismissed are not offered again. */
  fun record(offer: UpdateOffer, now: Long) {
    val seen = prefs.getStringSet("seen", emptySet()).orEmpty()
    // Keep models offered earlier, so one that was downloaded is never forgotten.
    val models =
      (_models.value.filter { old -> offer.models.none { it.id == old.id } } + offer.models)
        .takeLast(6)
    val fresh = offer.templates.filter { it.text.hashCode().toString() !in seen }
    prefs
      .edit()
      .putLong("lastChecked", now)
      .putString("lastResult", resultText(fresh.size, offer.models.size))
      .putString("templates", templatesJson(fresh))
      .putString("models", modelsJson(models))
      .commit()
    _lastChecked.value = now
    _lastResult.value = resultText(fresh.size, offer.models.size)
    _templates.value = fresh
    _models.value = models
  }

  fun recordFailure(now: Long) {
    val text = FAILED
    prefs.edit().putLong("lastChecked", now).putString("lastResult", text).commit()
    _lastChecked.value = now
    _lastResult.value = text
  }

  /** The person added or dismissed a template, so it is not offered again. */
  fun resolveTemplate(t: OfferedTemplate) {
    val seen = prefs.getStringSet("seen", emptySet()).orEmpty() + t.text.hashCode().toString()
    val rest = _templates.value - t
    prefs.edit().putStringSet("seen", seen).putString("templates", templatesJson(rest)).commit()
    _templates.value = rest
  }

  /** Saved as a short code, so the card can word it in the app's language. */
  private fun resultText(templates: Int, models: Int) = "$FOUND$templates:$models"

  companion object {
    const val FAILED = "failed"
    const val FOUND = "found:"

    /** The template and model counts in a saved result, or null for any other result. */
    fun counts(result: String): Pair<Int, Int>? {
      if (!result.startsWith(FOUND)) return null
      val parts = result.removePrefix(FOUND).split(':')
      val t = parts.getOrNull(0)?.toIntOrNull() ?: return null
      val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
      return t to m
    }
  }

  private fun templatesJson(list: List<OfferedTemplate>) =
    JSONArray().also { a ->
        list.forEach { a.put(JSONObject().put("title", it.title).put("text", it.text)) }
      }
      .toString()

  private fun readTemplates(): List<OfferedTemplate> =
    try {
      val a = JSONArray(prefs.getString("templates", "[]"))
      (0 until a.length()).map {
        val o = a.getJSONObject(it)
        OfferedTemplate(o.getString("title"), o.getString("text"))
      }
    } catch (e: Exception) {
      emptyList()
    }

  private fun modelsJson(list: List<ModelSpec>) =
    JSONArray().also { a ->
        list.forEach {
          a.put(
            JSONObject()
              .put("id", it.id)
              .put("displayName", it.displayName)
              .put("repo", it.repo)
              .put("commit", it.commit)
              .put("fileName", it.fileName)
              .put("sizeBytes", it.sizeBytes)
              .put("minRamGb", it.minRamGb)
          )
        }
      }
      .toString()

  private fun readModels(): List<ModelSpec> =
    try {
      val a = JSONArray(prefs.getString("models", "[]"))
      (0 until a.length()).map {
        val o = a.getJSONObject(it)
        ModelSpec(
          o.getString("id"),
          o.getString("displayName"),
          o.getString("repo"),
          o.getString("commit"),
          o.getString("fileName"),
          o.getLong("sizeBytes"),
          o.getInt("minRamGb"),
        )
      }
    } catch (e: Exception) {
      emptyList()
    }
}
