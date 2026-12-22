package com.offlineai.assistant

import com.offlineai.assistant.chat.SubtitleText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTextTest {
  private val srt =
    """
    1
    00:00:01,000 --> 00:00:03,500
    Welcome to the course.

    2
    00:00:03,600 --> 00:00:06,000
    <i>Today we cover</i>
    budgets and savings.

    3
    00:00:06,100 --> 00:00:08,000
    budgets and savings.

    4
    00:05:02,000 --> 00:05:04,000
    Now, the second part.

    5
    01:02:03,000 --> 01:02:05,000
    Thanks for watching.
    """.trimIndent()

  @Test
  fun srtIsRecognisedAndCompacted() {
    assertTrue(SubtitleText.isSubtitles(srt))
    assertEquals(
      "Welcome to the course. Today we cover budgets and savings.\n\n" +
        "[05:00] Now, the second part.\n\n[1:00:00] Thanks for watching.",
      SubtitleText.compact(srt)
    )
  }

  @Test
  fun webVttHeaderNotesAndCueSettingsAreLeftOut() {
    val vtt =
      """
      WEBVTT
      Kind: captions

      NOTE made by hand
      across two lines

      intro
      00:01.000 --> 00:02.000 align:start position:10%
      Hello there.

      second-cue
      00:02.500 --> 00:04.000
      <v Mark>How are you?</v>
      """.trimIndent()
    assertTrue(SubtitleText.isSubtitles(vtt))
    assertEquals("Hello there. How are you?", SubtitleText.compact(vtt))
  }

  @Test
  fun ordinaryTextIsNotSubtitles() {
    assertFalse(SubtitleText.isSubtitles("Meeting at 10:00 --> room 4\nBring the notes.\n1\n2"))
    assertFalse(SubtitleText.isSubtitles("20/12/2026, 21:41 - Mark: Hi"))
  }
}
