package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.chat.QuickAction

/** The icon shown for each quick action. */
fun QuickAction.icon(): ImageVector =
  when (this) {
    QuickAction.EMAIL -> Icons.Outlined.Email
    QuickAction.REPLY -> Icons.AutoMirrored.Outlined.Reply
    QuickAction.GRAMMAR -> Icons.Outlined.Spellcheck
    QuickAction.SUMMARISE -> Icons.Outlined.Summarize
    QuickAction.TRANSLATE -> Icons.Outlined.Translate
    QuickAction.REWRITE -> Icons.Outlined.AutoFixHigh
    QuickAction.EXPLAIN -> Icons.Outlined.School
    QuickAction.TODO -> Icons.Outlined.Checklist
    QuickAction.MEETING -> Icons.Outlined.Groups
    QuickAction.MATH -> Icons.Outlined.Calculate
  }

/**
 * What the + in the message box opens: camera, photos and files on top, then Think harder,
 * the quick actions and saved templates. Keeps the chat screen itself free of buttons.
 */
@Composable
fun ToolsSheet(
  thinkHarder: Boolean,
  onThinkHarder: (Boolean) -> Unit,
  photosEnabled: Boolean,
  onCamera: () -> Unit,
  onPhotos: () -> Unit,
  onFiles: () -> Unit,
  onRecord: () -> Unit,
  onTemplates: () -> Unit,
  onAction: (QuickAction) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp)
          .navigationBarsPadding()
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SourceTile(Icons.Outlined.CameraAlt, stringResource(R.string.camera), photosEnabled, onCamera, Modifier.weight(1f))
        SourceTile(Icons.Outlined.Image, stringResource(R.string.photos), photosEnabled, onPhotos, Modifier.weight(1f))
        SourceTile(Icons.Outlined.Description, stringResource(R.string.files), photosEnabled, onFiles, Modifier.weight(1f))
        SourceTile(Icons.Outlined.MicNone, stringResource(R.string.record), photosEnabled, onRecord, Modifier.weight(1f))
      }
      Spacer(Modifier.height(12.dp))

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.raised,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier.fillMaxWidth()
              .toggleable(value = thinkHarder, role = Role.Switch, onValueChange = onThinkHarder)
              .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
          Icon(
            Icons.Outlined.Lightbulb,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.size(16.dp))
          Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.think_harder), style = MaterialTheme.typography.bodyLarge)
            Text(
              stringResource(R.string.think_harder_detail),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.size(12.dp))
          Switch(checked = thinkHarder, onCheckedChange = null)
        }
      }
      Spacer(Modifier.height(12.dp))

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.raised,
      ) {
        Column {
          QuickAction.entries.forEachIndexed { index, action ->
            if (index > 0) {
              HorizontalDivider(
                modifier = Modifier.padding(start = 56.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
              )
            }
            SheetRow(action.icon(), stringResource(action.labelRes())) { onAction(action) }
          }
          HorizontalDivider(
            modifier = Modifier.padding(start = 56.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
          )
          SheetRow(Icons.Outlined.Bookmarks, stringResource(R.string.templates), onTemplates)
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun SourceTile(
  icon: ImageVector,
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.raised,
    modifier = modifier.height(84.dp),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
      Spacer(Modifier.height(6.dp))
      Text(label, style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
  Surface(onClick = onClick, color = androidx.compose.ui.graphics.Color.Transparent) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.size(16.dp))
      Text(label, style = MaterialTheme.typography.bodyLarge)
    }
  }
}
