package com.offlineai.assistant.chat

/** A photo or file that another app shared with Off-Grid AI. */
data class SharedFile(val uri: android.net.Uri, val isImage: Boolean) {
  companion object {
    /**
     * The photos and files in a share from another app, one or several. A photo is told apart
     * by its own type where the app gives one, or else by the type of the whole share.
     */
    fun fromIntent(intent: android.content.Intent, resolverType: (android.net.Uri) -> String? = { null }): List<SharedFile> {
      val uris =
        when (intent.action) {
          android.content.Intent.ACTION_SEND ->
            @Suppress("DEPRECATION")
            listOfNotNull(intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))
          android.content.Intent.ACTION_SEND_MULTIPLE ->
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM).orEmpty().filterNotNull()
          else -> emptyList()
        }
      return uris.distinct().map { uri ->
        val type = resolverType(uri) ?: intent.type
        SharedFile(uri, type?.startsWith("image/") == true)
      }
    }
  }
}

/** Text that another app shared with Off-Grid AI, tidied for the message box. */
object SharedText {
  /** The most text put into the message box at once. Longer text is cut. */
  const val MAX_CHARS = 8000

  /**
   * Joins a shared [subject] (often a page title) and [text] (often the page's address or a
   * quote). The subject is left out when the text already holds it. Returns null when there is
   * nothing to add. When the text is only a web address, as when sharing a page from a browser,
   * [askAboutPage] (such as "Summarise this page:") goes first, so one tap of send reads the page.
   */
  fun compose(subject: String?, text: String?, askAboutPage: String? = null): String? {
    val body = text?.trim().orEmpty()
    val title = subject?.trim().orEmpty()
    val joined =
      when {
        body.isEmpty() && title.isEmpty() -> return null
        body.isEmpty() -> title
        title.isEmpty() || body.contains(title, ignoreCase = true) -> body
        else -> "$title\n$body"
      }
    val onlyLink = PAGE.matches(body)
    val asked = if (askAboutPage != null && onlyLink) "$askAboutPage\n$joined" else joined
    return asked.take(MAX_CHARS)
  }

  private val PAGE = Regex("https?://\\S+")
}

/** File name endings for the kinds of file the app reads, by their MIME type. */
object FileKinds {
  private val EXTENSIONS =
    mapOf(
      "application/pdf" to ".pdf",
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to ".docx",
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to ".xlsx",
      "application/vnd.openxmlformats-officedocument.presentationml.presentation" to ".pptx",
      "application/msword" to ".doc",
      "application/vnd.ms-excel" to ".xls",
      "application/vnd.ms-powerpoint" to ".ppt",
      "application/epub+zip" to ".epub",
      "application/vnd.oasis.opendocument.text" to ".odt",
      "application/vnd.oasis.opendocument.spreadsheet" to ".ods",
      "application/vnd.oasis.opendocument.presentation" to ".odp",
      "text/html" to ".html",
      "application/rtf" to ".rtf",
      "text/rtf" to ".rtf",
      "application/zip" to ".zip",
      "application/x-7z-compressed" to ".7z",
      "application/x-tar" to ".tar",
      "application/gzip" to ".gz",
      "application/x-gzip" to ".gz",
      "message/rfc822" to ".eml",
      "application/vnd.ms-outlook" to ".msg",
      "audio/mpeg" to ".mp3",
      "audio/mp3" to ".mp3",
      "audio/mp4" to ".m4a",
      "audio/x-m4a" to ".m4a",
      "audio/aac" to ".aac",
      "audio/wav" to ".wav",
      "audio/x-wav" to ".wav",
      "audio/ogg" to ".ogg",
      "audio/opus" to ".opus",
      "audio/amr" to ".amr",
      "audio/3gpp" to ".3gp",
      "audio/flac" to ".flac",
    )

  /**
   * [name] with the ending its [mimeType] calls for, when it has none. Some apps share a file
   * as "Download" or "document" with no ending, and the ending decides how it is read.
   */
  fun withExtension(name: String, mimeType: String?): String {
    val ext = mimeType?.lowercase()?.substringBefore(';')?.trim()?.let { EXTENSIONS[it] } ?: return name
    return if (name.lowercase().endsWith(ext)) name else name + ext
  }
}
