package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Splitting a bill for the calculator: "split 450 between 4", "450 AED split 3 ways with 10% tip"
 * and "10% tip on 380". Each share is rounded to fils or cents, and the answer says when the
 * shares don't add up exactly to the total.
 */
internal object Bill {
  private const val CUR = "(aed|dhs?|dirhams?|usd|\\$|eur|€|gbp|£|sar|riyals?)"
  private const val AMOUNT = "(?:$CUR\\s*)?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*$CUR?"
  private const val TIP = "(?:\\s*(?:with|plus|and|\\+)\\s*(?:an?\\s+)?([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*(?:tip|service(?: charge)?))?"

  private val SPLIT = Regex(
    "(?i)^\\s*(?:split\\s+)?(?:(?:a|the|our|my)\\s+)?$AMOUNT\\s*(?:(?:[a-z]+\\s+)?bill\\s*)?(?:split\\s+|divided\\s+)?(?:between|among|by|in(?:to)?)?\\s*" +
      "([0-9]+)\\s*(?:ways|people|persons|friends)?$TIP\\s*$"
  )
  private val TIP_ONLY = Regex("(?i)^\\s*([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*(?:tip|service(?: charge)?)\\s+(?:on|for|of)\\s+$AMOUNT\\s*$")
  private val HUNDRED = BigDecimal(100)

  fun evaluate(text: String): String? {
    val lower = text.lowercase()
    if ("split" in lower || "between" in lower || "among" in lower || " ways" in lower) {
      SPLIT.find(text)?.let { m ->
        val g = m.groupValues
        val amount = g[2].replace(",", "").toBigDecimalOrNull() ?: return null
        val people = g[4].toIntOrNull()?.takeIf { it in 1..1000 } ?: return null
        val unit = unit(g[1], g[3])
        val tipRate = g[5].toBigDecimalOrNull()
        val tip = tipRate?.let { money((amount * it).divide(HUNDRED, 10, RoundingMode.HALF_UP)) }
        val total = amount + (tip ?: BigDecimal.ZERO)
        val share = total.divide(BigDecimal(people), 2, RoundingMode.HALF_UP)
        val tipNote = if (tip != null) " (${show(amount)}$unit + ${show(tipRate)}% tip of ${show(tip)}$unit = ${show(total)}$unit)" else ""
        val leftover = total - share * BigDecimal(people)
        val note =
          if (leftover.signum() != 0) "; one person pays ${show(share + leftover)}$unit so it adds up" else ""
        return "${show(share)}$unit each for $people$tipNote$note"
      }
    }
    TIP_ONLY.find(text)?.let { m ->
      val g = m.groupValues
      val rate = g[1].toBigDecimalOrNull() ?: return null
      val amount = g[3].replace(",", "").toBigDecimalOrNull() ?: return null
      val unit = unit(g[2], g[4])
      val tip = money((amount * rate).divide(HUNDRED, 10, RoundingMode.HALF_UP))
      return "${show(tip)}$unit tip, ${show(amount + tip)}$unit in all"
    }
    return null
  }

  private fun money(v: BigDecimal): BigDecimal = v.setScale(2, RoundingMode.HALF_UP)

  private fun show(v: BigDecimal): String {
    val plain = v.stripTrailingZeros()
    return if (plain.scale() <= 0) plain.setScale(0).toPlainString() else v.setScale(2, RoundingMode.HALF_UP).toPlainString()
  }

  private fun unit(before: String, after: String): String =
    when ((before.ifEmpty { after }).lowercase()) {
      "" -> ""
      "dh", "dhs", "dirham", "dirhams", "aed" -> " AED"
      "$", "usd" -> " USD"
      "€", "eur" -> " EUR"
      "£", "gbp" -> " GBP"
      else -> " SAR"
    }
}
