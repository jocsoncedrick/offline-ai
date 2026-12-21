package com.offlineai.assistant

import com.offlineai.assistant.chat.ChatWord
import com.offlineai.assistant.chat.WordText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatWordTest {
  private val text =
    "Trip <plan> & costs\nOff-Grid AI chat, 20 December 2026, 17:30\n\nYou:\nWhat should I pack?\n\n" +
      "Off-Grid AI:\nSunscreen, a hat & water.\n\nYou:\nكيف الجو في دبي؟\n"

  private fun save(): ByteArray = ByteArrayOutputStream().also { ChatWord.write(text, it) }.toByteArray()

  @Test
  fun savedFileIsAWordDocumentThatReadsBack() {
    val names = mutableListOf<String>()
    ZipInputStream(ByteArrayInputStream(save())).use { z ->
      while (true) names.add((z.nextEntry ?: break).name)
    }
    assertEquals(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), names)
    val back = WordText.extract(ByteArrayInputStream(save()), 10_000)!!
    assertTrue(back.contains("Trip <plan> & costs"))
    assertTrue(back.contains("Sunscreen, a hat & water."))
    assertTrue(back.contains("كيف الجو في دبي؟"))
  }

  @Test
  fun documentIsWellFormedWithBoldNamesAndRightToLeftArabic() {
    val xml = ChatWord.document(text)
    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
    assertTrue(xml.contains("<w:rPr><w:b/></w:rPr><w:t xml:space=\"preserve\">You:</w:t>"))
    assertTrue(xml.contains("<w:pPr><w:bidi/></w:pPr><w:r><w:rPr><w:rtl/></w:rPr><w:t xml:space=\"preserve\">كيف"))
    assertTrue(xml.contains("Trip &lt;plan&gt; &amp; costs"))
  }
}
