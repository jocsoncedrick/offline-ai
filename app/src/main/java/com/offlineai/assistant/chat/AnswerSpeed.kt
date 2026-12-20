package com.offlineai.assistant.chat

import java.util.Locale
import org.json.JSONObject

/**
 * How long an answer took on this phone: the whole answer, the wait for its first words, and
 * how many words it wrote. Shown in the answer's menu, so models can be compared on the phone.
 */
data class AnswerSpeed(val seconds: Double, val firstWordsSeconds: Double, val words: Int) {
  /** Words written per second once the answer had started, or 0 when it was too short to tell. */
  val wordsPerSecond: Double
    get() {
      val writing = seconds - firstWordsSeconds
      return if (writing < 0.2 || words < 2) 0.0 else words / writing
    }

  fun toJson(): JSONObject =
    JSONObject().put("seconds", seconds).put("first", firstWordsSeconds).put("words", words)

  companion object {
    fun fromJson(o: JSONObject?): AnswerSpeed? =
      o?.let { AnswerSpeed(it.optDouble("seconds", 0.0), it.optDouble("first", 0.0), it.optInt("words", 0)) }
        ?.takeIf { it.seconds > 0 }

    /** From [System.nanoTime] readings: when the model was asked, its first words, and the end. */
    fun measure(startNanos: Long, firstNanos: Long, endNanos: Long, text: String): AnswerSpeed? {
      if (endNanos <= startNanos) return null
      val first = if (firstNanos in startNanos..endNanos) firstNanos else endNanos
      return AnswerSpeed(
        (endNanos - startNanos) / 1e9,
        (first - startNanos) / 1e9,
        text.split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) },
      )
    }

    /** "4.2" with Western digits, as the rest of the app writes numbers. */
    fun number(value: Double): String = String.format(Locale.ROOT, "%.1f", value)
  }
}
