package com.offlineai.assistant.chat

import com.offlineai.assistant.readUpTo
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/**
 * Reads the words of a PowerPoint file (.pptx) on the phone, so the AI can work with a
 * presentation. A .pptx file is a zip archive with one XML file per slide in ppt/slides/ and
 * the speaker notes in ppt/notesSlides/. Pictures and charts are left out. Old .ppt files are
 * read by [PptText].
 */
object SlidesText {
  /** The most XML that is read in all, so a damaged or hostile file can't fill memory. */
  const val MAX_XML_BYTES = 30_000_000

  private val SLIDE_FILE = Regex("ppt/slides/slide(\\d+)\\.xml")
  private val NOTES_FILE = Regex("ppt/notesSlides/notesSlide(\\d+)\\.xml")

  /**
   * The presentation as text: "Slide 1" and its lines, then its speaker notes if it has any.
   * Returns null if the file is not a PowerPoint presentation.
   */
  fun extract(input: InputStream, maxChars: Int): String? {
    val slides = sortedMapOf<Int, ByteArray>()
    val notes = mutableMapOf<Int, ByteArray>()
    var total = 0
    ZipInputStream(input).use { zip ->
      while (total < MAX_XML_BYTES) {
        val entry = zip.nextEntry ?: break
        val slide = SLIDE_FILE.matchEntire(entry.name)?.groupValues?.get(1)?.toInt()
        val note = NOTES_FILE.matchEntire(entry.name)?.groupValues?.get(1)?.toInt()
        if (slide == null && note == null) continue
        val bytes = zip.readUpTo(MAX_XML_BYTES - total)
        total += bytes.size
        if (slide != null) slides[slide] = bytes else notes[note!!] = bytes
      }
    }
    if (slides.isEmpty()) return null
    val out = StringBuilder()
    for ((number, xml) in slides) {
      val lines = paragraphs(xml)
      // A notes page repeats the slide number as text: only longer lines are real notes.
      val spoken = notes[number]?.let { paragraphs(it) }?.filter { it != number.toString() }.orEmpty()
      if (lines.isEmpty() && spoken.isEmpty()) continue
      if (out.isNotEmpty()) out.append('\n')
      out.append("Slide ").append(number).append('\n')
      lines.forEach { out.append(it).append('\n') }
      if (spoken.isNotEmpty()) out.append("Notes: ").append(spoken.joinToString(" ")).append('\n')
      if (out.length >= maxChars) break
    }
    return out.toString().trim().take(maxChars)
  }

  /** The text of each paragraph (a:p), with runs joined and empty paragraphs left out. */
  private fun paragraphs(xml: ByteArray): List<String> {
    val list = mutableListOf<String>()
    val current = StringBuilder()
    var inText = false
    val handler =
      object : DefaultHandler() {
        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          when (local) {
            "p" -> current.setLength(0)
            "t" -> inText = true
            "br" -> current.append(' ')
          }
        }

        override fun endElement(uri: String?, local: String?, qName: String?) {
          when (local) {
            "t" -> inText = false
            "p" -> {
              val line = current.toString().replace(Regex("\\s+"), " ").trim()
              if (line.isNotEmpty()) list.add(line)
            }
          }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
          if (inText) current.append(ch, start, length)
        }
      }
    val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
    // A presentation never needs a DTD; refusing one keeps outside files from being read.
    runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    factory.newSAXParser().parse(InputSource(ByteArrayInputStream(xml)), handler)
    return list
  }
}
