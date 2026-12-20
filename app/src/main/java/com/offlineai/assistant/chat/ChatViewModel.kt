package com.offlineai.assistant.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.litertlm.tool
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.llm.CalculatorTool
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.llm.Turn
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Holds the chat that is open on screen and talks to the AI engine. */
class ChatViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as OfflineAiApp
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

  private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
  val messages: StateFlow<List<ChatMessage>> = _messages

  /** The answer being written right now, or null when the assistant is not answering. */
  private val _streaming = MutableStateFlow<String?>(null)
  val streaming: StateFlow<String?> = _streaming

  private val chatPrefs = application.getSharedPreferences("chat_options", android.content.Context.MODE_PRIVATE)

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
    viewModelScope.launch { repository.loadSummaries() }
    // Saved, renamed or deleted chats change the results of a search that is still open.
    viewModelScope.launch {
      repository.summaries.collect { if (searchQuery.isNotEmpty()) search(searchQuery) }
    }
  }

  val isAnswering: Boolean
    get() = _streaming.value != null

  fun addPhoto(uri: android.net.Uri, done: () -> Unit = {}) {
    if (_pending.value.any { it.isImage }) {
      _notice.value = "You can attach one photo at a time. Remove the first one to use another."
      done()
      return
    }
    viewModelScope.launch {
      when (val r = store.addImage(uri)) {
        is AttachResult.Added -> _pending.value = _pending.value + r.attachment
        is AttachResult.Problem -> _notice.value = r.message
      }
      done()
    }
  }

  fun addFile(uri: android.net.Uri) {
    if (_pending.value.count { !it.isImage } >= MAX_FILES) {
      _notice.value = "You can attach up to $MAX_FILES files at a time."
      return
    }
    viewModelScope.launch {
      when (val r = store.addFile(uri)) {
        is AttachResult.Added -> _pending.value = _pending.value + r.attachment
        is AttachResult.Problem -> _notice.value = r.message
      }
    }
  }

  fun removePending(a: Attachment) {
    _pending.value = _pending.value - a
    store.delete(listOf(a))
  }

  /** The message text with the contents of attached text files in front of it. */
  private fun withFiles(prompt: String, atts: List<Attachment>): String =
    AttachmentStore.withFiles(
      prompt,
      atts.filter { !it.isImage }.mapNotNull { a -> store.text(a)?.let { a.name to it } },
    )

  private fun imagesOf(atts: List<Attachment>): List<ByteArray> =
    atts.filter { it.isImage }.mapNotNull { store.imageBytes(it) }

  private fun removeFilesOf(chat: Chat?) {
    if (chat != null) store.delete(chat.messages.flatMap { it.attachments })
  }

  fun clearNotice() {
    _notice.value = null
  }

  fun dismissNewChatSuggestion() {
    suggestionDismissed = true
    _suggestNewChat.value = false
  }

  /** Leaves the current chat. An answer still being written is stopped and saved. */
  private fun detach() {
    stop()
    generation++
    _streaming.value = null
    _streamingThought.value = ""
  }

  fun newChat() {
    detach()
    chatId = newId()
    createdAt = System.currentTimeMillis()
    _messages.value = emptyList()
    suggestionDismissed = false
    _suggestNewChat.value = false
  }

  fun openChat(id: String) {
    if (id == chatId) return
    detach()
    viewModelScope.launch {
      val chat = repository.load(id) ?: return@launch
      chatId = chat.id
      createdAt = chat.createdAt
      _messages.value = chat.messages
      suggestionDismissed = false
      updateSuggestion()
    }
  }

  fun deleteChat(id: String) {
    if (id == chatId) {
      val running = job
      newChat()
      viewModelScope.launch {
        running?.join()
        removeFilesOf(repository.load(id))
        repository.delete(id)
      }
    } else {
      viewModelScope.launch {
        removeFilesOf(repository.load(id))
        repository.delete(id)
      }
    }
  }

  fun deleteAllChats() {
    val running = job
    newChat()
    viewModelScope.launch {
      running?.join()
      repository.deleteAll()
      store.deleteAll()
    }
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
          attached.any { it.isImage } -> "Describe this photo."
          attached.isNotEmpty() -> "Summarise this file."
          else -> ""
        }
      }
    if (body.isEmpty() || isAnswering) return false
    if (engine.state.value !is LlmEngine.State.Ready) {
      _notice.value = "The AI model is still getting ready. Please try again in a moment."
      return false
    }

    val prompt =
      withFiles(Prompts.build(action, body, options, extra, profileStore.profile.value), attached)
    val limit = maxPromptTokens()
    val size = Prompts.estimateTokens(prompt) + attached.count { it.isImage } * IMAGE_TOKENS
    if (size > limit) {
      val words = (limit * 0.6).toInt() / 50 * 50
      _notice.value =
        "That text is too long for the AI to read in one go. Please shorten it to about $words words."
      return false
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
    answer(
      earlier,
      prompt,
      usesCalculator = action == null || action.usesCalculator,
      images = imagesOf(attached),
    )
    return true
  }

  /** Throws away the last answer and asks the model to answer the same message again. */
  fun regenerate() {
    if (isAnswering) return
    val list = _messages.value
    val lastUserIndex = list.indexOfLast { it.fromUser }
    if (lastUserIndex < 0) return
    if (engine.state.value !is LlmEngine.State.Ready) {
      _notice.value = "The AI model is still getting ready. Please try again in a moment."
      return
    }
    val userMessage = list[lastUserIndex]
    val earlier = list.subList(0, lastUserIndex)
    _messages.value = earlier + userMessage
    val action = QuickAction.byId(userMessage.action)
    val prompt =
      withFiles(
        Prompts.build(
          action,
          userMessage.text,
          userMessage.options,
          userMessage.extra,
          profileStore.profile.value,
        ),
        userMessage.attachments,
      )
    answer(
      earlier,
      prompt,
      usesCalculator = action == null || action.usesCalculator,
      images = imagesOf(userMessage.attachments),
    )
  }

  private fun answer(
    earlier: List<ChatMessage>,
    prompt: String,
    usesCalculator: Boolean,
    images: List<ByteArray> = emptyList(),
  ) {
    val mine = ++generation
    val stopped = AtomicBoolean(false)
    stopFlag = stopped
    val answeringChatId = chatId
    val answeringCreatedAt = createdAt
    val shown = _messages.value
    val think = _thinkHarder.value
    _streaming.value = ""
    _streamingThought.value = ""
    job =
      viewModelScope.launch {
        // Save the question straight away so it is not lost if the app is closed.
        save(answeringChatId, answeringCreatedAt, shown)

        val written = StringBuilder()
        val thinking = StringBuilder()
        val calculations = Collections.synchronizedList(mutableListOf<String>())
        var problem: String? = null
        try {
          val history = buildHistory(earlier, Prompts.estimateTokens(prompt))
          val tools =
            if (usesCalculator) {
              listOf(
                tool(
                  CalculatorTool { expression, result ->
                    calculations.add("$expression = $result")
                  }
                )
              )
            } else {
              emptyList()
            }
          val base =
            AppConfig.SYSTEM_PROMPT + Prompts.dateLine() + profileStore.profile.value.systemAddition()
          val system = if (usesCalculator) base + AppConfig.CALCULATOR_PROMPT else base
          engine.generate(
            system,
            history,
            prompt,
            tools,
            images,
            think = think,
            onThought = { piece ->
              val soFar = synchronized(thinking) { thinking.append(piece).toString() }
              if (mine == generation) _streamingThought.value = soFar
            },
          ) { piece ->
            val soFar = synchronized(written) { written.append(piece).toString() }
            if (mine == generation) _streaming.value = soFar
          }
        } catch (e: CancellationException) {
          throw e
        } catch (t: Throwable) {
          problem = describeProblem(t)
        }

        val text = synchronized(written) { written.toString() }.trim()
        val thought = synchronized(thinking) { thinking.toString() }.trim()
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
                stopped = stopped.get(),
                thought = thought,
              )
            problem != null -> ChatMessage(newId(), false, problem, now, isError = true)
            stopped.get() ->
              ChatMessage(newId(), false, "Stopped.", now, stopped = true, isError = true)
            thought.isNotEmpty() ->
              ChatMessage(
                newId(),
                false,
                "The AI used all its room for thinking and did not get to the answer. " +
                  "Please try again, ask a shorter question, or switch off Think harder.",
                now,
                isError = true,
                thought = thought,
              )
            else ->
              ChatMessage(
                newId(),
                false,
                "The AI did not write an answer. Please try again or rephrase your message.",
                now,
                isError = true,
              )
          }
        val finished = shown + reply
        save(answeringChatId, answeringCreatedAt, finished)
        if (mine == generation) {
          _messages.value = finished
          _streaming.value = null
          _streamingThought.value = ""
          if (problem != null && text.isNotEmpty()) _notice.value = problem
          updateSuggestion()
        }
      }
  }

  /** The most tokens a single message may use, leaving room for the answer. */
  private fun maxPromptTokens(): Int =
    engine.contextTokens - answerTokens() - AppConfig.RESERVED_TOKENS

  /** Room kept for the answer, and for the reasoning when "Think harder" is on. */
  private fun answerTokens(): Int =
    if (_thinkHarder.value) AppConfig.MAX_ANSWER_TOKENS_THINKING else AppConfig.MAX_ANSWER_TOKENS

  /**
   * Picks the last few question-and-answer pairs to remind the model of, as long
   * as they fit in the space left over after the new message.
   */
  private fun buildHistory(earlier: List<ChatMessage>, promptTokens: Int): List<Turn> {
    val pairs = mutableListOf<Pair<Turn, Turn>>()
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
          pairs.add(Turn(true, asked) to Turn(false, reply.text))
        }
        i += 2
      } else {
        i += 1
      }
    }
    var budget = maxPromptTokens() - promptTokens
    val chosen = ArrayDeque<Turn>()
    for ((asked, replied) in pairs.takeLast(AppConfig.CONTEXT_TURNS).reversed()) {
      val cost = Prompts.estimateTokens(asked.text) + Prompts.estimateTokens(replied.text)
      if (cost > budget) break
      budget -= cost
      chosen.addFirst(replied)
      chosen.addFirst(asked)
    }
    return chosen.toList()
  }

  private fun describeProblem(t: Throwable): String {
    val detail = t.message.orEmpty()
    val lower = detail.lowercase()
    return when {
      t is OutOfMemoryError || lower.contains("out of memory") ->
        "The phone ran out of memory while answering. Close other apps and try again."
      lower.contains("not loaded") ->
        "The AI model was unloaded while the app was in the background. Please try again."
      lower.contains("token") || lower.contains("context") || lower.contains("too long") ->
        "This chat has become too long for the AI. Please start a new chat."
      else -> "Something went wrong while answering. Please try again. (Details: ${detail.take(160)})"
    }
  }

  private fun updateSuggestion() {
    _suggestNewChat.value =
      !suggestionDismissed && _messages.value.size >= AppConfig.LONG_CHAT_MESSAGES
  }

  private suspend fun save(id: String, created: Long, list: List<ChatMessage>) {
    if (list.isEmpty()) return
    val first = list.firstOrNull { it.fromUser }?.text.orEmpty()
    val title = first.replace('\n', ' ').trim().take(48).ifEmpty { "Chat" }
    repository.save(Chat(id, title, created, System.currentTimeMillis(), list))
  }

  private fun newId(): String = UUID.randomUUID().toString()

  private companion object {
    const val MAX_FILES = 3
    /** A rough count of how much of the model's memory one photo uses. */
    const val IMAGE_TOKENS = 300
    const val KEY_THINK = "think_harder"
    /** Waits for a pause in typing before searching. */
    const val SEARCH_DELAY_MS = 250L
  }
}
