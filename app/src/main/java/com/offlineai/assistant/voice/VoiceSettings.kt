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

  private companion object {
    const val KEY_SPEED = "speech_speed"
    const val KEY_READ_ALOUD = "read_spoken_answers"
    const val KEY_HANDS_FREE = "hands_free"
  }
}
