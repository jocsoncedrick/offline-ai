package com.offlineai.assistant.llm

import java.time.DateTimeException
import java.time.LocalDate

/**
 * Turns dates written in words ("20 March 2027", "March 20, 2027", "the 5th of May", "20 مارس")
 * into YYYY-MM-DD, the form the calculator's date sums read. A date with no year is the next one
 * from today, so "days until March 20" in December means next March.
 */
object NaturalDates {
  private val MONTHS: Map<String, Int> =
    buildMap {
      val english =
        listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")
      english.forEachIndexed { i, m ->
        put(m, i + 1)
        if (m != "may") put(m.take(3), i + 1)
      }
      put("sept", 9)
      val arabic =
        listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
      arabic.forEachIndexed { i, m -> put(m, i + 1) }
      put("ابريل", 4)
      put("اغسطس", 8)
      put("اكتوبر", 10)
    }
  private val NAME = MONTHS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
  private const val ORD = "(?:st|nd|rd|th)?"
  private val DAY_FIRST =
    Regex("(?i)(?<![\\d\\p{L}])(\\d{1,2})$ORD\\s+(?:of\\s+)?($NAME)\\.?(?:,?\\s+(\\d{4}))?(?![\\p{L}\\d])")
  private val MONTH_FIRST =
    Regex("(?i)(?<![\\d\\p{L}])($NAME)\\.?\\s+(\\d{1,2})$ORD(?:,?\\s+(\\d{4}))?(?![\\p{L}\\d])")

  private class Found(val range: IntRange, val day: String, val month: String, val year: String)

  fun toIso(text: String, today: LocalDate = LocalDate.now()): String {
    val found =
      (DAY_FIRST.findAll(text).map { Found(it.range, it.groupValues[1], it.groupValues[2], it.groupValues[3]) } +
        MONTH_FIRST.findAll(text).map { Found(it.range, it.groupValues[2], it.groupValues[1], it.groupValues[3]) })
        .sortedBy { it.range.first }
    val picked = mutableListOf<Found>()
    for (f in found) if (picked.isEmpty() || picked.last().range.last < f.range.first) picked.add(f)
    // A date with no year comes after the one before it, so "between 21 December and 8 January"
    // is one stretch of days. The first one is the next from today, except that a range starting
    // in the last month is the one just gone ("21 December" on 22 December, in a range).
    var previous: LocalDate? = null
    val dates =
      picked.mapIndexed { i, f ->
        val laterYearless = picked.drop(i + 1).any { it.year.isEmpty() }
        val date = resolve(f, previous, today, laterYearless && previous == null)
        if (date != null) previous = date
        date
      }
    val out = StringBuilder(text)
    for (i in picked.indices.reversed()) {
      val date = dates[i] ?: continue
      out.replace(picked[i].range.first, picked[i].range.last + 1, date.toString())
    }
    return out.toString()
  }

  private fun resolve(f: Found, previous: LocalDate?, today: LocalDate, startsRange: Boolean): LocalDate? {
    val m = MONTHS[f.month.lowercase()] ?: return null
    val d = f.day.toIntOrNull() ?: return null
    return try {
      if (f.year.isNotEmpty()) return LocalDate.of(f.year.toInt(), m, d)
      val from = previous ?: today
      val sameYear = LocalDate.of(from.year, m, d)
      when {
        !sameYear.isBefore(from) -> sameYear
        startsRange && sameYear.isAfter(today.minusDays(31)) -> sameYear
        else -> LocalDate.of(from.year + 1, m, d)
      }
    } catch (e: DateTimeException) {
      null
    }
  }
}
