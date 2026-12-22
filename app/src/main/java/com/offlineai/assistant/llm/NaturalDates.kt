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

  fun toIso(text: String, today: LocalDate = LocalDate.now()): String {
    var t = DAY_FIRST.replace(text) { m -> iso(m.groupValues[1], m.groupValues[2], m.groupValues[3], today) ?: m.value }
    t = MONTH_FIRST.replace(t) { m -> iso(m.groupValues[2], m.groupValues[1], m.groupValues[3], today) ?: m.value }
    return t
  }

  private fun iso(day: String, month: String, year: String, today: LocalDate): String? {
    val m = MONTHS[month.lowercase()] ?: return null
    val d = day.toIntOrNull() ?: return null
    return try {
      if (year.isNotEmpty()) {
        LocalDate.of(year.toInt(), m, d).toString()
      } else {
        val thisYear = LocalDate.of(today.year, m, d)
        (if (thisYear.isBefore(today)) LocalDate.of(today.year + 1, m, d) else thisYear).toString()
      }
    } catch (e: DateTimeException) {
      null
    }
  }
}
