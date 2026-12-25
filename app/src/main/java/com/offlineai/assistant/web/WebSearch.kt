package com.offlineai.assistant.web

import com.offlineai.assistant.AppConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Looks things up on free services that need no account or key: Wikipedia, DuckDuckGo's
 * instant answers, Open-Meteo for weather, ExchangeRate-API for currencies, Google News and BBC RSS feeds for headlines and ESPN's public
 * site data for sports schedules and results. With the person's own key, a full web search
 * ([SearchProvider], such as Brave Search) adds ordinary web pages. Only the search words are
 * sent; never the chat.
 */
class WebSearch(private val userAgent: String = AppConfig.WEB_USER_AGENT) {
  /** Where the last exchange rates are kept for offline use; set by the app. */
  @Volatile var savedRates: SavedRates? = null

  /** An exchange-rate answer without the web: fixed Gulf pegs or the last saved rates. */
  fun offlineCurrency(text: String, localCurrency: String): WebFinding? {
    val question = WebIntent.currency(text, localCurrency) ?: return null
    return SavedRates.fixed(question) ?: savedRates?.answer(question)
  }

  /**
   * @param query short search words, written from the question.
   * @param question the person's own words, used to read places and currencies.
   * @param localCurrency the currency of the phone's country, for "what is the euro worth?".
   * @param homeCity the city of the phone's time zone, for "what's the weather?".
   * @param maxChars how much text the model has room to read.
   * @param provider a full web search to add to the free sources, if the person set one up.
   */
  suspend fun lookUp(
    query: String,
    need: WebNeed,
    question: String,
    localCurrency: String,
    homeCity: String?,
    maxChars: Int,
    provider: SearchProvider? = null,
  ): WebResults =
    withContext(Dispatchers.IO) {
      val call = Call(System.currentTimeMillis() + AppConfig.WEB_TIMEOUT_MS)
      // When the search is cancelled (Stop, or the chat is closed), drop the open requests
      // at once instead of letting them finish in the background.
      val watch = coroutineContext[Job]?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
      try {
        search(need, query, question, localCurrency, homeCity, maxChars, call, provider)
      } finally {
        watch?.dispose()
      }
    }

  private suspend fun search(
    need: WebNeed,
    query: String,
    question: String,
    localCurrency: String,
    homeCity: String?,
    maxChars: Int,
    call: Call,
    provider: SearchProvider?,
  ): WebResults {
    val found =
      when (need) {
        // A weather or currency answer is all the model needs; the general sources
        // are only the fallback when that service has none.
        WebNeed.WEATHER ->
          listOfNotNull(weather(query, question, homeCity, call)).ifEmpty {
            general(query, question, maxChars, call, provider)
          }
        WebNeed.CURRENCY ->
          listOfNotNull(currency("$question $query", localCurrency, call)).ifEmpty {
            general(query, question, maxChars, call, provider)
          }
        WebNeed.NEWS -> news(query, question, maxChars, call, provider)
        else -> general(query, question, maxChars, call, provider)
      }
    return WebResults(query, fit(found, maxChars), call.reached)
  }

  /**
   * One search: all its requests together may take only until [deadline], so a slow
   * service never keeps the person waiting long. [cancel] drops the open requests.
   */
  private class Call(private val deadline: Long) {
    @Volatile var reached = false
    @Volatile private var cancelled = false
    private val open = ConcurrentHashMap.newKeySet<HttpURLConnection>()

    fun timeLeft(): Long = if (cancelled) 0 else deadline - System.currentTimeMillis()

    fun track(connection: HttpURLConnection) {
      open.add(connection)
      if (cancelled) connection.disconnect()
    }

    fun release(connection: HttpURLConnection) {
      open.remove(connection)
    }

    fun cancel() {
      cancelled = true
      open.forEach { runCatching { it.disconnect() } }
    }
  }

