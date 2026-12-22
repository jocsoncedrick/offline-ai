package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Fuel for a drive, for the calculator: "fuel cost for 250 km at 8 l/100km and 2.95 per litre"
 * gives the litres and the cost. Fuel use can be L/100km, km/l or US mpg, the distance km or miles,
 * and "return" or "round trip" doubles the distance. With no price, only the litres are given.
 */
internal object Trip {
  private const val NUM = "([0-9][0-9,]*(?:\\.[0-9]+)?)"
  private val START =
    Regex("(?i)^\\s*(?:how much )?(?:fuel|petrol|gas|diesel|trip|drive|driving|journey)\\b.*?\\b(?:cost|costs|for|needed|need|use|price)\\b")
  private val DISTANCE = Regex("(?i)\\b$NUM\\s*(km|kms|kilometres?|kilometers?|mi|miles?)\\b")
  private val USE =
    Regex("(?i)\\b$NUM\\s*(l\\s*/\\s*100\\s*km|l\\s*per\\s*100\\s*km|litres?\\s*per\\s*100\\s*km|liters?\\s*per\\s*100\\s*km|km\\s*/\\s*l|km\\s*per\\s*(?:litre|liter|l)|kmpl|kpl|mpg)")
  private val PRICE =
    Regex("(?i)(?:\\b(?:aed|dhs?)\\s*)?$NUM\\s*(?:aed|dhs?|dirhams?)?\\s*(?:per|a|/|for each)\\s*(?:litre|liter|ltr|l)\\b")
  private val PRICE_WORD = Regex("(?i)\\b(?:fuel|petrol|price)\\s+(?:is|at|of|=)?\\s*(?:aed|dhs?)?\\s*$NUM\\b")
  private val RETURN = Regex("(?i)\\b(?:return|round[- ]trip|both ways|there and back)\\b")
  private val MC = MathContext(20, RoundingMode.HALF_EVEN)
  private val KM_PER_MILE = BigDecimal("1.609344")
  private val KMPL_PER_MPG = BigDecimal("0.425143707430272")

  fun evaluate(text: String): String? {
    if (!START.containsMatchIn(text)) return null
    val use = USE.find(text) ?: return null
    // The "100 km" inside "8 L/100km" is not the distance.
    val d = DISTANCE.findAll(text).firstOrNull { it.range.first > use.range.last || it.range.last < use.range.first } ?: return null
    var km = number(d.groupValues[1]) ?: return null
    if (d.groupValues[2].lowercase().startsWith("mi")) km = km.multiply(KM_PER_MILE, MC)
    val twice = RETURN.containsMatchIn(text)
    if (twice) km = km.multiply(BigDecimal(2))
    val amount = number(use.groupValues[1]) ?: return null
    if (amount.signum() <= 0 || km.signum() <= 0) throw Calculator.CalcException("The distance and fuel use must be more than 0")
    val kind = use.groupValues[2].lowercase().replace(" ", "")
    val litresPer100 =
      when {
        kind.contains("100") -> amount
        kind == "mpg" -> BigDecimal(100).divide(amount.multiply(KMPL_PER_MPG, MC), MC)
        else -> BigDecimal(100).divide(amount, MC)
      }
    val litres = km.multiply(litresPer100, MC).divide(BigDecimal(100), MC)
    val price =
      (PRICE.findAll(text).firstOrNull { it.range.first > use.range.last || it.range.last < use.range.first }
          ?: PRICE_WORD.find(text))
        ?.groupValues?.get(1)?.let { number(it) }
    val what = "${show(km, 0)} km${if (twice) " there and back" else ""} at ${show(litresPer100, 1)} L/100km"
    val base = "Fuel for $what: ${show(litres, 1)} litres"
    return if (price == null) base
    else "$base, costing ${show(litres.multiply(price, MC), 2)} at ${price.toPlainString()} per litre"
  }

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  /** Rounded to [places]; a whole number of litres or L/100km drops its ".0". */
  private fun show(v: BigDecimal, places: Int): String {
    val text = v.setScale(places, RoundingMode.HALF_UP).toPlainString()
    return if (places == 1 && text.endsWith(".0")) text.dropLast(2) else text
  }
}
