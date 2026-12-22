package com.offlineai.assistant.chat

/** Splits a one-line, comma-separated jumble of jobs into separate items for the to-do prompt. */
object TodoText {
  private val SEPARATOR = Regex("\\s*[,;،؛]\\s*")

  /**
   * The items in [text] when it is one line with at least three parts separated by commas or
   * semicolons (Arabic ones too), or null when the text should be passed on as it is. A comma
   * inside a number, like 1,500, does not split.
   */
  fun items(text: String): List<String>? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.contains('\n')) return null
    val guarded = trimmed.replace(Regex("(?<=\\d),(?=\\d{3})"), "\u0000")
    val parts =
      guarded.split(SEPARATOR).map { it.replace('\u0000', ',').trim().trimEnd('.') }.filter { it.isNotEmpty() }
    return if (parts.size >= 3) parts else null
  }
}
