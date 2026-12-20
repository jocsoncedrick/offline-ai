package com.offlineai.assistant.ui

import android.app.Activity
import com.offlineai.assistant.Languages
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
  val context = LocalContext.current
  val lockOn by app.lock.enabled.collectAsStateWithLifecycle()
  val hideScreens by app.lock.hideScreens.collectAsStateWithLifecycle()
  val saved = app.profileStore.profile.value
  var name by remember { mutableStateOf(saved.name) }
  var job by remember { mutableStateOf(saved.job) }
  var tone by remember { mutableStateOf(saved.tone) }
  var signature by remember { mutableStateOf(saved.signature) }
  var replyLanguage by remember { mutableStateOf(saved.replyLanguage) }
  var answerLength by remember { mutableStateOf(saved.answerLength) }
  var notes by remember { mutableStateOf(saved.notes) }
  var style by remember { mutableStateOf(saved.style) }
  var languageMenu by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Settings and profile") },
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
      val themeMode by app.theme.mode.collectAsStateWithLifecycle()
      ThemePicker(mode = themeMode, onMode = { app.theme.set(it) })
      LanguagePicker(
        language = remember { Languages.get(context) },
        onLanguage = { choice ->
          if (choice != Languages.get(context)) {
            Languages.set(context, choice)
            // Redraw every screen with the new labels and reading direction.
            (context as? Activity)?.recreate()
          }
        },
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Text("Your profile", style = MaterialTheme.typography.titleSmall)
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
      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it.take(Profile.MAX_NOTES) },
        label = { Text("Anything else the AI should know") },
        placeholder = { Text("I live in Dubai. Use metric units and dirhams.") },
        supportingText = { Text("${notes.length} / ${Profile.MAX_NOTES}") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )
      Text("Language of answers", style = MaterialTheme.typography.titleSmall)
      Box {
        OutlinedButton(onClick = { languageMenu = true }, modifier = Modifier.fillMaxWidth()) {
          Text(if (replyLanguage.isEmpty()) "Same as I write in" else replyLanguage)
        }
        DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
          DropdownMenuItem(
            text = { Text("Same as I write in") },
            onClick = {
              replyLanguage = ""
              languageMenu = false
            },
          )
          for (language in QuickOptions.LANGUAGES) {
            DropdownMenuItem(
              text = { Text(language) },
              onClick = {
                replyLanguage = language
                languageMenu = false
              },
            )
          }
        }
      }
      val textSize by app.theme.textSize.collectAsStateWithLifecycle()
      AnswerAndLookSettings(
        answerLength = answerLength,
        style = style,
        onStyle = { style = it },
        textSize = textSize,
        onAnswerLength = { answerLength = it },
        onTextSize = { app.theme.setTextSize(it) },
      )
      Text("Web search", style = MaterialTheme.typography.titleSmall)
      val autoSearch by app.webSettings.auto.collectAsStateWithLifecycle()
      val mobileData by app.webSettings.mobileData.collectAsStateWithLifecycle()
      SettingSwitch(
        title = "Search automatically",
        detail =
          "When you're online, look up news, weather, prices and other things that change. " +
            "The globe in the message box looks up every message.",
        checked = autoSearch,
        onChange = { app.webSettings.setAuto(it) },
      )
      SettingSwitch(
        title = "Search on mobile data",
        detail = "Wi-Fi is used first. Without Wi-Fi, mobile data is used if it has internet; turn this off to be asked first.",
        checked = mobileData,
        onChange = { app.webSettings.setMobileData(it) },
      )
      SearchKeySetting(app)
      Text(
        "A search sends only a few search words to Wikipedia and DuckDuckGo, or to Open-Meteo " +
          "for weather, ExchangeRate-API for currencies and ESPN for sports schedules, and to " +
          "Brave Search if you added a key. Your chats stay on this phone. " +
          "Offline, the AI answers from what it already knows.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      val readAloud by app.voiceSettings.readAloud.collectAsStateWithLifecycle()
      val handsFree by app.voiceSettings.handsFree.collectAsStateWithLifecycle()
      val speed by app.voiceSettings.speed.collectAsStateWithLifecycle()
      val listenLanguage by app.voiceSettings.listenLanguage.collectAsStateWithLifecycle()
      VoiceSettingsSection(
        readAloud = readAloud,
        handsFree = handsFree,
        speed = speed,
        onReadAloud = { app.voiceSettings.setReadAloud(it) },
        onHandsFree = { app.voiceSettings.setHandsFree(it) },
        onSpeed = { app.voiceSettings.setSpeed(it) },
        listenLanguage = listenLanguage,
        onListenLanguage = { app.voiceSettings.setListenLanguage(it) },
      )
      PrivacySettings(
        lockOn = lockOn,
        canLock = canUseLock(context),
        hideScreens = hideScreens,
        onLockChange = { wantOn ->
          val activity = context as? FragmentActivity
          if (wantOn && activity != null) {
            // Prove it is really the owner before turning the lock on.
            authenticate(
              activity,
              "Turn on app lock",
              onSuccess = { app.lock.setEnabled(true) },
              onFailure = {},
            )
          } else {
            app.lock.setEnabled(false)
          }
        },
        onHideScreensChange = { app.lock.setHideScreens(it) },
      )
      val keepChats by app.chats.keepChats.collectAsStateWithLifecycle()
      KeepChatsSetting(keep = keepChats, onKeep = { app.chats.setKeepChats(it) })
      val summaries by app.chats.summaries.collectAsStateWithLifecycle()
      val storage by
        androidx.compose.runtime.produceState("", summaries) { value = app.chats.storageUsed() }
      if (storage.isNotEmpty()) {
        Text(
          storage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Button(
        onClick = {
          app.profileStore.save(Profile(name, job, tone, signature, replyLanguage, answerLength, notes, style))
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

/** How the AI talks, how long answers are, and the text size in chats. */
@Composable
fun AnswerAndLookSettings(
  answerLength: String,
  textSize: com.offlineai.assistant.TextSize,
  onAnswerLength: (String) -> Unit,
  onTextSize: (com.offlineai.assistant.TextSize) -> Unit,
  style: String = "",
  onStyle: (String) -> Unit = {},
) {
  Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Text("How the AI talks", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for ((value, label) in
        listOf("" to "Everyday", Profile.TEACHER to "Teacher", Profile.COACH to "Coach", Profile.EXPERT to "Expert")) {
        FilterChip(selected = style == value, onClick = { onStyle(value) }, label = { Text(label) })
      }
    }
    Text("Length of answers", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for ((value, label) in listOf(Profile.SHORT to "Short", "" to "Normal", Profile.DETAILED to "Detailed")) {
        FilterChip(selected = answerLength == value, onClick = { onAnswerLength(value) }, label = { Text(label) })
      }
    }
    Text("Text size in chats", style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for (size in com.offlineai.assistant.TextSize.entries) {
        FilterChip(selected = textSize == size, onClick = { onTextSize(size) }, label = { Text(size.label) })
      }
    }
  }
}

/** The "Read answers to spoken questions" and "Hands-free conversation" switches. */
@Composable
fun VoiceSettingsSection(
  readAloud: Boolean,
  handsFree: Boolean,
  speed: com.offlineai.assistant.voice.SpeechSpeed,
  onReadAloud: (Boolean) -> Unit,
  onHandsFree: (Boolean) -> Unit,
  onSpeed: (com.offlineai.assistant.voice.SpeechSpeed) -> Unit,
  listenLanguage: String = "",
  onListenLanguage: (String) -> Unit = {},
) {
  var listenMenu by remember { mutableStateOf(false) }
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Voice", style = MaterialTheme.typography.titleSmall)
    Text("Language you speak", style = MaterialTheme.typography.bodyMedium)
    Box {
      OutlinedButton(onClick = { listenMenu = true }, modifier = Modifier.fillMaxWidth()) {
        Text(com.offlineai.assistant.voice.ListenLanguages.label(listenLanguage))
      }
      DropdownMenu(expanded = listenMenu, onDismissRequest = { listenMenu = false }) {
        for ((tag, name) in com.offlineai.assistant.voice.ListenLanguages.ALL) {
          DropdownMenuItem(
            text = { Text(name) },
            onClick = {
              onListenLanguage(tag)
              listenMenu = false
            },
          )
        }
      }
    }
    SettingSwitch(
      title = "Read answers to spoken questions",
      detail =
        "When you ask with the microphone, the answer is read aloud with the phone's voice. " +
          "Tap the stop button under the answer to stop it.",
      checked = readAloud || handsFree,
      onChange = onReadAloud,
      enabled = !handsFree,
    )
    SettingSwitch(
      title = "Hands-free conversation",
      detail =
        "After you speak, your question is sent by itself, the answer is read aloud, and the " +
          "microphone opens again for your next question. Tap stop, or say nothing, to end it.",
      checked = handsFree,
      onChange = onHandsFree,
    )
    Text("Reading speed", style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for (s in com.offlineai.assistant.voice.SpeechSpeed.entries) {
        FilterChip(selected = speed == s, onClick = { onSpeed(s) }, label = { Text(s.label) })
      }
    }
  }
}

/** How long chats are kept before they delete themselves. Pinned chats always stay. */
@Composable
fun KeepChatsSetting(keep: com.offlineai.assistant.chat.KeepChats, onKeep: (com.offlineai.assistant.chat.KeepChats) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Keep chats", style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for (k in com.offlineai.assistant.chat.KeepChats.entries) {
        FilterChip(selected = keep == k, onClick = { onKeep(k) }, label = { Text(k.label) })
      }
    }
    Text(
      "Chats you have not used for this long are deleted from the phone, with their photos and " +
        "files. Pinned chats are always kept.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** The app lock and "Hide from screenshots" switches. */
@Composable
fun PrivacySettings(
  lockOn: Boolean,
  canLock: Boolean,
  hideScreens: Boolean,
  onLockChange: (Boolean) -> Unit,
  onHideScreensChange: (Boolean) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Privacy", style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
      Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text("Lock the app", style = MaterialTheme.typography.bodyLarge)
        Text(
          if (canLock)
            "Ask for your fingerprint, face or screen lock each time the app is opened. " +
              "Screenshots are blocked while this is on."
          else "Set up a screen lock or fingerprint in your phone's settings to use this.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(checked = lockOn, enabled = lockOn || canLock, onCheckedChange = onLockChange)
    }
    SettingSwitch(
      title = "Hide from screenshots",
      detail =
        if (lockOn) "On while the app lock is on."
        else "Block screenshots and screen recording, and blank the app in the recent-apps list.",
      checked = hideScreens || lockOn,
      enabled = !lockOn,
      onChange = onHideScreensChange,
    )
  }
}

/** A setting with a title, a line of explanation and a switch. */
@Composable
private fun SettingSwitch(
  title: String,
  detail: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  enabled: Boolean = true,
) {
  Row(
    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    modifier =
      Modifier.fillMaxWidth()
        .toggleable(
          value = checked,
          enabled = enabled,
          role = androidx.compose.ui.semantics.Role.Switch,
          onValueChange = onChange,
        ),
  ) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(
        detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = null, enabled = enabled)
  }
}
