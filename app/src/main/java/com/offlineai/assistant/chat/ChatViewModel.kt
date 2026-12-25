package com.offlineai.assistant.chat

import com.offlineai.assistant.R
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.litertlm.tool
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.Languages
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.llm.CalculatorSchema
import com.offlineai.assistant.llm.CalculatorTool
import com.offlineai.assistant.llm.CalendarTool
import com.offlineai.assistant.llm.ClockTool
import com.offlineai.assistant.llm.MapsTool
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.llm.Turn
import com.offlineai.assistant.web.Network
import com.offlineai.assistant.web.NetworkKind
import com.offlineai.assistant.web.WebIntent
import com.offlineai.assistant.web.WebNeed
import com.offlineai.assistant.web.WebPrompt
import com.offlineai.assistant.web.WebSource
import com.offlineai.assistant.web.WebUse
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Holds the chat that is open on screen and talks to the AI engine. */
class ChatViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as OfflineAiApp

  /** A message in the app's chosen language (Settings > Language). */
  private fun words(id: Int, vararg args: Any): String =
    com.offlineai.assistant.Languages.wrap(app).getString(id, *args)
  private val engine: LlmEngine = app.engine
  private val repository: ChatRepository = app.chats
  private val profileStore: ProfileStore = app.profileStore

  private val store: AttachmentStore = app.attachments

  /** Photos and files chosen for the next message, not sent yet. */
  private val _pending = MutableStateFlow<List<Attachment>>(emptyList())
  val pending: StateFlow<List<Attachment>> = _pending

  val engineState: StateFlow<LlmEngine.State> = engine.state
  val summaries: StateFlow<List<ChatSummary>> = repository.summaries

  private val _openChatId = MutableStateFlow(UUID.randomUUID().toString())
  /** The id of the chat that is open, so the history list can highlight it. */
  val openChatId: StateFlow<String> = _openChatId
  private var chatId: String
    get() = _openChatId.value
    set(value) {
      _openChatId.value = value
    }

  private var createdAt: Long = System.currentTimeMillis()

  /** The name the person gave the open chat, or null to make it from the first question. */
  private var customTitle: String? = null

  private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
  val messages: StateFlow<List<ChatMessage>> = _messages

  /** The answer being written right now, or null when the assistant is not answering. */
  private val _streaming = MutableStateFlow<String?>(null)
  val streaming: StateFlow<String?> = _streaming

  /** The sum the app worked out from the question, shown while the answer is still being written. */
  private val _streamingSum = MutableStateFlow<String?>(null)
  val streamingSum: StateFlow<String?> = _streamingSum

  private val chatPrefs = application.getSharedPreferences("chat_options", android.content.Context.MODE_PRIVATE)

  /** When chats were last backed up to a file, or null if never. */
  val lastBackup: StateFlow<Long?> = app.backups.last

  /** The automatic backups, or null while they are off. */
  val autoBackup: StateFlow<AutoBackupChoice?> = app.backups.auto

  /** "Think harder": the model reasons step by step before it answers. Slower, but more careful. */
  private val _thinkHarder = MutableStateFlow(chatPrefs.getBoolean(KEY_THINK, false))
  val thinkHarder: StateFlow<Boolean> = _thinkHarder

  /** The reasoning being written right now, while "Think harder" is on. */
  private val _streamingThought = MutableStateFlow("")
  val streamingThought: StateFlow<String> = _streamingThought

  fun setThinkHarder(on: Boolean) {
    _thinkHarder.value = on
    chatPrefs.edit().putBoolean(KEY_THINK, on).apply()
  }

  /** The globe button: look up every message on the web while the phone is online. */
  private val _webSearch = MutableStateFlow(chatPrefs.getBoolean(KEY_WEB, false))
  val webSearch: StateFlow<Boolean> = _webSearch

  fun setWebSearch(on: Boolean) {
    _webSearch.value = on
    chatPrefs.edit().putBoolean(KEY_WEB, on).apply()
  }

  /** What the assistant is doing before it starts writing, such as "Searching the web…". */
  private val _status = MutableStateFlow<String?>(null)
  val status: StateFlow<String?> = _status

  /** True while the person is asked whether a search may use mobile data. */
  private val _askMobileData = MutableStateFlow(false)
  val askMobileData: StateFlow<Boolean> = _askMobileData
  private var mobileDataAnswer: CompletableDeferred<Boolean>? = null

  /** The person's answer to the mobile data question. */
  fun answerMobileData(allow: Boolean, always: Boolean = false) {
    if (allow && always) app.webSettings.setMobileData(true)
    mobileDataAnswer?.complete(allow)
  }

  private val _savedAnswers = MutableStateFlow<List<ChatMatch>>(emptyList())
  /** Answers the person saved, for Saved answers in the side menu. */
  val savedAnswers: StateFlow<List<ChatMatch>> = _savedAnswers

  private val _searchResults = MutableStateFlow<List<ChatMatch>?>(null)
  /** Chats matching the search box in the history list, or null while the box is empty. */
  val searchResults: StateFlow<List<ChatMatch>?> = _searchResults
  private var searchJob: Job? = null
  private var searchQuery = ""

  fun search(query: String) {
    searchJob?.cancel()
    val q = query.trim()
    searchQuery = q
    if (q.isEmpty()) {
      _searchResults.value = null
      return
    }
    searchJob =
      viewModelScope.launch {
        delay(SEARCH_DELAY_MS)
        _searchResults.value = repository.search(q)
      }
  }

  /** A short message to show the person once, such as an error. */
  private val _notice = MutableStateFlow<String?>(null)
  val notice: StateFlow<String?> = _notice

  private val _suggestNewChat = MutableStateFlow(false)
  val suggestNewChat: StateFlow<Boolean> = _suggestNewChat
  private var suggestionDismissed = false

  private var job: Job? = null

  /** Goes up each time an answer starts or the open chat changes, so an old answer
   *  that is still finishing cannot write into a different chat. */
  @Volatile private var generation = 0
  private var stopFlag: AtomicBoolean? = null

  init {
    viewModelScope.launch {
      repository.loadSummaries()
      deleteExpiredChats(announce = false)
      deleteUnusedFiles()
      // A shorter time chosen in Settings applies straight away.
      repository.keepChats.drop(1).collect { deleteExpiredChats(announce = true) }
    }
    // Saved, renamed or deleted chats change the results of a search that is still open.
    viewModelScope.launch {
      repository.summaries.collect {
        if (searchQuery.isNotEmpty()) search(searchQuery)
        _savedAnswers.value = repository.savedAnswers()
      }
    }
  }

  val isAnswering: Boolean
    get() = _streaming.value != null

  /**
   * True while an answer started before this screen opened is still being written. A new
   * question waits for it, so the two can't be saved over each other.
   */
  private fun finishingElsewhere(): Boolean {
    if (job != null || app.answers.running.value == 0) return false
    _notice.value = words(R.string.still_answering)
    return true
  }

  /** A voice note recorded in the app. */
  fun addRecording(pcm: ShortArray) {
    if (pcm.size < AudioClip.SAMPLE_RATE / 2) {
      _notice.value = words(R.string.recording_too_short)
      return
    }
    if (_pending.value.any { it.isAudio }) {
      _notice.value = words(R.string.one_recording)
      return
    }
    val time =
      java.text.DateFormat.getTimeInstance(
        java.text.DateFormat.SHORT,
        Languages.wrap(app).resources.configuration.locales[0],
      )
        .format(java.util.Date())
    viewModelScope.launch {
      when (val r = store.addRecording(pcm, words(R.string.voice_note_name, time))) {
        is AttachResult.Added -> _pending.value = _pending.value + r.attachment
        is AttachResult.Problem -> _notice.value = r.message
      }
    }
  }

  fun addPhoto(uri: android.net.Uri, done: () -> Unit = {}) {
    if (_pending.value.any { it.isImage }) {
      _notice.value = words(R.string.one_photo)
      done()
      return
    }
    viewModelScope.launch {
      when (val r = store.addImage(uri)) {
        is AttachResult.Added -> {
          _pending.value = _pending.value + r.attachment
          r.note?.let { _notice.value = it }
        }
        is AttachResult.Problem -> _notice.value = r.message
      }
      done()
    }
  }

  fun addFile(uri: android.net.Uri) {
    if (_pending.value.count { it.isText } >= MAX_FILES) {
      _notice.value = words(R.string.max_files, MAX_FILES.toString())
      return
    }
    viewModelScope.launch {
      when (val r = store.addFile(uri)) {
        is AttachResult.Added -> {
          if (!keep(r.attachment)) return@launch
          _pending.value = _pending.value + r.attachment
          r.note?.let { _notice.value = it }
        }
        is AttachResult.Problem -> _notice.value = r.message
      }
    }
  }

  /** Several files picked at once: as many as fit, read one after another. */
  fun addFiles(uris: List<android.net.Uri>) {
    if (uris.isEmpty()) return
    val room = MAX_FILES - _pending.value.count { it.isText }
    if (room <= 0) {
      _notice.value = words(R.string.max_files, MAX_FILES.toString())
      return
    }
    viewModelScope.launch {
      val problems = mutableListOf<String>()
      val notes = mutableListOf<String>()
      for (uri in uris.take(room)) {
        when (val r = store.addFile(uri)) {
          is AttachResult.Added -> {
            val why = refusal(r.attachment)
            if (why != null) {
              store.delete(listOf(r.attachment))
              notes.add(why)
              continue
            }
            _pending.value = _pending.value + r.attachment
            r.note?.let { notes.add(it) }
          }
          is AttachResult.Problem -> problems.add(r.message)
        }
      }
      val told =
        listOfNotNull(
          AttachNotice.forBatch(
            com.offlineai.assistant.Languages.wrap(app).resources,
            problems, (uris.size - room).coerceAtLeast(0), MAX_FILES),
          notes.joinToString(" ").ifEmpty { null },
        )
      if (told.isNotEmpty()) _notice.value = told.joinToString(" ")
    }
  }

  /**
   * The model listens to one recording at a time: a second one is thrown away. Returns false
   * (and says so) when [a] was not kept.
   */
  private fun keep(a: Attachment): Boolean {
    val why = refusal(a) ?: return true
    store.delete(listOf(a))
    _notice.value = why
    return false
  }

  /**
   * Why [a] can't join the message, or null when it can: the model hears one recording and looks
   * at one picture at a time (a scanned PDF arrives as a picture of its first page).
   */
  private fun refusal(a: Attachment): String? =
    when {
      a.isAudio && _pending.value.any { it.isAudio } -> words(R.string.one_recording)
      a.isImage && _pending.value.any { it.isImage } -> words(R.string.one_photo)
      else -> null
    }

  /**
   * Photos and files put back for an earlier message that is being edited. They still belong
   * to that message, so taking one off the new message must not delete it from the phone.
   */
  private var borrowed = emptySet<String>()

  fun removePending(a: Attachment) {
    _pending.value = _pending.value - a
    if (a.id !in borrowed) store.delete(listOf(a))
  }

  /** Puts an earlier message's photos and files back, ready to send again with the edited text. */
  fun beginEdit(message: ChatMessage) {
    endEdit()
    val own = _pending.value
    val back = message.attachments.filter { a -> own.none { it.id == a.id } }
    borrowed = back.map { it.id }.toSet()
    _pending.value = back + own
  }

  /** Takes back the photos and files that [beginEdit] put back, when the edit is dropped. */
  fun endEdit() {
    if (borrowed.isEmpty()) return
    _pending.value = _pending.value.filter { it.id !in borrowed }
    borrowed = emptySet()
  }

  /** The message text with the contents of attached text files in front of it. */
  private fun withFiles(prompt: String, atts: List<Attachment>): String =
    AttachmentStore.withFiles(prompt, textFiles(atts))

  private fun textFiles(atts: List<Attachment>): List<Pair<String, String>> =
    atts.filter { it.isText }.mapNotNull { a -> store.text(a)?.let { a.name to it } }

  /** Word and character counts worked out on the phone, when the message asks for them. */
  private fun countNote(action: QuickAction?, text: String, atts: List<Attachment>, earlier: List<ChatMessage>): String? =
    if (action != null || !TextCount.wanted(text)) null
    else TextCount.note(text, textFiles(atts), earlier.lastOrNull { !it.fromUser }?.text)

  private fun imagesOf(atts: List<Attachment>): List<ByteArray> =
    atts.filter { it.isImage }.mapNotNull { store.imageBytes(it) }

  private fun audioOf(atts: List<Attachment>): List<Pair<String, ByteArray>> =
    atts.filter { it.isAudio }.mapNotNull { a -> store.audioBytes(a)?.let { a.name to it } }

  /** Deletes chats kept longer than the person chose, with their photos and files. */
  private suspend fun deleteExpiredChats(announce: Boolean) {
    val removed = repository.deleteExpired(keepId = chatId)
    removed.forEach { removeFilesOf(it) }
    if (announce && removed.isNotEmpty()) {
      _notice.value =
        if (removed.size == 1) words(R.string.deleted_old_one)
        else words(R.string.deleted_old_many, removed.size.toString())
    }
  }

  /** Clears away photos and files that no chat uses any more, to free space on the phone. */
  private suspend fun deleteUnusedFiles() {
    val saved = repository.attachmentIdsInUse() ?: return
    val open = (_messages.value.flatMap { it.attachments } + _pending.value).map { it.id }
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.deleteUnused(saved + open) }
  }

  private fun removeFilesOf(chat: Chat?) {
    if (chat != null) store.delete(chat.messages.flatMap { it.attachments })
  }

  fun clearNotice() {
    _notice.value = null
  }

  private val _remembered = MutableStateFlow<String?>(null)

  /** A fact just kept from "Remember that …", shown with Undo until [rememberedShown]. */
  val remembered: StateFlow<String?> = _remembered

  fun rememberedShown() {
    _remembered.value = null
  }

  /** Undo after "Remember that …": takes [fact] back out of the profile's notes. */
  fun undoRemember(fact: String) {
    val profile = profileStore.profile.value
    val notes = RememberThis.remove(profile.notes, fact)
    if (notes != profile.notes) profileStore.save(profile.copy(notes = notes))
  }

  fun dismissNewChatSuggestion() {
    suggestionDismissed = true
    _suggestNewChat.value = false
  }

  /** Leaves the current chat. An answer still being written is stopped and saved. */
  private fun detach() {
    endEdit()
    stop()
    mobileDataAnswer?.complete(false)
    generation++
    _streaming.value = null
    _streamingSum.value = null
    _streamingThought.value = ""
    _status.value = null
  }

  /**
   * Counts chat switches, so a chat that loads slowly can't replace one opened after it,
   * such as a new chat started while the old one was still loading.
   */
  private var opening = 0

  fun newChat() {
    opening++
    detach()
    chatId = newId()
    createdAt = System.currentTimeMillis()
    customTitle = null
    _messages.value = emptyList()
    suggestionDismissed = false
    _suggestNewChat.value = false
  }

  fun openChat(id: String) {
    if (id == chatId) return
    detach()
    val ticket = ++opening
    viewModelScope.launch {
      val chat = repository.load(id) ?: return@launch
      if (ticket != opening) return@launch
      chatId = chat.id
      createdAt = chat.createdAt
      customTitle = if (chat.renamed) chat.title else null
      _messages.value = chat.messages
      suggestionDismissed = false
      updateSuggestion()
    }
  }

  /** The saved chat as plain text, for sharing. Does nothing if it cannot be read. */
  fun chatText(id: String, onReady: (String) -> Unit) {
    viewModelScope.launch {
      val chat = repository.load(id) ?: return@launch
      onReady(ChatExport.plainText(chat))
    }
  }

  /** Saves a chat as a PDF file at the place the person picked, then says how it went. */
  fun savePdf(id: String, uri: android.net.Uri, onDone: (String) -> Unit) {
    viewModelScope.launch {
      val message =
        try {
          val chat = repository.load(id) ?: throw java.io.IOException()
          val text = ChatExport.plainText(chat)
          kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val out = app.contentResolver.openOutputStream(uri) ?: throw java.io.IOException()
            out.use { ChatPdf.write(text, it) }
          }
          words(R.string.saved_pdf)
        } catch (e: Exception) {
          words(R.string.pdf_failed)
        }
      onDone(message)
    }
  }

  fun saveWord(id: String, uri: android.net.Uri, onDone: (String) -> Unit) {
    viewModelScope.launch {
      val message =
        try {
          val chat = repository.load(id) ?: throw java.io.IOException()
          val text = ChatExport.plainText(chat)
          kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val out = app.contentResolver.openOutputStream(uri) ?: throw java.io.IOException()
            out.use { ChatWord.write(text, it) }
          }
          words(R.string.saved_word)
        } catch (e: Exception) {
          words(R.string.word_failed)
        }
      onDone(message)
    }
  }

  /** Gives a saved chat a new name. A blank name is ignored. */
  fun renameChat(id: String, name: String) {
    val title = ChatTitles.clean(name) ?: return
    if (id == chatId) {
      // The open chat is saved from what is on screen, so an answer being written is not lost.
      customTitle = title
      viewModelScope.launch { save(chatId, createdAt, _messages.value) }
      return
    }
    viewModelScope.launch {
      val chat = repository.load(id) ?: return@launch
      repository.save(chat.copy(title = title, renamed = true))
    }
  }

  fun setPinned(id: String, on: Boolean) = repository.setPinned(id, on)

  /**
   * Chats deleted in the last few seconds, kept so Undo can put them back. Their photos and files
   * are only removed once Undo is no longer offered (see [forgetDeleted]).
   */
  private val recentlyDeleted = java.util.concurrent.ConcurrentHashMap<String, Pair<Chat, Boolean>>()

  fun deleteChat(id: String) {
    val pinned = repository.summaries.value.firstOrNull { it.id == id }?.pinned == true
    val running = if (id == chatId) job else null
    if (id == chatId) newChat()
    viewModelScope.launch {
      running?.join()
      val chat = repository.load(id)
      repository.delete(id)
      if (chat != null) recentlyDeleted[id] = chat to pinned
    }
  }

  /** Puts back the chat [id] that was just deleted. */
  fun undoDelete(id: String) {
    viewModelScope.launch {
      // The delete may still be finishing; wait for it briefly so Undo is never lost.
      var kept = recentlyDeleted.remove(id)
      var tries = 0
      while (kept == null && tries++ < 20) {
        kotlinx.coroutines.delay(50)
        kept = recentlyDeleted.remove(id)
      }
      val (chat, pinned) = kept ?: return@launch
      repository.restore(chat, pinned)
    }
  }

  /** Undo is no longer offered for chat [id]: removes its photos and files for good. */
  fun forgetDeleted(id: String) {
    recentlyDeleted.remove(id)?.let { removeFilesOf(it.first) }
  }

  override fun onCleared() {
    for (id in recentlyDeleted.keys.toList()) forgetDeleted(id)
    super.onCleared()
  }

  /**
   * Saves every chat to the file the person picked, locked with [password] if they chose one,
   * then says how it went.
   */
  fun backup(uri: android.net.Uri, password: CharArray? = null, onDone: (String) -> Unit) {
    viewModelScope.launch {
      val message =
        try {
          val count =
            withContext(Dispatchers.IO) {
              val raw = app.contentResolver.openOutputStream(uri) ?: throw java.io.IOException()
              val out =
                try {
                  if (password == null) raw else BackupLock.lock(raw, password)
                } catch (e: Exception) {
                  raw.close()
                  throw e
                } finally {
                  password?.fill(' ')
                }
              out.use { repository.backupTo(it, app.templates.toJson(), app.profileStore.profile.value.toJson()) }
            }
          app.backups.recordSaved()
          if (count == 1) words(R.string.backup_one) else words(R.string.backup_many, count.toString())
        } catch (e: Exception) {
          words(R.string.backup_failed)
        }
      onDone(message)
    }
  }

  /**
   * Switches automatic backups on, into the [folder] the person just picked, and makes the first
   * one, so a folder that doesn't work shows now and not in a week. It carries on if the screen is
   * closed.
   */
  fun turnOnAutoBackup(folder: android.net.Uri, password: CharArray?, every: BackupEvery, onDone: (String) -> Unit) {
    app.answerScope.launch {
      val kept = app.backups.turnOn(folder, password, every)
      password?.fill(' ')
      when {
        !kept -> onDone(words(R.string.auto_backup_folder_refused))
        repository.lastChange() != null -> saveAutoBackup(onDone)
        else -> onDone(words(R.string.auto_backup_on))
      }
      BackupWorker.schedule(app, app.backups.auto.value != null)
    }
  }

  fun backUpNow(onDone: (String) -> Unit) {
    app.answerScope.launch { saveAutoBackup(onDone) }
  }

  private suspend fun saveAutoBackup(onDone: (String) -> Unit) {
    val count = app.backups.saveNow()
    onDone(
      when (count) {
        null -> words(R.string.auto_backup_failed)
        1 -> words(R.string.backup_one)
        else -> words(R.string.backup_many, count.toString())
      }
    )
  }

  fun setAutoBackupEvery(every: BackupEvery) = app.backups.setEvery(every)

  fun turnOffAutoBackup() {
    app.answerScope.launch {
      app.backups.turnOff()
      BackupWorker.schedule(app, false)
    }
  }

  /**
   * Adds the chats from a backup file the person picked, then says how it went. A backup locked
   * with a password calls [onNeedsPassword] when [password] is missing or doesn't open it, and the
   * screen asks for it and calls this again.
   */
  fun restore(
    uri: android.net.Uri,
    password: CharArray? = null,
    onNeedsPassword: (wrong: Boolean) -> Unit = {},
    onDone: (String) -> Unit,
  ) {
    viewModelScope.launch {
      val message =
        try {
          val opened =
            withContext(Dispatchers.IO) {
              val raw =
                java.io.BufferedInputStream(
                  app.contentResolver.openInputStream(uri) ?: throw java.io.IOException()
                )
              try {
                raw.mark(BackupLock.HEAD_BYTES)
                val head = ByteArray(BackupLock.HEAD_BYTES)
                var got = 0
                while (got < head.size) {
                  val n = raw.read(head, got, head.size - got)
                  if (n < 0) break
                  got += n
                }
                raw.reset()
                when {
                  !BackupLock.isLocked(head.copyOf(got)) -> raw
                  password == null -> {
                    raw.close()
                    null
                  }
                  else ->
                    try {
                      BackupLock.unlock(raw, password)
                    } catch (e: BackupLock.WrongPassword) {
                      raw.close()
                      null
                    }
                }
              } catch (e: Exception) {
                raw.close()
                throw e
              } finally {
                password?.fill(' ')
              }
            }
          if (opened == null) {
            onNeedsPassword(password != null)
            return@launch
          }
          val result = opened.use { repository.restoreFrom(it) }
          val newTemplates = result?.templates?.let { app.templates.addFromBackup(it) } ?: 0
          val templateNote =
            when (newTemplates) {
              0 -> ""
              1 -> words(R.string.templates_added_one)
              else -> words(R.string.templates_added_many, newTemplates.toString())
            } + if (app.profileStore.restore(result?.profile)) words(R.string.profile_restored) else ""
          when {
            result == null -> words(R.string.not_backup)
            result.added == 0 && result.updated == 0 -> words(R.string.up_to_date, templateNote)
            else -> {
              val added =
                if (result.added == 1) words(R.string.chats_one)
                else words(R.string.chats_many, result.added.toString())
              if (result.updated > 0) {
                words(R.string.restored, added, result.updated.toString(), templateNote)
              } else {
                words(R.string.restored_added, added, templateNote)
              }
            }
          }
        } catch (e: Exception) {
          words(R.string.restore_failed)
        }
      onDone(message)
    }
  }

  fun deleteAllChats() {
    val running = job
    newChat()
    viewModelScope.launch {
      running?.join()
      repository.deleteAll()
      // A photo or file attached but not sent yet stays, ready to send.
      val keep = _pending.value.map { it.id }.toSet()
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        store.deleteUnused(keep, now = System.currentTimeMillis() + 1, minAgeMs = 0)
      }
    }
  }

  /** Saves an answer under Saved answers, or takes it off that list if it is already there. */
  fun toggleSaved(messageId: String) {
    if (isAnswering) return
    val list = _messages.value
    val target = list.firstOrNull { it.id == messageId && !it.fromUser } ?: return
    val updated = list.map { if (it.id == messageId) it.copy(saved = !target.saved) else it }
    _messages.value = updated
    _notice.value = words(if (target.saved) R.string.answer_unsaved else R.string.answer_saved)
    val id = chatId
    val created = createdAt
    viewModelScope.launch { save(id, created, updated) }
  }

  /** Thumbs up or down on an answer. Pressing the same rating again clears it. */
  fun rate(messageId: String, rating: Int) {
    if (isAnswering) return
    val list = _messages.value
    val target = list.firstOrNull { it.id == messageId && !it.fromUser } ?: return
    val newRating = if (target.rating == rating) 0 else rating.coerceIn(-1, 1)
    val updated = list.map { if (it.id == messageId) it.copy(rating = newRating) else it }
    _messages.value = updated
    val id = chatId
    val created = createdAt
    viewModelScope.launch { save(id, created, updated) }
  }

  fun stop() {
    if (isAnswering) {
      stopFlag?.set(true)
      mobileDataAnswer?.complete(false)
      engine.stop()
    }
  }

  /**
   * Sends a message.
   *
   * @param action the quick action used, or null for an ordinary message.
   * @param replaceFromId when editing an earlier message: that message and everything
   *   after it are removed first.
   * @return true if the message was accepted.
   */
  fun send(
    text: String,
    action: QuickAction? = null,
    options: Map<String, String> = emptyMap(),
    extra: String? = null,
    replaceFromId: String? = null,
  ): Boolean {
    val attached = _pending.value
    val body =
      text.trim().ifEmpty {
        when {
          // A scanned PDF arrives as a picture of its first page: what it says matters, not how it looks.
          attached.any { it.isImage && it.name.lowercase().endsWith(".pdf") } -> words(R.string.read_scanned_page)
          attached.any { it.isImage } -> words(R.string.describe_photo)
          attached.any { it.isAudio } -> words(R.string.describe_audio)
          attached.isNotEmpty() -> words(R.string.summarise_file)
          else -> ""
        }
      }
    if (body.isEmpty() || isAnswering) return false
    if (finishingElsewhere()) return false
    if (!modelIsComing()) return false

    val (prompt, longFiles) =
      when (val p = plan(action, body, options, extra, attached)) {
        is Plan.Ready -> p
        is Plan.TooLong -> {
          _notice.value = words(R.string.too_long_text, p.wordLimit.toString())
          return false
        }
      }

    var earlier = _messages.value
    if (replaceFromId != null) earlier = earlier.takeWhile { it.id != replaceFromId }
    val userMessage =
      ChatMessage(
        id = newId(),
        fromUser = true,
        text = body,
        time = System.currentTimeMillis(),
        action = action?.id,
        options = options,
        extra = extra?.trim()?.takeIf { it.isNotEmpty() },
        attachments = attached,
      )
    _messages.value = earlier + userMessage
    _pending.value = emptyList()
    borrowed = emptySet()
    if (action == null && attached.isEmpty()) RememberThis.fact(body)?.let { remember(it) }
    answer(
      earlier,
      prompt,
      usesCalculator = action == null || action.usesCalculator,
      temperature = action?.temperature ?: AppConfig.TEMPERATURE,
      images = imagesOf(attached),
      audio = audioOf(attached),
      question = if (longFiles.isEmpty()) body else LongText.opening(body),
      countNote = countNote(action, body, attached, earlier),
      webWanted = action == null && attached.isEmpty() && longFiles.isEmpty() && wantsWeb(body, earlier),
      longFiles = longFiles,
    )
    return true
  }

  /**
   * True when the model is ready or on its way: a question sent while it still loads waits for it
   * (see [awaitModel]). When it couldn't be started, says so and returns false.
   */
  private fun modelIsComing(): Boolean {
    if (engine.state.value !is LlmEngine.State.Failed) return true
    _notice.value = words(R.string.model_not_ready)
    return false
  }

  /** Waits until the model is loaded, saying so on screen. Stop works meanwhile. */
  private suspend fun awaitModel(mine: Int, stopped: AtomicBoolean) {
    if (engine.state.value is LlmEngine.State.Ready) return
    if (mine == generation) _status.value = words(R.string.getting_ready_short)
    // Coming back to the app loads it by itself; this is for when it was put away in between.
    app.loadModel()
    var waited = 0L
    while (engine.state.value !is LlmEngine.State.Ready) {
      if (stopped.get()) throw Stopped()
      val state = engine.state.value
      // "Not loaded" for this long means nothing is loading it.
      if (state is LlmEngine.State.Failed || state is LlmEngine.State.NotLoaded && waited > MODEL_START_MS) throw NotLoaded()
      delay(STOP_CHECK_MS)
      waited = if (state is LlmEngine.State.NotLoaded) waited + STOP_CHECK_MS else 0
    }
    if (mine == generation) _status.value = null
  }

  /** Keeps a fact the person asked to remember, so every chat knows it (see [RememberThis]). */
  private fun remember(fact: String) {
    val profile = profileStore.profile.value
    _notice.value =
      when (val r = RememberThis.add(profile.notes, fact, Profile.MAX_NOTES)) {
        is RememberThis.Result.Added -> {
          profileStore.save(profile.copy(notes = r.notes))
          // Shown with Undo instead of as a plain notice, in case the message wasn't meant to be kept.
          _remembered.value = fact
          null
        }
        RememberThis.Result.Already -> words(R.string.already_remembered)
        RememberThis.Result.NoRoom -> words(R.string.no_room_to_remember)
      }
  }

  /** How a message will be put to the model: whole, read in parts, or refused as too long. */
  private sealed interface Plan {
    data class Ready(val prompt: String, val longFiles: List<Pair<String, String>>) : Plan

    data class TooLong(val wordLimit: Int) : Plan
  }

  private fun plan(
    action: QuickAction?,
    body: String,
    options: Map<String, String>,
    extra: String?,
    attached: List<Attachment>,
  ): Plan {
    val plain = Prompts.build(action, body, options, extra, profileStore.profile.value)
    val prompt = withFiles(plain, attached)
    val limit = maxPromptTokens()
    val size =
      Prompts.estimateTokens(prompt) + attached.count { it.isImage } * IMAGE_TOKENS +
        attached.filter { it.isAudio }.sumOf { store.audioParts(it) } * AudioClip.TOKENS
    if (size <= limit) return Plan.Ready(prompt, emptyList())
    val files = attached.filter { it.isText }.mapNotNull { a -> store.text(a)?.let { a.name to it } }
    if (
      files.isNotEmpty() && attached.none { it.isImage || it.isAudio } &&
        Prompts.estimateTokens(plain) < limit / 2
    ) {
      // Too long to hold at once: the file is read in parts instead.
      return Plan.Ready(plain, files)
    }
    if (attached.isEmpty() && LongText.canReadInParts(action)) {
      // A long pasted text is read in parts too, like a long file.
      val standIn = if (action == null) LongText.pastedStandIn(body) else LongText.IN_THE_NOTES
      return Plan.Ready(
        Prompts.build(action, standIn, options, extra, profileStore.profile.value),
        listOf(LongText.PASTED_NAME to body),
      )
    }
    return Plan.TooLong((limit * 0.6).toInt() / 50 * 50)
  }

  /** Throws away the last answer and asks the model to answer the same message again. */
  fun regenerate() {
    if (isAnswering) return
    if (finishingElsewhere()) return
    val list = _messages.value
    val lastUserIndex = list.indexOfLast { it.fromUser }
    if (lastUserIndex < 0) return
    if (!modelIsComing()) return
    val userMessage = list[lastUserIndex]
    val earlier = list.subList(0, lastUserIndex)
    val action = QuickAction.byId(userMessage.action)
    // Planned the same way as the first time, so a long file or pasted text is read in parts again.
    val (prompt, longFiles) =
      when (
        val p =
          plan(action, userMessage.text, userMessage.options, userMessage.extra, userMessage.attachments)
      ) {
        is Plan.Ready -> p
        is Plan.TooLong -> {
          _notice.value = words(R.string.too_long_text, p.wordLimit.toString())
          return
        }
      }
    _messages.value = earlier + userMessage
    answer(
      earlier,
      prompt,
      usesCalculator = action == null || action.usesCalculator,
      temperature = action?.temperature ?: AppConfig.TEMPERATURE,
      images = imagesOf(userMessage.attachments),
      audio = audioOf(userMessage.attachments),
      question = if (longFiles.isEmpty()) userMessage.text else LongText.opening(userMessage.text),
      countNote = countNote(action, userMessage.text, userMessage.attachments, earlier),
      webWanted =
        action == null &&
          userMessage.attachments.isEmpty() &&
          longFiles.isEmpty() &&
          wantsWeb(userMessage.text, earlier),
      longFiles = longFiles,
    )
  }

  /** Whether a message should be looked up on the web (if the phone is online). */
  private fun wantsWeb(text: String, earlier: List<ChatMessage>): Boolean {
    if (_webSearch.value) return true
    if (!app.webSettings.auto.value) return false
    // A pasted link: read the page it leads to.
    if (com.offlineai.assistant.web.PageLinks.find(text).isNotEmpty()) return true
    if (WebIntent.classify(text) != WebNeed.NONE) return true
    // A short follow-up ("and tomorrow?") to an answer that used the web searches again.
    val last = earlier.lastOrNull()
    return last != null && !last.fromUser && last.web == WebUse.SEARCHED &&
      WebIntent.isShortFollowUp(text)
  }

  private fun answer(
    earlier: List<ChatMessage>,
    prompt: String,
    usesCalculator: Boolean,
    images: List<ByteArray> = emptyList(),
    audio: List<Pair<String, ByteArray>> = emptyList(),
    question: String = "",
    webWanted: Boolean = false,
    longFiles: List<Pair<String, String>> = emptyList(),
    temperature: Double = AppConfig.TEMPERATURE,
    countNote: String? = null,
  ) {
    val mine = ++generation
    val stopped = AtomicBoolean(false)
    stopFlag = stopped
    val answeringChatId = chatId
    val answeringCreatedAt = createdAt
    val shown = _messages.value
    val think = _thinkHarder.value
    // "Write it 50 times" asks for a repeat; anything else that repeats itself is stuck.
    val watchRepeats = !RepeatGuard.askedFor(question)
    val tidiesMaths = !PlainMaths.wantsLatex(question)
    _streaming.value = ""
    _streamingSum.value = null
    _streamingThought.value = ""
    _status.value = null
    // Keeps the answer going if the app is switched away from (see BackgroundAnswers).
    app.answers.started(answeringChatId, stop = { stop() })
    var readyText: String? = null
    job =
      app.answerScope.launch {
        // Save the question straight away so it is not lost if the app is closed.
        save(answeringChatId, answeringCreatedAt, shown)

        val written = StringBuilder()
        val thinking = StringBuilder()
        val calculations = Collections.synchronizedList(mutableListOf<String>())
        // The sum in the question, worked out before the model answers (see WorkedOut).
        // A word count question is about the text, not a sum inside it.
        val workedOut =
          if (usesCalculator && countNote == null && images.isEmpty() && audio.isEmpty() && longFiles.isEmpty()) {
            // A fault in the calculator must never stop the answer, so it is skipped instead. A long
            // pasted text takes a moment to look through, so that isn't done on the screen's thread.
            withContext(Dispatchers.Default) { runCatching { com.offlineai.assistant.llm.WorkedOut.find(question) }.getOrNull() }
          } else {
            null
          }
        workedOut?.let { sum ->
          runCatching { com.offlineai.assistant.llm.WorkedOut.shown(sum) }.getOrNull()?.let {
            Calculations.add(calculations, it)
            // The exact figure shows at once; the AI's own words can take a while.
            if (mine == generation) _streamingSum.value = it
          }
        }
        val workedOutNote = workedOut?.let { runCatching { com.offlineai.assistant.llm.WorkedOut.note(it) }.getOrNull() }.orEmpty()
        val events = Collections.synchronizedList(mutableListOf<CalendarEvent>())
        val offersCalendar = CalendarEvent.wanted(question)
        val clocks = Collections.synchronizedList(mutableListOf<ClockAction>())
        val offersClock = ClockAction.wanted(question)
        val places = Collections.synchronizedList(mutableListOf<MapPlace>())
        val offersMaps = MapPlace.wanted(question)
        val asksRules = RulesQuestion.wanted(question)
        var problem: String? = null
        // A long recording's written-out text, shown under the answer when nothing else was asked.
        var saidNote: String? = null
        // When the model was asked, wrote its first words, and finished, to show how fast it was.
        var askedAt = 0L
        var firstWordsAt = 0L
        var finishedAt = 0L
        // How the answer ended, and how much the model could write and wrote (see AnswerEnding).
        val repeated = AtomicBoolean(false)
        val pieces = java.util.concurrent.atomic.AtomicInteger()
        var room = 0
        var sources = emptyList<WebSource>()
        var webUse = WebUse.NONE
        try {
          awaitModel(mine, stopped)
          var finalPrompt = prompt
          if (longFiles.isNotEmpty()) {
            finalPrompt = readLongFiles(prompt, question, longFiles, mine, stopped)
            if (mine == generation) _status.value = null
          }
          if (webWanted) {
            val search = async {
              try {
                webStep(question, earlier, prompt, mine, stopped)
              } catch (e: CancellationException) {
                throw e
              } catch (t: Throwable) {
                // A web problem never stops the answer: the AI answers from what it knows.
                WebStep(WebPrompt.withoutWeb(prompt, WebPrompt.UNREACHABLE), emptyList(), WebUse.FAILED)
              }
            }
            // Stop works straight away, even while a web service is slow to answer.
            while (!search.isCompleted && !stopped.get()) delay(STOP_CHECK_MS)
            if (stopped.get()) {
              search.cancel()
              throw Stopped()
            }
            val step = search.await()
            finalPrompt = step.prompt
            sources = step.sources
            webUse = step.use
          } else if (!_webSearch.value && !app.webSettings.auto.value &&
            com.offlineai.assistant.web.PageLinks.find(question).isNotEmpty()
          ) {
            // Web search is off, so a pasted link isn't opened: the AI must not guess the page.
            finalPrompt = WebPrompt.linkNotOpened(finalPrompt)
            webUse = WebUse.LINK_OFF
          }
          if (mine == generation) _status.value = null
          if (stopped.get()) throw Stopped()
          if (audio.isNotEmpty()) {
            // The part of the model that listens is loaded only when a recording is sent.
            if (!engine.hearsAudio) {
              if (mine == generation) _status.value = words(R.string.getting_ready_to_listen)
            }
            val canHear = app.loadListening()
            if (mine == generation) _status.value = null
            if (!canHear) throw CannotHear()
          }
          // A recording longer than the model hears at once is written out part by part.
          val hear = mutableListOf<ByteArray>()
          val transcripts = mutableListOf<Pair<String, List<Pair<Int, String>>>>()
          for ((name, bytes) in audio) {
            val pcm = AudioClip.fromWav(bytes)
            if (AudioClip.partCount(pcm.size) <= 1) {
              hear += bytes
              continue
            }
            val parts = AudioClip.parts(pcm)
            val texts = mutableListOf<Pair<Int, String>>()
            var at = 0
            parts.forEachIndexed { i, part ->
              if (stopped.get()) throw Stopped()
              if (mine == generation) {
                _status.value =
                  words(R.string.listening_part, name, (i + 1).toString(), parts.size.toString())
              }
              val out = StringBuilder()
              engine.generate(
                AudioPrompt.SYSTEM,
                emptyList(),
                AudioPrompt.part(i + 1, parts.size),
                emptyList(),
                audio = listOf(AudioClip.wav(part)),
                maxTokens = AudioPrompt.PART_TOKENS,
                temperature = AppConfig.STEADY_TEMPERATURE,
              ) { piece -> synchronized(out) { out.append(piece) } }
              texts += at / AudioClip.SAMPLE_RATE to synchronized(out) { out.toString() }
              at += part.size
            }
            transcripts += name to texts
          }
          if (transcripts.isNotEmpty()) {
            // With no question of their own, the person gets a summary, and the written-out text
            // goes under it as it was heard, so the model does not have to copy it all out again.
            val asked = words(R.string.describe_audio)
            if (finalPrompt.contains(asked)) {
              finalPrompt = finalPrompt.replace(asked, words(R.string.sum_up_long_audio))
              saidNote = AudioPrompt.writtenOut(words(R.string.what_was_said), transcripts)
            }
            finalPrompt = AudioPrompt.withTranscripts(finalPrompt, transcripts)
            if (mine == generation) _status.value = null
          }
          if (stopped.get()) throw Stopped()
          workedOut?.let { sum -> runCatching { com.offlineai.assistant.llm.WorkedOut.questionHint(sum) }.getOrNull()?.let { finalPrompt += it } }
          // The question with the one before it, which a follow-up ("and for 7 years?") is about.
          val asked = listOfNotNull(earlier.lastOrNull { it.fromUser }?.text?.take(400), question).joinToString("\n")
          val instructions =
            AppConfig.SYSTEM_PROMPT + Prompts.dateLine() + profileStore.profile.value.systemAddition()
          val extras =
            (if (usesCalculator) AppConfig.CALCULATOR_PROMPT else "") +
              (if (offersCalendar) AppConfig.CALENDAR_PROMPT else "") +
              (if (offersClock) AppConfig.CLOCK_PROMPT else "") +
              (if (offersMaps) AppConfig.MAPS_PROMPT else "") +
              (if (asksRules) AppConfig.RULES_PROMPT else "") +
              (if (WebIntent.asksAboutTheWeb(question)) AppConfig.WEB_ASKED_PROMPT else "") +
              workedOutNote +
              countNote.orEmpty()
          // Measured, not guessed: what is taken by the instructions can't hold earlier messages.
          val fixedTokens =
            Prompts.estimateTokens(instructions + extras) +
              (if (usesCalculator) Prompts.estimateTokens(CalculatorSchema.forQuestion(asked)) else 0) +
              listOf(offersCalendar, offersClock, offersMaps).count { it } * TOOL_TOKENS
          val promptTokens = Prompts.estimateTokens(finalPrompt)
          val historyRoom = engine.contextTokens - answerTokens() - fixedTokens - SPARE_TOKENS - promptTokens
          var pick = buildHistory(earlier, historyRoom)
          // A long chat's older messages no longer fit, so the model gets a summary of them.
          var earlierNote = ""
          if (pick.dropped.isNotEmpty()) {
            pick = buildHistory(earlier, historyRoom - EarlierChat.RESERVE_TOKENS)
            val summary = earlierSummary(answeringChatId, pick.dropped, pick.keptIds, mine, stopped)
            if (summary != null) earlierNote = EarlierChat.systemLine(summary)
            else pick = buildHistory(earlier, historyRoom)
          }
          val history = pick.turns
          val tools = buildList {
            if (usesCalculator) {
              add(tool(CalculatorTool(asked) { expression, result -> Calculations.add(calculations, "$expression = $result") }))
            }
            if (offersCalendar) {
              add(
                tool(
                  CalendarTool { event ->
                    synchronized(events) {
                      if (events.size >= CalendarEvent.MAX_PER_ANSWER || event in events) false
                      else events.add(event)
                    }
                  }
                )
              )
            }
            if (offersClock) {
              add(
                tool(
                  ClockTool { action ->
                    synchronized(clocks) {
                      if (clocks.size >= ClockAction.MAX_PER_ANSWER || action in clocks) false
                      else clocks.add(action)
                    }
                  }
                )
              )
            }
            if (offersMaps) {
              add(
                tool(
                  MapsTool { place ->
                    synchronized(places) {
                      if (places.size >= MapPlace.MAX_PER_ANSWER || place in places) false
                      else places.add(place)
                    }
                  }
                )
              )
            }
          }
          val given = fixedTokens + AnswerEnding.tokens(earlierNote + history.joinToString("") { it.text } + finalPrompt)
          suspend fun ask(think: Boolean, withTools: Boolean = true) {
            if (stopped.get()) throw Stopped()
            pieces.set(0)
            repeated.set(false)
            room = minOf(if (think) AppConfig.MAX_ANSWER_TOKENS_THINKING else AppConfig.MAX_ANSWER_TOKENS, engine.contextTokens - given)
            // A small model can get stuck on one line until its room is used up, so that is ended here.
            fun watch(soFar: String) {
              if (pieces.incrementAndGet() % REPEAT_CHECK_PIECES != 0 || !watchRepeats) return
              if (RepeatGuard.stuck(soFar) && repeated.compareAndSet(false, true)) engine.stop()
            }
            engine.generate(
              instructions + earlierNote + if (withTools) extras else workedOutNote + countNote.orEmpty(),
              history,
              finalPrompt,
              if (withTools) tools else emptyList(),
              images,
              audio = hear,
              think = think,
              temperature = Prompts.temperatureFor(temperature, history.map { it.text } + finalPrompt),
              onThought = { piece ->
                if (firstWordsAt == 0L) firstWordsAt = System.nanoTime()
                val soFar = synchronized(thinking) { thinking.append(piece).toString() }
                if (mine == generation) _streamingThought.value = soFar
                watch(soFar)
              },
            ) { piece ->
              if (firstWordsAt == 0L) firstWordsAt = System.nanoTime()
              val soFar = synchronized(written) { written.append(piece).toString() }
              if (mine == generation) _streaming.value = if (tidiesMaths) PlainMaths.tidy(soFar) else soFar
              watch(soFar)
            }
          }
          askedAt = System.nanoTime()
          ask(think)
          // Nothing written: all the room went on thinking, or the model lost its way. It is asked once
          // more, straight out, before the person is told that there is no answer.
          if (!stopped.get() && synchronized(written) { written.isBlank() }) {
            val thoughtOnly = synchronized(thinking) { thinking.isNotBlank() }
            if (mine == generation && thoughtOnly) _status.value = words(R.string.answering_now)
            ask(think = false, withTools = thoughtOnly)
            if (mine == generation) _status.value = null
          }
          finishedAt = System.nanoTime()
        } catch (e: Stopped) {
          // Stopped before the answer started: the reply below says so.
        } catch (e: CannotHear) {
          problem = words(R.string.audio_not_supported)
        } catch (e: NotLoaded) {
          problem = words(R.string.model_did_not_start)
        } catch (e: CancellationException) {
          throw e
        } catch (t: Throwable) {
          problem = describeProblem(t)
        }

        val text =
          CorrectedText.dropUnchanged(
            synchronized(written) { written.toString() }
              .trim()
              .let { if (repeated.get()) RepeatGuard.trimmed(it) else it }
              .let { if (tidiesMaths) PlainMaths.tidy(it) else it }
          ).let { answer ->
            val note = saidNote
            if (answer.isEmpty() || note == null) answer else answer + "\n\n" + note
          }.let { answer ->
            // The model sometimes works the sum out again and gets it wrong, so say what the calculator got.
            val sum = workedOut
            val differs =
              sum != null && !stopped.get() &&
                withContext(Dispatchers.Default) {
                  runCatching { com.offlineai.assistant.llm.WorkedOut.differs(sum, answer) }.getOrDefault(false)
                }
            if (sum != null && differs) {
              words(R.string.calculator_got, com.offlineai.assistant.llm.WorkedOut.differsFigure(sum)) + "\n\n" + answer
            } else {
              answer
            }
          }
        val thought = synchronized(thinking) { thinking.toString() }.trim().let { if (watchRepeats) RepeatGuard.trimmed(it) else it }
        val ending =
          when {
            stopped.get() || problem != null -> AnswerEnding.WHOLE
            repeated.get() -> AnswerEnding.REPEATED
            AnswerEnding.ranOut(synchronized(written) { written.toString() }, thought, pieces.get(), room) -> AnswerEnding.NO_ROOM
            else -> AnswerEnding.WHOLE
          }
        val now = System.currentTimeMillis()
        val reply =
          when {
            text.isNotEmpty() ->
              ChatMessage(
                id = newId(),
                fromUser = false,
                text = text,
                time = now,
                calculations = calculations.toList(),
                speed =
                  if (askedAt == 0L || finishedAt == 0L) null
                  else AnswerSpeed.measure(askedAt, firstWordsAt, finishedAt, synchronized(written) { written.toString() }),
                // An answer broken off by a problem can be carried on like a stopped one.
                stopped = stopped.get() || problem != null,
                ending = ending,
                thought = thought,
                sources = sources,
                web = webUse,
                events = synchronized(events) { events.toList() },
                clocks = synchronized(clocks) { clocks.toList() },
                places = synchronized(places) { places.toList() },
                email = EmailDraft.from(question, text),
                textMessage = MessageDraft.from(question, text),
              )
            problem != null -> ChatMessage(newId(), false, problem, now, isError = true)
            stopped.get() ->
              ChatMessage(newId(), false, words(R.string.stopped_dot), now, stopped = true, isError = true)
            thought.isNotEmpty() ->
              ChatMessage(
                newId(),
                false,
                words(R.string.used_room_thinking),
                now,
                isError = true,
                thought = thought,
              )
            else ->
              ChatMessage(
                newId(),
                false,
                words(R.string.no_answer),
                now,
                isError = true,
              )
          }
        val finished = shown + reply
        save(answeringChatId, answeringCreatedAt, finished)
        if (!reply.isError) readyText = reply.text
        if (mine == generation) {
          _messages.value = finished
          _streaming.value = null
          _streamingSum.value = null
          _streamingThought.value = ""
          _status.value = null
          if (problem != null && text.isNotEmpty()) _notice.value = problem
          updateSuggestion()
        }
      }
    job?.invokeOnCompletion { app.answers.finished(readyText, answeringChatId) }
  }

  /**
   * Reads files that are too long to hold at once, one part at a time, and returns the
   * message with short notes on each part in place of the files.
   */
  private suspend fun readLongFiles(
    prompt: String,
    request: String,
    files: List<Pair<String, String>>,
    mine: Int,
    stopped: AtomicBoolean,
  ): String {
    // A part is read on its own, with only short notes to write, so it can fill most of the model's
    // room. Arabic takes about twice as much of it as English, letter for letter.
    val partTokens = engine.contextTokens - MOST_NOTE_TOKENS - PART_SPARE_TOKENS
    val all =
      files.map { (name, text) ->
        val charsPerToken = 0.75 * text.length / AnswerEnding.tokens(text).coerceAtLeast(1)
        name to LongText.chunks(text, (partTokens * charsPerToken).toInt().coerceAtLeast(1500))
      }
    val total = minOf(all.sumOf { it.second.size }, LongText.MAX_CHUNKS).coerceAtLeast(1)
    val noteTokens = ((maxPromptTokens() - Prompts.estimateTokens(prompt) - 250) / total).coerceIn(60, MOST_NOTE_TOKENS)
    var left = LongText.MAX_CHUNKS
    var done = 0
    var skipped = false
    val notes = mutableListOf<LongText.FileNotes>()
    for ((name, parts) in all) {
      if (left == 0) {
        skipped = true
        break
      }
      // A pasted text's "question" is only its own opening, so its parts are spread evenly instead.
      val use = LongText.pick(parts, if (name == LongText.PASTED_NAME) "" else request, left)
      if (use.size < parts.size) skipped = true
      left -= use.size
      val written = mutableListOf<Pair<Int, String>>()
      for (i in use) {
        if (stopped.get()) throw Stopped()
        done++
        if (mine == generation) _status.value = words(R.string.reading_part, name, done.toString(), total.toString())
        val sb = StringBuilder()
        engine.generate(
          "You write short, accurate notes on documents.",
          emptyList(),
          LongText.notesPrompt(name, i + 1, parts.size, request, parts[i]),
          emptyList(),
          maxTokens = noteTokens,
          temperature = AppConfig.STEADY_TEMPERATURE,
        ) { piece -> synchronized(sb) { sb.append(piece) } }
        written += i to synchronized(sb) { sb.toString() }
      }
      notes += LongText.FileNotes(name, parts.size, written)
    }
    if (stopped.get()) throw Stopped()
    return LongText.withNotes(prompt, notes, skipped, picked = true)
  }

  /** Stops an answer that has not started yet, such as during a web search. */
  private class Stopped : Exception()

  /** The model couldn't be started for a question that was waiting for it. */
  private class NotLoaded : Exception()

  /** The model in use has no part that listens to sound. */
  private class CannotHear : Exception()

  private class WebStep(val prompt: String, val sources: List<WebSource>, val use: String)

  /**
   * Looks the question up on the web, if the phone is online and the person allows it, and
   * returns the message for the model with the results in front of it.
   */
  private suspend fun webStep(
    question: String,
    earlier: List<ChatMessage>,
    prompt: String,
    mine: Int,
    stopped: AtomicBoolean,
  ): WebStep {
    val network = Network.current(app)
    if (network == NetworkKind.OFFLINE) {
      // Exchange rates still work offline: Gulf pegs are fixed, others come from the last search.
      if (WebIntent.classify(question) == WebNeed.CURRENCY) {
        val saved = app.web.offlineCurrency(question, localCurrency())
        if (saved != null) {
          return WebStep(WebPrompt.withSavedRates(prompt, saved), emptyList(), WebUse.SAVED_RATES)
        }
      }
      return WebStep(WebPrompt.withoutWeb(prompt, WebPrompt.OFFLINE), emptyList(), WebUse.OFFLINE)
    }
    if (network == NetworkKind.MOBILE && !app.webSettings.mobileData.value) {
      if (mine == generation) _status.value = words(R.string.waiting_mobile_ok)
      if (!askForMobileData() || stopped.get()) {
        return WebStep(
          WebPrompt.withoutWeb(prompt, WebPrompt.NOT_SEARCHED),
          emptyList(),
          WebUse.DECLINED,
        )
      }
    }
    val links = com.offlineai.assistant.web.PageLinks.find(question)
    if (links.isNotEmpty()) return readLinks(links, prompt, mine)
    if (mine == generation) _status.value = words(R.string.searching_web)
    val query = writeQuery(question, earlier)
    if (stopped.get()) return WebStep(prompt, emptyList(), WebUse.NONE)

    val room = (maxPromptTokens() - Prompts.estimateTokens(prompt) - WEB_SPARE_TOKENS) * CHARS_PER_TOKEN
    val budget = room.coerceAtMost(AppConfig.MAX_WEB_CHARS)
    if (budget < MIN_WEB_CHARS) return WebStep(prompt, emptyList(), WebUse.NONE)

    // The question first, then the search words (which also settle follow-ups such as "and tomorrow?").
    val need =
      listOf(question, query).map { WebIntent.classify(it) }.firstOrNull { it != WebNeed.NONE }
        ?: WebNeed.GENERAL
    val home = WebIntent.homeCity(java.time.ZoneId.systemDefault().id)
    // The person's own web search (Brave), if they saved a key; read off the main thread.
    val provider =
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.webSettings.searchProvider() }
    val results = app.web.lookUp(query, need, question, localCurrency(), home, budget, provider)
    return when {
      results.findings.isNotEmpty() ->
        WebStep(
          WebPrompt.withResults(prompt, results),
          results.findings.map { it.source },
          WebUse.SEARCHED,
        )
      !results.reached ->
        WebStep(WebPrompt.withoutWeb(prompt, WebPrompt.UNREACHABLE), emptyList(), WebUse.FAILED)
      else ->
        WebStep(WebPrompt.withoutWeb(prompt, WebPrompt.NOTHING_FOUND), emptyList(), WebUse.NOTHING)
    }
  }

  /** Reads the pages behind links pasted into the message and puts their text in front of the model. */
  private suspend fun readLinks(links: List<String>, prompt: String, mine: Int): WebStep {
    if (mine == generation) _status.value = words(R.string.reading_link)
    val room = (maxPromptTokens() - Prompts.estimateTokens(prompt) - WEB_SPARE_TOKENS) * CHARS_PER_TOKEN
    val budget = room.coerceAtMost(AppConfig.MAX_WEB_CHARS)
    if (budget < MIN_WEB_CHARS) return WebStep(prompt, emptyList(), WebUse.NONE)
    val results = app.web.readLinks(links, budget)
    return if (results.findings.isNotEmpty()) {
      WebStep(WebPrompt.withPages(prompt, results), results.findings.map { it.source }, WebUse.SEARCHED)
    } else {
      WebStep(WebPrompt.linkUnreadable(prompt), emptyList(), WebUse.LINK_FAILED)
    }
  }

  /** Has the model turn the question into a few search words, using the last exchange. */
  private suspend fun writeQuery(question: String, earlier: List<ChatMessage>): String {
    val lastQuestion = earlier.lastOrNull { it.fromUser }?.text
    val lastAnswer = earlier.lastOrNull { !it.fromUser && !it.isError }?.text
    val written = StringBuilder()
    try {
      engine.generate(
        WebPrompt.QUERY_SYSTEM,
        emptyList(),
        WebPrompt.queryRequest(question, lastQuestion, lastAnswer, Prompts.dateLine()),
        emptyList(),
        maxTokens = QUERY_TOKENS,
        temperature = AppConfig.STEADY_TEMPERATURE,
      ) { piece -> synchronized(written) { written.append(piece) } }
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      // The question itself makes a good enough search.
    }
    val query = WebPrompt.cleanQuery(synchronized(written) { written.toString() })
    return query.ifEmpty { WebPrompt.fallbackQuery(question) }
  }

  /** Asks the person whether a search may use mobile data, and waits for the answer. */
  private suspend fun askForMobileData(): Boolean {
    val reply = CompletableDeferred<Boolean>()
    mobileDataAnswer = reply
    _askMobileData.value = true
    return try {
      reply.await()
    } finally {
      _askMobileData.value = false
      mobileDataAnswer = null
    }
  }

  /** The currency of the phone's country, such as AED in the Emirates. */
  private fun localCurrency(): String =
    runCatching { java.util.Currency.getInstance(java.util.Locale.getDefault()).currencyCode }
      .getOrNull() ?: "USD"

  /**
   * The most tokens a single message may use, leaving room for the answer, the instructions and the
   * calculator's description, with some of what a question can add to them.
   */
  private fun maxPromptTokens(): Int =
    engine.contextTokens - answerTokens() - SPARE_TOKENS - ADDED_TOKENS -
      Prompts.estimateTokens(
        AppConfig.SYSTEM_PROMPT + Prompts.dateLine() + profileStore.profile.value.systemAddition() +
          AppConfig.CALCULATOR_PROMPT + CalculatorSchema.forQuestion("")
      )

  /** Room kept for the answer, and for the reasoning when "Think harder" is on. */
  private fun answerTokens(): Int =
    if (_thinkHarder.value) AppConfig.MAX_ANSWER_TOKENS_THINKING else AppConfig.MAX_ANSWER_TOKENS

  /** The earlier messages the model is shown, and the older pairs that no longer fit. */
  private class HistoryPick(
    val turns: List<Turn>,
    val dropped: List<EarlierChat.Pair>,
    val keptIds: List<String> = emptyList(),
  )

  /**
   * Picks the last few question-and-answer pairs to remind the model of, as long
   * as they fit in the space left over after the new message. The older pairs are
   * returned too, so they can be summed up (see [EarlierChat]).
   */
  private fun buildHistory(earlier: List<ChatMessage>, room: Int): HistoryPick {
    class Found(val asked: Turn, val replied: Turn, val plain: EarlierChat.Pair)
    val pairs = mutableListOf<Found>()
    var i = 0
    while (i < earlier.size - 1) {
      val question = earlier[i]
      val reply = earlier[i + 1]
      if (question.fromUser && !reply.fromUser) {
        if (!reply.isError && reply.text.isNotBlank()) {
          val asked =
            withFiles(
              Prompts.build(
                QuickAction.byId(question.action),
                question.text,
                question.options,
                question.extra,
                profileStore.profile.value,
              ),
              question.attachments,
            )
          pairs.add(
            Found(Turn(true, asked), Turn(false, reply.text), EarlierChat.Pair(reply.id, question.text, reply.text))
          )
        }
        i += 2
      } else {
        i += 1
      }
    }
    var budget = room
    var kept = 0
    for (p in pairs.takeLast(AppConfig.CONTEXT_TURNS).reversed()) {
      val cost = Prompts.estimateTokens(p.asked.text) + Prompts.estimateTokens(p.replied.text)
      if (cost > budget) break
      budget -= cost
      kept++
    }
    val chosen = pairs.takeLast(kept)
    return HistoryPick(
      chosen.flatMap { listOf(it.asked, it.replied) },
      pairs.dropLast(kept).map { it.plain },
      chosen.map { it.plain.replyId },
    )
  }

  /**
   * The summary of a long chat's older messages, brought up to date with the pairs that have
   * dropped out of view since it was last written. Returns null if there is none to give.
   */
  private suspend fun earlierSummary(
    chatId: String,
    dropped: List<EarlierChat.Pair>,
    kept: List<String>,
    mine: Int,
    stopped: AtomicBoolean,
  ): String? {
    val saved = repository.loadEarlier(chatId)
    val usable = saved?.takeIf { EarlierChat.buildsOn(it, dropped, kept) }
    val add = EarlierChat.toAdd(saved, dropped, kept)
    if (add.isEmpty()) return usable?.text
    if (stopped.get()) throw Stopped()
    if (mine == generation) _status.value = words(R.string.remembering_earlier)
    val out = StringBuilder()
    try {
      engine.generate(
        EarlierChat.SYSTEM,
        emptyList(),
        EarlierChat.prompt(usable?.text, add),
        emptyList(),
        maxTokens = EarlierChat.SUMMARY_TOKENS,
        temperature = AppConfig.STEADY_TEMPERATURE,
      ) { piece -> synchronized(out) { out.append(piece) } }
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      // Without a fresh summary the answer still comes, just without the older messages.
      if (mine == generation) _status.value = null
      return usable?.text
    }
    if (mine == generation) _status.value = null
    if (stopped.get()) throw Stopped()
    val text = EarlierChat.clean(synchronized(out) { out.toString() })
    if (text.isBlank()) return usable?.text
    repository.saveEarlier(chatId, EarlierChat.Saved(dropped.last().replyId, text))
    return text
  }

  private fun describeProblem(t: Throwable): String {
    val detail = t.message.orEmpty()
    val lower = detail.lowercase()
    return when {
      t is OutOfMemoryError || lower.contains("out of memory") ->
        words(R.string.ran_out_memory)
      lower.contains("not loaded") ->
        words(R.string.model_unloaded)
      lower.contains("token") || lower.contains("context") || lower.contains("too long") ->
        words(R.string.chat_too_long)
      else -> words(R.string.went_wrong, detail.take(160))
    }
  }

  private fun updateSuggestion() {
    _suggestNewChat.value =
      !suggestionDismissed && _messages.value.size >= AppConfig.LONG_CHAT_MESSAGES
  }

  private suspend fun save(id: String, created: Long, list: List<ChatMessage>) {
    if (list.isEmpty()) return
    val named = customTitle
    val title = named ?: ChatTitles.auto(list)
    val saved = repository.save(Chat(id, title, created, System.currentTimeMillis(), list, renamed = named != null))
    // Said once, not after every answer; it is said again if saving fails after working once more.
    if (!saved && !warnedNotSaved) _notice.value = words(R.string.chat_not_saved)
    warnedNotSaved = !saved
  }

  private var warnedNotSaved = false

  private fun newId(): String = UUID.randomUUID().toString()

  // Kept last, so every property it uses is set up first.
  init {
    // An answer that kept going after the chat screen was closed: show its chat again, and
    // its answer as soon as it is saved.
    app.answers.answeringChat.value?.let { id ->
      openChat(id)
      _notice.value = words(R.string.still_answering)
    }
    viewModelScope.launch {
      app.answers.finishedChats.collect { id ->
        if (id == chatId && !isAnswering && _messages.value.lastOrNull()?.fromUser != false) {
          val chat = repository.load(id) ?: return@collect
          if (id == chatId && !isAnswering) {
            _messages.value = chat.messages
            updateSuggestion()
          }
        }
      }
    }
  }

  private companion object {
    const val MAX_FILES = 3
    /** A rough count of how much of the model's memory one photo uses. */
    const val IMAGE_TOKENS = 300
    const val KEY_THINK = "think_harder"
    const val KEY_WEB = "web_search"
    /** Search words are short: a few tokens are enough. */
    const val QUERY_TOKENS = 40
    /** A cautious guess of how many characters of web text fit in one token. */
    const val CHARS_PER_TOKEN = 3
    /** Room kept for the instructions wrapped around the web results. */
    const val WEB_SPARE_TOKENS = 300
    /** Below this, there is no room for useful web results. */
    const val MIN_WEB_CHARS = 600
    /** The longest notes on one part of a long file, and what the request around the part takes. */
    const val MOST_NOTE_TOKENS = 350
    const val PART_SPARE_TOKENS = 400
    /** Room for the description of one more tool, such as the calendar. */
    const val TOOL_TOKENS = 250
    /** Kept free for what the model sends to the calculator and gets back, and for marks between messages. */
    const val SPARE_TOKENS = 200
    /** What a question about sums or rules can add to the instructions. */
    const val ADDED_TOKENS = 300
    /** How many pieces of an answer come in between two looks at whether it repeats itself. */
    const val REPEAT_CHECK_PIECES = 24
    /** How long the model may stay unloaded before a waiting question gives up on it. */
    const val MODEL_START_MS = 10_000L
    /** How often a web search checks whether Stop was pressed. */
    const val STOP_CHECK_MS = 100L
    /** Waits for a pause in typing before searching. */
    const val SEARCH_DELAY_MS = 250L
  }
}
