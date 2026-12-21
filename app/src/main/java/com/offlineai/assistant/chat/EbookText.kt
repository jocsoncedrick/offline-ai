package com.offlineai.assistant.chat

import com.offlineai.assistant.readUpTo
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/**
 * Reads the words of an e-book (.epub) on the phone, chapter by chapter in reading order. An
 * .epub file is a zip archive of web pages; META-INF/container.xml names the package file,
 * whose "spine" lists the chapters in order. Books locked with DRM can't be read.
 */
object EbookText {
  /** The most of the book that is read in all, so a damaged or hostile file can't fill memory. */
  const val MAX_BYTES = 30_000_000

  /** Thrown for a book that is locked (DRM), so the person is told why it can't be read. */
  class Locked : Exception()

  private val KEPT = Regex(".*\\.(xhtml|html|htm|opf|xml)$", RegexOption.IGNORE_CASE)

  /** The book's text, or null if the file is not an e-book. */
  fun extract(input: InputStream, maxChars: Int): String? {
    val files = mutableMapOf<String, ByteArray>()
    var total = 0
    var locked = false
    ZipInputStream(input).use { zip ->
      while (total < MAX_BYTES) {
        val entry = zip.nextEntry ?: break
        if (entry.name == "META-INF/encryption.xml") locked = true
        if (!KEPT.matches(entry.name)) continue
        val bytes = zip.readUpTo(MAX_BYTES - total)
        total += bytes.size
        files[entry.name] = bytes
      }
    }
    val container = files["META-INF/container.xml"] ?: return null
    val opfPath = firstAttribute(container, "rootfile", "full-path") ?: return null
    val opf = files[opfPath] ?: return null
    // Fonts alone are often "encrypted" to stop copying; only locked chapters matter.
    if (locked && isTextLocked(files["META-INF/encryption.xml"])) throw Locked()
    val folder = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }

    val out = StringBuilder()
    for (href in spine(opf)) {
      val html = files[resolve(folder, href)] ?: continue
      val text = PageText.extract(String(html, Charsets.UTF_8), maxChars, withTitle = false)
      if (text.isBlank()) continue
      if (out.isNotEmpty()) out.append("\n\n")
      out.append(text)
      if (out.length >= maxChars) break
    }
    return out.toString().take(maxChars)
  }

  private fun isTextLocked(encryption: ByteArray?): Boolean {
    if (encryption == null) return false
    val text = String(encryption, Charsets.UTF_8)
    return Regex("URI=\"[^\"]*\\.(xhtml|html|htm)\"", RegexOption.IGNORE_CASE).containsMatchIn(text)
  }

  /** "OEBPS/" + "Text/ch1.xhtml#top" → "OEBPS/Text/ch1.xhtml", with "../" and %20 worked out. */
  internal fun resolve(folder: String, href: String): String {
    val path = URLDecoder.decode(href.substringBefore('#').replace("+", "%2B"), "UTF-8")
    val parts = ArrayDeque<String>()
    for (p in (folder + path).split('/')) {
      when (p) {
        "", "." -> {}
        ".." -> parts.removeLastOrNull()
        else -> parts.addLast(p)
      }
    }
    return parts.joinToString("/")
  }

  /** The chapters' file names in reading order. */
  private fun spine(opf: ByteArray): List<String> {
    val items = mutableMapOf<String, String>()
    val order = mutableListOf<String>()
    parse(
      opf,
      object : DefaultHandler() {
        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          when (local) {
            "item" -> {
              val id = attrs?.getValue("id")
              val href = attrs?.getValue("href")
              if (id != null && href != null) items[id] = href
            }
            "itemref" -> {
              if (attrs?.getValue("linear") != "no") attrs?.getValue("idref")?.let { order += it }
            }
          }
        }
      },
    )
    return order.mapNotNull { items[it] }
  }

  private fun firstAttribute(xml: ByteArray, element: String, attribute: String): String? {
    var found: String? = null
    parse(
      xml,
      object : DefaultHandler() {
        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          if (found == null && local == element) found = attrs?.getValue(attribute)
        }
      },
    )
    return found
  }

  private fun parse(xml: ByteArray, handler: DefaultHandler) {
    val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
    // A book never needs a DTD; refusing one keeps outside files from being read.
    runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    factory.newSAXParser().parse(InputSource(ByteArrayInputStream(xml)), handler)
  }
}
