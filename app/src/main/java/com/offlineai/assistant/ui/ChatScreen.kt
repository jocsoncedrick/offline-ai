package com.offlineai.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.OutlinedCard
import androidx.compose.foundation.lazy.LazyListScope
import com.offlineai.assistant.chat.ChatMatch
import com.offlineai.assistant.chat.ChatSearch
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.filled.Lightbulb as LightbulbFilled
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.clickable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.filled.ThumbDown as ThumbDownFilled
import androidx.compose.material.icons.filled.ThumbUp as ThumbUpFilled
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.core.content.ContextCompat
import com.offlineai.assistant.chat.Attachment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.offlineai.assistant.voice.SpeechText
import com.offlineai.assistant.voice.VoiceInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatSummary
import com.offlineai.assistant.chat.ChatViewModel
import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.llm.LlmEngine
import kotlinx.coroutines.launch

/** The main screen: the conversation, quick actions, the message box and the history drawer. */
@Composable
fun ChatScreen(app: OfflineAiApp, onOpenModel: () -> Unit, onOpenProfile: () -> Unit) {
  val vm: ChatViewModel = viewModel()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val messages by vm.messages.collectAsStateWithLifecycle()
  val streaming by vm.streaming.collectAsStateWithLifecycle()
  val engineState by vm.engineState.collectAsStateWithLifecycle()
  val summaries by vm.summaries.collectAsStateWithLifecycle()
  val notice by vm.notice.collectAsStateWithLifecycle()
  val suggestNewChat by vm.suggestNewChat.collectAsStateWithLifecycle()
  val openChatId by vm.openChatId.collectAsStateWithLifecycle()
  val activeModel by app.modelStore.active.collectAsStateWithLifecycle()
  val templates by app.templates.templates.collectAsStateWithLifecycle()
  val thinkHarder by vm.thinkHarder.collectAsStateWithLifecycle()
  val searchResults by vm.searchResults.collectAsStateWithLifecycle()
  var historyQuery by rememberSaveable { mutableStateOf("") }
  val streamingThought by vm.streamingThought.collectAsStateWithLifecycle()

  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val snackbar = remember { SnackbarHostState() }
  val listState = rememberLazyListState()

  var input by rememberSaveable { mutableStateOf("") }
  var editingId by rememberSaveable { mutableStateOf<String?>(null) }
  var sheetAction by remember { mutableStateOf<QuickAction?>(null) }
  var sheetEditing by remember { mutableStateOf<ChatMessage?>(null) }
  var chatToDelete by remember { mutableStateOf<ChatSummary?>(null) }
  var confirmDeleteAll by remember { mutableStateOf(false) }
  var reportTarget by remember { mutableStateOf<ChatMessage?>(null) }
  var showTemplates by remember { mutableStateOf(false) }
  var sheetInitialText by remember { mutableStateOf("") }

  val voice = remember { VoiceInput(context) }
  val listening by voice.listening.collectAsStateWithLifecycle()
  val speakingId by app.speaker.speakingId.collectAsStateWithLifecycle()
  val voiceAvailable = remember { voice.isAvailable() }
  DisposableEffect(Unit) { onDispose { voice.destroy() } }
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { voice.stop() }
  val startDictation = {
    voice.start(
      onText = { input = SpeechText.append(input, it) },
      onProblem = { message -> scope.launch { snackbar.showSnackbar(message) } },
    )
  }
  val micPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) startDictation()
      else scope.launch { snackbar.showSnackbar("Voice input needs the microphone permission.") }
    }
  val incoming by app.incomingText.collectAsStateWithLifecycle()
  val pending by vm.pending.collectAsStateWithLifecycle()
  var attachMenu by remember { mutableStateOf(false) }
  var cameraFile by remember { mutableStateOf<java.io.File?>(null) }
  val pickPhoto =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) vm.addPhoto(uri)
    }
  val pickFile =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) vm.addFile(uri)
    }
  val takePicture =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
      val file = cameraFile
      if (ok && file != null) {
        val uri =
          androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
          )
        vm.addPhoto(uri) { file.delete() }
      } else {
        file?.delete()
      }
      cameraFile = null
    }
  val launchCamera = {
    val dir = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = java.io.File(dir, "photo.jpg")
    cameraFile = file
    val uri =
      androidx.core.content.FileProvider.getUriForFile(
        context,
        context.packageName + ".fileprovider",
        file,
      )
    takePicture.launch(uri)
  }

  val answering = streaming != null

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
  val ready = engineState is LlmEngine.State.Ready

  LaunchedEffect(notice) {
    val message = notice
    if (message != null) {
      snackbar.showSnackbar(message)
      vm.clearNotice()
    }
  }

  // Keep the newest message in view.
  LaunchedEffect(messages.size, answering, openChatId) { listState.scrollToItem(0) }

  BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      HistoryDrawer(
        summaries = summaries,
        searchResults = searchResults,
        query = historyQuery,
        onQueryChange = {
          historyQuery = it
          vm.search(it)
        },
        openChatId = openChatId,
        onNewChat = {
          vm.newChat()
          input = ""
          editingId = null
          scope.launch { drawerState.close() }
        },
        onOpen = { id ->
          vm.openChat(id)
          editingId = null
          scope.launch { drawerState.close() }
        },
        onDelete = { chatToDelete = it },
        onDeleteAll = { confirmDeleteAll = true },
        onOpenModel = {
          scope.launch { drawerState.close() }
          onOpenModel()
        },
        onOpenProfile = {
          scope.launch { drawerState.close() }
          onOpenProfile()
        },
      )
    },
  ) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text("Offline AI")
              val model = activeModel
              if (model != null) {
                Text(
                  model.displayName + " · on this phone",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          },
          navigationIcon = {
            IconButton(onClick = { scope.launch { drawerState.open() } }) {
              Icon(Icons.Filled.Menu, contentDescription = "Chat history and settings")
            }
          },
          actions = {
            IconButton(
              onClick = {
                vm.newChat()
                input = ""
                editingId = null
              }
            ) {
              Icon(Icons.Filled.Add, contentDescription = "Start a new chat")
            }
          },
        )
      },
      snackbarHost = { SnackbarHost(snackbar) },
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { inner ->
      Column(modifier = Modifier.padding(inner).fillMaxSize()) {
        EngineBanner(engineState, onRetry = { app.loadModel(ignoreLowMemory = true) })

        if (suggestNewChat) {
          Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Column(Modifier.padding(12.dp)) {
              Text(
                "This chat is getting long. Starting a new chat keeps answers quick and " +
                  "accurate."
              )
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                  onClick = {
                    vm.newChat()
                    input = ""
                    editingId = null
                  }
                ) {
                  Text("Start new chat")
                }
                TextButton(onClick = { vm.dismissNewChatSuggestion() }) { Text("Not now") }
              }
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          if (messages.isEmpty() && !answering) {
            EmptyChat(
              onAction = { action ->
                sheetEditing = null
                sheetAction = action
              },
              onPhoto = {
                app.holdModel()
                pickPhoto.launch(
                  androidx.activity.result.PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly
                  )
                )
              },
              photosEnabled = ready,
            )
          } else {
            val newestFirst = remember(messages) { messages.asReversed() }
            val lastAnswerId = messages.lastOrNull { !it.fromUser }?.id
            LazyColumn(
              state = listState,
              reverseLayout = true,
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              val live = streaming
              if (live != null) {
                item(key = "streaming") { StreamingBubble(live, streamingThought) }
              }
              items(newestFirst, key = { it.id }) { message ->
                if (message.fromUser) {
                  UserBubble(
                    message = message,
                    canEdit = !answering,
                    onSaveTemplate = {
                      app.templates.add(message.text)
                      scope.launch { snackbar.showSnackbar("Saved as a template") }
                    },
                    onEdit = {
                      val action = QuickAction.byId(message.action)
                      if (action != null) {
                        sheetEditing = message
                        sheetAction = action
                      } else {
                        editingId = message.id
                        input = message.text
                      }
                    },
                  )
                } else {
                  AssistantBubble(
                    message = message,
                    canRegenerate = !answering && message.id == lastAnswerId &&
                      messages.lastOrNull()?.id == message.id,
                    onCopy = {
                      copyToClipboard(context, plainAnswer(message.text))
                      scope.launch { snackbar.showSnackbar("Copied") }
                    },
                    onShare = { shareText(context, plainAnswer(message.text)) },
                    onRegenerate = { vm.regenerate() },
                    onReport = { reportTarget = message },
                    onRate = { vm.rate(message.id, it) },
                    speaking = speakingId == message.id,
                    onSpeak = { app.speaker.toggle(message.id, plainAnswer(message.text)) },
                  )
                }
              }
            }
          }
        }

        LazyRow(
          contentPadding = PaddingValues(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          item(key = "think") {
            FilterChip(
              selected = thinkHarder,
              onClick = {
                val on = !thinkHarder
                vm.setThinkHarder(on)
                if (on) {
                  scope.launch {
                    snackbar.showSnackbar(
                      "Think harder is on: answers take longer, but the AI reasons step by step first."
                    )
                  }
                }
              },
              label = { Text("Think harder") },
              leadingIcon = {
                Icon(
                  if (thinkHarder) Icons.Filled.LightbulbFilled else Icons.Outlined.Lightbulb,
                  contentDescription = null,
                  modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
              },
              enabled = !answering,
            )
          }
          item(key = "templates") {
            AssistChip(
              onClick = { showTemplates = true },
              label = { Text("Templates") },
              enabled = !answering,
            )
          }
          items(QuickAction.entries.toList(), key = { it.id }) { action ->
            AssistChip(
              onClick = {
                sheetEditing = null
                sheetAction = action
              },
              label = { Text(action.label) },
              enabled = !answering,
            )
          }
        }

        if (editingId != null) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              "Editing your earlier message",
              modifier = Modifier.weight(1f),
              style = MaterialTheme.typography.labelLarge,
            )
            TextButton(
              onClick = {
                editingId = null
                input = ""
              }
            ) {
              Text("Cancel")
            }
          }
        }

        if (listening) {
          Text(
            "Listening… tap the microphone when you are done (it stops by itself after 30 seconds).",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
        if (pending.isNotEmpty()) {
          LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(pending.size) { i ->
              val att = pending[i]
              PendingChip(att, app) { vm.removePending(att) }
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp),
          verticalAlignment = Alignment.Bottom,
        ) {
          Box {
            IconButton(
              onClick = { attachMenu = true },
              enabled = !answering,
              modifier = Modifier.size(52.dp),
            ) {
              Icon(
                Icons.Outlined.AttachFile,
                contentDescription = "Attach a photo or file",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            androidx.compose.material3.DropdownMenu(
              expanded = attachMenu,
              onDismissRequest = { attachMenu = false },
            ) {
              androidx.compose.material3.DropdownMenuItem(
                text = { Text("Take a photo") },
                leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) },
                onClick = {
                  attachMenu = false
                  app.holdModel()
                  launchCamera()
                },
              )
              androidx.compose.material3.DropdownMenuItem(
                text = { Text("Choose a photo") },
                leadingIcon = { Icon(Icons.Outlined.Image, null) },
                onClick = {
                  attachMenu = false
                  app.holdModel()
                  pickPhoto.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                      ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                  )
                },
              )
              androidx.compose.material3.DropdownMenuItem(
                text = { Text("Attach a file (text or PDF)") },
                leadingIcon = {
                  Icon(Icons.Outlined.Description, null)
                },
                onClick = {
                  attachMenu = false
                  app.holdModel()
                  pickFile.launch(arrayOf("*/*"))
                },
              )
            }
          }
          OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.weight(1f),
            placeholder = { Text("Ask anything") },
            maxLines = 6,
            shape = RoundedCornerShape(24.dp),
          )
          if (voiceAvailable && !answering) {
            IconButton(
              onClick = {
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
              },
              modifier = Modifier.size(52.dp),
            ) {
              Icon(
                if (listening) Icons.Filled.MicOff else Icons.Filled.Mic,
                contentDescription = if (listening) "Stop listening" else "Speak your message",
                tint = if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(Modifier.width(8.dp))
          if (answering) {
            FilledIconButton(onClick = { vm.stop() }, modifier = Modifier.size(52.dp)) {
              Icon(Icons.Filled.Stop, contentDescription = "Stop answering")
            }
          } else {
            FilledIconButton(
              onClick = {
                if (vm.send(input, replaceFromId = editingId)) {
                  input = ""
                  editingId = null
                }
              },
              enabled = ready && (input.isNotBlank() || pending.isNotEmpty()),
              modifier = Modifier.size(52.dp),
            ) {
              Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
          }
        }

        Text(
          "AI answers can be wrong. Check anything important.",
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }

  val openSheet = sheetAction
  if (openSheet != null) {
    QuickActionSheet(
      action = openSheet,
      editing = sheetEditing,
      defaultTone = app.profileStore.profile.value.tone,
      initialText = sheetInitialText,
      onDismiss = {
        sheetAction = null
        sheetEditing = null
        sheetInitialText = ""
      },
      onSubmit = { text, options, extra ->
        if (vm.send(text, openSheet, options, extra, replaceFromId = sheetEditing?.id)) {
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
      title = { Text("Templates") },
      text = {
        if (templates.isEmpty()) {
          Text("Nothing saved yet. Tap the bookmark under one of your messages to save it here.")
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
                  Icon(Icons.Outlined.Delete, contentDescription = "Delete this template")
                }
              }
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showTemplates = false }) { Text("Close") } },
    )
  }

  val deleting = chatToDelete
  if (deleting != null) {
    AlertDialog(
      onDismissRequest = { chatToDelete = null },
      title = { Text("Delete this chat?") },
      text = { Text("\"${deleting.title}\" will be removed from this phone. This cannot be undone.") },
      confirmButton = {
        TextButton(
          onClick = {
            vm.deleteChat(deleting.id)
            chatToDelete = null
          }
        ) {
          Text("Delete")
        }
      },
      dismissButton = { TextButton(onClick = { chatToDelete = null }) { Text("Cancel") } },
    )
  }

  if (confirmDeleteAll) {
    AlertDialog(
      onDismissRequest = { confirmDeleteAll = false },
      title = { Text("Delete all chats?") },
      text = { Text("Every saved chat will be removed from this phone. This cannot be undone.") },
      confirmButton = {
        TextButton(
          onClick = {
            vm.deleteAllChats()
            input = ""
            editingId = null
            confirmDeleteAll = false
          }
        ) {
          Text("Delete all")
        }
      },
      dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") } },
    )
  }

  val reporting = reportTarget
  if (reporting != null) {
    AlertDialog(
      onDismissRequest = { reportTarget = null },
      title = { Text("Report this answer?") },
      text = {
        Text(
          "This opens your email app with a message to our support team that contains this " +
            "question and answer. Nothing is sent until you press Send in your email app."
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
          Text("Open email")
        }
      },
      dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun EngineBanner(state: LlmEngine.State, onRetry: () -> Unit) {
  when (state) {
    is LlmEngine.State.Ready -> Unit
    is LlmEngine.State.Loading,
    is LlmEngine.State.NotLoaded ->
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(
          "Getting the AI model ready. This can take up to a minute the first time.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    is LlmEngine.State.Failed ->
      Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
      ) {
        Column(Modifier.padding(12.dp)) {
          Text(
            if (state.lowMemory) {
              "The phone does not have enough free memory to start the AI model. " +
                "Close other apps and try again."
            } else {
              "The AI model could not be started. (${state.detail.take(200)})"
            },
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          TextButton(onClick = onRetry) { Text("Try again") }
        }
      }
  }
}

@Composable
private fun EmptyChat(
  onAction: (QuickAction) -> Unit,
  onPhoto: () -> Unit,
  photosEnabled: Boolean,
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
      Icon(
        Icons.Outlined.AutoAwesome,
        contentDescription = null,
        modifier = Modifier.padding(14.dp).size(28.dp),
      )
    }
    Spacer(Modifier.size(16.dp))
    Text(
      "How can I help?",
      style = MaterialTheme.typography.headlineSmall,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.size(8.dp))
    Text(
      "Ask anything, or start with one of these. Everything stays on this phone.",
      textAlign = TextAlign.Center,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.size(20.dp))
    Column(
      modifier = Modifier.widthIn(max = 420.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StarterCard(
          Icons.Outlined.Email,
          "Write an email",
          "From a few notes",
          Modifier.weight(1f),
        ) { onAction(QuickAction.EMAIL) }
        StarterCard(
          Icons.Outlined.Summarize,
          "Summarise",
          "Long text made short",
          Modifier.weight(1f),
        ) { onAction(QuickAction.SUMMARISE) }
      }
      Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StarterCard(
          Icons.Outlined.Image,
          "Ask about a photo",
          "Describe it or read its text",
          Modifier.weight(1f),
          enabled = photosEnabled,
          onClick = onPhoto,
        )
        StarterCard(
          Icons.Outlined.Calculate,
          "Solve a maths problem",
          "Checked by a calculator",
          Modifier.weight(1f),
        ) { onAction(QuickAction.MATH) }
      }
    }
  }
}

/** One starting point on the empty chat screen. */
@Composable
private fun StarterCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  hint: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  OutlinedCard(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.fillMaxHeight(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.size(8.dp))
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(
        hint,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun UserBubble(
  message: ChatMessage,
  canEdit: Boolean,
  onEdit: () -> Unit,
  onSaveTemplate: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
    horizontalAlignment = Alignment.End,
  ) {
    val action = QuickAction.byId(message.action)
    if (action != null) {
      Text(
        Prompts.describe(action, message.options),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(end = 4.dp, bottom = 2.dp),
      )
    }
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      shape = RoundedCornerShape(18.dp),
    ) {
      SelectionContainer {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          AttachmentsInBubble(message.attachments)
          Text(message.text)
          if (!message.extra.isNullOrBlank()) {
            Text(
              "To say back: ${message.extra}",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(top = 6.dp),
            )
          }
        }
      }
    }
    Row {
      IconButton(onClick = onSaveTemplate) {
        Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Save as template")
      }
      if (canEdit) {
        IconButton(onClick = onEdit) {
          Icon(Icons.Outlined.Edit, contentDescription = "Edit this message and try again")
        }
      }
    }
  }
}

@Composable
private fun AssistantBubble(
  message: ChatMessage,
  canRegenerate: Boolean,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onRegenerate: () -> Unit,
  onReport: () -> Unit,
  onRate: (Int) -> Unit,
  speaking: Boolean,
  onSpeak: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(end = 16.dp)) {
    Surface(
      color =
        if (message.isError) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.surfaceVariant,
      contentColor =
        if (message.isError) MaterialTheme.colorScheme.onErrorContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
      shape = RoundedCornerShape(18.dp),
    ) {
      Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        for (line in message.calculations) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 6.dp),
          ) {
            Icon(
              Icons.Outlined.Calculate,
              contentDescription = "Worked out by the calculator",
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(line, style = MaterialTheme.typography.labelLarge)
          }
        }
        if (message.thought.isNotEmpty()) ReasoningSection(message.thought)
        SelectionContainer { AnswerContent(message.text) }
        if (message.stopped && !message.isError) {
          Text(
            "Stopped",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 6.dp),
          )
        }
      }
    }
    FlowRow {
      if (!message.isError) {
        IconButton(onClick = onCopy) {
          Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy answer")
        }
        IconButton(onClick = onShare) {
          Icon(Icons.Outlined.Share, contentDescription = "Share answer")
        }
        IconButton(onClick = onSpeak) {
          Icon(
            if (speaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = if (speaking) "Stop reading aloud" else "Read answer aloud",
          )
        }
      }
      if (!message.isError) {
        IconButton(onClick = { onRate(1) }) {
          Icon(
            if (message.rating == 1) Icons.Filled.ThumbUpFilled else Icons.Outlined.ThumbUp,
            contentDescription = "Good answer",
          )
        }
        IconButton(onClick = { onRate(-1) }) {
          Icon(
            if (message.rating == -1) Icons.Filled.ThumbDownFilled else Icons.Outlined.ThumbDown,
            contentDescription = "Bad answer",
          )
        }
      }
      if (canRegenerate) {
        IconButton(onClick = onRegenerate) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Answer again")
        }
      }
      if (!message.isError) {
        IconButton(onClick = onReport) {
          Icon(Icons.Outlined.Flag, contentDescription = "Report this answer")
        }
      }
    }
  }
}

