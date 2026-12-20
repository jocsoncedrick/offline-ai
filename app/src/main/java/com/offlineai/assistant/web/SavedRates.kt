package com.offlineai.assistant.web

import java.io.File
import org.json.JSONObject

/**
 * Exchange rates for when the phone is offline: the Gulf currencies that are fixed to the US
 * dollar always work, and the last rates read from the web are kept for everything else.
 */
class SavedRates(private val dir: File) {
  /** Keeps the rates the web just gave for [base], such as AED. */
  fun save(base: String, json: String) {
    if (!base.matches(CODE)) return
    runCatching {
      dir.mkdirs()
      val tmp = File(dir, "$base.json.tmp")
      tmp.writeText(json)
      tmp.renameTo(File(dir, "$base.json"))
    }
  }

  /** An answer from fixed or saved rates, or null when there is none. */
  fun answer(question: CurrencyQuestion): WebFinding? {
    fixed(question)?.let { return it }
    for (base in listOf(question.from, question.to)) {
      val json = runCatching { File(dir, "$base.json").takeIf { it.isFile }?.readText() }.getOrNull() ?: continue
      val finding = fromSaved(json, base, question)
      if (finding != null) return finding
    }
    return null
  }

  private fun fromSaved(json: String, base: String, question: CurrencyQuestion): WebFinding? {
    val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
    val rates = o.optJSONObject("rates") ?: return null
    val other = if (base == question.from) question.to else question.from
    val r = rates.optDouble(other, 0.0).takeIf { it > 0.0 } ?: return null
    val rate = if (base == question.from) r else 1.0 / r
    val updated = o.optString("time_last_update_utc").replace(" +0000", " UTC")
    val text = buildString {
      append("Saved exchange rate")
      if (updated.isNotEmpty()) append(" from ").append(updated)
      append(" (the phone is offline, so this may be out of date): ")
      append(line(question, rate))
    }
    return WebFinding("Saved rates", "https://www.exchangerate-api.com", text)
  }

  companion object {
    private val CODE = Regex("[A-Z]{3}")

    /** Units of each currency in one US dollar, for currencies fixed to the dollar by law. */
    val PEGGED =
      mapOf(
        "USD" to 1.0,
        "AED" to 3.6725,
        "SAR" to 3.75,
        "QAR" to 3.64,
        "OMR" to 0.3845,
        "BHD" to 0.376,
        "JOD" to 0.709,
      )

    /** An exact answer when both currencies are fixed to the US dollar. */
    fun fixed(question: CurrencyQuestion): WebFinding? {
      val from = PEGGED[question.from] ?: return null
      val to = PEGGED[question.to] ?: return null
      if (question.from == question.to) return null
      val rate = to / from
      val text =
        "Fixed exchange rate (both currencies are pegged to the US dollar, so this holds offline): " +
          line(question, rate)
      return WebFinding("Fixed dollar pegs", "https://en.wikipedia.org/wiki/Fixed_exchange-rate_system", text)
    }

    private fun line(question: CurrencyQuestion, rate: Double): String = buildString {
      append("1 ").append(question.from).append(" = ").append(WebParse.number(rate)).append(' ').append(question.to)
      append(", and 1 ").append(question.to).append(" = ").append(WebParse.number(1.0 / rate)).append(' ').append(question.from).append('.')
      if (question.amount != 1.0) {
        append(' ').append(WebParse.number(question.amount)).append(' ').append(question.from).append(" = ")
        append(WebParse.number(question.amount * rate)).append(' ').append(question.to).append('.')
      }
    }
  }
}
