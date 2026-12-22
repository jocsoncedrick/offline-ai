package com.offlineai.assistant.ui

import androidx.compose.ui.platform.LocalConfiguration
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import android.app.Activity
import com.offlineai.assistant.Languages
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
        title = { Text(stringResource(R.string.settings_and_profile)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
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
      AppLanguageSetting()
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Text(stringResource(R.string.your_profile), style = MaterialTheme.typography.titleSmall)
      Text(
        stringResource(R.string.profile_note),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(Profile.MAX_SHORT) },
        label = { Text(stringResource(R.string.your_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = job,
        onValueChange = { job = it.take(Profile.MAX_SHORT) },
        label = { Text(stringResource(R.string.your_job)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Text(stringResource(R.string.email_tone), style = MaterialTheme.typography.titleSmall)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
          selected = tone == QuickOptions.TONE_FORMAL,
          onClick = { tone = QuickOptions.TONE_FORMAL },
          label = { Text(stringResource(R.string.tone_formal)) },
        )
        FilterChip(
          selected = tone == QuickOptions.TONE_FRIENDLY,
          onClick = { tone = QuickOptions.TONE_FRIENDLY },
          label = { Text(stringResource(R.string.tone_friendly)) },
        )
      }
      OutlinedTextField(
        value = signature,
        onValueChange = { signature = it.take(Profile.MAX_SIGNATURE) },
        label = { Text(stringResource(R.string.email_signature)) },
        placeholder = { Text(stringResource(R.string.signature_hint)) },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it.take(Profile.MAX_NOTES) },
        label = { Text(stringResource(R.string.ai_should_know)) },
        placeholder = { Text(stringResource(R.string.ai_should_know_hint)) },
        supportingText = { Text(stringResource(R.string.count_of, notes.length.toString(), Profile.MAX_NOTES.toString())) },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )
      Text(stringResource(R.string.answer_language), style = MaterialTheme.typography.titleSmall)
      Box {
        OutlinedButton(onClick = { languageMenu = true }, modifier = Modifier.fillMaxWidth()) {
          Text(if (replyLanguage.isEmpty()) stringResource(R.string.same_as_i_write) else languageName(replyLanguage))
        }
        DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.same_as_i_write)) },
            onClick = {
              replyLanguage = ""
              languageMenu = false
            },
          )
          for (language in QuickOptions.LANGUAGES) {
            DropdownMenuItem(
              text = { Text(languageName(language)) },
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
      Text(stringResource(R.string.web_search), style = MaterialTheme.typography.titleSmall)
      val autoSearch by app.webSettings.auto.collectAsStateWithLifecycle()
      val mobileData by app.webSettings.mobileData.collectAsStateWithLifecycle()
      SettingSwitch(
        title = stringResource(R.string.search_auto),
        detail = stringResource(R.string.search_auto_detail),
        checked = autoSearch,
        onChange = { app.webSettings.setAuto(it) },
      )
      SettingSwitch(
        title = stringResource(R.string.search_mobile),
        detail = stringResource(R.string.search_mobile_detail),
        checked = mobileData,
        onChange = { app.webSettings.setMobileData(it) },
      )
      SearchKeySetting(app)
      Text(
        stringResource(R.string.search_privacy),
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
      var isAssistant by remember { mutableStateOf(PhoneAssistant.isHeld(context)) }
      androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        isAssistant = PhoneAssistant.isHeld(context)
      }
      AssistantSetting(isAssistant = isAssistant, onOpenSettings = { PhoneAssistant.openSettings(context) })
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
              context.getString(R.string.turn_on_lock),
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
      val counts by
        androidx.compose.runtime.produceState<Pair<Int, Long>?>(null, summaries) { value = app.chats.storageCounts() }
      val storage = counts?.let { (chats, bytes) -> storageText(chats, bytes) }.orEmpty()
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
        Text(stringResource(R.string.save))
      }
      OutlinedButton(
        onClick = {
          app.profileStore.clear()
          onBack()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(stringResource(R.string.clear_profile))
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
    Text(stringResource(R.string.how_ai_talks), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      for ((value, label) in
        listOf("" to R.string.style_everyday, Profile.TEACHER to R.string.style_teacher, Profile.COACH to R.string.style_coach, Profile.EXPERT to R.string.style_expert)) {
        FilterChip(selected = style == value, onClick = { onStyle(value) }, label = { Text(stringResource(label)) })
      }
    }
    Text(stringResource(R.string.answer_length), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      for ((value, label) in listOf(Profile.SHORT to R.string.length_short, "" to R.string.length_normal, Profile.DETAILED to R.string.length_detailed)) {
        FilterChip(selected = answerLength == value, onClick = { onAnswerLength(value) }, label = { Text(stringResource(label)) })
      }
    }
    Text(stringResource(R.string.text_size), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      for (size in com.offlineai.assistant.TextSize.entries) {
        FilterChip(selected = textSize == size, onClick = { onTextSize(size) }, label = { Text(stringResource(size.labelRes())) })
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
    Text(stringResource(R.string.voice), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.language_you_speak), style = MaterialTheme.typography.bodyMedium)
    Box {
      OutlinedButton(onClick = { listenMenu = true }, modifier = Modifier.fillMaxWidth()) {
        Text(listenLanguageName(com.offlineai.assistant.voice.ListenLanguages.clean(listenLanguage)))
      }
      DropdownMenu(expanded = listenMenu, onDismissRequest = { listenMenu = false }) {
        for ((tag, _) in com.offlineai.assistant.voice.ListenLanguages.ALL) {
          DropdownMenuItem(
            text = { Text(listenLanguageName(tag)) },
            onClick = {
              onListenLanguage(tag)
              listenMenu = false
            },
          )
        }
      }
    }
    SettingSwitch(
      title = stringResource(R.string.read_aloud),
      detail = stringResource(R.string.read_aloud_detail),
      checked = readAloud || handsFree,
      onChange = onReadAloud,
      enabled = !handsFree,
    )
    SettingSwitch(
      title = stringResource(R.string.hands_free),
      detail = stringResource(R.string.hands_free_detail),
      checked = handsFree,
      onChange = onHandsFree,
    )
    Text(stringResource(R.string.reading_speed), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      for (s in com.offlineai.assistant.voice.SpeechSpeed.entries) {
        FilterChip(selected = speed == s, onClick = { onSpeed(s) }, label = { Text(stringResource(s.labelRes())) })
      }
    }
  }
}

/** Picking Off-Grid AI as the phone's digital assistant, so holding the side button opens it. */
@Composable
fun AssistantSetting(isAssistant: Boolean, onOpenSettings: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.phone_assistant), style = MaterialTheme.typography.titleSmall)
    Text(
      stringResource(if (isAssistant) R.string.phone_assistant_on else R.string.phone_assistant_detail),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(if (isAssistant) R.string.phone_assistant_change else R.string.phone_assistant_set))
    }
  }
}

