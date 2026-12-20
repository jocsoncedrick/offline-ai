package com.offlineai.assistant.chat

/** Chat titles: made from the first question, or chosen by the person. */
object ChatTitles {
  const val MAX_LENGTH = 60

  private const val AUTO_LENGTH = 48

  /**
   * The title a chat gets by itself: the start of its first question, on one line, cut at a
   * word with "…" when it's long. A quick action's name goes in front ("Summarise: …"), and a
   * question with only a photo or file is named after it.
   */
  fun auto(messages: List<ChatMessage>): String {
    val first = messages.firstOrNull { it.fromUser } ?: return "Chat"
    val text = first.text.replace(Regex("\\s+"), " ").trim()
    val attachment = first.attachments.firstOrNull()
    val subject =
      when {
        text.isNotEmpty() -> text
        attachment == null -> ""
        attachment.isImage -> "Photo"
        attachment.isAudio -> "Recording: " + attachment.name
        else -> attachment.name
      }
    val label = QuickAction.byId(first.action)?.label
    val whole = if (label != null && subject.isNotEmpty()) "$label: $subject" else label ?: subject
    return shorten(whole).ifEmpty { "Chat" }
  }

  private fun shorten(text: String): String {
    if (text.length <= AUTO_LENGTH) return text
    val cut = text.take(AUTO_LENGTH - 1)
    val space = cut.lastIndexOf(' ')
    return (if (space >= AUTO_LENGTH / 2) cut.substring(0, space) else cut).trimEnd() + "…"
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
