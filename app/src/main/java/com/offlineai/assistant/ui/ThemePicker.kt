package com.offlineai.assistant.ui

import com.offlineai.assistant.Languages
import androidx.compose.runtime.remember
import android.app.Activity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.Translate
import com.offlineai.assistant.AppLanguage
import androidx.annotation.StringRes
import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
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

/** The label of each theme choice, in the app's language. */
@StringRes
fun ThemeMode.labelRes(): Int =
  when (this) {
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.SYSTEM -> R.string.theme_system
  }

/** The order the choices are shown in: Light, Dark, then the phone's own setting. */
val THEME_ORDER = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)

/** The opposite of the colours on screen now, for the quick switch in the side menu. */
fun ThemeMode.toggled(darkNow: Boolean): ThemeMode = if (darkNow) ThemeMode.LIGHT else ThemeMode.DARK

/** Light, Dark or System, shown first in Settings. The change shows at once and is remembered. */
@Composable
fun ThemePicker(mode: ThemeMode, onMode: (ThemeMode) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SettingLabel(stringResource(R.string.theme))
    Choices(
      options = THEME_ORDER,
      selected = mode,
      onSelect = onMode,
      icon = { it.icon() },
      label = { stringResource(it.labelRes()) },
    )
    Text(
      stringResource(R.string.theme_note),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** The order of the language choices: each language is named in itself, then the phone's own. */
val LANGUAGE_ORDER = listOf(AppLanguage.ENGLISH, AppLanguage.ARABIC, AppLanguage.SYSTEM)

/** English, العربية or the phone's language, for the app's buttons and labels. */
@Composable
fun LanguagePicker(language: AppLanguage, onLanguage: (AppLanguage) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SettingLabel(stringResource(R.string.language))
    Choices(
      options = LANGUAGE_ORDER,
      selected = language,
      onSelect = onLanguage,
      icon = { if (it == AppLanguage.SYSTEM) Icons.Outlined.PhoneAndroid else Icons.Outlined.Translate },
      label = {
        when (it) {
          AppLanguage.ENGLISH -> "English"
          AppLanguage.ARABIC -> "العربية"
          AppLanguage.SYSTEM -> stringResource(R.string.language_phone)
        }
      },
    )
    Text(
      stringResource(R.string.language_note),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** The Language choice, saved at once; the screen is redrawn so the new labels show. */
@Composable
fun AppLanguageSetting(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  LanguagePicker(
    language = remember { Languages.get(context) },
    onLanguage = { choice ->
      if (choice != Languages.get(context)) {
        Languages.set(context, choice)
        // Redraw every screen with the new labels and reading direction.
        (context as? Activity)?.recreate()
      }
    },
    modifier = modifier,
  )
}

/** Above this text size the three choices no longer fit side by side, so they go one under another. */
const val STACK_CHOICES_AT_FONT_SCALE = 1.3f

/**
 * A row of joined buttons at ordinary text sizes. With large text, where words would break across
 * lines inside the buttons, the same choices are shown as a list of radio buttons instead.
 */
@Composable
fun <T> Choices(
  options: List<T>,
  selected: T,
  onSelect: (T) -> Unit,
  icon: (T) -> ImageVector,
  label: @Composable (T) -> String,
) {
  val stacked = androidx.compose.ui.platform.LocalDensity.current.fontScale > STACK_CHOICES_AT_FONT_SCALE
  if (stacked) {
    Column(Modifier.fillMaxWidth().selectableGroup()) {
      for (choice in options) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .selectable(selected = choice == selected, role = Role.RadioButton, onClick = { onSelect(choice) })
              .padding(vertical = 4.dp),
        ) {
          RadioButton(selected = choice == selected, onClick = null)
          Spacer(Modifier.width(12.dp))
          Text(label(choice), style = MaterialTheme.typography.bodyLarge)
        }
      }
    }
  } else {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
      options.forEachIndexed { index, choice ->
        SegmentedButton(
          selected = selected == choice,
          onClick = { onSelect(choice) },
          shape = SegmentedButtonDefaults.itemShape(index, options.size),
          icon = {
            Icon(icon(choice), contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize))
          },
          colors =
            SegmentedButtonDefaults.colors(
              activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
              activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              activeBorderColor = MaterialTheme.colorScheme.outlineVariant,
              inactiveContainerColor = MaterialTheme.colorScheme.background,
              inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
          label = { Text(label(choice), maxLines = 1) },
        )
      }
    }
  }
}
