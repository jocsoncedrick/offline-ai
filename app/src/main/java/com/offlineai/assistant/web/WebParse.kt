package com.offlineai.assistant.web

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** Turns the answers of the web services into short texts the model can read. */
object WebParse {
  /** Wikipedia's search with page introductions, best match first. */
  fun wikipedia(json: String, maxChars: Int): List<WebFinding> {
    val pages = JSONObject(json).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
    return objects(pages)
      .sortedBy { it.optInt("index", Int.MAX_VALUE) }
      .mapNotNull { page ->
        val title = page.optString("title")
        val text = tidy(page.optString("extract"))
        val url = page.optString("fullurl").ifEmpty { wikiUrl(title) }
        if (title.isEmpty() || text.isEmpty()) null else WebFinding(title, url, cut(text, maxChars))
      }
  }

  /** DuckDuckGo's instant answer: a direct answer, a summary and a few facts, if it has them. */
  fun duckDuckGo(json: String, query: String, maxChars: Int): List<WebFinding> {
    val o = JSONObject(json)
    val found = mutableListOf<WebFinding>()
    val searchUrl = "https://duckduckgo.com/?q=" + java.net.URLEncoder.encode(query, "UTF-8")

    val answer = o.opt("Answer") as? String
    if (!answer.isNullOrBlank()) {
      found += WebFinding("DuckDuckGo answer", searchUrl, cut(tidy(answer), maxChars))
    }

    val abstract = tidy(o.optString("AbstractText"))
    if (abstract.isNotEmpty()) {
      val facts =
        (o.opt("Infobox") as? JSONObject)
          ?.optJSONArray("content")
          ?.let { objects(it) }
          .orEmpty()
          .mapNotNull { fact ->
            val label = fact.optString("label")
            val value = fact.opt("value") as? String
            if (label.isBlank() || value.isNullOrBlank()) null else "$label: ${tidy(value)}"
          }
          .take(8)
      val text = if (facts.isEmpty()) abstract else abstract + "\n" + facts.joinToString("\n")
      val title = o.optString("Heading").ifEmpty { o.optString("AbstractSource") }.ifEmpty { query }
      val url = o.optString("AbstractURL").ifEmpty { searchUrl }
      found += WebFinding(title, url, cut(text, maxChars))
    }

    val definition = tidy(o.optString("Definition"))
    if (definition.isNotEmpty()) {
      val url = o.optString("DefinitionURL").ifEmpty { searchUrl }
      found += WebFinding(o.optString("DefinitionSource").ifEmpty { "Definition" }, url, cut(definition, maxChars))
    }
    return found
  }

  /**
   * Wikipedia's "In the news" box: the big stories of the moment, each with its date.
   * This is world news from an encyclopedia, not a news service.
   */
  fun news(json: String, date: LocalDate, maxChars: Int): WebFinding? {
    val items = JSONObject(json).optJSONArray("news") ?: return null
    val lines =
      objects(items)
        .mapNotNull { item ->
          val html = item.optString("story")
          val text = plainText(html)
          if (text.isEmpty()) return@mapNotNull null
          val day = COMMENT.find(html)?.groupValues?.get(1)?.trim().orEmpty()
          if (day.isEmpty()) "- $text" else "- $day: $text"
        }
        .take(MAX_NEWS_ITEMS)
    if (lines.isEmpty()) return null
    val head = "Wikipedia's \"In the news\" list for ${date.format(LONG_DAY)} (major world events):"
    return WebFinding(
      "Wikipedia: In the news",
      "https://en.wikipedia.org/wiki/Portal:Current_events",
      cut(head + "\n" + lines.joinToString("\n"), maxChars),
    )
  }


