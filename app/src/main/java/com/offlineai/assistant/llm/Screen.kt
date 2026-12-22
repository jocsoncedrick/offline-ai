package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.sqrt

/**
 * A screen's width and height from its size: "how wide is a 55 inch TV" gives "121.8 cm wide and
 * 68.5 cm high (47.9 × 27 inches), for a usual 16:9 screen". Screens are sold by the diagonal, which
 * small models often give as the width. The question must name a TV, screen, monitor or display and
 * ask how big, wide or high it is.
 */
internal object Screen {
  private val SIZE =
    Regex("(\\d{2,3}(?:\\.\\d)?)\\s*(?:-\\s*)?(?:inch|inches|in|\"|”)\\s*(?:tv|television|screen|monitor|display|smart tv|led tv|oled tv)\\b")
  private val ASKS =
    Regex("\\b(?:how (?:big|wide|tall|high|long)|what(?:'s| is| are)? (?:the |its )?(?:width|height|size|dimensions)|width|height|dimensions|measure(?:ments)?)\\b")

  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    if (t.length > 160 || !ASKS.containsMatchIn(t)) return null
    val d = SIZE.find(t)?.groupValues?.get(1)?.toDouble() ?: return null
    if (d < 10 || d > 150) return null
    val diagonal = sqrt(16.0 * 16 + 9.0 * 9)
    val wideIn = d * 16 / diagonal
    val highIn = d * 9 / diagonal
    return "${one(wideIn * 2.54)} cm wide and ${one(highIn * 2.54)} cm high (${one(wideIn)} × ${one(highIn)} inches), " +
      "for a usual 16:9 screen; the frame adds a little"
  }

  private fun one(x: Double): String = BigDecimal(x).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}
