package com.offlineai.assistant.ui

import androidx.compose.ui.text.style.TextDirection
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Speed
import com.offlineai.assistant.chat.AnswerEnding
import com.offlineai.assistant.chat.AnswerSpeed as AnswerSpeedText
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.filled.ThumbDown as ThumbDownFilled
import androidx.compose.material.icons.filled.ThumbUp as ThumbUpFilled
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
        describeQuickAction(action, message.options),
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
              onClickLabel = stringResource(R.string.message_options),
              onClick = { menu = true },
              onLongClick = { menu = true },
            ),
      ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
          AttachmentsInMessage(message.attachments)
          if (message.text.isNotEmpty()) {
            Text(message.text, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
          }
          if (!message.extra.isNullOrBlank()) {
            Text(
              stringResource(R.string.to_say_back, message.extra.orEmpty()),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 6.dp),
            )
          }
        }
      }
      AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.copy)) },
          leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
          onClick = {
            menu = false
            onCopy()
          },
        )
        if (canEdit) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.edit_ask_again)) },
            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
            onClick = {
              menu = false
              onEdit()
            },
          )
        }
        DropdownMenuItem(
          text = { Text(stringResource(R.string.save_as_template)) },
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
  onToggleSaved: () -> Unit = {},
  onSpeak: () -> Unit,
  /** Asks the AI to carry on with an answer that was stopped part-way. */
  onContinue: () -> Unit = {},
  /** Sends a follow-up such as "Make it shorter" about this (the newest) answer, as its prompt. */
  onFollowUp: (String) -> Unit = {},
  /** Shares the answer drawn as a picture, with its question. */
  onSharePicture: () -> Unit = {},
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    for (line in message.calculations) CalculatorLine(line)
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
    val endNote =
      when {
        message.isError -> null
        message.stopped -> R.string.stopped
        message.ending == AnswerEnding.NO_ROOM -> R.string.ran_out_of_room
        message.ending == AnswerEnding.REPEATED -> R.string.stopped_repeating
        else -> null
      }
    if (endNote != null) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Text(
          stringResource(endNote),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f, fill = false),
        )
        // Only the newest answer can be carried on, and only when nothing is being written.
        // One that repeated itself would only go on repeating.
        if (canRegenerate && message.ending != AnswerEnding.REPEATED) {
          Spacer(Modifier.width(8.dp))
          TextButton(onClick = onContinue, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(stringResource(R.string.continue_answer), style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
    if (message.sources.isNotEmpty()) SourcesRow(message.sources)
    if (message.events.isNotEmpty()) EventButtons(message.events)
    if (message.clocks.isNotEmpty()) ClockButtons(message.clocks)
    if (message.places.isNotEmpty()) MapButtons(message.places)
    val corrected = androidx.compose.runtime.remember(message.text) { com.offlineai.assistant.chat.CorrectedText.of(message.text) }
    if (corrected != null) CopyCorrectedButton(corrected)
    message.email?.let { EmailButton(it) }
    message.textMessage?.let { MessageButton(it) }
    val note = webNote(message.web)?.let { stringResource(it) }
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
      onSharePicture = onSharePicture,
      onRegenerate = onRegenerate,
      onReport = onReport,
      onRate = onRate,
      onToggleSaved = onToggleSaved,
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
  onSharePicture: () -> Unit,
  onRegenerate: () -> Unit,
  onReport: () -> Unit,
  onRate: (Int) -> Unit,
  onToggleSaved: () -> Unit = {},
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
        SmallAction(Icons.Outlined.ContentCopy, stringResource(R.string.copy_answer), onCopy)
        SmallAction(
          if (message.rating == 1) Icons.Filled.ThumbUpFilled else Icons.Outlined.ThumbUp,
          stringResource(R.string.good_answer),
          { onRate(1) },
          highlighted = message.rating == 1,
        )
        SmallAction(
          if (message.rating == -1) Icons.Filled.ThumbDownFilled else Icons.Outlined.ThumbDown,
          stringResource(R.string.bad_answer),
          { onRate(-1) },
          highlighted = message.rating == -1,
        )
      }
      if (canRegenerate) SmallAction(Icons.Outlined.Refresh, stringResource(R.string.answer_again), onRegenerate)
      if (speaking) {
        SmallAction(Icons.Filled.StopCircle, stringResource(R.string.stop_reading), onSpeak, highlighted = true)
      }
      if (!message.isError) {
        Box {
          SmallAction(Icons.Outlined.MoreHoriz, stringResource(R.string.more_options), { more = true })
          AppMenu(expanded = more, onDismissRequest = { more = false }) {
            // Follow-ups only make sense for the newest answer, when nothing is being written.
            if (canRegenerate) {
              for (f in FollowUp.entries) {
                DropdownMenuItem(
                  text = { Text(stringResource(f.labelRes())) },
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
                    onFollowUp(f.promptFor(message.text))
                  },
                )
              }
              DropdownMenuItem(
                text = { Text(stringResource(R.string.translate_to, languageName(translateTo))) },
                leadingIcon = { Icon(Icons.Outlined.Translate, null) },
                onClick = {
                  more = false
                  onFollowUp(TranslateFollowUp.prompt(translateTo))
                },
              )
              HorizontalDivider()
            }
            DropdownMenuItem(
              text = { Text(stringResource(if (speaking) R.string.stop_reading else R.string.read_out)) },
              leadingIcon = { Icon(Icons.AutoMirrored.Outlined.VolumeUp, null) },
              onClick = {
                more = false
                onSpeak()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(if (message.saved) R.string.unsave_answer else R.string.save_answer)) },
              leadingIcon = {
                Icon(if (message.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, null)
              },
              onClick = {
                more = false
                onToggleSaved()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.share)) },
              leadingIcon = { Icon(Icons.Outlined.Share, null) },
              onClick = {
                more = false
                onShare()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.share_as_picture)) },
              leadingIcon = { Icon(Icons.Outlined.Image, null) },
              onClick = {
                more = false
                onSharePicture()
              },
            )
            if (table != null) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.save_excel)) },
                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                onClick = {
                  more = false
                  shareTable(context, table, excel = true)
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.save_csv)) },
                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                onClick = {
                  more = false
                  shareTable(context, table, excel = false)
                },
              )
            }
            message.speed?.let { speed ->
              HorizontalDivider()
              DropdownMenuItem(
                text = {
                  Column {
                    Text(
                      stringResource(R.string.answer_took, AnswerSpeedText.number(speed.seconds)),
                      style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                      if (speed.wordsPerSecond > 0)
                        stringResource(
                          R.string.answer_speed_detail,
                          AnswerSpeedText.number(speed.firstWordsSeconds),
                          AnswerSpeedText.number(speed.wordsPerSecond),
                        )
                      else stringResource(R.string.answer_first_words, AnswerSpeedText.number(speed.firstWordsSeconds)),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                },
                leadingIcon = { Icon(Icons.Outlined.Speed, null) },
                enabled = false,
                onClick = {},
              )
            }
            DropdownMenuItem(
              text = { Text(stringResource(R.string.report_problem)) },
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
fun StreamingMessage(text: String, thought: String, status: String? = null, sum: String? = null) {
  Column(modifier = Modifier.fillMaxWidth()) {
    if (sum != null) CalculatorLine(sum)
    if (text.isEmpty()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        PulsingDot()
        Spacer(Modifier.width(10.dp))
        Text(
          status ?: stringResource(if (thought.isEmpty()) R.string.thinking else R.string.thinking_through),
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
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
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

/** A sum the calculator worked out, above the answer it belongs to. */
@Composable
private fun CalculatorLine(line: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(bottom = 8.dp),
  ) {
    Icon(
      Icons.Outlined.Calculate,
      contentDescription = stringResource(R.string.by_calculator),
      modifier = Modifier.size(16.dp),
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(6.dp))
    Text(
      line,
      // Sums read left to right ("3 + 2 = 5") even when the app is in Arabic.
      style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
      val described = stringResource(R.string.source_n, (i + 1).toString(), source.title)
      Surface(
        onClick = { openLink(context, source.url) },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.semantics { contentDescription = described },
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
private fun webNote(use: String): Int? =
  when (use) {
    WebUse.OFFLINE -> R.string.web_offline
    WebUse.DECLINED -> R.string.web_declined
    WebUse.FAILED -> R.string.web_failed
    WebUse.NOTHING -> R.string.web_nothing
    WebUse.LINK_FAILED -> R.string.link_failed
    WebUse.LINK_OFF -> R.string.link_off
    WebUse.SAVED_RATES -> R.string.web_saved_rates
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
            .clickable(onClickLabel = stringResource(if (open) R.string.hide_reasoning else R.string.show_reasoning)) {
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
          stringResource(R.string.reasoning),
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
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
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
          contentDescription = stringResource(R.string.attached_photo),
          modifier = Modifier.padding(bottom = 8.dp).size(180.dp).clip(RoundedCornerShape(14.dp)),
          contentScale = ContentScale.Crop,
        )
      }
    } else {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 6.dp),
      ) {
        val audioLabel = stringResource(R.string.attached_recording)
        Icon(
          if (att.isAudio) Icons.Outlined.AudioFile else Icons.Outlined.Description,
          contentDescription = if (att.isAudio) audioLabel else null,
          modifier = Modifier.size(18.dp),
        )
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
          stringResource(R.string.getting_ready),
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
          title = { Text(stringResource(R.string.redownload_title)) },
          text = {
            Text(
              stringResource(R.string.redownload_text)
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                confirmRedownload = false
                onRedownload()
              }
            ) {
              Text(stringResource(R.string.delete_and_download))
            }
          },
          dismissButton = { TextButton(onClick = { confirmRedownload = false }) { Text(stringResource(R.string.cancel)) } },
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
              NoticeButton(R.string.details, { showDetail = true })
            }
            if (state.damaged) {
              NoticeButton(R.string.download_again, { confirmRedownload = true })
            } else {
              NoticeButton(R.string.try_again, onRetry)
            }
          }
        }
      }
    }
  }
}

/** What went wrong when the model would not start, in plain words. */
@Composable
fun engineProblem(state: LlmEngine.State.Failed): String = stringResource(engineProblemRes(state))

/** Which plain-words explanation fits a model that would not start. */
fun engineProblemRes(state: LlmEngine.State.Failed): Int =
  when {
    state.lowMemory -> R.string.problem_memory
    state.detail == "The model file is missing." -> R.string.problem_missing
    state.damaged -> R.string.problem_damaged
    else -> R.string.problem_other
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
        stringResource(R.string.long_chat),
        style = MaterialTheme.typography.bodyMedium,
      )
      Row(
        modifier = Modifier.align(Alignment.End),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.not_now)) }
        TextButton(onClick = onNewChat) { Text(stringResource(R.string.new_chat)) }
      }
    }
  }
}

