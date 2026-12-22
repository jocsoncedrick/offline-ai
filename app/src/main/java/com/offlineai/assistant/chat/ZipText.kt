package com.offlineai.assistant.chat

import com.offlineai.assistant.readUpTo
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Reads the text files inside a .zip archive, such as a WhatsApp "Export chat" file or a folder
 * of notes, invites (.ics), contacts (.vcf) and Rich Text files (.rtf). Each text file comes through under a "File: name" line; pictures, voice notes and
 * other files are left out and counted at the end.
 */
object ZipText {
  /** The most bytes read from the archive's text files in all. */
  const val MAX_BYTES = 2_000_000

  /** The most entries looked at, so an archive of thousands of tiny files can't stall the phone. */
  const val MAX_ENTRIES = 2_000

  private val TEXT_ENDINGS =
    listOf(".txt", ".md", ".csv", ".tsv", ".json", ".xml", ".html", ".htm", ".log", ".srt", ".vtt", ".ini", ".yaml", ".yml",
      ".rtf", ".ics", ".vcf")

  /** The archive's text, or null when it holds no text file (or is not a zip archive). */
  fun extract(input: InputStream, maxChars: Int): String? {
    val out = Collector(maxChars)
    ZipInputStream(input).use { zip ->
      while (out.wantsMore()) {
        val entry = zip.nextEntry ?: break
        out.add(entry.name, entry.isDirectory) { limit -> zip.readUpTo(limit) }
      }
    }
    return out.result()
  }

  /**
   * Gathers the text files of any kind of archive (.zip, .7z, .tar), one entry at a time, within
   * [MAX_ENTRIES], [MAX_BYTES] and the character limit.
   */
  class Collector(private val maxChars: Int) {
    private val out = StringBuilder()
    private var total = 0
    private var other = 0
    private var seen = 0

    fun wantsMore(): Boolean = seen < MAX_ENTRIES && total < MAX_BYTES && out.length < maxChars

    /** Looks at one entry; [read] gives up to the number of bytes asked for. */
    fun add(path: String, isDirectory: Boolean, read: (Int) -> ByteArray) {
      seen++
      if (isDirectory) return
      val name = path.substringAfterLast('/')
      // Mac archives carry hidden copies of every file: they are not the person's files.
      if (path.startsWith("__MACOSX/") || name.startsWith(".") || name.isEmpty()) return
      if (TEXT_ENDINGS.none { name.lowercase().endsWith(it) }) {
        other++
        return
      }
      val bytes = read(MAX_BYTES - total)
      total += bytes.size
      var text = TextDecoding.decode(bytes) ?: return
      text =
        when {
          PageText.isSavedPage(name, text) -> PageText.extract(text, maxChars)
          RtfText.isRtf(text) -> RtfText.extract(text, maxChars)
          CalendarText.isCalendar(text) || CalendarText.isContact(text) ->
            CalendarText.extract(text, maxChars).ifBlank { text }
          WhatsAppText.isChat(text) -> WhatsAppText.compact(text).ifBlank { text }
          SubtitleText.isSubtitles(text) -> SubtitleText.compact(text).ifBlank { text }
          else -> text
        }
      if (text.isBlank()) return
      if (out.isNotEmpty()) out.append("\n\n")
      out.append("File: ").append(path.removePrefix("./")).append('\n').append(text.trim())
    }

    fun result(): String? {
      if (out.isEmpty()) return null
      if (other > 0 && out.length < maxChars) {
        out.append("\n\n(").append(other).append(if (other == 1) " other file" else " other files")
        out.append(" in the archive, such as pictures, could not be read.)")
      }
      return out.toString().take(maxChars)
    }
  }
}
