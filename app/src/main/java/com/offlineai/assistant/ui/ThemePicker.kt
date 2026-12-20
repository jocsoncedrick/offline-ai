package com.offlineai.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.offlineai.assistant.ThemeMode

/** The icon shown beside each theme choice. */
fun ThemeMode.icon(): ImageVector =
  when (this) {
    ThemeMode.LIGHT -> Icons.Outlined.LightMode
    ThemeMode.DARK -> Icons.Outlined.DarkMode
    ThemeMode.SYSTEM -> Icons.Outlined.PhoneAndroid
  }

/** The order the choices are shown in: Light, Dark, then the phone's own setting. */
val THEME_ORDER = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)

/** The opposite of the colours on screen now, for the quick switch in the side menu. */
fun ThemeMode.toggled(darkNow: Boolean): ThemeMode = if (darkNow) ThemeMode.LIGHT else ThemeMode.DARK

/** Light, Dark or System, shown first in Settings. The change shows at once and is remembered. */
@Composable
fun ThemePicker(mode: ThemeMode, onMode: (ThemeMode) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Theme", style = MaterialTheme.typography.titleSmall)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
      THEME_ORDER.forEachIndexed { index, choice ->
        SegmentedButton(
          selected = mode == choice,
          onClick = { onMode(choice) },
          shape = SegmentedButtonDefaults.itemShape(index, THEME_ORDER.size),
          icon = {
            Icon(choice.icon(), contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize))
          },
          label = { Text(choice.label) },
        )
      }
    }
    Text(
      "System matches your phone's dark mode, so the app turns dark when your phone does.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
