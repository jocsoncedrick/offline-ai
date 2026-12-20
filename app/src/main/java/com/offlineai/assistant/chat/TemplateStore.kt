package com.offlineai.assistant.chat

import android.content.Context
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Keeps saved templates in the app's private storage on the phone. */
class TemplateStore(context: Context) {
  private val prefs = context.getSharedPreferences("templates", Context.MODE_PRIVATE)
  private val _templates = MutableStateFlow(Templates.fromJson(prefs.getString("list", null)))
  val templates: StateFlow<List<Template>> = _templates

  fun add(text: String) = update(Templates.add(_templates.value, UUID.randomUUID().toString(), text))

  fun remove(id: String) = update(Templates.remove(_templates.value, id))

  /** The saved templates as text, for a backup. */
  fun toJson(): String = Templates.toJson(_templates.value)

  /** Adds the templates from a backup. Returns how many were new. */
  fun addFromBackup(json: String?): Int {
    val before = _templates.value
    val merged = Templates.merge(before, Templates.fromJson(json)) { UUID.randomUUID().toString() }
    if (merged.size != before.size) update(merged)
    return merged.size - before.size
  }

  private fun update(list: List<Template>) {
    prefs.edit().putString("list", Templates.toJson(list)).commit()
    _templates.value = list
  }
}
