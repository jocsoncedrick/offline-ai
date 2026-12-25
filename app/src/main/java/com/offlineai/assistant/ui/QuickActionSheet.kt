package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.chat.QuickOptions

/**
 * The panel that slides up for a quick action. The person pastes or types their
 * text, picks any options (tone, length, language) and presses the button.
 *
 * @param editing when set, the panel is pre-filled from that earlier message.
 */
@Composable
fun QuickActionSheet(
  action: QuickAction,
  editing: ChatMessage?,
  defaultTone: String = QuickOptions.TONE_FORMAL,
  initialText: String = "",
  onDismiss: () -> Unit,
  onSubmit: (text: String, options: Map<String, String>, extra: String?) -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var text by remember { mutableStateOf(editing?.text ?: initialText) }
  var extra by remember { mutableStateOf(editing?.extra.orEmpty()) }
  var tone by remember {
    mutableStateOf(editing?.options?.get(QuickOptions.TONE) ?: defaultTone)
  }
  var length by remember {
    mutableStateOf(editing?.options?.get(QuickOptions.LENGTH) ?: QuickOptions.LENGTH_SHORT)
  }
  // The last language, summary kind, rewrite style and grammar choice are offered again next time.
  val lastChoices = remember { context.getSharedPreferences("quick_options", android.content.Context.MODE_PRIVATE) }
  fun last(key: String, fallback: String): String =
    lastChoices.getString(key, null)?.takeIf { QuickOptions.isValid(key, it) } ?: fallback
  var language by remember {
    mutableStateOf(
      editing?.options?.get(QuickOptions.LANGUAGE) ?: last(QuickOptions.LANGUAGE, QuickOptions.DEFAULT_LANGUAGE)
    )
  }
  var summary by remember {
    mutableStateOf(
      editing?.options?.get(QuickOptions.SUMMARY) ?: last(QuickOptions.SUMMARY, QuickOptions.SUMMARY_POINTS)
    )
  }
  var grammarChanges by remember {
    mutableStateOf(
      editing?.options?.get(QuickOptions.GRAMMAR_CHANGES)
        ?: last(QuickOptions.GRAMMAR_CHANGES, QuickOptions.GRAMMAR_CHANGES_NONE)
    )
  }
  var rewriteStyle by remember {
    mutableStateOf(
      editing?.options?.get(QuickOptions.REWRITE_STYLE)
        ?: last(QuickOptions.REWRITE_STYLE, QuickOptions.REWRITE_CLEARER)
    )
  }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(stringResource(action.labelRes()), style = MaterialTheme.typography.headlineSmall)

      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(stringResource(action.hintRes())) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        maxLines = 8,
        shape = FieldShape,
        colors = fieldColors(MaterialTheme.colorScheme.raised),
        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(
          onClick = {
            val pasted = readClipboard(context)
            if (pasted.isNotEmpty()) text = if (text.isBlank()) pasted else text + "\n" + pasted
          }
        ) {
          Text(stringResource(R.string.paste))
        }
        if (text.isNotEmpty()) TextButton(onClick = { text = "" }) { Text(stringResource(R.string.clear)) }
      }

      val extraHint = action.extraHintRes()?.let { stringResource(it) }
      if (extraHint != null) {
        OutlinedTextField(
          value = extra,
          onValueChange = { extra = it },
          label = { Text(extraHint) },
          modifier = Modifier.fillMaxWidth(),
          minLines = 2,
          maxLines = 5,
          shape = FieldShape,
          colors = fieldColors(MaterialTheme.colorScheme.raised),
          textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
        )
      }

      if (action == QuickAction.EMAIL) {
        Text(stringResource(R.string.tone), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        Text(stringResource(R.string.length), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = length == QuickOptions.LENGTH_SHORT,
            onClick = { length = QuickOptions.LENGTH_SHORT },
            label = { Text(stringResource(R.string.length_short)) },
          )
          FilterChip(
            selected = length == QuickOptions.LENGTH_LONG,
            onClick = { length = QuickOptions.LENGTH_LONG },
            label = { Text(stringResource(R.string.length_long)) },
          )
        }
      }

      if (action == QuickAction.SUMMARISE) {
        Text(stringResource(R.string.summary), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          for ((key, _) in QuickOptions.SUMMARIES) {
            FilterChip(
              selected = summary == key,
              onClick = { summary = key },
              label = { Text(stringResource(summaryRes(key))) },
            )
          }
        }
      }

      if (action == QuickAction.GRAMMAR) {
        FilterChip(
          selected = grammarChanges == QuickOptions.GRAMMAR_CHANGES_LIST,
          onClick = {
            grammarChanges =
              if (grammarChanges == QuickOptions.GRAMMAR_CHANGES_LIST) QuickOptions.GRAMMAR_CHANGES_NONE
              else QuickOptions.GRAMMAR_CHANGES_LIST
          },
          label = { Text(stringResource(R.string.list_changes)) },
        )
      }

      if (action == QuickAction.REWRITE) {
        Text(stringResource(R.string.make_it), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          for ((key, _) in QuickOptions.REWRITE_STYLES) {
            FilterChip(
              selected = rewriteStyle == key,
              onClick = { rewriteStyle = key },
              label = { Text(stringResource(rewriteStyleRes(key))) },
            )
          }
        }
      }

      if (action == QuickAction.TRANSLATE) {
        Text(stringResource(R.string.translate_into), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          for (name in QuickOptions.LANGUAGES) {
            FilterChip(
              selected = language == name,
              onClick = { language = name },
              label = { Text(languageName(name)) },
            )
          }
        }
      }

      Button(
        onClick = {
          val options =
            when (action) {
              QuickAction.EMAIL ->
                mapOf(QuickOptions.TONE to tone, QuickOptions.LENGTH to length)
              QuickAction.TRANSLATE -> mapOf(QuickOptions.LANGUAGE to language)
              QuickAction.REWRITE -> mapOf(QuickOptions.REWRITE_STYLE to rewriteStyle)
              QuickAction.SUMMARISE -> mapOf(QuickOptions.SUMMARY to summary)
              QuickAction.GRAMMAR -> mapOf(QuickOptions.GRAMMAR_CHANGES to grammarChanges)
              else -> emptyMap()
            }
          val saving = lastChoices.edit()
          for ((key, value) in options) if (key in QuickOptions.REMEMBERED) saving.putString(key, value)
          saving.apply()
          onSubmit(text, options, extra.takeIf { it.isNotBlank() })
        },
        enabled = text.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(if (editing != null) stringResource(R.string.try_again) else stringResource(action.labelRes()))
      }
    }
  }
}
