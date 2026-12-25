package com.offlineai.assistant.chat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.offlineai.assistant.web.SecretStore
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The automatic backups the person switched on. */
data class AutoBackupChoice(
  val every: BackupEvery,
  /** The folder's name, to show. */
  val folderName: String,
  val locked: Boolean,
  val problem: BackupProblem? = null,
)

/**
 * Remembers when chats were last backed up, and the folder, password and rhythm of the automatic
 * backups. The password is kept in [SecretStore], because the app needs it without the person there.
 */
class BackupStore(
  private val context: Context,
  private val chats: ChatRepository,
  private val templates: () -> String,
  private val profile: () -> String?,
) {
  private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
  private val secrets by lazy { SecretStore(context) }
  private val busy = Mutex()

  private val _last = MutableStateFlow(prefs.getLong(KEY_LAST, 0L).takeIf { it > 0 })

  /** When chats were last backed up to a file, or null if never. */
  val last: StateFlow<Long?> = _last

  private val _auto = MutableStateFlow(readAuto())

  /** The automatic backups, or null while they are off. */
  val auto: StateFlow<AutoBackupChoice?> = _auto

  private fun readAuto(): AutoBackupChoice? {
    if (prefs.getString(KEY_FOLDER, null) == null) return null
    return AutoBackupChoice(
      every = BackupEvery.fromName(prefs.getString(KEY_EVERY, null)),
      folderName = prefs.getString(KEY_FOLDER_NAME, null).orEmpty(),
      locked = prefs.getBoolean(KEY_LOCKED, false),
      problem = BackupProblem.entries.firstOrNull { it.name == prefs.getString(KEY_PROBLEM, null) },
    )
  }

  /** Notes that the person saved a backup themselves. */
  fun recordSaved(now: Long = System.currentTimeMillis()) {
    prefs.edit().putLong(KEY_LAST, now).apply()
    _last.value = now
  }

  /** Lets each phone test start as on a phone without any backup. */
  fun forgetLastForTests() {
    prefs.edit().remove(KEY_LAST).commit()
    _last.value = null
  }

  /**
   * Switches automatic backups on: into [folder], which the person just picked, locked with
   * [password] if there is one. Returns false if Android doesn't let the app keep the folder.
   */
  suspend fun turnOn(folder: Uri, password: CharArray?, every: BackupEvery): Boolean =
    withContext(Dispatchers.IO) {
      busy.withLock {
        val before = prefs.getString(KEY_FOLDER, null)
        val typed = password?.concatToString()
        val passwordBefore = secrets.get(SECRET)
        // The folder is tried before anything is changed, so a refusal leaves the old choice working.
        try {
          context.contentResolver.takePersistableUriPermission(folder, READ_WRITE)
          secrets.put(SECRET, typed)
          if (secrets.get(SECRET) != typed) throw PasswordLost()
        } catch (e: Exception) {
          if (before != folder.toString()) letGo(folder.toString())
          runCatching { secrets.put(SECRET, passwordBefore) }
          return@withContext false
        }
        if (before != null && before != folder.toString()) letGo(before)
        val sameFolder = before == folder.toString()
        prefs.edit()
          .putString(KEY_FOLDER, folder.toString())
          .putString(KEY_FOLDER_NAME, nameOf(folder))
          .putString(KEY_EVERY, every.name)
          .putBoolean(KEY_LOCKED, typed != null)
          .remove(KEY_PROBLEM)
          .remove(KEY_AUTO_LAST)
          .apply { if (!sameFolder) remove(KEY_MADE) }
          .commit()
        _auto.value = readAuto()
        true
      }
    }

  fun setEvery(every: BackupEvery) {
    prefs.edit().putString(KEY_EVERY, every.name).apply()
    _auto.value = readAuto()
  }

  /** Switches automatic backups off. The copies already made stay in the folder. */
  suspend fun turnOff() =
    withContext(Dispatchers.IO) {
      busy.withLock {
        prefs.getString(KEY_FOLDER, null)?.let(::letGo)
        secrets.put(SECRET, null)
        prefs.edit().apply { AUTO_KEYS.forEach(::remove) }.commit()
        _auto.value = null
      }
    }

  private fun letGo(folder: String) {
    runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), READ_WRITE) }
  }

  /** Makes a copy if one is due. Returns false when it failed and is worth another try soon. */
  suspend fun saveIfDue(now: Long = System.currentTimeMillis()): Boolean {
    save {
      val choice = _auto.value
      val last = prefs.getLong(KEY_AUTO_LAST, 0L).takeIf { it > 0 }
      choice != null && AutoBackup.isDue(choice.every, last, chats.lastChange(), now)
    }
    return _auto.value?.problem != BackupProblem.SAVING
  }

  /** Makes a copy now. Returns how many chats it holds, or null if it couldn't be made. */
  suspend fun saveNow(): Int? = save { true }

  /** [wanted] is asked once no other copy is being made, so two never do the same work. */
  private suspend fun save(wanted: suspend () -> Boolean): Int? =
    withContext(Dispatchers.IO) {
      busy.withLock {
        if (!wanted()) return@withContext null
        val folder = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse) ?: return@withContext null
        // Taken first, so a chat that changes while the copy is made counts as changed after it.
        val started = System.currentTimeMillis()
        try {
          val password =
            if (!prefs.getBoolean(KEY_LOCKED, false)) null
            else secrets.get(SECRET) ?: throw PasswordLost()
          if (!canUse(folder)) throw FileNotFoundException()
          val saved =
            AutoBackup.save(
              folder = PickedFolder(context, folder),
              name = AutoBackup.nameFor(LocalDateTime.now()),
              made = prefs.getString(KEY_MADE, null).orEmpty().lines().filter { it.isNotBlank() },
              write = { out ->
                val locked = if (password == null) out else BackupLock.lock(out, password.toCharArray())
                locked.use { chats.backupTo(it, templates(), profile()) }
              },
              count = { input ->
                val open = input.buffered()
                ChatBackup.count(if (password == null) open else BackupLock.unlock(open, password.toCharArray()))
              },
            )
          prefs.edit()
            .putString(KEY_MADE, saved.made.joinToString("\n"))
            .putLong(KEY_AUTO_LAST, started)
            .putLong(KEY_LAST, started)
            .remove(KEY_PROBLEM)
            .commit()
          _last.value = started
          _auto.value = readAuto()
          saved.chats
        } catch (e: Exception) {
          val problem =
            when (e) {
              is PasswordLost -> BackupProblem.PASSWORD
              is FileNotFoundException, is SecurityException, is IllegalArgumentException -> BackupProblem.FOLDER
              else -> BackupProblem.SAVING
            }
          prefs.edit().putString(KEY_PROBLEM, problem.name).commit()
          _auto.value = readAuto()
          null
        }
      }
    }

  /** Whether the folder is still there and still open to the app. */
  private fun canUse(folder: Uri): Boolean =
    context.contentResolver.persistedUriPermissions.any { it.uri == folder && it.isWritePermission } &&
      nameOf(folder) != null

  private fun nameOf(folder: Uri): String? =
    try {
      val root = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
      context.contentResolver
        .query(root, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) {
      null
    }

  private class PasswordLost : IOException("the saved backup password can't be read")

  private companion object {
    const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    const val SECRET = "backup_password"
    const val KEY_LAST = "last"
    const val KEY_FOLDER = "auto_folder"
    const val KEY_FOLDER_NAME = "auto_folder_name"
    const val KEY_EVERY = "auto_every"
    const val KEY_LOCKED = "auto_locked"
    const val KEY_PROBLEM = "auto_problem"
    const val KEY_AUTO_LAST = "auto_last"
    const val KEY_MADE = "auto_made"
    val AUTO_KEYS = listOf(KEY_FOLDER, KEY_FOLDER_NAME, KEY_EVERY, KEY_LOCKED, KEY_PROBLEM, KEY_AUTO_LAST, KEY_MADE)
  }
}

