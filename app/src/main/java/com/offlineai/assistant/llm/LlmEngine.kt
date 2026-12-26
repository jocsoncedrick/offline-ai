package com.offlineai.assistant.llm

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.ActivationDataType
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ToolProvider
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.BuildConfig
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.ProblemReport
import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.ModelSpec
import com.offlineai.assistant.model.ModelStore
import com.offlineai.assistant.model.Models
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One earlier message that the model should remember. */
data class Turn(val fromUser: Boolean, val text: String)

/**
 * Runs the AI model on the phone using Google's LiteRT-LM library.
 *
 * - Tries the graphics chip (GPU) first because it is much faster, and falls back
 *   to the main processor (CPU) if the GPU cannot be used.
 * - Runs the GPU at full precision where the phone can, so numbers come out right (see [FullPrecision]).
 * - Loads the model when asked and frees the memory again on [unload].
 */
class LlmEngine(private val appContext: Context) {

  sealed interface State {
    data object NotLoaded : State

    data object Loading : State

    data class Ready(val modelId: String, val onGpu: Boolean) : State

    /**
     * @param damaged the model file looks broken or incomplete, for example after a download
     *   that was cut off, so downloading it again is the fix.
     */
    data class Failed(val lowMemory: Boolean, val detail: String, val damaged: Boolean = false) : State
  }

  private val prefs = appContext.getSharedPreferences("engine", Context.MODE_PRIVATE)
  private val _state = MutableStateFlow<State>(State.NotLoaded)
  val state: StateFlow<State> = _state

  /** Makes sure loading, answering and unloading never overlap. */
  private val lock = Mutex()
  private var engine: Engine? = null
  private var loadedModelId: String? = null

  /** What is loaded, so it can be started again another way if its first answer fails. */
  @Volatile
  var loadedSpec: ModelSpec? = null
    private set
  private var loadedFile: File? = null
  private val fullPrecision = FullPrecision(prefs, BuildConfig.VERSION_CODE)

  /** True when the loaded model runs on the graphics chip at full precision. */
  @Volatile var fullPrecisionInUse = false
    private set

  /** One answer being asked for, so Stop reaches it wherever it is: waiting, reading or writing. */
  private class Asking {
    val stopped = CompletableDeferred<Unit>()
    val isStopped: Boolean
      get() = stopped.isCompleted
  }

  @Volatile private var asking: Asking? = null

  /**
   * Where the model works. It can't be interrupted while it reads the question, which takes several
   * seconds for a long one, so after Stop it finishes that here while the screen moves on. The next
   * answer waits for it through [lock].
   */
  private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  /** True when the loaded model's listening part is loaded too, for sound recordings. */
  @Volatile
  var hearsAudio = false
    private set
  @Volatile private var conversation: Conversation? = null

  /**
   * Tests only: writes [standIn]'s answer a word at a time instead of a real model, so the chat
   * can be tried on a virtual phone without the large model file. The app never sets it.
   */
  @Volatile private var standIn: ((String) -> String)? = null

  /** Tests only: the instructions the stand-in was last given, to check what the model would see. */
  @Volatile var standInSystemForTests: String? = null
    private set

  /** Tests only; see [standIn]. Pass null to go back to the real model. */
  suspend fun useStandInForTests(modelId: String, answer: ((String) -> String)?) {
    // Waits for a load that is already under way, so it can't overwrite the state set here.
    lock.withLock {
      standIn = answer
      _state.value = if (answer != null) State.Ready(modelId, onGpu = false) else State.NotLoaded
    }
  }

  /** True after Android closed this version of the app for memory while it was in use. */
  val savesMemory: Boolean by lazy {
    MemorySaver(prefs, BuildConfig.VERSION_CODE).shouldSave(ProblemReport.lastClosedForMemory(appContext))
  }

  /** How much text (in tokens) the model can keep in mind at once on this phone. */
  val contextTokens: Int
    get() {
      val spec = loadedSpec ?: (appContext as? OfflineAiApp)?.modelStore?.active?.value
      return contextTokensFor(spec ?: Models.E2B)
    }

