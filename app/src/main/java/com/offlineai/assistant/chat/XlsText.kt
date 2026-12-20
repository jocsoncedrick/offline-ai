package com.offlineai.assistant.chat

import java.io.InputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Reads the cells of an old Excel file (.xls, Excel 97 to 2003) on the phone, in the same layout
 * as [ExcelText]: each sheet under its name, one line per row, cells separated by " | ".
 * The workbook is a list of small records in the "Workbook" stream: the shared text table
 * (SST), the sheet list (BOUNDSHEET), and per sheet the cells (text, numbers and the saved
 * results of formulas). Formulas are not worked out again, and number formats such as dates
 * are not applied, as in [ExcelText].
 */
object XlsText {
  /** Thrown for a workbook that is locked with a password. */
  class Locked : Exception("The workbook is password-protected")

  private val CP1252: Charset = Charset.forName("windows-1252")

  private const val BOF = 0x0809
  private const val EOF = 0x000A
  private const val CONTINUE = 0x003C
  private const val FILEPASS = 0x002F
  private const val BOUNDSHEET = 0x0085
  private const val SST = 0x00FC
  private const val LABELSST = 0x00FD
  private const val LABEL = 0x0204
  private const val NUMBER = 0x0203
  private const val RK = 0x027E
  private const val MULRK = 0x00BD
  private const val FORMULA = 0x0006
  private const val STRING = 0x0207
  private const val BOOLERR = 0x0205

  private class Record(val type: Int, val start: Int, val data: ByteArray)

  private class Enough : RuntimeException()

  /** The workbook as text, or null if [input] is not an old Excel file. Throws [Locked] for a locked one. */
  fun extract(input: InputStream, maxChars: Int): String? {
    val ole = OleFile.open(input) ?: return null
    val book = ole.stream("Workbook") ?: return null
    val records = records(book, 0)
    if (records.firstOrNull()?.type != BOF) return null
    val version = u16(records.first().data, 0)
    if (version != 0x0600) return null
    if (records.any { it.type == FILEPASS }) throw Locked()

    var shared = emptyList<String>()
    val sheets = mutableListOf<Pair<String, Int>>()
    for ((i, r) in records.withIndex()) {
      when (r.type) {
        BOUNDSHEET -> {
          if (r.data.size < 8) continue
          val offset = i32(r.data, 0)
          val kind = r.data[5].toInt() and 0xFF
          val name = shortString(r.data, 6)
          // 0 is a worksheet; charts and macro sheets hold no cells worth reading.
          if (kind == 0) sheets.add(name to offset)
        }
        SST -> shared = sst(records, i)
      }
      if (r.type == EOF) break
    }

    val out = StringBuilder()
    try {
      for ((name, offset) in sheets) {
        if (offset <= 0 || offset >= book.size) continue
        val rows = cells(records(book, offset), shared)
        if (rows.isEmpty()) continue
        if (sheets.size > 1) {
          if (out.isNotEmpty()) out.append('\n')
          out.append("Sheet: ").append(name).append('\n')
        }
        for ((_, row) in rows) {
          val last = row.lastKey()
          out.append((0..last).joinToString(" | ") { row[it] ?: "" }).append('\n')
          if (out.length >= maxChars) throw Enough()
        }
      }
    } catch (e: Enough) {
      // Long enough: the rest is not needed.
    }
    return out.toString().trim().take(maxChars)
  }

  /** The records from [from] to the next end-of-file record, or the end of the stream. */
  private fun records(book: ByteArray, from: Int): List<Record> {
    val list = mutableListOf<Record>()
    var at = from
    while (at + 4 <= book.size) {
      val type = u16(book, at)
      val len = u16(book, at + 2)
      if (at + 4 + len > book.size) break
      list.add(Record(type, at, book.copyOfRange(at + 4, at + 4 + len)))
      at += 4 + len
      if (type == EOF && list.size > 1) break
    }
    return list
  }

  private fun cells(records: List<Record>, shared: List<String>): java.util.SortedMap<Int, java.util.SortedMap<Int, String>> {
    val rows = sortedMapOf<Int, java.util.SortedMap<Int, String>>()
    fun put(row: Int, col: Int, text: String) {
      val clean = text.replace(Regex("\\s+"), " ").trim()
      if (clean.isEmpty() || col !in 0..16_383 || row < 0) return
      rows.getOrPut(row) { sortedMapOf() }[col] = clean
    }
    var pendingFormula: Pair<Int, Int>? = null
    for (r in records) {
      val d = r.data
      when (r.type) {
        LABELSST -> if (d.size >= 10) put(u16(d, 0), u16(d, 2), shared.getOrNull(i32(d, 6)) ?: "")
        LABEL -> if (d.size >= 9) put(u16(d, 0), u16(d, 2), unicodeString(d, 6))
        NUMBER -> if (d.size >= 14) put(u16(d, 0), u16(d, 2), number(f64(d, 6)))
        RK -> if (d.size >= 10) put(u16(d, 0), u16(d, 2), number(rk(i32(d, 6))))
        MULRK -> {
          if (d.size < 6) continue
          val row = u16(d, 0)
          val first = u16(d, 2)
          val count = (d.size - 6) / 6
          for (k in 0 until count) put(row, first + k, number(rk(i32(d, 4 + k * 6 + 2))))
        }
        BOOLERR -> if (d.size >= 8) {
          val v = d[6].toInt() and 0xFF
          put(u16(d, 0), u16(d, 2), if (d[7].toInt() == 0) (if (v != 0) "TRUE" else "FALSE") else error(v))
        }
        FORMULA -> {
          if (d.size < 14) continue
          val row = u16(d, 0)
          val col = u16(d, 2)
          if ((d[12].toInt() and 0xFF) == 0xFF && (d[13].toInt() and 0xFF) == 0xFF) {
            when (d[6].toInt() and 0xFF) {
              0 -> pendingFormula = row to col
              1 -> put(row, col, if (d[8].toInt() != 0) "TRUE" else "FALSE")
              2 -> put(row, col, error(d[8].toInt() and 0xFF))
            }
          } else put(row, col, number(f64(d, 6)))
        }
        STRING -> pendingFormula?.let { (row, col) ->
          if (d.size >= 3) put(row, col, unicodeString(d, 0))
          pendingFormula = null
        }
      }
    }
    return rows
  }

