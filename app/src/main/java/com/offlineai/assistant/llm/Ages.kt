package com.offlineai.assistant.llm

import java.time.DateTimeException
import java.time.LocalDate
import java.time.Period
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Sums from today's date on the phone, which the AI model does not know by itself: "age of
 * someone born 1990-05-14" gives years, months and days, and "days until 2027-02-08" or
 * "days since 2026-01-01" counts from today.
 */
internal object Ages {
  private const val DATE = "(\\d{4}-\\d{1,2}-\\d{1,2})"
  private val AGE = Regex(
    "^(?:what is the )?(?:age|how old)(?: is| am i| would)?(?: of)?(?: someone| a person| i| he| she| they)?" +
      "(?: if)?(?: (?:i|he|she|they|you|we) (?:was|were|am|is|are))? born(?: on| in)? $DATE(?: (?:on|at|by) $DATE)?\\??$"
  )
  private val BORN_IN_YEAR =
    Regex(
      "^(?:what is the )?(?:age|how old)(?: is| am i| would| will)?(?: of)?(?: someone| a person| i| he| she| they| you| we)?(?: be)?" +
        "(?: if)?(?: (?:i|he|she|they|you|we) (?:was|were|am|is|are))? born(?: in)? (\\d{4})(?: be)?(?: (?:this|next) year)?\\??$"
    )
  private val UNTIL =
    Regex("^(?:how many )?days (?:until|till|to|left until|left to) $DATE(?: from (?:today|now)(?: \\(?\\d{4}-\\d{1,2}-\\d{1,2}\\)?)?)?\\??$")
  private val WEEKDAY =
    Regex(
      "^(?:(?:what|which) (?:day of the week|weekday|day)(?: of the week)? (?:is|was|will|does|did|would)(?: it| the)?(?: be| fall| fall on)?(?: on)? $DATE(?: (?:be|fall on|fall))?" +
        "|(?:the )?(?:day of (?:the )?week|weekday) (?:of|for|on) $DATE)\\??$"
    )
  private val SINCE = Regex("^(?:how many )?days (?:since|from) $DATE(?: (?:to|until) (?:today|now))?\\??$")

  fun evaluate(text: String, today: LocalDate = LocalDate.now()): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    AGE.matchEntire(t)?.let { m ->
      val born = date(m.groupValues[1])
      val on = m.groupValues[2].takeIf { it.isNotEmpty() }?.let(::date) ?: today
      if (on.isBefore(born)) throw Calculator.CalcException("That birth date is after ${on}")
      val p = Period.between(born, on)
      val parts = listOf(p.years to "year", p.months to "month", p.days to "day")
        .filter { it.first > 0 }
        .joinToString(", ") { (n, w) -> "$n $w" + if (n == 1) "" else "s" }
        .ifEmpty { "0 days" }
      val next = born.withYear(on.year).let { if (it.isBefore(on)) born.withYear(on.year + 1) else it }
      val toBirthday = ChronoUnit.DAYS.between(on, next)
      val birthday =
        if (toBirthday == 0L || (born.monthValue == on.monthValue && born.dayOfMonth == on.dayOfMonth)) {
          if (m.groupValues[2].isEmpty()) "; birthday today" else "; birthday that day"
        } else {
          "; next birthday in $toBirthday day" + (if (toBirthday == 1L) "" else "s") + " (${weekday(next)})"
        }
      return parts + (if (m.groupValues[2].isEmpty()) " today" else " on $on") + birthday
    }
    BORN_IN_YEAR.matchEntire(t)?.let { m ->
      val year = m.groupValues[1].toInt()
      if (year > today.year) throw Calculator.CalcException("$year is after this year")
      val age = today.year - year
      if (age == 0) return "under 1 year old (born this year)"
      return "$age this year (${today.year}), so ${age - 1} or $age today, depending on whether the birthday has passed"
    }
    UNTIL.matchEntire(t)?.let { m ->
      val target = date(m.groupValues[1])
      val days = ChronoUnit.DAYS.between(today, target)
      return when {
        days == 0L -> "it is today ($today)"
        days < 0 -> "${-days} ${dayWord(-days)} ago ($target was a ${weekday(target)})"
        else -> "$days ${dayWord(days)} from today ($today) to ${weekday(target)} $target" + weeks(days)
      }
    }
    WEEKDAY.matchEntire(t)?.let { m ->
      val target = date(m.groupValues[1].ifEmpty { m.groupValues[2] })
      val days = ChronoUnit.DAYS.between(today, target)
      val whenText = when {
        days == 0L -> "today"
        days == 1L -> "tomorrow"
        days == -1L -> "yesterday"
        days < 0 -> "${-days} days ago"
        else -> "$days days from today"
      }
      return "${weekday(target)} $target ($whenText)"
    }
    SINCE.matchEntire(t)?.let { m ->
      val from = date(m.groupValues[1])
      val days = ChronoUnit.DAYS.between(from, today)
      if (days < 0) return "${-days} ${dayWord(-days)} to go ($from is after today, $today)"
      return "$days ${dayWord(days)} from $from to today ($today)" + weeks(days)
    }
    return null
  }

  private fun weeks(days: Long): String =
    if (days < 14) "" else {
      val w = days / 7
      val d = days % 7
      " ($w weeks" + (if (d > 0) " and $d ${dayWord(d)}" else "") + ")"
    }

  private fun dayWord(n: Long) = if (n == 1L) "day" else "days"

  private fun weekday(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

  private fun date(s: String): LocalDate {
    val (y, m, d) = s.split('-').map { it.toInt() }
    return try {
      LocalDate.of(y, m, d)
    } catch (e: DateTimeException) {
      throw Calculator.CalcException("$s is not a real date")
    }
  }
}