  private fun contextTokensFor(spec: ModelSpec): Int =
    Device.contextTokens(Device.totalRamBytes(appContext), spec, savesMemory)

  /**
   * Loads the model into memory. Does nothing if it is already loaded.
   *
   * @param ignoreLowMemory try even when Android reports that memory is short.
   */
  suspend fun load(
    spec: ModelSpec,
    file: File,
    ignoreLowMemory: Boolean = false,
    /** Also load the part that listens to sound. It takes more memory, so only when needed. */
    withAudio: Boolean = false,
  ) {
    if (standIn != null) {
      _state.value = State.Ready(spec.id, onGpu = false)
      return
    }
    lock.withLock {
      if (standIn != null) {
        _state.value = State.Ready(spec.id, onGpu = false)
        return
      }
      if (engine != null && loadedModelId == spec.id && (hearsAudio || !withAudio)) return
      // Said first, so that a question sent now waits for the new model instead of being cut to fit the old one.
      _state.value = State.Loading
      withContext(Dispatchers.IO) {
        closeLocked()

        if (!file.exists()) {
          _state.value = State.Failed(false, "The model file is missing.", damaged = true)
          return@withContext
        }
        if (!ignoreLowMemory && Device.isLowOnMemory(appContext)) {
          _state.value = State.Failed(true, "The phone is low on memory.")
          return@withContext
        }

        startLocked(spec, file, withAudio, full = fullPrecision.shouldTry(spec.id))
      }
    }
  }

  /**
   * Starts the model in the best way this phone can manage and sets [state]. Returns null once it
   * runs, or the last error when no way worked.
   *
   * @param full whether the graphics chip may be asked for full precision.
   */
  private fun startLocked(spec: ModelSpec, file: File, withAudio: Boolean, full: Boolean): Throwable? {
    var lastError: Throwable? = null
    var fullError: Throwable? = null
    val wantFaster = fasterAnswers
    val fullFolder = ModelStore.fullPrecisionFolder(file)
    for (useGpu in backendsToTry()) for (exact in FullPrecision.attempts(useGpu && full)) for (faster in FasterAnswers.attempts(wantFaster)) {
      val way = "${if (useGpu) "GPU" else "CPU"} (full precision $exact, faster answers $faster)"
      try {
        if (exact) {
          // The ones made at half precision are large, so they make room first. A phone whose
          // graphics chip can't run the model still needs the processor's at every start.
          ModelStore.clearSpeedUpFiles(file, file.parentFile, keepProcessors = true)
          fullFolder.mkdirs()
          fullPrecision.trying(spec.id)
        } else if (useGpu) {
          prefs.edit().putBoolean(KEY_GPU_ATTEMPT, true).commit()
        }
        val created =
          Engine(
            EngineConfig(
              modelPath = file.path,
              backend = if (useGpu) Backend.GPU() else Backend.CPU(),
              visionBackend = if (useGpu) Backend.GPU() else Backend.CPU(),
              // Google's own app runs the listening part on the CPU on every phone.
              audioBackend = if (withAudio) Backend.CPU() else null,
              maxNumTokens = contextTokensFor(spec),
              maxNumImages = 1,
              cacheDir = if (exact) fullFolder.path else null,
              activationDataType = if (exact) ActivationDataType.FLOAT32 else null,
              // Guesses a few words ahead and checks them in one step; off unless switched on.
              speculativeDecodingConfig =
                if (faster) SpeculativeDecodingConfig(SpeculativeDecodingMode.ADAPTIVE) else null,
            )
          )
        try {
          created.initialize()
        } catch (t: Throwable) {
          runCatching { created.close() }
          throw t
        }
        engine = created
        fasterInUse = faster
        if (wantFaster && !faster) {
          // This model or phone can't use it; switch it back off and say so in Settings.
          prefs.edit().putBoolean(KEY_FASTER, false).putBoolean(KEY_FASTER_UNSUPPORTED, true).commit()
        }
        loadedModelId = spec.id
        loadedSpec = spec
        loadedFile = file
        fullPrecisionInUse = exact
        hearsAudio = withAudio
        if (useGpu) prefs.edit().putInt(KEY_GPU_CRASHES, 0).commit()
        // Everything the engine reads now is in the other folder.
        if (exact) ModelStore.clearSpeedUpFiles(file, file.parentFile)
        if (useGpu && !exact && fullError != null) {
          // The graphics chip itself is fine, so it was full precision that it couldn't do.
          if (looksLikeLowMemory(fullError)) fullPrecision.ranOutOfMemory(spec.id) else fullPrecision.failed(spec.id)
          ModelStore.clearSpeedUpFiles(file, fullFolder)
        }
        _state.value = State.Ready(spec.id, useGpu)
        Log.i(TAG, "Model ${spec.id} loaded on $way")
        return null
      } catch (t: Throwable) {
        lastError = t
        if (exact) fullError = t
        Log.w(TAG, "Could not load on $way: ${t.message}")
      } finally {
        if (exact) fullPrecision.survived(spec.id)
        else if (useGpu) prefs.edit().putBoolean(KEY_GPU_ATTEMPT, false).commit()
      }
    }
    _state.value =
      State.Failed(
        lowMemory = looksLikeLowMemory(lastError),
        detail = lastError?.message ?: "Unknown error",
        damaged = looksLikeDamagedFile(lastError?.message),
      )
    return lastError ?: IllegalStateException("The AI model could not be started.")
  }

