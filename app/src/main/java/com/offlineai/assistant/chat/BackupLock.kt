package com.offlineai.assistant.chat

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locks a chat backup with a password the person chooses, and opens it again.
 *
 * The backup is cut into pieces of [CHUNK] bytes, and each piece is locked with AES-256-GCM, so a
 * large backup never has to sit in memory and any change to the file is noticed. The key comes from
 * the password with PBKDF2 (SHA-256, [ITERATIONS] rounds) and a random salt. Each piece has its own
 * nonce (a random start plus the piece's number), and the last piece is marked, so a file cut short
 * is noticed too. Without the password the backup can't be read, and the app can't recover it.
 *
 * File layout: "OGAILCK1", salt (16 bytes), nonce start (8 bytes), then for each piece its length
 * (4 bytes) and its locked bytes.
 */
object BackupLock {
  private val MAGIC = "OGAILCK1".toByteArray(Charsets.US_ASCII)
  private const val SALT_BYTES = 16
  private const val NONCE_START_BYTES = 8
  private const val TAG_BITS = 128
  const val ITERATIONS = 210_000
  const val CHUNK = 64 * 1024

  /** The wrong password was given, or the file was changed or damaged. */
  class WrongPassword : IOException("wrong password or damaged backup")

  /** Whether [head], the first bytes of a file, is a locked backup. */
  fun isLocked(head: ByteArray): Boolean = head.size >= MAGIC.size && head.copyOf(MAGIC.size).contentEquals(MAGIC)

  /** How many bytes [isLocked] needs to see. */
  val HEAD_BYTES: Int = MAGIC.size

  /** A stream that locks everything written to it with [password] and writes it to [out]. */
  fun lock(out: OutputStream, password: CharArray, random: SecureRandom = SecureRandom()): OutputStream {
    val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
    val nonceStart = ByteArray(NONCE_START_BYTES).also(random::nextBytes)
    out.write(MAGIC)
    out.write(salt)
    out.write(nonceStart)
    return Locker(out, key(password, salt), nonceStart)
  }

  /**
   * A stream that reads [input], a locked backup, opened with [password]. The first piece is
   * opened straight away, so a wrong password throws [WrongPassword] here.
   */
  fun unlock(input: InputStream, password: CharArray): InputStream {
    val data = DataInputStream(input)
    val magic = ByteArray(MAGIC.size)
    try {
      data.readFully(magic)
    } catch (e: EOFException) {
      throw WrongPassword()
    }
    if (!magic.contentEquals(MAGIC)) throw WrongPassword()
    val salt = ByteArray(SALT_BYTES).also { data.readFully(it) }
    val nonceStart = ByteArray(NONCE_START_BYTES).also { data.readFully(it) }
    return Unlocker(data, key(password, salt), nonceStart).also { it.openFirst() }
  }

  private fun key(password: CharArray, salt: ByteArray): SecretKey {
    val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
    try {
      val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
      return SecretKeySpec(raw, "AES")
    } finally {
      spec.clearPassword()
    }
  }

  private fun nonce(start: ByteArray, index: Int): ByteArray =
    ByteBuffer.allocate(12).put(start).putInt(index).array()

  private fun cipher(mode: Int, key: SecretKey, start: ByteArray, index: Int, last: Boolean): Cipher =
    Cipher.getInstance("AES/GCM/NoPadding").apply {
      init(mode, key, GCMParameterSpec(TAG_BITS, nonce(start, index)))
      updateAAD(byteArrayOf(if (last) 1 else 0))
    }

  private class Locker(out: OutputStream, private val key: SecretKey, private val start: ByteArray) :
    FilterOutputStream(out) {
    private val buffer = ByteArrayOutputStream(CHUNK)
    private var index = 0
    private var closed = false

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
      var at = off
      var left = len
      while (left > 0) {
        val n = minOf(left, CHUNK - buffer.size())
        buffer.write(b, at, n)
        at += n
        left -= n
        // A full piece is written only once more follows, so the last piece is always marked.
        if (buffer.size() == CHUNK && left > 0) piece(last = false)
      }
    }

    private fun piece(last: Boolean) {
      val locked = cipher(Cipher.ENCRYPT_MODE, key, start, index++, last).doFinal(buffer.toByteArray())
      buffer.reset()
      out.write(ByteBuffer.allocate(4).putInt(locked.size).array())
      out.write(locked)
    }

    override fun flush() = out.flush()

    override fun close() {
      if (closed) return
      closed = true
      try {
        // A full buffer waiting here is followed by nothing, so it is the last piece.
        piece(last = true)
        out.flush()
      } finally {
        out.close()
      }
    }
  }

  private class Unlocker(private val data: DataInputStream, private val key: SecretKey, private val start: ByteArray) :
    InputStream() {
    private var piece = ByteArray(0)
    private var at = 0
    private var index = 0
    private var ended = false

    fun openFirst() {
      if (!next()) throw WrongPassword()
    }

    /** Opens the next piece; false at the end. */
    private fun next(): Boolean {
      if (ended) return false
      val size =
        try {
          data.readInt()
        } catch (e: EOFException) {
          // The file stopped before its marked last piece: it was cut short.
          throw WrongPassword()
        }
      if (size < 16 || size > CHUNK + 16) throw WrongPassword()
      val locked = ByteArray(size).also {
        try {
          data.readFully(it)
        } catch (e: EOFException) {
          throw WrongPassword()
        }
      }
      // Try it as an ordinary piece, then as the last one.
      piece =
        open(locked, last = false)
          ?: open(locked, last = true)?.also { ended = true }
          ?: throw WrongPassword()
      index++
      at = 0
      return true
    }

    private fun open(locked: ByteArray, last: Boolean): ByteArray? =
      try {
        cipher(Cipher.DECRYPT_MODE, key, start, index, last).doFinal(locked)
      } catch (e: GeneralSecurityException) {
        null
      }

    override fun read(): Int {
      val one = ByteArray(1)
      return if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 0xff
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
      if (len == 0) return 0
      while (at >= piece.size) {
        if (!next()) return -1
      }
      val n = minOf(len, piece.size - at)
      System.arraycopy(piece, at, b, off, n)
      at += n
      return n
    }

    override fun close() = data.close()
  }
}
