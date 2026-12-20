package com.offlineai.assistant.chat

import java.io.ByteArrayOutputStream

/**
 * Turns decoded sound into the short, plain recording the model listens to: one channel,
 * 16,000 samples a second, 16-bit, in a WAV wrapper, at most [MAX_SECONDS] long.
 */
object AudioClip {
  /** The model hears at most this much of a recording at once: one part. */
  const val MAX_SECONDS = 30

  /**
   * The longest recording kept. One longer than [MAX_SECONDS] is heard in parts, each written
   * out, and the answer is written from those words.
   */
  const val MAX_TOTAL_SECONDS = 300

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

  /** One channel at [SAMPLE_RATE], cut to [maxSeconds]. */
  fun prepare(
    samples: ShortArray,
    sampleRate: Int,
    channels: Int,
    maxSeconds: Int = MAX_TOTAL_SECONDS,
  ): ShortArray {
    val mono = resample(toMono(samples, channels), sampleRate)
    val max = maxSeconds * SAMPLE_RATE
    return if (mono.size > max) mono.copyOf(max) else mono
  }

  /** How many parts of at most [MAX_SECONDS] a clip of this many samples is heard in. */
  fun partCount(samples: Int): Int =
    ((samples + MAX_SECONDS * SAMPLE_RATE - 1) / (MAX_SECONDS * SAMPLE_RATE)).coerceAtLeast(1)

  /**
   * Splits a long clip into parts of at most [MAX_SECONDS]. Each cut is made at the quietest
   * moment of the part's last few seconds, so a word is rarely split in two.
   */
  fun parts(pcm: ShortArray): List<ShortArray> {
    val max = MAX_SECONDS * SAMPLE_RATE
    if (pcm.size <= max) return listOf(pcm)
    val out = mutableListOf<ShortArray>()
    val window = SAMPLE_RATE / 10 // a tenth of a second
    val search = 4 * SAMPLE_RATE // the last four seconds of a part
    var start = 0
    while (start < pcm.size) {
      var end = minOf(start + max, pcm.size)
      if (end < pcm.size) {
        var best = end
        var quietest = Long.MAX_VALUE
        var w = end - window
        while (w >= end - search) {
          var energy = 0L
          for (i in w until w + window) energy += kotlin.math.abs(pcm[i].toInt())
          if (energy < quietest) {
            quietest = energy
            best = w + window / 2
          }
          w -= window
        }
        end = best
      }
      out += pcm.copyOfRange(start, end)
      start = end
    }
    return out
  }

  /** The sound of a WAV file written by [wav]. */
  fun fromWav(bytes: ByteArray): ShortArray {
    if (bytes.size <= 44) return ShortArray(0)
    val n = (bytes.size - 44) / 2
    return ShortArray(n) { i ->
      ((bytes[44 + 2 * i].toInt() and 0xff) or (bytes[45 + 2 * i].toInt() shl 8)).toShort()
    }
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

  /** A length as minutes and seconds, such as 2:05, in Western digits. */
  fun clock(seconds: Int): String =
    String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)

  /** How many whole seconds a prepared clip lasts. */
  fun seconds(pcm: ShortArray): Int = pcm.size / SAMPLE_RATE
}
