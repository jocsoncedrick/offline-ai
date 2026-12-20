package com.offlineai.assistant

import com.offlineai.assistant.chat.PptText
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PptTextTest {
  private fun file(name: String) =
    requireNotNull(javaClass.classLoader!!.getResourceAsStream("files/$name")) { "missing $name" }

  @Test
  fun readsSlidesAndSpeakerNotes() {
    // Saved as "PowerPoint 97-2003" by LibreOffice: a title and two bullets with speaker notes,
    // then a second slide with Arabic text. Only the slides stream is kept, to keep the file small.
    val text = file("plan.ppt").use { PptText.extract(it, 1_000_000) }!!
    assertEquals(
      "Slide 1\n" +
        "Quarterly plan\n" +
        "Open the Al Barsha branch\n" +
        "Hire two drivers\n" +
        "Notes: Mention the café budget\n" +
        "\n" +
        "Slide 2\n" +
        "Costs\n" +
        "Rent AED 85,000 – مرحبا",
      text,
    )
  }

  @Test
  fun stopsAtTheLimit() {
    val text = file("plan.ppt").use { PptText.extract(it, 30) }!!
    assertEquals(30, text.length)
    assertTrue(text.startsWith("Slide 1\nQuarterly plan"))
  }

  @Test
  fun otherFilesAreNotPresentations() {
    assertNull(PptText.extract(ByteArrayInputStream("hello".toByteArray()), 100))
    // An old Word file is an Office container too, but has no slides.
    assertNull(file("tenancy.doc").use { PptText.extract(it, 100) })
  }
}
