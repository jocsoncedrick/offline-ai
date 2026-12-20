package com.offlineai.assistant

import com.offlineai.assistant.update.UpdateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateResultTest {
  @Test fun readsSavedCounts() {
    assertEquals(2 to 1, UpdateStore.counts("found:2:1"))
    assertNull(UpdateStore.counts(UpdateStore.FAILED))
    assertNull(UpdateStore.counts("Up to date. Nothing new."))
    assertNull(UpdateStore.counts("found:x:1"))
  }
}
