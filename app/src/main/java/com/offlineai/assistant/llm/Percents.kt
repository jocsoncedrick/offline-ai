package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Percentage questions for the calculator: "45 as a percent of 180" (25%), "what percent of 180
 * is 45", and "percent change from 80 to 100" (up 25%). Sums such as "200 + 5%" are left to the
 * main calculator.
 */
internal object Percents {
  private const val NUM = "(-?[0-9][0-9,]*(?:\\.[0-9]+)?)"
  private const val PCT = "(?:percent(?:age)?|%|pct)"

  private val SHARE = listOf(
    Regex("(?i)^\\s*$NUM\\s+(?:is\\s+)?(?:as\\s+a\\s+|in\\s+)?$PCT\\s+of\\s+$NUM\\s*\\??\\s*$") to false,
    Regex("(?i)^\\s*(?:what|which)\\s+$PCT\\s+(?:of\\s+)?$NUM\\s+is\\s+$NUM\\s*\\??\\s*$") to true,
    Regex("(?i)^\\s*$NUM\\s+is\\s+what\\s+$PCT\\s+of\\s+$NUM\\s*\\??\\s*$") to false,
  )
  private val CHANGE = Regex(
    "(?i)^\\s*(?:$PCT\\s+)?(?:change|increase|decrease|difference|growth)\\s+(?:in\\s+$PCT\\s+)?from\\s+$NUM\\s+to\\s+$NUM\\s*\\??\\s*$"
  )
  private const val CUR = "(aed|dhs?|dirhams?|usd|\\$|eur|€|gbp|£|sar|riyals?)"

  /** "20% off 350 AED", "20% discount on 350" or "350 AED with 20% off". */
  private val DISCOUNT = listOf(
    Regex("(?i)^\\s*$NUM\\s*$PCT\\s+(?:off|discount)\\s*(?:on|off|from|of)?\\s*(?:$CUR\\s*)?$NUM\\s*$CUR?\\s*\\??\\s*$") to false,
    Regex("(?i)^\\s*(?:$CUR\\s*)?$NUM\\s*$CUR?\\s+(?:with|less|minus|after|at)\\s+(?:a\\s+)?$NUM\\s*$PCT\\s*(?:off|discount)\\s*\\??\\s*$") to true,
  )
  private val HUNDRED = BigDecimal(100)

  fun evaluate(text: String): String? {
    val lower = text.lowercase()
    if ("percent" !in lower && "%" !in lower && "pct" !in lower && "change" !in lower &&
      "increase" !in lower && "decrease" !in lower && "growth" !in lower && "difference" !in lower
    ) return null
    for ((regex, swapped) in SHARE) {
      val m = regex.find(text) ?: continue
      val a = number(m.groupValues[1]) ?: return null
      val b = number(m.groupValues[2]) ?: return null
      val (part, whole) = if (swapped) b to a else a to b
      if (whole.signum() == 0) throw Calculator.CalcException("A percentage of 0 can't be worked out")
      return "${show(part.multiply(HUNDRED).divide(whole, 10, RoundingMode.HALF_UP))}% " +
        "(${show(part)} of ${show(whole)})"
    }
    for ((regex, priceFirst) in DISCOUNT) {
      val m = regex.find(text) ?: continue
      val g = m.groupValues
      val (pctText, priceText, cur) =
        if (priceFirst) Triple(g[4], g[2], g[1].ifEmpty { g[3] }) else Triple(g[1], g[3], g[2].ifEmpty { g[4] })
      val pct = number(pctText) ?: return null
      val price = number(priceText) ?: return null
      if (pct.signum() < 0 || pct > HUNDRED) throw Calculator.CalcException("A discount must be between 0% and 100%")
      val off = price.multiply(pct).divide(HUNDRED, 10, RoundingMode.HALF_UP)
      val unit = if (cur.isEmpty()) "" else " " + cur.uppercase()
      return "${money(price - off)}$unit (${show(pct)}% off ${money(price)}$unit saves ${money(off)}$unit)"
    }
    CHANGE.find(text)?.let { m ->
      val from = number(m.groupValues[1]) ?: return null
      val to = number(m.groupValues[2]) ?: return null
      if (from.signum() == 0) throw Calculator.CalcException("A change from 0 has no percentage")
      val diff = to - from
      val pct = diff.multiply(HUNDRED).divide(from.abs(), 10, RoundingMode.HALF_UP)
      return when (diff.signum()) {
        0 -> "no change (both are ${show(from)})"
        1 -> "up ${show(pct)}% (from ${show(from)} to ${show(to)}, ${show(diff)} more)"
        else -> "down ${show(pct.negate())}% (from ${show(from)} to ${show(to)}, ${show(diff.negate())} less)"
      }
    }
    return null
  }

  private fun money(v: BigDecimal): String = v.setScale(2, RoundingMode.HALF_UP).toPlainString()

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  /** Up to two decimal places, without trailing zeros. */
  private fun show(v: BigDecimal): String =
    v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().let {
      if (it.scale() < 0) it.setScale(0) else it
    }.toPlainString()
}
