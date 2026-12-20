package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.DateTimeException
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

/**
 * End-of-service gratuity for a private-sector job in the UAE (Federal Decree-Law 33 of 2021,
 * Article 51): nothing before one full year, then 21 days of the last basic salary for each of
 * the first five years and 30 days for each year after, with part years counted, up to two
 * years' basic salary in all. A day's pay is taken as the monthly basic salary divided by 30,
 * as most UAE guides do. Examples: "gratuity on 10000 AED basic for 3 years 4 months" and
 * "end of service for basic 8,500 from 2019-03-01 to 2026-12-20" (or "since 2019-03-01").
 */
internal object Gratuity {
  private const val DATE = "(\\d{4}-\\d{1,2}-\\d{1,2})"
  private val TRIGGER = Regex("\\b(gratuity|end[- ]of[- ]service)\\b")
  private val FROM_TO = Regex("(?:from|between|started(?: on)?|joined(?: on)?) $DATE (?:to|until|till|and) $DATE")
  private val SINCE = Regex("(?:since|from|started(?: on)?|joined(?: on)?) $DATE")
  private val YEARS = Regex("(\\d+(?:\\.\\d+)?) ?(?:years?|yrs?)\\b")
  private val MONTHS = Regex("(\\d+) ?(?:months?|mos?)\\b")
  private val DAYS = Regex("(\\d+) ?days?\\b")
  private val UNPAID = Regex("(\\d+) ?(?:days? )?(?:of )?unpaid(?: leave)?(?: days?)?")
  private val AMOUNT = Regex("(?<![\\d-])(\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.(\\d+))?(?![\\d-])")
  private val CURRENCY = Regex("\\b(aed|dhs?|dirhams?)\\b")
  private val MC = MathContext(34, RoundingMode.HALF_EVEN)

  fun evaluate(text: String, today: LocalDate = LocalDate.now()): String? {
    var t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    if (!TRIGGER.containsMatchIn(t)) return null

    // Days of unpaid leave do not count as service.
    var unpaid = 0L
    UNPAID.find(t)?.let {
      unpaid = it.groupValues[1].toLong()
      t = t.removeRange(it.range)
    }

    // Length of service: two dates, a start date (to today), or years, months and days.
    val start: LocalDate?
    val end: LocalDate
    var years = BigDecimal.ZERO
    var months = 0
    var days = 0
    val between = FROM_TO.find(t)
    val since = if (between == null) SINCE.find(t) else null
    when {
      between != null -> {
        start = date(between.groupValues[1])
        end = date(between.groupValues[2])
        t = t.removeRange(between.range)
      }
      since != null -> {
        start = date(since.groupValues[1])
        end = today
        t = t.removeRange(since.range)
      }
      else -> {
        start = null
        end = today
        YEARS.find(t)?.let {
          years = BigDecimal(it.groupValues[1])
          t = t.removeRange(it.range)
        }
        MONTHS.find(t)?.let {
          months = it.groupValues[1].toInt()
          t = t.removeRange(it.range)
        }
        DAYS.find(t)?.let {
          days = it.groupValues[1].toInt()
          t = t.removeRange(it.range)
        }
        if (years.signum() == 0 && months == 0 && days == 0) return null
      }
    }

    // What is left holds the basic salary: the largest number, as "30 days" and dates are gone.
    val basic =
      AMOUNT.findAll(t)
        .mapNotNull { m ->
          val whole = m.groupValues[1].replace(",", "")
          BigDecimal(if (m.groupValues[2].isEmpty()) whole else whole + "." + m.groupValues[2])
        }
        .maxOrNull() ?: return null
    if (basic.signum() <= 0) throw Calculator.CalcException("The gratuity needs a basic salary above 0")
    val unit = if (CURRENCY.containsMatchIn(text.lowercase())) " AED" else ""

    // Service in years, counting part years.
    val serviceYears: BigDecimal
    val serviceText: String
    if (start != null) {
      if (end.isBefore(start)) throw Calculator.CalcException("The last day is before the first day")
      // Whole years by the calendar (so a leap day does not add to them), then the days left.
      val after = end.plusDays(1)
      val whole = Period.between(start, after).years
      val rest = ChronoUnit.DAYS.between(start.plusYears(whole.toLong()), after) - unpaid
      serviceYears = BigDecimal(whole) + BigDecimal(rest).divide(BigDecimal(365), MC)
      if (serviceYears.signum() < 0) throw Calculator.CalcException("There are more unpaid days than days of service")
      serviceText = describe(Period.between(start, after.minusDays(unpaid))) +
        " ($start to $end" + (if (unpaid > 0) ", less $unpaid unpaid days)" else ")")
    } else {
      val total = years.multiply(BigDecimal(365), MC) + BigDecimal(months).multiply(BigDecimal("30.4166666666666667"), MC) +
        BigDecimal(days) - BigDecimal(unpaid)
      if (total.signum() < 0) throw Calculator.CalcException("There are more unpaid days than days of service")
      serviceYears = total.divide(BigDecimal(365), MC)
      serviceText = listOf(
        years.stripTrailingZeros().toPlainString() to "year",
        months.toString() to "month",
        days.toString() to "day",
      ).filter { BigDecimal(it.first).signum() > 0 }
        .joinToString(" ") { (n, w) -> "$n $w" + if (n == "1") "" else "s" } +
        if (unpaid > 0) " less $unpaid unpaid days" else ""
    }

    val salary = "on a basic salary of ${money(basic)}$unit a month"
    if (serviceYears < BigDecimal.ONE) {
      return "No gratuity for $serviceText $salary: it starts after 1 full year of service"
    }
    val day = basic.divide(BigDecimal(30), MC)
    val firstYears = serviceYears.min(BigDecimal(5))
    val laterYears = (serviceYears - BigDecimal(5)).max(BigDecimal.ZERO)
    val earned = day.multiply(BigDecimal(21) * firstYears, MC) + day.multiply(BigDecimal(30) * laterYears, MC)
    val cap = basic * BigDecimal(24)
    val capped = earned > cap
    val amount = earned.min(cap)
    val how =
      buildString {
        append(if (laterYears.signum() > 0) "21 days a year for the first 5 years, 30 days a year after that" else "21 days a year")
        append(", at ${money(day)}$unit a day, which is the basic salary divided by 30")
        if (capped) append("; capped at 2 years' basic salary")
      }
    return "Gratuity for $serviceText $salary: ${money(amount)}$unit ($how). " +
      "An estimate under UAE private-sector rules: allowances do not count, " +
      "and UAE nationals get a pension instead"
  }

  private fun describe(p: Period): String =
    listOf(p.years to "year", p.months to "month", p.days to "day")
      .filter { it.first > 0 }
      .joinToString(" ") { (n, w) -> "$n $w" + if (n == 1) "" else "s" }
      .ifEmpty { "0 days" }

  private fun money(v: BigDecimal): String = v.setScale(2, RoundingMode.HALF_UP).toPlainString()

  private fun date(s: String): LocalDate =
    try {
      val (y, m, d) = s.split("-").map { it.toInt() }
      LocalDate.of(y, m, d)
    } catch (e: DateTimeException) {
      throw Calculator.CalcException("$s is not a real date")
    }
}