  /**
   * GPU first, CPU as the fallback. If starting on the GPU crashed the whole app
   * twice in a row, the GPU is skipped so the app does not keep crashing.
   */
  private fun backendsToTry(): List<Boolean> {
    if (prefs.getBoolean(KEY_GPU_ATTEMPT, false)) {
      val crashes = prefs.getInt(KEY_GPU_CRASHES, 0) + 1
      prefs.edit().putInt(KEY_GPU_CRASHES, crashes).putBoolean(KEY_GPU_ATTEMPT, false).commit()
    }
    return if (prefs.getInt(KEY_GPU_CRASHES, 0) >= 2) listOf(false) else listOf(true, false)
  }

  /** The "Faster answers" test switch on the AI model screen. Off by default. */
  val fasterAnswers: Boolean
    get() = prefs.getBoolean(KEY_FASTER, false)

  /** True when the switch was on but the model could not start with it, so it was turned off. */
  val fasterAnswersUnsupported: Boolean
    get() = prefs.getBoolean(KEY_FASTER_UNSUPPORTED, false)

  /** True when the loaded model is using faster answers right now. */
  @Volatile var fasterInUse: Boolean = false
    private set

  /** Turns faster answers on or off. The model starts again with it the next time it is needed. */
  suspend fun setFasterAnswers(on: Boolean) {
    prefs.edit().putBoolean(KEY_FASTER, on).putBoolean(KEY_FASTER_UNSUPPORTED, false).commit()
    unload()
  }

  /** Lets the person try the faster GPU mode again after it was switched off. */
  fun resetGpuChoice() {
    prefs.edit().putInt(KEY_GPU_CRASHES, 0).putBoolean(KEY_GPU_ATTEMPT, false).commit()
    fullPrecision.forget()
  }

  private fun looksLikeLowMemory(t: Throwable?): Boolean {
    if (t is OutOfMemoryError) return true
    val text = t?.message?.lowercase().orEmpty()
    return text.contains("out of memory") ||
      text.contains("outofmemory") ||
      text.contains("failed to allocate")
  }

  /** Frees the memory used by the model. */
  suspend fun unload() {
    // The tests' stand-in holds no memory, and a timer left from an earlier test must not stop it.
    if (standIn != null) return
    stop()
    lock.withLock {
      withContext(Dispatchers.IO) { closeLocked() }
      _state.value = State.NotLoaded
    }
  }

