package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.OfflineAiApp
import com.offlineai.assistant.chat.Attachment

/**
 * The message box: one rounded card with the text on top and a row of controls under it.
 * The + opens photos, files, quick actions and Think harder; the round button sends.
 */
@Composable
fun Composer(
  input: String,
  onInput: (String) -> Unit,
  placeholder: String,
  pending: List<Attachment>,
  onRemovePending: (Attachment) -> Unit,
  thinkHarder: Boolean,
  onThinkHarderOff: () -> Unit,
  webSearch: Boolean,
  onWebSearch: () -> Unit,
  answering: Boolean,
  canSend: Boolean,
  showMic: Boolean,
  listening: Boolean,
  onMic: () -> Unit,
  onPlus: () -> Unit,
  onSend: () -> Unit,
  onStop: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
    shape = RoundedCornerShape(26.dp),
    color = MaterialTheme.colorScheme.raised,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = 3.dp,
  ) {
    Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
      if (pending.isNotEmpty()) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(bottom = 4.dp),
        ) {
          items(pending, key = { it.id }) { att -> PendingAttachment(att) { onRemovePending(att) } }
        }
      }

      BasicTextField(
        value = input,
        onValueChange = onInput,
        modifier =
          Modifier.fillMaxWidth()
            .testTag(MESSAGE_BOX_TAG)
            .heightIn(min = 40.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            // On a physical keyboard, Enter sends and Shift+Enter starts a new line.
            .onPreviewKeyEvent { event ->
              val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
              if (!enter || event.isShiftPressed) return@onPreviewKeyEvent false
              if (event.type == KeyEventType.KeyDown && canSend && !answering) onSend()
              true
            },
        textStyle =
          MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            // Arabic is typed from the right, also when the app is in English.
            textDirection = if (input.isEmpty()) TextDirection.Unspecified else TextDirection.Content,
          ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        // The keyboard's Enter key sends the message, like the send button.
        keyboardOptions =
          KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (canSend && !answering) onSend() }),
        maxLines = 7,
        decorationBox = { field ->
          Box {
            if (input.isEmpty()) {
              Text(
                placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            field()
          }
        },
      )

      Row(verticalAlignment = Alignment.CenterVertically) {
        // This side gives way on a narrow screen, so Send always keeps its round shape.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onPlus,
            enabled = !answering,
            modifier = Modifier.size(40.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.raised,
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.size(34.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  Icons.Filled.Add,
                  contentDescription = stringResource(R.string.add_more),
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
          GlobeButton(on = webSearch, enabled = !answering, onClick = onWebSearch)
          if (thinkHarder) {
            Spacer(Modifier.size(4.dp))
            ThinkHarderPill(onOff = onThinkHarderOff, enabled = !answering, modifier = Modifier.weight(1f, fill = false))
          }
        }
        Spacer(Modifier.size(4.dp))
        if (showMic) {
          IconButton(onClick = onMic, modifier = Modifier.size(40.dp)) {
            Icon(
              if (listening) Icons.Filled.Mic else Icons.Outlined.MicNone,
              contentDescription = stringResource(if (listening) R.string.stop_listening else R.string.speak_message),
              tint =
                if (listening) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.size(4.dp))
        }
        if (answering) {
          FilledIconButton(onClick = onStop, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.stop_answering), modifier = Modifier.size(18.dp))
          }
        } else {
          FilledIconButton(
            onClick = onSend,
            enabled = canSend,
            modifier = Modifier.size(36.dp),
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                disabledContentColor = MaterialTheme.colorScheme.outline,
              ),
          ) {
            Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.send), modifier = Modifier.size(20.dp))
          }
        }
      }
    }
  }
}

/** The globe: when it is lit, every message is looked up on the web while online. */
@Composable
private fun GlobeButton(on: Boolean, enabled: Boolean, onClick: () -> Unit) {
  val state = stringResource(if (on) R.string.on else R.string.off)
  IconButton(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.size(40.dp).semantics { stateDescription = state },
  ) {
    Surface(
      shape = CircleShape,
      color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.raised,
      contentColor =
        if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
      border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.size(34.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          Icons.Outlined.Language,
          contentDescription = stringResource(R.string.search_every_message),
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

/** Shows that Think harder is on; tapping it switches it off. */
@Composable
private fun ThinkHarderPill(onOff: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
  Surface(
    onClick = onOff,
    modifier = modifier,
    enabled = enabled,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    ) {
      Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.size(4.dp))
      Text(
        stringResource(R.string.think_harder),
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      Spacer(Modifier.size(4.dp))
      Icon(
        Icons.Filled.Close,
        contentDescription = stringResource(R.string.think_harder_off),
        modifier = Modifier.size(14.dp),
      )
    }
  }
}

/** A photo or file waiting to be sent, with a small button to remove it. */
@Composable
private fun PendingAttachment(att: Attachment, onRemove: () -> Unit) {
  val app = LocalContext.current.applicationContext as OfflineAiApp
  val thumb = remember(att.id) { if (att.isImage) app.attachments.thumbnail(att) else null }
  Box {
    if (thumb != null) {
      Image(
        bitmap = thumb.asImageBitmap(),
        contentDescription = stringResource(R.string.photo_to_send),
        modifier = Modifier.padding(top = 6.dp, end = 6.dp).size(60.dp).clip(RoundedCornerShape(12.dp)),
        contentScale = ContentScale.Crop,
      )
    } else {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.padding(top = 6.dp, end = 6.dp).heightIn(min = 60.dp).widthIn(max = 200.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Icon(
            if (att.isAudio) Icons.Outlined.AudioFile else Icons.Outlined.Description,
            contentDescription =
              if (att.isAudio) stringResource(R.string.recording_to_send) else null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.size(8.dp))
          Text(
            att.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
    Surface(
      onClick = onRemove,
      shape = CircleShape,
      color = MaterialTheme.colorScheme.inverseSurface,
      contentColor = MaterialTheme.colorScheme.inverseOnSurface,
      modifier = Modifier.align(Alignment.TopEnd).size(22.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove_named, att.name), modifier = Modifier.size(14.dp))
      }
    }
  }
}

/** Lets tests find the message box among other text fields, such as the chat search. */
const val MESSAGE_BOX_TAG = "message_box"
