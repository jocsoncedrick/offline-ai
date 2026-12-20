package com.offlineai.assistant.chat

/** Chat titles: made from the first question, or chosen by the person. */
object ChatTitles {
  const val MAX_LENGTH = 60

  /** The title a chat gets by itself: the start of its first question, on one line. */
  fun auto(messages: List<ChatMessage>): String {
    val first = messages.firstOrNull { it.fromUser }?.text.orEmpty()
    return first.replace('\n', ' ').trim().take(48).ifEmpty { "Chat" }
  }

  /** A title the person typed, tidied onto one line, or null if nothing is left. */
  fun clean(input: String): String? {
    val one = input.replace(Regex("\\s+"), " ").trim()
    return one.take(MAX_LENGTH).trim().ifEmpty { null }
  }

  /** A file name made from a chat's title, safe on every phone and computer, ending in .[extension]. */
  fun fileName(title: String, extension: String): String {
    val safe = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim()
    return safe.take(MAX_LENGTH).trim().ifEmpty { "Chat" } + "." + extension
  }
}
