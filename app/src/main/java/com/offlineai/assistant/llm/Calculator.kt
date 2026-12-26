package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * A small, exact calculator. The AI model hands arithmetic to this code instead of
 * working numbers out itself, because language models make arithmetic mistakes.
 *
 * Supports + - * / ^ and %, brackets, decimals, percentages ("15%"), factorials ("5!"),
 * the constants pi and e, and functions such as sqrt(), abs(), round(), min(), max().
 * Arabic-Indic and Persian digits work too ("٢٥ + ١٠"), and so do unit conversions such as
 * "5 km to mi" or "30 C to F" (see [Units]), date sums such as "2026-12-20 + 90 days"
 * (see [Dates]), world times such as "time in London" (see [Clocks]), Hijri dates such as
 * "2026-12-20 to hijri" (see [Hijri]), VAT sums such as "200 with VAT" (see [Vat]), bill
 * splits such as "split 450 between 4" (see [Bill]), percentage questions such as
 * "percent change from 80 to 100" (see [Percents]) and loan payments such as "monthly payment
 * on 100000 at 4% for 5 years" (see [Loan]). Ages and "days until" a date count from today's
 * date on the phone (see [Ages]). Sunrise, sunset and the Qibla direction for a city are worked
 * out on the phone too (see [Sun]), and so is a UAE end-of-service gratuity (see [Gratuity]).
 * Savings and investments that earn interest are worked out by [Growth], and shop prices are
 * compared per kg, litre or piece by [Prices]. Fuel for a drive and what it costs come from [Trip].
 */
object Calculator {
  class CalcException(message: String) : Exception(message)

  private val MC = MathContext(34, RoundingMode.HALF_EVEN)
  private val OUTPUT = MathContext(15, RoundingMode.HALF_EVEN)

  /** Works out [expression] and returns the answer as plain text. */
  @Throws(CalcException::class)
  fun evaluate(expression: String): String {
    if (expression.isBlank()) throw CalcException("The expression is empty")
    if (expression.length > 500) throw CalcException("The expression is too long")
    // Dates in words ("20 March 2027") are read as YYYY-MM-DD, the form the date sums use.
    val digits = westernDigits(expression)
    val text = NaturalDates.toIso(digits)
    // A date in words on its own ("14 January 2027") is a date, not the sum 2027-01-14.
    if (text != digits) loneDate(text)?.let { return it }
    Clocks.evaluate(text)?.let { return it }
    Hijri.evaluate(text)?.let { return it }
    Sun.evaluate(text)?.let { return it }
    Gratuity.evaluate(text)?.let { return it }
    Ages.evaluate(text)?.let { return it }
    Loan.evaluate(text)?.let { return it }
    Savings.evaluate(text)?.let { return it }
    Growth.evaluate(text)?.let { return it }
    Words.evaluate(text)?.let { return it }
    Peg.evaluate(text)?.let { return it }
    Vat.evaluate(text)?.let { return it }
    Bill.evaluate(text)?.let { return it }
    Prices.evaluate(text)?.let { return it }
    Trip.evaluate(text)?.let { return it }
    Speed.evaluate(text)?.let { return it }
    Pay.evaluate(text)?.let { return it }
    Area.evaluate(text)?.let { return it }
    Screen.evaluate(text)?.let { return it }
    Download.evaluate(text)?.let { return it }
    Shares.evaluate(text)?.let { return it }
    Percents.evaluate(text)?.let { return it }
    Dates.evaluate(text)?.let { return it }
    Durations.evaluate(text)?.let { return it }
    Stats.evaluate(text)?.let { return it }
    Fractions.evaluate(text)?.let { return it }
    money(expression)?.let { return it }
    val conversion = Units.parse(westernDigits(expression))
    if (conversion != null) {
      val (amount, convert, unit) = conversion
      return evaluate(amount).let { formatConversion(convert(BigDecimal(it))) } + " " + unit
    }
    val value =
      try {
        Parser(normalise(expression)).parse()
      } catch (e: CalcException) {
        throw e
      } catch (e: ArithmeticException) {
        throw CalcException(e.message ?: "That cannot be calculated")
      } catch (e: NumberFormatException) {
        throw CalcException("That cannot be calculated")
      }
    return format(value)
  }

