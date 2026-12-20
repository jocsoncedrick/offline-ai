package com.offlineai.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.offlineai.assistant.chat.AudioClip
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Records a short voice note for the AI to listen to, straight in the format it expects
 * (one channel, 16,000 samples a second). Stops by itself after [AudioClip.MAX_TOTAL_SECONDS].
 * The sound stays on the phone.
 */
class VoiceRecorder {
  private var record: AudioRecord? = null
  private var thread: Thread? = null
  @Volatile private var running = false
  private val samples = ShortArrayBuilder()

  private val _seconds = MutableStateFlow(0f)
  /** How long it has recorded so far. */
  val seconds: StateFlow<Float> = _seconds

  private val _level = MutableStateFlow(0f)
  /** How loud the sound is right now, from 0 to 1, for a moving bar. */
  val level: StateFlow<Float> = _level

  private val _full = MutableStateFlow(false)
  /** True once the longest recording the AI can hear has been made. */
  val full: StateFlow<Boolean> = _full

  /** Starts recording. Returns false when the microphone can't be used. */
  @SuppressLint("MissingPermission") // The caller asks for the microphone first.
  fun start(): Boolean {
    if (running) return true
    val min =
      AudioRecord.getMinBufferSize(
        AudioClip.SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    if (min <= 0) return false
    val r =
      try {
        AudioRecord(
          MediaRecorder.AudioSource.MIC,
          AudioClip.SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          maxOf(min, AudioClip.SAMPLE_RATE),
        )
      } catch (e: Exception) {
        return false
      }
    if (r.state != AudioRecord.STATE_INITIALIZED) {
      r.release()
      return false
    }
    try {
      r.startRecording()
    } catch (e: Exception) {
      r.release()
      return false
    }
    record = r
    running = true
    val max = AudioClip.MAX_TOTAL_SECONDS * AudioClip.SAMPLE_RATE
    thread =
      Thread {
          val buffer = ShortArray(AudioClip.SAMPLE_RATE / 10)
          while (running) {
            val n = r.read(buffer, 0, buffer.size)
            if (n <= 0) continue
            var peak = 0
            synchronized(samples) {
              for (i in 0 until n) {
                if (samples.size >= max) break
                samples.add(buffer[i])
                peak = maxOf(peak, abs(buffer[i].toInt()))
              }
              _seconds.value = samples.size.toFloat() / AudioClip.SAMPLE_RATE
              if (samples.size >= max) {
                _full.value = true
                running = false
              }
            }
            _level.value = (peak / 12_000f).coerceIn(0f, 1f)
          }
        }
        .apply {
          name = "voice-note"
          start()
        }
    return true
  }

  /** Stops and gives back what was recorded. */
  fun stop(): ShortArray {
    running = false
    runCatching { thread?.join(1000) }
    thread = null
    record?.let {
      runCatching { it.stop() }
      it.release()
    }
    record = null
    _level.value = 0f
    return synchronized(samples) { samples.toArray() }
  }

  private class ShortArrayBuilder {
    private var data = ShortArray(AudioClip.SAMPLE_RATE * 4)
    var size = 0
      private set

    fun add(s: Short) {
      if (size == data.size) data = data.copyOf(data.size * 2)
      data[size++] = s
    }

    fun toArray(): ShortArray = data.copyOf(size)
  }
}
