package com.offlineai.assistant.web

import java.net.URLEncoder
import org.json.JSONObject

/**
 * A full web search service that needs the person's own key. The app's free sources
 * (Wikipedia, DuckDuckGo's short answers, weather, currencies, sports) always run; a provider
 * adds ordinary web pages to them. Another service plugs in by implementing this and adding
 * itself to [SearchProviders].
 */
interface SearchProvider {
  /** Stable name for settings, such as "brave". */
  val id: String

  /** The service's name, shown to the person. */
  val label: String

  /** The request for one search: its address and any headers, such as the key. */
  fun request(query: String, count: Int): ProviderRequest

  /** The pages one answer found, best first, each cut to [maxChars]. */
  fun parse(json: String, maxChars: Int): List<WebFinding>
}

/** One request to a provider. Headers carry the key, so they are never logged. */
class ProviderRequest(val url: String, val headers: Map<String, String>)

/** What a provider said when its key was tried. */
enum class KeyCheck {
  /** The service answered a search with this key. */
  WORKS,
  /** The service refused the key (wrong, expired or out of credit). */
  REFUSED,
  /** The service has had too many searches for now; the key itself may be fine. */
  BUSY,
  /** The service could not be reached (no internet, or it did not answer). */
  UNREACHABLE,
}

/** The providers the app knows, by [SearchProvider.id]. */
object SearchProviders {
  const val BRAVE = "brave"

  /** A provider for [id] that uses [key], or null if the id is unknown or the key is blank. */
  fun create(id: String, key: String?): SearchProvider? {
    val k = key?.trim().orEmpty()
    if (k.isEmpty()) return null
    return when (id) {
      BRAVE -> BraveSearch(k)
      else -> null
    }
  }

  /** What an HTTP status code from a provider means for its key. */
  fun check(code: Int): KeyCheck =
    when (code) {
      in 200..299 -> KeyCheck.WORKS
      401, 402, 403, 422 -> KeyCheck.REFUSED
      429 -> KeyCheck.BUSY
      else -> KeyCheck.UNREACHABLE
    }
}

/**
 * Brave Search's web search API (api.search.brave.com). Each person uses their own key,
 * sent only to Brave in the X-Subscription-Token header with the search words.
 */
class BraveSearch(private val key: String) : SearchProvider {
  override val id = SearchProviders.BRAVE
  override val label = "Brave Search"

  override fun request(query: String, count: Int): ProviderRequest =
    ProviderRequest(
      "https://api.search.brave.com/res/v1/web/search?q=" + URLEncoder.encode(query, "UTF-8") +
        "&count=" + count.coerceIn(1, 20) + "&text_decorations=false&safesearch=moderate",
      mapOf("X-Subscription-Token" to key, "Accept" to "application/json"),
    )

  override fun parse(json: String, maxChars: Int): List<WebFinding> = parseBrave(json, maxChars)

  companion object {
    /** Brave's answer, read without a key so it can be tested with sample answers. */
    fun parseBrave(json: String, maxChars: Int): List<WebFinding> {
      val results = JSONObject(json).optJSONObject("web")?.optJSONArray("results") ?: return emptyList()
      return (0 until results.length()).mapNotNull { i ->
        val r = results.optJSONObject(i) ?: return@mapNotNull null
        val url = r.optString("url")
        if (!url.startsWith("https://") && !url.startsWith("http://")) return@mapNotNull null
        val title = WebParse.plainText(r.optString("title")).ifEmpty { WebSource.siteOf(url) }
        val parts = mutableListOf<String>()
        val age = r.optString("age").ifEmpty { r.optString("page_age") }
        val description = WebParse.plainText(r.optString("description"))
        if (description.isNotEmpty()) parts += description
        r.optJSONArray("extra_snippets")?.let { extra ->
          (0 until extra.length())
            .map { WebParse.plainText(extra.optString(it)) }
            .filter { it.isNotEmpty() && it != description }
            .take(MAX_EXTRA)
            .forEach { parts += it }
        }
        if (parts.isEmpty()) return@mapNotNull null
        val text = (if (age.isNotEmpty()) "($age) " else "") + parts.joinToString("\n")
        WebFinding(title, url, WebParse.cut(text, maxChars))
      }
    }

    private const val MAX_EXTRA = 3
  }
}
