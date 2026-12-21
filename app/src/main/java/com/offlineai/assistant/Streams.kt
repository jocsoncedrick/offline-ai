package com.offlineai.assistant

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads at most [limit] bytes, stopping early at the end of the stream.
 *
 * Java's own `readNBytes` does the same, but Android only has it from Android 13, and this app
 * runs from Android 12. Calling it there ends the app, so use this instead.
 */
fun InputStream.readUpTo(limit: Int): ByteArray {
  require(limit >= 0) { "limit must not be negative" }
  val out = ByteArrayOutputStream(minOf(limit, CHUNK))
  val chunk = ByteArray(minOf(limit, CHUNK).coerceAtLeast(1))
  var left = limit
  while (left > 0) {
    val read = read(chunk, 0, minOf(chunk.size, left))
    if (read < 0) break
    out.write(chunk, 0, read)
    left -= read
  }
  return out.toByteArray()
}

private const val CHUNK = 64 * 1024
