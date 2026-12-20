package com.offlineai.assistant.web

import java.net.URI
import org.json.JSONObject

/** A web page or service an answer used, shown as a link under the answer. */
data class WebSource(val title: String, val url: String) {
  /** The site's name without "www.", such as "en.wikipedia.org". */
  val site: String
    get() = siteOf(url)

  fun toJson(): JSONObject = JSONObject().put("title", title).put("url", url)

  companion object {
    fun fromJson(o: JSONObject) = WebSource(o.optString("title"), o.optString("url"))

    fun siteOf(url: String): String =
      runCatching { URI(url).host }.getOrNull()?.removePrefix("www.")?.ifEmpty { null } ?: url
  }
}

/** One thing a search found, with the text the model reads. */
data class WebFinding(val title: String, val url: String, val text: String) {
  val source: WebSource
    get() = WebSource(title, url)
}

/**
 * What a web search found for one question.
 *
 * @param reached false when no source could be reached at all (no internet, or the
 *   services did not answer), as opposed to reaching them and finding nothing.
 */
data class WebResults(val query: String, val findings: List<WebFinding>, val reached: Boolean)

/** What kind of up-to-date information a question needs. */
enum class WebNeed {
  NONE,
  GENERAL,
  WEATHER,
  CURRENCY,
  /** The big stories of the moment: "what's in the news?" */
  NEWS,
}

/** A currency question, such as "100 USD in AED". */
data class CurrencyQuestion(val amount: Double, val from: String, val to: String)

/** A place found by the weather service's place search. */
data class Place(
  val name: String,
  val region: String,
  val country: String,
  val latitude: Double,
  val longitude: Double,
) {
  val label: String
    get() = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

/** How an answer relates to the web. Saved with the answer so the screen can say so. */
object WebUse {
  /** The question did not need the web. */
  const val NONE = ""
  /** The answer used web results; they are listed as its sources. */
  const val SEARCHED = "searched"
  /** The question needed the web, but the phone had no internet. */
  const val OFFLINE = "offline"
  /** The person chose not to use mobile data for the search. */
  const val DECLINED = "declined"
  /** The search services could not be reached. */
  const val FAILED = "failed"
  /** The search worked but found nothing useful. */
  const val NOTHING = "nothing"
  /** A link in the message could not be opened or read. */
  const val LINK_FAILED = "link_failed"
  /** A link in the message wasn't opened because web search is turned off. */
  const val LINK_OFF = "link_off"
  /** Offline, answered from fixed or saved exchange rates. */
  const val SAVED_RATES = "saved_rates"
}
