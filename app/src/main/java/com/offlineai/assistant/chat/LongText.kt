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

  /** Short words that say nothing about which part of a file holds the answer. */
  private val COMMON = setOf(
    "the", "and", "for", "are", "was", "what", "which", "who", "whom", "when", "where", "why", "how",
    "this", "that", "these", "those", "with", "from", "into", "about", "does", "did", "can", "could",
    "would", "should", "will", "there", "their", "they", "them", "you", "your", "our", "any", "all",
    "file", "document", "doc", "text", "pdf", "please", "tell", "give", "show", "find", "say", "says",
    "said", "part", "parts", "attached", "summarise", "summarize", "summary", "explain", "simply",
    "notes", "meeting", "read", "list", "make", "write", "has", "have", "had", "its", "not", "but",
    "في", "من", "على", "إلى", "عن", "ما", "ماذا", "هل", "هذا", "هذه", "التي", "الذي", "كيف", "متى",
    "أين", "لماذا", "الملف", "النص", "لخص", "اشرح",
  )

  /** The words of a question that can show which parts of a file it is about. */
  fun keyWords(request: String): Set<String> =
    Regex("[\\p{L}\\p{N}]+").findAll(request.lowercase())
      .map { it.value }
      .filter { it !in COMMON }
      .map { w -> w.removePrefix("ال").takeIf { it.length >= 3 } ?: w }
      .filter { it.length >= 3 && it !in COMMON }
      .toSet()

  /**
   * Which parts of a file to read when it has more than [max]: the parts that share the most
   * words with the question, always with the first part, in the file's own order. A question
   * that names nothing in particular, like "summarise this", gets parts spread evenly from the
   * start to the end instead of only the first ones.
   */
  fun pick(parts: List<String>, request: String, max: Int): List<Int> {
    if (max <= 0) return emptyList()
    if (parts.size <= max) return parts.indices.toList()
    val words = keyWords(request)
    val scores = parts.map { part ->
      val lower = part.lowercase()
      words.count { lower.contains(it) } * 1000 + words.sumOf { w -> Regex(Regex.escape(w)).findAll(lower).count().coerceAtMost(20) }
    }
    if (scores.all { it == 0 }) return spread(parts.size, max)
    val best = parts.indices.filter { it != 0 }.sortedByDescending { scores[it] }.take(max - 1)
    return (listOf(0) + best).sorted()
  }

  /** [max] part numbers spread evenly over [count] parts, always with the first and the last. */
  fun spread(count: Int, max: Int): List<Int> {
    if (count <= max) return (0 until count).toList()
    if (max == 1) return listOf(0)
    return (0 until max).map { i -> (i.toLong() * (count - 1) / (max - 1)).toInt() }.distinct()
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

  /** Notes on the parts of one file that were read, by their place in the whole file. */
  class FileNotes(val name: String, val totalParts: Int, val notes: List<Pair<Int, String>>)

  /** The message for the model once all parts are read: the notes in place of the file. */
  fun withNotes(prompt: String, notes: List<Pair<String, List<String>>>, skipped: Boolean): String =
    withNotes(prompt, notes.map { (name, parts) -> FileNotes(name, parts.size, parts.withIndex().map { it.index to it.value }) }, skipped, picked = false)

  /**
   * The message for the model once the parts are read. When [picked], only some parts of a
   * very long file were read, chosen for the question, and the note says which.
   */
  fun withNotes(prompt: String, notes: List<FileNotes>, skipped: Boolean, picked: Boolean): String =
    buildString {
      for (file in notes) {
        if (file.name == PASTED_NAME) append("The person pasted a long text")
        else append("The person attached a long file named \"").append(file.name).append('"')
        if (file.notes.size == file.totalParts) {
          append(". It was read in ").append(file.totalParts).append(" parts; these are notes on each part:\n---\n")
        } else {
          append(". It has ").append(file.totalParts).append(" parts and ").append(file.notes.size)
            .append(" of them were read; these are notes on those parts:\n---\n")
        }
        file.notes.forEach { (i, n) -> append("Part ").append(i + 1).append(": ").append(n.trim()).append('\n') }
        append("---\n")
      }
      if (skipped) {
        if (picked) append("(The file was too long to read in full, so the parts most related to the question were read. Say so if the answer may be in a part that was not read.)\n")
        else append("(The file was too long to read to the end: only the first parts were read.)\n")
      }
      append('\n').append(prompt)
    }
}
