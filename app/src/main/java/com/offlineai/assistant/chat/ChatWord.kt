package com.offlineai.assistant.chat

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Saves a chat's text (from [ChatExport.plainText]) as a Word document (.docx) that Word,
 * Google Docs and LibreOffice open. The title and "You:" and "Off-Grid AI:" lines are bold, and
 * lines written mostly in Arabic or Hebrew run right to left.
 */
object ChatWord {
  fun write(text: String, out: OutputStream) {
    val zip = ZipOutputStream(out)
    fun put(name: String, body: String) {
      zip.putNextEntry(ZipEntry(name))
      zip.write(body.toByteArray(Charsets.UTF_8))
      zip.closeEntry()
    }
    put(
      "[Content_Types].xml",
      "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" " +
        "ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "</Types>",
    )
    put(
      "_rels/.rels",
      "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" " +
        "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" " +
        "Target=\"word/document.xml\"/></Relationships>",
    )
    put("word/document.xml", document(text))
    zip.finish()
    zip.flush()
  }

  /** The body of the document: one paragraph for each line of [text]. */
  fun document(text: String): String {
    val body = StringBuilder()
    text.trimEnd().lines().forEachIndexed { i, line ->
      val title = i == 0
      val bold = title || line == "You:" || line == "Off-Grid AI:" || line.startsWith("--- ")
      val rtl = isRightToLeft(line)
      body.append("<w:p>")
      if (rtl) body.append("<w:pPr><w:bidi/></w:pPr>")
      if (line.isNotEmpty()) {
        body.append("<w:r>")
        if (bold || rtl) {
          body.append("<w:rPr>")
          if (bold) body.append("<w:b/>")
          if (title) body.append("<w:sz w:val=\"32\"/>")
          if (rtl) body.append("<w:rtl/>")
          body.append("</w:rPr>")
        }
        body.append("<w:t xml:space=\"preserve\">").append(escape(line)).append("</w:t></w:r>")
      }
      body.append("</w:p>")
    }
    return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
      "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
      "<w:body>$body</w:body></w:document>"
  }

  private fun isRightToLeft(line: String): Boolean {
    val letters = line.filter { it.isLetter() }
    if (letters.isEmpty()) return false
    val rtl =
      letters.count {
        val d = Character.getDirectionality(it)
        d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
      }
    return rtl * 2 > letters.length
  }

  /** XML-safe text: markup characters escaped and characters XML can't hold dropped. */
  private fun escape(s: String): String {
    val out = StringBuilder(s.length)
    for (c in s) {
      when {
        c == '&' -> out.append("&amp;")
        c == '<' -> out.append("&lt;")
        c == '>' -> out.append("&gt;")
        c == '"' -> out.append("&quot;")
        c == '\t' -> out.append(' ')
        c < ' ' || c == '\uFFFE' || c == '\uFFFF' -> {}
        else -> out.append(c)
      }
    }
    return out.toString()
  }
}
