package com.offlineai.assistant

import com.offlineai.assistant.chat.Attachment
import com.offlineai.assistant.chat.AudioClip
import com.offlineai.assistant.chat.AudioPrompt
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
  fun keepsOnlyTheFirstFiveMinutes() {
    val sixMinutes = ShortArray(6 * 60 * 16_000)
    val clip = AudioClip.prepare(sixMinutes, 16_000, 1)
    assertEquals(AudioClip.MAX_TOTAL_SECONDS * AudioClip.SAMPLE_RATE, clip.size)
    assertEquals(300, AudioClip.seconds(clip))
    val short = AudioClip.prepare(ShortArray(60 * 44_100 * 2), 44_100, 2, maxSeconds = 30)
    assertEquals(30, AudioClip.seconds(short))
  }

  @Test
  fun countsTheParts() {
    val second = AudioClip.SAMPLE_RATE
    assertEquals(1, AudioClip.partCount(0))
    assertEquals(1, AudioClip.partCount(30 * second))
    assertEquals(2, AudioClip.partCount(30 * second + 1))
    assertEquals(10, AudioClip.partCount(300 * second))
  }

  @Test
  fun cutsALongRecordingAtAQuietMoment() {
    val second = AudioClip.SAMPLE_RATE
    // 70 seconds of loud sound with a quiet half second starting at 28 s.
    val pcm = ShortArray(70 * second) { i ->
      if (i in 28 * second until 28 * second + second / 2) 0 else if (i % 2 == 0) 8000 else -8000
    }
    val parts = AudioClip.parts(pcm)
    assertEquals(3, parts.size)
    assertEquals(pcm.size, parts.sumOf { it.size })
    assertTrue(parts.all { it.size <= AudioClip.MAX_SECONDS * second })
    // The first cut falls inside the quiet stretch, not at exactly 30 s.
    assertTrue(parts[0].size in 28 * second..28 * second + second / 2)
    // A short clip stays whole.
    assertEquals(1, AudioClip.parts(ShortArray(10 * second)).size)
  }

  @Test
  fun readsBackItsOwnWavFile() {
    val pcm = ShortArray(1000) { (it * 7 - 3000).toShort() }
    assertArrayEquals(pcm, AudioClip.fromWav(AudioClip.wav(pcm)))
  }

  @Test
  fun showsMinutesAndSeconds() {
    assertEquals("0:07", AudioClip.clock(7))
    assertEquals("1:30", AudioClip.clock(90))
    assertEquals("5:00", AudioClip.clock(300))
  }

  @Test
  fun putsWhatWasSaidBeforeTheQuestion() {
    assertEquals("Hi", AudioPrompt.withTranscripts("Hi", emptyList()))
    val text = AudioPrompt.withTranscripts(
      "Sum it up",
      listOf("Meeting.m4a" to listOf(0 to " Hello all ", 30 to "")),
    )
    assertTrue(text.startsWith("The recording \"Meeting.m4a\""))
    assertTrue(text.contains("[0:00] Hello all\n"))
    assertTrue(text.contains("[0:30] (no speech)"))
    assertTrue(text.endsWith("Sum it up"))
  }

  @Test
  fun showsWhatWasSaidUnderTheAnswer() {
    val one = listOf("Meeting.m4a" to listOf(0 to "Hello all", 30 to "(no speech)", 58 to " Thanks "))
    assertEquals(
      "**What was said**\n\n**0:00** Hello all\n\n**0:58** Thanks",
      AudioPrompt.writtenOut("What was said", one),
    )
    val two = one + ("Note.opus" to listOf(0 to "Buy milk"))
    val text = AudioPrompt.writtenOut("What was said", two)
    assertTrue(text.contains("\n\nMeeting.m4a\n\n**0:00** Hello all"))
    assertTrue(text.endsWith("\n\nNote.opus\n\n**0:00** Buy milk"))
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
