package com.offlineai.assistant

import com.offlineai.assistant.web.CurrencyQuestion
import com.offlineai.assistant.web.Place
import com.offlineai.assistant.web.WebParse
import com.offlineai.assistant.web.WebSource
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebParseTest {
  @Test fun wikipediaPagesComeBestMatchFirst() {
    val json =
      """{"query":{"pages":[
        {"title":"Dubai Metro","index":2,"extract":"The Dubai Metro is a driverless metro network.","fullurl":"https://en.wikipedia.org/wiki/Dubai_Metro"},
        {"title":"Dubai","index":1,"extract":"Dubai is a city in the United Arab Emirates.","fullurl":"https://en.wikipedia.org/wiki/Dubai"},
        {"title":"Empty page","index":3,"extract":"","fullurl":"https://en.wikipedia.org/wiki/Empty"}
      ]}}"""
    val found = WebParse.wikipedia(json, 500)
    assertEquals(listOf("Dubai", "Dubai Metro"), found.map { it.title })
    assertEquals("https://en.wikipedia.org/wiki/Dubai", found[0].url)
    assertTrue(found[0].text.startsWith("Dubai is a city"))
  }

  @Test fun wikipediaWithNoResultsIsEmpty() {
    assertTrue(WebParse.wikipedia("""{"batchcomplete":true}""", 500).isEmpty())
    assertTrue(WebParse.wikipedia("""{"query":{"pages":[]}}""", 500).isEmpty())
  }

  @Test fun duckDuckGoGivesAnswerSummaryAndFacts() {
    val json =
      """{"Answer":"","AbstractText":"Emirates is an airline based in Dubai.",
        "AbstractSource":"Wikipedia","AbstractURL":"https://en.wikipedia.org/wiki/Emirates_(airline)",
        "Heading":"Emirates (airline)","Definition":"",
        "Infobox":{"content":[{"label":"Founded","value":"1985"},{"label":"Logo","value":{"url":"x"}}]}}"""
    val found = WebParse.duckDuckGo(json, "emirates airline", 500)
    assertEquals(1, found.size)
    assertEquals("Emirates (airline)", found[0].title)
    assertTrue(found[0].text.contains("Founded: 1985"))
    assertTrue(!found[0].text.contains("Logo"))
  }

  @Test fun duckDuckGoDirectAnswerComesWithASearchLink() {
    val found = WebParse.duckDuckGo("""{"Answer":"4","AbstractText":""}""", "2+2", 500)
    assertEquals(1, found.size)
    assertEquals("DuckDuckGo answer", found[0].title)
    assertEquals("4", found[0].text)
    assertTrue(found[0].url.startsWith("https://duckduckgo.com/?q="))
  }

  @Test fun duckDuckGoWithNothingIsEmpty() {
    val empty = """{"Answer":"","AbstractText":"","Definition":"","Infobox":"","Heading":""}"""
    assertTrue(WebParse.duckDuckGo(empty, "zzzz", 500).isEmpty())
  }

  @Test fun placeIsTheFirstSearchResult() {
    val json =
      """{"results":[{"name":"Dubai","latitude":25.0657,"longitude":55.17128,
        "country":"United Arab Emirates","admin1":"Dubai"}]}"""
    val place = WebParse.place(json)!!
    assertEquals(25.0657, place.latitude, 0.0001)
    assertEquals("Dubai, United Arab Emirates", place.label)
    assertNull(WebParse.place("""{"generationtime_ms":0.5}"""))
    assertNull(WebParse.place("""{"results":[]}"""))
  }

  @Test fun weatherTextHasNowAndTheComingDays() {
    val json =
      """{"current_units":{"temperature_2m":"°C"},
        "current":{"time":"2026-12-20T15:00","temperature_2m":27.4,"apparent_temperature":28.1,
          "relative_humidity_2m":55,"weather_code":1,"wind_speed_10m":12.5},
        "daily":{"time":["2026-12-20","2026-12-21"],"weather_code":[1,63],
          "temperature_2m_max":[28.0,26.5],"temperature_2m_min":[19.0,18.2],
          "precipitation_probability_max":[0,70]}}"""
    val place = Place("Dubai", "Dubai", "United Arab Emirates", 25.0, 55.0)
    val finding = WebParse.weather(place, json)!!
    assertEquals("Weather for Dubai, United Arab Emirates (Open-Meteo)", finding.title)
    val text = finding.text
    assertTrue(text, text.contains("Now (local time 2026-12-20 15:00): 27.4 °C"))
    assertTrue(text, text.contains("feels like 28.1 °C"))
    assertTrue(text, text.contains("mainly clear"))
    assertTrue(text, text.contains("humidity 55%"))
    assertTrue(text, text.contains("20 Dec: 28 / 19 °C, mainly clear, 0% chance of rain"))
    assertTrue(text, text.contains("21 Dec: 26.5 / 18.2 °C, rain, 70% chance of rain"))
  }

  @Test fun weatherWithoutDataIsNull() {
    val place = Place("X", "", "", 0.0, 0.0)
    assertNull(WebParse.weather(place, """{"error":true}"""))
  }

  @Test fun exchangeRateIsWorkedOutForTheAmount() {
    val json =
      """{"result":"success","time_last_update_utc":"Sun, 20 Dec 2026 00:02:31 +0000",
        "rates":{"USD":1,"AED":3.6725,"PHP":58.5}}"""
    val finding = WebParse.exchange(json, CurrencyQuestion(100.0, "USD", "AED"))!!
    assertTrue(finding.text, finding.text.contains("1 USD = 3.6725 AED"))
    assertTrue(finding.text, finding.text.contains("100 USD = 367.25 AED"))
    assertTrue(finding.text, finding.text.contains("updated Sun, 20 Dec 2026 00:02:31 UTC"))
    assertEquals("https://www.exchangerate-api.com", finding.url)
  }

  @Test fun exchangeRateOfOneUnitHasNoExtraLine() {
    val json = """{"result":"success","rates":{"AED":3.6725}}"""
    val text = WebParse.exchange(json, CurrencyQuestion(1.0, "USD", "AED"))!!.text
    assertTrue(text, text.contains("1 USD = 3.6725 AED"))
    // Only the two rates, no "5 USD = ..." line for an amount.
    assertEquals(2, text.split(" = ").size - 1)
  }

  @Test fun exchangeRateFailuresAreNull() {
    val q = CurrencyQuestion(5.0, "USD", "XYZ")
    assertNull(WebParse.exchange("""{"result":"error","error-type":"unsupported-code"}""", q))
    assertNull(WebParse.exchange("""{"result":"success","rates":{"AED":3.67}}""", q))
    assertNull(WebParse.exchange("""{"result":"success","rates":{"XYZ":0}}""", q))
  }

  @Test fun newsComesFromTheInTheNewsList() {
    val json =
      """{"news":[
        {"story":"<!--Dec 14--><a href='./X' title='X'>Indigenous Brazilian</a> leader <b id='b'>Raoni</b> &amp; friends visit."},
        {"story":"<!--Dec 12-->At least 64 people are killed in a&#160;5.4 magnitude earthquake."},
        {"story":"<!-- only a comment -->"}
      ]}"""
    val finding = WebParse.news(json, LocalDate.of(2026, 12, 20), 2000)!!
    assertEquals("Wikipedia: In the news", finding.title)
    val lines = finding.text.lines()
    assertEquals("Wikipedia's \"In the news\" list for 20 Dec 2026 (major world events):", lines[0])
    assertEquals("- Dec 14: Indigenous Brazilian leader Raoni & friends visit.", lines[1])
    assertEquals("- Dec 12: At least 64 people are killed in a 5.4 magnitude earthquake.", lines[2])
    assertEquals(3, lines.size)
  }

  @Test fun newsWithNoStoriesIsNull() {
    assertNull(WebParse.news("""{"news":[]}""", LocalDate.of(2026, 12, 20), 500))
    assertNull(WebParse.news("""{"tfa":{}}""", LocalDate.of(2026, 12, 20), 500))
  }

  @Test fun webCodeBecomesPlainText() {
    assertEquals(
      "Fish & chips for <two>",
      WebParse.plainText("<p>Fish &amp; chips&nbsp;for&#x20;&lt;two&gt;</p><!-- hidden -->"),
    )
    assertEquals("Tom’s “quote”", WebParse.plainText("Tom&rsquo;s &ldquo;quote&rdquo;"))
    assertEquals("a &unknown; b", WebParse.plainText("a &unknown; b"))
  }

  @Test fun numbersAreShortAndReadable() {
    assertEquals("21.3", WebParse.number(21.3))
    assertEquals("0.5", WebParse.number(0.5))
    assertEquals("0", WebParse.number(0.0))
    assertEquals("-3.5", WebParse.number(-3.5))
    assertEquals("100", WebParse.number(100.0))
    assertEquals("1234.57", WebParse.number(1234.5678))
    assertEquals("0.272294", WebParse.number(1.0 / 3.6725))
  }

  @Test fun weatherCodesHaveWords() {
    assertEquals("clear sky", WebParse.describe(0))
    assertEquals("rain", WebParse.describe(63))
    assertEquals("thunderstorm", WebParse.describe(95))
    assertEquals("unknown conditions", WebParse.describe(999))
  }

  @Test fun longTextIsCutAtTheEndOfASentence() {
    val text = "First sentence. Second sentence. Third sentence."
    assertEquals(text, WebParse.cut(text, 100))
    assertEquals("First sentence. Second sentence.", WebParse.cut(text, 35))
    val run = "a".repeat(100)
    assertEquals("a".repeat(50) + "…", WebParse.cut(run, 50))
  }

  @Test fun sourceShowsJustTheSite() {
    assertEquals("example.com", WebSource("x", "https://www.example.com/page").site)
    assertEquals("en.wikipedia.org", WebSource("x", "https://en.wikipedia.org/wiki/Dubai").site)
    assertNotNull(WebSource("x", "not a web address").site)
  }

  @Test fun rssHeadlinesAreReadNewestFirst() {
    val xml = """<?xml version="1.0"?><rss><channel><title>x</title>
      <item><title><![CDATA[Older story - BBC]]></title><pubDate>Sun, 20 Dec 2026 08:00:00 GMT</pubDate>
        <description>&lt;a href="x"&gt;Older story&lt;/a&gt;</description></item>
      <item><title>Newer &amp; bigger story</title><pubDate>Sun, 20 Dec 2026 15:30:00 GMT</pubDate>
        <description><![CDATA[<p>Details of it.</p>]]></description></item>
      </channel></rss>"""
    val f = WebParse.rss(xml, "BBC News: world", "https://www.bbc.co.uk/news/world", 2000, java.time.Instant.parse("2026-12-20T16:00:00Z"))!!
    val lines = f.text.lines()
    assertEquals("BBC News: world", f.title)
    assertTrue(f.text, lines[0].contains("20 Dec 2026 16:00 UTC"))
    assertTrue(f.text, lines[1].startsWith("- Newer & bigger story (20 Dec 2026 15:30 UTC) — Details of it."))
    assertTrue(f.text, lines[2].startsWith("- Older story - BBC (20 Dec 2026 08:00 UTC)"))
  }

  @Test fun rssWithNoStoriesIsNull() {
    assertNull(WebParse.rss("<rss><channel></channel></rss>", "x", "https://x", 500, java.time.Instant.now()))
    assertNull(WebParse.rss("not xml at all", "x", "https://x", 500, java.time.Instant.now()))
  }
}
