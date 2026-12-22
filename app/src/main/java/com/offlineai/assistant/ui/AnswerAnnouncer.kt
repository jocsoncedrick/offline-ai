package com.offlineai.assistant.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.R

/** Test tag of the hidden line that screen readers announce. */
const val ANSWER_ANNOUNCER_TAG = "answer_announcer"

/**
 * Lets a screen reader (TalkBack) say "Writing your answer" when an answer starts and "Your answer
 * is ready" when it ends, so someone who can't see the screen knows when to read it. The words of
 * the answer are not read out piece by piece while they are being written.
 */
@Composable
fun AnswerAnnouncer(answering: Boolean) {
  val context = LocalContext.current
  var said by remember { mutableStateOf("") }
  var wasAnswering by remember { mutableStateOf(false) }
  LaunchedEffect(answering) {
    if (answering) said = context.getString(R.string.n_writing)
    else if (wasAnswering) said = context.getString(R.string.n_ready)
    wasAnswering = answering
  }
  if (said.isEmpty()) return
  Box(
    Modifier.size(1.dp).semantics {
      liveRegion = LiveRegionMode.Polite
      contentDescription = said
    }.testTag(ANSWER_ANNOUNCER_TAG)
  )
}