  private val CURRENCY =
    Regex("(?i)(?<!\\p{L})(aed|dhs?|dirhams?|usd|dollars?|eur|euros?|gbp|sar|riyals?|inr|rupees?|php|pesos?)(?!\\p{L})|[$€£₹]")
  private val CODES = mapOf(
    "aed" to "AED", "dh" to "AED", "dhs" to "AED", "dirham" to "AED", "dirhams" to "AED",
    "usd" to "USD", "dollar" to "USD", "dollars" to "USD", "$" to "USD",
    "eur" to "EUR", "euro" to "EUR", "euros" to "EUR", "€" to "EUR", "gbp" to "GBP", "£" to "GBP",
    "sar" to "SAR", "riyal" to "SAR", "riyals" to "SAR", "inr" to "INR", "rupee" to "INR",
    "rupees" to "INR", "₹" to "INR", "php" to "PHP", "peso" to "PHP", "pesos" to "PHP",
  )

  /**
   * Sums with one currency in them, "15% of 1250 AED" or "1500 dhs / 3", are worked out without
   * the currency and shown with it, to 2 decimal places: "187.50 AED". Two different currencies
   * are left alone, since that needs an exchange rate.
   */
  /** "2027-01-14" as "2027-01-14 (Thursday)", or null when [text] is not just a real date. */
  private fun loneDate(text: String): String? {
    val date = runCatching { java.time.LocalDate.parse(text.trim()) }.getOrNull() ?: return null
    val day = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
    return "$date ($day)"
  }

  private fun money(expression: String): String? {
    val found = CURRENCY.findAll(expression).map { CODES[it.value.lowercase()] }.toSet()
    if (found.size != 1) return null
    val code = found.single() ?: return null
    val bare = CURRENCY.replace(expression, " ").replace(Regex("\\s+"), " ").trim()
    if (bare.none { it.isDigit() } || bare.any { it.isLetter() && it !in "ofxpiOFXPI" }) return null
    // An amount on its own ("50 AED") is no sum; it may be the end of "100 USD + 50 AED".
    if (bare.none { it in "+-*/×÷^%" } && !Regex("(?i)\\bof\\b|\\d\\s*x\\s*\\d").containsMatchIn(bare)) return null
    val value =
      try {
        Parser(normalise(bare)).parse()
      } catch (e: Exception) {
        return null
      }
    return value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + " " + code
  }

  /**
   * A converted amount is a measurement, so it is shown to 4 decimal places (or 4 significant
   * figures below 1): "3.1069 mi", not "3.10685596118667 mi", which the model tends to copy out
   * in full.
   */
  internal fun formatConversion(value: BigDecimal): String {
    if (value.signum() == 0) return "0"
    val abs = value.abs()
    val rounded =
      if (abs >= BigDecimal.ONE) value.setScale(4, java.math.RoundingMode.HALF_UP)
      else value.round(java.math.MathContext(4, java.math.RoundingMode.HALF_UP))
    return format(rounded)
  }

  internal fun format(value: BigDecimal): String {
    if (value.signum() == 0) return "0"
    // Whole numbers are shown exactly, however long they are (within reason).
    val exact = value.stripTrailingZeros()
    if (exact.scale() <= 0 && exact.precision() - exact.scale() <= 30) return exact.toPlainString()
    val rounded = value.round(OUTPUT).stripTrailingZeros()
    val abs = rounded.abs()
    return if (abs >= BigDecimal("1E15") || abs < BigDecimal("1E-9")) {
      rounded.toString()
    } else {
      rounded.toPlainString()
    }
  }

  /** Arabic-Indic (٠١٢) and Persian (۰۱۲) digits become 0 to 9, with the Arabic decimal and thousands marks. */
  internal fun westernDigits(src: String): String =
    buildString(src.length) {
      for (c in src) {
        append(
          when (c) {
            in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
            '\u066B' -> '.'
            '\u066C' -> ','
            else -> c
          }
        )
      }
    }

  private fun normalise(src: String): String =
    westernDigits(src)
      .replace("**", "^")
      .replace('×', '*')
      .replace('·', '*')
      .replace('÷', '/')
      .replace('−', '-')
      .replace('–', '-')
      .replace("π", "pi")
      // "7 x 8" and "7 times 8" are multiplications.
      .replace(Regex("(?<=[\\d)])\\s*[xX]\\s*(?=[\\d(])"), " * ")
      .replace(Regex("(?i)(?<=[\\d)])\\s+times\\s+(?=[\\d(])"), " * ")
      .replace(Regex("(?i)\\bof\\b"), "*")
      .trim()
      .trimEnd('=')
      .trim()

  private class Parser(private val s: String) {
    private var i = 0
    private var argDepth = 0

    fun parse(): BigDecimal {
      val v = expr()
      skipWs()
      if (i < s.length) throw CalcException("Unexpected '${s[i]}'")
      return v
    }

    private fun skipWs() {
      while (i < s.length && s[i].isWhitespace()) i++
    }

    private fun peek(): Char? {
      skipWs()
      return if (i < s.length) s[i] else null
    }

