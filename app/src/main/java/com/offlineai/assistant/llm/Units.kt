package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Unit conversions for the calculator, such as "5 km to mi", "30 C to F", "2.5 kg in lb" or
 * "1,200 sq ft to m2". Lengths, areas, weights, volumes, speeds, temperatures and file sizes are
 * known, and so are tyre pressure (psi, bar, kPa), energy (kcal, kJ, kWh), power (hp, kW),
 * time (seconds to weeks), gold weights (tolas, troy ounces, carats), and fuel use ("8 L/100km to km/l", "30 mpg to l/100km"). US gallons, cups,
 * spoons, pints, fluid ounces and miles per gallon are used, and file sizes count in thousands
 * (1 GB = 1000 MB), as phones and shops show them.
 */
internal object Units {
  private val MC = MathContext(34, RoundingMode.HALF_EVEN)

  private enum class Kind { LENGTH, AREA, MASS, VOLUME, SPEED, TEMPERATURE, DATA, FUEL, PRESSURE, ENERGY, POWER, TIME }

  /**
   * How much of the kind's base unit (metre, kilogram, litre, metre per second, km per litre)
   * one unit is. Litres per 100 km go the other way round, so they are marked [perDistance].
   */
  private class Unit(val kind: Kind, val factor: BigDecimal, val perDistance: Boolean = false)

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
    add(Kind.AREA, d("1"), "m2", "m²", "sqm")
    add(Kind.AREA, d("1000000"), "km2", "km²")
    add(Kind.AREA, d("0.09290304"), "ft2", "ft²", "sqft")
    add(Kind.AREA, d("4046.8564224"), "acre", "acres")
    add(Kind.AREA, d("10000"), "ha", "hectare", "hectares")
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
    add(Kind.VOLUME, d("0.01478676478125"), "tbsp", "tablespoon", "tablespoons")
    add(Kind.VOLUME, d("0.00492892159375"), "tsp", "teaspoon", "teaspoons")
    add(Kind.VOLUME, d("0.0295735295625"), "floz")
    add(Kind.VOLUME, d("0.473176473"), "pt", "pint", "pints")
    add(Kind.VOLUME, d("0.946352946"), "qt", "quart", "quarts")
    add(Kind.MASS, d("6.35029318"), "st", "stone", "stones")
    // Gold is weighed in tolas (as in UAE gold shops), troy ounces and carats.
    add(Kind.MASS, d("0.0116638038"), "tola", "tolas", "tolah")
    add(Kind.MASS, d("0.0311034768"), "ozt")
    add(Kind.MASS, d("0.0002"), "ct", "carat", "carats")
    // Tyre pressure and weather.
    add(Kind.PRESSURE, d("1"), "pa", "pascal", "pascals")
    add(Kind.PRESSURE, d("1000"), "kpa")
    add(Kind.PRESSURE, d("100000"), "bar", "bars")
    add(Kind.PRESSURE, d("100"), "mbar", "hpa")
    add(Kind.PRESSURE, d("6894.757293168"), "psi")
    add(Kind.PRESSURE, d("101325"), "atm")
    // Food calories are kilocalories, so "cal" and "calories" mean kcal, as on food labels.
    add(Kind.ENERGY, d("1"), "j", "joule", "joules")
    add(Kind.ENERGY, d("1000"), "kj", "kilojoule", "kilojoules")
    add(Kind.ENERGY, d("4184"), "kcal", "cal", "calorie", "calories")
    add(Kind.ENERGY, d("3600000"), "kwh")
    add(Kind.ENERGY, d("3600"), "wh")
    add(Kind.POWER, d("1"), "w", "watt", "watts")
    add(Kind.POWER, d("1000"), "kw", "kilowatt", "kilowatts")
    add(Kind.POWER, d("745.69987158227022"), "hp", "horsepower", "bhp")
    add(Kind.TIME, d("1"), "s", "sec", "secs", "second", "seconds")
    add(Kind.TIME, d("60"), "min", "mins", "minute", "minutes")
    add(Kind.TIME, d("3600"), "h", "hr", "hrs", "hour", "hours")
    add(Kind.TIME, d("86400"), "day", "days")
    add(Kind.TIME, d("604800"), "week", "weeks", "wk", "wks")
    add(Kind.SPEED, d("1"), "m/s")
    add(Kind.SPEED, d("1000").divide(PER_HOUR, MC), "km/h", "kmh", "kph")
    add(Kind.SPEED, d("1609.344").divide(PER_HOUR, MC), "mph")
    add(Kind.SPEED, d("1852").divide(PER_HOUR, MC), "knot", "knots", "kn")
    add(Kind.FUEL, d("1"), "km/l", "kmpl", "kpl")
    add(Kind.FUEL, d("0.425143707430272"), "mpg")
    for (n in listOf("l/100km", "lp100km")) put(n, Unit(Kind.FUEL, d("100"), perDistance = true))
    add(Kind.DATA, d("1000"), "kb")
    add(Kind.DATA, d("1000000"), "mb")
    add(Kind.DATA, d("1000000000"), "gb")
    add(Kind.DATA, d("1000000000000"), "tb")
    for (n in listOf("c", "°c", "celsius")) put(n, Unit(Kind.TEMPERATURE, d("1")))
    for (n in listOf("f", "°f", "fahrenheit")) put(n, Unit(Kind.TEMPERATURE, d("2")))
    for (n in listOf("k", "kelvin")) put(n, Unit(Kind.TEMPERATURE, d("3")))
  }

  private val CONVERSION =
    Regex("^(.+?)\\s*([a-z°][a-z0-9°/²]*)\\s+(?:to|in|into|as)\\s+([a-z°][a-z0-9°/²]*)\\s*\\??$")

  /** Area and fuel-use names written in more than one word, as one word the table knows. */
  private val SPELLED_AREAS =
    listOf(
      Regex("\\b(square|sq\\.?) ?(feet|foot|ft)\\b\\.?") to "sqft",
      Regex("\\b(square|sq\\.?) ?(kilometres|kilometers|kilometre|kilometer|km)\\b") to "km2",
      Regex("\\b(square|sq\\.?) ?(metres|meters|metre|meter|m)\\b") to "sqm",
      Regex("\\b(?:l|litres|liters) ?(?:/|per) ?100 ?(?:km|kilometres|kilometers)\\b") to "l/100km",
      Regex("\\b(?:fl\\.? ?oz|fluid ounces?)\\b\\.?") to "floz",
      Regex("\\btroy ?(?:oz|ounces?)\\b\\.?") to "ozt",
      Regex("\\bkw ?h\\b|\\bkilowatt[ -]?hours?\\b") to "kwh",
      Regex("\\bkilocalories\\b|\\bkilocalorie\\b") to "kcal",
    )

  /** How an area is shown when it was asked for in words: "1 sq ft", not "1 sqft". */
  private val SHOWN = mapOf("ozt" to "troy oz", "kwh" to "kWh", "kcal" to "kcal", "floz" to "fl oz", "l/100km" to "L/100km", "sqft" to "sq ft", "sqm" to "m²", "km2" to "km²", "m2" to "m²", "ft2" to "sq ft")

  /**
   * If [text] asks for a conversion between two known units, returns the amount part, the
   * conversion to apply to it and the target unit as written. Otherwise null.
   */
  private val FEET_INCHES =
    Regex("^(\\d{1,2})\\s*(?:feet|foot|ft|')\\s*(?:and\\s*)?(\\d{1,2}(?:\\.\\d+)?)\\s*(?:inches|inch|in|\"|'')?(\\s+(?:in|to|into)\\s+.+)$")

  /** "how many minutes in 3.5 hours", "how many seconds are in a day". */
  private val HOW_MANY =
    Regex("^how many ([\\p{L}/0-9 ]{1,20}?) (?:are |is )?(?:in|make up|in a|in an) (?:(an?|one|\\d+(?:\\.\\d+)?) )?([\\p{L}/0-9 ]{1,20}?)\\??$")

  /** "how many liters is 5 gallons", "how many km is 10 miles". */
  private val HOW_MANY_IS =
    Regex("^how many ([\\p{L}/ ]{1,20}?) (?:is|are|make|makes|equals?|is there in|are there in) (\\d+(?:\\.\\d+)?) ?([\\p{L}/ ]{1,20}?)\\??$")

  fun parse(text: String): Triple<String, (BigDecimal) -> BigDecimal, String>? {
    val original = text.trim()
    val spelled = original.lowercase()
    val areas = SPELLED_AREAS.fold(spelled) { t, (words, name) -> t.replace(words, name) }
    // A height in feet and inches ("5 feet 8 inches", "5'8\"") is one length in inches.
    val lower =
      FEET_INCHES.matchEntire(areas)?.let { m ->
        val inches = BigDecimal(m.groupValues[1]).multiply(BigDecimal(12)).add(BigDecimal(m.groupValues[2]))
        "${inches.toPlainString()} inches${m.groupValues[3]}"
      } ?: HOW_MANY.matchEntire(areas)?.let { m ->
        val count = m.groupValues[2].let { if (it.isEmpty() || it == "a" || it == "an" || it == "one") "1" else it }
        "$count ${m.groupValues[3]} to ${m.groupValues[1]}"
      } ?: HOW_MANY_IS.matchEntire(areas)?.let { m ->
        "${m.groupValues[2]} ${m.groupValues[3]} to ${m.groupValues[1]}"
      } ?: areas
    val m = CONVERSION.matchEntire(lower) ?: return null
    val (amount, fromName, toName) = m.destructured
    val from = UNITS[fromName] ?: return null
    val to = UNITS[toName] ?: return null
    if (from.kind != to.kind) {
      throw Calculator.CalcException("Can't convert $fromName to $toName")
    }
    val convert: (BigDecimal) -> BigDecimal =
      if (from.kind == Kind.TEMPERATURE) {
        // One decimal place is as close as a thermometer reads, so 72 F is 22.2 C, not 22.2222.
        { v -> fromKelvin(toKelvin(v, fromName), toName).setScale(1, java.math.RoundingMode.HALF_UP).stripTrailingZeros() }
      } else if (from.perDistance || to.perDistance) {
        { v -> fromKmPerLitre(toKmPerLitre(v, from), to) }
      } else {
        { v -> v.multiply(from.factor, MC).divide(to.factor, MC) }
      }
    // Show the target unit as it was written ("F", not "f").
    val written =
      if (lower == spelled && lower.length == original.length) {
        original.substring(m.groups[3]!!.range)
      } else {
        SHOWN[toName] ?: toName
      }
    return Triple(amount, convert, written)
  }

  private fun toKmPerLitre(v: BigDecimal, unit: Unit): BigDecimal {
    if (!unit.perDistance) return v.multiply(unit.factor, MC)
    if (v.signum() <= 0) throw Calculator.CalcException("Fuel use must be more than 0")
    return unit.factor.divide(v, MC)
  }

  private fun fromKmPerLitre(kmPerLitre: BigDecimal, unit: Unit): BigDecimal {
    if (kmPerLitre.signum() <= 0) throw Calculator.CalcException("Fuel use must be more than 0")
    return if (unit.perDistance) unit.factor.divide(kmPerLitre, MC) else kmPerLitre.divide(unit.factor, MC)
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
