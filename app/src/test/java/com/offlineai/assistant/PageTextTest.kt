package com.offlineai.assistant

import com.offlineai.assistant.chat.PageText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTextTest {
  private val page =
    """
    <!DOCTYPE html>
    <html><head><title>Opening hours &amp; prices</title>
    <style>body { color: red }</style><script>var tracking = "lots of code";</script></head>
    <body>
      <h1>Opening hours &amp; prices</h1>
      <p>We are open <b>every day</b>.</p>
      <!-- old note -->
      <ul><li>Adults: 50 AED</li><li>Children&nbsp;free</li></ul>
      <table><tr><th>Day</th><th>Hours</th></tr><tr><td>Friday</td><td>2 PM to 10 PM</td></tr></table>
      <script>more();</script>
    </body></html>
    """.trimIndent()

  @Test fun keepsTheWordsAndLeavesOutTheCode() {
    assertEquals(
      "Opening hours & prices\nWe are open every day.\n- Adults: 50 AED\n- Children free\n" +
        "Day | Hours\nFriday | 2 PM to 10 PM",
      PageText.extract(page, 10_000),
    )
  }

  @Test fun onlyBigPagesAreCutDown() {
    val big = page + " ".repeat(PageText.KEEP_CODE_UNDER)
    assertTrue(PageText.isSavedPage("hours.html", big))
    assertTrue(PageText.isSavedPage("download.txt", big))
    // A small page someone wants help with keeps its code.
    assertFalse(PageText.isSavedPage("index.html", page))
    assertFalse(PageText.isSavedPage("notes.txt", "a < b and c > d. ".repeat(2_000)))
  }
}
