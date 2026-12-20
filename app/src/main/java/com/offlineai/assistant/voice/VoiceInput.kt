package com.offlineai.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Turns speech into text using the phone's own on-device recognizer, so the audio never
 * leaves the phone. If the phone has no on-device recognizer, voice input is simply not
 * offered; the app never falls back to an online one.
 *
 * Tap once to start, tap again to stop. It also stops by itself after 30 seconds.
 * Use from the main thread only.
 */
class VoiceInput(private val context: Context) {
  private val handler = Handler(Looper.getMainLooper())
  private var recognizer: SpeechRecognizer? = null
  private var onText: ((String) -> Unit)? = null
  private var onProblem: ((String) -> Unit)? = null

  private val _listening = MutableStateFlow(false)
  val listening: StateFlow<Boolean> = _listening

  fun isAvailable(): Boolean = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

  /** @param language a language tag such as "ar-AE" to listen for, or "" for the phone's language. */
  fun start(language: String = "", onText: (String) -> Unit, onProblem: (String) -> Unit) {
    if (_listening.value) return
    if (!isAvailable()) {
      onProblem("Voice input is not available offline on this phone.")
      return
    }
    this.onText = onText
    this.onProblem = onProblem
    val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
    recognizer = r
    r.setRecognitionListener(
      object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onResults(results: Bundle?) {
          val text =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
          finish()
          if (text.isNotBlank()) this@VoiceInput.onText?.invoke(text)
          else this@VoiceInput.onProblem?.invoke("I did not catch that. Please try again.")
        }

        override fun onError(error: Int) {
          finish()
          this@VoiceInput.onProblem?.invoke(describe(error))
        }
      }
    )
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        if (language.isNotEmpty()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
      }
    _listening.value = true
    r.startListening(intent)
    handler.postDelayed({ stop() }, SpeechText.MAX_LISTEN_MS)
  }

  /** Stops recording. The words heard so far are still delivered. */
  fun stop() {
    if (_listening.value) recognizer?.stopListening()
  }

  /** Throws everything away, for example when the screen closes. */
  fun destroy() {
    finish()
  }

  private fun finish() {
    handler.removeCallbacksAndMessages(null)
    _listening.value = false
    recognizer?.destroy()
    recognizer = null
  }

  private fun describe(error: Int): String =
    when (error) {
      SpeechRecognizer.ERROR_NO_MATCH,
      SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I did not catch that. Please try again."
      SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
        "Allow the microphone for Offline AI in the phone's settings to use voice input."
      SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
      SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
        "The offline speech pack for this language is missing. Download it in the phone's " +
          "settings under language and voice input, or pick another language in Settings."
      else -> "Voice input stopped working. Please try again."
    }
}
