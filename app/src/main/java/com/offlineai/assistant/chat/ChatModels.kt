package com.offlineai.assistant.chat

import com.offlineai.assistant.web.WebSource
import com.offlineai.assistant.web.WebUse
import org.json.JSONArray
import org.json.JSONObject

/** One message in a chat, either from the person or from the assistant. */
data class ChatMessage(
  val id: String,
  val fromUser: Boolean,
  val text: String,
  val time: Long,
  /** For messages made with a quick action: which action it was. */
  val action: String? = null,
  /** Choices made for the quick action, such as tone or language. */
  val options: Map<String, String> = emptyMap(),
  /** A second piece of text some actions use (for Reply: what to say back). */
  val extra: String? = null,
  /** Sums the calculator worked out for this answer, as "2 + 2 = 4". */
  val calculations: List<String> = emptyList(),
  val stopped: Boolean = false,
  /** How the answer ended when it didn't end by itself: one of the [AnswerEnding] values. */
  val ending: String = AnswerEnding.WHOLE,
  val isError: Boolean = false,
  /** The person's rating of an answer: 1 for thumbs up, -1 for thumbs down, 0 for none. */
  val rating: Int = 0,
  /** Kept under Saved answers in the side menu, so it can be found again without searching. */
  val saved: Boolean = false,
  /** Photos and files attached to a message from the person. */
  val attachments: List<Attachment> = emptyList(),
  /** The model's reasoning, written before the answer when "Think harder" was on. */
  val thought: String = "",
  /** Web pages and services the answer used, listed under it as links. */
  val sources: List<WebSource> = emptyList(),
  /** How the answer relates to the web: one of the [WebUse] values. */
  val web: String = WebUse.NONE,
  /** Events the AI suggested for the calendar, shown under the answer as buttons. */
  val events: List<CalendarEvent> = emptyList(),
  /** Timers and alarms the AI suggested, shown under the answer as buttons. */
  val clocks: List<ClockAction> = emptyList(),
  /** Places the AI suggested opening on a map, shown under the answer as buttons. */
  val places: List<MapPlace> = emptyList(),
  /** How long the answer took on this phone, shown in its menu. */
  val speed: AnswerSpeed? = null,
  /** An email the person asked the AI to write, offered as a button for their email app. */
  val email: EmailDraft? = null,
  /** A WhatsApp or text message the person asked the AI to write, offered as a button. */
  val textMessage: MessageDraft? = null,
) {
  fun toJson(): JSONObject =
    JSONObject().apply {
      put("id", id)
      put("fromUser", fromUser)
      put("text", text)
      put("time", time)
      if (action != null) put("action", action)
      if (options.isNotEmpty()) put("options", JSONObject(options))
      if (extra != null) put("extra", extra)
      if (calculations.isNotEmpty()) put("calculations", JSONArray(calculations))
      if (stopped) put("stopped", true)
      if (ending.isNotEmpty()) put("ending", ending)
      if (isError) put("isError", true)
      if (rating != 0) put("rating", rating)
      if (saved) put("saved", true)
      if (attachments.isNotEmpty()) put("attachments", JSONArray().also { a -> attachments.forEach { a.put(it.toJson()) } })
      if (thought.isNotEmpty()) put("thought", thought)
      if (sources.isNotEmpty()) put("sources", JSONArray().also { a -> sources.forEach { a.put(it.toJson()) } })
      if (web.isNotEmpty()) put("web", web)
      if (events.isNotEmpty()) put("events", JSONArray().also { a -> events.forEach { a.put(it.toJson()) } })
      if (clocks.isNotEmpty()) put("clocks", JSONArray().also { a -> clocks.forEach { a.put(it.toJson()) } })
      if (places.isNotEmpty()) put("places", JSONArray().also { a -> places.forEach { a.put(it.toJson()) } })
      speed?.let { put("speed", it.toJson()) }
      email?.let { put("email", it.toJson()) }
      textMessage?.let { put("textMessage", it.toJson()) }
    }

  companion object {
    fun fromJson(o: JSONObject): ChatMessage {
      val options = mutableMapOf<String, String>()
      o.optJSONObject("options")?.let { obj ->
        for (key in obj.keys()) options[key] = obj.optString(key)
      }
      val calculations = mutableListOf<String>()
      o.optJSONArray("calculations")?.let { arr ->
        for (i in 0 until arr.length()) calculations.add(arr.optString(i))
      }
      return ChatMessage(
        id = o.getString("id"),
        fromUser = o.getBoolean("fromUser"),
        text = o.optString("text"),
        time = o.optLong("time"),
        action = if (o.has("action")) o.getString("action") else null,
        options = options,
        extra = if (o.has("extra")) o.getString("extra") else null,
        calculations = calculations,
        stopped = o.optBoolean("stopped", false),
        ending = o.optString("ending", AnswerEnding.WHOLE),
        isError = o.optBoolean("isError", false),
        rating = o.optInt("rating", 0).coerceIn(-1, 1),
        saved = o.optBoolean("saved", false),
        attachments =
          o.optJSONArray("attachments")?.let { arr ->
            (0 until arr.length()).map { Attachment.fromJson(arr.getJSONObject(it)) }
          } ?: emptyList(),
        thought = o.optString("thought", ""),
        sources =
          o.optJSONArray("sources")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(WebSource::fromJson) }
          } ?: emptyList(),
        web = o.optString("web", WebUse.NONE),
        events =
          o.optJSONArray("events")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(CalendarEvent::fromJson) }
          } ?: emptyList(),
        clocks =
          o.optJSONArray("clocks")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(ClockAction::fromJson) }
          } ?: emptyList(),
        places =
          o.optJSONArray("places")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(MapPlace::fromJson) }
          } ?: emptyList(),
        speed = AnswerSpeed.fromJson(o.optJSONObject("speed")),
        email = EmailDraft.fromJson(o.optJSONObject("email")),
        textMessage = MessageDraft.fromJson(o.optJSONObject("textMessage")),
      )
    }
  }
}

/** A whole conversation. */
data class Chat(
  val id: String,
  val title: String,
  val createdAt: Long,
  val updatedAt: Long,
  val messages: List<ChatMessage>,
  /** True once the person has named the chat, so the title is no longer made from the first question. */
  val renamed: Boolean = false,
) {
  fun toJson(): JSONObject =
    JSONObject().apply {
      put("id", id)
      put("title", title)
      if (renamed) put("renamed", true)
      put("createdAt", createdAt)
      put("updatedAt", updatedAt)
      put("messages", JSONArray().also { arr -> messages.forEach { arr.put(it.toJson()) } })
    }

  companion object {
    fun fromJson(o: JSONObject): Chat {
      val list = mutableListOf<ChatMessage>()
      val arr = o.optJSONArray("messages") ?: JSONArray()
      for (i in 0 until arr.length()) list.add(ChatMessage.fromJson(arr.getJSONObject(i)))
      return Chat(
        id = o.getString("id"),
        title = o.optString("title", "Chat"),
        createdAt = o.optLong("createdAt"),
        updatedAt = o.optLong("updatedAt"),
        messages = list,
        renamed = o.optBoolean("renamed", false),
      )
    }
  }
}

/** The short entry shown in the chat history list. */
data class ChatSummary(
  val id: String,
  val title: String,
  val updatedAt: Long,
  /** Pinned chats stay at the top of the history list. */
  val pinned: Boolean = false,
)
