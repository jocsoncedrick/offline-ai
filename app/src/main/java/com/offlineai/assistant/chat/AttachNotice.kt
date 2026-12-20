package com.offlineai.assistant.chat

/** What to tell the person after they pick several files at once. */
object AttachNotice {
  /**
   * [problems] are the messages for files that could not be read, [skipped] the number of
   * picked files left out because only [max] fit. Null when everything was attached.
   */
  fun forBatch(problems: List<String>, skipped: Int, max: Int): String? {
    val parts = mutableListOf<String>()
    when (problems.size) {
      0 -> {}
      1 -> parts.add(problems[0])
      else -> parts.add("${problems.size} of the files could not be read. ${problems[0]}")
    }
    if (skipped == 1) parts.add("One file was left out: you can attach up to $max files at a time.")
    if (skipped > 1) parts.add("$skipped files were left out: you can attach up to $max files at a time.")
    return parts.joinToString(" ").ifEmpty { null }
  }
}
