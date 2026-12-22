package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * US dollars and UAE dirhams for the calculator. The dirham has been held at a fixed rate of
 * 3.6725 to the US dollar since 1997, so this works offline and stays right: "2500 USD to AED"
 * gives "9181.25 AED" and "1000 AED in dollars" gives "272.29 USD". Other currencies float, so
 * they are left to the model, which says it can't know today's rate offline.
 */
internal object Peg {
  private val RATE = BigDecimal("3.6725")
  private const val NUMBER = "([0-9][0-9,]*(?:\\.[0-9]+)?)"
  private const val USD = "(?:usd|us\\s*dollars?|u\\.s\\.\\s*dollars?|dollars?|\\$)"
  private const val AED = "(?:aed|dhs?|dirhams?|uae\\s*dirhams?)"
  private const val LEAD = "^\\s*(?:how\\s+much\\s+is\\s+|convert\\s+|what\\s+is\\s+|what's\\s+)?"
  private const val TO = "\\s*(?:to|in|into|=|in\\s+uae)\\s*"

  private val TO_AED = Regex("(?i)$LEAD(?:\\$\\s*$NUMBER|$NUMBER\\s*$USD)$TO$AED\\s*\\??\\s*$")
  private val TO_USD = Regex("(?i)$LEAD(?:$AED\\s*$NUMBER|$NUMBER\\s*$AED)$TO(?:$USD|us)\\s*\\??\\s*$")

  private const val NOTE = "at the fixed rate of 3.6725 dirhams to the US dollar; exchange shops and cards add their own fee"

  fun evaluate(text: String): String? {
    TO_AED.find(text)?.let { m ->
      val amount = number(m.groupValues[1].ifEmpty { m.groupValues[2] }) ?: return null
      return "${show(amount.multiply(RATE))} AED for ${show(amount)} USD ($NOTE)"
    }
    TO_USD.find(text)?.let { m ->
      val amount = number(m.groupValues[1].ifEmpty { m.groupValues[2] }) ?: return null
      return "${show(amount.divide(RATE, 10, RoundingMode.HALF_UP))} USD for ${show(amount)} AED ($NOTE)"
    }
    return null
  }

  private fun number(s: String): BigDecimal? = s.replace(",", "").toBigDecimalOrNull()

  private fun show(v: BigDecimal): String = v.setScale(2, RoundingMode.HALF_UP).toPlainString()
}