/** A button on a coloured notice, in the colour of the notice's own words. */
@Composable
fun NoticeButton(label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
  TextButton(
    onClick = onClick,
    modifier = modifier,
    colors =
      androidx.compose.material3.ButtonDefaults.textButtonColors(
        contentColor = androidx.compose.material3.LocalContentColor.current
      ),
  ) {
    Text(stringResource(label))
  }
}

/** Says the phone is hot, so slower answers are not a surprise. [critical] is for a phone close to closing apps. */
@Composable
fun HotPhoneNotice(critical: Boolean, onDismiss: () -> Unit) {
  PhoneNotice(stringResource(if (critical) R.string.phone_too_hot else R.string.phone_hot), onDismiss, urgent = critical)
}

/** A warning about the phone itself, such as heat or a low battery, with a Got it button. */
@Composable
fun PhoneNotice(text: String, onDismiss: () -> Unit, urgent: Boolean = false) {
  Surface(
    color = if (urgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
  ) {
    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
      Text(text, style = MaterialTheme.typography.bodyMedium)
      NoticeButton(R.string.got_it, onDismiss, Modifier.align(Alignment.End))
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

/**
 * One button for each event the AI suggested. A tap opens the phone's calendar app with the
 * event filled in; the person saves it there.
 */
@Composable
fun EventButtons(events: List<com.offlineai.assistant.chat.CalendarEvent>) {
  val context = androidx.compose.ui.platform.LocalContext.current
  // LocalConfiguration, so the times are written again if the phone's language changes.
  val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
  Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for (event in events) {
      val time = remember(event, locale) { event.whenText(locale) }
      val label = stringResource(R.string.add_to_calendar_named, event.title, time)
      OutlinedButton(
        onClick = {
          try {
            context.startActivity(event.insertIntent())
          } catch (e: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, context.getString(R.string.no_calendar_app), android.widget.Toast.LENGTH_LONG).show()
          }
        },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier.semantics { contentDescription = label },
      ) {
        Icon(Icons.Outlined.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column {
          Text(event.title, style = MaterialTheme.typography.labelLarge)
          Text(
            time,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}


/** A button for each timer or alarm the AI suggested, opening the clock app with it filled in. */
@Composable
fun ClockButtons(clocks: List<com.offlineai.assistant.chat.ClockAction>) {
  val context = androidx.compose.ui.platform.LocalContext.current
  Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for (clock in clocks) {
      val time = clock.timeText()
      val title =
        if (clock.isTimer) stringResource(R.string.start_timer_for, time)
        else stringResource(R.string.set_alarm_for, time)
      val label = if (clock.label.isBlank()) title else "$title, ${clock.label}"
      OutlinedButton(
        onClick = {
          try {
            context.startActivity(clock.intent())
          } catch (e: Exception) {
            android.widget.Toast.makeText(context, context.getString(R.string.no_clock_app), android.widget.Toast.LENGTH_LONG).show()
          }
        },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier.semantics { contentDescription = label },
      ) {
        Icon(
          if (clock.isTimer) Icons.Outlined.Timer else Icons.Outlined.Alarm,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column {
          Text(title, style = MaterialTheme.typography.labelLarge)
          if (clock.label.isNotBlank()) {
            Text(
              clock.label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

/** A button for each place the AI suggested, opening the phone's maps app there. */
@Composable
fun MapButtons(places: List<com.offlineai.assistant.chat.MapPlace>) {
  val context = androidx.compose.ui.platform.LocalContext.current
  Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for (place in places) {
      val label = stringResource(R.string.open_in_maps_named, place.title)
      OutlinedButton(
        onClick = {
          try {
            context.startActivity(place.intent())
          } catch (e: Exception) {
            android.widget.Toast.makeText(context, context.getString(R.string.no_maps_app), android.widget.Toast.LENGTH_LONG).show()
          }
        },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier.semantics { contentDescription = label },
      ) {
        Icon(Icons.Outlined.Map, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column {
          Text(place.title, style = MaterialTheme.typography.labelLarge)
          Text(
            stringResource(R.string.open_in_maps),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/** Opens the phone's email app with the email the AI wrote, for the person to check and send. */
@Composable
fun EmailButton(draft: com.offlineai.assistant.chat.EmailDraft) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val label = stringResource(R.string.open_in_email_app)
  OutlinedButton(
    onClick = {
      try {
        context.startActivity(draft.intent { plainAnswer(it) })
      } catch (e: Exception) {
        android.widget.Toast.makeText(context, context.getString(R.string.no_mail_app_found), android.widget.Toast.LENGTH_LONG).show()
      }
    },
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = label },
  ) {
    Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Column {
      Text(label, style = MaterialTheme.typography.labelLarge)
      Text(
        if (draft.to.isNotEmpty()) stringResource(R.string.email_to, draft.to.joinToString(", "))
        else if (draft.subject.isNotBlank()) draft.subject
        else stringResource(R.string.email_you_send),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
      )
    }
  }
}

/** Copies just the corrected text of a grammar fix, without the list of changes. */
@Composable
fun CopyCorrectedButton(text: String) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val label = stringResource(R.string.copy_corrected_text)
  OutlinedButton(
    onClick = {
      copyToClipboard(context, plainAnswer(text))
      android.widget.Toast.makeText(context, context.getString(R.string.copied), android.widget.Toast.LENGTH_SHORT).show()
    },
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = label },
  ) {
    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(label, style = MaterialTheme.typography.labelLarge)
  }
}

/** Hands a message the AI wrote to WhatsApp, or to any app, for the person to send. */
@Composable
fun MessageButton(draft: com.offlineai.assistant.chat.MessageDraft) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val app = androidx.compose.runtime.remember(draft) { draft.whatsApp(context) }
  val label = stringResource(if (app != null) R.string.send_in_whatsapp else R.string.send_as_message)
  OutlinedButton(
    onClick = {
      try {
        context.startActivity(draft.intent(app) { plainAnswer(it) })
      } catch (e: Exception) {
        try {
          context.startActivity(draft.intent(null) { plainAnswer(it) })
        } catch (e2: Exception) {
          android.widget.Toast.makeText(context, context.getString(R.string.no_app_for_link), android.widget.Toast.LENGTH_LONG).show()
        }
      }
    },
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = label },
  ) {
    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Column {
      Text(label, style = MaterialTheme.typography.labelLarge)
      Text(
        stringResource(R.string.you_pick_who),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** The emergency numbers, shown under an urgent question straight away. Each opens the dialer. */
@Composable
fun EmergencyCard(lines: List<com.offlineai.assistant.chat.Emergency.Line>) {
  if (lines.isEmpty()) return
  val context = androidx.compose.ui.platform.LocalContext.current
  androidx.compose.material3.Surface(
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(stringResource(R.string.sos_title), style = MaterialTheme.typography.titleSmall)
      Spacer(Modifier.height(10.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        for (line in lines) {
          val label = stringResource(line.label)
          val spoken = stringResource(R.string.sos_call, line.number, label)
          androidx.compose.material3.Button(
            onClick = {
              try {
                context.startActivity(com.offlineai.assistant.chat.Emergency.dial(line.number))
              } catch (e: Exception) {
                android.widget.Toast.makeText(context, line.number, android.widget.Toast.LENGTH_LONG).show()
              }
            },
            colors =
              androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
              ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.semantics { contentDescription = spoken },
          ) {
            Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column {
              Text(
                line.number,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
              )
              Text(label, style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
      Spacer(Modifier.height(8.dp))
      Text(stringResource(R.string.sos_detail), style = MaterialTheme.typography.labelSmall)
    }
  }
}
