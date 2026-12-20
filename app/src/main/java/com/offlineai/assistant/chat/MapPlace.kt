package com.offlineai.assistant.chat

import android.content.Intent
import android.net.Uri
import org.json.JSONObject

/**
 * A place the AI suggested opening on a map. It is shown under the answer as a button that opens
 * the phone's maps app searching for [query], such as "Dubai Mall, Dubai".
 */
data class MapPlace(val query: String, val label: String = "") {
  /** What the button says: the short name if the AI gave one, otherwise the search itself. */
  val title: String get() = label.ifBlank { query }

  /** Opens any maps app on the phone at a search for this place. */
  fun intent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query)))

  fun toJson(): JSONObject =
    JSONObject().apply {
      put("query", query)
      if (label.isNotBlank()) put("label", label)
    }

  companion object {
    const val NAME = "open_in_maps"

    /** The most buttons one answer can offer. */
    const val MAX_PER_ANSWER = 3

    fun fromJson(o: JSONObject): MapPlace? = parse(o.optString("query"), o.optString("label"))

    /** A place from what the AI asked for, or null when it gave no place. */
    fun parse(query: String, label: String = ""): MapPlace? {
      val q = query.trim().replace(Regex("\\s+"), " ").take(150)
      if (q.length < 2) return null
      val l = label.trim().take(60)
      return MapPlace(q, if (l.equals(q, ignoreCase = true)) "" else l)
    }

    /** Reads the AI's request, keeps it with [onProposed], and says what happened. */
    fun handle(paramsJsonString: String, onProposed: (MapPlace) -> Boolean): String {
      val o =
        try {
          JSONObject(paramsJsonString)
        } catch (e: Exception) {
          JSONObject()
        }
      val place =
        parse(o.optString("place"), o.optString("label"))
          ?: return JSONObject().put("error", "Give the place's name and city, such as 'Dubai Mall, Dubai'").toString()
      if (!onProposed(place)) {
        return JSONObject().put("error", "No more map buttons can be offered in this answer").toString()
      }
      return JSONObject()
        .put(
          "result",
          "A button that opens this place in the phone's maps app is now shown under your answer. " +
            "Tell the person they can tap it for the map and directions.",
        )
        .toString()
    }

    val DESCRIPTION =
      """
      {
        "name": "open_in_maps",
        "description": "Shows a button under the answer that opens the phone's maps app at a place, where the person can see it and get directions. Call it once for each place the person wants to find or go to.",
        "parameters": {
          "type": "object",
          "properties": {
            "place": { "type": "string", "description": "What to search for on the map: the place's name and its city, such as 'Dubai Mall, Dubai' or 'pharmacy near Al Barsha, Dubai'." },
            "label": { "type": "string", "description": "A short name for the button, such as 'Dubai Mall', if the search is long." }
          },
          "required": ["place"]
        }
      }
      """
        .trimIndent()

    private val WANTED =
      Regex(
        "(?i)\\b(directions?|how (do|can|should) i get|way to|navigate|route|maps?|near me|nearest|closest|where is|where's|location of)\\b" +
          "|كيف أصل|كيف اصل|كيف أروح|كيف اروح|طريق|خريطة|الخريطة|خرائط|اتجاهات|أقرب|اقرب|وين|أين يقع|اين يقع|موقع"
      )

    /** Whether a message asks where a place is or how to get there, so the AI is offered the tool. */
    fun wanted(text: String): Boolean = WANTED.containsMatchIn(text)
  }
}
