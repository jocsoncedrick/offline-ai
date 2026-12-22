package com.offlineai.assistant.chat

/**
 * Makes a subtitle file (.srt or .vtt) shorter for the AI to read. Most of such a file is cue
 * numbers and timings. Here they are left out and the spoken words run together as paragraphs,
 * with a time mark like "[05:00]" about every five minutes, so a whole lecture or video fits and
 * the AI can still say roughly when something was said.
 */
object SubtitleText {
  // "00:01:02,500 --> 00:01:05,000" (SRT) or "01:02.500 --> 01:05.000 align:start" (WebVTT).
  private val TIMING =
    Regex("^((?:\\d{1,2}:)?\\d{1,2}:\\d{2})[,.]\\d{1,3}\\s*-->\\s*(?:\\d{1,2}:)?\\d{1,2}:\\d{2}[,.]\\d{1,3}.*$")
  private val TAG = Regex("<[^>]{1,40}>|\\{\\\\[^}]{0,40}\\}")
  private const val MARK_EVERY_SECONDS = 300

  /** Whether [text] looks like a subtitle file: a WebVTT header, or several SRT timing lines near the top. */
  fun isSubtitles(text: String): Boolean {
    val start = text.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    if (start.startsWith("WEBVTT")) return true
    val lines = start.lineSequence().take(40).map { it.trim() }.toList()
    return lines.count { TIMING.matches(it) } >= 3
  }

  /** The spoken words without numbers or timings, with a time mark about every five minutes. */
  fun compact(text: String): String {
    val out = StringBuilder()
    var nextMark = MARK_EVERY_SECONDS
    var last = ""
    var inNote = false
    var sawTiming = false
    val lines = text.lines()
    for ((i, raw) in lines.withIndex()) {
      val line = raw.trim().trimStart('\uFEFF')
      if (line.isEmpty()) {
        inNote = false
        continue
      }
      if (line.startsWith("WEBVTT") || line.startsWith("STYLE") || line.startsWith("REGION")) {
        inNote = true
        continue
      }
      if (line.startsWith("NOTE")) {
        inNote = true
        continue
      }
      val timing = TIMING.matchEntire(line)
      if (timing != null) {
        inNote = false
        sawTiming = true
        val seconds = seconds(timing.groupValues[1])
        if (seconds >= nextMark) {
          if (out.isNotEmpty()) out.append("\n\n")
          out.append('[').append(clock(seconds - seconds % MARK_EVERY_SECONDS)).append("] ")
          while (nextMark <= seconds) nextMark += MARK_EVERY_SECONDS
        }
        continue
      }
      if (inNote || !sawTiming) continue
      // A cue number or name on its own line, just above its timing.
      if (line.all { it.isDigit() }) continue
      if (i + 1 < lines.size && TIMING.matches(lines[i + 1].trim())) continue
      val words = TAG.replace(line, "").replace(Regex("\\s+"), " ").trim()
      // Captions often repeat the line before as the next one scrolls in.
      if (words.isEmpty() || words == last) continue
      last = words
      if (out.isNotEmpty() && !out.endsWith(" ") && !out.endsWith("\n")) out.append(' ')
      out.append(words)
    }
    return out.toString().trim()
  }

  private fun seconds(clock: String): Int =
    clock.split(':').fold(0) { total, part -> total * 60 + (part.toIntOrNull() ?: 0) }

  private fun clock(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
  }
}
