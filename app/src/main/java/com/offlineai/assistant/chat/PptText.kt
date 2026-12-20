package com.offlineai.assistant.chat

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Reads the words of an old PowerPoint file (.ppt, PowerPoint 97 to 2003) on the phone, in the
 * same layout as [SlidesText]: "Slide 1" and its lines, then its speaker notes. The
 * "PowerPoint Document" stream is a tree of records. Titles and bullet points usually sit in the
 * slide list near its start, one group per slide; text boxes, and the text of files saved by
 * some other apps, sit in each slide's own record. Masters (the "Click to edit" layouts) are
 * left out, and so are pictures and charts.
 */
object PptText {
  /** Thrown for a presentation that is locked with a password. */
  class Locked : Exception("The presentation is password-protected")

  private val CP1252: Charset = Charset.forName("windows-1252")

  private const val SLIDE_LIST = 0x0FF0
  private const val SLIDE_PERSIST = 0x03F3
  private const val SLIDE = 0x03EE
  private const val NOTES = 0x03F0
  private const val DOCUMENT = 0x03E8
  private const val NOTES_ATOM = 0x03F1
  private const val TEXT_HEADER = 0x0F9F
  private const val TEXT_CHARS = 0x0FA0
  private const val TEXT_BYTES = 0x0FA8

  /** Text types in a text header: 2 is the body of the speaker notes. */
  private const val NOTES_BODY = 2

  /** The presentation as text, or null if [input] is not an old PowerPoint file. */
  fun extract(input: InputStream, maxChars: Int): String? {
    val ole = OleFile.open(input) ?: return null
    if (ole.has("EncryptedSummary")) throw Locked()
    val doc = ole.stream("PowerPoint Document") ?: return null
    val texts = Texts()
    walk(doc, 0, doc.size, texts, Where.TOP, 0)

    val count = maxOf(texts.listSlides.size, texts.slideBoxes.size)
    if (count == 0) return null
    // Speaker notes by slide: matched by slide id, or in order when the ids are missing.
    val notesBySlide = List(count) { mutableListOf<String>() }
    val realNotes = texts.notesBoxes.indices.filter { texts.notesFor[it] != 0 }
    for ((n, box) in realNotes.withIndex()) {
      val id = texts.notesFor[box]
      val slide = texts.slideIds.indexOf(id).takeIf { id > 0 && it >= 0 } ?: n
      notesBySlide.getOrNull(slide)?.addAll(texts.notesBoxes[box])
    }
    val out = StringBuilder()
    for (i in 0 until count) {
      val lines =
        (texts.listSlides.getOrElse(i) { emptyList() } + texts.slideBoxes.getOrElse(i) { emptyList() })
          .flatMap { lines(it) }
          .distinct()
      val notes =
        (texts.listNotes.getOrElse(i) { emptyList() } + notesBySlide[i])
          .flatMap { lines(it) }
          .distinct()
      if (lines.isEmpty() && notes.isEmpty()) continue
      if (out.isNotEmpty()) out.append('\n')
      out.append("Slide ").append(i + 1).append('\n')
      lines.forEach { out.append(it).append('\n') }
      if (notes.isNotEmpty()) out.append("Notes: ").append(notes.joinToString(" ")).append('\n')
      if (out.length >= maxChars) break
    }
    return out.toString().trim().take(maxChars)
  }

  private enum class Where { TOP, SLIDE_LIST, NOTES_LIST, SLIDE, NOTES, SKIP }

  private class Texts {
    val listSlides = mutableListOf<MutableList<String>>()
    val listNotes = mutableListOf<MutableList<String>>()
    val slideBoxes = mutableListOf<MutableList<String>>()
    val notesBoxes = mutableListOf<MutableList<String>>()
    /** The slide id of each slide in the slide list, in order. */
    val slideIds = mutableListOf<Int>()
    /** For each notes record: the id of the slide it belongs to, 0 for the notes master. */
    val notesFor = mutableListOf<Int>()
    var textType = -1
  }

  private fun walk(d: ByteArray, from: Int, to: Int, texts: Texts, where: Where, depth: Int) {
    if (depth > 40) return
    val b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
    var at = from
    while (at + 8 <= to) {
      val verInstance = b.getShort(at).toInt() and 0xFFFF
      val type = b.getShort(at + 2).toInt() and 0xFFFF
      val len = b.getInt(at + 4)
      if (len < 0 || at + 8L + len > to) return
      val body = at + 8
      if (verInstance and 0x000F == 0x000F) {
        val instance = verInstance shr 4
        val inside =
          when {
            type == DOCUMENT && where == Where.TOP -> Where.TOP
            type == SLIDE_LIST && where == Where.TOP ->
              when (instance) {
                0 -> Where.SLIDE_LIST
                2 -> Where.NOTES_LIST
                else -> Where.SKIP
              }
            type == SLIDE && where == Where.TOP -> {
              texts.slideBoxes.add(mutableListOf())
              Where.SLIDE
            }
            type == NOTES && where == Where.TOP -> {
              texts.notesBoxes.add(mutableListOf())
              texts.notesFor.add(-1)
              Where.NOTES
            }
            where == Where.TOP -> Where.SKIP
            else -> where
          }
        if (inside != Where.SKIP) walk(d, body, body + len, texts, inside, depth + 1)
      } else {
        when (type) {
          SLIDE_PERSIST ->
            when (where) {
              Where.SLIDE_LIST -> {
                texts.listSlides.add(mutableListOf())
                texts.slideIds.add(if (len >= 16) b.getInt(body + 12) else -1)
              }
              Where.NOTES_LIST -> texts.listNotes.add(mutableListOf())
              else -> Unit
            }
          NOTES_ATOM ->
            if (where == Where.NOTES && len >= 4 && texts.notesFor.isNotEmpty()) {
              texts.notesFor[texts.notesFor.size - 1] = b.getInt(body)
            }
          TEXT_HEADER -> if (len >= 4) texts.textType = b.getInt(body)
          TEXT_CHARS, TEXT_BYTES -> {
            val text =
              if (type == TEXT_CHARS) String(d, body, len - len % 2, Charsets.UTF_16LE)
              else String(d, body, len, CP1252)
            val target =
              when (where) {
                Where.SLIDE_LIST -> texts.listSlides.lastOrNull()
                Where.NOTES_LIST -> texts.listNotes.lastOrNull()
                Where.SLIDE -> texts.slideBoxes.lastOrNull()
                Where.NOTES -> if (texts.textType == NOTES_BODY) texts.notesBoxes.lastOrNull() else null
                else -> null
              }
            target?.add(text)
          }
        }
      }
      at = body + len
    }
  }

  /** A text block's lines: PowerPoint ends each paragraph with a carriage return. */
  private fun lines(text: String): List<String> =
    text.split('\r', '\u000B', '\n')
      .map { it.replace(Regex("\\s+"), " ").trim() }
      // "*" stands for a slide number or date field.
      .filter { it.isNotEmpty() && it != "*" }
}
