package com.offlineai.assistant.chat

import android.content.Context
import android.util.Log
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Saves chats as small files in the app's private storage on the phone.
 * Nothing is uploaded anywhere, and Android's cloud backup is switched off for
 * this app, so the history exists only on this phone.
 */
class ChatRepository(context: Context) {
  private val dir = File(context.filesDir, "chats").apply { mkdirs() }
  /** Where [AttachmentStore] keeps photos and files, so backups can include them. */
  private val attachmentsDir = File(context.filesDir, "attachments")
  /** The ids of pinned chats. Kept apart from the chat files so saving a chat never loses its pin. */
  private val pins = context.getSharedPreferences("chat_pins", Context.MODE_PRIVATE)

  private fun pinnedIds(): Set<String> = pins.getStringSet(KEY_PINNED, emptySet()).orEmpty()

  private val retention = context.getSharedPreferences("chat_retention", Context.MODE_PRIVATE)
  private val _keepChats = MutableStateFlow(KeepChats.fromName(retention.getString(KEY_KEEP, null)))
  /** How long chats are kept before they are deleted by themselves. */
  val keepChats: StateFlow<KeepChats> = _keepChats

  fun setKeepChats(keep: KeepChats) {
    retention.edit().putString(KEY_KEEP, keep.name).apply()
    _keepChats.value = keep
  }

  private val _summaries = MutableStateFlow<List<ChatSummary>>(emptyList())
  /** All saved chats, newest first. */
  val summaries: StateFlow<List<ChatSummary>> = _summaries

  /** Held while a chat file is written or deleted, so two saves can't mix in one file. */
  private val writeLock = Any()

  private fun fileFor(id: String) = File(dir, "$id.json")

  /** The summary of a long chat's earlier messages (see [EarlierChat]), kept beside the chat. */
  private fun earlierFor(id: String) = File(dir, "$id.earlier")

  suspend fun loadEarlier(id: String): EarlierChat.Saved? =
    withContext(Dispatchers.IO) {
      runCatching { EarlierChat.fromJson(JSONObject(earlierFor(id).readText())) }.getOrNull()
    }

  suspend fun saveEarlier(id: String, saved: EarlierChat.Saved) =
    withContext(Dispatchers.IO) {
      if (id in deleted || !fileFor(id).exists()) return@withContext
      runCatching { earlierFor(id).writeText(saved.toJson().toString()) }
    }

  /**
   * Chats deleted since the app started. An answer still being written for one of them isn't
   * saved when it ends, so a chat you deleted never comes back.
   */
  private val deleted: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

  suspend fun loadSummaries() =
    withContext(Dispatchers.IO) {
      val pinned = pinnedIds()
      val list =
        dir.listFiles { f -> f.name.endsWith(".json") }
          .orEmpty()
          .mapNotNull { f ->
            try {
              // Only the start of each chat is read; a file saved some other way is read whole.
              val head =
                f.bufferedReader().use { ChatHead.read(it) }
                  ?: JSONObject(f.readText()).let { o ->
                    ChatHead.Head(o.getString("id"), o.optString("title", "Chat"), o.optLong("updatedAt"))
                  }
              ChatSummary(head.id, head.title, head.updatedAt, head.id in pinned)
            } catch (e: Exception) {
              Log.w(TAG, "Skipping unreadable chat file ${f.name}")
              null
            }
          }
          .sortedByDescending { it.updatedAt }
      _summaries.value = list
    }

  /** Chats whose title or messages contain [query], newest first. Reads every saved chat. */
  suspend fun search(query: String): List<ChatMatch> =
    withContext(Dispatchers.IO) {
      dir.listFiles { f -> f.name.endsWith(".json") }
        .orEmpty()
        .mapNotNull { f ->
          try {
            ChatSearch.match(Chat.fromJson(JSONObject(f.readText())), query)
          } catch (e: Exception) {
            null
          }
        }
        .sortedByDescending { it.summary.updatedAt }
    }

  /**
   * The saved answers found in each chat file, with the file's size and time when it was read.
   * This list is made again after every answer, so only chats that changed are read again.
   */
  private val savedByFile = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<ChatMatch>>>()

  /** Every answer marked as saved, newest chat first, each with a short piece of its text. */
  suspend fun savedAnswers(): List<ChatMatch> =
    withContext(Dispatchers.IO) {
      val files = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
      savedByFile.keys.retainAll(files.map { it.name }.toSet())
      files
        .flatMap { f ->
          val stamp = f.lastModified() * 1_000_003L + f.length()
          savedByFile[f.name]?.takeIf { it.first == stamp }?.second
            ?: try {
              SavedAnswers.of(Chat.fromJson(JSONObject(f.readText()))).also { savedByFile[f.name] = stamp to it }
            } catch (e: Exception) {
              emptyList()
            }
        }
        .sortedByDescending { it.summary.updatedAt }
    }

  /**
   * The ids of every photo, recording and file that a saved chat uses. Returns null if any chat
   * can't be read, so nothing is cleared away on a guess.
   */
  suspend fun attachmentIdsInUse(): Set<String>? =
    withContext(Dispatchers.IO) {
      val ids = HashSet<String>()
      for (f in dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()) {
        val chat = runCatching { Chat.fromJson(JSONObject(f.readText())) }.getOrNull() ?: return@withContext null
        chat.messages.forEach { m -> m.attachments.forEach { ids.add(it.id) } }
      }
      ids
    }

  suspend fun load(id: String): Chat? =
    withContext(Dispatchers.IO) {
      try {
        Chat.fromJson(JSONObject(fileFor(id).readText()))
      } catch (e: Exception) {
        null
      }
    }