  private suspend fun general(
    query: String,
    question: String,
    maxChars: Int,
    call: Call,
    provider: SearchProvider?,
  ): List<WebFinding> =
    coroutineScope {
      val q = encode(query)
      val about = "$question $query"
      // A question about games also reads the teams' schedules, which an encyclopedia lacks.
      val sports = if (Sports.looksLikeSports(about)) async { sports(about, maxChars, call) } else null
      val each = (maxChars / 2).coerceAtLeast(400)
      // The person's own web search, when they set one up: ordinary pages, best first.
      val pages =
        if (provider == null) null
        else async { fromProvider(provider, query, (maxChars / 3).coerceAtLeast(300), call) }
      val wiki = async {
        fetch(
          "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2" +
            "&generator=search&gsrsearch=$q&gsrlimit=3&prop=extracts%7Cinfo&inprop=url" +
            "&exintro=1&explaintext=1&exlimit=3&redirects=1",
          call,
        )?.let { runCatching { WebParse.wikipedia(it, each) }.getOrNull() }.orEmpty()
      }
      val duck = async {
        fetch(
          "https://api.duckduckgo.com/?q=$q&format=json&no_html=1&skip_disambig=1&no_redirect=1&t=offlineai",
          call,
        )?.let { runCatching { WebParse.duckDuckGo(it, query, each) }.getOrNull() }.orEmpty()
      }
      val fromSports = sports?.await().orEmpty()
      val fromPages = pages?.await().orEmpty()
      val fromWiki = wiki.await()
      val fromDuck = duck.await()
      // Live schedules first, then a direct answer, the web pages, the encyclopedia, and
      // anything else DuckDuckGo had.
      val direct = fromDuck.filter { it.title == "DuckDuckGo answer" }
      val wikiNew = fromWiki.filter { w -> fromPages.none { same(it.url, w.url) } }
      val rest =
        fromDuck.filter { d ->
          d.title != "DuckDuckGo answer" && (fromWiki + fromPages).none { same(it.url, d.url) }
        }
      fromSports + direct + fromPages + wikiNew + rest
    }

  /**
   * Reads the pages behind links pasted into a message, for the model to answer from.
   * A page that can't be reached, isn't a web page or has too little text is left out.
   */
  suspend fun readLinks(urls: List<String>, maxChars: Int): WebResults =
    withContext(Dispatchers.IO) {
      val call = Call(System.currentTimeMillis() + AppConfig.WEB_TIMEOUT_MS)
      val watch = coroutineContext[Job]?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
      try {
        val each = (maxChars / urls.size.coerceAtLeast(1)).coerceAtLeast(400)
        val pages =
          coroutineScope {
            urls.map { url ->
              async {
                val html = fetchPage(url, call) ?: return@async null
                if (!looksLikePage(html)) return@async null
                val text = PageLinks.readable(html)
                if (text.length < PageLinks.MIN_TEXT) return@async null
                val title = PageLinks.title(html).ifEmpty { WebSource.siteOf(url) }
                WebFinding(title, url, WebParse.cut(text, each))
              }
            }.awaitAll().filterNotNull()
          }
        WebResults(urls.joinToString(" "), pages, call.reached)
      } finally {
        watch?.dispose()
      }
    }

  /** True for a web page or plain text, false for a PDF, picture or other file. */
  private fun looksLikePage(body: String): Boolean {
    val start = body.take(1024)
    return !start.startsWith("%PDF") && start.none { it == '\u0000' }
  }

  /** One search with the person's own web search service. Empty if it fails. */
  private fun fromProvider(provider: SearchProvider, query: String, maxChars: Int, call: Call): List<WebFinding> {
    val request = provider.request(query, PROVIDER_RESULTS)
    val json = fetch(request.url, call, MAX_BYTES, request.headers) ?: return emptyList()
    return runCatching { provider.parse(json, maxChars) }.getOrNull().orEmpty().take(PROVIDER_RESULTS)
  }

