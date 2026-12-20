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

  /** The name a long pasted message goes by while it is read in parts. */
  const val PASTED_NAME = "the text you pasted"

  /**
   * Whether a message too long to hold at once can be read in parts. That only works where the
   * answer can be written from notes: an ordinary message, Summarise, Explain simply or Meeting
   * notes. Fixing, translating or rewriting needs every word, so those still ask for a shorter text.
   */
  fun canReadInParts(action: QuickAction?): Boolean =
    action == null ||
      action == QuickAction.SUMMARISE ||
      action == QuickAction.EXPLAIN ||
      action == QuickAction.MEETING

  /** The start of a long pasted message on one line, to tell the notes what the person wants. */
  fun opening(text: String, max: Int = 300): String {
    val flat = text.replace(Regex("\\s+"), " ").trim()
    return if (flat.length <= max) flat else flat.take(max).trimEnd() + "…"
  }

  /** Stands in for a long pasted text in a quick action such as Summarise, once its notes are above. */
  const val IN_THE_NOTES = "(The long text I pasted. It was read in parts, and the notes on every part are above.)"

  /** What stands in for a long pasted message once its notes are in front of the model. */
  fun pastedStandIn(text: String): String =
    "I pasted a long text, too long to read at once, so it was read in parts and the notes are above. " +
      "It begins: \"" + opening(text) + "\" Do what the text asks; if it asks nothing, give a short summary of it."

  fun notesPrompt(fileName: String, part: Int, parts: Int, request: String, chunk: String): String =
    "This is part $part of $parts of " +
      (if (fileName == PASTED_NAME) "a long text the person pasted" else "the file \"$fileName\"") +
      ". The person will ask: \"$request\"\n" +
      "Write short notes (key facts, names, numbers, decisions) from this part that help answer " +
      "it. Notes only, no introduction.\n---\n$chunk\n---"

  /** The message for the model once all parts are read: the notes in place of the file. */
  fun withNotes(prompt: String, notes: List<Pair<String, List<String>>>, skipped: Boolean): String =
    buildString {
      for ((name, parts) in notes) {
        if (name == PASTED_NAME) append("The person pasted a long text")
        else append("The person attached a long file named \"").append(name).append('"')
        append(". It was read in ").append(parts.size).append(" parts; these are notes on each part:\n---\n")
        parts.forEachIndexed { i, n -> append("Part ").append(i + 1).append(": ").append(n.trim()).append('\n') }
        append("---\n")
      }
      if (skipped) append("(The file was too long to read to the end: only the first parts were read.)\n")
      append('\n').append(prompt)
    }
}
