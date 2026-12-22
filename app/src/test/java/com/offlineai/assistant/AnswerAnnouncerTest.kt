package com.offlineai.assistant

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.offlineai.assistant.ui.ANSWER_ANNOUNCER_TAG
import com.offlineai.assistant.ui.AnswerAnnouncer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AnswerAnnouncerTest {
  @get:Rule val compose = createComposeRule()

  @Test fun screenReadersHearWhenAnAnswerStartsAndIsReady() {
    var answering by mutableStateOf(false)
    compose.setContent { AnswerAnnouncer(answering) }
    // Nothing is said when the chat opens.
    assertTrue(compose.onAllNodesWithTagCount() == 0)

    answering = true
    compose.waitForIdle()
    val node = compose.onNodeWithTag(ANSWER_ANNOUNCER_TAG)
    node.assertContentDescriptionEquals("Writing your answer")
    assertEquals(
      LiveRegionMode.Polite,
      node.fetchSemanticsNode().config[SemanticsProperties.LiveRegion],
    )

    answering = false
    compose.waitForIdle()
    compose.onNodeWithTag(ANSWER_ANNOUNCER_TAG).assertContentDescriptionEquals("Your answer is ready")
  }

  private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(): Int =
    onAllNodes(androidx.compose.ui.test.hasTestTag(ANSWER_ANNOUNCER_TAG)).fetchSemanticsNodes().size
}