  /** Tries a provider's key with one small search, for the Settings screen. */
  suspend fun checkKey(provider: SearchProvider): KeyCheck =
    withContext(Dispatchers.IO) {
      val call = Call(System.currentTimeMillis() + AppConfig.WEB_TIMEOUT_MS)
      val request = provider.request("weather", 1)
      val answer = send(request.url, call, MAX_BYTES, request.headers)
      if (answer == null) KeyCheck.UNREACHABLE else SearchProviders.check(answer.first)
    }

  /** The next games and latest results of the teams a question names, from ESPN. */
  private suspend fun sports(text: String, maxChars: Int, call: Call): List<WebFinding> =
    coroutineScope {
      val named = Sports.namedLeagues(text)
      val leagues = named.ifEmpty { Sports.LEAGUES }
      val teams =
        leagues
          .map { league -> async { league to teamList(league, call) } }
          .flatMap { it.await().second }
      val found = Sports.findTeams(text, teams)
      val each = (maxChars / 2).coerceAtLeast(400)
      found
        .map { team ->
          async {
            val answers = Sports.scheduleUrls(team).mapNotNull { fetch(it, call, MAX_SPORTS_BYTES) }
            runCatching {
                Sports.schedule(team, answers, java.time.ZoneId.systemDefault(), java.time.Instant.now(), each)
              }
              .getOrNull()
          }
        }
        .mapNotNull { it.await() }
    }

  /** A league's teams, read once and kept for a week: teams rarely change. */
  private fun teamList(league: Sports.League, call: Call): List<Sports.Team> {
    val kept = teamCache[league.code]
    if (kept != null && System.currentTimeMillis() - kept.first < TEAMS_KEPT_MS) return kept.second
    val json = fetch(Sports.teamsUrl(league), call, MAX_SPORTS_BYTES) ?: return kept?.second.orEmpty()
    val teams = runCatching { Sports.teams(json, league) }.getOrNull().orEmpty()
    if (teams.isNotEmpty()) teamCache[league.code] = System.currentTimeMillis() to teams
    return teams.ifEmpty { kept?.second.orEmpty() }
  }

  /**
   * News: real headlines from public RSS feeds (Google News for a topic or the top stories,
   * BBC World), plus Wikipedia's list of the big stories. A question about a topic also gets
   * the topic's encyclopedia pages.
   */
  private suspend fun news(
    query: String,
    question: String,
    maxChars: Int,
    call: Call,
    provider: SearchProvider?,
  ): List<WebFinding> =
    coroutineScope {
      val topic = WebIntent.newsTopic(question) ?: WebIntent.newsTopic(query)
      val google = async { rssFeed(googleNewsUrl(topic), if (topic == null) "Google News: top stories" else "Google News: $topic", "https://news.google.com/", maxChars, call) }
      val bbc = async { if (topic == null) rssFeed(BBC_WORLD, "BBC News: world", "https://www.bbc.co.uk/news/world", maxChars, call) else null }
      val wiki = async { newsFeed(maxChars, call) }
      val background = if (topic != null) async { general(topic, question, maxChars, call, provider) } else null
      val headlines = listOfNotNull(google.await(), bbc.await())
      val encyclopedia = listOfNotNull(wiki.await())
      val extra = background?.await().orEmpty()
      val all = headlines + extra + encyclopedia
      // Never end empty-handed just because the feeds failed: try the general sources.
      all.ifEmpty { general(query, question, maxChars, call, provider) }
    }

  private fun googleNewsUrl(topic: String?): String {
    val country = Locale.getDefault().country.takeIf { it.length == 2 }?.uppercase(Locale.US) ?: "US"
    val lang = Locale.getDefault().language.takeIf { it.length == 2 } ?: "en"
    val edition = "hl=$lang&gl=$country&ceid=$country:$lang"
    return if (topic == null) "https://news.google.com/rss?$edition"
    else "https://news.google.com/rss/search?q=${encode(topic + " when:7d")}&$edition"
  }

