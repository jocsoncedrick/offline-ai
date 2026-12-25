package com.offlineai.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.R

/** The bar under the title for "Find in this chat": the words, "2 of 5", older, newer and close. */
@Composable
fun FindBar(
  query: String,
  onQueryChange: (String) -> Unit,
  current: Int,
  total: Int,
  onOlder: () -> Unit,
  onNewer: () -> Unit,
  onClose: () -> Unit,
) {
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
  Surface(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    shape = CircleShape,
    color = MaterialTheme.colorScheme.raised,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
      BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).focusRequester(focus),
        singleLine = true,
        textStyle =
          MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textDirection = if (query.isEmpty()) TextDirection.Unspecified else TextDirection.Content,
          ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onOlder() }),
        decorationBox = { field ->
          Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.heightIn(min = 48.dp)) {
            if (query.isEmpty()) {
              Text(
                stringResource(R.string.find_in_chat),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            field()
          }
        },
      )
      if (query.trim().length >= 2) {
        Text(
          if (total == 0) stringResource(R.string.find_none)
          else stringResource(R.string.find_count, (current + 1).toString(), total.toString()),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 8.dp),
        )
      }
      IconButton(onClick = onOlder, enabled = total > 0, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.find_older))
      }
      IconButton(onClick = onNewer, enabled = total > 0, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.find_newer))
      }
      IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.find_close), modifier = Modifier.size(20.dp))
      }
    }
  }
}