@Composable
private fun StreamingBubble(text: String, thought: String) {
  Column(modifier = Modifier.fillMaxWidth().padding(end = 16.dp)) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant,
      contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      shape = RoundedCornerShape(18.dp),
    ) {
      Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        if (text.isEmpty()) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text(if (thought.isEmpty()) "Thinking…" else "Thinking it through…")
          }
          if (thought.isNotEmpty()) {
            Text(
              if (thought.length > LIVE_THOUGHT_CHARS) "…" + thought.takeLast(LIVE_THOUGHT_CHARS)
              else thought,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
              modifier = Modifier.padding(top = 8.dp),
            )
          }
        } else {
          if (thought.isNotEmpty()) ReasoningSection(thought)
          AnswerContent(text)
        }
      }
    }
  }
}

/** How much of the reasoning to show while it is still being written: the newest part. */
private const val LIVE_THOUGHT_CHARS = 320

/** The model's step-by-step reasoning ("Think harder"), folded away until tapped. */
@Composable
private fun ReasoningSection(thought: String) {
  var open by rememberSaveable { mutableStateOf(false) }
  Column(modifier = Modifier.padding(bottom = 8.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier.clip(RoundedCornerShape(8.dp))
          .clickable(onClickLabel = if (open) "Hide reasoning" else "Show reasoning") {
            open = !open
          }
          .padding(vertical = 4.dp, horizontal = 2.dp),
    ) {
      Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text(
        if (open) "Hide reasoning" else "Show reasoning",
        style = MaterialTheme.typography.labelLarge,
      )
      Icon(
        if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    }
    if (open) {
      SelectionContainer {
        Text(
          thought,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
          modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun HistoryDrawer(
  summaries: List<ChatSummary>,
  searchResults: List<ChatMatch>?,
  query: String,
  onQueryChange: (String) -> Unit,
  openChatId: String,
  onNewChat: () -> Unit,
  onOpen: (String) -> Unit,
  onDelete: (ChatSummary) -> Unit,
  onDeleteAll: () -> Unit,
  onOpenModel: () -> Unit,
  onOpenProfile: () -> Unit,
) {
  ModalDrawerSheet {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
      Text(
        "Chats",
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
      )
      if (summaries.isNotEmpty() || query.isNotEmpty()) {
        OutlinedTextField(
          value = query,
          onValueChange = onQueryChange,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
          placeholder = { Text("Search chats") },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          trailingIcon = {
            if (query.isNotEmpty()) {
              IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(24.dp),
        )
      }
      NavigationDrawerItem(
        label = { Text("New chat") },
        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
        selected = false,
        onClick = onNewChat,
      )
      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

      // Results of a deleted chat drop out straight away.
      val results = searchResults?.filter { r -> summaries.any { it.id == r.summary.id } }
      when {
        summaries.isEmpty() ->
          Text(
            "No saved chats yet. Chats are stored only on this phone.",
            modifier = Modifier.weight(1f).padding(12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        results != null && results.isEmpty() ->
          Text(
            "No chats contain \"${query.trim()}\".",
            modifier = Modifier.weight(1f).padding(12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        results != null ->
          LazyColumn(modifier = Modifier.weight(1f)) {
            items(results, key = { it.summary.id }) { match ->
              ChatRow(
                summary = match.summary,
                snippet = match.snippet,
                selected = match.summary.id == openChatId,
                onOpen = onOpen,
                onDelete = onDelete,
              )
            }
          }
        else ->
          LazyColumn(modifier = Modifier.weight(1f)) {
            groupedChats(summaries, openChatId, onOpen, onDelete)
          }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      NavigationDrawerItem(
        label = { Text("Settings and profile") },
        icon = { Icon(Icons.Outlined.Person, contentDescription = null) },
        selected = false,
        onClick = onOpenProfile,
      )
      NavigationDrawerItem(
        label = { Text("AI model") },
        icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
        selected = false,
        onClick = onOpenModel,
      )
      if (summaries.isNotEmpty()) {
        TextButton(onClick = onDeleteAll, modifier = Modifier.padding(bottom = 8.dp)) {
          Text("Delete all chats")
        }
      }
    }
  }
}

/** The saved chats under "Today", "Yesterday" and older headings. */
private fun LazyListScope.groupedChats(
  summaries: List<ChatSummary>,
  openChatId: String,
  onOpen: (String) -> Unit,
  onDelete: (ChatSummary) -> Unit,
) {
  val now = System.currentTimeMillis()
  summaries.groupBy { ChatSearch.group(it.updatedAt, now) }.forEach { (heading, chats) ->
    item(key = "heading-$heading") {
      Text(
        heading,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
      )
    }
    items(chats, key = { it.id }) { summary ->
      ChatRow(summary, null, summary.id == openChatId, onOpen, onDelete)
    }
  }
}

/** One saved chat in the history list, with the matching words under it during a search. */
@Composable
private fun ChatRow(
  summary: ChatSummary,
  snippet: String?,
  selected: Boolean,
  onOpen: (String) -> Unit,
  onDelete: (ChatSummary) -> Unit,
) {
  Surface(
    onClick = { onOpen(summary.id) },
    shape = RoundedCornerShape(24.dp),
    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
    contentColor =
      if (selected) MaterialTheme.colorScheme.onSecondaryContainer
      else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          summary.title,
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (snippet != null) {
          Text(
            snippet,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      IconButton(onClick = { onDelete(summary) }) {
        Icon(Icons.Outlined.Delete, contentDescription = "Delete this chat")
      }
    }
  }
}

@Composable
private fun PendingChip(att: Attachment, app: OfflineAiApp, onRemove: () -> Unit) {
  val thumb = remember(att.id) { if (att.isImage) app.attachments.thumbnail(att) else null }
  androidx.compose.material3.InputChip(
    selected = false,
    onClick = onRemove,
    label = { Text(att.name, maxLines = 1) },
    leadingIcon = {
      if (thumb != null) {
        androidx.compose.foundation.Image(
          bitmap = thumb.asImageBitmap(),
          contentDescription = null,
          modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)),
          contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
      } else {
        Icon(Icons.Outlined.Description, null)
      }
    },
    trailingIcon = {
      Icon(
        Icons.Filled.Close,
        contentDescription = "Remove ${att.name}",
        modifier = Modifier.size(18.dp),
      )
    },
  )
}

@Composable
private fun AttachmentsInBubble(list: List<Attachment>) {
  if (list.isEmpty()) return
  val app = LocalContext.current.applicationContext as OfflineAiApp
  for (att in list) {
    if (att.isImage) {
      val thumb = remember(att.id) { app.attachments.thumbnail(att) }
      if (thumb != null) {
        androidx.compose.foundation.Image(
          bitmap = thumb.asImageBitmap(),
          contentDescription = "Attached photo",
          modifier =
            Modifier.padding(bottom = 8.dp).size(180.dp).clip(RoundedCornerShape(12.dp)),
          contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
      }
    } else {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 6.dp),
      ) {
        Icon(
          Icons.Outlined.Description,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(att.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
      }
    }
  }
}