  private val RSS_ITEM = Regex("<item\\b[^>]*>(.*?)</item>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
  private fun rssTag(item: String, tag: String): String {
    val m =
      Regex("<$tag\\b[^>]*>(.*?)</$tag>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        .find(item) ?: return ""
    val raw = m.groupValues[1].trim()
    val inner = Regex("^<!\\[CDATA\\[(.*)]]>$", RegexOption.DOT_MATCHES_ALL).find(raw)?.groupValues?.get(1) ?: raw
    return plainText(decodeEntities(inner))
  }
  private val RSS_DATE = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.US)

  /**
   * Headlines from an RSS news feed (BBC, Google News and the like): title, source and
   * time of each story, newest first. Returns null when the feed has no stories.
   *
   * @param label how the feed is named to the model, such as "BBC News: world".
   * @param pageUrl the page a person can open for this feed.
   */
  fun rss(xml: String, label: String, pageUrl: String, maxChars: Int, now: java.time.Instant): WebFinding? {
    data class Story(val title: String, val when_: java.time.ZonedDateTime?, val summary: String)
    val stories =
      RSS_ITEM.findAll(xml)
        .mapNotNull { m ->
          val item = m.groupValues[1]
          val title = rssTag(item, "title")
          if (title.isEmpty()) return@mapNotNull null
          val date =
            rssTag(item, "pubDate").takeIf { it.isNotEmpty() }?.let {
              runCatching { java.time.ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME) }.getOrNull()
            }
          // Google's descriptions only repeat the title as a link; keep other short ones.
          val summary = rssTag(item, "description").takeIf { it.isNotEmpty() && !it.startsWith(title.take(20)) && !title.startsWith(it.take(20)) }.orEmpty()
          Story(title, date, summary)
        }
        .toList()
    if (stories.isEmpty()) return null
    val sorted = if (stories.all { it.when_ != null }) stories.sortedByDescending { it.when_!!.toInstant() } else stories
    val lines =
      sorted.take(MAX_NEWS_ITEMS).map { s ->
        val at = s.when_?.withZoneSameInstant(java.time.ZoneOffset.UTC)?.format(RSS_DATE)?.let { " ($it UTC)" }.orEmpty()
        val more = if (s.summary.isEmpty()) "" else " — " + cut(s.summary, 160)
        "- ${s.title}$at$more"
      }
    val head = "$label, headlines read just now (${now.atZone(java.time.ZoneOffset.UTC).format(RSS_DATE)} UTC):"
    return WebFinding(label, pageUrl, cut(head + "\n" + lines.joinToString("\n"), maxChars))
  }

  /** The text of a piece of web page code, without tags, comments or entities. */
  fun plainText(html: String): String {
    val noTags = html.replace(COMMENT_ALL, "").replace(TAG, "")
    return decodeEntities(noTags).replace(Regex("[\\s\\u00A0]+"), " ").trim()
  }

  private fun decodeEntities(text: String): String =
    ENTITY.replace(text) { m ->
      val name = m.groupValues[1]
      val decoded =
        when {
          name.startsWith("#x") || name.startsWith("#X") ->
            name.drop(2).toIntOrNull(16)?.let { codePoint(it) }
          name.startsWith("#") -> name.drop(1).toIntOrNull()?.let { codePoint(it) }
          else -> NAMED[name]
        }
      decoded ?: m.value
    }

  private fun codePoint(code: Int): String? =
    if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else null

  /** The first place the weather service's place search found. */
  fun place(json: String): Place? {
    val first = JSONObject(json).optJSONArray("results")?.optJSONObject(0) ?: return null
    if (!first.has("latitude") || !first.has("longitude")) return null
    return Place(
      name = first.optString("name"),
      region = first.optString("admin1"),
      country = first.optString("country"),
      latitude = first.getDouble("latitude"),
      longitude = first.getDouble("longitude"),
    )
  }

  /** Current weather and the coming days, from Open-Meteo. */
  fun weather(place: Place, json: String): WebFinding? {
    val o = JSONObject(json)
    val now = o.optJSONObject("current")
    val daily = o.optJSONObject("daily")
    if (now == null && daily == null) return null
    val unit = o.optJSONObject("current_units")?.optString("temperature_2m")?.ifEmpty { null } ?: "°C"
    val text = StringBuilder()
    if (now != null) {
      text.append("Now (local time ").append(now.optString("time").replace('T', ' ')).append("): ")
      text.append(number(now.optDouble("temperature_2m"))).append(' ').append(unit)
      if (now.has("apparent_temperature")) {
        text.append(", feels like ").append(number(now.optDouble("apparent_temperature"))).append(' ').append(unit)
      }
      text.append(", ").append(describe(now.optInt("weather_code", -1)))
      if (now.has("relative_humidity_2m")) {
        text.append(", humidity ").append(now.optInt("relative_humidity_2m")).append('%')
      }
      if (now.has("wind_speed_10m")) {
        text.append(", wind ").append(number(now.optDouble("wind_speed_10m"))).append(" km/h")
      }
      text.append(".\n")
    }
    if (daily != null) {
      val days = daily.optJSONArray("time") ?: JSONArray()
      val high = daily.optJSONArray("temperature_2m_max")
      val low = daily.optJSONArray("temperature_2m_min")
      val code = daily.optJSONArray("weather_code")
      val rain = daily.optJSONArray("precipitation_probability_max")
      for (i in 0 until days.length()) {
        val day =
          runCatching { LocalDate.parse(days.getString(i)).format(DAY) }.getOrDefault(days.optString(i))
        text.append(day).append(": ")
        if (high != null && low != null) {
          text.append(number(high.optDouble(i))).append(" / ").append(number(low.optDouble(i))).append(' ').append(unit)
        }
        if (code != null) text.append(", ").append(describe(code.optInt(i, -1)))
        if (rain != null && !rain.isNull(i)) text.append(", ").append(rain.optInt(i)).append("% chance of rain")
        text.append(".\n")
      }
    }
    return WebFinding(
      "Weather for ${place.label} (Open-Meteo)",
      "https://open-meteo.com/",
      text.toString().trim(),
    )
  }

