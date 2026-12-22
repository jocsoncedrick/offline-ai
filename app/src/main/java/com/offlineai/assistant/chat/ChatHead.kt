package com.offlineai.assistant.chat

import android.util.JsonReader
import java.io.Reader

/**
 * Reads only the start of a saved chat (its id, title and when it last changed), which is all the
 * chat list needs. Chats are saved with these first and the messages last, so the messages are
 * never read: the list opens quickly even with hundreds of long chats.
 */
object ChatHead {
  data class Head(val id: String, val title: String, val updatedAt: Long)

  /** The start of a chat, or null if it cannot be read this way. */
  fun read(input: Reader): Head? =
    try {
      JsonReader(input).use { r ->
        var id: String? = null
        var title: String? = null
        var updatedAt: Long? = null
        r.beginObject()
        while (r.hasNext()) {
          when (r.nextName()) {
            "id" -> id = r.nextString()
            "title" -> title = r.nextString()
            "updatedAt" -> updatedAt = r.nextLong()
            else -> r.skipValue()
          }
          if (id != null && title != null && updatedAt != null) break
        }
        if (id == null) null else Head(id, title ?: "Chat", updatedAt ?: 0L)
      }
    } catch (e: Exception) {
      null
    }
}
