package com.offlineai.assistant.chat

import com.offlineai.assistant.readUpTo
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Opens the container that old Office files (.doc, .xls, .ppt from Office 97 to 2003) are saved
 * in, the "compound file": a small file system of named streams inside one file. Only reading is
 * supported, and every chain and size is checked, so a damaged or hostile file gives null or an
 * exception instead of filling memory or looping.
 */
internal class OleFile private constructor(private val data: ByteArray) {
  private val buf: ByteBuffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
  private val sectorSize = 1 shl u16(0x1E)
  private val miniSectorSize = 1 shl u16(0x20)
  private val miniCutoff = u32(0x38).toLong()
  private val fat: IntArray
  private val miniFat: IntArray
  private val entries: List<Entry>
  private val miniStream: ByteArray

  private data class Entry(
    val name: String,
    val type: Int,
    val start: Int,
    val size: Long,
    val left: Int,
    val right: Int,
    val child: Int,
  )

  init {
    if (sectorSize !in setOf(512, 4096) || miniSectorSize != 64) throw Bad()
    fat = readFat()
    entries = readDirectory()
    val root = entries.firstOrNull { it.type == ROOT } ?: throw Bad()
    miniStream = chain(data, root.start, root.size, fat, sectorSize) { sectorOffset(it) }
    val miniFatStart = u32(0x3C).toInt()
    val miniFatBytes = u32(0x40).toLong() * sectorSize
    miniFat = ints(chain(data, miniFatStart, miniFatBytes, fat, sectorSize) { sectorOffset(it) })
  }

  /** The stream called [name] (case does not matter), or null if the file has none. */
  fun stream(name: String): ByteArray? =
    entries.firstOrNull { it.type == STREAM && it.name.equals(name, ignoreCase = true) }?.let(::read)

  /**
   * The stream at [path], such as listOf("folder", "stream"), counted from the top of the file,
   * or null if there is none. Unlike [stream], a stream of the same name inside another folder is
   * not taken.
   */
  fun stream(path: List<String>): ByteArray? =
    find(path)?.let { entries[it] }?.takeIf { it.type == STREAM }?.let(::read)

  /** The names of the streams and folders directly inside [path] (the top of the file if empty). */
  fun list(path: List<String> = emptyList()): List<String> {
    val at = find(path) ?: return emptyList()
    if (entries[at].type == STREAM) return emptyList()
    return children(at).map { entries[it].name }
  }

  private fun find(path: List<String>): Int? {
    var at = entries.indexOfFirst { it.type == ROOT }.takeIf { it >= 0 } ?: return null
    for (part in path) {
      at = children(at).firstOrNull { entries[it].name.equals(part, ignoreCase = true) } ?: return null
    }
    return at
  }

  /** The entries directly inside folder [index]: a tree joined by left and right links. */
  private fun children(index: Int): List<Int> {
    val out = mutableListOf<Int>()
    val seen = HashSet<Int>()
    val todo = ArrayDeque<Int>()
    todo.add(entries[index].child)
    while (todo.isNotEmpty()) {
      val i = todo.removeLast()
      if (i !in entries.indices || !seen.add(i)) continue
      out.add(i)
      todo.add(entries[i].left)
      todo.add(entries[i].right)
    }
    return out
  }

  private fun read(e: Entry): ByteArray {
    if (e.size > MAX_BYTES) throw Bad()
    val bytes =
      if (e.size < miniCutoff) {
        chain(miniStream, e.start, e.size, miniFat, miniSectorSize) { it.toLong() * miniSectorSize }
      } else {
        chain(data, e.start, e.size, fat, sectorSize) { sectorOffset(it) }
      }
    if (bytes.size < e.size) throw Bad()
    return bytes
  }

  fun has(name: String): Boolean = entries.any { it.type == STREAM && it.name.equals(name, ignoreCase = true) }

  private fun sectorOffset(sector: Int): Long = (sector.toLong() + 1) * sectorSize

  private fun u16(at: Int): Int = buf.getShort(at).toInt() and 0xFFFF

  private fun u32(at: Int): Long = buf.getInt(at).toLong() and 0xFFFFFFFFL