  private fun closeLocked() {
    runCatching { conversation?.close() }
    conversation = null
    runCatching { engine?.close() }
    engine = null
    loadedModelId = null
    loadedSpec = null
    loadedFile = null
    fullPrecisionInUse = false
    hearsAudio = false
  }

  /**
   * Stops the answer that is being waited for or written, if any: [generate] returns at once, and
   * the model is told to stop in the background (see [answerLocked]).
   */
  fun stop() {
    asking?.stopped?.complete(Unit)
  }

  /**
   * Asks the model for an answer and passes it on piece by piece as it is written.
   *
   * @param history the few earlier messages the model should remember.
   * @param tools extra abilities, such as the calculator.
   * @param think lets the model reason step by step before it answers ("Think harder").
   * @param onThought called with each new piece of that reasoning.
   * @param onText called with each new piece of the answer.
   */
  suspend fun generate(
    systemPrompt: String,
    history: List<Turn>,
    prompt: String,
    tools: List<ToolProvider>,
    images: List<ByteArray> = emptyList(),
    /** Sound recordings, as WAV files (see AudioClip). */
    audio: List<ByteArray> = emptyList(),
    think: Boolean = false,
    /** A smaller answer limit than usual, for short jobs such as writing search words. */
    maxTokens: Int? = null,
    /** How freely words are picked: [AppConfig.TEMPERATURE], or steadier for jobs that keep to a text. */
    temperature: Double = AppConfig.TEMPERATURE,
    onThought: (String) -> Unit = {},
    onText: (String) -> Unit,
  ) {
    val mine = Asking()
    asking = mine
    // Nothing the model still writes after Stop reaches the screen.
    val answering =
      work.async {
        lock.withLock {
          if (mine.isStopped) return@withLock
          answerLocked(
            mine,
            systemPrompt,
            history,
            prompt,
            tools,
            images,
            audio,
            think,
            maxTokens,
            temperature,
            { if (!mine.isStopped) onThought(it) },
            { if (!mine.isStopped) onText(it) },
          )
        }
      }
    try {
      select<Unit> {
        answering.onAwait {}
        mine.stopped.onAwait {}
      }
    } catch (e: CancellationException) {
      // Nobody is waiting for the answer any more.
      mine.stopped.complete(Unit)
      throw e
    } finally {
      if (asking === mine) asking = null
    }
  }

