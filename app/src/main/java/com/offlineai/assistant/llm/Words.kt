package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * An amount written out in words, as on a cheque: "1250.50 AED in words" gives "One thousand two
 * hundred fifty dirhams and fifty fils only". Small models often get long numbers wrong in words,
 * so the phone does it exactly. Dirhams, dollars, euros, pounds, riyals and rupees are known; with
 * no currency the number alone is written out.
 */
internal object Words {
  private data class Money(val main: String, val mains: String, val sub: String, val subs: String)

  private val AED = Money("dirham", "dirhams", "fils", "fils")
  private val CURRENCIES =
    mapOf(
      "aed" to AED, "dh" to AED, "dhs" to AED, "dirham" to AED, "dirhams" to AED,
      "usd" to Money("dollar", "dollars", "cent", "cents"),
      "$" to Money("dollar", "dollars", "cent", "cents"),
      "dollar" to Money("dollar", "dollars", "cent", "cents"),
      "dollars" to Money("dollar", "dollars", "cent", "cents"),
      "eur" to Money("euro", "euros", "cent", "cents"),
      "€" to Money("euro", "euros", "cent", "cents"),
      "euro" to Money("euro", "euros", "cent", "cents"),
      "euros" to Money("euro", "euros", "cent", "cents"),
      "gbp" to Money("pound", "pounds", "penny", "pence"),
      "£" to Money("pound", "pounds", "penny", "pence"),
      "pound" to Money("pound", "pounds", "penny", "pence"),
      "pounds" to Money("pound", "pounds", "penny", "pence"),
      "sar" to Money("riyal", "riyals", "halala", "halalas"),
      "riyal" to Money("riyal", "riyals", "halala", "halalas"),
      "riyals" to Money("riyal", "riyals", "halala", "halalas"),
      "inr" to Money("rupee", "rupees", "paisa", "paise"),
      "rupee" to Money("rupee", "rupees", "paisa", "paise"),
      "rupees" to Money("rupee", "rupees", "paisa", "paise"),
      "php" to Money("peso", "pesos", "centavo", "centavos"),
      "peso" to Money("peso", "pesos", "centavo", "centavos"),
      "pesos" to Money("peso", "pesos", "centavo", "centavos"),
    )

  private const val CUR =
    "(aed|dhs?|dirhams?|usd|\\$|dollars?|eur|€|euros?|gbp|£|pounds?|sar|riyals?|inr|rupees?|php|pesos?)"

  private val PATTERN =
    Regex(
      "(?i)^\\s*(?:write\\s+|spell\\s+(?:out\\s+)?)?(?:$CUR\\s*)?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*$CUR?\\s+" +
        "(?:in\\s+words|in\\s+letters|to\\s+words|spelled\\s+out|written\\s+out)(?:\\s+(?:for|on)\\s+(?:(?:a|the|my)\\s+)?(?:cheque|check|invoice|receipt))?\\s*$"
    )

  private val ONES =
    listOf(
      "", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
      "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
  private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
  private val SCALES = listOf("", "thousand", "million", "billion", "trillion")

  /** The largest amount written out. */
  private val MAX = BigDecimal("999999999999999.99")

  fun evaluate(text: String): String? {
    val m = PATTERN.find(text) ?: return null
    val g = m.groupValues
    val amount = g[2].replace(",", "").toBigDecimalOrNull() ?: return null
    if (amount > MAX) return "That number is too large to write out in words"
    val money = CURRENCIES[g[1].lowercase()] ?: CURRENCIES[g[3].lowercase()]
    if (money == null) return capital(plain(amount))
    val cents = amount.setScale(2, RoundingMode.HALF_UP)
    val whole = cents.toBigInteger().toLong()
    val sub = cents.remainder(BigDecimal.ONE).movePointRight(2).toInt()
    val parts = StringBuilder()
    // Under one whole unit, a cheque reads "Fifty fils only", not "Zero dirhams and fifty fils".
    if (whole > 0 || sub == 0) parts.append(of(whole)).append(' ').append(if (whole == 1L) money.main else money.mains)
    if (sub > 0) {
      if (parts.isNotEmpty()) parts.append(" and ")
      parts.append(of(sub.toLong())).append(' ').append(if (sub == 1) money.sub else money.subs)
    }
    return capital(parts.toString()) + " only"
  }

  /** A number with no currency: decimals are read digit by digit after "point". */
  private fun plain(amount: BigDecimal): String {
    val text = amount.stripTrailingZeros().toPlainString()
    val whole = text.substringBefore('.').toLong()
    val decimals = text.substringAfter('.', "")
    if (decimals.isEmpty()) return of(whole)
    return of(whole) + " point " + decimals.map { if (it == '0') "zero" else ONES[it - '0'] }.joinToString(" ")
  }

  /** [n] in words, such as "one thousand two hundred fifty". */
  fun of(n: Long): String {
    if (n == 0L) return "zero"
    val groups = mutableListOf<String>()
    var rest = n
    var scale = 0
    while (rest > 0) {
      val chunk = (rest % 1000).toInt()
      if (chunk > 0) groups.add(0, (hundreds(chunk) + " " + SCALES[scale]).trim())
      rest /= 1000
      scale++
    }
    return groups.joinToString(" ")
  }

  private fun hundreds(n: Int): String {
    val h = n / 100
    val rest = n % 100
    val words = mutableListOf<String>()
    if (h > 0) words.add(ONES[h] + " hundred")
    if (rest in 1..19) words.add(ONES[rest])
    else if (rest >= 20) words.add(if (rest % 10 == 0) TENS[rest / 10] else TENS[rest / 10] + "-" + ONES[rest % 10])
    return words.joinToString(" ")
  }

  private fun capital(s: String): String = s.replaceFirstChar { it.uppercase() }
}
