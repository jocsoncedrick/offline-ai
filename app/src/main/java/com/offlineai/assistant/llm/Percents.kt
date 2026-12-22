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
  /** "30 is 20% of what?", "20% of what is 30?", "if 15% is 45, what is the total?" */
  private val WHOLE = listOf(
    Regex("(?i)^\\s*$NUM\\s+is\\s+$NUM\\s*$PCT\\s+of\\s+what(?:\\s+(?:number|amount|total|price))?\\s*\\??\\s*$") to true,
    Regex("(?i)^\\s*$NUM\\s*$PCT\\s+of\\s+what(?:\\s+(?:number|amount|total|price))?\\s+is\\s+$NUM\\s*\\??\\s*$") to false,
    Regex("(?i)^\\s*if\\s+$NUM\\s*$PCT\\s+(?:is|=)\\s+$NUM\\s*,?\\s+(?:what\\s+is|what's|how\\s+much\\s+is)\\s+(?:the\\s+)?(?:total|whole|full\\s+amount|100\\s*%)\\s*\\??\\s*$") to false,
  )
  /** "3/4 as a percent", "what is 3/8 in percent" */
  private val FRACTION = Regex("(?i)^\\s*([0-9]+(?:\\.[0-9]+)?)\\s*/\\s*([0-9]+(?:\\.[0-9]+)?)\\s+(?:as\\s+a\\s+|in\\s+|to\\s+)?$PCT\\s*\\??\\s*$")
  private val CHANGE = Regex(
    "(?i)^\\s*(?:$PCT\\s+)?(?:change|increase|decrease|difference|growth)\\s+(?:in\\s+$PCT\\s+)?from\\s+$NUM\\s+to\\s+$NUM\\s*\\??\\s*$"
  )
  /** "By what percent did the price go from 250 to 200?" */
  private val CHANGE_ASKED = Regex(
    "(?i)^\\s*(?:by\\s+)?(?:how\\s+much|what)\\s+$PCT\\s+(?:did|does|will|has|is)\\s+(?:the\\s+|my\\s+|it\\s+)?(?:\\p{L}+\\s+)?(?:go|gone|change|changed|rise|risen|fall|fallen|drop|dropped|increase|increased|decrease|decreased|grow|grown)\\s+(?:up\\s+|down\\s+)?from\\s+$NUM\\s+to\\s+$NUM\\s*\\??\\s*$"
  )
  /** "My rent went from 60000 to 66000, how much percent is that?" */
  private val CHANGE_WENT = Regex(
    "(?i)^\\s*(?:(?:my|the|our|his|her|their)\\s+)?(?:\\p{L}+\\s+){0,2}(?:went|has\\s+gone|have\\s+gone|go|goes|rose|has\\s+risen|fell|has\\s+fallen|dropped|increased|decreased|changed|moved|grew)\\s+(?:up\\s+|down\\s+)?from\\s+(?:aed\\s*|\\$\\s*)?$NUM\\s*(?:aed|dhs?|dirhams?)?\\s+to\\s+(?:aed\\s*|\\$\\s*)?$NUM\\s*(?:aed|dhs?|dirhams?)?\\s*[,.]?\\s*(?:so\\s+)?(?:by\\s+)?(?:how\\s+much|how\\s+many|what)\\s+(?:is\\s+(?:that|it)\\s+in\\s+)?$PCT(?:\\s+(?:is\\s+that|is\\s+it|was\\s+that|was\\s+it|increase|decrease|change|rise|drop|did\\s+it\\s+(?:go\\s+up|go\\s+down|change|rise|drop)))?\\s*\\??\\s*$"
  )
  private const val CUR = "(aed|dhs?|dirhams?|usd|\\$|eur|€|gbp|£|sar|riyals?)"

  /** "12000 with a 10% raise", "10% raise on 12000", "increase 12000 by 10%", "reduce 80 by 15%". */
  private val RAISE = listOf(
    Regex("(?i)^\\s*(?:$CUR\\s*)?$NUM\\s*$CUR?\\s+(?:with|after|plus)\\s+(?:an?\\s+)?$NUM\\s*$PCT\\s+(raise|increase|increment|hike|rise|decrease|cut|reduction)\\s*\\??\\s*$") to 0,
    Regex("(?i)^\\s*(?:(?:my\\s+)?\\p{L}+\\s+)?(?:after\\s+)?(?:an?\\s+)?$NUM\\s*$PCT\\s+(raise|increase|increment|hike|rise|decrease|cut|reduction)\\s+(?:on|to|of)\\s+(?:$CUR\\s*)?$NUM\\s*$CUR?\\s*\\??\\s*$") to 1,
    Regex("(?i)^\\s*(increase|raise|decrease|reduce|cut)\\s+(?:$CUR\\s*)?$NUM\\s*$CUR?\\s+by\\s+$NUM\\s*$PCT\\s*\\??\\s*$") to 2,
  )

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
    for ((regex, form) in RAISE) {
      val m = regex.find(text) ?: continue
      val g = m.groupValues
      // Groups by form: 0 = cur, amount, cur, pct, word; 1 = pct, word, cur, amount, cur; 2 = word, cur, amount, cur, pct.
      val (amountText, pctText, word, cur) = when (form) {
        0 -> listOf(g[2], g[4], g[5], g[1].ifEmpty { g[3] })
        1 -> listOf(g[4], g[1], g[2], g[3].ifEmpty { g[5] })
        else -> listOf(g[3], g[5], g[1], g[2].ifEmpty { g[4] })
      }
      val amount = number(amountText) ?: return null
      val pct = number(pctText) ?: return null
      val down = word.lowercase() in setOf("decrease", "cut", "reduction", "reduce")
      val change = amount.multiply(pct).divide(HUNDRED, 10, RoundingMode.HALF_UP)
      val result = if (down) amount - change else amount + change
      val unit = if (cur.isEmpty()) "" else " " + cur.uppercase()
      return "${show(result)}$unit (${show(amount)}$unit ${if (down) "-" else "+"} ${show(pct)}% = ${show(change)}$unit ${if (down) "less" else "more"})"
    }
    for ((regex, partFirst) in WHOLE) {
      val m = regex.find(text) ?: continue
      val (partText, pctText) = if (partFirst) m.groupValues[1] to m.groupValues[2] else m.groupValues[2] to m.groupValues[1]
      val part = number(partText) ?: return null
      val pct = number(pctText) ?: return null
      if (pct.signum() == 0) throw Calculator.CalcException("0% of a number is always 0")
      val whole = part.multiply(HUNDRED).divide(pct, 10, RoundingMode.HALF_UP)
      return "${show(whole)} (${show(pct)}% of ${show(whole)} is ${show(part)})"
    }
    FRACTION.find(text)?.let { m ->
      val top = number(m.groupValues[1]) ?: return null
      val bottom = number(m.groupValues[2]) ?: return null
      if (bottom.signum() == 0) throw Calculator.CalcException("Can't divide by 0")
      return "${show(top.multiply(HUNDRED).divide(bottom, 10, RoundingMode.HALF_UP))}%"
    }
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
    (CHANGE.find(text) ?: CHANGE_ASKED.find(text) ?: CHANGE_WENT.find(text))?.let { m ->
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
