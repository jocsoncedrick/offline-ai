package com.offlineai.assistant.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.offlineai.assistant.R
import com.offlineai.assistant.chat.FollowUp
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.chat.QuickOptions

/** The on-screen words for quick actions, in the app's language. The prompts stay in English. */
@StringRes
fun QuickAction.labelRes(): Int =
  when (this) {
    QuickAction.EMAIL -> R.string.qa_email
    QuickAction.REPLY -> R.string.qa_reply
    QuickAction.GRAMMAR -> R.string.qa_grammar
    QuickAction.SUMMARISE -> R.string.qa_summarise
    QuickAction.TRANSLATE -> R.string.qa_translate
    QuickAction.REWRITE -> R.string.qa_rewrite
    QuickAction.EXPLAIN -> R.string.qa_explain
    QuickAction.TODO -> R.string.qa_todo
    QuickAction.MEETING -> R.string.qa_meeting
    QuickAction.MATH -> R.string.qa_math
  }

@StringRes
fun QuickAction.hintRes(): Int =
  when (this) {
    QuickAction.EMAIL -> R.string.hint_email
    QuickAction.REPLY -> R.string.hint_reply
    QuickAction.GRAMMAR -> R.string.hint_grammar
    QuickAction.SUMMARISE -> R.string.hint_summarise
    QuickAction.TRANSLATE -> R.string.hint_translate
    QuickAction.REWRITE -> R.string.hint_rewrite
    QuickAction.EXPLAIN -> R.string.hint_explain
    QuickAction.TODO -> R.string.hint_todo
    QuickAction.MEETING -> R.string.hint_meeting
    QuickAction.MATH -> R.string.hint_math
  }

/** The hint for the second box, for actions that have one. */
@StringRes
fun QuickAction.extraHintRes(): Int? = if (this == QuickAction.REPLY) R.string.hint_reply_extra else null

@StringRes
fun rewriteStyleRes(key: String): Int =
  when (key) {
    QuickOptions.REWRITE_SHORTER -> R.string.rw_shorter
    QuickOptions.REWRITE_FORMAL -> R.string.rw_formal
    QuickOptions.REWRITE_FRIENDLY -> R.string.rw_friendly
    else -> R.string.rw_clearer
  }

@StringRes
fun summaryRes(key: String): Int =
  when (key) {
    QuickOptions.SUMMARY_BRIEF -> R.string.sum_brief
    QuickOptions.SUMMARY_DETAILED -> R.string.sum_detailed
    else -> R.string.sum_points
  }

@StringRes
fun FollowUp.labelRes(): Int =
  when (this) {
    FollowUp.SHORTER -> R.string.fu_shorter
    FollowUp.SIMPLER -> R.string.fu_simpler
    FollowUp.MORE_DETAIL -> R.string.fu_more
  }

/** The short line shown above a quick-action message, such as "Write email · formal · short". */
@Composable
fun describeQuickAction(action: QuickAction, options: Map<String, String>): String {
  val label = stringResource(action.labelRes())
  return when (action) {
    QuickAction.EMAIL -> {
      val tone =
        if (options[QuickOptions.TONE] == QuickOptions.TONE_FRIENDLY) R.string.tone_friendly_low
        else R.string.tone_formal_low
      val length =
        if (options[QuickOptions.LENGTH] == QuickOptions.LENGTH_LONG) R.string.length_long_low
        else R.string.length_short_low
      stringResource(R.string.described_two, label, stringResource(tone), stringResource(length))
    }
    QuickAction.TRANSLATE ->
      stringResource(
        R.string.described,
        label,
        languageName(options[QuickOptions.LANGUAGE] ?: QuickOptions.DEFAULT_LANGUAGE),
      )
    QuickAction.SUMMARISE -> {
      val kind = options[QuickOptions.SUMMARY]
      if (kind == null || kind == QuickOptions.SUMMARY_POINTS || QuickOptions.SUMMARIES.none { it.first == kind }) label
      else stringResource(R.string.described, label, stringResource(summaryRes(kind)))
    }
    QuickAction.GRAMMAR ->
      if (options[QuickOptions.GRAMMAR_CHANGES] == QuickOptions.GRAMMAR_CHANGES_LIST) {
        stringResource(R.string.described, label, stringResource(R.string.with_changes))
      } else {
        label
      }
    QuickAction.REWRITE -> {
      val style = options[QuickOptions.REWRITE_STYLE]
      if (style == null || style == QuickOptions.REWRITE_CLEARER || QuickOptions.REWRITE_STYLES.none { it.first == style }) label
      else stringResource(R.string.described, label, stringResource(rewriteStyleRes(style)))
    }
    else -> label
  }
}
