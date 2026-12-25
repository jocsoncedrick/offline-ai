package com.offlineai.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A quiet card that groups settings which belong together, under a heading. */
@Composable
fun AppCard(
  title: String?,
  modifier: Modifier = Modifier,
  spacing: Dp = 14.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.card,
    contentColor = MaterialTheme.colorScheme.onSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
  ) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(spacing)) {
      if (title != null) CardTitle(title)
      content()
    }
  }
}

/** The heading of a card. Screen readers can jump from one to the next. */
@Composable
fun CardTitle(text: String) {
  Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

/** The name of one choice inside a card, above its buttons. */
@Composable
fun SettingLabel(text: String) {
  Text(text, style = MaterialTheme.typography.bodyLarge)
}

/** A line of explanation under a setting. */
@Composable
fun SettingNote(text: String) {
  Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The app's menus: a light sheet with round corners. */
@Composable
fun AppMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    shape = RoundedCornerShape(18.dp),
    containerColor = MaterialTheme.colorScheme.raised,
    content = content,
  )
}

/** One choice among a few, green when it is the chosen one, like the joined buttons. */
@Composable
fun AppChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = label,
    colors =
      FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      ),
  )
}

/** Shows the current choice and opens a list to pick another. */
@Composable
fun PickerButton(text: String, onClick: () -> Unit) {
  OutlinedButton(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    shape = FieldShape,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors =
      ButtonDefaults.outlinedButtonColors(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
    contentPadding = PaddingValues(start = 16.dp, end = 12.dp),
  ) {
    Text(
      text,
      style = MaterialTheme.typography.bodyLarge,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Icon(
      Icons.Filled.KeyboardArrowDown,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(20.dp),
    )
  }
}

/** The corners of text boxes and pickers. */
val FieldShape = RoundedCornerShape(14.dp)

/** Text boxes with a quiet edge that only turns green while typing in them. */
@Composable
fun fieldColors(container: Color = MaterialTheme.colorScheme.background): TextFieldColors =
  OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = container,
    focusedContainerColor = container,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
  )