    // "1500 - 18%" takes 18% off 1500 (1230), as a phone calculator does, and "800 + 15%" adds 15%
    // of 800 (920). A percent on its own after + or - is a share of what comes before it.
    private fun expr(): BigDecimal {
      var v = term()
      while (true) {
        when (peek()) {
          '+' -> { i++; val from = i; val t = term(); v = v.add(if (barePercent(from)) v.multiply(t, MC) else t, MC) }
          '-' -> { i++; val from = i; val t = term(); v = v.subtract(if (barePercent(from)) v.multiply(t, MC) else t, MC) }
          else -> return v
        }
      }
    }

    private fun barePercent(from: Int): Boolean = Regex("^\\s*\\d+(?:\\.\\d+)?\\s*%\\s*$").matches(s.substring(from, i))

    private fun term(): BigDecimal {
      var v = unary()
      while (true) {
        val c = peek()
        when {
          c == '*' -> { i++; v = v.multiply(unary(), MC) }
          c == '/' -> { i++; v = divide(v, unary()) }
          c == '%' -> {
            i++
            val d = unary()
            if (d.signum() == 0) throw CalcException("Division by zero")
            v = v.remainder(d, MC)
          }
          // "2(3+4)" or "2 pi" means multiply.
          c == '(' || (c != null && c.isLetter()) -> v = v.multiply(unary(), MC)
          else -> return v
        }
      }
    }

    private fun unary(): BigDecimal =
      when (peek()) {
        '-' -> { i++; unary().negate() }
        '+' -> { i++; unary() }
        else -> power()
      }

    private fun power(): BigDecimal {
      val base = postfix()
      if (peek() == '^') {
        i++
        return pow(base, unary())
      }
      return base
    }

    private fun postfix(): BigDecimal {
      var v = primary()
      while (true) {
        val c = peek()
        if (c == '!') {
          i++
          v = factorial(v)
        } else if (c == '%' && isPercentSign()) {
          i++
          v = v.divide(BigDecimal(100), MC)
        } else {
          return v
        }
      }
    }

    /** "15%" is a percentage; "10 % 3" is a remainder. Look at what follows the sign. */
    private fun isPercentSign(): Boolean {
      var j = i + 1
      while (j < s.length && s[j].isWhitespace()) j++
      if (j >= s.length) return true
      val n = s[j]
      return !(n.isDigit() || n == '.' || n == '(' || n.isLetter())
    }

    private fun primary(): BigDecimal {
      val c = peek() ?: throw CalcException("The expression ends too early")
      return when {
        c == '(' -> {
          i++
          val saved = argDepth
          argDepth = 0
          val v = expr()
          argDepth = saved
          expect(')')
          v
        }
        c.isDigit() || c == '.' -> number()
        c.isLetter() -> identifier()
        else -> throw CalcException("Unexpected '$c'")
      }
    }

    private fun expect(c: Char) {
      if (peek() != c) throw CalcException("Missing '$c'")
      i++
    }

    private fun number(): BigDecimal {
      val sb = StringBuilder()
      while (i < s.length) {
        val c = s[i]
        if (c.isDigit() || c == '.') {
          sb.append(c)
          i++
        } else if (c == ',' && argDepth == 0 && isThousandsSeparator()) {
          i++ // skip the comma in "1,250"
        } else {
          break
        }
      }
      // Scientific notation such as 1.5e3 or 2E-4.
      if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
        var j = i + 1
        if (j < s.length && (s[j] == '+' || s[j] == '-')) j++
        if (j < s.length && s[j].isDigit()) {
          sb.append('E')
          i++
          if (s[i] == '+' || s[i] == '-') { sb.append(s[i]); i++ }
          while (i < s.length && s[i].isDigit()) { sb.append(s[i]); i++ }
        }
      }
      val text = sb.toString()
      if (text == "." || text.count { it == '.' } > 1) throw CalcException("'$text' is not a number")
      return BigDecimal(text)
    }

    private fun isThousandsSeparator(): Boolean {
      // A comma followed by exactly three digits.
      for (k in 1..3) if (i + k >= s.length || !s[i + k].isDigit()) return false
      return i + 4 >= s.length || !s[i + 4].isDigit()
    }

    private fun identifier(): BigDecimal {
      val start = i
      while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
      val name = s.substring(start, i).lowercase()
      if (peek() == '(') {
        i++
        val args = mutableListOf<BigDecimal>()
        argDepth++
        if (peek() != ')') {
          args.add(expr())
          while (peek() == ',' || peek() == ';') {
            i++
            args.add(expr())
          }
        }
        argDepth--
        expect(')')
        return call(name, args)
      }
      return when (name) {
        "pi" -> BigDecimal(Math.PI.toString())
        "e" -> BigDecimal(Math.E.toString())
        else -> throw CalcException("Unknown name '$name'")
      }
    }

