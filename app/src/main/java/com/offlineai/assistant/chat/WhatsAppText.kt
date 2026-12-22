package com.offlineai.assistant.chat

/**
 * Makes a chat exported from WhatsApp ("Export chat", without media) shorter for the AI to read.
 * Each line of an export starts with the date and time, which take up a large part of the text.
 * Here the date is given once for each day and the time is left out, and lines that only say a
 * photo was left out or a message was deleted are dropped, so much more of a long chat fits.
 */
object WhatsAppText {
  // Android: "20/12/2026, 21:41 - Mark: Hi" or "12/20/26, 9:41 PM - Mark: Hi".
  // iPhone: "[20/12/2026, 21:41:05] Mark: Hi".
  private val LINE =
    Regex(
      "^[\\u200e\\u200f]?\\[?(\\d{1,4}[/.\\-]\\d{1,2}[/.\\-]\\d{1,4}),?\\s+" +
        "(\\d{1,2}[:.]\\d{2}(?:[:.]\\d{2})?(?:[\\s\\u202f\\u00a0]*[AaPp]\\.?\\s?[Mm]\\.?)?)\\]?" +
        "\\s*(?:-\\s+)?(.*)$"
    )

  // Lines with nothing for the AI to read.
  private val EMPTY_LINES =
    listOf(
      "<media omitted>", "<attached:", "image omitted", "video omitted", "audio omitted", "sticker omitted",
      "gif omitted", "document omitted", "this message was deleted", "you deleted this message",
      "null", "<this message was edited>",
    )

  private val NOTICES =
    listOf("end-to-end encrypted", "disappearing messages", "security code", "changed this group", "created group")

  /** Whether [text] looks like a WhatsApp chat export: most of its first lines start with a date and time. */
  fun isChat(text: String): Boolean {
    val lines = text.lineSequence().filter { it.isNotBlank() }.take(40).toList()
    if (lines.size < 3) return false
    val dated = lines.count { line -> LINE.matchEntire(line.trim())?.groupValues?.get(3)?.contains(": ") == true }
    return dated * 10 >= lines.size * 6
  }

  /** The chat with the date once per day, no times and no empty lines. */
  fun compact(text: String): String {
    val out = StringBuilder()
    var day: String? = null
    var keepingLast = false
    for (raw in text.lineSequence()) {
      val line = raw.trimEnd()
      val m = LINE.matchEntire(line.trim())
      if (m == null) {
        // The next line of a message that has more than one line.
        if (keepingLast && line.isNotBlank()) out.append('\n').append(line)
        continue
      }
      val (date, _, rest) = m.destructured
      val said = rest.trim().removePrefix("\u200e")
      val words = said.substringAfter(": ", "").trim().removePrefix("\u200e").lowercase()
      val notice = !said.contains(": ") && NOTICES.any { said.lowercase().contains(it) }
      if (notice || EMPTY_LINES.any { words == it || words.startsWith(it) || words.endsWith(it) }) {
        keepingLast = false
        continue
      }
      if (date != day) {
        if (out.isNotEmpty()) out.append("\n\n")
        out.append(date).append('\n')
        day = date
      } else {
        out.append('\n')
      }
      out.append(said)
      keepingLast = true
    }
    return out.toString().trim()
  }
}
