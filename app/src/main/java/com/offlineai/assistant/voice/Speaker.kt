package com.offlineai.assistant.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Reads answers aloud with the phone's built-in voice. Only one answer is read at a time.
 * The voice is created the first time it is needed. Use from the main thread only.
 */
class Speaker(private val context: Context, private val rate: () -> Float = { 1f }) {
  private var tts: TextToSpeech? = null
  private var ready = false
  private var pending: Pair<String, String>? = null

  private val _speakingId = MutableStateFlow<String?>(null)
  /** The id of the message being read aloud, or null. */
  val speakingId: StateFlow<String?> = _speakingId

  private val _finished = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
  /** The id of each message read to its end. Not sent when reading is stopped. */
  val finished: kotlinx.coroutines.flow.SharedFlow<String> = _finished

  /** Starts reading [text]. Reading the same message again stops it. */
  fun toggle(id: String, text: String) {
    if (_speakingId.value == id) {
      stop()
      return
    }
    stop()
    _speakingId.value = id
    if (tts == null) {
      pending = id to text
      tts =
        TextToSpeech(context.applicationContext) { status ->
          ready = status == TextToSpeech.SUCCESS
          val wanted = pending
          pending = null
          if (!ready) {
            _speakingId.value = null
          } else {
            tts?.language = Locale.getDefault()
            tts?.setOnUtteranceProgressListener(listener)
            if (wanted != null && _speakingId.value == wanted.first) speak(wanted.first, wanted.second)
          }
        }
    } else if (ready) {
      speak(id, text)
    } else {
      pending = id to text
    }
  }

  fun stop() {
    pending = null
    tts?.stop()
    _speakingId.value = null
  }

  fun shutdown() {
    stop()
    tts?.shutdown()
    tts = null
    ready = false
  }

  private fun speak(id: String, text: String) {
    tts?.setSpeechRate(rate())
    tts?.language = voiceLanguage(text)
    val parts = SpeechText.chunk(text)
    if (parts.isEmpty()) {
      _speakingId.value = null
      return
    }
    parts.forEachIndexed { index, part ->
      val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
      val utterance = if (index == parts.lastIndex) "$id|last" else "$id|$index"
      tts?.speak(part, mode, null, utterance)
    }
  }

  /**
   * The language to read [text] in: the one its letters show (an Arabic answer gets an Arabic
   * voice) when the phone has a voice for it, and otherwise the phone's own language.
   */
  private fun voiceLanguage(text: String): Locale {
    val phone = Locale.getDefault()
    val tag = SpeechLanguage.detect(text) ?: return phone
    if (tag == phone.language) return phone
    val wanted = Locale.forLanguageTag(tag)
    val has = tts?.isLanguageAvailable(wanted) ?: TextToSpeech.LANG_NOT_SUPPORTED
    return if (has >= TextToSpeech.LANG_AVAILABLE) wanted else phone
  }

  private val listener =
    object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String?) {}

      override fun onDone(utteranceId: String?) {
        if (utteranceId?.endsWith("|last") == true) {
          _speakingId.value = null
          _finished.tryEmit(utteranceId.substringBeforeLast('|'))
        }
      }

      @Deprecated("Deprecated in Java")
      override fun onError(utteranceId: String?) {
        _speakingId.value = null
      }
    }
}
