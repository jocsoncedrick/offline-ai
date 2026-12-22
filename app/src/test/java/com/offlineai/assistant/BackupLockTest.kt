package com.offlineai.assistant

import com.offlineai.assistant.chat.BackupLock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupLockTest {
  private fun lock(data: ByteArray, password: String = "falcon-2026"): ByteArray {
    val out = ByteArrayOutputStream()
    BackupLock.lock(out, password.toCharArray()).use { locked ->
      // Written in odd-sized bits, as a zip writer does.
      var at = 0
      while (at < data.size) {
        val n = minOf(777, data.size - at)
        locked.write(data, at, n)
        at += n
      }
    }
    return out.toByteArray()
  }

  private fun unlock(file: ByteArray, password: String = "falcon-2026"): ByteArray =
    BackupLock.unlock(ByteArrayInputStream(file), password.toCharArray()).use { it.readBytes() }

  @Test fun opensWithTheRightPasswordAtEverySize() {
    for (size in listOf(0, 1, 1000, BackupLock.CHUNK - 1, BackupLock.CHUNK, BackupLock.CHUNK + 1, BackupLock.CHUNK * 3)) {
      val data = Random(size).nextBytes(size)
      val file = lock(data)
      assertTrue(BackupLock.isLocked(file))
      assertArrayEquals("size $size", data, unlock(file))
    }
  }

  @Test fun theLockedFileDoesNotShowTheChats() {
    val data = "My salary is 18,000 AED".repeat(10).toByteArray()
    val file = String(lock(data), Charsets.ISO_8859_1)
    assertFalse(file.contains("salary"))
  }

  @Test fun aWrongPasswordIsRefused() {
    val file = lock("hello".toByteArray())
    expectRefused { unlock(file, "falcon-2027") }
  }

  @Test fun aFileCutShortIsRefused() {
    val data = Random(1).nextBytes(BackupLock.CHUNK * 2 + 10)
    val file = lock(data)
    // Cut off exactly the last piece: everything before it still opens, but the end is missing.
    val lastPiece = 4 + 10 + 16
    expectRefused { unlock(file.copyOf(file.size - lastPiece)) }
  }

  @Test fun aChangedFileIsRefused() {
    val file = lock(Random(2).nextBytes(5000))
    file[file.size - 20] = (file[file.size - 20].toInt() xor 1).toByte()
    expectRefused { unlock(file) }
  }

  @Test fun anOrdinaryZipIsNotLocked() {
    assertFalse(BackupLock.isLocked(byteArrayOf(0x50, 0x4b, 3, 4, 0, 0, 0, 0)))
    assertFalse(BackupLock.isLocked(ByteArray(0)))
  }

  private fun expectRefused(block: () -> Unit) {
    try {
      block()
      fail("should have been refused")
    } catch (e: BackupLock.WrongPassword) {
      // Expected.
    }
  }
}
