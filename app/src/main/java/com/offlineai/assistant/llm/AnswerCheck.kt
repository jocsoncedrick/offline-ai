package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Compares the model's answer with the figure the app worked out itself. A small model sometimes
 * works the sum out again and gets it wrong, and the app then says what the calculator got.
 *
 * Times, dates, weekdays and lengths of time can be written many ways, so an answer only counts as
 * different when it gives another one of the same kind. A plain figure has to be there.
 */
object AnswerCheck {
  /** Whether [answer] gives something else than [result], a [WorkedOut.Result.result]. */
  fun differs(result: String, answer: String): Boolean {
    if (answer.isBlank()) return false
    val text = digitsForWords(latinDigits(answer))
    val part = WorkedOut.answerPart(result)
    return inWords(part, text)
      ?: age(result, text)
      ?: height(part, text)
      ?: pace(part, text)
      ?: clock(part, text)
      ?: date(result, part, text)
      ?: length(part, text)
      ?: figures(result, part, text)
  }

  /** An amount written out for a cheque: "Two hundred dirhams and fifty fils only". */
  private fun inWords(part: String, text: String): Boolean? {
    if (!part.first().isLetter() || !part.endsWith(" only")) return null
    // In Arabic the words are the model's own translation.
    if (ARABIC.containsMatchIn(text)) return false
    return plainWords(digitsForWords(part.removeSuffix(" only"))) !in plainWords(text)
  }

  private fun plainWords(text: String): String =
    text.lowercase().replace(Regex("[^a-z0-9]+"), " ").replace(Regex("\\band "), "").trim()

  /** "36 this year (2026), so 35 or 36 today": either will do. */
  private fun age(result: String, text: String): Boolean? {
    val m = Regex("\\bso (\\d+) or (\\d+) today").find(result) ?: return null
    return figuresIn(text).none { it == m.groupValues[1].toBigDecimal() || it == m.groupValues[2].toBigDecimal() }
  }

  /** "5 ft 10.9 in", which may also be written 5'11". */
  private fun height(part: String, text: String): Boolean? {
    val m = Regex("^(\\d+) ft ([\\d.]+) in$").find(part) ?: return null
    val want = m.groupValues[1].toInt() * 12 + m.groupValues[2].toDouble()
    val given =
      Regex("(?i)(?<![\\d.])(\\d)\\s*(?:'|’|′|ft|feet|foot|قدم|أقدام)[\\s,]*(?:and |و\\s*)?(\\d{1,2}(?:\\.\\d+)?)")
        .findAll(text)
        .map { it.groupValues[1].toInt() * 12 + it.groupValues[2].toDouble() }
        .toList()
    return if (given.isEmpty()) null else given.none { kotlin.math.abs(it - want) < 1 }
  }

  /** "5:12 per km", which may also be written "5 minutes 12 seconds". */
  private fun pace(part: String, text: String): Boolean? {
    val m = Regex("^(\\d+):(\\d\\d) per ").find(part) ?: return null
    val (minutes, seconds) = m.destructured
    if (Regex("(?<!\\d)0?$minutes:$seconds(?!\\d)").containsMatchIn(text)) return false
    return !Regex("(?<!\\d)$minutes\\D{1,16}0?${seconds.toInt()}(?!\\d)").containsMatchIn(text)
  }

  // ---- Times of day ----

  /** A time as minutes on a twelve-hour dial, with which half of the day it is in, if that is said. */
  private data class Clock(val dial: Int, val afternoon: Boolean?) {
    fun same(other: Clock): Boolean =
      dial == other.dial && (afternoon == null || other.afternoon == null || afternoon == other.afternoon)
  }

  private val HALF = "([ap])\\.?\\s?m\\b\\.?|(صباح|فجر|ص(?!\\p{L}))|(مساء|ظهر|عصر|م(?!\\p{L}))"
  private val WITH_MINUTES = Regex("(?i)(?<![\\d:.])(\\d{1,2}):(\\d{2})(?![\\d:])(?:\\s*(?:$HALF))?")
  private val WHOLE_HOUR = Regex("(?i)(?<![\\d:.])(\\d{1,2})\\s*(?:$HALF)")
  private val NOON = Regex("(?i)\\b(noon|midnight)\\b")

