package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Everyday sharing sums that small models often get wrong:
 * - a ratio split: "split 2400 in the ratio 3:5" gives "900 and 1500 (2400 in the ratio 3:5)";
 * - things shared out: "12 slices between 5 people" gives "2 each, 2 left over";
 * - a running pace: "10 km in 52 minutes, pace" gives "5:12 per km";
 * - a height in feet and inches: "180 cm in feet and inches" gives "5 ft 10.9 in".
 */
internal object Shares {
  private const val NUM = "(\\d+(?:\\.\\d+)?)"
  private val MC = MathContext(20, RoundingMode.HALF_EVEN)

  private val RATIO =
    Regex("(?i)\\b(?:split|share|divide|divided|shared|split up)\\s+(?:aed\\s*)?$NUM\\s*(?:aed|dhs?|dirhams?|usd|\\$)?\\b.*?\\bratio\\s+of\\s+|(?i)\\b(?:split|share|divide|divided|shared)\\s+(?:aed\\s*)?$NUM\\s*(?:aed|dhs?|dirhams?|usd)?\\b.*?\\b(?:in\\s+the\\s+|in\\s+a\\s+)?ratio\\s+")
  private val RATIO_PARTS = Regex("\\b(\\d+(?:\\.\\d+)?)\\s*:\\s*(\\d+(?:\\.\\d+)?)(?:\\s*:\\s*(\\d+(?:\\.\\d+)?))?(?:\\s*:\\s*(\\d+(?:\\.\\d+)?))?")

  private val SHARE_OUT =
    Regex("(?i)\\b(\\d+)\\s+([a-z]+(?:\\s+of\\s+[a-z]+)?)\\b.{0,30}?\\b(?:between|among|amongst|for|to|,)\\s+(\\d+)\\s+(?:people|persons|kids|children|friends|guests|students|players|of us)\\b")
  private val MEASURE = Regex("^(?:aed|dhs?|dirhams?|usd|dollars?|riyals?|euros?|pounds?|rupees?|pesos?|money|cash|km|kms|kg|kgs|kilos?|grams?|g|litres?|liters?|ml|metres?|meters?|m|hours?|hrs?|minutes?|mins?|days?|weeks?|months?|years?|percent)\\b")
  private val SHARE_ASK = Regex("(?i)\\b(?:how many each|each get|each person get|how many left|left over|leftover|remain)\\b")

  private val PACE =
    Regex("(?i)\\b(?:ran|run|running|jogged|walked|cycled|did)\\s+$NUM\\s*(km|kilometres?|kilometers?|mi|miles?)\\s+in\\s+(?:(\\d+)\\s*(?:hours?|hrs?|h)\\s*(?:and\\s+)?)?(?:(\\d+(?:\\.\\d+)?)\\s*(?:minutes?|mins?|m)\\b)?")
  private val PACE_ASK = Regex("(?i)\\bpace\\b|\\bper\\s+(?:km|kilometre|kilometer|mile)\\b")

  private val HEIGHT =
    Regex("(?i)\\b$NUM\\s*(?:cm|centimetres?|centimeters?)\\b.{0,40}?\\b(?:feet|ft)\\s+(?:and\\s+)?inches\\b|(?i)\\b$NUM\\s*(?:cm|centimetres?|centimeters?)\\b.{0,30}?\\bhow tall\\b.{0,20}\\b(?:feet|ft)\\b")

  private const val MONEY = "(?:aed\\s*|dhs?\\s*)?(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:aed|dhs?|dirhams?)?"
  private val MONTHLY = Regex("(?i)$MONEY\\s*(?:a|per|each|every|/)\\s*month\\b|(?i)\\bmonthly\\s+(?:is\\s+|of\\s+|at\\s+|for\\s+)?$MONEY")
  private val YEARLY = Regex("(?i)$MONEY\\s*(?:a|per|each|every|/)\\s*year\\b|(?i)\\b(?:yearly|annual(?:ly)?)\\s+(?:is\\s+|of\\s+|at\\s+|for\\s+)?$MONEY")
  private val PLAN_ASK = Regex("(?i)\\b(?:cheaper|better deal|better value|which (?:one|is|should)|how much (?:do i |would i |will i )?save|saves? more|worth it)\\b")

  fun evaluate(text: String): String? {
    val t = text.trim().replace(Regex("\\s+"), " ")
    if (t.length > 200) return null
    ratio(t)?.let { return it }
    pace(t)?.let { return it }
    height(t)?.let { return it }
    plans(t)?.let { return it }
    shareOut(t)?.let { return it }
    return null
  }

