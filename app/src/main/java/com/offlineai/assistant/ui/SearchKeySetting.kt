package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.web.KeyCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where the person pastes their own Brave Search key, so web search can read ordinary web
 * pages too. Without a key the app keeps using its free sources only.
 */
@Composable
fun SearchKeySetting(app: OfflineAiApp) {
  val keySet by app.webSettings.braveKeySet.collectAsStateWithLifecycle()
  var typed by remember { mutableStateOf("") }
  var status by remember { mutableStateOf<Int?>(null) }
  val scope = rememberCoroutineScope()

  fun check() {
    status = R.string.brave_checking
    scope.launch {
      val provider = withContext(Dispatchers.IO) { app.webSettings.searchProvider() }
      val result = provider?.let { app.web.checkKey(it) }
      status = describe(result)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.brave_title), style = MaterialTheme.typography.bodyLarge)
    Text(
      stringResource(if (keySet) R.string.brave_saved else R.string.brave_add),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (keySet) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { check() }) { Text(stringResource(R.string.check_key)) }
        OutlinedButton(
          onClick = {
            app.webSettings.setBraveKey(null)
            status = R.string.key_removed
          }
        ) {
          Text(stringResource(R.string.remove_key))
        }
      }
    } else {
      OutlinedTextField(
        value = typed,
        onValueChange = { typed = it.trim() },
        label = { Text(stringResource(R.string.brave_key_label)) },
        singleLine = true,
        shape = FieldShape,
        colors = fieldColors(),
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
      )
      Button(
        enabled = typed.isNotBlank(),
        onClick = {
          app.webSettings.setBraveKey(typed)
          typed = ""
          check()
        },
      ) {
        Text(stringResource(R.string.save_key))
      }
    }
    status?.let {
      Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

private fun describe(result: KeyCheck?): Int =
  when (result) {
    KeyCheck.WORKS -> R.string.key_works
    KeyCheck.REFUSED -> R.string.key_refused
    KeyCheck.BUSY -> R.string.key_busy
    KeyCheck.UNREACHABLE -> R.string.key_unreachable
    null -> R.string.key_none
  }
