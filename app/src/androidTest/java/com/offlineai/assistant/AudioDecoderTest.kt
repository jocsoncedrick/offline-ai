package com.offlineai.assistant

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.offlineai.assistant.chat.AttachResult
import com.offlineai.assistant.chat.AudioClip
import com.offlineai.assistant.chat.AudioDecoder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opens sound files with the phone's own decoders, as the app does with a voice note. */
@RunWith(AndroidJUnit4::class)
class AudioDecoderTest {
  private val app: OfflineAiApp
    get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OfflineAiApp

  private fun tone(seconds: Int, rate: Int, channels: Int): ShortArray =
    ShortArray(seconds * rate * channels) { i ->
      val frame = i / channels
      (sin(2 * PI * 440 * frame / rate) * 8000).toInt().toShort()
    }

  /** A WAV file at any rate and channel count (AudioClip.wav only writes the model's own). */
  private fun wavFile(pcm: ShortArray, rate: Int, channels: Int): File {
    val data = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    pcm.forEach { data.putShort(it) }
    val head = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    head.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVE".toByteArray())
    head.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort())
    head.putInt(rate).putInt(rate * channels * 2).putShort((channels * 2).toShort()).putShort(16)
    head.put("data".toByteArray()).putInt(pcm.size * 2)
    val f = File(app.cacheDir, "tone-$rate-$channels.wav")
    f.writeBytes(head.array() + data.array())
    return f
  }

  /** A voice-note style .m4a file (AAC sound), made with the phone's own encoder. */
  private fun m4aFile(pcm: ShortArray, rate: Int): File {
    val f = File(app.cacheDir, "tone.m4a")
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1)
    format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
    format.setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    encoder.start()
    val muxer = MediaMuxer(f.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var track = -1
    val bytes = ByteArrayOutputStream()
    pcm.forEach {
      bytes.write(it.toInt() and 0xff)
      bytes.write((it.toInt() shr 8) and 0xff)
    }
    val input = bytes.toByteArray()
    var offset = 0
    var inputDone = false
    val info = MediaCodec.BufferInfo()
    while (true) {
      if (!inputDone) {
        val i = encoder.dequeueInputBuffer(10_000)
        if (i >= 0) {
          val buf = encoder.getInputBuffer(i)!!
          val n = minOf(buf.capacity(), input.size - offset)
          if (n <= 0) {
            encoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
          } else {
            buf.put(input, offset, n)
            val timeUs = offset / 2 * 1_000_000L / rate
            encoder.queueInputBuffer(i, 0, n, timeUs, 0)
            offset += n
          }
        }
      }
      val o = encoder.dequeueOutputBuffer(info, 10_000)
      if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
        track = muxer.addTrack(encoder.outputFormat)
        muxer.start()
      } else if (o >= 0) {
        val buf = encoder.getOutputBuffer(o)!!
        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
          muxer.writeSampleData(track, buf, info)
        }
        encoder.releaseOutputBuffer(o, false)
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
      }
    }
    encoder.stop()
    encoder.release()
    muxer.stop()
    muxer.release()
    return f
  }

  @Test fun readsAStereoWavFile() {
    val f = wavFile(tone(3, 44_100, 2), 44_100, 2)
    val d = AudioDecoder.decode(app, Uri.fromFile(f), AudioClip.MAX_SECONDS)
    assertNotNull(d)
    d!!
    assertEquals(44_100, d.sampleRate)
    assertEquals(2, d.channels)
    val clip = AudioClip.prepare(d.samples, d.sampleRate, d.channels)
    assertEquals(3, AudioClip.seconds(clip))
    assertTrue(!d.longer)
  }

  @Test fun readsAVoiceNote() {
    val f = m4aFile(tone(4, 44_100, 1), 44_100)
    val d = AudioDecoder.decode(app, Uri.fromFile(f), AudioClip.MAX_SECONDS)
    assertNotNull(d)
    val clip = AudioClip.prepare(d!!.samples, d.sampleRate, d.channels)
    // AAC adds a few hundredths of a second of padding at either end.
    assertTrue("got ${clip.size} samples", clip.size in (3 * 16_000)..(5 * 16_000))
    assertTrue(clip.any { kotlin.math.abs(it.toInt()) > 2000 })
  }

  @Test fun keepsOnlyTheStartOfALongRecording() {
    val f = wavFile(tone(40, 16_000, 1), 16_000, 1)
    val d = AudioDecoder.decode(app, Uri.fromFile(f), AudioClip.MAX_SECONDS)!!
    assertTrue(d.longer)
    assertEquals(30, AudioClip.seconds(AudioClip.prepare(d.samples, d.sampleRate, d.channels)))
  }

  @Test fun turnsAwayAFileWithNoSound() {
    val f = File(app.cacheDir, "not-sound.mp3")
    f.writeText("This is not a sound file.")
    assertNull(AudioDecoder.decode(app, Uri.fromFile(f), AudioClip.MAX_SECONDS))
  }

  @Test fun attachesARecordingReadyForTheModel() = runBlocking {
    val f = m4aFile(tone(2, 48_000, 1), 48_000)
    val r = app.attachments.addAudio(Uri.fromFile(f), "Voice note.m4a")
    assertTrue(r.toString(), r is AttachResult.Added)
    val att = (r as AttachResult.Added).attachment
    assertTrue(att.isAudio)
    val wav = app.attachments.audioBytes(att)!!
    assertEquals("RIFF", String(wav, 0, 4))
    assertEquals(16_000, ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).getInt(24))
    app.attachments.delete(listOf(att))
  }
}
