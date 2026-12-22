package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Savings goals for the calculator, with no interest: "how long to save 20000 at 1500 a month"
 * (14 months, the last one 500) and "how much a month to save 20000 in 8 months" (2500 a month).
 * Weeks work the same way.
 */
internal object Savings {
  private const val NUM = "([0-9][0-9,]*(?:\\.[0-9]+)?)"
  private const val CUR = "(?:\\s*(?:aed|dhs?|dirhams?|usd|\\$|eur|gbp|sar))?"
  private const val PER = "(?:a|per|each|every)\\s+(month|week)"

  private val HOW_LONG = Regex(
    "(?i)^\\s*how\\s+(?:long|many\\s+(?:months|weeks))\\s+(?:will\\s+it\\s+take\\s+)?to\\s+save\\s+$CUR\\s*$NUM$CUR\\s+(?:at|saving|with|if\\s+i\\s+save)\\s+$CUR\\s*$NUM$CUR\\s+$PER\\s*\\??\\s*$"
  )
  private val HOW_MUCH = Regex(
    "(?i)^\\s*how\\s+much\\s+(?:to\\s+save\\s+)?$PER\\s+to\\s+save\\s+$CUR\\s*$NUM$CUR\\s+in\\s+$NUM\\s+(months?|weeks?)\\s*\\??\\s*$"
  )

  /** "If I save 1500 a month, how long until I have 20000?" is read as "how long to save 20000 at 1500 a month". */
  private val IF_SAVE = Regex(
    "(?i)^\\s*(?:if|when)\\s+i\\s+(?:save|put\\s+(?:aside|away))\\s+$CUR\\s*$NUM$CUR\\s+$PER\\s*,?\\s+how\\s+(?:long|many\\s+(?:months|weeks))\\s+(?:will\\s+it\\s+take\\s+|does\\s+it\\s+take\\s+)?(?:until|till|before|to)\\s+(?:i\\s+(?:have|reach|get\\s+to|hit)|(?:have|reach|get\\s+to|save))\\s+$CUR\\s*$NUM$CUR\\s*\\??\\s*$"
  )

  fun evaluate(question: String): String? {
    val text = IF_SAVE.find(question)?.let { m ->
      "how long to save ${m.groupValues[3]} at ${m.groupValues[1]} a ${m.groupValues[2]}"
    } ?: question
    if (!text.lowercase().contains("save")) return null
    HOW_LONG.find(text)?.let { m ->
      val goal = number(m.groupValues[1]) ?: return null
      val each = number(m.groupValues[2]) ?: return null
      val unit = m.groupValues[3].lowercase()
      if (each.signum() <= 0) throw Calculator.CalcException("The amount saved each $unit must be more than 0")
      val full = goal.divide(each, 0, RoundingMode.DOWN)
      val rest = goal - full * each
      val count = if (rest.signum() > 0) full + BigDecimal.ONE else full
      val base = "${show(count)} ${plural(unit, count)} to save ${show(goal)} at ${show(each)} a $unit"
      return if (rest.signum() > 0 && full.signum() > 0) "$base (the last $unit only needs ${show(rest)})" else base
    }
    HOW_MUCH.find(text)?.let { m ->
      val unit = m.groupValues[1].lowercase()
      val goal = number(m.groupValues[2]) ?: return null
      val count = number(m.groupValues[3]) ?: return null
      val countUnit = m.groupValues[4].lowercase().removeSuffix("s")
      if (count.signum() <= 0) throw Calculator.CalcException("The number of ${countUnit}s must be more than 0")
      val perCount = goal.divide(count, 2, RoundingMode.UP)
      val perUnit = when {
        countUnit == unit -> perCount
        countUnit == "month" -> goal.multiply(BigDecimal(12)).divide(count.multiply(BigDecimal(52)), 2, RoundingMode.UP)
        else -> goal.multiply(BigDecimal(52)).divide(count.multiply(BigDecimal(12)), 2, RoundingMode.UP)
      }
      return "${show(perUnit)} a $unit to save ${show(goal)} in ${show(count)} ${plural(countUnit, count)}"
    }
    return null
  }

  private fun plural(unit: String, n: BigDecimal) = if (n.compareTo(BigDecimal.ONE) == 0) unit else "${unit}s"

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  private fun show(v: BigDecimal): String =
    v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().let {
      if (it.scale() < 0) it.setScale(0) else it
    }.toPlainString()
}
