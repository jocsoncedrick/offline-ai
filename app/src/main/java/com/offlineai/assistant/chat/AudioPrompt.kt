package com.offlineai.assistant.chat

/** What the model is told when a recording is too long to hear at once. */
object AudioPrompt {
  const val SYSTEM = "You write out recordings word for word."

  /** The most words written out for one part of about thirty seconds. */
  const val PART_TOKENS = 400

  /** Asks for one part of a long recording to be written out. */
  fun part(index: Int, count: Int): String =
    "This is part $index of $count of a recording. Write out exactly what is said in it, in the " +
      "language it is spoken in. Write only the words that are said, with no comments of your own. " +
      "If nobody speaks, write: (no speech)"

  /**
   * The message with what is said in each long recording in front of it. [written] holds each
   * recording's name and its parts, each with the time it starts at, in seconds.
   */
  fun withTranscripts(prompt: String, written: List<Pair<String, List<Pair<Int, String>>>>): String {
    if (written.isEmpty()) return prompt
    val sb = StringBuilder()
    for ((name, parts) in written) {
      sb.append("The recording \"").append(name)
        .append("\" was too long to hear at once, so here is what is said in it, part by part:\n\n")
      for ((start, text) in parts) {
        sb.append('[').append(AudioClip.clock(start)).append("] ")
          .append(text.trim().ifEmpty { "(no speech)" }).append("\n\n")
      }
    }
    sb.append(prompt)
    return sb.toString()
  }

  /**
   * The written-out parts as the person sees them under the answer: [heading], then each part
   * with the time it starts at. With more than one recording, each starts with its name.
   */
  fun writtenOut(heading: String, written: List<Pair<String, List<Pair<Int, String>>>>): String {
    val sb = StringBuilder("**").append(heading).append("**")
    for ((name, parts) in written) {
      if (written.size > 1) sb.append("\n\n").append(name)
      for ((start, text) in parts) {
        val said = text.trim()
        if (said.isEmpty() || said == "(no speech)") continue
        sb.append("\n\n**").append(AudioClip.clock(start)).append("** ").append(said)
      }
    }
    return sb.toString()
  }
}
