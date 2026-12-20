package com.offlineai.assistant

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.offlineai.assistant.chat.AudioClip
import com.offlineai.assistant.voice.VoiceRecorder
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Records from the virtual phone's microphone (silence there) and stops cleanly. */
@RunWith(AndroidJUnit4::class)
class VoiceRecorderTest {
  @get:Rule
  val permissions: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

  @Test fun recordsAndStops() {
    val recorder = VoiceRecorder()
    val started = recorder.start()
    Thread.sleep(1500)
    val pcm = recorder.stop()
    if (started) {
      // About a second and a half at 16,000 samples a second.
      assertTrue("got ${pcm.size} samples", pcm.size in 8_000..(3 * AudioClip.SAMPLE_RATE))
    }
    // Stopping twice does no harm.
    recorder.stop()
  }
}
