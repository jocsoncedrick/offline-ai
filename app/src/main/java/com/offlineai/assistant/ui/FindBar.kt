package com.offlineai.assistant.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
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
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      modifier = Modifier.weight(1f).focusRequester(focus),
      singleLine = true,
      placeholder = { Text(stringResource(R.string.find_in_chat)) },
      supportingText =
        if (query.trim().length >= 2) {
          {
            Text(
              if (total == 0) stringResource(R.string.find_none)
              else stringResource(R.string.find_count, (current + 1).toString(), total.toString()),
              style = MaterialTheme.typography.bodySmall,
            )
          }
        } else null,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(onSearch = { onOlder() }),
    )
    IconButton(onClick = onOlder, enabled = total > 0) {
      Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.find_older))
    }
    IconButton(onClick = onNewer, enabled = total > 0) {
      Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.find_newer))
    }
    IconButton(onClick = onClose) {
      Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.find_close))
    }
  }
}