  private fun clocksIn(text: String): List<Clock> {
    val found = mutableListOf<Clock>()
    for (m in WITH_MINUTES.findAll(text)) {
      clock(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues.drop(3))?.let(found::add)
    }
    for (m in WHOLE_HOUR.findAll(text)) clock(m.groupValues[1].toInt(), 0, m.groupValues.drop(2))?.let(found::add)
    for (m in NOON.findAll(text)) found += Clock(0, m.value.equals("noon", true))
    return found
  }

  private fun clock(hour: Int, minute: Int, half: List<String>): Clock? {
    if (hour > 24 || minute > 59) return null
    val afternoon =
      when {
        hour in 13..23 -> true
        hour == 0 || hour == 24 -> false
        half[0].equals("p", true) || half[2].isNotEmpty() -> true
        half[0].equals("a", true) || half[1].isNotEmpty() -> false
        else -> null
      }
    return Clock(hour % 12 * 60 + minute, afternoon)
  }

  private fun clock(part: String, text: String): Boolean? {
    if (!WITH_MINUTES.containsMatchIn(part)) return null
    // "15:45 in Dubai is 11:45 in London" is about the second one.
    val wanted = clocksIn(if (" is " in part) part.substringAfterLast(" is ") else part).distinct()
    val given = clocksIn(text)
    if (wanted.isEmpty() || given.isEmpty()) return false
    // One of several times, such as only the sunset, can be all that was asked for.
    if (wanted.size > 1 && given.size == 1) return wanted.none { it.same(given[0]) }
    return wanted.any { want -> given.none { it.same(want) } }
  }

  // ---- Dates and weekdays ----

  private val ISO = Regex("(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)")
  private val WEEKDAYS =
    listOf(
      "monday|الاثنين|الإثنين",
      "tuesday|الثلاثاء",
      "wednesday|الأربعاء|الاربعاء",
      "thursday|الخميس",
      "friday|الجمعة",
      "saturday|السبت",
      "sunday|الأحد|الاحد",
    ).map { Regex("(?i)(?<!\\p{L})(?:$it)(?!\\p{L})") }
  private val MONTHS =
    listOf(
      "jan(?:uary)?|يناير",
      "feb(?:ruary)?|فبراير",
      "mar(?:ch)?|مارس",
      "apr(?:il)?|أبريل|ابريل|إبريل",
      "may|مايو",
      "june?|يونيو",
      "july?|يوليو",
      "aug(?:ust)?|أغسطس|اغسطس",
      "sept?(?:ember)?|سبتمبر",
      "oct(?:ober)?|أكتوبر|اكتوبر",
      "nov(?:ember)?|نوفمبر",
      "dec(?:ember)?|ديسمبر",
    )

  /** The dates in [text] as month and day. The year is often left out, so it isn't compared. */
  private fun datesIn(text: String): Set<Pair<Int, Int>> {
    val found = mutableSetOf<Pair<Int, Int>>()
    for (m in ISO.findAll(text)) found += m.groupValues[2].toInt() to m.groupValues[3].toInt()
    // 8/2/2027 is 8 February to some and August 2 to others, so either counts.
    for (m in Regex("(?<!\\d)(\\d{1,2})[/.](\\d{1,2})[/.]\\d{2,4}(?!\\d)").findAll(text)) {
      found += m.groupValues[1].toInt() to m.groupValues[2].toInt()
      found += m.groupValues[2].toInt() to m.groupValues[1].toInt()
    }
    MONTHS.forEachIndexed { i, name ->
      for (m in Regex("(?i)(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?(?:\\s+of)?\\s+(?:$name)(?!\\p{L})").findAll(text)) {
        found += i + 1 to m.groupValues[1].toInt()
      }
      for (m in Regex("(?i)(?<!\\p{L})(?:$name)\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?(?!\\d)").findAll(text)) {
        found += i + 1 to m.groupValues[1].toInt()
      }
    }
    return found
  }