  /** The shared text table, which may run on over several CONTINUE records. */
  private fun sst(records: List<Record>, index: Int): List<String> {
    val parts = mutableListOf(records[index].data)
    var i = index + 1
    while (i < records.size && records[i].type == CONTINUE) parts.add(records[i++].data)
    val reader = Parts(parts)
    val list = mutableListOf<String>()
    return try {
      reader.skip(4)
      val unique = reader.i32()
      for (k in 0 until unique.coerceIn(0, 2_000_000)) {
        val cch = reader.u16()
        val flags = reader.u8()
        val runs = if (flags and 0x08 != 0) reader.u16() else 0
        val ext = if (flags and 0x04 != 0) reader.i32() else 0
        list.add(reader.chars(cch, flags and 0x01 != 0))
        reader.skip(runs * 4)
        reader.skip(ext)
      }
      list
    } catch (e: IndexOutOfBoundsException) {
      list
    }
  }

  /** Reads across the parts of a record and its CONTINUE records. */
  private class Parts(private val parts: List<ByteArray>) {
    private var part = 0
    private var at = 0

    private fun next() {
      part++
      at = 0
      if (part >= parts.size) throw IndexOutOfBoundsException()
    }

    fun u8(): Int {
      while (at >= parts[part].size) next()
      return parts[part][at++].toInt() and 0xFF
    }

    fun u16(): Int = u8() or (u8() shl 8)

    fun i32(): Int = u16() or (u16() shl 16)

    fun skip(n: Int) {
      var left = n
      while (left > 0) {
        while (at >= parts[part].size) next()
        val k = minOf(left, parts[part].size - at)
        at += k
        left -= k
      }
    }

    /** [count] letters; a CONTINUE in the middle starts with a new byte saying how they are stored. */
    fun chars(count: Int, wideAtStart: Boolean): String {
      val sb = StringBuilder(count)
      var wide = wideAtStart
      var left = count
      while (left > 0) {
        if (at >= parts[part].size) {
          next()
          wide = (u8() and 0x01) != 0
        }
        val bytes = parts[part]
        val fit = (bytes.size - at) / (if (wide) 2 else 1)
        if (fit <= 0) throw IndexOutOfBoundsException()
        val k = minOf(left, fit)
        sb.append(
          if (wide) String(bytes, at, k * 2, Charsets.UTF_16LE) else String(bytes, at, k, CP1252)
        )
        at += if (wide) k * 2 else k
        left -= k
      }
      return sb.toString()
    }
  }

  private fun shortString(d: ByteArray, at: Int): String {
    val cch = d[at].toInt() and 0xFF
    val wide = (d[at + 1].toInt() and 0x01) != 0
    val start = at + 2
    val len = if (wide) cch * 2 else cch
    if (start + len > d.size) return "Sheet"
    return if (wide) String(d, start, len, Charsets.UTF_16LE) else String(d, start, len, CP1252)
  }

  private fun unicodeString(d: ByteArray, at: Int): String {
    val cch = u16(d, at)
    val wide = (d[at + 2].toInt() and 0x01) != 0
    val start = at + 3
    val len = minOf(if (wide) cch * 2 else cch, d.size - start)
    if (len <= 0) return ""
    return if (wide) String(d, start, len - len % 2, Charsets.UTF_16LE) else String(d, start, len, CP1252)
  }

  private fun rk(v: Int): Double {
    val value =
      if (v and 0x02 != 0) (v shr 2).toDouble()
      else java.lang.Double.longBitsToDouble((v.toLong() and 0xFFFFFFFCL) shl 32)
    return if (v and 0x01 != 0) value / 100 else value
  }

  internal fun number(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return ""
    if (v == Math.rint(v) && Math.abs(v) < 1e15) return v.toLong().toString()
    return BigDecimal(v.toString()).stripTrailingZeros().toPlainString()
  }

  private fun error(code: Int): String =
    when (code) {
      0x00 -> "#NULL!"
      0x07 -> "#DIV/0!"
      0x0F -> "#VALUE!"
      0x17 -> "#REF!"
      0x1D -> "#NAME?"
      0x24 -> "#NUM!"
      0x2A -> "#N/A"
      else -> "#ERROR"
    }

  private fun u16(d: ByteArray, at: Int): Int = (d[at].toInt() and 0xFF) or ((d[at + 1].toInt() and 0xFF) shl 8)

  private fun i32(d: ByteArray, at: Int): Int = ByteBuffer.wrap(d, at, 4).order(ByteOrder.LITTLE_ENDIAN).int

  private fun f64(d: ByteArray, at: Int): Double = ByteBuffer.wrap(d, at, 8).order(ByteOrder.LITTLE_ENDIAN).double
}
