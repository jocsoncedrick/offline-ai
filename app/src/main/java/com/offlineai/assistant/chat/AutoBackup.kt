package com.offlineai.assistant.chat

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How often chats are backed up by themselves. */
enum class BackupEvery(val days: Int) {
  DAY(1),
  WEEK(7);

  companion object {
    fun fromName(name: String?): BackupEvery = entries.firstOrNull { it.name == name } ?: WEEK
  }
}

/** What stopped the last automatic backup. */
enum class BackupProblem {
  /** The folder was moved or deleted, or Android no longer lets the app write there. */
  FOLDER,
  /** The saved password can't be read any more, so the backup would have been unlocked. */
  PASSWORD,
  /** Anything else, such as no room left. */
  SAVING,
}

/** A folder the person picked, as far as backups need it. [id] names one file in it. */
interface BackupFolder {
  /** Makes an empty file and returns its id. */
  fun create(name: String): String

  fun write(id: String): OutputStream

  fun read(id: String): InputStream

  /** Gives the file its final name and returns its id from then on. */
  fun rename(id: String, name: String): String

  /** Removes the file. A file that is already gone is fine. */
  fun delete(id: String)

  /** The ids of the files called [name], left behind by a backup that was cut off. */
  fun find(name: String): List<String>
}

/**
 * Saves a backup of all chats into a folder the person picked and clears away the older copies.
 *
 * A copy is written under a temporary name, read back to be sure it opens, and only then named and
 * counted. The oldest copies go after that, so a backup that fails never costs a good one. Only
 * copies this app made itself are removed: a folder may hold backups from an earlier phone, and
 * those can be the only copy of older chats.
 */
object AutoBackup {
  /** How many of its own copies the app keeps. */
  const val KEEP = 3

  /** The name a copy has until it is complete. */
  const val UNFINISHED = "Off-Grid AI backup (not finished).zip"

  private const val HOUR_MS = 60L * 60 * 1000

  /** Android runs daily work a few hours early or late, so a copy may be this much early. */
  private const val EARLY_MS = 6 * HOUR_MS

  private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm", Locale.ROOT)

  fun nameFor(time: LocalDateTime): String = "Off-Grid AI chats ${STAMP.format(time)}.zip"

  /**
   * Whether a copy should be made now. [last] is when the last one was made, or null if there is
   * none yet, and [changed] is when a chat last changed, or null if there are no chats.
   */
  fun isDue(every: BackupEvery, last: Long?, changed: Long?, now: Long): Boolean =
    when {
      changed == null -> false
      last == null -> true
      // The clock was set back: better one copy too many than none for months.
      last > now -> true
      changed <= last -> false
      else -> now - last >= every.days * 24 * HOUR_MS - EARLY_MS
    }

  /** What [save] did: how many chats are in the copy, and the copies the app has now. */
  data class Saved(val chats: Int, val made: List<String>)

  /**
   * Makes one copy in [folder]. [write] writes the backup and returns how many chats it holds, and
   * [count] reads one back and returns how many chats it found, or null if it can't be read.
   * [made] lists the copies this app made before, oldest first.
   */
  fun save(
    folder: BackupFolder,
    name: String,
    made: List<String>,
    write: (OutputStream) -> Int,
    count: (InputStream) -> Int?,
  ): Saved {
    folder.find(UNFINISHED).forEach { runCatching { folder.delete(it) } }
    val draft = folder.create(UNFINISHED)
    val done: String
    val chats: Int
    try {
      chats = folder.write(draft).use(write)
      val found = folder.read(draft).use(count)
      if (found != chats) throw IOException("the backup has $found of $chats chats")
      done = folder.rename(draft, name)
    } catch (e: Exception) {
      runCatching { folder.delete(draft) }
      throw e
    }
    val all = made + done
    val old = all.dropLast(KEEP)
    // One that can't be removed now stays on the list, to be tried again next time.
    val left = old.filter { id -> runCatching { folder.delete(id) }.isFailure }
    return Saved(chats, left + all.takeLast(KEEP))
  }
}
