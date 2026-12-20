package com.offlineai.assistant.chat

/** A photo or file that another app shared with Offline AI. */
data class SharedFile(val uri: android.net.Uri, val isImage: Boolean)

/** Text that another app shared with Offline AI, tidied for the message box. */
object SharedText {
  /** The most text put into the message box at once. Longer text is cut. */
  const val MAX_CHARS = 8000

  /**
   * Joins a shared [subject] (often a page title) and [text] (often the page's address or a
   * quote). The subject is left out when the text already holds it. Returns null when there is
   * nothing to add.
   */
  fun compose(subject: String?, text: String?): String? {
    val body = text?.trim().orEmpty()
    val title = subject?.trim().orEmpty()
    val joined =
      when {
        body.isEmpty() && title.isEmpty() -> return null
        body.isEmpty() -> title
        title.isEmpty() || body.contains(title, ignoreCase = true) -> body
        else -> "$title\n$body"
      }
    return joined.take(MAX_CHARS)
  }
}
