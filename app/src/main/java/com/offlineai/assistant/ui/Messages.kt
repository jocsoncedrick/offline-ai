package com.offlineai.assistant.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.filled.ThumbDown as ThumbDownFilled
import androidx.compose.material.icons.filled.ThumbUp as ThumbUpFilled
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.chat.Attachment
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.FollowUp
import com.offlineai.assistant.chat.QuickOptions
import com.offlineai.assistant.chat.TranslateFollowUp
import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.web.WebSource
import com.offlineai.assistant.web.WebUse

/**
 * One of the person's own messages: a soft bubble on the right. Tapping or holding it opens
 * a small menu with Copy, Edit and Save as template, so no buttons sit under every message.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserMessage(
  message: ChatMessage,
  canEdit: Boolean,
  onCopy: () -> Unit,
  onEdit: () -> Unit,
  onSaveTemplate: () -> Unit,
) {
  var menu by remember { mutableStateOf(false) }
  Column(
    modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
    horizontalAlignment = Alignment.End,
  ) {
    val action = QuickAction.byId(message.action)
    if (action != null) {
      Text(
        Prompts.describe(action, message.options),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(end = 6.dp, bottom = 4.dp),
      )
    }
    Box {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(20.dp),
        modifier =
          Modifier.clip(RoundedCornerShape(20.dp))
            .combinedClickable(
              onClickLabel = "Message options",
              onClick = { menu = true },
              onLongClick = { menu = true },
            ),
      ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
          AttachmentsInMessage(message.attachments)
          if (message.text.isNotEmpty()) {
            Text(message.text, style = MaterialTheme.typography.bodyLarge)
          }
          if (!message.extra.isNullOrBlank()) {
            Text(
              "To say back: ${message.extra}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 6.dp),
            )
          }
        }
      }
      DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(
          text = { Text("Copy") },
          leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
          onClick = {
            menu = false
            onCopy()
          },
        )
        if (canEdit) {
          DropdownMenuItem(
            text = { Text("Edit and ask again") },
            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
            onClick = {
              menu = false
              onEdit()
            },
          )
        }
        DropdownMenuItem(
          text = { Text("Save as template") },
          leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, null) },
          onClick = {
            menu = false
            onSaveTemplate()
          },
        )
      }
    }
  }
}

/**
 * An answer: plain text on the page, no bubble, with a quiet row of small icons under it.
 * Less-used actions (read aloud, share, report) live in the ⋯ menu.
 */