  private fun rssFeed(url: String, label: String, page: String, maxChars: Int, call: Call): WebFinding? {
    val xml = fetch(url, call) ?: return null
    return runCatching { WebParse.rss(xml, label, page, maxChars, java.time.Instant.now()) }.getOrNull()
  }

  /** Wikipedia's "In the news" for today, or yesterday if today's list is not out yet. */
  private fun newsFeed(maxChars: Int, call: Call): WebFinding? {
    val today = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
    for (date in listOf(today, today.minusDays(1))) {
      val json =
        fetch(
          "https://en.wikipedia.org/api/rest_v1/feed/featured/" +
            String.format(Locale.US, "%04d/%02d/%02d", date.year, date.monthValue, date.dayOfMonth),
          call,
        ) ?: continue
      val finding = runCatching { WebParse.news(json, date, maxChars) }.getOrNull()
      if (finding != null) return finding
    }
    return null
  }

  private fun weather(
    query: String,
    question: String,
    homeCity: String?,
    call: Call,
  ): WebFinding? {
    // Use the place the person named. Only when they named none is the phone's own city used.
    val named = listOfNotNull(WebIntent.weatherPlace(question), WebIntent.weatherPlace(query))
    val names = named.ifEmpty { listOfNotNull(homeCity) }
    val tries = names.flatMap { placeTries(it) }.distinct().take(MAX_PLACE_TRIES)
    for (attempt in tries) {
      val geo =
        fetch(
          "https://geocoding-api.open-meteo.com/v1/search?name=${encode(attempt)}" +
            "&count=1&language=en&format=json",
          call,
        ) ?: continue
      val place = runCatching { WebParse.place(geo) }.getOrNull() ?: continue
      val forecast =
        fetch(
          "https://api.open-meteo.com/v1/forecast?latitude=${coordinate(place.latitude)}" +
            "&longitude=${coordinate(place.longitude)}" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature," +
            "weather_code,wind_speed_10m" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max&timezone=auto&forecast_days=7",
          call,
        ) ?: return null
      return runCatching { WebParse.weather(place, forecast) }.getOrNull()
    }
    return null
  }

  private fun currency(text: String, localCurrency: String, call: Call): WebFinding? {
    val question = WebIntent.currency(text, localCurrency) ?: return null
    val json = fetch("https://open.er-api.com/v6/latest/${question.from}", call)
      ?: return savedRates?.answer(question)
    val finding = runCatching { WebParse.exchange(json, question) }.getOrNull()
    if (finding != null) savedRates?.save(question.from, json)
    return finding ?: savedRates?.answer(question)
  }

  /** "dubai marina" → "dubai marina", "dubai", "marina": the whole name first, then parts. */
  private fun placeTries(name: String): List<String> {
    // Only the whole name: a part of it ("port" of "port of spain") could be another place.
    return listOf(name.split(' ').filter { it.isNotBlank() }.joinToString(" "))
  }

  /** Keeps the findings within the room the model has, dropping the least useful last. */
  private fun fit(findings: List<WebFinding>, maxChars: Int): List<WebFinding> {
    val kept = mutableListOf<WebFinding>()
    var left = maxChars
    for (f in findings.take(MAX_FINDINGS)) {
      if (left < 200) break
      val text = WebParse.cut(f.text, left)
      kept += f.copy(text = text)
      left -= text.length + f.title.length + 20
    }
    return kept
  }

  /** Reads a web address. Returns null if it cannot be reached or answers with an error. */
  private fun fetch(
    url: String,
    call: Call,
    maxBytes: Int = MAX_BYTES,
    headers: Map<String, String> = emptyMap(),
  ): String? = send(url, call, maxBytes, headers)?.takeIf { it.first in 200..299 }?.second