/** A folder picked with Android's own folder screen. */
private class PickedFolder(context: Context, private val tree: Uri) : BackupFolder {
  private val files = context.contentResolver

  override fun create(name: String): String {
    val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    return DocumentsContract.createDocument(files, root, "application/zip", name)?.toString()
      ?: throw IOException("the folder takes no new files")
  }

  override fun write(id: String): OutputStream =
    files.openOutputStream(Uri.parse(id)) ?: throw IOException("the file can't be written")

  override fun read(id: String): InputStream =
    files.openInputStream(Uri.parse(id)) ?: throw IOException("the file can't be read")

  override fun rename(id: String, name: String): String =
    DocumentsContract.renameDocument(files, Uri.parse(id), name)?.toString()
      ?: throw IOException("the file can't be renamed")

  override fun delete(id: String) {
    try {
      DocumentsContract.deleteDocument(files, Uri.parse(id))
    } catch (e: FileNotFoundException) {
      // Already gone.
    } catch (e: IllegalArgumentException) {
      // Android says this too when the file is already gone,
    } catch (e: SecurityException) {
      // and this when it was moved out of the folder.
    }
  }

  override fun find(name: String): List<String> {
    val children =
      DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val columns =
      arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
    val found = mutableListOf<String>()
    files.query(children, columns, null, null, null)?.use { rows ->
      while (rows.moveToNext()) {
        if (rows.getString(1) == name) {
          found += DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(0)).toString()
        }
      }
    }
    return found
  }
}