  /** A currency conversion, worked out here so the model does not have to. */
  fun exchange(json: String, question: CurrencyQuestion): WebFinding? {
    val o = JSONObject(json)
    if (o.optString("result") != "success") return null
    val rates = o.optJSONObject("rates") ?: return null
    if (!rates.has(question.to)) return null
    val rate = rates.getDouble(question.to)
    if (rate <= 0.0) return null
    val updated = o.optString("time_last_update_utc").replace(" +0000", " UTC")
    val from = question.from
    val to = question.to
    val text = buildString {
      append("Exchange rate")
      if (updated.isNotEmpty()) append(" (updated ").append(updated).append(')')
      append(": 1 ").append(from).append(" = ").append(number(rate)).append(' ').append(to)
      append(", and 1 ").append(to).append(" = ").append(number(1.0 / rate)).append(' ').append(from).append('.')
      if (question.amount != 1.0) {
        append(' ').append(number(question.amount)).append(' ').append(from).append(" = ")
        append(number(question.amount * rate)).append(' ').append(to).append('.')
      }
    }
    return WebFinding("Rates by Exchange Rate API", "https://www.exchangerate-api.com", text)
  }

  /** Words for the weather codes Open-Meteo uses (the WMO codes). */
  fun describe(code: Int): String =
    when (code) {
      0 -> "clear sky"
      1 -> "mainly clear"
      2 -> "partly cloudy"
      3 -> "overcast"
      45, 48 -> "fog"
      51, 53, 55 -> "drizzle"
      56, 57 -> "freezing drizzle"
      61 -> "light rain"
      63 -> "rain"
      65 -> "heavy rain"
      66, 67 -> "freezing rain"
      71 -> "light snow"
      73 -> "snow"
      75 -> "heavy snow"
      77 -> "snow grains"
      80, 81 -> "rain showers"
      82 -> "violent rain showers"
      85, 86 -> "snow showers"
      95 -> "thunderstorm"
      96, 99 -> "thunderstorm with hail"
      else -> "unknown conditions"
    }

  /** Numbers without needless decimals: 21.3, 367.25, 0.2723. */
  fun number(x: Double): String {
    if (x.isNaN()) return "?"
    val a = abs(x)
    val decimals =
      when {
        a >= 100 -> 2
        a >= 1 -> 4
        else -> 6
      }
    val s = String.format(Locale.US, "%.${decimals}f", x)
    return if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
  }

  private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
  private val LONG_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
  private val COMMENT = Regex("<!--\\s*([^>]*?)\\s*-->")
  private val COMMENT_ALL = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
  private val TAG = Regex("<[^>]*>")
  private val ENTITY = Regex("&(#[xX]?[0-9a-fA-F]+|[a-zA-Z]+);")
  private val NAMED =
    mapOf(
      "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
      "ndash" to "–", "mdash" to "—", "hellip" to "…", "rsquo" to "’", "lsquo" to "‘",
      "rdquo" to "”", "ldquo" to "“",
    )
  private const val MAX_NEWS_ITEMS = 8

  private fun objects(array: JSONArray): List<JSONObject> =
    (0 until array.length()).mapNotNull { array.optJSONObject(it) }

  private fun wikiUrl(title: String) =
    "https://en.wikipedia.org/wiki/" + java.net.URLEncoder.encode(title.replace(' ', '_'), "UTF-8")

  private fun tidy(text: String): String =
    text.replace(Regex("[ \\t\\u00A0]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()

  /** Shortens text to about [max] characters, at the end of a sentence where possible. */
  fun cut(text: String, max: Int): String {
    if (text.length <= max) return text
    val part = text.take(max)
    val stop = part.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'))
    return if (stop > max / 2) part.take(stop + 1) else part.trimEnd() + "…"
  }
}
