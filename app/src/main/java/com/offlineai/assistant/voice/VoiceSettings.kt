package com.offlineai.assistant.voice

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How fast answers are read aloud. */
enum class SpeechSpeed(val label: String, val rate: Float) {
  SLOWER("Slower", 0.8f),
  NORMAL("Normal", 1.0f),
  FASTER("Faster", 1.25f),
  FASTEST("Fastest", 1.5f);

  companion object {
    fun fromName(name: String?): SpeechSpeed = entries.firstOrNull { it.name == name } ?: NORMAL
  }
}

/** Languages the microphone can listen for, as language tags with their names. "" is the phone's own language. */
object ListenLanguages {
  val ALL =
    listOf(
      "" to "Phone's language",
      "en-US" to "English",
      "ar-AE" to "Arabic",
      "hi-IN" to "Hindi",
      "ur-PK" to "Urdu",
      "fil-PH" to "Filipino",
      "ml-IN" to "Malayalam",
      "ta-IN" to "Tamil",
      "bn-IN" to "Bengali",
      "fr-FR" to "French",
      "es-ES" to "Spanish",
      "de-DE" to "German",
      "ru-RU" to "Russian",
      "zh-CN" to "Chinese",
    )

  /** The tag if it is one of [ALL], otherwise "" (the phone's language). */
  fun clean(tag: String?): String = tag?.takeIf { t -> ALL.any { it.first == t } }.orEmpty()

  fun label(tag: String): String = ALL.firstOrNull { it.first == tag }?.second ?: ALL.first().second

  /**
   * The language to listen in. A language picked in Settings wins. With none picked, it follows
   * the app's own language when one is set (so an Arabic app hears Arabic even on an English
   * phone), and otherwise the phone's language ("").
   */
  fun effective(listen: String, app: com.offlineai.assistant.AppLanguage): String =
    clean(listen).ifEmpty {
      when (app) {
        com.offlineai.assistant.AppLanguage.ARABIC -> "ar-AE"
        com.offlineai.assistant.AppLanguage.ENGLISH -> "en-US"
        com.offlineai.assistant.AppLanguage.SYSTEM -> ""
      }
    }
}

/** The person's voice choices, kept on the phone. */
class VoiceSettings(context: Context) {
  private val prefs = context.getSharedPreferences("voice_options", Context.MODE_PRIVATE)

  private val _readAloud = MutableStateFlow(prefs.getBoolean(KEY_READ_ALOUD, false))
  /** Read the answer aloud by itself when the question was spoken with the microphone. */
  val readAloud: StateFlow<Boolean> = _readAloud

  fun setReadAloud(on: Boolean) {
    _readAloud.value = on
    prefs.edit().putBoolean(KEY_READ_ALOUD, on).apply()
  }

  private val _handsFree = MutableStateFlow(prefs.getBoolean(KEY_HANDS_FREE, false))
  /**
   * A spoken question is sent by itself, its answer is read aloud, and the microphone opens
   * again for the next question.
   */
  val handsFree: StateFlow<Boolean> = _handsFree

  fun setHandsFree(on: Boolean) {
    _handsFree.value = on
    prefs.edit().putBoolean(KEY_HANDS_FREE, on).apply()
  }

  private val _speed = MutableStateFlow(SpeechSpeed.fromName(prefs.getString(KEY_SPEED, null)))
  /** How fast answers are read aloud. */
  val speed: StateFlow<SpeechSpeed> = _speed

  fun setSpeed(speed: SpeechSpeed) {
    _speed.value = speed
    prefs.edit().putString(KEY_SPEED, speed.name).apply()
  }

  private val _listenLanguage = MutableStateFlow(ListenLanguages.clean(prefs.getString(KEY_LISTEN_LANGUAGE, "")))
  /** The language the microphone listens for, as a tag such as "ar-AE", or "" for the phone's language. */
  val listenLanguage: StateFlow<String> = _listenLanguage

  fun setListenLanguage(tag: String) {
    val clean = ListenLanguages.clean(tag)
    _listenLanguage.value = clean
    prefs.edit().putString(KEY_LISTEN_LANGUAGE, clean).apply()
  }

  private companion object {
    const val KEY_SPEED = "speech_speed"
    const val KEY_READ_ALOUD = "read_spoken_answers"
    const val KEY_HANDS_FREE = "hands_free"
    const val KEY_LISTEN_LANGUAGE = "listen_language"
  }
}