@Composable
fun AssistantMessage(
  message: ChatMessage,
  canRegenerate: Boolean,
  speaking: Boolean,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onRegenerate: () -> Unit,
  onReport: () -> Unit,
  onRate: (Int) -> Unit,
  onSpeak: () -> Unit,
  /** Asks the AI to carry on with an answer that was stopped part-way. */
  onContinue: () -> Unit = {},
  /** Sends a follow-up such as "Make it shorter" about this (the newest) answer, as its prompt. */
  onFollowUp: (String) -> Unit = {},
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    for (line in message.calculations) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp),
      ) {
        Icon(
          Icons.Outlined.Calculate,
          contentDescription = "Worked out by the calculator",
          modifier = Modifier.size(16.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        Text(
          line,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (message.thought.isNotEmpty()) ReasoningSection(message.thought)

    if (message.isError) {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(16.dp),
      ) {
        Row(Modifier.padding(12.dp)) {
          Icon(
            Icons.Outlined.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(10.dp))
          Text(message.text, style = MaterialTheme.typography.bodyMedium)
        }
      }
    } else {
      SelectionContainer { AnswerContent(message.text) }
    }
    if (message.stopped && !message.isError) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Text(
          "Stopped",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Only the newest answer can be carried on, and only when nothing is being written.
        if (canRegenerate) {
          Spacer(Modifier.width(8.dp))
          TextButton(onClick = onContinue, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text("Continue", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
    if (message.sources.isNotEmpty()) SourcesRow(message.sources)
    val note = webNote(message.web)
    if (note != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 10.dp),
      ) {
        Icon(
          if (message.web == WebUse.OFFLINE || message.web == WebUse.FAILED) Icons.Outlined.CloudOff
          else Icons.Outlined.Language,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        Text(
          note,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    AnswerActions(
      message = message,
      canRegenerate = canRegenerate,
      speaking = speaking,
      onCopy = onCopy,
      onShare = onShare,
      onRegenerate = onRegenerate,
      onReport = onReport,
      onRate = onRate,
      onSpeak = onSpeak,
      onFollowUp = onFollowUp,
    )
  }
}

@Composable
private fun AnswerActions(
  message: ChatMessage,
  canRegenerate: Boolean,
  speaking: Boolean,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onRegenerate: () -> Unit,
  onReport: () -> Unit,
  onRate: (Int) -> Unit,
  onSpeak: () -> Unit,
  onFollowUp: (String) -> Unit,
) {
  var more by remember { mutableStateOf(false) }
  val context = LocalContext.current
  // The language last picked in Translate, so "Translate to …" offers the one they use.
  val translateTo =
    remember(message.text, more) {
      val last =
        context
          .getSharedPreferences("quick_options", android.content.Context.MODE_PRIVATE)
          .getString(QuickOptions.LANGUAGE, null)
      TranslateFollowUp.target(message.text, last)
    }
  val table = remember(message.text) { AnswerFormat.parse(message.text).filterIsInstance<AnswerBlock.Table>().firstOrNull() }
  // Small icons, packed close together, like a toolbar under the answer.
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
    Row(
      modifier = Modifier.padding(top = 2.dp).offset(x = (-10).dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (!message.isError) {
        SmallAction(Icons.Outlined.ContentCopy, "Copy answer", onCopy)
        SmallAction(
          if (message.rating == 1) Icons.Filled.ThumbUpFilled else Icons.Outlined.ThumbUp,
          "Good answer",
          { onRate(1) },
          highlighted = message.rating == 1,
        )
        SmallAction(
          if (message.rating == -1) Icons.Filled.ThumbDownFilled else Icons.Outlined.ThumbDown,
          "Bad answer",
          { onRate(-1) },
          highlighted = message.rating == -1,
        )
      }
      if (canRegenerate) SmallAction(Icons.Outlined.Refresh, "Answer again", onRegenerate)
      if (speaking) {
        SmallAction(Icons.Filled.StopCircle, "Stop reading aloud", onSpeak, highlighted = true)
      }
      if (!message.isError) {
        Box {
          SmallAction(Icons.Outlined.MoreHoriz, "More options", { more = true })
          DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
            // Follow-ups only make sense for the newest answer, when nothing is being written.
            if (canRegenerate) {
              for (f in FollowUp.entries) {
                DropdownMenuItem(
                  text = { Text(f.label) },
                  leadingIcon = {
                    Icon(
                      when (f) {
                        FollowUp.SHORTER -> Icons.AutoMirrored.Outlined.ShortText
                        FollowUp.SIMPLER -> Icons.Outlined.School
                        FollowUp.MORE_DETAIL -> Icons.Outlined.UnfoldMore
                      },
                      null,
                    )
                  },
                  onClick = {
                    more = false
                    onFollowUp(f.prompt)
                  },
                )
              }
              DropdownMenuItem(
                text = { Text(TranslateFollowUp.label(translateTo)) },
                leadingIcon = { Icon(Icons.Outlined.Translate, null) },
                onClick = {
                  more = false
                  onFollowUp(TranslateFollowUp.prompt(translateTo))
                },
              )
              HorizontalDivider()
            }
            DropdownMenuItem(
              text = { Text(if (speaking) "Stop reading aloud" else "Read aloud") },
              leadingIcon = { Icon(Icons.AutoMirrored.Outlined.VolumeUp, null) },
              onClick = {
                more = false
                onSpeak()
              },
            )
            DropdownMenuItem(
              text = { Text("Share") },
              leadingIcon = { Icon(Icons.Outlined.Share, null) },
              onClick = {
                more = false
                onShare()
              },
            )
            if (table != null) {
              DropdownMenuItem(
                text = { Text("Save table as Excel") },
                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                onClick = {
                  more = false
                  shareTable(context, table, excel = true)
                },
              )
              DropdownMenuItem(
                text = { Text("Save table as CSV") },
                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                onClick = {
                  more = false
                  shareTable(context, table, excel = false)
                },
              )
            }
            DropdownMenuItem(
              text = { Text("Report a problem") },
              leadingIcon = { Icon(Icons.Outlined.Flag, null) },
              onClick = {
                more = false
                onReport()
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SmallAction(
  icon: ImageVector,
  description: String,
  onClick: () -> Unit,
  highlighted: Boolean = false,
) {
  IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
    Icon(
      icon,
      contentDescription = description,
      modifier = Modifier.size(18.dp),
      tint =
        if (highlighted) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** The answer while it is still being written. [status] says what happens before it starts. */
@Composable
fun StreamingMessage(text: String, thought: String, status: String? = null) {
  Column(modifier = Modifier.fillMaxWidth()) {
    if (text.isEmpty()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (status != null) {
          Icon(
            Icons.Outlined.Language,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
        } else {
          PulsingDot()
        }
        Spacer(Modifier.width(10.dp))
        Text(
          status ?: if (thought.isEmpty()) "Thinking…" else "Thinking it through…",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (thought.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.background,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        ) {
          Text(
            if (thought.length > LIVE_THOUGHT_CHARS) "…" + thought.takeLast(LIVE_THOUGHT_CHARS)
            else thought,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    } else {
      if (thought.isNotEmpty()) ReasoningSection(thought)
      AnswerContent(text)
    }
  }
}

/** The web pages an answer used, as small numbered links that open in the browser. */
@Composable
private fun SourcesRow(sources: List<WebSource>) {
  val context = LocalContext.current
  FlowRow(
    modifier = Modifier.padding(top = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    sources.forEachIndexed { i, source ->
      Surface(
        onClick = { openLink(context, source.url) },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.semantics { contentDescription = "Source ${i + 1}: ${source.title}" },
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
        ) {
          Text(
            "${i + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(Modifier.width(6.dp))
          Text(
            source.site,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
      }
    }
  }
}

/** Opens a web page in the browser. Only ordinary web addresses are opened. */
private fun openLink(context: android.content.Context, url: String) {
  val uri = android.net.Uri.parse(url)
  if (uri.scheme != "https" && uri.scheme != "http") return
  try {
    context.startActivity(
      android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )
  } catch (e: android.content.ActivityNotFoundException) {
    // No browser on the phone: nothing to open it with.
  }
}

/** Why an answer that needed the web was written without it. */
private fun webNote(use: String): String? =
  when (use) {
    WebUse.OFFLINE -> "Offline, so this comes from what the AI already knows."
    WebUse.DECLINED -> "Not searched, to save mobile data. This comes from what the AI already knows."
    WebUse.FAILED -> "The web couldn't be reached, so this comes from what the AI already knows."
    WebUse.NOTHING -> "The web search found nothing useful, so this comes from what the AI already knows."
    else -> null
  }

/** How much of the reasoning to show while it is still being written: the newest part. */
private const val LIVE_THOUGHT_CHARS = 320

/** A soft, slowly pulsing dot that shows the AI is working. */
@Composable
private fun PulsingDot() {
  val pulse = rememberInfiniteTransition(label = "pulse")
  val alpha by
    pulse.animateFloat(
      initialValue = 0.25f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
      label = "alpha",
    )
  Box(
    Modifier.size(12.dp)
      .alpha(alpha)
      .background(MaterialTheme.colorScheme.primary, CircleShape)
  )
}

/** The model's step-by-step reasoning ("Think harder"), folded away in a quiet box. */
@Composable
private fun ReasoningSection(thought: String) {
  var open by rememberSaveable { mutableStateOf(false) }
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
  ) {
    Column {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClickLabel = if (open) "Hide reasoning" else "Show reasoning") {
              open = !open
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
      ) {
        Icon(
          Icons.Outlined.Lightbulb,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
          "Reasoning",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        Icon(
          if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (open) {
        SelectionContainer {
          Text(
            thought,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
          )
        }
      }
    }
  }
}

/** Photos and files sent with a message. */
@Composable
private fun AttachmentsInMessage(list: List<Attachment>) {
  if (list.isEmpty()) return
  val context = LocalContext.current
  for (att in list) {
    if (att.isImage) {
      val thumb =
        remember(att.id) { (context.applicationContext as OfflineAiApp).attachments.thumbnail(att) }
      if (thumb != null) {
        Image(
          bitmap = thumb.asImageBitmap(),
          contentDescription = "Attached photo",
          modifier = Modifier.padding(bottom = 8.dp).size(180.dp).clip(RoundedCornerShape(14.dp)),
          contentScale = ContentScale.Crop,
        )
      }
    } else {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 6.dp),
      ) {
        Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(att.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
      }
    }
  }
}

/** Shown above the chat while the model loads, or when it could not start. */
@Composable
fun EngineBanner(state: LlmEngine.State, onRetry: () -> Unit, onRedownload: () -> Unit = {}) {
  when (state) {
    is LlmEngine.State.Ready -> Unit
    is LlmEngine.State.Loading,
    is LlmEngine.State.NotLoaded ->
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(
          "Getting the AI model ready. This can take up to a minute the first time.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    is LlmEngine.State.Failed -> {
      var showDetail by remember(state) { mutableStateOf(false) }
      var confirmRedownload by remember(state) { mutableStateOf(false) }
      if (confirmRedownload) {
        AlertDialog(
          onDismissRequest = { confirmRedownload = false },
          title = { Text("Download the AI model again?") },
          text = {
            Text(
              "The damaged file is deleted first, then the app offers the download again. " +
                "It is a large download, so Wi-Fi is best."
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                confirmRedownload = false
                onRedownload()
              }
            ) {
              Text("Delete and download")
            }
          },
          dismissButton = { TextButton(onClick = { confirmRedownload = false }) { Text("Cancel") } },
        )
      }
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
      ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
          Text(engineProblem(state), style = MaterialTheme.typography.bodyMedium)
          if (showDetail) {
            Text(
              state.detail.take(300),
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(top = 6.dp, end = 8.dp),
            )
          }
          Row(
            modifier = Modifier.align(Alignment.End),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (!state.lowMemory && !showDetail) {
              TextButton(onClick = { showDetail = true }) { Text("Details") }
            }
            if (state.damaged) {
              TextButton(onClick = { confirmRedownload = true }) { Text("Download again") }
            } else {
              TextButton(onClick = onRetry) { Text("Try again") }
            }
          }
        }
      }
    }
  }
}

/** What went wrong when the model would not start, in plain words. */
fun engineProblem(state: LlmEngine.State.Failed): String =
  when {
    state.lowMemory ->
      "The phone does not have enough free memory to start the AI model. " +
        "Close other apps and try again."
    state.detail == "The model file is missing." ->
      "The AI model file is missing from the phone. Download it again to fix this."
    state.damaged ->
      "The AI model file looks damaged or incomplete, perhaps because its download was cut off. " +
        "Download it again to fix this."
    else ->
      "The AI model could not be started. Try again, and restart the phone if it keeps happening."
  }

/** A gentle suggestion to start over when a chat gets long. */
@Composable
fun LongChatNotice(onNewChat: () -> Unit, onDismiss: () -> Unit) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
  ) {
    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
      Text(
        "This chat is getting long. A new chat keeps answers quick and accurate.",
        style = MaterialTheme.typography.bodyMedium,
      )
      Row(
        modifier = Modifier.align(Alignment.End),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        TextButton(onClick = onDismiss) { Text("Not now") }
        TextButton(onClick = onNewChat) { Text("New chat") }
      }
    }
  }
}

/** "Today", "Yesterday" or a date, centred above the first message of each day in a chat. */
@Composable
fun DayHeading(text: String) {
  Text(
    text,
    modifier = Modifier.fillMaxWidth().semantics { heading() },
    textAlign = TextAlign.Center,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}
