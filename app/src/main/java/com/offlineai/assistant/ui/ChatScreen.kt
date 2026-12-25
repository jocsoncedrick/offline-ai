package com.offlineai.assistant.ui

import androidx.compose.runtime.mutableIntStateOf
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Search
import com.offlineai.assistant.chat.BackupEvery
import com.offlineai.assistant.chat.ChatFind
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.chat.Emergency
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatSummary
import com.offlineai.assistant.chat.ChatTitles
import com.offlineai.assistant.chat.ChatDays
import com.offlineai.assistant.chat.ChatViewModel
import com.offlineai.assistant.chat.FollowUp
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.chat.Templates
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.voice.SpeechText
import com.offlineai.assistant.voice.VoiceInput
import java.io.File
import kotlinx.coroutines.launch

/** The main screen: the conversation, the message box and the history drawer. */
@Composable
fun ChatScreen(app: OfflineAiApp, onOpenModel: () -> Unit, onOpenProfile: () -> Unit) {
  val vm: ChatViewModel = viewModel()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val messages by vm.messages.collectAsStateWithLifecycle()
  val streaming by vm.streaming.collectAsStateWithLifecycle()
  val streamingThought by vm.streamingThought.collectAsStateWithLifecycle()
  val streamingSum by vm.streamingSum.collectAsStateWithLifecycle()
  val engineState by vm.engineState.collectAsStateWithLifecycle()
  val themeMode by app.theme.mode.collectAsStateWithLifecycle()
  val darkNow = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val summaries by vm.summaries.collectAsStateWithLifecycle()
  val searchResults by vm.searchResults.collectAsStateWithLifecycle()
  val savedAnswers by vm.savedAnswers.collectAsStateWithLifecycle()
  val lastBackup by vm.lastBackup.collectAsStateWithLifecycle()
  val notice by vm.notice.collectAsStateWithLifecycle()
  val remembered by vm.remembered.collectAsStateWithLifecycle()
  val suggestNewChat by vm.suggestNewChat.collectAsStateWithLifecycle()
  val openChatId by vm.openChatId.collectAsStateWithLifecycle()
  val recentChat =
    remember(summaries, openChatId) {
      summaries.filter { it.id != openChatId }.maxByOrNull { it.updatedAt }
    }
  val thinkHarder by vm.thinkHarder.collectAsStateWithLifecycle()
  val webSearch by vm.webSearch.collectAsStateWithLifecycle()
  val status by vm.status.collectAsStateWithLifecycle()
  val askMobileData by vm.askMobileData.collectAsStateWithLifecycle()
  val autoSearch by app.webSettings.auto.collectAsStateWithLifecycle()
  val pending by vm.pending.collectAsStateWithLifecycle()
  val activeModel by app.modelStore.active.collectAsStateWithLifecycle()
  val templates by app.templates.templates.collectAsStateWithLifecycle()
  val profile by app.profileStore.profile.collectAsStateWithLifecycle()
  val incoming by app.incomingText.collectAsStateWithLifecycle()

  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val snackbar = remember { SnackbarHostState() }
  val undoSnackbar = remember { SnackbarHostState() }
  val listState = rememberLazyListState()
  // A search result to show once its chat is open: the chat's id and the message's id.
  var jumpTo by remember { mutableStateOf<Pair<String, String>?>(null) }
  // "Find in this chat": whether the bar is open, its words, and which match is shown.
  var finding by rememberSaveable { mutableStateOf(false) }
  var findQuery by rememberSaveable { mutableStateOf("") }
  var findIndex by remember { mutableIntStateOf(0) }

  // The message box starts with any text left unsent last time.
  var input by rememberSaveable { mutableStateOf(app.drafts.text) }
  var editingId by rememberSaveable { mutableStateOf<String?>(null) }
  // Keep the unsent text, half a second after the last key, so closing the app doesn't lose it.
  // An edit of an earlier question isn't kept, since it belongs to that message.
  LaunchedEffect(input, editingId) {
    kotlinx.coroutines.delay(500)
    app.drafts.save(if (editingId == null) input else "")
  }
  var historyQuery by rememberSaveable { mutableStateOf("") }
  var sheetAction by remember { mutableStateOf<QuickAction?>(null) }
  var sheetEditing by remember { mutableStateOf<ChatMessage?>(null) }
  var sheetInitialText by remember { mutableStateOf("") }
  var showTools by remember { mutableStateOf(false) }
  var showTemplates by remember { mutableStateOf(false) }
  var chatToDelete by remember { mutableStateOf<ChatSummary?>(null) }
  var chatToRename by remember { mutableStateOf<ChatSummary?>(null) }
  var confirmDeleteAll by remember { mutableStateOf(false) }
  var reportTarget by remember { mutableStateOf<ChatMessage?>(null) }

  // Voice input with the phone's own on-device speech recognition.
  val voice = remember { VoiceInput(context) }
  val listening by voice.listening.collectAsStateWithLifecycle()
  val speakingId by app.speaker.speakingId.collectAsStateWithLifecycle()
  val voiceAvailable = remember { voice.isAvailable() }
  DisposableEffect(Unit) { onDispose { voice.destroy() } }
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { voice.stop() }
  // True while the message box holds words that were spoken, so the answer can be read aloud.
  var dictated by remember { mutableStateOf(false) }
  var readNextAnswer by remember { mutableStateOf(false) }
  // Hands-free conversation: send a spoken question by itself, and listen again after the answer.
  var autoSend by remember { mutableStateOf(false) }
  var listenAfterId by remember { mutableStateOf<String?>(null) }
  val startDictation = {
    // Stop any answer being read aloud, so the microphone doesn't hear the phone's own voice.
    app.speaker.stop()
    voice.start(
      language =
        com.offlineai.assistant.voice.ListenLanguages.effective(
          app.voiceSettings.listenLanguage.value,
          com.offlineai.assistant.Languages.get(context),
        ),
      onText = {
        input = SpeechText.append(input, it)
        dictated = true
        if (app.voiceSettings.handsFree.value) autoSend = true
      },
      onProblem = { message -> scope.launch { snackbar.showSnackbar(message) } },
    )
  }
  val micPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) startDictation()
      else scope.launch { snackbar.showSnackbar(context.getString(R.string.mic_permission)) }
    }
  val onMic: () -> Unit = {
    if (listening) {
      voice.stop()
    } else if (
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    ) {
      startDictation()
    } else {
      micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  // Photos and files. The model is kept loaded while the picker or camera is open.
  var cameraFile by remember { mutableStateOf<File?>(null) }
  val pickPhoto =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) vm.addPhoto(uri)
    }
  val pickFile =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      vm.addFiles(uris)
    }
  // Backups of all chats, saved to and read from a place the person picks.
  val showResult: (String) -> Unit = { message -> scope.launch { snackbar.showSnackbar(message) } }
  // A backup can be locked with a password. The password is kept only in memory until the file
  // is saved; if the app was closed while the file picker was open, the backup is not saved
  // without the lock the person asked for.
  var askBackupPassword by remember { mutableStateOf(false) }
  var backupPassword by remember { mutableStateOf<CharArray?>(null) }
  var backupLocked by rememberSaveable { mutableStateOf(false) }
  val saveBackup =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
      val password = backupPassword
      backupPassword = null
      val wantedLock = backupLocked
      backupLocked = false
      when {
        uri == null -> password?.fill(' ')
        wantedLock && password == null -> showResult(context.getString(R.string.backup_failed))
        else -> vm.backup(uri, password, showResult)
      }
    }
  // Automatic backups go to a folder picked once. Its password is kept in memory only until the
  // folder is picked, like the one above.
  val autoBackup by vm.autoBackup.collectAsStateWithLifecycle()
  var showAutoBackup by rememberSaveable { mutableStateOf(false) }
  var autoPassword by remember { mutableStateOf<CharArray?>(null) }
  var autoLocked by rememberSaveable { mutableStateOf(false) }
  var autoEvery by rememberSaveable { mutableStateOf(BackupEvery.WEEK) }
  val pickBackupFolder =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      val password = autoPassword
      autoPassword = null
      val wantedLock = autoLocked
      autoLocked = false
      when {
        uri == null -> password?.fill(' ')
        wantedLock && password == null -> showResult(context.getString(R.string.auto_backup_failed))
        else -> vm.turnOnAutoBackup(uri, password, autoEvery, showResult)
      }
    }
  // A locked backup asks for its password, and again if it was wrong.
  var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
  var restoreWrong by remember { mutableStateOf(false) }
  // "Save as PDF" from the history list: remember which chat, then ask where to save it.
  var pdfChatId by rememberSaveable { mutableStateOf<String?>(null) }
  val savePdf =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      val id = pdfChatId
      pdfChatId = null
      if (uri != null && id != null) vm.savePdf(id, uri, showResult)
    }
  // "Save as Word" works the same way.
  var wordChatId by rememberSaveable { mutableStateOf<String?>(null) }
  val saveWord =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
      )
    ) { uri ->
      val id = wordChatId
      wordChatId = null
      if (uri != null && id != null) vm.saveWord(id, uri, showResult)
    }
  val openBackup =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        vm.restore(uri, null, { wrong -> restoreUri = uri; restoreWrong = wrong }, showResult)
      }
    }
  val takePicture =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
      val file = cameraFile
      if (ok && file != null) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        vm.addPhoto(uri) { file.delete() }
      } else {
        file?.delete()
      }
      cameraFile = null
    }
  val openCamera = {
    app.holdModel()
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, "photo.jpg")
    cameraFile = file
    takePicture.launch(
      FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    )
  }
  val openPhotos = {
    app.holdModel()
    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
  }
  val openFiles = {
    app.holdModel()
    pickFile.launch(arrayOf("*/*"))
  }

  // A voice note recorded here, for the AI to listen to.
  var showRecord by remember { mutableStateOf(false) }
  val recordPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) showRecord = true
      else scope.launch { snackbar.showSnackbar(context.getString(R.string.mic_permission)) }
    }
  val openRecorder = {
    if (
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    ) {
      showRecord = true
    } else {
      recordPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  val answering = streaming != null
  // The screen stays on while an answer is written, so a long one isn't cut short by the lock.
  val view = androidx.compose.ui.platform.LocalView.current
  DisposableEffect(view, answering) {
    view.keepScreenOn = answering
    onDispose { view.keepScreenOn = false }
  }

  // Sending closes the keyboard, so the answer is not hidden behind it.
  val keyboard = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current
  val hideKeyboard = {
    keyboard?.hide()
    focusManager.clearFocus()
  }

  // An edit that is dropped gives back the earlier message's photos and files.
  LaunchedEffect(editingId, sheetEditing) {
    if (editingId == null && sheetEditing == null) vm.endEdit()
  }

  val sendMessage: () -> Unit = {
    if (vm.send(input, replaceFromId = editingId)) {
      hideKeyboard()
      val voice = app.voiceSettings
      readNextAnswer = dictated && (voice.readAloud.value || voice.handsFree.value)
      dictated = false
      input = ""
      editingId = null
    }
  }

  // Hands-free: once the answer has been read to its end, listen for the next question.
  val currentOnMic by rememberUpdatedState(onMic)
  LaunchedEffect(Unit) {
    app.speaker.finished.collect { id ->
      if (id == listenAfterId) {
        listenAfterId = null
        if (app.voiceSettings.handsFree.value && !listening) currentOnMic()
      }
    }
  }

  // Reads the answer to a spoken question aloud when "Read answers to spoken questions" is on.
  LaunchedEffect(answering) {
    if (answering || !readNextAnswer) return@LaunchedEffect
    readNextAnswer = false
    val last = vm.messages.value.lastOrNull() ?: return@LaunchedEffect
    if (!last.fromUser && !last.isError && !last.stopped) {
      if (app.voiceSettings.handsFree.value) listenAfterId = last.id
      app.speaker.toggle(last.id, spokenAnswer(last.text))
    }
  }
  // A question sent while the model is still loading waits for it, so only a failed start holds one back.
  val ready = engineState !is LlmEngine.State.Failed

  // Hands-free: a question that was just spoken is sent as soon as the microphone stops.
  LaunchedEffect(autoSend) {
    if (!autoSend) return@LaunchedEffect
    autoSend = false
    // "Stop", "that's all" or "خلاص" ends the hands-free conversation instead of being sent.
    if (SpeechText.isStopPhrase(input)) {
      input = ""
      dictated = false
      scope.launch { snackbar.showSnackbar(context.getString(R.string.hands_free_paused)) }
      return@LaunchedEffect
    }
    if (ready && !answering && input.isNotBlank()) sendMessage()
  }

  val startNewChat = {
    vm.newChat()
    input = ""
    editingId = null
  }
  val openQuickAction = { action: QuickAction ->
    sheetEditing = null
    sheetInitialText = ""
    sheetAction = action
  }

  // Text sent from the text-selection menu of another app opens the Rewrite sheet.
  LaunchedEffect(incoming) {
    val text = incoming
    if (text != null) {
      sheetEditing = null
      sheetInitialText = text
      sheetAction = QuickAction.REWRITE
      app.incomingText.value = null
    }
  }

  // Text shared from another app goes into the message box, so the person can add a question.
  val shared by app.sharedText.collectAsStateWithLifecycle()
  LaunchedEffect(shared) {
    val text = shared
    if (text != null) {
      input = if (input.isBlank()) text else input.trimEnd() + "\n\n" + text
      app.sharedText.value = null
    }
  }

  // Photos and files shared from another app are attached to the next message: one photo,
  // and files up to the usual limit.
  val sharedFiles by app.sharedFiles.collectAsStateWithLifecycle()
  LaunchedEffect(sharedFiles) {
    val files = sharedFiles ?: return@LaunchedEffect
    app.sharedFiles.value = null
    val photos = files.filter { it.isImage }
    val others = files.filterNot { it.isImage }
    photos.firstOrNull()?.let { vm.addPhoto(it.uri) }
    when (others.size) {
      0 -> {}
      1 -> vm.addFile(others.single().uri)
      else -> vm.addFiles(others.map { it.uri })
    }
    if (photos.size > 1) snackbar.showSnackbar(context.getString(R.string.shared_one_photo))
  }

  // The shortcuts on the app icon (New chat, Ask by voice, Record a voice note) all start a fresh chat.
  val shortcut by app.shortcut.collectAsStateWithLifecycle()
  LaunchedEffect(shortcut) {
    val action = shortcut ?: return@LaunchedEffect
    app.shortcut.value = null
    if (!answering) {
      vm.newChat()
      input = ""
    }
    if (action == OfflineAiApp.SHORTCUT_VOICE && !listening) onMic()
    if (action == OfflineAiApp.SHORTCUT_RECORD && !answering) openRecorder()
  }

  LaunchedEffect(notice) {
    val message = notice
    if (message != null) {
      snackbar.showSnackbar(message)
      vm.clearNotice()
    }
  }

  // "Remember that …" was kept for every chat: offer Undo in case it wasn't meant to be.
  LaunchedEffect(remembered) {
    val fact = remembered ?: return@LaunchedEffect
    // Cleared only once the note has gone: clearing it first would restart this effect and
    // cancel the note before it shows.
    val result =
      snackbar.showSnackbar(
        message = context.getString(R.string.remembered),
        actionLabel = context.getString(R.string.undo),
        duration = androidx.compose.material3.SnackbarDuration.Long,
      )
    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoRemember(fact)
    vm.rememberedShown()
  }

  // Keep the newest message in view.
  LaunchedEffect(messages.size, answering, openChatId) {
    if (jumpTo == null && !finding) listState.scrollToItem(0)
  }

  // Find in this chat: the newest match first, then earlier and later ones.
  val findMatches = remember(messages, findQuery) { ChatFind.matches(messages, findQuery, ::plainAnswer) }
  LaunchedEffect(findMatches) { findIndex = findMatches.lastIndex.coerceAtLeast(0) }
  val currentMatch = if (finding) findMatches.getOrNull(findIndex) else null
  LaunchedEffect(currentMatch) {
    val id = currentMatch ?: return@LaunchedEffect
    val at = messages.indexOfFirst { it.id == id }
    if (at < 0) return@LaunchedEffect
    // The list is drawn newest first, after the answer being written, if there is one.
    listState.animateScrollToItem(messages.size - 1 - at + if (streaming != null) 1 else 0)
  }
  val closeFind = {
    finding = false
    findQuery = ""
  }
  LaunchedEffect(openChatId) { closeFind() }

  // Opening a search result shows the message that matched, not the end of the chat.
  LaunchedEffect(messages, openChatId, jumpTo) {
    val target = jumpTo ?: return@LaunchedEffect
    if (openChatId != target.first) return@LaunchedEffect
    val at = messages.indexOfFirst { it.id == target.second }
    if (at < 0 && messages.isEmpty()) return@LaunchedEffect
    // The list is drawn newest first, so the newest message is item 0.
    listState.scrollToItem(if (at < 0) 0 else messages.size - 1 - at)
    jumpTo = null
  }

  BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
  BackHandler(enabled = finding && !drawerState.isOpen) { closeFind() }

  androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      HistoryDrawer(
        summaries = summaries,
        searchResults = searchResults,
        savedAnswers = savedAnswers,
        lastBackup = lastBackup,
        autoBackup = autoBackup,
        onAutoBackup = {
          scope.launch { drawerState.close() }
          showAutoBackup = true
        },
        query = historyQuery,
        onQueryChange = {
          historyQuery = it
          vm.search(it)
        },
        openChatId = openChatId,
        profileName = profile.name,
        onNewChat = {
          startNewChat()
          scope.launch { drawerState.close() }
        },
        onOpen = { id ->
          vm.openChat(id)
          editingId = null
          scope.launch { drawerState.close() }
        },
        onOpenMatch = { match ->
          jumpTo = match.messageId?.let { match.summary.id to it }
          vm.openChat(match.summary.id)
          editingId = null
          scope.launch { drawerState.close() }
        },
        onDelete = { chatToDelete = it },
        onShare = { summary -> vm.chatText(summary.id) { text -> shareText(context, text, context.getString(R.string.share_chat)) } },
        onRename = { chatToRename = it },
        onPin = { summary, on -> vm.setPinned(summary.id, on) },
        onSavePdf = { summary ->
          scope.launch { drawerState.close() }
          app.holdModel()
          pdfChatId = summary.id
          savePdf.launch(ChatTitles.fileName(summary.title, "pdf"))
        },
        onSaveWord = { summary ->
          scope.launch { drawerState.close() }
          app.holdModel()
          wordChatId = summary.id
          saveWord.launch(ChatTitles.fileName(summary.title, "docx"))
        },
        onDeleteAll = { confirmDeleteAll = true },
        onOpenModel = {
          scope.launch { drawerState.close() }
          onOpenModel()
        },
        onBackup = {
          scope.launch { drawerState.close() }
          app.holdModel()
          askBackupPassword = true
        },
        onRestore = {
          scope.launch { drawerState.close() }
          app.holdModel()
          openBackup.launch(arrayOf("application/zip", "application/octet-stream"))
        },
        onOpenProfile = {
          scope.launch { drawerState.close() }
          onOpenProfile()
        },
        darkNow = darkNow,
        onToggleTheme = { app.theme.set(themeMode.toggled(darkNow)) },
      )
    },
  ) {
    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        CenterAlignedTopAppBar(
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background
            ),
          title = {
            // Tapping the title opens the model screen, to see or change the AI model.
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                  .clickable(onClickLabel = stringResource(R.string.ai_model), onClick = onOpenModel)
                  .padding(horizontal = 12.dp, vertical = 2.dp),
            ) {
              // On one line even at the largest text size: the name shrinks instead of wrapping.
              val titleStyle = MaterialTheme.typography.titleMedium
              androidx.compose.foundation.text.BasicText(
                stringResource(R.string.app_name),
                style = titleStyle.copy(color = androidx.compose.material3.LocalContentColor.current),
                maxLines = 1,
                softWrap = false,
                autoSize =
                  androidx.compose.foundation.text.TextAutoSize.StepBased(
                    minFontSize = 12.sp,
                    maxFontSize = titleStyle.fontSize,
                  ),
              )
              val model = activeModel
              if (model != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    model.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          },
          navigationIcon = {
            IconButton(onClick = { scope.launch { drawerState.open() } }) {
              Icon(Icons.Filled.Menu, contentDescription = stringResource(R.string.history_and_settings))
            }
          },
          actions = {
            if (messages.isNotEmpty() && !finding) {
              IconButton(onClick = { finding = true }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.find_in_chat))
              }
            }
            IconButton(onClick = startNewChat) {
              Icon(Icons.Outlined.AddComment, contentDescription = stringResource(R.string.start_new_chat))
            }
          },
        )
      },
      snackbarHost = { SnackbarHost(snackbar) },
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { inner ->
      Column(modifier = Modifier.padding(inner).fillMaxSize()) {
        AnswerAnnouncer(answering)
        if (finding) {
          FindBar(
            query = findQuery,
            onQueryChange = { findQuery = it },
            current = findIndex,
            total = findMatches.size,
            // Stepping between matches closes the keyboard, so more of the chat shows.
            onOlder = {
              keyboard?.hide()
              if (findMatches.isNotEmpty()) findIndex = (findIndex - 1 + findMatches.size) % findMatches.size
            },
            onNewer = {
              keyboard?.hide()
              if (findMatches.isNotEmpty()) findIndex = (findIndex + 1) % findMatches.size
            },
            onClose = closeFind,
          )
        }
        EngineBanner(
          engineState,
          onRetry = { app.loadModel(ignoreLowMemory = true) },
          onRedownload = { app.modelStore.active.value?.let { app.modelStore.delete(it) } },
        )
        val heat by remember { com.offlineai.assistant.model.Heat.statuses(context) }
          .collectAsStateWithLifecycle(initialValue = com.offlineai.assistant.model.Heat.status(context))
        var heatDismissed by remember { mutableStateOf(false) }
        LaunchedEffect(heat) { if (!com.offlineai.assistant.model.Heat.isHot(heat)) heatDismissed = false }
        if (com.offlineai.assistant.model.Heat.isHot(heat) && !heatDismissed) {
          HotPhoneNotice(
            critical = com.offlineai.assistant.model.Heat.isCritical(heat),
            onDismiss = { heatDismissed = true },
          )
        }
        val power by remember { com.offlineai.assistant.model.Battery.powers(context) }
          .collectAsStateWithLifecycle(initialValue = com.offlineai.assistant.model.Battery.power(context))
        val batteryNotice = com.offlineai.assistant.model.Battery.notice(power)
        var batteryDismissed by remember { mutableStateOf<com.offlineai.assistant.model.Battery.Notice?>(null) }
        LaunchedEffect(batteryNotice) {
          if (batteryNotice != batteryDismissed) batteryDismissed = null
        }
        val heatShowing = com.offlineai.assistant.model.Heat.isHot(heat) && !heatDismissed
        if (!heatShowing && batteryNotice != com.offlineai.assistant.model.Battery.Notice.NONE && batteryDismissed == null) {
          PhoneNotice(
            text =
              if (batteryNotice == com.offlineai.assistant.model.Battery.Notice.LOW) {
                stringResource(R.string.battery_low, power.percent.toString())
              } else {
                stringResource(R.string.battery_saver_on)
              },
            onDismiss = { batteryDismissed = batteryNotice },
          )
        }
        if (suggestNewChat) {
          LongChatNotice(onNewChat = startNewChat, onDismiss = { vm.dismissNewChatSuggestion() })
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          var whatsNew by remember { mutableStateOf(com.offlineai.assistant.WhatsNew.shouldShow(context)) }
          var problem by remember { mutableStateOf(com.offlineai.assistant.ProblemReport.latest(context)) }
          if (messages.isEmpty() && !answering) {
            Welcome(
              name = profile.name,
              onAction = openQuickAction,
              onPhoto = openPhotos,
              photosEnabled = ready,
              recent = recentChat,
              onOpenRecent = {
                recentChat?.let {
                  vm.openChat(it.id)
                  editingId = null
                }
              },
              problem = problem,
              onShareProblem = {
                problem?.let { shareText(context, it.details, context.getString(R.string.closed_share_title)) }
              },
              onDismissProblem = {
                problem?.let { com.offlineai.assistant.ProblemReport.dismiss(context, it) }
                problem = null
              },
              showWhatsNew = whatsNew,
              onDismissWhatsNew = {
                com.offlineai.assistant.WhatsNew.markSeen(context)
                whatsNew = false
              },
            )
          } else {
            val newestFirst = remember(messages) { messages.asReversed() }
            val todayWord = stringResource(R.string.heading_today)
            val yesterdayWord = stringResource(R.string.heading_yesterday)
            val dayLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            val dayHeadings =
              remember(messages, todayWord, dayLocale) {
                ChatDays.headings(messages, words = ChatDays.Words(todayWord, yesterdayWord, dayLocale))
              }
            val lastAnswerId = messages.lastOrNull { !it.fromUser }?.id
            LazyColumn(
              state = listState,
              reverseLayout = true,
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
              val live = streaming
              if (live != null) {
                item(key = "streaming") { StreamingMessage(live, streamingThought, status, streamingSum) }
              }
              items(newestFirst, key = { it.id }) { message ->
                Column(
                  verticalArrangement = Arrangement.spacedBy(18.dp),
                  modifier =
                    if (message.id == currentMatch) {
                      Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .padding(12.dp)
                    } else Modifier,
                ) {
                val heading = dayHeadings[message.id]
                if (heading != null) DayHeading(heading)
                if (message.fromUser) {
                  UserMessage(
                    message = message,
                    canEdit = !answering,
                    onCopy = {
                      copyToClipboard(context, message.text)
                      scope.launch { snackbar.showSnackbar(context.getString(R.string.copied)) }
                    },
                    onSaveTemplate = {
                      app.templates.add(message.text)
                      scope.launch { snackbar.showSnackbar(context.getString(R.string.saved_template)) }
                    },
                    onEdit = {
                      val action = QuickAction.byId(message.action)
                      vm.beginEdit(message)
                      if (action != null) {
                        sheetEditing = message
                        sheetAction = action
                      } else {
                        editingId = message.id
                        input = message.text
                      }
                    },
                  )
                  val sos = remember(message.text) { Emergency.forQuestion(context, message.text) }
                  EmergencyCard(sos)
                } else {
                  AssistantMessage(
                    message = message,
                    canRegenerate =
                      !answering &&
                        message.id == lastAnswerId &&
                        messages.lastOrNull()?.id == message.id,
                    speaking = speakingId == message.id,
                    onCopy = {
                      copyToClipboard(context, plainAnswer(message.text))
                      scope.launch { snackbar.showSnackbar(context.getString(R.string.copied)) }
                    },
                    onShare = { shareText(context, plainAnswer(message.text)) },
                    onSharePicture = {
                      val index = messages.indexOfFirst { it.id == message.id }
                      val question =
                        messages.take(index.coerceAtLeast(0)).lastOrNull { it.fromUser }?.text
                      shareAnswerPicture(context, question, message.text, usedWeb = message.sources.isNotEmpty())
                    },
                    onRegenerate = { vm.regenerate() },
                    onReport = { reportTarget = message },
                    onRate = { vm.rate(message.id, it) },
                    onToggleSaved = { vm.toggleSaved(message.id) },
                    onSpeak = { app.speaker.toggle(message.id, spokenAnswer(message.text)) },
                    onContinue = {
                      hideKeyboard()
                      vm.send(FollowUp.carryOn(message.text))
                    },
                    onFollowUp = {
                      hideKeyboard()
                      vm.send(it)
                    },
                  )
                }
                }
              }
            }
            // After scrolling back through a long chat, one tap returns to the newest message.
            val scrolledBack by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }
            if (scrolledBack) {
              SmallFloatingActionButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
              ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.jump_newest))
              }
            }
          }
        }

        if (editingId != null) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              stringResource(R.string.editing_earlier),
              modifier = Modifier.weight(1f),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
              onClick = {
                editingId = null
                input = ""
              }
            ) {
              Text(stringResource(R.string.cancel))
            }
          }
        }
        if (listening) {
          Text(
            stringResource(R.string.listening),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }

        // Hidden while finding, so more of the chat shows above the keyboard.
        if (!finding) Composer(
          input = input,
          onInput = {
            input = it
            if (it.isBlank()) dictated = false
          },
          placeholder = stringResource(if (messages.isEmpty()) R.string.help_today else R.string.reply_hint),
          pending = pending,
          onRemovePending = { vm.removePending(it) },
          thinkHarder = thinkHarder,
          onThinkHarderOff = { vm.setThinkHarder(false) },
          webSearch = webSearch,
          onWebSearch = {
            val on = !webSearch
            vm.setWebSearch(on)
            val message =
              when {
                on -> context.getString(R.string.web_on)
                autoSearch -> context.getString(R.string.web_off_auto)
                else -> context.getString(R.string.web_off)
              }
            scope.launch {
              snackbar.currentSnackbarData?.dismiss()
              snackbar.showSnackbar(message)
            }
          },
          answering = answering,
          canSend = ready && (input.isNotBlank() || pending.isNotEmpty()),
          showMic = voiceAvailable && !answering,
          listening = listening,
          onMic = onMic,
          onPlus = { showTools = true },
          onSend = sendMessage,
          onStop = { vm.stop() },
        )
      }
    }
  }
  // Drawn over the side menu too, so Undo after deleting a chat shows while the menu is open.
  androidx.compose.material3.SnackbarHost(
    undoSnackbar,
    androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding().imePadding(),
  )
  }

  if (showRecord) {
    RecordDialog(
      onDone = { pcm ->
        showRecord = false
        vm.addRecording(pcm)
      },
      onCancel = { showRecord = false },
      onMicProblem = {
        showRecord = false
        scope.launch { snackbar.showSnackbar(context.getString(R.string.mic_unavailable)) }
      },
    )
  }

  if (showTools) {
    ToolsSheet(
      thinkHarder = thinkHarder,
      onThinkHarder = { vm.setThinkHarder(it) },
      photosEnabled = !answering,
      onCamera = {
        showTools = false
        openCamera()
      },
      onPhotos = {
        showTools = false
        openPhotos()
      },
      onFiles = {
        showTools = false
        openFiles()
      },
      onRecord = {
        showTools = false
        openRecorder()
      },
      onTemplates = {
        showTools = false
        showTemplates = true
      },
      onAction = {
        showTools = false
        openQuickAction(it)
      },
      onDismiss = { showTools = false },
    )
  }

  val openSheet = sheetAction
  if (openSheet != null) {
    QuickActionSheet(
      action = openSheet,
      editing = sheetEditing,
      defaultTone = profile.tone,
      initialText = sheetInitialText,
      onDismiss = {
        sheetAction = null
        sheetEditing = null
        sheetInitialText = ""
      },
      onSubmit = { text, options, extra ->
        if (vm.send(text, openSheet, options, extra, replaceFromId = sheetEditing?.id)) {
          hideKeyboard()
          sheetAction = null
          sheetEditing = null
          sheetInitialText = ""
        }
      },
    )
  }

  if (showTemplates) {
    AlertDialog(
      onDismissRequest = { showTemplates = false },
      title = { Text(stringResource(R.string.templates)) },
      text = {
        if (templates.isEmpty()) {
          Text(
            stringResource(R.string.templates_empty)
          )
        } else {
          LazyColumn {
            items(templates, key = { it.id }) { template ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                  onClick = {
                    input = template.text
                    editingId = null
                    showTemplates = false
                  },
                  modifier = Modifier.weight(1f),
                ) {
                  Text(
                    template.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
                IconButton(onClick = { app.templates.remove(template.id) }) {
                  Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_template))
                }
              }
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showTemplates = false }) { Text(stringResource(R.string.close)) } },
      dismissButton = {
        // Lets a template be made straight from the message box, without sending it first.
        val boxText = input.trim()
        if (boxText.isNotEmpty() && templates.none { it.text == boxText.take(Templates.MAX_TEXT) }) {
          TextButton(
            onClick = {
              app.templates.add(boxText)
              scope.launch { snackbar.showSnackbar(context.getString(R.string.saved_template)) }
            }
          ) {
            Text(stringResource(R.string.save_box_text))
          }
        }
      },
    )
  }

  if (askMobileData) {
    var dontAsk by remember { mutableStateOf(false) }
    AlertDialog(
      onDismissRequest = { vm.answerMobileData(false) },
      icon = { Icon(Icons.Outlined.Language, contentDescription = null) },
      title = { Text(stringResource(R.string.mobile_search_title)) },
      text = {
        Column {
          Text(
            stringResource(R.string.mobile_search_text)
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier.padding(top = 12.dp)
                .clip(RoundedCornerShape(8.dp))
                .toggleable(value = dontAsk, role = Role.Checkbox, onValueChange = { dontAsk = it }),
          ) {
            Checkbox(checked = dontAsk, onCheckedChange = null)
            Text(stringResource(R.string.dont_ask_again), modifier = Modifier.padding(start = 8.dp, end = 8.dp))
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { vm.answerMobileData(true, always = dontAsk) }) { Text(stringResource(R.string.search)) }
      },
      dismissButton = { TextButton(onClick = { vm.answerMobileData(false) }) { Text(stringResource(R.string.not_now)) } },
    )
  }

  val renaming = chatToRename
  if (renaming != null) {
    RenameChatDialog(
      chat = renaming,
      onSave = { name ->
        vm.renameChat(renaming.id, name)
        chatToRename = null
      },
      onDismiss = { chatToRename = null },
    )
  }

  val deleting = chatToDelete
  if (deleting != null) {
    AlertDialog(
      onDismissRequest = { chatToDelete = null },
      title = { Text(stringResource(R.string.delete_chat_title)) },
      text = { Text(stringResource(R.string.delete_chat_text, deleting.title)) },
      confirmButton = {
        TextButton(
          onClick = {
            val id = deleting.id
            vm.deleteChat(id)
            chatToDelete = null
            // A newer delete replaces the Undo of the one before, which is then final.
            undoSnackbar.currentSnackbarData?.dismiss()
            scope.launch {
              val result =
                undoSnackbar.showSnackbar(
                  message = context.getString(R.string.chat_deleted),
                  actionLabel = context.getString(R.string.undo),
                  duration = androidx.compose.material3.SnackbarDuration.Short,
                )
              if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoDelete(id) else vm.forgetDeleted(id)
            }
          }
        ) {
          Text(stringResource(R.string.delete))
        }
      },
      dismissButton = { TextButton(onClick = { chatToDelete = null }) { Text(stringResource(R.string.cancel)) } },
    )
  }

  if (askBackupPassword) {
    BackupPasswordDialog(
      onSave = { password ->
        askBackupPassword = false
        backupPassword = password
        backupLocked = password != null
        saveBackup.launch("Off-Grid AI chats ${java.time.LocalDate.now()}.zip")
      },
      onCancel = { askBackupPassword = false },
    )
  }

  if (showAutoBackup) {
    AutoBackupDialog(
      choice = autoBackup,
      onPickFolder = { password, every ->
        showAutoBackup = false
        autoPassword = password
        autoLocked = password != null
        autoEvery = every
        app.holdModel()
        pickBackupFolder.launch(DOCUMENTS_FOLDER)
      },
      onEvery = vm::setAutoBackupEvery,
      onBackUpNow = {
        showAutoBackup = false
        vm.backUpNow(showResult)
      },
      onTurnOff = {
        showAutoBackup = false
        vm.turnOffAutoBackup()
      },
      onClose = { showAutoBackup = false },
    )
  }

  val lockedBackup = restoreUri
  if (lockedBackup != null) {
    RestorePasswordDialog(
      wrong = restoreWrong,
      onOpen = { password ->
        restoreUri = null
        vm.restore(lockedBackup, password, { wrong -> restoreUri = lockedBackup; restoreWrong = wrong }, showResult)
      },
      onCancel = { restoreUri = null },
    )
  }

  if (confirmDeleteAll) {
    AlertDialog(
      onDismissRequest = { confirmDeleteAll = false },
      title = { Text(stringResource(R.string.delete_all_title)) },
      text = { Text(stringResource(R.string.delete_all_text)) },
      confirmButton = {
        TextButton(
          onClick = {
            vm.deleteAllChats()
            input = ""
            editingId = null
            confirmDeleteAll = false
          }
        ) {
          Text(stringResource(R.string.delete_all))
        }
      },
      dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.cancel)) } },
    )
  }

  val reporting = reportTarget
  if (reporting != null) {
    AlertDialog(
      onDismissRequest = { reportTarget = null },
      title = { Text(stringResource(R.string.report_title)) },
      text = {
        Text(
          stringResource(if (com.offlineai.assistant.AppConfig.SUPPORT_EMAIL.isEmpty()) R.string.report_text_share else R.string.report_text)
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            val index = messages.indexOfFirst { it.id == reporting.id }
            val question = messages.getOrNull(index - 1)?.takeIf { it.fromUser }?.text
            reportAnswer(context, question, reporting.text, activeModel?.displayName ?: "unknown")
            reportTarget = null
          }
        ) {
          Text(stringResource(if (com.offlineai.assistant.AppConfig.SUPPORT_EMAIL.isEmpty()) R.string.share else R.string.open_email))
        }
      },
      dismissButton = { TextButton(onClick = { reportTarget = null }) { Text(stringResource(R.string.cancel)) } },
    )
  }
}

/** Where Android's folder screen opens; the person can go anywhere else from there. */
private val DOCUMENTS_FOLDER: android.net.Uri =
  android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

/** Asks for a new name for a saved chat. */
@Composable
fun RenameChatDialog(chat: ChatSummary, onSave: (String) -> Unit, onDismiss: () -> Unit) {
  var name by remember(chat.id) { mutableStateOf(chat.title) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.rename_chat)) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it.replace('\n', ' ').take(ChatTitles.MAX_LENGTH) },
        singleLine = true,
        label = { Text(stringResource(R.string.name)) },
      )
    },
    confirmButton = {
      TextButton(enabled = name.isNotBlank(), onClick = { onSave(name) }) { Text(stringResource(R.string.save)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}
