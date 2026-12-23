package com.offlineai.assistant.chat

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject

/**
 * Saves every chat, with its photos and files, into one backup file (a zip) that the
 * person keeps where they choose, and reads such a file back. The app never sends it
 * anywhere by itself.
 */
object ChatBackup {
  private const val MARKER = "offline-ai-backup.txt"
  private const val CHATS = "chats/"
  private const val FILES = "attachments/"
  private const val TEMPLATES = "templates.json"

  /** The largest single chat or file read from a backup. */
  const val MAX_ENTRY_BYTES = 25_000_000

  /** The most read from one backup in all, so a damaged file can't fill the phone. */
  const val MAX_TOTAL_BYTES = 1_000_000_000L

  private val ID = Regex("[A-Za-z0-9-]{1,64}")
  private val ATTACHMENT = Regex("([A-Za-z0-9-]{1,64})\\.(jpg|wav|txt)")

  /** What a restore did. */
  data class Result(
    val added: Int,
    val updated: Int,
    val skipped: Int,
    /** The saved templates in the backup, as [Templates.toJson] wrote them, if it had any. */
    val templates: String? = null,
  )

  /**
   * Writes every chat in [chatsDir], every file in [filesDir] and the saved templates
   * ([templatesJson], if any) to [out]. Returns the number of chats.
   */
  fun write(out: OutputStream, chatsDir: File, filesDir: File, templatesJson: String? = null): Int {
    var count = 0
    ZipOutputStream(out).use { zip ->
      zip.putNextEntry(ZipEntry(MARKER))
      zip.write("Offline AI chat backup, version 1\n".toByteArray())
      zip.closeEntry()
      for (f in chatsDir.listFiles().orEmpty().sortedBy { it.name }) {
        if (!f.isFile || !f.name.endsWith(".json") || !ID.matches(f.name.removeSuffix(".json"))) continue
        zip.putNextEntry(ZipEntry(CHATS + f.name))
        f.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
        count++
      }
      for (f in filesDir.listFiles().orEmpty().sortedBy { it.name }) {
        if (!f.isFile || !ATTACHMENT.matches(f.name)) continue
        zip.putNextEntry(ZipEntry(FILES + f.name))
        f.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
      }
      if (!templatesJson.isNullOrBlank() && templatesJson != "[]") {
        zip.putNextEntry(ZipEntry(TEMPLATES))
        zip.write(templatesJson.toByteArray())
        zip.closeEntry()
      }
    }
    return count
  }

  /**
   * Reads a backup made by [write]. A chat that is not on the phone is added; one that is
   * there already is replaced only if the backup's copy is newer. Anything else in the
   * file is ignored. Returns null if [input] is not an Off-Grid AI backup (the header inside keeps the old name so older backups still open).
   */
  fun read(input: InputStream, chatsDir: File, filesDir: File): Result? {
    var added = 0
    var updated = 0
    var skipped = 0
    var templates: String? = null
    var total = 0L
    ZipInputStream(input).use { zip ->
      // A backup always starts with its marker; anything else is left untouched.
      val first = runCatching { zip.nextEntry }.getOrNull()
      if (first == null || first.name != MARKER) return null
      chatsDir.mkdirs()
      filesDir.mkdirs()
      while (true) {
        val entry = zip.nextEntry ?: break
        if (entry.isDirectory) continue
        val name = entry.name
        // Something this big was not written by the app: stop here.
        val bytes = readLimited(zip, MAX_ENTRY_BYTES) ?: break
        total += bytes.size
        if (total > MAX_TOTAL_BYTES) break
        if (name.startsWith(CHATS)) {
          val id = name.removePrefix(CHATS).removeSuffix(".json")
          val chat =
            if (name.endsWith(".json") && ID.matches(id))
              runCatching { Chat.fromJson(JSONObject(bytes.toString(Charsets.UTF_8))) }.getOrNull()
            else null
          if (chat == null || chat.id != id) {
            skipped++
            continue
          }
          val target = File(chatsDir, "$id.json")
          if (!target.exists()) {
            writeSafely(target, bytes)
            added++
            continue
          }
          val existing = runCatching { Chat.fromJson(JSONObject(target.readText())) }.getOrNull()
          if (existing == null || chat.updatedAt > existing.updatedAt) {
            writeSafely(target, bytes)
            updated++
          } else {
            skipped++
          }
        } else if (name == TEMPLATES) {
          templates = bytes.toString(Charsets.UTF_8)
        } else if (name.startsWith(FILES)) {
          val file = name.removePrefix(FILES)
          if (!ATTACHMENT.matches(file)) continue
          val target = File(filesDir, file)
          if (!target.exists()) writeSafely(target, bytes)
        }
      }
    }
    return Result(added, updated, skipped, templates)
  }

  /** The entry's bytes, or null if it is bigger than [limit]. */
  private fun readLimited(input: InputStream, limit: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
      val n = input.read(buf)
      if (n < 0) break
      if (out.size() + n > limit) return null
      out.write(buf, 0, n)
    }
    return out.toByteArray()
  }

  private fun writeSafely(target: File, bytes: ByteArray) {
    val tmp = File(target.parentFile, target.name + ".tmp")
    tmp.writeBytes(bytes)
    if (!tmp.renameTo(target)) {
      target.writeBytes(bytes)
      tmp.delete()
    }
  }
}