  private suspend fun answerLocked(
    mine: Asking,
    systemPrompt: String,
    history: List<Turn>,
    prompt: String,
    tools: List<ToolProvider>,
    images: List<ByteArray>,
    audio: List<ByteArray>,
    think: Boolean,
    maxTokens: Int?,
    temperature: Double,
    onThought: (String) -> Unit,
    onText: (String) -> Unit,
  ) {
    standIn?.let { answer ->
      standInSystemForTests = systemPrompt
      for ((i, word) in answer(prompt).split(" ").withIndex()) {
        if (mine.isStopped) break
        delay(STAND_IN_WORD_MS)
        onText(if (i == 0) word else " $word")
      }
      return
    }
    suspend fun ask(thought: (String) -> Unit, text: (String) -> Unit) {
      val current = engine ?: throw IllegalStateException("The AI model is not loaded.")
      // A fresh conversation for every answer keeps the model's memory small:
      // only the last few messages are passed in.
      runCatching { conversation?.close() }
      conversation = null
      val config =
        ConversationConfig(
          systemInstruction = Contents.of(systemPrompt),
          initialMessages =
            history.map { if (it.fromUser) Message.user(it.text) else Message.model(it.text) },
          tools = tools,
          samplerConfig = SamplerConfig(topK = 64, topP = 0.95, temperature = temperature),
          maxOutputToken =
            maxTokens
              ?: if (think) AppConfig.MAX_ANSWER_TOKENS_THINKING else AppConfig.MAX_ANSWER_TOKENS,
        )
      if (mine.isStopped) return
      val active = current.createConversation(config)
      conversation = active

      // Told again until it has stopped, since being told just before it starts has no effect.
      val stopper =
        work.launch {
          mine.stopped.await()
          while (true) {
            runCatching { active.cancelProcess() }
            delay(STOP_AGAIN_MS)
          }
        }
      try {
        suspendCancellableCoroutine<Unit> { continuation ->
          val callback =
            object : MessageCallback {
              override fun onMessage(message: Message) {
                val reasoning = message.channels[THOUGHT_CHANNEL]
                if (!reasoning.isNullOrEmpty()) thought(reasoning)
                val piece = message.toString()
                if (piece.isNotEmpty()) text(piece)
              }

              override fun onDone() {
                if (continuation.isActive) continuation.resume(Unit)
              }

              override fun onError(throwable: Throwable) {
                if (!continuation.isActive) return
                if (throwable is CancellationException) {
                  // The person pressed Stop. That is not an error.
                  continuation.resume(Unit)
                } else {
                  continuation.resumeWithException(throwable)
                }
              }
            }
          try {
            active.sendMessageAsync(
              if (images.isEmpty() && audio.isEmpty()) Message.user(prompt)
              else
                Message.user(
                  Contents.of(
                    images.map { Content.ImageBytes(it) } +
                      audio.map { Content.AudioBytes(it) } +
                      Content.Text(prompt)
                  )
                ),
              callback,
              extraContext = mapOf("enable_thinking" to think),
            )
          } catch (t: Throwable) {
            if (continuation.isActive) continuation.resumeWithException(t)
          }
        }
      } finally {
        stopper.cancelAndJoin()
      }
    }
    val spec = loadedSpec
    val file = loadedFile
    if (!fullPrecisionInUse || spec == null || file == null || fullPrecision.works(spec.id)) {
      ask(onThought, onText)
      return
    }
    // The first answer at full precision is watched: a few graphics chips start the model with
    // it and then can't write a word. Those go back to half precision and are asked again.
    val wrote = AtomicBoolean(false)
    fun writing() {
      if (wrote.compareAndSet(false, true)) fullPrecision.worked(spec.id)
    }
    fullPrecision.trying(spec.id)
    try {
      ask({ writing(); onThought(it) }, { writing(); onText(it) })
      return
    } catch (t: Throwable) {
      if (t is CancellationException || wrote.get() || mine.isStopped) throw t
      Log.w(TAG, "No first answer at full precision, so trying half precision: ${t.message}")
    } finally {
      if (!wrote.get()) fullPrecision.survived(spec.id)
    }
    val withAudio = hearsAudio
    closeLocked()
    startLocked(spec, file, withAudio, full = false)?.let { throw it }
    if (mine.isStopped) return
    var answered = false
    ask({ answered = true; onThought(it) }, { answered = true; onText(it) })
    // Only now is it sure that full precision was the trouble, and not the question.
    if (answered) {
      fullPrecision.failed(spec.id)
      ModelStore.clearSpeedUpFiles(file, ModelStore.fullPrecisionFolder(file))
    }
  }

  companion object {
    private const val STAND_IN_WORD_MS = 60L

    /** How often the model is told to stop until it has. */
    private const val STOP_AGAIN_MS = 500L

    /** True when the engine's error says the model file itself could not be read. */
    fun looksLikeDamagedFile(message: String?): Boolean {
      val text = message?.lowercase() ?: return false
      return listOf(
          "magic number",
          "failed to read",
          "unexpected end",
          "truncated",
          "corrupt",
          "not a valid",
          "invalid file",
          "flatbuffer",
          "unable to open",
        )
        .any { it in text }
    }

    private const val TAG = "OfflineAiEngine"
    /** Where the model's step-by-step reasoning arrives when thinking is on. */
    private const val THOUGHT_CHANNEL = "thought"
    private const val KEY_GPU_ATTEMPT = "gpu_attempt_in_progress"
    private const val KEY_GPU_CRASHES = "gpu_crashes"
    private const val KEY_FASTER = "faster_answers"
    private const val KEY_FASTER_UNSUPPORTED = "faster_answers_unsupported"
  }
}
