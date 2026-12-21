package com.offlineai.assistant

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamsTest {
  @Test
  fun readsUpToTheLimit() {
    val bytes = ByteArray(200_000) { (it % 251).toByte() }
    assertArrayEquals(bytes.copyOf(150_000), ByteArrayInputStream(bytes).readUpTo(150_000))
  }

  @Test
  fun stopsAtTheEnd() {
    assertArrayEquals(byteArrayOf(1, 2, 3), ByteArrayInputStream(byteArrayOf(1, 2, 3)).readUpTo(10))
    assertEquals(0, ByteArrayInputStream(byteArrayOf(1, 2)).readUpTo(0).size)
  }

  @Test
  fun copesWithStreamsThatGiveALittleAtATime() {
    val source = ByteArray(1000) { it.toByte() }
    val trickle =
      object : InputStream() {
        var at = 0
        override fun read(): Int = if (at < source.size) source[at++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
          if (at >= source.size) return -1
          val n = minOf(len, 7, source.size - at)
          System.arraycopy(source, at, b, off, n)
          at += n
          return n
        }
      }
    assertArrayEquals(source.copyOf(999), trickle.readUpTo(999))
  }

  /** Java calls that Android only has from Android 13; the app runs from Android 12. */
  @Test
  fun appCodeAvoidsJavaCallsMissingOnAndroid12() {
    val banned = listOf(".readNBytes(", ".readAllBytes(", ".transferTo(", ".skipNBytes(")
    val root = File("src/main/java")
    assertTrue("source folder not found", root.isDirectory)
    val found =
      root.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .flatMap { file ->
          file.readLines().withIndex().filter { (_, line) -> banned.any { it in line } }
            .map { (i, line) -> "${file.name}:${i + 1}: ${line.trim()}" }
        }
        .toList()
    assertTrue("Use readUpTo instead:\n" + found.joinToString("\n"), found.isEmpty())
  }
}
