package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pay from an hourly rate: "I earn 45 AED an hour, 8 hours a day for 22 days" (7,920 AED) and
 * "18 AED per hour times 160 hours" (2,880 AED). A monthly amount asked for a year works too:
 * "8000 a month, how much a year" (96,000).
 */
internal object Pay {
  private const val NUM = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)"
  private const val CUR = "(aed|dhs?|dirhams?|usd|\\$|eur|gbp|sar|inr|php)"
  private val RATE = Regex("(?:$CUR\\s*)?$NUM\\s*(?:$CUR\\s*)?(?:an|a|per|/|each)\\s*(hour|hr)\\b")
  private val HOURS_A_DAY = Regex("$NUM\\s*(?:hours?|hrs?)\\s*(?:a|per|each|/)\\s*day")
  private val DAYS = Regex("$NUM\\s*(?:working |work )?days?\\b(?!\\s*(?:a|per|each)\\s*week)")
  private val DAYS_A_WEEK = Regex("$NUM\\s*(?:working |work )?days?\\s*(?:a|per|each|/)\\s*week")
  private val WEEKS = Regex("$NUM\\s*weeks?\\b")
  private val HOURS = Regex("$NUM\\s*(?:hours?|hrs?)\\b(?!\\s*(?:a|per|each|/)\\s*(?:day|week))")
  private val HOURS_A_WEEK = Regex("$NUM\\s*(?:hours?|hrs?)\\s*(?:a|per|each|/)\\s*week")
  private val MONTHLY = Regex("(?:$CUR\\s*)?$NUM\\s*(?:$CUR\\s*)?(?:a|per|each|/)\\s*month\\b.*\\b(?:a|per|in a|each|one) year\\b")
  private val YEARLY_ASK = Regex("\\b(?:how much|total|salary|earn|earning|make|paid|income|rent|pay|costs?|spend)\\b")
  private val ANY_NUMBER = Regex("\\d+(?:[.,]\\d+)*")
  private val ASKS = Regex("\\b(?:earn|earning|make|paid|pay|salary|wage|income|total|how much|times|for)\\b")

  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    // A percent is a tax, raise or interest sum, which other helpers work out.
    if (t.length > 200 || '%' in t || !ASKS.containsMatchIn(t)) return null
    MONTHLY.find(t)?.let { m ->
      if (RATE.containsMatchIn(t) || !YEARLY_ASK.containsMatchIn(t)) return null
      // "8000 a month and I pay 3000 rent, how much do I save in a year" is not a salary sum.
      if (ANY_NUMBER.findAll(t).count() != 1) return null
      val a = number(m.groupValues[2]) ?: return null
      val cur = currency(m.groupValues[1].ifEmpty { m.groupValues[3] })
      return "${money(a.multiply(BigDecimal(12)))}$cur a year (${money(a)} × 12 months)"
    }
    val rate = RATE.find(t) ?: return null
    val perHour = number(rate.groupValues[2]) ?: return null
    val cur = currency(rate.groupValues[1].ifEmpty { rate.groupValues[3] })
    val rest = t.removeRange(rate.range)
    val factors = mutableListOf<Pair<BigDecimal, String>>()
    val hoursADay = HOURS_A_DAY.find(rest)
    val hoursAWeek = HOURS_A_WEEK.find(rest)
    when {
      hoursADay != null -> {
        factors += (number(hoursADay.groupValues[1]) ?: return null) to "hours"
        val dpw = DAYS_A_WEEK.find(rest)
        val days = DAYS.find(rest.replace(DAYS_A_WEEK, " "))
        if (dpw != null) {
          factors += (number(dpw.groupValues[1]) ?: return null) to "days"
          val weeks = WEEKS.find(rest.replace(DAYS_A_WEEK, " ")) ?: return null
          factors += (number(weeks.groupValues[1]) ?: return null) to "weeks"
        } else {
          factors += (number(days?.groupValues?.get(1) ?: return null) ?: return null) to "days"
        }
      }
      hoursAWeek != null -> {
        factors += (number(hoursAWeek.groupValues[1]) ?: return null) to "hours"
        val weeks = WEEKS.find(rest.replace(HOURS_A_WEEK, " ")) ?: return null
        factors += (number(weeks.groupValues[1]) ?: return null) to "weeks"
      }
      else -> {
        val hours = HOURS.find(rest) ?: return null
        factors += (number(hours.groupValues[1]) ?: return null) to "hours"
      }
    }
    // Every number must be part of the sum: "… and I spend 500 on transport" is another question.
    if (ANY_NUMBER.findAll(t).count() != factors.size + 1) return null
    val total = factors.fold(perHour) { acc, f -> acc.multiply(f.first) }
    val working = factors.joinToString(" × ") { "${plain(it.first)} ${it.second}" }
    return "${money(total)}$cur (${money(perHour)} × $working)"
  }

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  private fun currency(s: String): String =
    when {
      s.isEmpty() -> ""
      s.startsWith("aed") || s.startsWith("dh") || s.startsWith("dirham") -> " AED"
      s == "$" -> " USD"
      else -> " " + s.uppercase()
    }

  private fun plain(v: BigDecimal): String = v.stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()

  private fun money(v: BigDecimal): String {
    val r = v.setScale(2, RoundingMode.HALF_UP)
    val whole = r.stripTrailingZeros().scale() <= 0
    return if (whole) String.format(java.util.Locale.ENGLISH, "%,d", r.toBigInteger()) else String.format(java.util.Locale.ENGLISH, "%,.2f", r)
  }
}
