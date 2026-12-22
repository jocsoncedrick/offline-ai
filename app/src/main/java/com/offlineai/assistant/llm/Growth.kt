package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Savings and investments that earn interest, for the calculator: a sum left to grow ("50000 at
 * 6% for 10 years", compounded yearly unless the question says monthly, quarterly or daily),
 * money added each month, week or year ("saving 1000 a month at 5% for 10 years", compounded
 * monthly unless said otherwise, paid in at the end of each period), or both ("start with 10000
 * and add 500 a month at 4% for 5 years"). The answer gives the end value, what was paid in and
 * the interest. Savings goals with no interest are worked out by [Savings].
 */
internal object Growth {
  private val TRIGGER = Regex("\\b(sav(?:e|es|ed|ing|ings)|invest(?:ed|ing|ment|s)?|deposit(?:ed|ing|s)?|grows?|growing|compound(?:ed|ing)?|worth|put(?:ting)? (?:in|away)|add(?:ed|ing|s)?)\\b")
  private val NOT_HERE = Regex("\\b(loan|mortgage|emi|instal(?:l)?ments?|payments?|vat|tip|split|discount|off|loses?|lost|depreciat\\w*|drops?|falls?|decreas\\w*|declin\\w*)\\b")
  private const val NUM = "([0-9][0-9,]*(?:\\.[0-9]+)?)"
  private const val CUR = "(?:\\s*(?:aed|dhs?|dirhams?|usd|\\$|eur|€|gbp|£|sar|riyals?))?"
  private val RATE = Regex("$NUM\\s*%\\s*(?:a year|per year|yearly|annual(?:ly)?|p\\.?a\\.?|interest|return)?")
  private val LENGTH = Regex("(?:for|over|in|after)\\s+$NUM\\s*(years?|yrs?|months?|mos?)\\b")
  private val EACH = Regex("$CUR\\s*$NUM$CUR\\s*(?:a|per|each|every)\\s+(month|week|year)\\b|(monthly|weekly|yearly|annual)\\s+(?:deposits?|savings?)?\\s*(?:of\\s+)?$CUR\\s*$NUM")
  private val COMPOUND = Regex("compound(?:ed|ing)?\\s+(daily|monthly|quarterly|yearly|annually)|(daily|monthly|quarterly|yearly|annual) compounding")
  private val AMOUNT = Regex("(?<![0-9.,])([0-9][0-9,]*(?:\\.[0-9]+)?)(?![0-9.,%])")
  private val CURRENCY = Regex("\\b(aed|dhs?|dirhams?)\\b|\\b(usd)\\b|(\\$)|\\b(eur)\\b|(€)|\\b(gbp)\\b|(£)|\\b(sar|riyals?)\\b")
  private val MC = MathContext(34, RoundingMode.HALF_EVEN)

  fun evaluate(text: String): String? {
    var t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    if ("%" !in t || !TRIGGER.containsMatchIn(t) || NOT_HERE.containsMatchIn(t)) return null

    val rateMatch = RATE.find(t) ?: return null
    val rate = number(rateMatch.groupValues[1]) ?: return null
    t = t.removeRange(rateMatch.range).let { " $it " }

    val lengthMatch = LENGTH.find(t) ?: return null
    val length = number(lengthMatch.groupValues[1]) ?: return null
    val years =
      if (lengthMatch.groupValues[2].startsWith("y")) length else length.divide(BigDecimal(12), MC)
    t = t.removeRange(lengthMatch.range)

    var each = BigDecimal.ZERO
    var perYear = 12
    var eachWord = "month"
    EACH.find(t)?.let { m ->
      val word = m.groupValues[2].ifEmpty { m.groupValues[3] }
      each = number(m.groupValues[1].ifEmpty { m.groupValues[4] }) ?: return null
      eachWord = when {
        word.startsWith("week") -> "week"
        word.startsWith("year") || word == "annual" -> "year"
        else -> "month"
      }
      perYear = when (eachWord) { "week" -> 52; "year" -> 1; else -> 12 }
      t = t.removeRange(m.range)
    }

    val compound = COMPOUND.find(t)
    val timesAYear =
      when (compound?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }) {
        "daily" -> 365
        "monthly" -> 12
        "quarterly" -> 4
        "yearly", "annually", "annual" -> 1
        else -> if (each.signum() > 0) perYear.coerceAtMost(12) else 1
      }
    compound?.let { t = t.removeRange(it.range) }

    // Any number left is a sum to start with.
    val start = AMOUNT.findAll(t).mapNotNull { number(it.groupValues[1]) }.maxOrNull() ?: BigDecimal.ZERO
    if (start.signum() == 0 && each.signum() == 0) return null
    if (years.signum() <= 0 || years > BigDecimal(100)) {
      throw Calculator.CalcException("The time needs to be more than 0 and at most 100 years")
    }
    if (rate.signum() < 0 || rate > BigDecimal(100)) {
      throw Calculator.CalcException("The interest rate needs to be between 0% and 100% a year")
    }

    // Grow the starting sum, then add each payment at the end of its period.
    val r = rate.divide(BigDecimal(100), MC)
    val yearsD = years.toDouble()
    val grownStart = start.multiply(power(BigDecimal.ONE + r.divide(BigDecimal(timesAYear), MC), timesAYear * yearsD), MC)
    val payments = (BigDecimal(perYear) * years).setScale(0, RoundingMode.HALF_UP).toInt()
    // The rate for one payment period that matches the compounding.
    val periodRate =
      power(BigDecimal.ONE + r.divide(BigDecimal(timesAYear), MC), timesAYear.toDouble() / perYear) - BigDecimal.ONE
    val grownPayments =
      when {
        each.signum() == 0 -> BigDecimal.ZERO
        periodRate.signum() == 0 -> each * BigDecimal(payments)
        else -> each.multiply(power(BigDecimal.ONE + periodRate, payments.toDouble()) - BigDecimal.ONE, MC)
          .divide(periodRate, MC)
      }
    val total = grownStart + grownPayments
    val paidIn = start + each * BigDecimal(payments)
    val interest = total - paidIn

    val unit = unit(text.lowercase())
    val how = when (timesAYear) { 365 -> "daily"; 12 -> "monthly"; 4 -> "quarterly"; else -> "yearly" }
    val what =
      listOfNotNull(
        start.takeIf { it.signum() > 0 }?.let { "${money(it)}$unit to start" },
        each.takeIf { it.signum() > 0 }?.let { "${money(it)}$unit a $eachWord" },
      ).joinToString(" and ")
    val time = if (lengthMatch.groupValues[2].startsWith("y")) "${plain(length)} ${word(length, "year")}" else "${plain(length)} ${word(length, "month")}"
    return "$what at ${plain(rate)}% a year for $time, compounded $how: ${money(total)}$unit " +
      "(${money(paidIn)}$unit paid in, ${money(interest)}$unit interest)"
  }

  /** x to the power of a whole or part number of periods. */
  private fun power(x: BigDecimal, n: Double): BigDecimal {
    val whole = n.toLong()
    val part = n - whole
    var v = if (whole in 0..10_000) x.pow(whole.toInt(), MC) else BigDecimal(Math.pow(x.toDouble(), whole.toDouble()))
    if (part > 1e-12) v = v.multiply(BigDecimal(Math.pow(x.toDouble(), part)), MC)
    return v
  }

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  private fun money(v: BigDecimal): String = v.setScale(2, RoundingMode.HALF_UP).toPlainString()

  private fun plain(v: BigDecimal): String = v.stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()

  private fun word(n: BigDecimal, w: String) = if (n.compareTo(BigDecimal.ONE) == 0) w else "${w}s"

  private fun unit(text: String): String {
    val m = CURRENCY.find(text) ?: return ""
    return when {
      m.groupValues[1].isNotEmpty() -> " AED"
      m.groupValues[2].isNotEmpty() || m.groupValues[3].isNotEmpty() -> " USD"
      m.groupValues[4].isNotEmpty() || m.groupValues[5].isNotEmpty() -> " EUR"
      m.groupValues[6].isNotEmpty() || m.groupValues[7].isNotEmpty() -> " GBP"
      else -> " SAR"
    }
  }
}