  private fun weekdaysIn(text: String): Set<Int> = WEEKDAYS.indices.filter { WEEKDAYS[it].containsMatchIn(text) }.toSet()

  private fun date(result: String, part: String, text: String): Boolean? {
    val startsWithDate = ISO.matchAt(part, 0) != null
    val startsWithDay = WEEKDAYS.any { it.matchAt(part, 0) != null }
    if (!startsWithDate && !startsWithDay) return null
    val day = weekdaysIn(result).singleOrNull()
    val days = weekdaysIn(text)
    if (day != null && days.isNotEmpty() && day !in days) return true
    if (startsWithDay) return false
    val dates = datesIn(text)
    return dates.isNotEmpty() && datesIn(part).none { it in dates }
  }

  // ---- Lengths of time ----

  private const val HOUR = "(?:hours?|hrs?|h|ساعات|ساعة)"
  private const val MINUTE = "(?:minutes?|mins?|m|دقائق|دقيقة)"
  private const val WEEK = "(?:weeks?|أسابيع|أسبوع|اسبوع|أسبوعًا|أسبوعا)"
  private const val DAY = "(?:days?|أيام|يوم|يومًا|يوما)"
  private const val JOIN = "(?:\\s*,)?\\s*(?:and\\s+|و\\s*)?"
  private const val AMOUNT = "(\\d[\\d,]*(?:\\.\\d+)?)\\s*"

  /** Lengths of time in [text], counted in the [small] unit, [each] of which make one [big] one. */
  private fun lengthsIn(text: String, big: String, small: String, each: Int): List<Double> {
    val found = mutableListOf<Double>()
    val rest =
      Regex("(?i)(?<![\\d.:])$AMOUNT$big(?!\\p{L})(?:$JOIN$AMOUNT$small(?!\\p{L}))?").replace(text) { m ->
        found += amount(m.groupValues[1]) * each + (m.groupValues[2].takeIf { it.isNotEmpty() }?.let(::amount) ?: 0.0)
        " ; "
      }
    for (m in Regex("(?i)(?<![\\d.:])$AMOUNT$small(?!\\p{L})").findAll(rest)) found += amount(m.groupValues[1])
    return found
  }

  private fun amount(text: String): Double = text.replace(",", "").toDouble()

  private fun length(part: String, text: String): Boolean? {
    val spoken =
      text
        .replace(Regex("(?i)\\b(?:an?|one) hour"), "1 hour")
        .replace(Regex("ساعتين|ساعتان"), "2 ساعة")
        .replace(Regex("(?<!\\d)(?<!\\d\\s)(?<!\\p{L})ساعة(?: واحدة)?"), "1 ساعة")
        .replace(Regex("دقيقتين|دقيقتان"), "2 دقيقة")
        .replace(Regex("أسبوعين|أسبوعان"), "2 أسبوع")
        .replace(Regex("يومين|يومان"), "2 يوم")
    for ((big, small, each) in listOf(Triple(HOUR, MINUTE, 60), Triple(WEEK, DAY, 7))) {
      if (!Regex("(?i)^\\d+ (?:$big(?: (?:and )?\\d+ $small)?|$small)$").matches(part.substringBefore(","))) continue
      // Plain days are a plain figure: "45 days".
      if (each == 7 && !part.contains("week")) continue
      val want = lengthsIn(part.substringBefore(","), big, small, each).firstOrNull() ?: continue
      val given = lengthsIn(spoken, big, small, each)
      if (given.isEmpty()) break
      // 6.67 hours stands for 6 hours 40 minutes.
      return given.none { kotlin.math.abs(it - want) <= if (it % 1.0 == 0.0) 0.0 else 0.61 }
    }
    return null
  }

