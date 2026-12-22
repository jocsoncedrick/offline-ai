package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Clock times and lengths of time, which small models often add up wrong: "hours between 9:15 am
 * and 5:40 pm" gives "8 hours 25 minutes (8.42 hours)", "2 hours 45 minutes + 1 hour 30 minutes"
 * gives "4 hours 15 minutes", and "9:15 am + 3 hours 50 minutes" gives "1:05 pm". A clock time
 * needs a colon or am/pm, so "between 9 and 5" is left alone. An end time before the start time
 * is taken to be the next day (a night shift). "Every 8 hours from 7 am" lists the times in a day:
 * "7:00 am, 3:00 pm and 11:00 pm".
 */
internal object Durations {
  private const val TIME = "(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?"
  private const val DUR =
    "((?:\\d{1,4}(?:\\.\\d+)?)\\s*(?:hours?|hrs?|h)(?:\\s*(?:and\\s*)?\\d{1,4}\\s*(?:minutes?|mins?|m))?|\\d{1,5}\\s*(?:minutes?|mins?|m))"
  private val BETWEEN =
    Regex("^(?:how (?:long|many hours|many minutes)(?: is it| are there)? |(?:the )?(?:time|hours|minutes|duration) )?(?:between|from) $TIME (?:and|to|until|till) $TIME\\??$")
  private val SUM = Regex("^(?:what is )?$DUR((?:\\s*(?:\\+|plus|-|minus)\\s*$DUR)+)\\??$")
  private val TERM = Regex("(\\+|plus|-|minus)\\s*$DUR")
  private val TIME_PLUS = Regex("^(?:what time (?:is it|will it be|was it) )?$TIME\\s*(\\+|plus|-|minus)\\s*$DUR\\??$")
  private val DUR_FROM = Regex("^(?:what time is it |what time will it be |what time was it )?$DUR (after|from|before) $TIME\\??$")

  // "how long until 5:30 pm" counts from the phone's clock; the time needs a colon or am/pm.
  private val UNTIL =
    Regex("^how (?:long|many hours|many minutes|much time)(?: is it| is there| are there| left)? (?:until|till|to|before) $TIME(?: today| tonight)?\\??$")

  // "every 8 hours starting at 7 am", "from 7 am every 8 hours". Every 2 to 12 hours, so the list stays short.
  private val EVERY = Regex("^every (\\d{1,2}) hours?,? (?:starting |beginning |from )?(?:at |from )?$TIME(?:[,.;]? .*)?\\??$")
  private val FROM_EVERY = Regex("^(?:starting |beginning )?(?:at |from )$TIME,? every (\\d{1,2}) hours?(?:[,.;]? .*)?\\??$")

