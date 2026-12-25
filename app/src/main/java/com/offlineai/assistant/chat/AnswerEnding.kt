package com.offlineai.assistant.chat

/**
 * Looks at how an answer ended. The model can only write so much, and when its room runs out it stops
 * in the middle of a line without saying so; and now and then a small model gets stuck and writes the
 * same thing again and again until its room is used up. Both are noticed here, so the app can say what
 * happened and offer to carry on.
 */
object AnswerEnding {
  /** The answer ended by itself, as it should. */
  const val WHOLE = ""

  /** The answer used up its room and stops part-way. */
  const val NO_ROOM = "no_room"

  /** The answer had started repeating itself, so the app stopped it. */
  const val REPEATED = "repeated"

  /** The share of the room that must be used before an unfinished last line means it ran out. */
  private const val NEARLY_ALL = 0.55

  /** Close enough to the limit that the end can only be the limit, whatever the last line looks like. */
  private const val ALL = 0.97

  /**
   * True when [answer] stopped because its room ran out.
   *
   * @param pieces how many pieces the engine sent for the answer and its reasoning, about one a token.
   * @param thought the reasoning, which uses the same room.
   * @param room the most tokens the model could write.
   */
  fun ranOut(answer: String, thought: String, pieces: Int, room: Int): Boolean {
    if (answer.isBlank() || room <= 0) return false
    val used = maxOf(pieces, tokens(answer) + tokens(thought))
    if (used >= room * ALL) return true
    return used >= room * NEARLY_ALL && !looksFinished(answer)
  }

  /** About how many tokens [text] took to write. Unlike the estimate for questions, not on the high side. */
  fun tokens(text: String): Int {
    var plain = 0
    var other = 0
    for (c in text) if (c.code < 128) plain++ else other++
    return plain / 4 + other / 2
  }

  /** True when the last line reads like an ending: a full stop, a closed bracket, a table row, a sign-off. */
  fun looksFinished(answer: String): Boolean {
    val text = answer.trimEnd()
    if (text.isEmpty()) return true
    // An open code block is never finished.
    if (text.lines().count { it.trimStart().startsWith("```") } % 2 == 1) return false
    val last = text.last()
    if (last in ENDINGS) return true
    if (last.isLetterOrDigit() || last in STILL_GOING) return false
    // Emoji and other signs people end a message with.
    return true
  }

  private const val ENDINGS = ".!?؟…。！？)]}»”\"'`|*_"
  private const val STILL_GOING = ",،;؛:：-–—(/\\+=&#"
}

/**
 * Watches an answer as it is written and says when it is stuck repeating itself. It only counts an
 * exact repeat straight after itself, so a chorus, a table or a list with the same words here and
 * there is left alone. The number in front of a list item is ignored, because a stuck list still
 * counts up.
 */
object RepeatGuard {
  /** How many times in a row the same thing must be written. */
  private const val TIMES = 5

  /** How much text the repeats must fill, so "ha ha ha ha ha" or a few short lines don't count. */
  private const val LEAST = 220

  /** For repeats with next to no letters in them, such as empty table rows or lines of dashes. */
  private const val LEAST_WITHOUT_LETTERS = 900

  /** The longest piece whose repeats are noticed, in characters. */
  private const val LONGEST = 600

  private val LIST_NUMBER = Regex("(?m)^[ \\t]*\\d{1,4}[.)][ \\t]+")

  /** "Write it 20 times" asks for a repeat, so it is never stopped. */
  private val ASKED_FOR =
    Regex("(?i)\\b(?:\\d+|ten|twenty|fifty|hundred|many) times\\b|\\brepeat|\\bagain and again\\b|\\bover and over\\b|\\d+\\s*(?:مرة|مرات)|كرر|تكرار")

  fun askedFor(question: String): Boolean = ASKED_FOR.containsMatchIn(question)

  /** True when the end of [text] is the same piece, over and over. */
  fun stuck(text: String): Boolean = spare(text) != null

  /** [text] with the repeats at its end taken off, keeping the piece once; unchanged when it isn't stuck. */
  fun trimmed(text: String): String {
    val spare = spare(text) ?: return text
    val plain = LIST_NUMBER.replace(text, "")
    var keep = plain.length - spare
    while (keep < plain.length && plain[keep] in ".!?؟|") keep++
    // Walk through the text with its list numbers in place, until that much of it has been kept.
    val out = StringBuilder()
    var start = 0
    for (number in LIST_NUMBER.findAll(text)) {
      val piece = text.substring(start, number.range.first)
      if (piece.length >= keep) return out.append(piece, 0, keep).toString().trimEnd()
      out.append(piece).append(number.value)
      keep -= piece.length
      start = number.range.last + 1
    }
    return out.append(text, start, minOf(text.length, start + keep)).toString().trimEnd()
  }

  /** How much of the end of [text], leaving out list numbers, is spare copies of the same piece. */
  private fun spare(text: String): Int? {
    if (text.length < LEAST) return null
    val s = LIST_NUMBER.replace(text, "")
    val n = s.length
    for (size in 1..minOf(LONGEST, n / TIMES)) {
      if (s[n - 1] != s[n - 1 - size]) continue
      var same = 0
      while (same < n - size && s[n - 1 - same] == s[n - 1 - same - size]) same++
      val filled = same + size
      if (filled < size * TIMES || filled < LEAST) continue
      val piece = s.substring(n - size)
      if (piece.count { it.isLetter() } < 2 && filled < LEAST_WITHOUT_LETTERS) continue
      return same
    }
    return null
  }
}

/** The sums listed above an answer. */
object Calculations {
  private val NUMBER = Regex("-?\\d[\\d,]*(?:\\.\\d+)?")

  /**
   * Adds [line] ("2 + 2 = 4") unless the same result is there already: the app works out the sum in a
   * question itself, and the model often works out the same one again.
   */
  fun add(list: MutableList<String>, line: String) {
    synchronized(list) { if (list.none { it == line || same(result(it), result(line)) }) list.add(line) }
  }

  /** What a line came to: the words after the last "=", without what is explained in brackets. */
  private fun result(line: String): String = line.substringAfterLast("=").substringBefore("(").trim().lowercase()

  /** "8.0467 km" and "8.0467" are the same result; "5 days" and "5 weeks", or "5:40 pm" and "5:15 pm", are not. */
  private fun same(a: String, b: String): Boolean {
    if (a.isEmpty() || b.isEmpty()) return false
    if (a == b) return true
    val x = NUMBER.findAll(a).toList()
    val y = NUMBER.findAll(b).toList()
    if (x.size != 1 || y.size != 1) return false
    val one = x[0].value.replace(",", "").toBigDecimalOrNull() ?: return false
    val two = y[0].value.replace(",", "").toBigDecimalOrNull() ?: return false
    if (one.compareTo(two) != 0) return false
    val wordsA = a.replace(x[0].value, "").trim()
    val wordsB = b.replace(y[0].value, "").trim()
    return wordsA.isEmpty() || wordsB.isEmpty() || wordsA == wordsB
  }
}
