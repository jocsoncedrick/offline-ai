package com.offlineai.assistant

import com.offlineai.assistant.ui.BackupReminder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupReminderTest {
  private val day = 24L * 60 * 60 * 1000
  private val now = 1_800_000_000_000L

  @Test fun aBackupIsOldAfterThirtyDays() {
    assertFalse(BackupReminder.isOld(now, now))
    assertFalse(BackupReminder.isOld(now - 30 * day, now))
    assertTrue(BackupReminder.isOld(now - 31 * day, now))
  }
}
