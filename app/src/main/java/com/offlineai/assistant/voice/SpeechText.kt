package com.offlineai.assistant.voice

/** Small text helpers for voice features, kept apart from Android so they can be tested. */
object SpeechText {
  /** The longest piece handed to the phone's voice at once (its own limit is about 4,000). */
  const val MAX_CHUNK = 3000

  /** The longest time one voice recording may last. */
  const val MAX_LISTEN_MS = 30_000L

  /**
   * Splits [text] into pieces of at most [max] characters, cutting at the end of a
   * sentence or line where possible, so a long answer can be read aloud in order.
   */
  fun chunk(text: String, max: Int = MAX_CHUNK): List<String> {
    val clean = text.trim()
    if (clean.isEmpty()) return emptyList()
    val out = mutableListOf<String>()
    var rest = clean
    while (rest.length > max) {
      val window = rest.substring(0, max)
      var cut = maxOf(window.lastIndexOf('\n'), window.lastIndexOf(". "), window.lastIndexOf("! "), window.lastIndexOf("? "))
      if (cut < max / 2) cut = window.lastIndexOf(' ')
      if (cut < max / 2) cut = max - 1
      out.add(rest.substring(0, cut + 1).trim())
      rest = rest.substring(cut + 1).trim()
    }
    if (rest.isNotEmpty()) out.add(rest)
    return out.filter { it.isNotEmpty() }
  }

  private val STOP_PHRASES =
    setOf(
      "stop", "stop listening", "stop it", "that's all", "that is all", "that's it", "that is it",
      "goodbye", "bye", "bye bye", "thanks that's all", "thank you that's all", "no more questions",
      "i'm done", "i am done", "we're done", "end", "end conversation", "pause",
      "توقف", "خلاص", "مع السلامة", "شكرا خلاص", "يكفي",
    )

  /**
   * Whether something said in hands-free mode means "stop the conversation" rather than a
   * question, such as "stop", "that's all" or "خلاص". Only the whole message counts, so
   * "how do I stop a leak" is still a question.
   */
  fun isStopPhrase(text: String): Boolean {
    val t =
      text.lowercase().replace('’', '\'').replace(Regex("[^\\p{L}\\p{N}' ]"), " ")
        .replace(Regex("\\s+"), " ").trim()
    return t in STOP_PHRASES || t.removePrefix("ok ").removePrefix("okay ") in STOP_PHRASES
  }

  /** Adds dictated text to what is already in the message box. */
  fun append(existing: String, dictated: String): String {
    val d = dictated.trim()
    if (d.isEmpty()) return existing
    if (existing.isBlank()) return d
    val sep = if (existing.last().isWhitespace()) "" else " "
    return existing + sep + d
  }
}
