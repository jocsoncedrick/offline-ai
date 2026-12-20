package com.offlineai.assistant.ui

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
  var status by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  fun check() {
    status = "Checking the key with Brave…"
    scope.launch {
      val provider = withContext(Dispatchers.IO) { app.webSettings.searchProvider() }
      val result = provider?.let { app.web.checkKey(it) }
      status = describe(result)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Brave Search (optional)", style = MaterialTheme.typography.bodyLarge)
    Text(
      if (keySet) {
        "Your Brave Search key is saved, encrypted, on this phone. Web search also reads " +
          "ordinary web pages through Brave."
      } else {
        "Add your own Brave Search API key and web search also reads ordinary web pages, not " +
          "only encyclopedia and news sources. Brave gives free credit each month; you get a " +
          "key at brave.com/search/api."
      },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (keySet) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { check() }) { Text("Check key") }
        OutlinedButton(
          onClick = {
            app.webSettings.setBraveKey(null)
            status = "Key removed. Web search uses the free sources only."
          }
        ) {
          Text("Remove key")
        }
      }
    } else {
      OutlinedTextField(
        value = typed,
        onValueChange = { typed = it.trim() },
        label = { Text("Brave Search API key") },
        singleLine = true,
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
        Text("Save key")
      }
    }
    status?.let {
      Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

private fun describe(result: KeyCheck?): String =
  when (result) {
    KeyCheck.WORKS -> "Brave accepted the key. Web search now reads web pages too."
    KeyCheck.REFUSED ->
      "Brave refused this key. Check that it was copied in full and that your Brave plan has credit."
    KeyCheck.BUSY -> "Brave says there have been too many searches for now. The key may still be fine; try again later."
    KeyCheck.UNREACHABLE -> "Couldn't reach Brave. Check the internet connection and try again."
    null -> "No key is saved."
  }