    private fun call(name: String, a: List<BigDecimal>): BigDecimal {
      fun one(): BigDecimal {
        if (a.size != 1) throw CalcException("$name() needs one number")
        return a[0]
      }
      return when (name) {
        "sqrt" -> sqrt(one())
        "cbrt" -> fromDouble(Math.cbrt(one().toDouble()))
        "abs" -> one().abs()
        "floor" -> one().setScale(0, RoundingMode.FLOOR)
        "ceil" -> one().setScale(0, RoundingMode.CEILING)
        "round" ->
          when (a.size) {
            1 -> a[0].setScale(0, RoundingMode.HALF_UP)
            2 -> a[0].setScale(a[1].intValueExact().coerceIn(0, 30), RoundingMode.HALF_UP)
            else -> throw CalcException("round() needs one or two numbers")
          }
        "min" -> a.minOrNull() ?: throw CalcException("min() needs numbers")
        "max" -> a.maxOrNull() ?: throw CalcException("max() needs numbers")
        "pow" -> {
          if (a.size != 2) throw CalcException("pow() needs two numbers")
          pow(a[0], a[1])
        }
        "ln" -> positiveLog(one()) { Math.log(it) }
        "log", "log10" -> positiveLog(one()) { Math.log10(it) }
        "log2" -> positiveLog(one()) { Math.log(it) / Math.log(2.0) }
        "exp" -> fromDouble(Math.exp(one().toDouble()))
        "sin" -> fromDouble(Math.sin(one().toDouble()))
        "cos" -> fromDouble(Math.cos(one().toDouble()))
        "tan" -> fromDouble(Math.tan(one().toDouble()))
        else -> throw CalcException("Unknown function '$name'")
      }
    }

    private fun positiveLog(v: BigDecimal, f: (Double) -> Double): BigDecimal {
      if (v.signum() <= 0) throw CalcException("Logarithm needs a number above zero")
      return fromDouble(f(v.toDouble()))
    }

    private fun fromDouble(d: Double): BigDecimal {
      if (d.isNaN() || d.isInfinite()) throw CalcException("The result is not a real number")
      return BigDecimal(d, MathContext(15, RoundingMode.HALF_EVEN))
    }

    private fun divide(a: BigDecimal, b: BigDecimal): BigDecimal {
      if (b.signum() == 0) throw CalcException("Division by zero")
      return a.divide(b, MC)
    }

    private fun pow(base: BigDecimal, exp: BigDecimal): BigDecimal {
      val whole = exp.stripTrailingZeros().scale() <= 0
      if (whole && exp.abs() <= BigDecimal(9999)) {
        val n = exp.intValueExact()
        if (n < 0 && base.signum() == 0) throw CalcException("Division by zero")
        if (base.signum() != 0 && base.abs().precision() * kotlin.math.abs(n).toLong() > 200_000L) {
          throw CalcException("The result is too large")
        }
        return base.pow(n, MC)
      }
      return fromDouble(Math.pow(base.toDouble(), exp.toDouble()))
    }

    private fun sqrt(v: BigDecimal): BigDecimal = squareRoot(v, MC)

    private fun factorial(v: BigDecimal): BigDecimal {
      val n =
        try {
          v.intValueExact()
        } catch (e: ArithmeticException) {
          throw CalcException("Factorial needs a whole number")
        }
      if (n < 0) throw CalcException("Factorial needs a number that is not negative")
      if (n > 170) throw CalcException("The result is too large")
      var r = BigInteger.ONE
      for (k in 2..n) r = r.multiply(BigInteger.valueOf(k.toLong()))
      return BigDecimal(r)
    }
  }
}

/**
 * The square root of [v]. BigDecimal's own sqrt needs Android 13, and the app runs on Android 12,
 * so it is worked out here: a close first guess, then Newton's method.
 */
internal fun squareRoot(v: BigDecimal, context: MathContext): BigDecimal {
  if (v.signum() < 0) throw Calculator.CalcException("Square root of a negative number")
  if (v.signum() == 0) return BigDecimal.ZERO
  val guess = Math.sqrt(v.toDouble())
  if (guess.isNaN() || guess.isInfinite() || guess == 0.0) {
    throw Calculator.CalcException("The number is out of range")
  }
  var x = BigDecimal(guess, context)
  val two = BigDecimal(2)
  repeat(6) { x = x.add(v.divide(x, context), context).divide(two, context) }
  return x
}
