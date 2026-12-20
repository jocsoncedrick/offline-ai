package com.offlineai.assistant.chat

import org.json.JSONObject

/**
 * What the AI's add_to_calendar tool does, kept apart from the tool itself so it can be tested
 * without the AI engine.
 */
object CalendarRequests {
  const val NAME = "add_to_calendar"

  /** Reads the AI's request, keeps the event with [onProposed], and says what happened. */
  fun handle(paramsJsonString: String, onProposed: (CalendarEvent) -> Boolean): String {
    val o =
      try {
        JSONObject(paramsJsonString)
      } catch (e: Exception) {
        JSONObject()
      }
    val event =
      CalendarEvent.parse(
        o.optString("title"),
        o.optString("start"),
        o.optInt("minutes", CalendarEvent.DEFAULT_MINUTES),
        o.optString("place"),
        o.optString("notes"),
      ) ?: return JSONObject().put("error", "Give a title and a start written YYYY-MM-DD or YYYY-MM-DD HH:MM").toString()
    if (!onProposed(event)) {
      return JSONObject().put("error", "No more events can be offered in this answer").toString()
    }
    return JSONObject()
      .put(
        "result",
        "A button to add this to the calendar is now shown under your answer. It is not in the calendar yet: " +
          "the person taps the button and saves it in their calendar app.",
      )
      .toString()
  }

  val DESCRIPTION =
    """
    {
      "name": "add_to_calendar",
      "description": "Shows a button under the answer that opens the phone's calendar with an event filled in, for the person to check and save. Call it once for each event or reminder the person asks to keep.",
      "parameters": {
        "type": "object",
        "properties": {
          "title": { "type": "string", "description": "A short name for the event, such as 'Dentist' or 'Pay the rent'." },
          "start": { "type": "string", "description": "When it starts, written YYYY-MM-DD HH:MM in 24-hour time, or YYYY-MM-DD for a whole day. Work it out from today's date." },
          "minutes": { "type": "integer", "description": "How long it lasts in minutes. 60 if not known." },
          "place": { "type": "string", "description": "Where it is, if known." },
          "notes": { "type": "string", "description": "Anything else worth keeping with it, if any." }
        },
        "required": ["title", "start"]
      }
    }
    """
      .trimIndent()
}
