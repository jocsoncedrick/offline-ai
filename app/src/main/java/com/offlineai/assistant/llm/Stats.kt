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
  private val PRIME = Regex("^(?:is |was )?(\\d{1,15}) (?:a )?prime(?: number)?\\??$")
  private val EVEN_ODD = Regex("^is (\\d{1,18}) (?:an )?(even|odd)(?: number)?\\??$")
  private val GCD_LCM = Regex("^(?:what is |what's |find )?(?:the )?(gcd|hcf|gcf|lcm|greatest common (?:divisor|factor)|highest common factor|lowest common multiple|least common multiple) of (\\d{1,12})(?:,| and|,? and) (\\d{1,12})\\??$")
  private val FACTORS = Regex("^(?:what are |list |find )?(?:the |all )?(?:factors|divisors) of (\\d{1,9})\\??$")
  /** "how many can I buy at 45 with 200": whole items and what is left. */
  private val AFFORD = Regex("^how many (?:can i (?:buy|get|afford) |for )?at ($NUM) (?:each )?with ($NUM)\\??$")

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
          // Not groupingBy: its generated class makes every build compile the app twice.
          val counts = numbers.groupBy { it.stripTrailingZeros() }.mapValues { it.value.size }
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
        show(squareRoot(n, MathContext(20)))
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
    PRIME.matchEntire(t)?.let { m ->
      val n = m.groupValues[1].toLong()
      if (n < 2) return "No, $n is not a prime number"
      var d = 2L
      while (d * d <= n) {
        if (n % d == 0L) return "No, $n is not a prime number: it is $d × ${n / d}"
        d++
        if (d > 3_200_000L) return null
      }
      return "Yes, $n is a prime number"
    }
    EVEN_ODD.matchEntire(t)?.let { m ->
      val even = m.groupValues[1].last().digitToInt() % 2 == 0
      val asked = m.groupValues[2] == "even"
      return (if (even == asked) "Yes, " else "No, ") + "${m.groupValues[1]} is ${if (even) "even" else "odd"}"
    }
    GCD_LCM.matchEntire(t)?.let { m ->
      val a = java.math.BigInteger(m.groupValues[2])
      val b = java.math.BigInteger(m.groupValues[3])
      val g = a.gcd(b)
      val lcm = m.groupValues[1].let { it == "lcm" || it.contains("multiple") }
      return if (lcm) {
        if (g.signum() == 0) "0" else "${a.multiply(b).divide(g)} (lowest common multiple of $a and $b)"
      } else "$g (highest common factor of $a and $b)"
    }
    FACTORS.matchEntire(t)?.let { m ->
      val n = m.groupValues[1].toLong()
      if (n < 1) return null
      val small = mutableListOf<Long>()
      val large = mutableListOf<Long>()
      var d = 1L
      while (d * d <= n) {
        if (n % d == 0L) {
          small += d
          if (d != n / d) large.add(0, n / d)
        }
        d++
      }
      val all = small + large
      if (all.size > 60) return "${all.size} factors: ${all.take(30).joinToString(", ")} and more"
      return "${all.size} factors: ${all.joinToString(", ")}"
    }
    AFFORD.matchEntire(t)?.let { m ->
      val price = number(m.groupValues[1]) ?: return null
      val money = number(m.groupValues[2]) ?: return null
      if (price.signum() <= 0) return null
      val count = money.divide(price, 0, RoundingMode.DOWN)
      val left = money.subtract(price.multiply(count))
      return "$count, with ${show(left)} left over (${show(count)} × ${show(price)} = ${show(price.multiply(count))})"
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
