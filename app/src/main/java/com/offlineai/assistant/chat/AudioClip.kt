package com.offlineai.assistant.chat

import java.io.ByteArrayOutputStream

/**
 * Turns decoded sound into the short, plain recording the model listens to: one channel,
 * 16,000 samples a second, 16-bit, in a WAV wrapper, at most [MAX_SECONDS] long.
 */
object AudioClip {
  /** The model hears at most this much of a recording. */
  const val MAX_SECONDS = 30

  /** Samples per second the model expects. */
  const val SAMPLE_RATE = 16_000

  /** Roughly how much room in the model's memory one clip takes. */
  const val TOKENS = 200

  /** File name endings of sound files the app can open. */
  val ENDINGS =
    listOf(".mp3", ".m4a", ".aac", ".wav", ".ogg", ".oga", ".opus", ".amr", ".3gp", ".flac")

  fun isAudioName(name: String): Boolean {
    val lower = name.lowercase()
    return ENDINGS.any { lower.endsWith(it) }
  }

  /** Mixes [channels] interleaved channels down to one by averaging them. */
  fun toMono(samples: ShortArray, channels: Int): ShortArray {
    if (channels <= 1) return samples
    val frames = samples.size / channels
    return ShortArray(frames) { f ->
      var sum = 0
      for (c in 0 until channels) sum += samples[f * channels + c]
      (sum / channels).toShort()
    }
  }

  /** Changes one channel of sound from [fromRate] samples a second to [SAMPLE_RATE]. */
  fun resample(samples: ShortArray, fromRate: Int): ShortArray {
    if (fromRate <= 0 || fromRate == SAMPLE_RATE || samples.isEmpty()) return samples
    val outSize = ((samples.size.toLong() * SAMPLE_RATE) / fromRate).toInt().coerceAtLeast(1)
    val step = fromRate.toDouble() / SAMPLE_RATE
    return ShortArray(outSize) { i ->
      val pos = i * step
      val a = pos.toInt().coerceAtMost(samples.size - 1)
      val b = (a + 1).coerceAtMost(samples.size - 1)
      val t = pos - a
      (samples[a] * (1 - t) + samples[b] * t).toInt().toShort()
    }
  }

  /** One channel at [SAMPLE_RATE], cut to [MAX_SECONDS]. */
  fun prepare(samples: ShortArray, sampleRate: Int, channels: Int): ShortArray {
    val mono = resample(toMono(samples, channels), sampleRate)
    val max = MAX_SECONDS * SAMPLE_RATE
    return if (mono.size > max) mono.copyOf(max) else mono
  }

  /** [pcm] (one channel, 16-bit, [SAMPLE_RATE]) as the bytes of a WAV file. */
  fun wav(pcm: ShortArray): ByteArray {
    val dataSize = pcm.size * 2
    val out = ByteArrayOutputStream(44 + dataSize)
    fun int(v: Int) {
      out.write(v and 0xff)
      out.write((v shr 8) and 0xff)
      out.write((v shr 16) and 0xff)
      out.write((v shr 24) and 0xff)
    }
    fun short(v: Int) {
      out.write(v and 0xff)
      out.write((v shr 8) and 0xff)
    }
    out.write("RIFF".toByteArray(Charsets.US_ASCII))
    int(36 + dataSize)
    out.write("WAVE".toByteArray(Charsets.US_ASCII))
    out.write("fmt ".toByteArray(Charsets.US_ASCII))
    int(16)
    short(1) // plain PCM
    short(1) // one channel
    int(SAMPLE_RATE)
    int(SAMPLE_RATE * 2) // bytes a second
    short(2) // bytes per sample
    short(16) // bits per sample
    out.write("data".toByteArray(Charsets.US_ASCII))
    int(dataSize)
    for (s in pcm) short(s.toInt())
    return out.toByteArray()
  }

  /** How many whole seconds a prepared clip lasts. */
  fun seconds(pcm: ShortArray): Int = pcm.size / SAMPLE_RATE
}
