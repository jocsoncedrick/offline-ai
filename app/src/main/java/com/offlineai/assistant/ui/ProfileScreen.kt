package com.offlineai.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.chat.Profile
import com.offlineai.assistant.chat.QuickOptions

/** Lets the person describe themselves so emails and replies sound like them. */
@Composable
fun ProfileScreen(app: OfflineAiApp, onBack: () -> Unit) {
  BackHandler(onBack = onBack)
  val saved = app.profileStore.profile.value
  var name by remember { mutableStateOf(saved.name) }
  var job by remember { mutableStateOf(saved.job) }
  var tone by remember { mutableStateOf(saved.tone) }
  var signature by remember { mutableStateOf(saved.signature) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("My profile") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { inner ->
    Column(
      modifier =
        Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        "Everything here is optional and stays on this phone. It helps emails and replies sound like you.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(Profile.MAX_SHORT) },
        label = { Text("Your name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = job,
        onValueChange = { job = it.take(Profile.MAX_SHORT) },
        label = { Text("Your job or role") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Text("Usual email tone", style = MaterialTheme.typography.titleSmall)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = tone == QuickOptions.TONE_FORMAL,
          onClick = { tone = QuickOptions.TONE_FORMAL },
          label = { Text("Formal") },
        )
        FilterChip(
          selected = tone == QuickOptions.TONE_FRIENDLY,
          onClick = { tone = QuickOptions.TONE_FRIENDLY },
          label = { Text("Friendly") },
        )
      }
      OutlinedTextField(
        value = signature,
        onValueChange = { signature = it.take(Profile.MAX_SIGNATURE) },
        label = { Text("Email signature") },
        placeholder = { Text("Best regards,\nSam") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )
      Button(
        onClick = {
          app.profileStore.save(Profile(name, job, tone, signature))
          onBack()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Save")
      }
      OutlinedButton(
        onClick = {
          app.profileStore.clear()
          onBack()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Clear my profile")
      }
    }
  }
}
