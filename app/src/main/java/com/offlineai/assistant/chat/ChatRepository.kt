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

  private val _summaries = MutableStateFlow<List<ChatSummary>>(emptyList())
  /** All saved chats, newest first. */
  val summaries: StateFlow<List<ChatSummary>> = _summaries

  private fun fileFor(id: String) = File(dir, "$id.json")

  suspend fun loadSummaries() =
    withContext(Dispatchers.IO) {
      val list =
        dir.listFiles { f -> f.name.endsWith(".json") }
          .orEmpty()
          .mapNotNull { f ->
            try {
              val o = JSONObject(f.readText())
              ChatSummary(o.getString("id"), o.optString("title", "Chat"), o.optLong("updatedAt"))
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

  suspend fun load(id: String): Chat? =
    withContext(Dispatchers.IO) {
      try {
        Chat.fromJson(JSONObject(fileFor(id).readText()))
      } catch (e: Exception) {
        null
      }
    }

  suspend fun save(chat: Chat) =
    withContext(Dispatchers.IO) {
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
      }
      val summary = ChatSummary(chat.id, chat.title, chat.updatedAt)
      _summaries.value =
        (listOf(summary) + _summaries.value.filter { it.id != chat.id }).sortedByDescending {
          it.updatedAt
        }
    }

  /** Writes every chat, with its photos and files, to [out]. Returns how many chats were saved. */
  suspend fun backupTo(out: OutputStream): Int =
    withContext(Dispatchers.IO) { ChatBackup.write(out, dir, attachmentsDir) }

  /** Adds the chats in a backup to this phone. Returns null if it is not an Offline AI backup. */
  suspend fun restoreFrom(input: InputStream): ChatBackup.Result? {
    val result = withContext(Dispatchers.IO) { ChatBackup.read(input, dir, attachmentsDir) }
    if (result != null) loadSummaries()
    return result
  }

  suspend fun delete(id: String) =
    withContext(Dispatchers.IO) {
      fileFor(id).delete()
      _summaries.value = _summaries.value.filter { it.id != id }
    }

  suspend fun deleteAll() =
    withContext(Dispatchers.IO) {
      dir.listFiles()?.forEach { it.delete() }
      _summaries.value = emptyList()
    }

  companion object {
    private const val TAG = "OfflineAiChats"
  }
}
