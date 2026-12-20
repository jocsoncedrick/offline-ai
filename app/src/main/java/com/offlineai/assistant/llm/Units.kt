package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Unit conversions for the calculator, such as "5 km to mi", "30 C to F" or "2.5 kg in lb".
 * Lengths, weights, volumes, speeds and temperatures are known. US gallons and cups are used.
 */
internal object Units {
  private val MC = MathContext(34, RoundingMode.HALF_EVEN)

  private enum class Kind { LENGTH, MASS, VOLUME, SPEED, TEMPERATURE }

  /** How much of the kind's base unit (metre, kilogram, litre, metre per second) one unit is. */
  private class Unit(val kind: Kind, val factor: BigDecimal)

  private fun d(s: String) = BigDecimal(s)

  private val PER_HOUR = d("3600")

  private val UNITS: Map<String, Unit> = buildMap {
    fun add(kind: Kind, factor: BigDecimal, vararg names: String) {
      for (n in names) put(n, Unit(kind, factor))
    }
    add(Kind.LENGTH, d("0.001"), "mm", "millimetre", "millimetres", "millimeter", "millimeters")
    add(Kind.LENGTH, d("0.01"), "cm", "centimetre", "centimetres", "centimeter", "centimeters")
    add(Kind.LENGTH, d("1"), "m", "metre", "metres", "meter", "meters")
    add(Kind.LENGTH, d("1000"), "km", "kilometre", "kilometres", "kilometer", "kilometers")
    add(Kind.LENGTH, d("0.0254"), "in", "inch", "inches")
    add(Kind.LENGTH, d("0.3048"), "ft", "foot", "feet")
    add(Kind.LENGTH, d("0.9144"), "yd", "yard", "yards")
    add(Kind.LENGTH, d("1609.344"), "mi", "mile", "miles")
    add(Kind.MASS, d("0.000001"), "mg", "milligram", "milligrams")
    add(Kind.MASS, d("0.001"), "g", "gram", "grams")
    add(Kind.MASS, d("1"), "kg", "kilo", "kilos", "kilogram", "kilograms")
    add(Kind.MASS, d("1000"), "t", "tonne", "tonnes")
    add(Kind.MASS, d("0.45359237"), "lb", "lbs", "pound", "pounds")
    add(Kind.MASS, d("0.028349523125"), "oz", "ounce", "ounces")
    add(Kind.VOLUME, d("0.001"), "ml", "millilitre", "millilitres", "milliliter", "milliliters")
    add(Kind.VOLUME, d("1"), "l", "litre", "litres", "liter", "liters")
    add(Kind.VOLUME, d("3.785411784"), "gal", "gallon", "gallons")
    add(Kind.VOLUME, d("0.2365882365"), "cup", "cups")
    add(Kind.SPEED, d("1"), "m/s")
    add(Kind.SPEED, d("1000").divide(PER_HOUR, MC), "km/h", "kmh", "kph")
    add(Kind.SPEED, d("1609.344").divide(PER_HOUR, MC), "mph")
    add(Kind.SPEED, d("1852").divide(PER_HOUR, MC), "knot", "knots", "kn")
    for (n in listOf("c", "°c", "celsius")) put(n, Unit(Kind.TEMPERATURE, d("1")))
    for (n in listOf("f", "°f", "fahrenheit")) put(n, Unit(Kind.TEMPERATURE, d("2")))
    for (n in listOf("k", "kelvin")) put(n, Unit(Kind.TEMPERATURE, d("3")))
  }

  private val CONVERSION =
    Regex("^(.+?)\\s*([a-z°][a-z°/]*)\\s+(?:to|in|into|as)\\s+([a-z°][a-z°/]*)\\s*\\??$")

  /**
   * If [text] asks for a conversion between two known units, returns the amount part, the
   * conversion to apply to it and the target unit as written. Otherwise null.
   */
  fun parse(text: String): Triple<String, (BigDecimal) -> BigDecimal, String>? {
    val original = text.trim()
    val lower = original.lowercase()
    val m = CONVERSION.matchEntire(lower) ?: return null
    val (amount, fromName, toName) = m.destructured
    val from = UNITS[fromName] ?: return null
    val to = UNITS[toName] ?: return null
    if (from.kind != to.kind) {
      throw Calculator.CalcException("Can't convert $fromName to $toName")
    }
    val convert: (BigDecimal) -> BigDecimal =
      if (from.kind == Kind.TEMPERATURE) {
        { v -> fromKelvin(toKelvin(v, fromName), toName) }
      } else {
        { v -> v.multiply(from.factor, MC).divide(to.factor, MC) }
      }
    // Show the target unit as it was written ("F", not "f").
    val written = if (lower.length == original.length) original.substring(m.groups[3]!!.range) else toName
    return Triple(amount, convert, written)
  }

  private val K0 = d("273.15")
  private val NINE_FIFTHS = d("1.8")
  private val F0 = d("32")

  private fun toKelvin(v: BigDecimal, unit: String): BigDecimal =
    when (UNITS.getValue(unit).factor.toInt()) {
      1 -> v.add(K0)
      2 -> v.subtract(F0).divide(NINE_FIFTHS, MC).add(K0)
      else -> v
    }

  private fun fromKelvin(k: BigDecimal, unit: String): BigDecimal =
    when (UNITS.getValue(unit).factor.toInt()) {
      1 -> k.subtract(K0)
      2 -> k.subtract(K0).multiply(NINE_FIFTHS).add(F0)
      else -> k
    }
}