  private fun ratio(t: String): String? {
    val m = RATIO.find(t) ?: return null
    val total = BigDecimal((m.groups[1]?.value ?: m.groups[2]?.value) ?: return null)
    val p = RATIO_PARTS.find(t, m.range.last + 1) ?: return null
    val parts = p.groupValues.drop(1).filter { it.isNotEmpty() }.map { BigDecimal(it) }
    val sum = parts.fold(BigDecimal.ZERO, BigDecimal::add)
    if (sum.signum() <= 0) throw Calculator.CalcException("The ratio must add up to more than 0")
    val shares = parts.map { Calculator.format(total.multiply(it).divide(sum, MC).setScale(2, RoundingMode.HALF_UP)) }
    val joined = if (shares.size == 2) shares.joinToString(" and ") else shares.dropLast(1).joinToString(", ") + " and " + shares.last()
    return "$joined (${Calculator.format(total)} in the ratio ${parts.joinToString(":") { Calculator.format(it) }})"
  }

  /** "250 a month or 2500 a year, which is cheaper?" compares both over one year. */
  private fun plans(t: String): String? {
    if (!PLAN_ASK.containsMatchIn(t)) return null
    val m = MONTHLY.find(t) ?: return null
    val y = YEARLY.find(t) ?: return null
    fun amount(r: MatchResult): BigDecimal? = (r.groups[1]?.value ?: r.groups[2]?.value)?.replace(",", "")?.toBigDecimalOrNull()
    val month = amount(m) ?: return null
    val year = amount(y) ?: return null
    val monthsYear = month.multiply(BigDecimal(12))
    val diff = monthsYear.subtract(year)
    val shown = "${Calculator.format(month)} a month is ${Calculator.format(monthsYear)} a year"
    return when (diff.signum()) {
      0 -> "the same either way ($shown)"
      1 -> "paying yearly is cheaper by ${Calculator.format(diff)} a year ($shown, against ${Calculator.format(year)})"
      else -> "paying monthly is cheaper by ${Calculator.format(diff.negate())} a year ($shown, against ${Calculator.format(year)})"
    }
  }

  private fun shareOut(t: String): String? {
    if (!SHARE_ASK.containsMatchIn(t)) return null
    val m = SHARE_OUT.find(t) ?: return null
    val things = m.groupValues[1].toLong()
    val people = m.groupValues[3].toLong()
    if (people <= 0) throw Calculator.CalcException("There must be at least 1 person")
    val noun = m.groupValues[2].lowercase()
    // Money and measures split into fractions, so they are left to the bill and unit sums.
    if (MEASURE.containsMatchIn(noun)) return null
    val each = things / people
    val left = things % people
    return "$each each, $left left over ($things $noun between $people)"
  }

  private fun pace(t: String): String? {
    if (!PACE_ASK.containsMatchIn(t)) return null
    val m = PACE.find(t) ?: return null
    val hours = m.groupValues[3].toBigDecimalOrNull() ?: BigDecimal.ZERO
    val minutes = m.groupValues[4].toBigDecimalOrNull() ?: BigDecimal.ZERO
    val total = hours.multiply(BigDecimal(60)).add(minutes)
    val distance = BigDecimal(m.groupValues[1])
    if (total.signum() <= 0 || distance.signum() <= 0) return null
    val unit = if (m.groupValues[2].lowercase().startsWith("mi")) "mile" else "km"
    val secondsPer = total.multiply(BigDecimal(60)).divide(distance, MC).setScale(0, RoundingMode.HALF_UP).toLong()
    val speed = distance.multiply(BigDecimal(60)).divide(total, MC).setScale(2, RoundingMode.HALF_UP)
    val perHour = if (unit == "km") "km/h" else "mph"
    return "%d:%02d per %s (%s %s)".format(secondsPer / 60, secondsPer % 60, unit, Calculator.format(speed), perHour)
  }

  private fun height(t: String): String? {
    val m = HEIGHT.find(t) ?: return null
    val cm = BigDecimal((m.groups[1]?.value ?: m.groups[2]?.value) ?: return null)
    val inches = cm.divide(BigDecimal("2.54"), MC)
    var feet = inches.divide(BigDecimal(12), 0, RoundingMode.DOWN)
    var rest = inches.subtract(feet.multiply(BigDecimal(12))).setScale(1, RoundingMode.HALF_UP)
    if (rest.compareTo(BigDecimal(12)) >= 0) {
      feet = feet.add(BigDecimal.ONE)
      rest = BigDecimal.ZERO
    }
    return "${feet.toPlainString()} ft ${Calculator.format(rest)} in (${Calculator.format(cm)} cm)"
  }
}
