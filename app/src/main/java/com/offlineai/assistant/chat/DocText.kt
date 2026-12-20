package com.offlineai.assistant.chat

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Reads the text of an old Word file (.doc, Word 97 to 2003, and most .doc files saved by other
 * apps) on the phone. The text sits in the "WordDocument" stream in pieces, and a table of
 * pieces in the "1Table" or "0Table" stream says where each one starts and whether it is stored
 * as one byte per letter or as Unicode. Only the main text is read, not headers or comments.
 * Field codes (such as page numbers) give their shown result, table cells are separated by " | ".
 */
object DocText {
  /** Thrown for a Word file that is locked with a password. */
  class Locked : Exception("The document is password-protected")

  private val CP1252: Charset = Charset.forName("windows-1252")

  /** The text, or null if [input] is not an old Word file. Throws [Locked] for a locked one. */
  fun extract(input: InputStream, maxChars: Int): String? {
    val ole = OleFile.open(input) ?: return null
    val doc = ole.stream("WordDocument") ?: return null
    if (doc.size < 0x200) return null
    val b = ByteBuffer.wrap(doc).order(ByteOrder.LITTLE_ENDIAN)
    if ((b.getShort(0).toInt() and 0xFFFF) != 0xA5EC) return null
    val flags = b.getShort(0x0A).toInt() and 0xFFFF
    if (flags and 0x0100 != 0) throw Locked()
    val nFib = b.getShort(0x02).toInt() and 0xFFFF

    val raw =
      if (nFib >= 0x00C1) word97(ole, doc, b, flags) ?: return null
      else {
        // Word 6 and 95: the text is in one run, one byte per letter.
        val fcMin = b.getInt(0x18)
        val fcMac = b.getInt(0x1C)
        if (fcMin < 0 || fcMac <= fcMin || fcMac > doc.size) return null
        String(doc, fcMin, fcMac - fcMin, CP1252)
      }
    return clean(raw).take(maxChars)
  }

  private fun word97(ole: OleFile, doc: ByteArray, b: ByteBuffer, flags: Int): String? {
    val table = ole.stream(if (flags and 0x0200 != 0) "1Table" else "0Table") ?: return null
    val ccpText = b.getInt(0x4C)
    val fcClx = b.getInt(0x1A2)
    val lcbClx = b.getInt(0x1A6)
    if (fcClx < 0 || lcbClx <= 0 || fcClx.toLong() + lcbClx > table.size) return null
    val t = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN)
    // Skip any formatting blocks (0x01) to reach the piece table (0x02).
    var at = fcClx
    val end = fcClx + lcbClx
    while (at < end && table[at].toInt() == 0x01) {
      if (at + 3 > end) return null
      at += 3 + (t.getShort(at + 1).toInt() and 0xFFFF)
    }
    if (at + 5 > end || table[at].toInt() != 0x02) return null
    val lcb = t.getInt(at + 1)
    val plc = at + 5
    if (lcb < 16 || plc.toLong() + lcb > end) return null
    val pieces = (lcb - 4) / 12
    val out = StringBuilder()
    val wanted = if (ccpText > 0) ccpText else Int.MAX_VALUE
    for (i in 0 until pieces) {
      val cpStart = t.getInt(plc + i * 4)
      val cpEnd = t.getInt(plc + (i + 1) * 4)
      if (cpStart >= wanted) break
      val count = (minOf(cpEnd, wanted) - cpStart)
      if (count <= 0) continue
      val pcd = plc + (pieces + 1) * 4 + i * 8
      val fcRaw = t.getInt(pcd + 2)
      val compressed = fcRaw and 0x40000000 != 0
      if (compressed) {
        val fc = (fcRaw and 0x3FFFFFFF) / 2
        if (fc < 0 || fc.toLong() + count > doc.size) return null
        out.append(String(doc, fc, count, CP1252))
      } else {
        val fc = fcRaw and 0x3FFFFFFF
        if (fc < 0 || fc.toLong() + count * 2L > doc.size) return null
        out.append(String(doc, fc, count * 2, Charsets.UTF_16LE))
      }
      if (out.length > OleFile.MAX_BYTES) break
    }
    return out.toString()
  }

  /**
   * Turns Word's special characters into plain text: paragraph marks into new lines, table cells
   * into one line per row with " | " between cells, and fields into what they show.
   */
  internal fun clean(raw: String): String {
    val out = StringBuilder(raw.length)
    // For each open field: whether its code part (hidden) is still being read.
    val fields = ArrayDeque<Boolean>()
    var line = StringBuilder()
    val cells = mutableListOf<String>()
    // How many cells the rows of the current table have, once one row has ended.
    var columns = 0
    var afterCell = false
    for (c in raw) {
      when (c) {
        '\u0013' -> fields.addLast(true)
        '\u0014' -> if (fields.isNotEmpty()) { fields.removeLast(); fields.addLast(false) }
        '\u0015' -> fields.removeLastOrNull()
        else -> {
          if (fields.any { it }) continue
          when (c) {
            '\r', '\u000B', '\u000C', '\u000E' -> {
              afterCell = false
              if (cells.isNotEmpty()) line.append(' ')
              else {
                out.append(line.toString().trim()).append('\n')
                line = StringBuilder()
                columns = 0
              }
            }
            '\u0007' -> {
              // Each cell ends with this mark, and each row with one more, after its last cell.
              val text = line.toString().replace(Regex("\\s+"), " ").trim()
              line = StringBuilder()
              if (text.isEmpty() && afterCell && (columns == 0 || cells.size >= columns)) {
                out.append(cells.joinToString(" | ")).append('\n')
                if (columns == 0) columns = cells.size
                cells.clear()
                afterCell = false
              } else {
                cells.add(text)
                afterCell = true
              }
            }
            '\t', '\u00A0' -> { afterCell = false; line.append(' ') }
            '\u001E' -> { afterCell = false; line.append('-') }
            '\u001F', '\u00AD' -> Unit
            else -> if (c >= ' ') { afterCell = false; line.append(c) }
          }
        }
      }
    }
    if (cells.isNotEmpty()) out.append(cells.joinToString(" | ")).append('\n')
    out.append(line.toString().trim())
    return out.toString()
      .lines()
      .joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
      .replace(Regex("\\n{3,}"), "\n\n")
      .trim()
  }
}