  // ---- Plain figures ----

  private val NUMBER = Regex("-?\\d[\\d,]*(?:\\.\\d+)?")

  private fun figuresIn(text: String): List<BigDecimal> = NUMBER.findAll(text).mapNotNull { number(it.value) }.toList()

  private fun figures(result: String, part: String, text: String): Boolean {
    val fraction = Regex("^(\\d+/\\d+)(?: \\(([\\d.]+)\\))?").find(result)
    if (fraction != null) {
      if (Regex("(?<!\\d)${fraction.groupValues[1]}(?!\\d)").containsMatchIn(text.replace(" ", ""))) return false
      val decimal = number(fraction.groupValues[2]) ?: return false
      if (Regex("(?i)half|third|quarter|fifth|sixth|eighth|نصف|ثلث|ربع|أرباع").containsMatchIn(text)) return false
      return !gives(text, decimal)
    }
    return wanted(part).any { !gives(text, it) }
  }

  /** The figures that make up the result, without the ones that only repeat the question. */
  private fun wanted(part: String): List<BigDecimal> {
    val from =
      when {
        // The better buy is a comparison, not a figure.
        part.startsWith("Cheapest") || part.startsWith("paying ") -> return emptyList()
        part.startsWith("Fuel for") && "costing " in part -> part.substringAfter("costing ")
        Regex(": -?\\d").containsMatchIn(part) -> part.substringAfterLast(": ")
        part.startsWith("up ") || part.startsWith("down ") || part.startsWith("Week ") -> part.substringAfter(' ')
        Regex("^\\p{L}[\\p{L} ]* is \\d+ hours? ").containsMatchIn(part) -> part.substringAfter(" is ")
        else -> part
      }
    val shares = Regex("^\\d[\\d.]*(?:, \\d[\\d.]*)* and \\d[\\d.]*$").matches(from)
    if (shares) return figuresIn(from).distinct()
    return listOfNotNull(NUMBER.matchAt(from, 0)?.let { number(it.value) })
  }

  private fun gives(text: String, want: BigDecimal): Boolean {
    val given = figuresIn(text)
    // A small number may well be written as a word, such as "twenty".
    if (given.isEmpty() && want.abs() <= SPELLED_OUT) return true
    return given.any { close(it, want) }
  }

  private val SPELLED_OUT = BigDecimal(20)

  /** Equal, or the same once rounded to the fewer decimal places of the two (33.33 and 33.333). */
  private fun close(a: BigDecimal, b: BigDecimal): Boolean {
    if (a.compareTo(b) == 0) return true
    val places = minOf(a.stripTrailingZeros().scale(), b.stripTrailingZeros().scale()).coerceAtLeast(0)
    if (a.setScale(places, RoundingMode.HALF_UP).compareTo(b.setScale(places, RoundingMode.HALF_UP)) != 0) return false
    // A whole number passes only when little was rounded away: 8 km for 8.0467, but not 1 bottle for 0.75.
    return places > 0 || (a - b).abs() <= b.abs() * BigDecimal("0.01")
  }

  private fun number(text: String): BigDecimal? = text.replace(",", "").toBigDecimalOrNull()

  // ---- Digits ----

  private val ARABIC = Regex("\\p{IsArabic}")

  private fun latinDigits(text: String): String =
    buildString {
      for (c in text) {
        append(
          when (c) {
            in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
            '\u066B' -> '.'
            '\u066C' -> ','
            // Minus signs and the narrow spaces some models put before "pm".
            '\u2212' -> '-'
            '\u00A0', '\u202F' -> ' '
            else -> c
          },
        )
      }
    }

  private val SMALL =
    listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
  private val SMALL_WORD = Regex("(?i)\\b(?:${SMALL.drop(1).joinToString("|")})\\b")

  /** "two each" as "2 each". */
  private fun digitsForWords(text: String): String =
    SMALL_WORD.replace(text) { SMALL.indexOf(it.value.lowercase()).toString() }
}
