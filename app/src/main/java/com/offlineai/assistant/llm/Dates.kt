package com.offlineai.assistant.llm

import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Date sums for the calculator, with dates written as YYYY-MM-DD:
 * "days between 2026-12-20 and 2027-03-25" gives "95 days", and "2026-12-20 + 90 days" gives
 * "2027-03-20 (Saturday)". Weeks, months and years can be added or taken away too.
 */
internal object Dates {
  private const val DATE = "(\\d{4}-\\d{1,2}-\\d{1,2})"
  private val BETWEEN =
    Regex("^(?:number of )?days (?:between|from) $DATE (?:and|to|until|till) $DATE\\??$")
  private val ADD =
    Regex("^$DATE\\s*([+-])\\s*(\\d{1,5})\\s*(days?|weeks?|months?|years?)\\??$")

  /** The answer if [text] is a date sum, or null if it is not one. */
  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    BETWEEN.matchEntire(t)?.let { m ->
      val days = ChronoUnit.DAYS.between(date(m.groupValues[1]), date(m.groupValues[2]))
      return if (days == 1L || days == -1L) "$days day" else "$days days"
    }
    ADD.matchEntire(t)?.let { m ->
      val start = date(m.groupValues[1])
      val n = m.groupValues[3].toLong().let { if (m.groupValues[2] == "-") -it else it }
      val result =
        when (m.groupValues[4].removeSuffix("s")) {
          "day" -> start.plusDays(n)
          "week" -> start.plusWeeks(n)
          "month" -> start.plusMonths(n)
          else -> start.plusYears(n)
        }
      return "$result (${result.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)})"
    }
    return null
  }

  private fun date(s: String): LocalDate {
    val (y, m, d) = s.split('-').map { it.toInt() }
    return try {
      LocalDate.of(y, m, d)
    } catch (e: DateTimeException) {
      throw Calculator.CalcException("$s is not a real date")
    }
  }
}
