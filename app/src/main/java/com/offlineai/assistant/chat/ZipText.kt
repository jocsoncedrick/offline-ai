package com.offlineai.assistant.chat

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
    val out = StringBuilder()
    var total = 0
    var other = 0
    var seen = 0
    ZipInputStream(input).use { zip ->
      while (seen < MAX_ENTRIES && total < MAX_BYTES && out.length < maxChars) {
        val entry = zip.nextEntry ?: break
        seen++
        if (entry.isDirectory) continue
        val name = entry.name.substringAfterLast('/')
        // Mac archives carry hidden copies of every file: they are not the person's files.
        if (entry.name.startsWith("__MACOSX/") || name.startsWith(".")) continue
        if (TEXT_ENDINGS.none { name.lowercase().endsWith(it) }) {
          other++
          continue
        }
        val bytes = zip.readNBytes(MAX_BYTES - total)
        total += bytes.size
        var text = TextDecoding.decode(bytes) ?: continue
        text =
          when {
            PageText.isSavedPage(name, text) -> PageText.extract(text, maxChars)
            RtfText.isRtf(text) -> RtfText.extract(text, maxChars)
            CalendarText.isCalendar(text) || CalendarText.isContact(text) ->
              CalendarText.extract(text, maxChars).ifBlank { text }
            else -> text
          }
        if (text.isBlank()) continue
        if (out.isNotEmpty()) out.append("\n\n")
        out.append("File: ").append(entry.name).append('\n').append(text.trim())
      }
    }
    if (out.isEmpty()) return null
    if (other > 0 && out.length < maxChars) {
      out.append("\n\n(").append(other).append(if (other == 1) " other file" else " other files")
      out.append(" in the archive, such as pictures, could not be read.)")
    }
    return out.toString().take(maxChars)
  }
}
