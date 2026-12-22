package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Compares prices by unit for the calculator, as when shopping: "compare 1.5 kg for 12.50 and 2 kg
 * for 15.75" gives the price per kg of each and which is cheaper. Grams count as kilograms and
 * millilitres as litres, so "500 g for 4.95" and "1 kg for 9" can be compared. Packs of pieces work
 * too ("12 rolls for 18.95 and 32 rolls for 45").
 */
internal object Prices {
  private const val NUM = "([0-9][0-9,]*(?:\\.[0-9]+)?)"
  private const val UNIT =
    "(kg|kgs|kilos?|kilograms?|g|gm|gms|grams?|l|ltr|litres?|liters?|ml|millilitres?|milliliters?|" +
      "pcs|pieces?|items?|rolls?|packs?|bottles?|cans?|tablets?|capsules?|sheets?|bags?|eggs?|units?|x)?"
  private const val MONEY = "(?:aed|dhs?|dirhams?|\\$|usd)?"

  /** "1.5 kg for 12.50" or "12.50 for 1.5 kg". */
  private val SIZE_FIRST = Regex("(?i)^\\s*$NUM\\s*$UNIT(?:\\s+of\\s+\\p{L}+(?:\\s+\\p{L}+){0,2})?\\s+(?:for|at|@|costs?|=)\\s*$MONEY\\s*$NUM\\s*$MONEY\\s*$")
  private val PRICE_FIRST = Regex("(?i)^\\s*$MONEY\\s*$NUM\\s*$MONEY\\s+(?:for|per)\\s+$NUM\\s*$UNIT\\s*$")
  private val START = Regex("(?i)^\\s*(?:compare|which is cheaper|which one is cheaper|cheaper|price per unit|unit price)\\s*:?\\s*")
  private val SPLIT = Regex("(?i)\\s*(?:,|;|\\bvs\\.?|\\bversus\\b|\\bor\\b|\\band\\b|\\bwith\\b)\\s*")

  private data class Offer(val text: String, val size: BigDecimal, val kind: String, val price: BigDecimal) {
    val perUnit: BigDecimal get() = price.divide(size, 10, RoundingMode.HALF_UP)
  }

  fun evaluate(text: String): String? {
    val start = START.find(text) ?: return null
    val rest = text.substring(start.range.last + 1).trim().trimEnd('?', '.')
    val parts = rest.split(SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size < 2) return null
    val offers = parts.map { offer(it) ?: return null }
    if (offers.map { it.kind }.distinct().size != 1) {
      throw Calculator.CalcException("These can't be compared: give every size in the same kind of unit (weight, volume or pieces)")
    }
    val unit = offers.first().kind
    val sorted = offers.sortedBy { it.perUnit }
    val best = sorted.first()
    val lines = mutableListOf("Cheapest: ${best.text}, ${show(best.perUnit)} per $unit")
    sorted.drop(1).forEach {
      val more = (it.perUnit - best.perUnit).multiply(BigDecimal(100)).divide(best.perUnit, 10, RoundingMode.HALF_UP)
      lines += if (it.perUnit.compareTo(best.perUnit) == 0) "${it.text}: ${show(it.perUnit)} per $unit (the same)"
      else "${it.text}: ${show(it.perUnit)} per $unit (${pct(more)}% more)"
    }
    return lines.joinToString("; ")
  }

  private fun offer(text: String): Offer? {
    val (size, unit, price) =
      SIZE_FIRST.find(text)?.let { Triple(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
        ?: PRICE_FIRST.find(text)?.let { Triple(it.groupValues[2], it.groupValues[3], it.groupValues[1]) }
        ?: return null
    var amount = number(size) ?: return null
    val p = number(price) ?: return null
    if (amount.signum() <= 0) throw Calculator.CalcException("A size of 0 can't be compared")
    val u = unit.lowercase()
    val kind =
      when {
        u.startsWith("kg") || u.startsWith("kilo") -> "kg"
        u == "g" || u.startsWith("gm") || u.startsWith("gram") -> { amount = amount.divide(BigDecimal(1000)); "kg" }
        u == "ml" || u.startsWith("milli") -> { amount = amount.divide(BigDecimal(1000)); "litre" }
        u == "l" || u == "ltr" || u.startsWith("litre") || u.startsWith("liter") -> "litre"
        else -> "piece"
      }
    return Offer(text.trim(), amount, kind, p)
  }

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  /** Money per unit to two decimal places, or three when it is under 1 (such as 0.125 per piece). */
  private fun show(v: BigDecimal): String =
    v.setScale(if (v < BigDecimal.ONE) 3 else 2, RoundingMode.HALF_UP).toPlainString()

  private fun pct(v: BigDecimal): String =
    v.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()
}
