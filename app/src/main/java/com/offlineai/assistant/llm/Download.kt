package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * How long a download takes: "how long to download 4 GB at 50 Mbps" gives "10 minutes 40 seconds
 * (4 GB at 50 Mbps, at full speed)". Small models often forget that a byte is 8 bits. Sizes in KB,
 * MB, GB or TB (1 GB = 1000 MB, as shops and apps count them); speeds in Kbps, Mbps or Gbps, or
 * MB/s (megabytes) when the question says so; "Mb/s" with a small b is megabits.
 */
internal object Download {
  private const val NUM = "(\\d+(?:\\.\\d+)?)"
  private val SIZE = Regex("(?i)$NUM\\s*(kb|mb|gb|tb)\\b(?!\\s*/\\s*s|ps)")
  private val SPEED = Regex("(?i)$NUM\\s*(kbps|mbps|gbps|kb/s|mb/s|gb/s|megabits?(?: per second| a second)?|gigabits?(?: per second| a second)?)")
  private val ASKS = Regex("\\b(?:how long|how much time|how many (?:minutes|hours|seconds)|time to)\\b.{0,40}\\b(?:download|upload|transfer|copy|send)|\\b(?:download|upload|transfer)\\b.{0,40}\\b(?:how long|how much time)\\b")
  private val MC = MathContext(20, RoundingMode.HALF_EVEN)

  fun evaluate(text: String): String? {
    val raw = text.trim().replace(Regex("\\s+"), " ")
    val t = raw.lowercase()
    if (t.length > 160 || !ASKS.containsMatchIn(t)) return null
    val size = SIZE.find(raw) ?: return null
    val speed = SPEED.find(raw) ?: return null
    val megabits =
      BigDecimal(size.groupValues[1]).multiply(
        when (size.groupValues[2].lowercase()) {
          "kb" -> BigDecimal("0.008")
          "mb" -> BigDecimal(8)
          "gb" -> BigDecimal(8000)
          else -> BigDecimal(8000000)
        },
      )
    // "MB/s" is megabytes a second; "Mb/s" (small b) is megabits, like Mbps.
    val written = speed.groupValues[2]
    val unit = written.lowercase().let { if (it.endsWith("b/s") && written[written.length - 3] == 'b') it.replace("b/s", "bps") else it }
    val mbps =
      BigDecimal(speed.groupValues[1]).multiply(
        when {
          unit == "kbps" -> BigDecimal("0.001")
          unit == "kb/s" -> BigDecimal("0.008")
          unit == "mb/s" -> BigDecimal(8)
          unit == "gb/s" -> BigDecimal(8000)
          unit == "gbps" || unit.startsWith("giga") -> BigDecimal(1000)
          else -> BigDecimal.ONE
        },
      )
    if (mbps.signum() <= 0) throw Calculator.CalcException("The speed must be more than 0")
    val seconds = megabits.divide(mbps, MC).setScale(0, RoundingMode.HALF_UP).toLong()
    return "${length(seconds)} (${size.value.trim()} at ${speed.value.trim()}, at full speed)"
  }

  private fun length(total: Long): String {
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val parts = mutableListOf<String>()
    if (h > 0) parts += "$h hour" + if (h == 1L) "" else "s"
    if (m > 0) parts += "$m minute" + if (m == 1L) "" else "s"
    if (s > 0 && h == 0L || parts.isEmpty()) parts += "$s second" + if (s == 1L) "" else "s"
    return parts.joinToString(" ")
  }
}
