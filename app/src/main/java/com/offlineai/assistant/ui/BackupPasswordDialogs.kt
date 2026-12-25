package com.offlineai.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.R

const val BACKUP_PASSWORD_TAG = "backup_password"
const val BACKUP_PASSWORD_AGAIN_TAG = "backup_password_again"

/** Shortest password the backup lock takes. */
const val MIN_BACKUP_PASSWORD = 6

/**
 * Asks, before a backup is saved, whether to lock it with a password. [onSave] gets the password,
 * or null to save without one.
 */
@Composable
fun BackupPasswordDialog(onSave: (CharArray?) -> Unit, onCancel: () -> Unit) {
  var password by remember { mutableStateOf("") }
  var again by remember { mutableStateOf("") }
  val problem = backupPasswordProblem(password, again)
  val ready = password.isNotEmpty() && problem == null && again == password
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.backup_password_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.backup_password_detail))
        BackupPasswordFields(password, { password = it }, again, { again = it }, problem) {
          if (password.isEmpty()) onSave(null) else if (ready) onSave(password.toCharArray())
        }
      }
    },
    confirmButton = {
      if (password.isEmpty()) {
        TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.save_without_password)) }
      } else {
        TextButton(enabled = ready, onClick = { onSave(password.toCharArray()) }) {
          Text(stringResource(R.string.save_with_password))
        }
      }
    },
    dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
  )
}

/** What is wrong with a new backup password so far, or null. An empty one means no password. */
@Composable
fun backupPasswordProblem(password: String, again: String): String? =
  when {
    password.isEmpty() -> null
    password.isBlank() || password.length < MIN_BACKUP_PASSWORD ->
      stringResource(R.string.backup_password_short, MIN_BACKUP_PASSWORD.toString())
    again.isNotEmpty() && again != password -> stringResource(R.string.backup_password_mismatch)
    else -> null
  }

/** The boxes for a new backup password: typed twice, or left empty for none. */
@Composable
fun BackupPasswordFields(
  password: String,
  onPassword: (String) -> Unit,
  again: String,
  onAgain: (String) -> Unit,
  problem: String?,
  onDone: () -> Unit,
) {
  PasswordField(
    password,
    onPassword,
    stringResource(R.string.backup_password_hint),
    BACKUP_PASSWORD_TAG,
    last = password.isEmpty(),
    onDone = onDone,
  )
  if (password.isNotEmpty()) {
    PasswordField(
      again,
      onAgain,
      stringResource(R.string.backup_password_again),
      BACKUP_PASSWORD_AGAIN_TAG,
      onDone = onDone,
    )
  }
  if (problem != null) {
    Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
  }
}

/** Asks for the password of a locked backup. [wrong] says the last try didn't open it. */
@Composable
fun RestorePasswordDialog(wrong: Boolean, onOpen: (CharArray) -> Unit, onCancel: () -> Unit) {
  var password by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.restore_password_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.restore_password_detail))
        PasswordField(
          password,
          { password = it },
          stringResource(R.string.backup_password_hint_plain),
          BACKUP_PASSWORD_TAG,
          onDone = { if (password.isNotEmpty()) onOpen(password.toCharArray()) },
        )
        if (wrong) {
          Text(
            stringResource(R.string.backup_wrong_password),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    },
    confirmButton = {
      TextButton(enabled = password.isNotEmpty(), onClick = { onOpen(password.toCharArray()) }) {
        Text(stringResource(R.string.open_backup))
      }
    },
    dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
  )
}

@Composable
private fun PasswordField(
  value: String,
  onChange: (String) -> Unit,
  label: String,
  tag: String,
  last: Boolean = true,
  onDone: () -> Unit = {},
) {
  OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    singleLine = true,
    visualTransformation = PasswordVisualTransformation(),
    // The keyboard can cover the dialog's buttons, so its own key moves on or saves.
    keyboardOptions =
      KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (last) ImeAction.Done else ImeAction.Next),
    keyboardActions = KeyboardActions(onDone = { onDone() }),
    modifier = Modifier.fillMaxWidth().testTag(tag),
  )
}
