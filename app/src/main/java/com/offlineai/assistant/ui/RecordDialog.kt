package com.offlineai.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.offlineai.assistant.R
import com.offlineai.assistant.chat.AudioClip
import com.offlineai.assistant.voice.VoiceRecorder

/**
 * Records a voice note for the AI to listen to. It starts at once; Done attaches it to the
 * message, Cancel throws it away. Stops by itself at the longest length the AI can hear.
 */
@Composable
fun RecordDialog(onDone: (ShortArray) -> Unit, onCancel: () -> Unit, onMicProblem: () -> Unit) {
  val recorder = remember { VoiceRecorder() }
  val finished = remember { booleanArrayOf(false) }
  DisposableEffect(Unit) {
    if (!recorder.start()) onMicProblem()
    onDispose { if (!finished[0]) recorder.stop() }
  }
  val seconds by recorder.seconds.collectAsState()
  val level by recorder.level.collectAsState()
  val full by recorder.full.collectAsState()
  val context = LocalContext.current
  val done = {
    if (!finished[0]) {
      finished[0] = true
      onDone(recorder.stop())
    }
  }
  val cancel = {
    if (!finished[0]) {
      finished[0] = true
      recorder.stop()
    }
    onCancel()
  }
  LaunchedEffect(full) {
    if (full) {
      // Say why the recording stopped by itself.
      android.widget.Toast.makeText(context, R.string.recording_full, android.widget.Toast.LENGTH_LONG).show()
      done()
    }
  }
  Dialog(onDismissRequest = cancel) {
    RecordingPanel(seconds = seconds, level = level, onDone = done, onCancel = cancel)
  }
}

/** What the record window shows, kept apart from the microphone so it can be pictured in tests. */
@Composable
fun RecordingPanel(seconds: Float, level: Float, onDone: () -> Unit, onCancel: () -> Unit) {
  val max = AudioClip.MAX_TOTAL_SECONDS
  val whole = seconds.toInt().coerceAtMost(max)
  // Western digits, the same as on the phone's own clock in the UAE.
  val clock = AudioClip.clock(whole) + " / " + AudioClip.clock(max)
  Surface(
    shape = RoundedCornerShape(28.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(
      Modifier.padding(24.dp).fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.size((56 + 16 * level).dp),
      ) {
        Icon(
          Icons.Filled.Mic,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.padding(14.dp),
        )
      }
      Spacer(Modifier.height(12.dp))
      Text(
        stringResource(R.string.recording_now),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium,
      )
      Text(
        clock,
        style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Ltr),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      )
      Spacer(Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { (seconds / max).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(12.dp))
      Text(
        stringResource(R.string.recording_hint, (max / 60).toString()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(16.dp))
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        Spacer(Modifier.size(8.dp))
        Button(onClick = onDone) { Text(stringResource(R.string.recording_done)) }
      }
    }
  }
}
