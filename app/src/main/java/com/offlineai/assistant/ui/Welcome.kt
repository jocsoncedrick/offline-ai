package com.offlineai.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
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
  fun text(hour: Int, name: String): String {
    val first = name.trim().substringBefore(' ')
    if (first.isEmpty()) return "How can I help you today?"
    val hello =
      when (hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        in 18..22 -> "Good evening"
        else -> "Hello"
      }
    return "$hello, $first"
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
) {
  val greeting = remember(name) { Greeting.text(LocalTime.now().hour, name) }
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
      StarterPill(QuickAction.EMAIL.icon(), "Write an email") { onAction(QuickAction.EMAIL) }
      StarterPill(QuickAction.SUMMARISE.icon(), "Summarise") { onAction(QuickAction.SUMMARISE) }
      StarterPill(Icons.Outlined.Image, "Ask about a photo", enabled = photosEnabled, onClick = onPhoto)
      StarterPill(QuickAction.MATH.icon(), "Solve maths") { onAction(QuickAction.MATH) }
      StarterPill(QuickAction.TRANSLATE.icon(), "Translate") { onAction(QuickAction.TRANSLATE) }
      StarterPill(QuickAction.GRAMMAR.icon(), "Fix grammar") { onAction(QuickAction.GRAMMAR) }
    }
    if (recent != null) {
      Spacer(Modifier.height(20.dp))
      TextButton(onClick = onOpenRecent, modifier = Modifier.widthIn(max = 460.dp)) {
        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(
          "Continue: " + recent.title.ifBlank { "your last chat" },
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
