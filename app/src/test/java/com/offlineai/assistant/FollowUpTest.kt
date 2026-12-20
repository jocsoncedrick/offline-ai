package com.offlineai.assistant

import com.offlineai.assistant.chat.FollowUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowUpTest {
  @Test fun everyFollowUpHasItsOwnLabelAndAPoliteRequest() {
    assertEquals(FollowUp.entries.size, FollowUp.entries.map { it.label }.toSet().size)
    for (f in FollowUp.entries) {
      assertTrue(f.prompt.startsWith("Please "))
      assertTrue(f.prompt.endsWith("."))
    }
  }
}
