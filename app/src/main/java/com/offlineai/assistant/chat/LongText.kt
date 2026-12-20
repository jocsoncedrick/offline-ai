package com.offlineai.assistant.chat

/**
 * Reading a file that is too long for the AI to hold at once: it is read one part at a
 * time, the AI keeps short notes on each part, and the answer is written from the notes.
 */
object LongText {
  /** The most parts one file is split into; the rest of a very long file is not read. */
  const val MAX_CHUNKS = 10

  /** Splits text into parts of about [size] characters, at paragraph or line ends where possible. */
  fun chunks(text: String, size: Int): List<String> {
    val out = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
      var end = minOf(start + size, text.length)
      if (end < text.length) {
        val window = text.substring(start, end)
        val cut = maxOf(window.lastIndexOf("\n\n"), window.lastIndexOf('\n'), window.lastIndexOf(". "))
        if (cut > size / 2) end = start + cut + 1
      }
      out += text.substring(start, end).trim()
      start = end
    }
    return out.filter { it.isNotEmpty() }
  }

  fun notesPrompt(fileName: String, part: Int, parts: Int, request: String, chunk: String): String =
    "This is part $part of $parts of the file \"$fileName\". The person will ask: \"$request\"\n" +
      "Write short notes (key facts, names, numbers, decisions) from this part that help answer " +
      "it. Notes only, no introduction.\n---\n$chunk\n---"

  /** The message for the model once all parts are read: the notes in place of the file. */
  fun withNotes(prompt: String, notes: List<Pair<String, List<String>>>, skipped: Boolean): String =
    buildString {
      for ((name, parts) in notes) {
        append("The person attached a long file named \"").append(name)
        append("\". It was read in ").append(parts.size).append(" parts; these are notes on each part:\n---\n")
        parts.forEachIndexed { i, n -> append("Part ").append(i + 1).append(": ").append(n.trim()).append('\n') }
        append("---\n")
      }
      if (skipped) append("(The file was too long to read to the end: only the first parts were read.)\n")
      append('\n').append(prompt)
    }
}
