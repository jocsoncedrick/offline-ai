package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Distance, speed and time, which small models often get wrong: "how long to drive 140 km at
 * 120 km/h" (1 hour 10 minutes), "what speed to cover 300 km in 2.5 hours" (120 km/h) and "how far
 * in 3 hours at 80 km/h" (240 km). Miles and mph work too. Two of the three must be given and the
 * question must ask for the third, so a sentence that only mentions a speed is left alone.
 */
internal object Speed {
  private const val NUM = "(\\d+(?:\\.\\d+)?)"
  private val SPEED =
    Regex("$NUM\\s*(km/h|km/hr|kmh|kph|kmph|km an hour|km per hour|kilomet(?:re|er)s? (?:an|per) hour|mph|miles? (?:an|per) hour)")
  // "120 km" in "120 km/h" is a speed, not a distance.
  private val DISTANCE =
    Regex("$NUM\\s*(km|kms|kilomet(?:re|er)s?|mi|miles?)\\b(?!\\s*(?:/|an hour|per hour|ph))")
  private val HOURS = Regex("$NUM\\s*(?:hours?|hrs?|h)\\b(?:\\s*(?:and\\s*)?(\\d{1,2})\\s*(?:minutes?|mins?))?")
  private val MINUTES = Regex("(?<![\\d.])$NUM\\s*(?:minutes?|mins?)\\b")
  private val ASKS_TIME = Regex("\\b(?:how long|how much time|how many (?:hours|minutes)|travel time|driving time|journey time|time (?:to|it takes|needed))\\b")
  private val ASKS_SPEED = Regex("^(?:what(?:'s| is| was) )?(?:my |the )?(?:average )?speed\\b|\\bspeed (?:if|when|for)\\b|\\b(?:what speed|which speed|how fast|average speed|speed (?:do|did|would|should|needed|is needed|to)|km/h do|mph do)\\b")
  private val ASKS_DISTANCE = Regex("\\b(?:how far|what distance|how many (?:km|kilomet(?:re|er)s|miles))\\b")
  // The distance has to be one that is travelled: "drive 140 km", "a 140 km trip", "140 km away",
  // not "before the 80 km zone".
  private val TRAVELLED =
    Regex("(?:drive|driving|travel|travelling|traveling|go|going|walk|walking|run|running|cycle|cycling|ride|riding|fly|flying|cover|covering|do|did|drove|walked|ran|rode|flew|trip of|journey of|distance of|is|of|for)\\s+(?:a\\s+|the\\s+)?$NUM\\s*(?:km|kms|kilomet|mi)|$NUM\\s*(?:km|kms|kilomet(?:re|er)s?|mi|miles?)\\s+(?:drive|trip|journey|walk|run|ride|flight|away|distance|road trip)\\b")
  private val MC = MathContext(20, RoundingMode.HALF_EVEN)
  private val KM_PER_MILE = BigDecimal("1.609344")

  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    if (t.length > 160) return null
    val speed = SPEED.find(t)
    val distance = DISTANCE.find(t)?.takeIf { TRAVELLED.containsMatchIn(t) }
    val hours = hours(t)
    if (ASKS_TIME.containsMatchIn(t) && speed != null && distance != null && hours == null) {
      val km = km(distance).first
      val kmh = kmh(speed)
      if (kmh.signum() <= 0) throw Calculator.CalcException("The speed must be more than 0")
      val minutes = km.divide(kmh, MC).multiply(BigDecimal(60)).setScale(0, RoundingMode.HALF_UP).toInt()
      return "${length(minutes)} (${distance.value.trim()} at ${speed.value.trim()})"
    }
    if (ASKS_SPEED.containsMatchIn(t) && distance != null && hours != null && speed == null) {
      if (hours.signum() <= 0) throw Calculator.CalcException("The time must be more than 0")
      val (km, miles) = km(distance)
      val v = if (miles) km.divide(KM_PER_MILE, MC) else km
      val unit = if (miles) "mph" else "km/h"
      return "${show(v.divide(hours, MC))} $unit (${distance.value.trim()} in ${length(minutes(hours))})"
    }
    if (ASKS_DISTANCE.containsMatchIn(t) && speed != null && hours != null) {
      val mph = speed.groupValues[2].startsWith("m")
      val v = BigDecimal(speed.groupValues[1])
      return "${show(v.multiply(hours, MC))} ${if (mph) "miles" else "km"} (${length(minutes(hours))} at ${speed.value.trim()})"
    }
    return null
  }

  private fun hours(t: String): BigDecimal? {
    // A speed's "hour" ("120 km an hour") is not a length of time.
    val plain = SPEED.replace(t, " ")
    HOURS.find(plain)?.let { m ->
      val h = BigDecimal(m.groupValues[1])
      val extra = m.groupValues[2].toIntOrNull() ?: 0
      return h.add(BigDecimal(extra).divide(BigDecimal(60), MC))
    }
    MINUTES.find(plain)?.let { return BigDecimal(it.groupValues[1]).divide(BigDecimal(60), MC) }
    return null
  }

  private fun km(m: MatchResult): Pair<BigDecimal, Boolean> {
    val n = BigDecimal(m.groupValues[1])
    val miles = m.groupValues[2].startsWith("mi")
    return (if (miles) n.multiply(KM_PER_MILE, MC) else n) to miles
  }

  private fun kmh(m: MatchResult): BigDecimal {
    val n = BigDecimal(m.groupValues[1])
    return if (m.groupValues[2].startsWith("m")) n.multiply(KM_PER_MILE, MC) else n
  }

  private fun minutes(hours: BigDecimal): Int = hours.multiply(BigDecimal(60)).setScale(0, RoundingMode.HALF_UP).toInt()

  private fun length(total: Int): String {
    val h = total / 60
    val m = total % 60
    val parts = mutableListOf<String>()
    if (h > 0) parts += "$h hour" + if (h == 1) "" else "s"
    if (m > 0 || h == 0) parts += "$m minute" + if (m == 1) "" else "s"
    return parts.joinToString(" ")
  }

  private fun show(v: BigDecimal): String =
    v.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()
}
