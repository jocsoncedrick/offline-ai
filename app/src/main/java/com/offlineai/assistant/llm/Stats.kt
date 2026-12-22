package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Sums asked in words, which small models get wrong: "average of 85, 90 and 78" (84.33),
 * "total of 120, 45.50 and 300", "square root of 144", "15 squared", and "round 3.14159 to 2
 * decimal places".
 */
internal object Stats {
  private const val NUM = "-?(?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?"
  private const val LIST = "((?:$NUM)(?:\\s*(?:,|and|&|\\+)?\\s*(?:and\\s+)?$NUM){1,49})"
  private val AVERAGE = Regex("^(?:what is |what's |find |work out )?(?:the )?(average|mean|sum|total) (?:of )?$LIST\\??$")
  private val ROOT = Regex("^(?:what is |what's )?(?:the )?(square|cube) root of ($NUM)\\??$")
  private val POWER = Regex("^(?:what is |what's )?($NUM) (squared|cubed)\\??$")
  private val ROUND = Regex("^round ($NUM) to (\\d{1,2}) (?:decimal places?|decimals?|dp|places?)\\??$")
  private val ITEM = Regex(NUM)

  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    AVERAGE.matchEntire(t)?.let { m ->
      // A list needs commas or "and" between numbers, so "1,500" stays one number.
      val numbers = numbers(m.groupValues[2]) ?: return null
      if (numbers.size < 2) return null
      val sum = numbers.fold(BigDecimal.ZERO, BigDecimal::add)
      return if (m.groupValues[1] == "average" || m.groupValues[1] == "mean") {
        val avg = sum.divide(BigDecimal(numbers.size), 10, RoundingMode.HALF_UP)
        "${show(avg)} (${show(sum)} ÷ ${numbers.size} numbers)"
      } else {
        "${show(sum)} (${numbers.size} numbers added)"
      }
    }
    ROOT.matchEntire(t)?.let { m ->
      val n = number(m.groupValues[2]) ?: return null
      return if (m.groupValues[1] == "square") {
        if (n.signum() < 0) throw Calculator.CalcException("A negative number has no square root")
        show(n.sqrt(MathContext(20)))
      } else {
        val v = Math.cbrt(n.toDouble())
        show(BigDecimal(v.toString()))
      }
    }
    POWER.matchEntire(t)?.let { m ->
      val n = number(m.groupValues[1]) ?: return null
      return show(n.pow(if (m.groupValues[2] == "squared") 2 else 3))
    }
    ROUND.matchEntire(t)?.let { m ->
      val n = number(m.groupValues[1]) ?: return null
      return n.setScale(m.groupValues[2].toInt(), RoundingMode.HALF_UP).toPlainString()
    }
    return null
  }

  private fun numbers(list: String): List<BigDecimal>? {
    val items = ITEM.findAll(list).map { it.value }.toList()
    // "1,500 and 2,000" is two numbers with thousands commas; "12, 15, 18" is three.
    val parsed = items.map { number(it) ?: return null }
    return parsed
  }

  private fun number(s: String): BigDecimal? {
    val plain = s.replace(",", "")
    // A comma in a number must group thousands (1,500), or it is a list comma.
    if (s.contains(',') && !Regex("^-?\\d{1,3}(,\\d{3})+(\\.\\d+)?$").matches(s)) return null
    return plain.toBigDecimalOrNull()
  }

  private fun show(v: BigDecimal): String =
    v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()
}
