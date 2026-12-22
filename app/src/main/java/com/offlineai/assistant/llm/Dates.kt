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
  private val SPAN_BETWEEN =
    Regex("^(?:how many |number of )?(weeks|months|years) (?:are )?(?:there )?(?:between|from) $DATE (?:and|to|until|till) $DATE\\??$")
  private val WORKING_MONTH =
    Regex("^(?:how many |number of )?(?:working|work|business) days (?:are )?(?:there )?in (january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec|this month|next month)(?: (?:of )?(\\d{4}))?\\??$")
  private val YEARS_UNTIL = Regex("^(?:how many )?years (?:until|till|to|left until|left till|before) (\\d{4})\\??$")
  private val WORKING_BETWEEN =
    Regex("^(?:number of )?(?:working|work|business) days (?:between|from) $DATE (?:and|to|until|till) $DATE\\??$")
  private val WORKING_ADD =
    Regex("^$DATE\\s*([+-])\\s*(\\d{1,4})\\s*(?:working|work|business) days?\\??$")
  private const val NO_HOLIDAYS = "Monday to Friday; public holidays are not taken off"
  private val ADD =
    Regex("^$DATE\\s*([+-])\\s*(\\d{1,5})\\s*(days?|weeks?|months?|years?)\\??$")

  private const val UNIT = "((?:working |work |business )?(?:days?|weeks?|months?|years?))"
  private val RELATIVE = Regex("^(?:in )?(\\d{1,5}) $UNIT (from|after|before) (today|now|tomorrow|$DATE)\\??$")
  private val AGO = Regex("^(\\d{1,5}) $UNIT ago\\??$")

  /** The answer if [text] is a date sum, or null if it is not one. */
  private val LEAP = Regex("^(?:is |was |will )?(?:(\\d{4}) |this year |it )?(?:be )?a leap year\\??$")
  private val MONTH_DAYS = Regex("^how many days (?:are |is )?(?:there )?in (january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec|this month)(?: (?:of )?(\\d{4}))?\\??$")
  private val WEEK_NUMBER = Regex("^(?:what|which) week (?:number )?(?:of the year )?(?:is it|is this|are we in|is today|is (?:it )?on |is )?($DATE)?(?: now| today)?\\??$")
  private val AGE_IN = Regex("^how old (?:will|would) (?:i|you|he|she|they|we) be in (\\d{4}) if (?:i was |you were |he was |she was |they were |we were |i'm |born )?(?:born )?in (\\d{4})\\??$")
  private val YEAR_PARTS = Regex("^how many (days|weeks|months|hours) (?:are |is )?(?:there )?in (?:a|one) year\\??$")
  private val MONTHS = linkedMapOf(
    "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
    "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
  )

  fun evaluate(text: String, today: LocalDate = LocalDate.now()): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    LEAP.matchEntire(t)?.let { m ->
      val year = m.groupValues[1].ifEmpty { today.year.toString() }.toInt()
      return if (java.time.Year.isLeap(year.toLong())) "Yes, $year is a leap year: February has 29 days and the year 366"
      else "No, $year is not a leap year: February has 28 days and the year 365"
    }
    WEEK_NUMBER.matchEntire(t)?.let { m ->
      if (!t.contains("week number") && !t.contains("which week") && !t.contains("what week")) return null
      val d = if (m.groupValues[1].isEmpty()) today else date(m.groupValues[1])
      val week = d.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)
      val year = d.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR)
      return "Week $week of $year (weeks start on Monday, as in ISO 8601)"
    }
    AGE_IN.matchEntire(t)?.let { m ->
      val then = m.groupValues[1].toInt()
      val born = m.groupValues[2].toInt()
      if (then < born) return null
      val age = then - born
      return "$age in $then after the birthday, ${age - 1} before it"
    }
    YEAR_PARTS.matchEntire(t)?.let { m ->
      return when (m.groupValues[1]) {
        "days" -> "365 days (366 in a leap year)"
        "weeks" -> "52 weeks and 1 day (52 weeks and 2 days in a leap year)"
        "months" -> "12 months"
        else -> "8760 hours (8784 in a leap year)"
      }
    }
    MONTH_DAYS.matchEntire(t)?.let { m ->
      val month = MONTHS.entries.firstOrNull { m.groupValues[1].startsWith(it.key) }?.value
        ?: (if (m.groupValues[1] == "this month") today.monthValue else return null)
      // With no year, the next such month: February asked in December is next February.
      val year = m.groupValues[2].toIntOrNull() ?: if (month < today.monthValue) today.year + 1 else today.year
      val ym = java.time.YearMonth.of(year, month)
      return "${ym.lengthOfMonth()} days in ${ym.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)} $year"
    }
    // "90 days from today", "2 weeks after 2027-01-10" and "30 days ago" are date sums too.
    RELATIVE.matchEntire(t)?.let { m ->
      val base = when (m.groupValues[4]) {
        "today", "now" -> today
        "tomorrow" -> today.plusDays(1)
        else -> date(m.groupValues[4])
      }
      val sign = if (m.groupValues[3] == "before") "-" else "+"
      return evaluate("$base $sign ${m.groupValues[1]} ${m.groupValues[2]}", today)
    }
    AGO.matchEntire(t)?.let { m -> return evaluate("$today - ${m.groupValues[1]} ${m.groupValues[2]}", today) }
    BETWEEN.matchEntire(t)?.let { m ->
      val days = ChronoUnit.DAYS.between(date(m.groupValues[1]), date(m.groupValues[2]))
      return if (days == 1L || days == -1L) "$days day" else "$days days"
    }
    WORKING_MONTH.matchEntire(t)?.let { m ->
      val word = m.groupValues[1]
      val month = when (word) {
        "this month" -> today.monthValue
        "next month" -> today.plusMonths(1).monthValue
        else -> MONTHS.entries.firstOrNull { word.startsWith(it.key) }?.value ?: return null
      }
      val year = m.groupValues[2].toIntOrNull()
        ?: if (word == "next month") today.plusMonths(1).year else if (month < today.monthValue) today.year + 1 else today.year
      val ym = java.time.YearMonth.of(year, month)
      val count = (1..ym.lengthOfMonth()).count { isWorkingDay(ym.atDay(it)) }
      val name = ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
      return "$count working days in $name $year ($NO_HOLIDAYS)"
    }
    YEARS_UNTIL.matchEntire(t)?.let { m ->
      val year = m.groupValues[1].toInt()
      if (year <= today.year) return null
      val n = year - today.year
      return "$n ${if (n == 1) "year" else "years"} from ${today.year} to $year (${ChronoUnit.DAYS.between(today, LocalDate.of(year, 1, 1))} days until 1 January $year)"
    }
    // "weeks between 2027-01-10 and 2027-03-25": whole weeks and the days left over.
    SPAN_BETWEEN.matchEntire(t)?.let { m ->
      var a = date(m.groupValues[2])
      var b = date(m.groupValues[3])
      if (b.isBefore(a)) a = b.also { b = a }
      val days = ChronoUnit.DAYS.between(a, b)
      fun n(v: Long, one: String) = "$v ${if (v == 1L) one else one + "s"}"
      return when (m.groupValues[1]) {
        "weeks" -> {
          val w = days / 7
          val d = days % 7
          n(w, "week") + (if (d > 0) " and " + n(d, "day") else "") + " (${n(days, "day")})"
        }
        "months" -> {
          val p = java.time.Period.between(a, b)
          val months = p.toTotalMonths()
          n(months, "month") + (if (p.days > 0) " and " + n(p.days.toLong(), "day") else "") + " (${n(days, "day")})"
        }
        else -> {
          val p = java.time.Period.between(a, b)
          listOfNotNull(
            n(p.years.toLong(), "year"),
            if (p.months > 0) n(p.months.toLong(), "month") else null,
            if (p.days > 0) n(p.days.toLong(), "day") else null,
          ).joinToString(", ").replace(Regex(", (?=[^,]*$)"), " and ") + " (${n(days, "day")})"
        }
      }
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
