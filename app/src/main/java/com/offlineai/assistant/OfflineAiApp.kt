package com.offlineai.assistant

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.offlineai.assistant.chat.ChatRepository
import com.offlineai.assistant.chat.ProfileStore
import com.offlineai.assistant.chat.TemplateStore
import com.offlineai.assistant.download.DownloadWorker
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.model.ModelStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Starts with the app and owns the pieces every screen shares.
 *
 * It also loads the AI model when the app comes to the front and unloads it a few
 * seconds after the app goes to the background, to give the memory back to the phone.
 */
class OfflineAiApp : Application() {
  lateinit var modelStore: ModelStore
    private set

  lateinit var engine: LlmEngine
    private set

  lateinit var chats: ChatRepository
    private set

  lateinit var profileStore: ProfileStore
    private set

  /** Text another app sent through the text-selection menu, waiting to be rewritten. */
  val incomingText = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

  /** A home-screen shortcut that opened the app: [SHORTCUT_NEW_CHAT], [SHORTCUT_VOICE] or [SHORTCUT_RECORD]. */
  val shortcut = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

  /** Text shared from another app's Share menu, waiting to go into the message box. */
  val sharedText = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

  /** A photo or file shared from another app's Share menu, waiting to be attached. */
  val sharedFiles = kotlinx.coroutines.flow.MutableStateFlow<List<com.offlineai.assistant.chat.SharedFile>?>(null)

  /** Reads answers aloud. Created only when first used. */
  val speaker: com.offlineai.assistant.voice.Speaker by lazy {
    com.offlineai.assistant.voice.Speaker(this) { voiceSettings.speed.value.rate }
  }

  lateinit var attachments: com.offlineai.assistant.chat.AttachmentStore
    private set

  lateinit var updates: com.offlineai.assistant.update.UpdateStore
    private set

  lateinit var theme: ThemeStore
    private set

  lateinit var lock: AppLock
    private set

  lateinit var templates: TemplateStore
    private set

  /** When chats were last backed up, and the automatic backups. */
  lateinit var backups: com.offlineai.assistant.chat.BackupStore
    private set

  /** The person's web search choices. */
  lateinit var webSettings: com.offlineai.assistant.web.WebSettings
    private set

  /** The person's voice choices. */
  lateinit var voiceSettings: com.offlineai.assistant.voice.VoiceSettings
  lateinit var drafts: com.offlineai.assistant.chat.DraftStore
    private set

  /** Looks things up on the web when a question needs up-to-date information. */
  val web: com.offlineai.assistant.web.WebSearch by lazy {
    com.offlineai.assistant.web.WebSearch().apply {
      savedRates = com.offlineai.assistant.web.SavedRates(java.io.File(filesDir, "rates"))
    }
  }

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  /**
   * Runs answers, so one carries on to the end and is saved even if the chat screen is closed
   * part-way through, for example when the app is swiped away from the recent apps list.
   */
  val answerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var unloadJob: Job? = null
  @Volatile private var inForeground = false
  @Volatile private var holdUntil = 0L

  /** Keeps answers going when the app is switched away from part-way through. */
  lateinit var answers: com.offlineai.assistant.answer.BackgroundAnswers
    private set

  /**
   * Keeps the model loaded for a while after the app goes to the background. Used when
   * the app opens the camera or a file picker, so the model is not reloaded on return.
   */
  fun holdModel(forMs: Long = 180_000L) {
    holdUntil = System.currentTimeMillis() + forMs
  }

