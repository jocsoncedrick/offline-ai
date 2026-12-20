package com.offlineai.assistant

import com.offlineai.assistant.chat.SlidesText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlidesTextTest {
  private fun zip(vararg files: Pair<String, String>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { z ->
      for ((name, text) in files) {
        z.putNextEntry(ZipEntry(name))
        z.write(text.toByteArray())
        z.closeEntry()
      }
    }
    return out.toByteArray()
  }

  private val ns =
    "xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" " +
      "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""

  private fun slide(vararg paragraphs: String) =
    "<p:sld $ns><p:cSld><p:spTree><p:sp><p:txBody>" +
      paragraphs.joinToString("") { "<a:p>$it</a:p>" } +
      "</p:txBody></p:sp></p:spTree></p:cSld></p:sld>"

  @Test fun readsSlidesInOrderWithTheirNotes() {
    val file =
      zip(
        "ppt/slides/slide10.xml" to slide("<a:r><a:t>Thanks</a:t></a:r>"),
        "ppt/slides/slide2.xml" to
          slide("<a:r><a:t>Sales </a:t></a:r><a:r><a:t>up 12%</a:t></a:r>", "", "<a:r><a:t>Next steps</a:t></a:r>"),
        "ppt/slides/slide1.xml" to slide("<a:r><a:t>Quarter</a:t></a:r><a:br/><a:r><a:t>review</a:t></a:r>"),
        "ppt/notesSlides/notesSlide2.xml" to
          "<p:notes $ns><p:cSld><a:p><a:r><a:t>Mention the new shop.</a:t></a:r></a:p>" +
            "<a:p><a:r><a:t>2</a:t></a:r></a:p></p:cSld></p:notes>",
      )
    assertEquals(
      "Slide 1\nQuarter review\n\nSlide 2\nSales up 12%\nNext steps\nNotes: Mention the new shop.\n\nSlide 10\nThanks",
      SlidesText.extract(ByteArrayInputStream(file), 10_000),
    )
  }

  @Test fun stopsAtTheLimitAndRefusesOtherFiles() {
    val many = (1..200).map { "ppt/slides/slide$it.xml" to slide("<a:r><a:t>Point number $it</a:t></a:r>") }
    val text = SlidesText.extract(ByteArrayInputStream(zip(*many.toTypedArray())), 300)!!
    assertEquals(300, text.length)
    assertNull(SlidesText.extract(ByteArrayInputStream(zip("xl/workbook.xml" to "<x/>")), 100))
  }
}
