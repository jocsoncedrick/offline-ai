package com.offlineai.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.R
import com.offlineai.assistant.chat.AutoBackupChoice
import com.offlineai.assistant.chat.BackupEvery
import com.offlineai.assistant.chat.BackupProblem

/**
 * Sets up automatic backups, or shows how they are set up when [choice] is there. [onPickFolder]
 * gets the password, or null for none, and opens Android's folder screen.
 */
@Composable
fun AutoBackupDialog(
  choice: AutoBackupChoice?,
  onPickFolder: (password: CharArray?, every: BackupEvery) -> Unit,
  onEvery: (BackupEvery) -> Unit,
  onBackUpNow: () -> Unit,
  onTurnOff: () -> Unit,
  onClose: () -> Unit,
) {
  // "Change" goes through the same steps as the first time, because a new folder and a new
  // password both need them.
  var changing by rememberSaveable { mutableStateOf(false) }
  if (choice == null || changing) {
    SetUp(choice?.every ?: BackupEvery.WEEK, onPickFolder, onCancel = onClose)
    return
  }
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.auto_backup)) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (choice.problem != null) {
          Text(backupProblem(choice.problem), color = MaterialTheme.colorScheme.error)
        }
        EveryChoice(choice.every, onEvery)
        Text(stringResource(R.string.auto_backup_folder, choice.folderName))
        SettingNote(
          stringResource(if (choice.locked) R.string.auto_backup_locked else R.string.auto_backup_unlocked)
        )
        Column {
          TextButton(onClick = onBackUpNow) { Text(stringResource(R.string.back_up_now)) }
          TextButton(onClick = { changing = true }) { Text(stringResource(R.string.auto_backup_change)) }
          TextButton(onClick = onTurnOff) { Text(stringResource(R.string.auto_backup_turn_off)) }
        }
      }
    },
    confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.done)) } },
  )
}

@Composable
private fun SetUp(
  first: BackupEvery,
  onPickFolder: (CharArray?, BackupEvery) -> Unit,
  onCancel: () -> Unit,
) {
  var every by rememberSaveable { mutableStateOf(first) }
  var password by remember { mutableStateOf("") }
  var again by remember { mutableStateOf("") }
  val problem = backupPasswordProblem(password, again)
  val ready = password.isEmpty() || (problem == null && again == password)
  val pick = { onPickFolder(password.takeIf { it.isNotEmpty() }?.toCharArray(), every) }
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.auto_backup)) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.auto_backup_detail))
        EveryChoice(every) { every = it }
        BackupPasswordFields(password, { password = it }, again, { again = it }, problem) { if (ready) pick() }
        SettingNote(stringResource(R.string.auto_backup_note))
      }
    },
    confirmButton = {
      TextButton(enabled = ready, onClick = pick) { Text(stringResource(R.string.auto_backup_choose_folder)) }
    },
    dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
  )
}

@Composable
private fun EveryChoice(every: BackupEvery, onEvery: (BackupEvery) -> Unit) {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    AppChip(every == BackupEvery.DAY, { onEvery(BackupEvery.DAY) }) { Text(stringResource(R.string.every_day)) }
    AppChip(every == BackupEvery.WEEK, { onEvery(BackupEvery.WEEK) }) { Text(stringResource(R.string.every_week)) }
  }
}

/** What went wrong with the last automatic backup, and what to do about it. */
@Composable
private fun backupProblem(problem: BackupProblem): String =
  stringResource(
    when (problem) {
      BackupProblem.FOLDER -> R.string.auto_backup_problem_folder
      BackupProblem.PASSWORD -> R.string.auto_backup_problem_password
      BackupProblem.SAVING -> R.string.auto_backup_problem_saving
    }
  )

/** One line for the side menu: how automatic backups are doing. */
@Composable
fun autoBackupLine(choice: AutoBackupChoice?): String =
  when {
    choice == null -> stringResource(R.string.auto_backup_off)
    choice.problem != null -> stringResource(R.string.auto_backup_stopped)
    choice.every == BackupEvery.DAY -> stringResource(R.string.auto_backup_daily, choice.folderName)
    else -> stringResource(R.string.auto_backup_weekly, choice.folderName)
  }
