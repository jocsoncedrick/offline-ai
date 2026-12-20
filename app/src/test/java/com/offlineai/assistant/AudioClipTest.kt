package com.offlineai.assistant

import com.offlineai.assistant.chat.Attachment
import com.offlineai.assistant.chat.AudioClip
import com.offlineai.assistant.chat.FileKinds
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioClipTest {
  @Test
  fun knowsSoundFiles() {
    assertTrue(AudioClip.isAudioName("Voice note 12.M4A"))
    assertTrue(AudioClip.isAudioName("meeting.mp3"))
    assertTrue(AudioClip.isAudioName("PTT-20261220.opus"))
    assertFalse(AudioClip.isAudioName("notes.txt"))
    assertFalse(AudioClip.isAudioName("film.mp4"))
  }

  @Test
  fun givesSharedSoundFilesAnEnding() {
    assertEquals("Voice note.m4a", FileKinds.withExtension("Voice note", "audio/mp4"))
    assertEquals("clip.mp3", FileKinds.withExtension("clip", "audio/mpeg"))
    assertEquals("a.ogg", FileKinds.withExtension("a.ogg", "audio/ogg"))
  }

  @Test
  fun mixesStereoToOneChannel() {
    val stereo = shortArrayOf(100, 300, -200, -400)
    assertArrayEquals(shortArrayOf(200, -300), AudioClip.toMono(stereo, 2))
  }

  @Test
  fun changesTheSampleRate() {
    val oneSecondAt48k = ShortArray(48_000) { 1000 }
    val out = AudioClip.resample(oneSecondAt48k, 48_000)
    assertEquals(16_000, out.size)
    assertTrue(out.all { it.toInt() == 1000 })
    val oneSecondAt8k = ShortArray(8_000) { (it * 2).toShort() }
    val up = AudioClip.resample(oneSecondAt8k, 8_000)
    assertEquals(16_000, up.size)
    // Halfway between two samples lies between their values.
    assertEquals(1, up[1].toInt())
  }

  @Test
  fun keepsOnlyTheFirstThirtySeconds() {
    val minute = ShortArray(60 * 44_100 * 2)
    val clip = AudioClip.prepare(minute, 44_100, 2)
    assertEquals(AudioClip.MAX_SECONDS * AudioClip.SAMPLE_RATE, clip.size)
    assertEquals(30, AudioClip.seconds(clip))
  }

  @Test
  fun writesAPlainWavFile() {
    val pcm = shortArrayOf(1, -1, 32767)
    val wav = AudioClip.wav(pcm)
    assertEquals(44 + 6, wav.size)
    assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
    assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
    assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals(42, b.getInt(4))
    assertEquals(1, b.getShort(22).toInt()) // one channel
    assertEquals(16_000, b.getInt(24))
    assertEquals(16, b.getShort(34).toInt())
    assertEquals(6, b.getInt(40))
    assertEquals(-1, b.getShort(46).toInt())
    assertEquals(32767, b.getShort(48).toInt())
  }

  @Test
  fun recordingsAreSavedWithTheChat() {
    val a = Attachment("id", "Voice note.m4a", isImage = false, isAudio = true)
    val back = Attachment.fromJson(a.toJson())
    assertEquals(a, back)
    assertFalse(back.isText)
    // Older chats saved before recordings existed still read as files.
    val old = Attachment.fromJson(org.json.JSONObject("""{"id":"x","name":"a.txt","image":false}"""))
    assertTrue(old.isText)
  }
}
