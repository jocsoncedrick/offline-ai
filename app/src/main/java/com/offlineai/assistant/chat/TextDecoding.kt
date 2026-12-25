package com.offlineai.assistant.chat

/**
 * Turns the bytes of a text file into text. Files saved by Windows Notepad as "Unicode" are
 * UTF-16 and full of zero bytes, so they used to be refused as "not a text file". This reads
 * them by their byte-order mark, and drops the UTF-8 mark that some editors put at the start.
 * Older Windows files ("ANSI" in Notepad) hold one byte a letter: Arabic ones are windows-1256 and
 * Western ones windows-1252. Read as UTF-8 those came out as rows of question marks.
 */
object TextDecoding {
  /** The file's text, or null when the bytes look like a picture, archive or other non-text file. */
  fun decode(raw: ByteArray): String? {
    if (raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) {
      return String(raw, 2, evenLength(raw.size - 2), Charsets.UTF_16LE)
    }
    if (raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) {
      return String(raw, 2, evenLength(raw.size - 2), Charsets.UTF_16BE)
    }
    if (raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte()) {
      return String(raw, 3, raw.size - 3, Charsets.UTF_8)
    }
    // UTF-16 with no mark: every other byte is zero in plain Latin text.
    val head = raw.take(4096)
    if (head.size >= 4) {
      val evenZeros = head.filterIndexed { i, b -> i % 2 == 0 && b.toInt() == 0 }.size
      val oddZeros = head.filterIndexed { i, b -> i % 2 == 1 && b.toInt() == 0 }.size
      val half = head.size / 2
      if (oddZeros > half * 0.6 && evenZeros == 0) {
        return String(raw, 0, evenLength(raw.size), Charsets.UTF_16LE)
      }
      if (evenZeros > half * 0.6 && oddZeros == 0) {
        return String(raw, 0, evenLength(raw.size), Charsets.UTF_16BE)
      }
    }
    if (head.any { it.toInt() == 0 }) return null
    if (isUtf8(raw)) return raw.toString(Charsets.UTF_8)
    return oldWindows(raw) ?: raw.toString(Charsets.UTF_8)
  }

  /** True when [raw] is good UTF-8, apart from a last letter cut short by the size limit. */
  private fun isUtf8(raw: ByteArray): Boolean {
    var i = 0
    while (i < raw.size) {
      val b = raw[i].toInt() and 0xFF
      val more =
        when {
          b < 0x80 -> 0
          b in 0xC2..0xDF -> 1
          b in 0xE0..0xEF -> 2
          b in 0xF0..0xF4 -> 3
          else -> return false
        }
      for (k in 1..more) {
        if (i + k >= raw.size) return true
        if (raw[i + k].toInt() and 0xC0 != 0x80) return false
      }
      i += more + 1
    }
    return true
  }

  /**
   * One byte a letter: Arabic when most of the letters are Arabic ones, or when they stand together
   * as words, since an accent in a Western word ("café") stands alone among plain letters.
   */
  private fun oldWindows(raw: ByteArray): String? {
    val high = raw.count { it < 0 }
    if (high == 0) return null
    val nextToEachOther = (1 until raw.size).count { raw[it] < 0 && raw[it - 1] < 0 }
    val arabic = nextToEachOther * 2 > high
    val name = if (arabic) "windows-1256" else "windows-1252"
    return runCatching { String(raw, java.nio.charset.Charset.forName(name)) }.getOrNull()
  }

  // A file cut at the size limit can end half way through a two-byte letter.
  private fun evenLength(n: Int) = n - n % 2
}
