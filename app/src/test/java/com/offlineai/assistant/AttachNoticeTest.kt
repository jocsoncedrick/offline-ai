package com.offlineai.assistant

import com.offlineai.assistant.chat.AttachNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttachNoticeTest {
  @Test
  fun everythingAttachedSaysNothing() {
    assertNull(AttachNotice.forBatch(emptyList(), 0, 3))
  }

  @Test
  fun problemsAndLeftOutFilesAreBothTold() {
    assertEquals("a.zip can't be read yet.", AttachNotice.forBatch(listOf("a.zip can't be read yet."), 0, 3))
    assertEquals(
      "2 of the files could not be read. a.zip can't be read yet. " +
        "One file was left out: you can attach up to 3 files at a time.",
      AttachNotice.forBatch(listOf("a.zip can't be read yet.", "b.rar can't be read yet."), 1, 3),
    )
    assertEquals(
      "4 files were left out: you can attach up to 3 files at a time.",
      AttachNotice.forBatch(emptyList(), 4, 3),
    )
  }
}