/** How long chats are kept before they delete themselves. Pinned chats always stay. */
@Composable
fun KeepChatsSetting(keep: com.offlineai.assistant.chat.KeepChats, onKeep: (com.offlineai.assistant.chat.KeepChats) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.keep_chats), style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      for (k in com.offlineai.assistant.chat.KeepChats.entries) {
        FilterChip(selected = keep == k, onClick = { onKeep(k) }, label = { Text(stringResource(k.labelRes())) })
      }
    }
    Text(
      stringResource(R.string.keep_chats_detail),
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
    Text(stringResource(R.string.privacy), style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
      Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(stringResource(R.string.lock_app), style = MaterialTheme.typography.bodyLarge)
        Text(
          stringResource(if (canLock) R.string.lock_detail else R.string.lock_unavailable),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(checked = lockOn, enabled = lockOn || canLock, onCheckedChange = onLockChange)
    }
    SettingSwitch(
      title = stringResource(R.string.hide_screens),
      detail = stringResource(if (lockOn) R.string.hide_screens_locked else R.string.hide_screens_detail),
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

/** "12 chats are saved on this phone, using 3.4 MB.", in the app's language. */
@Composable
fun storageText(chats: Int, bytes: Long): String =
  when (chats) {
    0 -> stringResource(R.string.storage_none)
    1 -> stringResource(R.string.storage_one, com.offlineai.assistant.chat.ChatStorage.size(bytes))
    else -> stringResource(R.string.storage_many, chats.toString(), com.offlineai.assistant.chat.ChatStorage.size(bytes))
  }

/** The label of a text size choice. */
fun com.offlineai.assistant.TextSize.labelRes(): Int =
  when (this) {
    com.offlineai.assistant.TextSize.SMALL -> R.string.size_small
    com.offlineai.assistant.TextSize.NORMAL -> R.string.size_normal
    com.offlineai.assistant.TextSize.LARGE -> R.string.size_large
    com.offlineai.assistant.TextSize.LARGEST -> R.string.size_largest
  }

/** The label of a reading speed choice. */
fun com.offlineai.assistant.voice.SpeechSpeed.labelRes(): Int =
  when (this) {
    com.offlineai.assistant.voice.SpeechSpeed.SLOWER -> R.string.speed_slower
    com.offlineai.assistant.voice.SpeechSpeed.NORMAL -> R.string.speed_normal
    com.offlineai.assistant.voice.SpeechSpeed.FASTER -> R.string.speed_faster
    com.offlineai.assistant.voice.SpeechSpeed.FASTEST -> R.string.speed_fastest
  }

/** The label of a "Keep chats" choice. */
fun com.offlineai.assistant.chat.KeepChats.labelRes(): Int =
  when (this) {
    com.offlineai.assistant.chat.KeepChats.FOREVER -> R.string.keep_forever
    com.offlineai.assistant.chat.KeepChats.DAYS_90 -> R.string.keep_90
    com.offlineai.assistant.chat.KeepChats.DAYS_30 -> R.string.keep_30
    com.offlineai.assistant.chat.KeepChats.DAYS_7 -> R.string.keep_7
  }

/**
 * A language the app stores by its English name ("Arabic"), shown in the app's language
 * ("العربية" when the app is in Arabic). Unknown names are shown as they are.
 */
@Composable
fun languageName(english: String): String {
  val shown = LocalConfiguration.current.locales[0]
  val locale = ENGLISH_NAMES[english] ?: return english
  return locale.getDisplayLanguage(shown).replaceFirstChar { it.titlecase(shown) }
}

/** A speech language tag ("ar-AE"), or "" for the phone's language, shown in the app's language. */
@Composable
fun listenLanguageName(tag: String): String {
  if (tag.isEmpty()) {
    val context = androidx.compose.ui.platform.LocalContext.current
    return when (com.offlineai.assistant.Languages.get(context)) {
      com.offlineai.assistant.AppLanguage.SYSTEM -> stringResource(R.string.phone_language)
      com.offlineai.assistant.AppLanguage.ARABIC -> stringResource(R.string.same_as_app_language, "العربية")
      com.offlineai.assistant.AppLanguage.ENGLISH -> stringResource(R.string.same_as_app_language, "English")
    }
  }
  val shown = LocalConfiguration.current.locales[0]
  return java.util.Locale.forLanguageTag(tag).getDisplayLanguage(shown).replaceFirstChar { it.titlecase(shown) }
}

private val ENGLISH_NAMES: Map<String, java.util.Locale> by lazy {
  java.util.Locale.getAvailableLocales()
    .map { java.util.Locale.forLanguageTag(it.language) }
    .distinct()
    .associateBy { it.getDisplayLanguage(java.util.Locale.ENGLISH) }
}
