package com.offlineai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSizeTest {
  @Test
  fun unknownOrMissingNamesFallBackToNormal() {
    assertEquals(TextSize.NORMAL, TextSize.fromName(null))
    assertEquals(TextSize.NORMAL, TextSize.fromName("HUGE"))
    assertEquals(TextSize.LARGE, TextSize.fromName("LARGE"))
  }

  @Test
  fun sizesGrowInOrder() {
    val scales = TextSize.entries.map { it.scale }
    assertEquals(scales.sorted(), scales)
    assertTrue(TextSize.NORMAL.scale == 1.0f)
  }
}
