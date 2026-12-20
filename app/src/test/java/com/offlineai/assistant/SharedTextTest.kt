package com.offlineai.assistant

import com.offlineai.assistant.chat.FileKinds
import com.offlineai.assistant.chat.SharedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextTest {
  @Test
  fun nothingSharedGivesNothing() {
    assertNull(SharedText.compose(null, null))
    assertNull(SharedText.compose("  ", "\n"))
  }

  @Test
  fun subjectGoesAboveTheText() {
    assertEquals(
      "Dubai Metro hours\nhttps://example.com/metro",
      SharedText.compose("Dubai Metro hours", "https://example.com/metro"),
    )
  }

  @Test
  fun subjectIsNotRepeated() {
    assertEquals(
      "Dubai Metro hours: https://example.com/metro",
      SharedText.compose("Dubai metro hours", "Dubai Metro hours: https://example.com/metro"),
    )
  }

  @Test
  fun onlyOneOfThem() {
    assertEquals("Hello", SharedText.compose(null, " Hello "))
    assertEquals("Title", SharedText.compose("Title", ""))
  }

  @Test
  fun longTextIsCut() {
    assertEquals(SharedText.MAX_CHARS, SharedText.compose(null, "a".repeat(20_000))!!.length)
  }

  @Test
  fun sharedFilesWithoutAnEndingGetOne() {
    val excel = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    assertEquals("Budget.xlsx", FileKinds.withExtension("Budget", excel))
    assertEquals("Budget.XLSX", FileKinds.withExtension("Budget.XLSX", excel))
    assertEquals("book.epub", FileKinds.withExtension("book", "application/epub+zip"))
    assertEquals("notes.txt", FileKinds.withExtension("notes.txt", "text/plain"))
    assertEquals("file", FileKinds.withExtension("file", null))
  }

  @Test
  fun aSharedPageAsksAboutIt() {
    assertEquals(
      "Summarise this page:\nDubai Metro hours\nhttps://example.com/metro",
      SharedText.compose("Dubai Metro hours", "https://example.com/metro", "Summarise this page:"),
    )
    assertEquals(
      "Summarise this page:\nhttps://example.com/metro",
      SharedText.compose(null, " https://example.com/metro ", "Summarise this page:"),
    )
    // A quote with a link in it is left as it is.
    assertEquals(
      "Look at this https://example.com/metro",
      SharedText.compose(null, "Look at this https://example.com/metro", "Summarise this page:"),
    )
  }
}