  /**
   * Android asks for memory back while the app is in the background: the model is the app's
   * biggest use of memory, so it is unloaded now rather than when [AppConfig.UNLOAD_DELAY_MS]
   * runs out, unless an answer is still being written or a camera or file picker is open.
   */
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (shouldUnloadOnTrim(level, inForeground, answers.running.value, holdUntil - System.currentTimeMillis())) {
      unloadJob?.cancel()
      unloadJob = appScope.launch { engine.unload() }
    }
  }

  companion object {
    /** Whether a memory warning at [level] should unload the model now. */
    fun shouldUnloadOnTrim(level: Int, inForeground: Boolean, answering: Int, heldForMs: Long): Boolean =
      !inForeground && level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND && answering == 0 && heldForMs <= 0

    const val SHORTCUT_NEW_CHAT = "com.offlineai.assistant.NEW_CHAT"
    const val SHORTCUT_VOICE = "com.offlineai.assistant.ASK_BY_VOICE"
    const val SHORTCUT_RECORD = "com.offlineai.assistant.RECORD_VOICE_NOTE"
    val SHORTCUTS = setOf(SHORTCUT_NEW_CHAT, SHORTCUT_VOICE, SHORTCUT_RECORD)
  }

  override fun onCreate() {
    super.onCreate()
    ProblemReport.install(this)
    updates = com.offlineai.assistant.update.UpdateStore(this)
    com.offlineai.assistant.model.Models.setExtra(updates.models.value)
    modelStore = ModelStore(this)
    engine = LlmEngine(this)
    chats = ChatRepository(this)
    profileStore = ProfileStore(this)
    templates = TemplateStore(this)
    backups =
      com.offlineai.assistant.chat.BackupStore(this, chats, templates::toJson) { profileStore.profile.value.toJson() }
    com.offlineai.assistant.chat.BackupWorker.schedule(this, backups.auto.value != null)
    webSettings = com.offlineai.assistant.web.WebSettings(this)
    voiceSettings = com.offlineai.assistant.voice.VoiceSettings(this)
    drafts = com.offlineai.assistant.chat.DraftStore(this)
    attachments = com.offlineai.assistant.chat.AttachmentStore(this)
    com.offlineai.assistant.update.UpdateWorker.schedule(this, updates.enabled.value)
    theme = ThemeStore(this)
    lock = AppLock(this)
    DownloadWorker.createNotificationChannel(this)
    answers =
      com.offlineai.assistant.answer.BackgroundAnswers(
        this,
        onScreen = { inForeground },
        keepPrivate = { lock.enabled.value || lock.hideScreens.value },
      )

    ProcessLifecycleOwner.get()
      .lifecycle
      .addObserver(
        object : DefaultLifecycleObserver {
          override fun onStart(owner: LifecycleOwner) {
            inForeground = true
            holdUntil = 0L
            unloadJob?.cancel()
            answers.clearReady()
            if (!isAnswering()) loadModel()
          }

          override fun onStop(owner: LifecycleOwner) {
            inForeground = false
            lock.lockIfEnabled()
            speaker.stop()
            unloadJob?.cancel()
            unloadJob =
              appScope.launch {
                delay(AppConfig.UNLOAD_DELAY_MS)
                // An answer that is still being written is finished first.
                answers.running.first { it == 0 }
                val extra = holdUntil - System.currentTimeMillis()
                if (extra > 0) delay(extra)
                engine.unload()
              }
          }
        }
      )

    // Load (or switch) the model as soon as one becomes available, for example
    // right after the first download finishes.
    appScope.launch {
      modelStore.active.collectLatest { spec ->
        // A model that finished downloading waits for the answer being written, which was cut to fit
        // the one in use: the two may not keep the same amount of text in mind.
        if (spec != null) awaitAnswer()
        if (inForeground) {
          if (spec == null) engine.unload() else loadModel()
        }
      }
    }
  }

  /**
   * Makes sure the model in use can listen to a sound recording, loading its listening part
   * if needed. Returns false when the model can't listen, and then loads it as before so
   * ordinary answers keep working. A model found unable to listen is remembered, so the
   * phone does not try again every time.
   */
  suspend fun loadListening(): Boolean {
    // In the middle of an answer, so it stays with the model the question was cut to fit.
    val spec = engine.loadedSpec ?: modelStore.active.value ?: return false
    if (engine.hearsAudio) return true
    val prefs = getSharedPreferences("engine", MODE_PRIVATE)
    val key = "cannot_hear_" + spec.id
    if (prefs.getBoolean(key, false)) return false
    engine.load(spec, modelStore.file(spec), ignoreLowMemory = true, withAudio = true)
    if (engine.hearsAudio) return true
    val failed = engine.state.value as? LlmEngine.State.Failed
    if (failed != null) {
      // Short of memory is not the same as unable to listen: that is tried again next time.
      if (!failed.lowMemory) prefs.edit().putBoolean(key, true).apply()
      engine.load(spec, modelStore.file(spec), ignoreLowMemory = true)
    }
    return false
  }

  /** True while an answer is being written, or waits for a model that is on its way. */
  private fun isAnswering(): Boolean {
    val state = engine.state.value
    return answers.running.value > 0 && (state is LlmEngine.State.Ready || state is LlmEngine.State.Loading)
  }

  private suspend fun awaitAnswer() {
    if (isAnswering()) answers.running.first { it == 0 }
  }

  /** Loads the model that is currently in use, if it is not loaded already. */
  fun loadModel(ignoreLowMemory: Boolean = false) {
    val spec = modelStore.active.value ?: return
    appScope.launch { engine.load(spec, modelStore.file(spec), ignoreLowMemory) }
  }
}
