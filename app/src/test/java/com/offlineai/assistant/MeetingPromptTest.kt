package com.offlineai.assistant

import com.offlineai.assistant.chat.LongText
import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingPromptTest {
  @Test fun meetingNotesAskForDecisionsAndActionsAndKeepTheNotesLast() {
    val prompt = Prompts.build(QuickAction.MEETING, "  Sara to send budget by Thu  ")
    assertTrue(prompt.contains("Decisions"))
    assertTrue(prompt.contains("Action items"))
    assertTrue(prompt.contains("do not invent"))
    assertTrue(prompt.endsWith("Notes:\nSara to send budget by Thu"))
    assertEquals(QuickAction.MEETING, QuickAction.byId("meeting"))
    assertEquals("Meeting notes", Prompts.describe(QuickAction.MEETING, emptyMap()))
    assertTrue(LongText.canReadInParts(QuickAction.MEETING))
  }
}
