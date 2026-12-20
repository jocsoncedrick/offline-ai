package com.offlineai.assistant.chat

import com.offlineai.assistant.web.WebParse

/**
 * Turns a saved web page (.html) into plain text for the AI: the page's words, with paragraphs,
 * headings, list items and table rows kept on their own lines, and its code (scripts, styles)
 * left out. Without this the page's code takes up most of the room the AI has.
 */
object PageText {
  private val HIDDEN =
    Regex(
      "<(script|style|noscript|svg|template|iframe|head)\\b.*?</\\1\\s*>|<!--.*?-->",
      setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
  private val TITLE =
    Regex("<title\\b[^>]*>(.*?)</title\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
  private val LIST_ITEM = Regex("<li\\b[^>]*>", RegexOption.IGNORE_CASE)
  private val CELL = Regex("</(td|th)\\s*>\\s*(?=<(td|th)\\b)", RegexOption.IGNORE_CASE)
  private val BLOCK =
    Regex(
      "</?(p|div|br|hr|h[1-6]|ul|ol|li|tr|table|thead|tbody|section|article|header|footer|nav|" +
        "aside|main|blockquote|pre|dl|dt|dd|figure|figcaption|form|label)\\b[^>]*>",
      RegexOption.IGNORE_CASE,
    )

  /**
   * A small page is kept as it is, since someone may want help with its code. A bigger one is
   * almost always a saved page, mostly scripts and styles, so only its words are kept.
   */
  const val KEEP_CODE_UNDER = 15_000

  /** Whether an attached file should be cut down to its words. */
  fun isSavedPage(fileName: String, text: String): Boolean {
    if (text.length < KEEP_CODE_UNDER) return false
    val lower = fileName.lowercase()
    return lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".xhtml") ||
      looksLikeHtml(text)
  }

  /** Whether a file's start looks like a web page rather than ordinary text. */
  private fun looksLikeHtml(start: String): Boolean {
    val head = start.trimStart('\uFEFF', ' ', '\n', '\r', '\t').take(200).lowercase()
    return head.startsWith("<!doctype html") || head.startsWith("<html") ||
      (head.startsWith("<") && "<body" in start.take(4000).lowercase())
  }

  /** The page's words. [withTitle] puts the page's title first; an e-book chapter leaves it out. */
  fun extract(html: String, maxChars: Int, withTitle: Boolean = true): String {
    val title =
      if (!withTitle) ""
      else TITLE.find(html)?.groupValues?.get(1)?.let { WebParse.plainText(it) }.orEmpty()
    val body =
      html
        .replace(HIDDEN, " ")
        .replace(LIST_ITEM, "\n- ")
        .replace(CELL, " | ")
        .replace(BLOCK, "\n")
    val lines = mutableListOf<String>()
    if (title.isNotEmpty()) lines += title
    for (raw in body.split('\n')) {
      val line = WebParse.plainText(raw)
      if (line.isEmpty() || line == "-") continue
      // The title is often repeated as the page's first heading.
      if (lines.size == 1 && line == title) continue
      lines += line
    }
    return lines.joinToString("\n").take(maxChars)
  }
}
