package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Monthly loan payments for the calculator, with the usual fixed-rate formula: "monthly payment
 * on 100,000 at 4% for 5 years" or "80000 AED loan at 3.5% over 48 months". The answer gives the
 * monthly payment, the total paid and the interest. Banks may add fees or use a flat rate, so
 * their figures can differ.
 */
internal object Loan {
  private const val CUR = "(aed|dhs?|dirhams?|usd|\\$|eur|€|gbp|£|sar|riyals?)"
  private const val AMOUNT = "(?:$CUR\\s*)?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*$CUR?"
  private val PATTERN = Regex(
    "(?i)^\\s*(?:(?:monthly\\s+)?(?:payment|instal(?:l)?ment|emi)s?\\s+(?:on|for|of)\\s+(?:a\\s+)?)?" +
      "(?:loan\\s+(?:of\\s+)?)?$AMOUNT\\s*(?:loan|mortgage|car loan)?\\s*" +
      "(?:at|@)\\s*([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*(?:a year|per year|yearly|annual(?:ly)?|p\\.?a\\.?)?\\s*" +
      "(?:for|over)\\s+([0-9]+(?:\\.[0-9]+)?)\\s*(years?|yrs?|months?|mos?)\\s*\\??\\s*$"
  )
  private val MC = MathContext(34, RoundingMode.HALF_EVEN)
  private val TWELVE = BigDecimal(12)
  private val HUNDRED = BigDecimal(100)

  fun evaluate(text: String): String? {
    val lower = text.lowercase()
    if ("%" !in lower || (" for " !in lower && " over " !in lower)) return null
    if ("loan" !in lower && "payment" !in lower && "instal" !in lower && "emi" !in lower && "mortgage" !in lower) return null
    val m = PATTERN.find(text) ?: return null
    val g = m.groupValues
    val principal = g[2].replace(",", "").toBigDecimalOrNull() ?: return null
    val rate = g[4].toBigDecimalOrNull() ?: return null
    val length = g[5].toBigDecimalOrNull() ?: return null
    val months =
      (if (g[6].lowercase().startsWith("y")) length * TWELVE else length)
        .setScale(0, RoundingMode.HALF_UP).toInt()
    if (months !in 1..600 || principal.signum() <= 0) {
      throw Calculator.CalcException("The loan needs an amount and a length of 1 to 600 months")
    }
    val unit = unit(g[1], g[3])
    val r = rate.divide(TWELVE * HUNDRED, MC)
    val payment =
      if (r.signum() == 0) {
        principal.divide(BigDecimal(months), MC)
      } else {
        val growth = (BigDecimal.ONE + r).pow(months, MC)
        principal.multiply(r, MC).multiply(growth, MC).divide(growth - BigDecimal.ONE, MC)
      }.setScale(2, RoundingMode.HALF_UP)
    val total = payment * BigDecimal(months)
    val interest = (total - principal).max(BigDecimal.ZERO)
    return "${money(payment)}$unit a month for $months months " +
      "(${money(total)}$unit in all, ${money(interest)}$unit interest)"
  }

  private fun money(v: BigDecimal): String = v.setScale(2, RoundingMode.HALF_UP).toPlainString()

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
