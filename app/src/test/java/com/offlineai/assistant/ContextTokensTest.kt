package com.offlineai.assistant

import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.Models
import org.junit.Assert.assertEquals
import org.junit.Test

class ContextTokensTest {
  // What phones sold as 8, 12 and 16 GB report; the middle one is a Galaxy S24 Ultra.
  private val gb8 = 7_700_000_000L
  private val gb12 = 11_622_989_824L
  private val gb16 = 15_800_000_000L

  private fun tokens(ram: Long, e4b: Boolean, saves: Boolean = false) =
    Device.contextTokens(ram, if (e4b) Models.E4B else Models.E2B, saves)

  @Test fun theBiggerModelGetsTheLargeRoomOnlyOnA16GbPhone() {
    assertEquals(AppConfig.CONTEXT_TOKENS_STANDARD, tokens(gb12, e4b = true))
    assertEquals(AppConfig.CONTEXT_TOKENS_LARGE, tokens(gb16, e4b = true))
  }

  @Test fun theSmallerModelKeepsTheLargeRoomOnA12GbPhone() {
    assertEquals(AppConfig.CONTEXT_TOKENS_STANDARD, tokens(gb8, e4b = false))
    assertEquals(AppConfig.CONTEXT_TOKENS_LARGE, tokens(gb12, e4b = false))
  }

  @Test fun aPhoneThatRanOutOfMemoryGetsTheStandardRoom() {
    assertEquals(AppConfig.CONTEXT_TOKENS_STANDARD, tokens(gb12, e4b = false, saves = true))
    assertEquals(AppConfig.CONTEXT_TOKENS_STANDARD, tokens(gb16, e4b = true, saves = true))
  }
}
