package com.offlineai.assistant.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalResources
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.chat.ChatSummary
import com.offlineai.assistant.chat.QuickAction
import java.time.LocalTime

/** The greeting at the top of a new chat. */
object Greeting {
  /** The first name to greet, or "" when no name was given. */
  fun firstName(name: String): String = name.trim().substringBefore(' ')

  /** "Good morning", "Good afternoon", "Good evening" or "Hello", for the hour of the day. */
  @StringRes
  fun partOfDay(hour: Int): Int =
    when (hour) {
      in 5..11 -> R.string.good_morning
      in 12..17 -> R.string.good_afternoon
      in 18..22 -> R.string.good_evening
      else -> R.string.hello
    }

  /** The whole greeting, such as "Good morning, Mark", in the app's language. */
  fun text(resources: Resources, hour: Int, name: String): String {
    val first = firstName(name)
    if (first.isEmpty()) return resources.getString(R.string.help_today)
    return resources.getString(R.string.greeting_named, resources.getString(partOfDay(hour)), first)
  }
}

/** A new, empty chat: a warm greeting and a few ways to start. */
@Composable
fun Welcome(
  name: String,
  onAction: (QuickAction) -> Unit,
  onPhoto: () -> Unit,
  photosEnabled: Boolean,
  /** The chat used last, offered as a quick way back into it. */
  recent: ChatSummary? = null,
  onOpenRecent: () -> Unit = {},
  /** Shows what changed in this version, once after an update. */
  showWhatsNew: Boolean = false,
  onDismissWhatsNew: () -> Unit = {},
  /** Why the app closed last time, offered once so the details can be shared. */
  problem: com.offlineai.assistant.ProblemReport.Report? = null,
  onShareProblem: () -> Unit = {},
  onDismissProblem: () -> Unit = {},
) {
  val resources = LocalResources.current
  val greeting = remember(name, resources) { Greeting.text(resources, LocalTime.now().hour, name) }
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      greeting,
      style = MaterialTheme.typography.headlineMedium,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(28.dp))
    FlowRow(
      modifier = Modifier.widthIn(max = 460.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      StarterPill(QuickAction.EMAIL.icon(), stringResource(R.string.start_email)) { onAction(QuickAction.EMAIL) }
      StarterPill(QuickAction.SUMMARISE.icon(), stringResource(R.string.start_summarise)) { onAction(QuickAction.SUMMARISE) }
      StarterPill(Icons.Outlined.Image, stringResource(R.string.start_photo), enabled = photosEnabled, onClick = onPhoto)
      StarterPill(QuickAction.MATH.icon(), stringResource(R.string.start_maths)) { onAction(QuickAction.MATH) }
      StarterPill(QuickAction.TRANSLATE.icon(), stringResource(R.string.start_translate)) { onAction(QuickAction.TRANSLATE) }
      StarterPill(QuickAction.GRAMMAR.icon(), stringResource(R.string.start_grammar)) { onAction(QuickAction.GRAMMAR) }
    }
    if (problem != null) {
      Spacer(Modifier.height(24.dp))
      ProblemCard(problem.cause, onShare = onShareProblem, onDismiss = onDismissProblem)
    }
    if (showWhatsNew) {
      Spacer(Modifier.height(24.dp))
      WhatsNewCard(onDismiss = onDismissWhatsNew)
    }
    if (recent != null) {
      Spacer(Modifier.height(20.dp))
      TextButton(onClick = onOpenRecent, modifier = Modifier.widthIn(max = 460.dp)) {
        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(
          stringResource(R.string.continue_chat, recent.title.ifBlank { stringResource(R.string.your_last_chat) }),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/** One way to start, as a small rounded pill. */
@Composable
private fun StarterPill(
  icon: ImageVector,
  label: String,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
      Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.size(8.dp))
      Text(label, style = MaterialTheme.typography.labelLarge)
    }
  }
}

/** What changed in this version, as a short list with a button to put it away. */
@Composable
fun WhatsNewCard(onDismiss: () -> Unit) {
  androidx.compose.material3.Card(
    modifier = Modifier.widthIn(max = 460.dp),
    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    colors =
      androidx.compose.material3.CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.card,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
  ) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          androidx.compose.material.icons.Icons.Outlined.AutoAwesome,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(8.dp))
        Text(
          stringResource(R.string.whats_new_title),
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.semantics { heading() },
        )
      }
      Spacer(Modifier.height(8.dp))
      for (item in com.offlineai.assistant.WhatsNew.ITEMS) {
        Row(Modifier.padding(vertical = 3.dp)) {
          Text("•  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
          Text(stringResource(item), style = MaterialTheme.typography.bodyMedium)
        }
      }
      TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.got_it))
      }
    }
  }
}

/** Says why the app closed last time, with buttons to share the details or put the card away. */
@Composable
fun ProblemCard(
  cause: com.offlineai.assistant.ProblemReport.Cause,
  onShare: () -> Unit,
  onDismiss: () -> Unit,
) {
  val title =
    when (cause) {
      com.offlineai.assistant.ProblemReport.Cause.MEMORY -> R.string.closed_memory
      com.offlineai.assistant.ProblemReport.Cause.CRASH -> R.string.closed_crash
      com.offlineai.assistant.ProblemReport.Cause.FROZE -> R.string.closed_froze
    }
  androidx.compose.material3.Card(
    modifier = Modifier.widthIn(max = 460.dp),
    colors =
      androidx.compose.material3.CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
      ),
    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
  ) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
      Row(verticalAlignment = Alignment.Top) {
        Icon(
          androidx.compose.material.icons.Icons.Outlined.ReportProblem,
          contentDescription = null,
          modifier = Modifier.padding(top = 2.dp).size(18.dp),
          tint = MaterialTheme.colorScheme.tertiary,
        )
        Spacer(Modifier.size(8.dp))
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
      }
      Spacer(Modifier.height(6.dp))
      if (cause == com.offlineai.assistant.ProblemReport.Cause.MEMORY) {
        Text(
          stringResource(R.string.closed_memory_detail),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
      }
      Text(
        stringResource(R.string.closed_detail),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.closed_dismiss)) }
        TextButton(onClick = onShare) { Text(stringResource(R.string.closed_share)) }
      }
    }
  }
}
