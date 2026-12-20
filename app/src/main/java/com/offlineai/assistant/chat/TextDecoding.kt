package com.offlineai.assistant.chat

/**
 * Turns the bytes of a text file into text. Files saved by Windows Notepad as "Unicode" are
 * UTF-16 and full of zero bytes, so they used to be refused as "not a text file". This reads
 * them by their byte-order mark, and drops the UTF-8 mark that some editors put at the start.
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
    return raw.toString(Charsets.UTF_8)
  }

  // A file cut at the size limit can end half way through a two-byte letter.
  private fun evenLength(n: Int) = n - n % 2
}
