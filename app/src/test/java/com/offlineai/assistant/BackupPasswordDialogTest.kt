package com.offlineai.assistant

import android.app.Application
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.offlineai.assistant.ui.BACKUP_PASSWORD_AGAIN_TAG
import com.offlineai.assistant.ui.BACKUP_PASSWORD_TAG
import com.offlineai.assistant.ui.BackupPasswordDialog
import com.offlineai.assistant.ui.RestorePasswordDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The keyboard's own key saves or opens, because the keyboard can cover the dialog's buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackupPasswordDialogTest {
  @get:Rule val compose = createComposeRule()

  @Test fun theKeyboardKeySavesAMatchingPassword() {
    var saved: String? = "not yet"
    compose.setContent { BackupPasswordDialog(onSave = { saved = it?.concatToString() }, onCancel = {}) }
    compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performTextInput("falcon-26")
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextInput("falcon-2")
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performImeAction()
    assertEquals("A mismatch isn't saved", "not yet", saved)
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextInput("6")
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performImeAction()
    assertEquals("falcon-26", saved)
  }

  @Test fun theKeyboardKeySavesWithoutAPasswordWhenNoneIsTyped() {
    var called = false
    var saved: CharArray? = CharArray(1)
    compose.setContent {
      BackupPasswordDialog(onSave = { called = true; saved = it }, onCancel = {})
    }
    compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performImeAction()
    assertTrue(called)
    assertNull(saved)
  }

  @Test fun theKeyboardKeyOpensARestore() {
    var opened: String? = null
    compose.setContent { RestorePasswordDialog(wrong = false, onOpen = { opened = it.concatToString() }, onCancel = {}) }
    compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performTextInput("falcon-26")
    compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performImeAction()
    assertEquals("falcon-26", opened)
  }
}
