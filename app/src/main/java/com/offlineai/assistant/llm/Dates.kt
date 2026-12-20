package com.offlineai.assistant.llm

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Date sums for the calculator, with dates written as YYYY-MM-DD:
 * "days between 2026-12-20 and 2027-03-25" gives "95 days", and "2026-12-20 + 90 days" gives
 * "2027-03-20 (Saturday)". Weeks, months and years can be added or taken away too. Working days
 * are Monday to Friday, the UAE working week: "working days between 2026-12-21 and 2026-12-25"
 * gives "5 working days" and "2026-12-24 + 2 working days" gives "2026-12-28 (Monday)". Public
 * holidays are not known, and the answer says so.
 */
internal object Dates {
  private const val DATE = "(\\d{4}-\\d{1,2}-\\d{1,2})"
  private val BETWEEN =
    Regex("^(?:number of )?days (?:between|from) $DATE (?:and|to|until|till) $DATE\\??$")
  private val WORKING_BETWEEN =
    Regex("^(?:number of )?(?:working|work|business) days (?:between|from) $DATE (?:and|to|until|till) $DATE\\??$")
  private val WORKING_ADD =
    Regex("^$DATE\\s*([+-])\\s*(\\d{1,4})\\s*(?:working|work|business) days?\\??$")
  private const val NO_HOLIDAYS = "Monday to Friday; public holidays are not taken off"
  private val ADD =
    Regex("^$DATE\\s*([+-])\\s*(\\d{1,5})\\s*(days?|weeks?|months?|years?)\\??$")

  /** The answer if [text] is a date sum, or null if it is not one. */
  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    BETWEEN.matchEntire(t)?.let { m ->
      val days = ChronoUnit.DAYS.between(date(m.groupValues[1]), date(m.groupValues[2]))
      return if (days == 1L || days == -1L) "$days day" else "$days days"
    }
    WORKING_BETWEEN.matchEntire(t)?.let { m ->
      var a = date(m.groupValues[1])
      var b = date(m.groupValues[2])
      if (b.isBefore(a)) a = b.also { b = a }
      if (ChronoUnit.DAYS.between(a, b) > MAX_SPAN_DAYS) throw Calculator.CalcException("That span is too long")
      var count = 0
      var d = a
      while (!d.isAfter(b)) {
        if (isWorkingDay(d)) count++
        d = d.plusDays(1)
      }
      val word = if (count == 1) "working day" else "working days"
      return "$count $word, counting both dates ($NO_HOLIDAYS)"
    }
    WORKING_ADD.matchEntire(t)?.let { m ->
      var d = date(m.groupValues[1])
      val step = if (m.groupValues[2] == "-") -1L else 1L
      var left = m.groupValues[3].toInt()
      while (left > 0) {
        d = d.plusDays(step)
        if (isWorkingDay(d)) left--
      }
      return "$d (${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}; $NO_HOLIDAYS)"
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

  private const val MAX_SPAN_DAYS = 36_600L

  private fun isWorkingDay(d: LocalDate): Boolean =
    d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY

  private fun date(s: String): LocalDate {
    val (y, m, d) = s.split('-').map { it.toInt() }
    return try {
      LocalDate.of(y, m, d)
    } catch (e: DateTimeException) {
      throw Calculator.CalcException("$s is not a real date")
    }
  }
}
