package com.offlineai.assistant.llm

import java.time.DateTimeException
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Locale

/**
 * Islamic (Hijri) dates for the calculator, from the Umm al-Qura calendar built into the phone:
 * "today in hijri", "2026-12-20 to hijri" and "1 Ramadan 1448 to gregorian". Where a month starts
 * with the sighting of the moon, the real date can differ by a day, and the answer says so.
 */
internal object Hijri {
  private val MONTHS =
    listOf(
      "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Awwal", "Jumada al-Thani",
      "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhu al-Qadah", "Dhu al-Hijjah",
    )

  /** Other spellings people write, in lower case without hyphens or apostrophes. */
  private val SPELLINGS: Map<String, Int> =
    buildMap {
      MONTHS.forEachIndexed { i, m -> put(simple(m), i + 1) }
      put("rabi i", 3); put("rabi ul awwal", 3); put("rabiul awwal", 3); put("rabi al awal", 3)
      put("rabi ii", 4); put("rabi ul thani", 4); put("rabi al akhir", 4); put("rabi ul akhir", 4)
      put("jumada i", 5); put("jumada ul awwal", 5); put("jumada al ula", 5)
      put("jumada ii", 6); put("jumada ul thani", 6); put("jumada al akhirah", 6)
      put("shaaban", 8); put("sha ban", 8); put("ramadhan", 9); put("ramzan", 9)
      put("dhul qadah", 11); put("dhu al qadah", 11); put("dhul qidah", 11); put("zul qadah", 11)
      put("dhul hijjah", 12); put("dhu al hijjah", 12); put("zul hijjah", 12); put("dhul hijja", 12)
    }

  private const val NOTE = "Umm al-Qura calendar; where months follow the moon sighting it can be a day off"
  private val TODAY = Regex("^(?:what is )?(?:the )?(?:today(?:'s)? (?:date )?(?:in|to) hijri|hijri date(?: today)?|hijri today|islamic date(?: today)?)\\??$")
  private val TO_HIJRI = Regex("^(?:hijri date (?:of|for) )?(\\d{4}-\\d{1,2}-\\d{1,2})(?: (?:in|to) (?:hijri|islamic)(?: date)?)?\\??$")
  private val FROM_NUMBERS = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2}) (?:hijri|ah)(?: (?:to|in) (?:gregorian|western)(?: date)?)?\\??$")
  private val FROM_WORDS = Regex("^(\\d{1,2}) ([a-z ]{3,20}?) (\\d{4})(?: ah| hijri)?(?: (?:to|in) (?:gregorian|western)(?: date)?)?\\??$")

  /** The answer if [text] asks for a Hijri date or converts one, or null if it does not. */
  fun evaluate(text: String, today: LocalDate = LocalDate.now()): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    if (TODAY.matches(t)) return toHijri(today)
    TO_HIJRI.matchEntire(t)?.let { m ->
      // A plain date with no "hijri" is a date sum's job, not this one.
      if (!t.contains("hijri") && !t.contains("islamic")) return null
      val (y, mo, d) = m.groupValues[1].split('-').map { it.toInt() }
      val date =
        try {
          LocalDate.of(y, mo, d)
        } catch (e: DateTimeException) {
          throw Calculator.CalcException("${m.groupValues[1]} is not a real date")
        }
      return toHijri(date)
    }
    FROM_NUMBERS.matchEntire(t)?.let { m ->
      return fromHijri(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }
    FROM_WORDS.matchEntire(t)?.let { m ->
      val month = SPELLINGS[simple(m.groupValues[2])] ?: return null
      return fromHijri(m.groupValues[3].toInt(), month, m.groupValues[1].toInt())
    }
    return null
  }

  private fun toHijri(date: LocalDate): String {
    val h =
      try {
        HijrahDate.from(date)
      } catch (e: DateTimeException) {
        throw Calculator.CalcException("$date is outside the Hijri calendar on this phone")
      }
    val day = h.get(ChronoField.DAY_OF_MONTH)
    val month = MONTHS[h.get(ChronoField.MONTH_OF_YEAR) - 1]
    val year = h.get(ChronoField.YEAR)
    return "$day $month $year AH, ${weekday(date)} ($NOTE)"
  }

  private fun fromHijri(year: Int, month: Int, day: Int): String {
    val date =
      try {
        LocalDate.from(HijrahDate.of(year, month, day))
      } catch (e: DateTimeException) {
        throw Calculator.CalcException("$day ${MONTHS.getOrElse(month - 1) { "month $month" }} $year AH is not a date on this phone's Hijri calendar")
      }
    return "$date, ${weekday(date)} ($NOTE)"
  }

  private fun weekday(date: LocalDate) = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

  private fun simple(s: String) = s.lowercase().replace(Regex("[-'’]"), " ").replace(Regex("\\s+"), " ").trim()
}
