package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * VAT sums for the calculator. The UAE rate of 5% is used unless another rate is written:
 * "200 with VAT" or "200 + VAT" adds it, "210 including VAT" takes it back out, and
 * "VAT on 200" gives the VAT alone. "200 with 15% VAT" uses 15%. Amounts may carry AED or
 * a currency word, which is kept in the answer.
 */
internal object Vat {
  private val DEFAULT_RATE = BigDecimal("5")
  private val HUNDRED = BigDecimal(100)

  private const val AMOUNT = "(?:(aed|dhs?|dirhams?|usd|\\$|eur|€|gbp|£|sar|riyals?)\\s*)?" +
    "([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*(aed|dhs?|dirhams?|usd|eur|gbp|sar|riyals?)?"
  private const val RATE = "(?:([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*)?"

  private val ADD = Regex("(?i)^\\s*$AMOUNT\\s*(?:\\+|plus|with|and)\\s*${RATE}vat\\s*$")
  private val REMOVE =
    Regex("(?i)^\\s*$AMOUNT\\s*(?:including|incl\\.?|inc\\.?|with)\\s+${RATE}vat\\s+included\\s*$|" +
      "^\\s*$AMOUNT\\s*(?:including|incl\\.?|inc\\.?)\\s*${RATE}vat\\s*(?:to net|before vat|without vat)?\\s*$")
  private val ONLY = Regex("(?i)^\\s*${RATE}vat\\s+(?:on|of|for)\\s+$AMOUNT\\s*$")

  fun evaluate(text: String): String? {
    if (!text.contains("vat", ignoreCase = true)) return null
    ADD.find(text)?.let { m ->
      val g = m.groupValues
      val amount = number(g[2]) ?: return null
      val rate = rate(g[4])
      val vat = money(percent(amount, rate))
      val unit = unit(g[1], g[3])
      return "${show(amount + vat)}$unit (${show(amount)}$unit + ${show(rate)}% VAT of ${show(vat)}$unit)"
    }
    REMOVE.find(text)?.let { m ->
      val g = m.groupValues
      val offset = if (g[2].isNotEmpty()) 0 else 4
      val amount = number(g[2 + offset]) ?: return null
      val rate = rate(g[4 + offset])
      val unit = unit(g[1 + offset], g[3 + offset])
      val net = money((amount * HUNDRED).divide(HUNDRED + rate, 10, RoundingMode.HALF_UP))
      val vat = amount - net
      return "${show(net)}$unit before VAT (the ${show(rate)}% VAT in ${show(amount)}$unit is ${show(vat)}$unit)"
    }
    ONLY.find(text)?.let { m ->
      val g = m.groupValues
      val rate = rate(g[1])
      val amount = number(g[3]) ?: return null
      val unit = unit(g[2], g[4])
      return "${show(money(percent(amount, rate)))}$unit (${show(rate)}% VAT on ${show(amount)}$unit)"
    }
    return null
  }

  private fun percent(amount: BigDecimal, rate: BigDecimal): BigDecimal =
    (amount * rate).divide(HUNDRED, 10, RoundingMode.HALF_UP)

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  private fun rate(s: String): BigDecimal = s.toBigDecimalOrNull() ?: DEFAULT_RATE

  private fun money(v: BigDecimal): BigDecimal = v.setScale(2, RoundingMode.HALF_UP)

  private fun show(v: BigDecimal): String {
    val plain = v.stripTrailingZeros()
    return if (plain.scale() <= 0) plain.setScale(0).toPlainString() else v.setScale(2, RoundingMode.HALF_UP).toPlainString()
  }

  private fun unit(before: String, after: String): String {
    val u = (before.ifEmpty { after }).lowercase()
    return when (u) {
      "" -> ""
      "dh", "dhs", "dirham", "dirhams", "aed" -> " AED"
      "$", "usd" -> " USD"
      "€", "eur" -> " EUR"
      "£", "gbp" -> " GBP"
      else -> " SAR"
    }
  }
}