  /**
   * Reads a page someone pasted, following up to [MAX_REDIRECTS] redirects by hand so that every
   * step is checked: none may lead to the phone itself or a home or office network.
   */
  private fun fetchPage(start: String, call: Call): String? {
    var url = start
    repeat(MAX_REDIRECTS + 1) {
      val host = runCatching { URL(url).host }.getOrNull() ?: return null
      if (!PageLinks.isPublic(url) || !PageLinks.reachesPublicAddress(host)) return null
      val answer =
        send(url, call, MAX_PAGE_BYTES, mapOf("Accept" to "text/html,application/xhtml+xml,text/plain;q=0.8"), follow = false)
          ?: return null
      val (code, body) = answer
      if (code in 200..299) return body
      if (code !in 300..399 || body.isEmpty()) return null
      url = runCatching { URL(URL(url), body).toString() }.getOrNull() ?: return null
      if (!url.startsWith("http://") && !url.startsWith("https://")) return null
    }
    return null
  }

  /**
   * Reads a web address and returns its status code with its text (empty after an error).
   * Returns null if it cannot be reached in time.
   */
  private fun send(
    url: String,
    call: Call,
    maxBytes: Int,
    headers: Map<String, String>,
    /** When false, a redirect is returned as its status code with its Location as the text. */
    follow: Boolean = true,
  ): Pair<Int, String>? {
    val left = call.timeLeft()
    if (left < MIN_REQUEST_MS) return null
    var conn: HttpURLConnection? = null
    return try {
      conn = URL(url).openConnection() as HttpURLConnection
      call.track(conn)
      conn.connectTimeout = minOf(CONNECT_TIMEOUT_MS.toLong(), left).toInt()
      conn.readTimeout = minOf(READ_TIMEOUT_MS.toLong(), left).toInt()
      conn.instanceFollowRedirects = follow
      conn.setRequestProperty("User-Agent", userAgent)
      conn.setRequestProperty("Accept", "application/json")
      for ((name, value) in headers) conn.setRequestProperty(name, value)
      val code = conn.responseCode
      if (!follow && code in 300..399) return code to conn.getHeaderField("Location").orEmpty()
      if (code !in 200..299) return code to ""
      call.reached = true
      conn.inputStream.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
          val n = input.read(buffer)
          if (n < 0) break
          out.write(buffer, 0, n)
          // A service that sends its answer drop by drop must not outlast the search.
          if (out.size() > maxBytes || call.timeLeft() <= 0) return null
        }
        code to PageLinks.decode(out.toByteArray(), conn.contentType)
      }
    } catch (e: IOException) {
      null
    } finally {
      conn?.let {
        call.release(it)
        it.disconnect()
      }
    }
  }

  private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")

  private fun coordinate(x: Double): String = String.format(Locale.US, "%.4f", x)

  private fun same(a: String, b: String): Boolean =
    a.removePrefix("https://").removePrefix("http://").trimEnd('/') ==
      b.removePrefix("https://").removePrefix("http://").trimEnd('/')

  private companion object {
    /** Each league's teams, with when they were read. Shared by every search in the app. */
    val teamCache = ConcurrentHashMap<String, Pair<Long, List<Sports.Team>>>()
    const val TEAMS_KEPT_MS = 7L * 24 * 60 * 60 * 1000
    const val CONNECT_TIMEOUT_MS = 5_000
    const val READ_TIMEOUT_MS = 7_000
    const val MAX_BYTES = 1_000_000
    /** News and blog pages carry a lot of code around their text. */
    const val MAX_PAGE_BYTES = 3_000_000
    const val MAX_REDIRECTS = 5
    /** A season's games come with logos and links for every game, so they are larger. */
    const val MAX_SPORTS_BYTES = 4_000_000
    const val MIN_REQUEST_MS = 500L
    const val MAX_FINDINGS = 7
    /** Pages asked of a full web search: enough to cross-check, small enough to read. */
    const val PROVIDER_RESULTS = 4
    const val BBC_WORLD = "https://feeds.bbci.co.uk/news/world/rss.xml"
    const val MAX_PLACE_TRIES = 6
  }
}
