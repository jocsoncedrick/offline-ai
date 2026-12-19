package com.offlineai.assistant.chat

import org.json.JSONArray
import org.json.JSONObject

/** A message the person saved so they can reuse it later. */
data class Template(val id: String, val title: String, val text: String)

/** Pure list logic for saved templates, kept apart from Android so it can be tested. */
object Templates {
  const val MAX_COUNT = 50
  const val MAX_TEXT = 4000
  const val MAX_TITLE = 48

  fun titleFor(text: String): String =
    text.replace(Regex("\\s+"), " ").trim().take(MAX_TITLE).ifEmpty { "Template" }

  /** Adds [text] at the top. The same text is never saved twice; it just moves to the top. */
  fun add(list: List<Template>, id: String, text: String): List<Template> {
    val clean = text.trim().take(MAX_TEXT)
    if (clean.isEmpty()) return list
    val others = list.filter { it.text != clean }
    return (listOf(Template(id, titleFor(clean), clean)) + others).take(MAX_COUNT)
  }

  fun remove(list: List<Template>, id: String): List<Template> = list.filter { it.id != id }

  fun toJson(list: List<Template>): String =
    JSONArray()
      .also { arr ->
        list.forEach {
          arr.put(JSONObject().put("id", it.id).put("title", it.title).put("text", it.text))
        }
      }
      .toString()

  /** Reads what [toJson] wrote. Anything unreadable gives an empty list instead of a crash. */
  fun fromJson(json: String?): List<Template> {
    if (json.isNullOrBlank()) return emptyList()
    return try {
      val arr = JSONArray(json)
      (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val text = o.optString("text")
        if (text.isBlank()) null else Template(o.optString("id", "t$i"), o.optString("title", titleFor(text)), text)
      }
    } catch (e: Exception) {
      emptyList()
    }
  }
}
