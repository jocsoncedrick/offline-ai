package com.offlineai.assistant.chat

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/** Reads the sound of an audio file on the phone, using Android's own decoders. */
object AudioDecoder {
  /** The first part of a recording, as 16-bit samples. [longer] is true when it went on past it. */
  class Decoded(val samples: ShortArray, val sampleRate: Int, val channels: Int, val longer: Boolean)

  /** Decodes at most [maxSeconds] of [uri]. Returns null when it holds no sound Android can play. */
  fun decode(context: Context, uri: Uri, maxSeconds: Int): Decoded? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
      extractor.setDataSource(context, uri, null)
      val track =
        (0 until extractor.trackCount).firstOrNull {
          extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return null
      extractor.selectTrack(track)
      val format = extractor.getTrackFormat(track)
      val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
      var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
      var floatPcm = false
      val decoder = MediaCodec.createDecoderByType(mime)
      codec = decoder
      decoder.configure(format, null, null, 0)
      decoder.start()

      val out = ShortBuilder()
      val info = MediaCodec.BufferInfo()
      var inputDone = false
      var longer = false
      var idle = 0
      while (true) {
        if (!inputDone) {
          val i = decoder.dequeueInputBuffer(TIMEOUT_US)
          if (i >= 0) {
            val buffer = decoder.getInputBuffer(i)!!
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) {
              decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              inputDone = true
            } else {
              decoder.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
              extractor.advance()
            }
          }
        }
        val o = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
        when {
          o == MediaCodec.INFO_TRY_AGAIN_LATER -> {
            // A decoder that never finishes is given up on after about five seconds.
            if (inputDone && ++idle > 500) break
          }
          o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            val f = decoder.outputFormat
            rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            floatPcm =
              f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
          }
          o >= 0 -> {
            val buffer = decoder.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
            buffer.position(info.offset)
            buffer.limit(info.offset + info.size)
            if (floatPcm) {
              val fb = buffer.asFloatBuffer()
              while (fb.hasRemaining()) out.add((fb.get().coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort())
            } else {
              val sb = buffer.asShortBuffer()
              while (sb.hasRemaining()) out.add(sb.get())
            }
            decoder.releaseOutputBuffer(o, false)
            val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            if (out.size >= maxSeconds.toLong() * rate * channels) {
              longer = !end
              break
            }
            if (end) break
          }
        }
      }
      if (out.size == 0) return null
      return Decoded(out.toArray(), rate, channels, longer)
    } catch (e: Exception) {
      return null
    } finally {
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
      extractor.release()
    }
  }

  private const val TIMEOUT_US = 10_000L

  private class ShortBuilder {
    private var data = ShortArray(1 shl 16)
    var size = 0
      private set

    fun add(s: Short) {
      if (size == data.size) data = data.copyOf(data.size * 2)
      data[size++] = s
    }

    fun toArray(): ShortArray = data.copyOf(size)
  }
}
