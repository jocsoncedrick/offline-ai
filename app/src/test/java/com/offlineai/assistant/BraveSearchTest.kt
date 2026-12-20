package com.offlineai.assistant

import com.offlineai.assistant.web.BraveSearch
import com.offlineai.assistant.web.KeyCheck
import com.offlineai.assistant.web.SearchProviders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BraveSearchTest {
  /** A shortened copy of the shape Brave's web search answers with. */
  private val answer =
    """{"type":"search","query":{"original":"lakers next game"},
      "web":{"type":"search","results":[
        {"title":"Los Angeles <strong>Lakers</strong> Schedule 2026-27","url":"https://www.nba.com/lakers/schedule",
         "description":"The <strong>Lakers</strong> host the Warriors on Monday, December 21 at 7:30 PM PT.",
         "age":"2 days ago",
         "extra_snippets":["Tickets for every home game at Crypto.com Arena.","The Lakers host the Warriors on Monday, December 21 at 7:30 PM PT."]},
        {"title":"Lakers news &amp; scores","url":"https://www.espn.com/nba/team/_/name/lal",
         "description":"Latest Lakers news, scores and stats."},
        {"title":"No address","url":"","description":"Skipped."},
        {"title":"Empty","url":"https://example.com/empty","description":""}
      ]}}"""

  @Test fun webResultsBecomeFindings() {
    val found = BraveSearch.parseBrave(answer, 1000)
    assertEquals(2, found.size)
    assertEquals("Los Angeles Lakers Schedule 2026-27", found[0].title)
    assertEquals("https://www.nba.com/lakers/schedule", found[0].url)
    val text = found[0].text
    assertTrue(text, text.startsWith("(2 days ago) The Lakers host the Warriors on Monday"))
    assertTrue(text, text.contains("Tickets for every home game"))
    // A snippet that repeats the description is not read twice.
    assertEquals(1, Regex("host the Warriors").findAll(text).count())
    assertEquals("Lakers news & scores", found[1].title)
    assertEquals("nba.com", found[0].source.site)
  }

  @Test fun anAnswerWithoutWebResultsIsEmpty() {
    assertTrue(BraveSearch.parseBrave("""{"type":"search"}""", 500).isEmpty())
    assertTrue(BraveSearch.parseBrave("""{"web":{"results":[]}}""", 500).isEmpty())
  }

  @Test fun longTextIsCut() {
    val long = """{"web":{"results":[{"title":"T","url":"https://a.com","description":"${"word ".repeat(400)}"}]}}"""
    assertTrue(BraveSearch.parseBrave(long, 300)[0].text.length <= 301)
  }

  @Test fun theKeyGoesOnlyInTheHeader() {
    val request = BraveSearch("secret-key").request("lakers next game", 4)
    assertTrue(request.url, request.url.startsWith("https://api.search.brave.com/res/v1/web/search?q=lakers+next+game"))
    assertTrue(request.url, request.url.contains("count=4"))
    assertTrue(request.url, !request.url.contains("secret-key"))
    assertEquals("secret-key", request.headers["X-Subscription-Token"])
  }

  @Test fun noKeyMeansNoProvider() {
    assertNull(SearchProviders.create(SearchProviders.BRAVE, null))
    assertNull(SearchProviders.create(SearchProviders.BRAVE, "   "))
    assertNull(SearchProviders.create("unknown", "key"))
    assertEquals("brave", SearchProviders.create(SearchProviders.BRAVE, " key ")?.id)
  }

  @Test fun statusCodesSayWhatHappenedToTheKey() {
    assertEquals(KeyCheck.WORKS, SearchProviders.check(200))
    assertEquals(KeyCheck.REFUSED, SearchProviders.check(401))
    assertEquals(KeyCheck.REFUSED, SearchProviders.check(422))
    assertEquals(KeyCheck.BUSY, SearchProviders.check(429))
    assertEquals(KeyCheck.UNREACHABLE, SearchProviders.check(503))
  }
}
