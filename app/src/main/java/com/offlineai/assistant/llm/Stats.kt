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
  private val AVERAGE = Regex("^(?:what is |what's |find |work out )?(?:the )?(average|mean|sum|total|median|range|mode) (?:of )?$LIST\\??$")
  private val ROOT = Regex("^(?:what is |what's )?(?:the )?(square|cube) root of ($NUM)\\??$")
  private val POWER = Regex("^(?:what is |what's )?($NUM) (squared|cubed)\\??$")
  private val POWER_OF = Regex("^(?:what is |what's )?($NUM) (?:to the power of|to the|raised to(?: the power of)?) (\\d{1,3})(?:st|nd|rd|th)?(?: power)?\\??$")
  private val FACTORIAL = Regex("^(?:what is |what's )?(?:the )?(?:factorial of (\\d{1,3})|(\\d{1,3}) factorial)\\??$")
  private val ROUND = Regex("^round ($NUM) to (\\d{1,2}) (?:decimal places?|decimals?|dp|places?)\\??$")
  private val ITEM = Regex(NUM)

  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    AVERAGE.matchEntire(t)?.let { m ->
      // A list needs commas or "and" between numbers, so "1,500" stays one number.
      val numbers = numbers(m.groupValues[2]) ?: return null
      if (numbers.size < 2) return null
      val sum = numbers.fold(BigDecimal.ZERO, BigDecimal::add)
      when (m.groupValues[1]) {
        "median" -> {
          val sorted = numbers.sorted()
          val mid = sorted.size / 2
          val median = if (sorted.size % 2 == 1) sorted[mid] else sorted[mid - 1].add(sorted[mid]).divide(BigDecimal(2))
          return "${show(median)} (the middle of ${numbers.size} numbers in order)"
        }
        "range" -> {
          val lo = numbers.minOrNull()!!
          val hi = numbers.maxOrNull()!!
          return "${show(hi.subtract(lo))} (${show(hi)} − ${show(lo)})"
        }
        "mode" -> {
          val counts = numbers.groupingBy { it.stripTrailingZeros() }.eachCount()
          val top = counts.values.maxOrNull()!!
          if (top < 2) return "No number comes up more than once"
          val modes = counts.filterValues { it == top }.keys.sorted()
          return modes.joinToString(" and ") { show(it) } + " (comes up $top times)"
        }
      }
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
    POWER_OF.matchEntire(t)?.let { m ->
      val n = number(m.groupValues[1]) ?: return null
      val p = m.groupValues[2].toInt()
      if (p > 400) return null
      return n.pow(p).toPlainString()
    }
    FACTORIAL.matchEntire(t)?.let { m ->
      val n = m.groupValues[1].ifEmpty { m.groupValues[2] }.toInt()
      if (n > 170) throw Calculator.CalcException("That factorial is too big to show")
      var f = java.math.BigInteger.ONE
      for (i in 2..n) f = f.multiply(java.math.BigInteger.valueOf(i.toLong()))
      return f.toString()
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