  fun evaluate(text: String, now: java.time.LocalTime = java.time.LocalTime.now()): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    EVERY.matchEntire(t)?.let { m ->
      val g = m.groupValues
      every(g[1].toInt(), clock(g[2], g[3], g[4]) ?: return null, g[4].isEmpty())?.let { return it }
    }
    FROM_EVERY.matchEntire(t)?.let { m ->
      val g = m.groupValues
      every(g[4].toInt(), clock(g[1], g[2], g[3]) ?: return null, g[3].isEmpty())?.let { return it }
    }
    UNTIL.matchEntire(t)?.let { m ->
      val g = m.groupValues
      if (g[2].isEmpty() && g[3].isEmpty()) return null
      val end = clock(g[1], g[2], g[3]) ?: return null
      var minutes = end - (now.hour * 60 + now.minute)
      if (minutes < 0) minutes += 24 * 60
      val from = " from now (" + at(now.hour * 60 + now.minute, g[3].isEmpty()) + ")"
      if (askedMinutes(t) && minutes >= 60) return "$minutes minutes (" + length(minutes) + ")" + from
      return length(minutes) + from
    }
    BETWEEN.matchEntire(t)?.let { m ->
      val g = m.groupValues
      val start = clock(g[1], g[2], g[3]) ?: return null
      val end = clock(g[4], g[5], g[6]) ?: return null
      var minutes = end - start
      val overnight = minutes < 0
      if (overnight) minutes += 24 * 60
      val past = if (overnight) ", running past midnight" else ""
      // "How many minutes from 9:45 am to 2:10 pm?" wants minutes first: "265 minutes (4 hours 25 minutes)".
      if (askedMinutes(t) && minutes >= 60) return "$minutes minutes (" + length(minutes) + ")" + past
      return length(minutes) + decimal(minutes) + past
    }
    SUM.matchEntire(t)?.let { m ->
      var total = minutes(m.groupValues[1]) ?: return null
      for (term in TERM.findAll(m.groupValues[2])) {
        val n = minutes(term.groupValues[2]) ?: return null
        total += if (term.groupValues[1] == "+" || term.groupValues[1] == "plus") n else -n
      }
      val sign = if (total < 0) "minus " else ""
      return sign + length(kotlin.math.abs(total)) + decimal(kotlin.math.abs(total))
    }
    TIME_PLUS.matchEntire(t)?.let { m ->
      val g = m.groupValues
      val start = clock(g[1], g[2], g[3]) ?: return null
      val n = minutes(g[5]) ?: return null
      val plus = g[4] == "+" || g[4] == "plus"
      return at(start + if (plus) n else -n, g[3].isEmpty())
    }
    DUR_FROM.matchEntire(t)?.let { m ->
      val g = m.groupValues
      val n = minutes(g[1]) ?: return null
      val start = clock(g[3], g[4], g[5]) ?: return null
      return at(start + if (g[2] == "before") -n else n, g[5].isEmpty())
    }
    return null
  }

  /** The times in one day, every [hours] hours from [start]: "7:00 am, 3:00 pm and 11:00 pm (every 8 hours, 3 times a day)". */
  private fun every(hours: Int, start: Int, twentyFour: Boolean): String? {
    if (hours !in 2..12) return null
    val count = (24 + hours - 1) / hours
    val times = (0 until count).map { at(Math.floorMod(start + it * hours * 60, 24 * 60), twentyFour) }
    val list = if (times.size == 1) times[0] else times.dropLast(1).joinToString(", ") + " and " + times.last()
    val repeats = if (24 % hours == 0) ", then ${times[0]} again" else ""
    return "$list$repeats (every $hours hours, $count times a day)"
  }

  /** Minutes after midnight, or null when it is not a clock time. */
  private fun clock(h: String, m: String, ampm: String): Int? {
    if (m.isEmpty() && ampm.isEmpty()) return null
    var hour = h.toInt()
    val minute = if (m.isEmpty()) 0 else m.toInt()
    if (minute > 59) return null
    val half = ampm.replace(".", "")
    if (half.isNotEmpty()) {
      if (hour !in 1..12) return null
      hour %= 12
      if (half == "pm") hour += 12
    } else if (hour > 23) {
      return null
    }
    return hour * 60 + minute
  }

  private fun minutes(s: String): Int? {
    val h = Regex("(\\d{1,4}(?:\\.\\d+)?)\\s*(?:hours?|hrs?|h)").find(s)?.groupValues?.get(1)
    val rest = if (h == null) s else s.substringAfter(Regex("(?:hours?|hrs?|h)").find(s)!!.value)
    val m = Regex("(\\d{1,5})\\s*(?:minutes?|mins?|m)").find(rest)?.groupValues?.get(1)
    if (h == null && m == null) return null
    val fromHours = h?.let { BigDecimal(it).multiply(BigDecimal(60)).setScale(0, RoundingMode.HALF_UP).toInt() } ?: 0
    return fromHours + (m?.toInt() ?: 0)
  }

  private fun askedMinutes(t: String) = t.startsWith("how many minutes") || t.startsWith("minutes ")

  private fun length(total: Int): String {
    val h = total / 60
    val m = total % 60
    val parts = mutableListOf<String>()
    if (h > 0) parts += "$h hour" + if (h == 1) "" else "s"
    if (m > 0 || h == 0) parts += "$m minute" + if (m == 1) "" else "s"
    return parts.joinToString(" ")
  }

  /** The length in hours with decimals, as a timesheet wants it; nothing for whole hours. */
  private fun decimal(total: Int): String =
    if (total % 60 == 0 || total < 60) "" else
      " (" + BigDecimal(total).divide(BigDecimal(60), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " hours)"

  /** A clock time, in the same style the question used (am/pm or 24-hour). */
  private fun at(minutes: Int, twentyFour: Boolean): String {
    val days = Math.floorDiv(minutes, 24 * 60)
    val m = Math.floorMod(minutes, 24 * 60)
    val h = m / 60
    val mm = (m % 60).toString().padStart(2, '0')
    val clock =
      if (twentyFour) "${h.toString().padStart(2, '0')}:$mm"
      else "${if (h % 12 == 0) 12 else h % 12}:$mm ${if (h < 12) "am" else "pm"}"
    return clock + when {
      days == 1 -> " the next day"
      days > 1 -> " $days days later"
      days == -1 -> " the day before"
      days < -1 -> " ${-days} days before"
      else -> ""
    }
  }
}
