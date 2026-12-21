package com.offlineai.assistant.chat

import com.offlineai.assistant.readUpTo
import java.io.BufferedInputStream
import java.io.InputStream
import java.nio.channels.SeekableByteChannel
import java.util.zip.GZIPInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream

/**
 * Reads the text files inside archives other than .zip: 7-Zip (.7z), .tar and gzip-packed tar
 * (.tar.gz, .tgz). A single gzip-packed text file (notes.txt.gz, a log) is read too. Each text
 * file comes through under a "File: name" line, as for a .zip.
 */
object ArchiveText {
  /** The most memory a 7-Zip file may ask for to unpack, so an archive can't run the phone out of memory. */
  const val MAX_7Z_MEMORY_KB = 80 * 1024

  /** Thrown for a 7-Zip file that is locked with a password. */
  class Locked : Exception()

  /** A 7-Zip archive's text, or null when it holds no text file. */
  fun extract7z(channel: SeekableByteChannel, maxChars: Int): String? {
    val out = ZipText.Collector(maxChars)
    val archive =
      try {
        SevenZFile.builder().setSeekableByteChannel(channel).setMaxMemoryLimitKiB(MAX_7Z_MEMORY_KB).get()
      } catch (e: org.apache.commons.compress.PasswordRequiredException) {
        throw Locked()
      }
    archive.use { sz ->
      while (out.wantsMore()) {
        val entry =
          try {
            sz.nextEntry
          } catch (e: org.apache.commons.compress.PasswordRequiredException) {
            throw Locked()
          } ?: break
        out.add(entry.name ?: "", entry.isDirectory || entry.isAntiItem) { limit ->
          try {
            sz.getInputStream(entry).readUpTo(limit)
          } catch (e: org.apache.commons.compress.PasswordRequiredException) {
            throw Locked()
          }
        }
      }
    }
    return out.result()
  }

  /** A .tar archive's text, or null when it holds no text file. */
  fun extractTar(input: InputStream, maxChars: Int): String? {
    val out = ZipText.Collector(maxChars)
    TarArchiveInputStream(input).use { tar ->
      while (out.wantsMore()) {
        val entry = tar.nextEntry ?: break
        val notAFile = entry.isDirectory || !entry.isFile
        out.add(entry.name, notAFile) { limit -> tar.readUpTo(limit) }
      }
    }
    return out.result()
  }

  /**
   * A gzip-packed file: a tar archive inside is read as one, anything else as a single text file.
   * [name] is the file's own name, so "notes.txt.gz" shows as "notes.txt".
   */
  fun extractGzip(input: InputStream, name: String, maxChars: Int): String? {
    val unpacked = BufferedInputStream(GZIPInputStream(input))
    unpacked.mark(TAR_HEADER)
    val head = unpacked.readUpTo(TAR_HEADER)
    unpacked.reset()
    if (isTar(head)) return extractTar(unpacked, maxChars)
    val inner = name.removeSuffix(".gz").removeSuffix(".GZ").ifEmpty { "file" }
    val out = ZipText.Collector(maxChars)
    out.add(inner, false) { limit -> unpacked.use { it.readUpTo(limit) } }
    return out.result()
  }

  /** Whether these first bytes are a tar header ("ustar" at byte 257). */
  private fun isTar(head: ByteArray): Boolean =
    head.size >= 262 && String(head, 257, 5, Charsets.US_ASCII) == "ustar"

  private const val TAR_HEADER = 512

  /** Whether a file name is a kind this reads. */
  fun handles(lowerName: String): Boolean =
    lowerName.endsWith(".7z") || lowerName.endsWith(".tar") || lowerName.endsWith(".tgz") ||
      lowerName.endsWith(".gz")
}
