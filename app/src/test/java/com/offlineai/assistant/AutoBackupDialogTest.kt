package com.offlineai.assistant

import android.app.Application
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.offlineai.assistant.chat.AutoBackupChoice
import com.offlineai.assistant.chat.BackupEvery
import com.offlineai.assistant.chat.BackupProblem
import com.offlineai.assistant.ui.AutoBackupDialog
import com.offlineai.assistant.ui.BACKUP_PASSWORD_AGAIN_TAG
import com.offlineai.assistant.ui.BACKUP_PASSWORD_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AutoBackupDialogTest {
  @get:Rule val compose = createComposeRule()

  private var picked: Pair<String?, BackupEvery>? = null
  private var every: BackupEvery? = null
  private val did = mutableListOf<String>()

  private fun show(choice: AutoBackupChoice?) =
    compose.setContent {
      AutoBackupDialog(
        choice,
        onPickFolder = { password, every -> picked = password?.concatToString() to every },
        onEvery = { every = it },
        onBackUpNow = { did += "now" },
        onTurnOff = { did += "off" },
        onClose = { did += "close" },
      )
    }

  @Test fun aFolderCanBeChosenWithoutAPassword() {
    show(null)
    compose.onNodeWithText("Every day").performClick()
    compose.onNodeWithText("Choose a folder").performClick()
    assertEquals(BackupEvery.DAY, picked!!.second)
    assertNull(picked!!.first)
  }

  @Test fun thePasswordHasToMatch() {
    show(null)
    compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performTextInput("falcon-26")
    compose.onNodeWithText("Choose a folder").assertIsNotEnabled()
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextInput("falcon-2")
    compose.onNodeWithText("Choose a folder").assertIsNotEnabled()
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextInput("6")
    compose.onNodeWithText("Choose a folder").assertIsEnabled().performClick()
    assertEquals("falcon-26" to BackupEvery.WEEK, picked)
  }

  @Test fun onceOnItCanBeChangedAndTurnedOff() {
    show(AutoBackupChoice(BackupEvery.WEEK, "Documents", locked = false, problem = BackupProblem.SAVING))
    compose.onNodeWithText("Folder: Documents").assertExists()
    compose.onNodeWithText("The last copy could not be saved. The phone or card may be full.").assertExists()
    compose.onNodeWithText("Every day").performScrollTo().performClick()
    assertEquals(BackupEvery.DAY, every)
    compose.onNodeWithText("Back up now").performScrollTo().performClick()
    compose.onNodeWithText("Turn off").performScrollTo().performClick()
    assertEquals(listOf("now", "off"), did)
    compose.onNodeWithText("Change folder or password").performScrollTo().performClick()
    compose.onNodeWithText("Choose a folder").performClick()
    assertTrue(picked != null)
  }
}