  private fun readFat(): IntArray {
    val fatSectors = mutableListOf<Int>()
    for (i in 0 until 109) {
      val s = buf.getInt(0x4C + i * 4)
      if (s >= 0) fatSectors.add(s)
    }
    var difat = buf.getInt(0x44)
    var guard = 0
    while (difat >= 0 && guard++ < 10_000) {
      val at = sectorOffset(difat)
      if (at + sectorSize > data.size) throw Bad()
      val perSector = sectorSize / 4 - 1
      for (i in 0 until perSector) {
        val s = buf.getInt((at + i * 4).toInt())
        if (s >= 0) fatSectors.add(s)
      }
      difat = buf.getInt((at + perSector * 4).toInt())
    }
    val out = IntArray(fatSectors.size * sectorSize / 4)
    var n = 0
    for (s in fatSectors) {
      val at = sectorOffset(s)
      if (at + sectorSize > data.size) throw Bad()
      for (i in 0 until sectorSize / 4) out[n++] = buf.getInt((at + i * 4).toInt())
    }
    return out
  }

  private fun readDirectory(): List<Entry> {
    val start = u32(0x30).toInt()
    val bytes = chain(data, start, Long.MAX_VALUE, fat, sectorSize) { sectorOffset(it) }
    val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val list = mutableListOf<Entry>()
    var at = 0
    while (at + 128 <= bytes.size) {
      val nameBytes = (b.getShort(at + 0x40).toInt() and 0xFFFF).coerceIn(0, 64)
      val name = String(bytes, at, (nameBytes - 2).coerceAtLeast(0), Charsets.UTF_16LE)
      val type = bytes[at + 0x42].toInt()
      val first = b.getInt(at + 0x74)
      val size = b.getInt(at + 0x78).toLong() and 0xFFFFFFFFL
      list.add(Entry(name, type, first, size, b.getInt(at + 0x44), b.getInt(at + 0x48), b.getInt(at + 0x4C)))
      at += 128
    }
    return list
  }

  /**
   * Follows a chain of sectors in [source] from [start] through [table], joining at most [size]
   * bytes. When [size] is unknown the chain is followed to its end. Each sector is visited once at
   * most.
   */
  private fun chain(
    source: ByteArray,
    start: Int,
    size: Long,
    table: IntArray,
    unit: Int,
    offset: (Int) -> Long,
  ): ByteArray {
    val limit = source.size.toLong()
    val out = java.io.ByteArrayOutputStream()
    var sector = start
    val seen = HashSet<Int>()
    while (sector >= 0 && out.size() < size) {
      if (!seen.add(sector) || sector >= table.size) throw Bad()
      val at = offset(sector)
      if (at < 0 || at >= limit) throw Bad()
      if (at + unit > limit) {
        // The last sector of a file may be cut short.
        out.write(source, at.toInt(), (limit - at).toInt())
        break
      }
      out.write(source, at.toInt(), unit)
      if (out.size() > MAX_BYTES) throw Bad()
      sector = table[sector]
    }
    val all = out.toByteArray()
    return if (size < all.size) all.copyOf(size.toInt()) else all
  }

  private fun ints(bytes: ByteArray): IntArray {
    val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    return IntArray(bytes.size / 4) { b.getInt(it * 4) }
  }

  class Bad : Exception("Not a readable Office 97-2003 file")

  companion object {
    private const val STREAM = 2
    private const val ROOT = 5

    /** The largest old Office file that is opened, and the largest stream read from it. */
    const val MAX_BYTES = 40_000_000

    private val SIGNATURE =
      byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())

    /** Whether [head] starts like a compound file. */
    fun looksLikeOle(head: ByteArray): Boolean =
      head.size >= 8 && (0 until 8).all { head[it] == SIGNATURE[it] }

    /** Opens [input], or returns null if it is not a compound file or is too big or damaged. */
    fun open(input: InputStream): OleFile? {
      val bytes = input.readUpTo(MAX_BYTES + 1)
      if (bytes.size > MAX_BYTES || bytes.size < 512 || !looksLikeOle(bytes)) return null
      return try {
        OleFile(bytes)
      } catch (e: Bad) {
        null
      } catch (e: IndexOutOfBoundsException) {
        null
      } catch (e: IllegalArgumentException) {
        null
      }
    }
  }
}