  /**
   * Saves [chat]. Returns false if it could not be written, such as when the phone has no free
   * storage left; the chat list then keeps its last saved state.
   */
  suspend fun save(chat: Chat): Boolean =
    withContext(Dispatchers.IO) {
      synchronized(writeLock) {
        if (chat.id in deleted) return@withContext true
        try {
          // Write to a temporary file first so a crash cannot leave a half-written chat.
          val tmp = File(dir, "${chat.id}.tmp")
          tmp.writeText(chat.toJson().toString())
          val target = fileFor(chat.id)
          if (!tmp.renameTo(target)) {
            target.writeText(chat.toJson().toString())
            tmp.delete()
          }
        } catch (e: Exception) {
          Log.e(TAG, "Could not save chat", e)
          File(dir, "${chat.id}.tmp").delete()
          return@withContext false
        }
      }
      val summary = ChatSummary(chat.id, chat.title, chat.updatedAt, chat.id in pinnedIds())
      _summaries.value =
        (listOf(summary) + _summaries.value.filter { it.id != chat.id }).sortedByDescending {
          it.updatedAt
        }
      true
    }

  /**
   * Writes every chat, with its photos and files, which ones are pinned, the saved templates
   * ([templatesJson]) and the profile ([profileJson]) to [out]. Returns how many chats were saved.
   * It takes a while, so call it away from the screen's thread.
   */
  fun backupTo(out: OutputStream, templatesJson: String? = null, profileJson: String? = null): Int =
    ChatBackup.write(out, dir, attachmentsDir, templatesJson, profileJson, pinnedIds())

  /** When a chat was last saved, or null if there are none. */
  suspend fun lastChange(): Long? =
    withContext(Dispatchers.IO) {
      dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".json") }.maxOfOrNull { it.lastModified() }
    }

  /** Adds the chats in a backup to this phone. Returns null if it is not an Off-Grid AI backup. */
  suspend fun restoreFrom(input: InputStream): ChatBackup.Result? {
    val here = withContext(Dispatchers.IO) { savedIds() }
    val result = withContext(Dispatchers.IO) { ChatBackup.read(input, dir, attachmentsDir) }
    if (result != null) {
      // Chats brought back from a backup can be saved again.
      deleted.clear()
      // A chat that was here already keeps the pin it has here.
      val pinned = result.pinned.filter { it !in here && fileFor(it).exists() }
      if (pinned.isNotEmpty()) pins.edit().putStringSet(KEY_PINNED, pinnedIds() + pinned).apply()
      loadSummaries()
    }
    return result
  }

  private fun savedIds(): Set<String> =
    dir.listFiles().orEmpty().filter { it.name.endsWith(".json") }.map { it.name.removeSuffix(".json") }.toSet()

  /** How many chats are saved, and how many bytes they and their files use. */
  suspend fun storageCounts(): Pair<Int, Long> =
    withContext(Dispatchers.IO) {
      val chats = dir.listFiles().orEmpty().count { it.isFile && it.name.endsWith(".json") }
      chats to ChatStorage.bytesIn(dir, attachmentsDir)
    }

  suspend fun storageUsed(): String =
    withContext(Dispatchers.IO) {
      val chats = dir.listFiles().orEmpty().count { it.isFile && it.name.endsWith(".json") }
      ChatStorage.describe(chats, ChatStorage.bytesIn(dir, attachmentsDir))
    }

  /** Pins a chat to the top of the history list, or unpins it. */
  fun setPinned(id: String, on: Boolean) {
    val now = pinnedIds().toMutableSet().apply { if (on) add(id) else remove(id) }
    pins.edit().putStringSet(KEY_PINNED, now).apply()
    _summaries.value = _summaries.value.map { if (it.id == id) it.copy(pinned = on) else it }
  }

  suspend fun delete(id: String) =
    withContext(Dispatchers.IO) {
      if (id in pinnedIds()) setPinned(id, false)
      synchronized(writeLock) {
        deleted.add(id)
        fileFor(id).delete()
        earlierFor(id).delete()
      }
      _summaries.value = _summaries.value.filter { it.id != id }
    }

  /** Puts back a chat that was just deleted, with its pin, when the person taps Undo. */
  suspend fun restore(chat: Chat, pinned: Boolean) {
    deleted.remove(chat.id)
    save(chat)
    if (pinned) setPinned(chat.id, true)
  }

  suspend fun deleteAll() =
    withContext(Dispatchers.IO) {
      _summaries.value.forEach { deleted.add(it.id) }
      dir.listFiles()?.forEach { f ->
        if (f.name.endsWith(".json")) deleted.add(f.name.removeSuffix(".json"))
        f.delete()
      }
      pins.edit().remove(KEY_PINNED).apply()
      _summaries.value = emptyList()
    }

  /**
   * Deletes the chats that [keepChats] says have been kept long enough, except pinned ones and
   * [keepId]. Returns the deleted chats, so their photos and files can be removed too.
   */
  suspend fun deleteExpired(keepId: String?, now: Long = System.currentTimeMillis()): List<Chat> {
    val ids = ChatRetention.expired(_summaries.value, _keepChats.value.days, now, keepId)
    val removed = ids.mapNotNull { load(it) }
    for (id in ids) delete(id)
    return removed
  }

  companion object {
    private const val TAG = "OfflineAiChats"
    private const val KEY_KEEP = "keep"
    private const val KEY_PINNED = "pinned"
  }
}
