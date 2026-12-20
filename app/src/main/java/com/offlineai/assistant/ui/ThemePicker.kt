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
    Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleSmall)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
      THEME_ORDER.forEachIndexed { index, choice ->
        SegmentedButton(
          selected = mode == choice,
          onClick = { onMode(choice) },
          shape = SegmentedButtonDefaults.itemShape(index, THEME_ORDER.size),
          icon = {
            Icon(choice.icon(), contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize))
          },
          label = { Text(stringResource(choice.labelRes())) },
        )
      }
    }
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
    Text(stringResource(R.string.language), style = MaterialTheme.typography.titleSmall)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
      LANGUAGE_ORDER.forEachIndexed { index, choice ->
        SegmentedButton(
          selected = language == choice,
          onClick = { onLanguage(choice) },
          shape = SegmentedButtonDefaults.itemShape(index, LANGUAGE_ORDER.size),
          icon = {
            if (choice == AppLanguage.SYSTEM) {
              Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize))
            } else {
              Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize))
            }
          },
          label = {
            Text(
              when (choice) {
                AppLanguage.ENGLISH -> "English"
                AppLanguage.ARABIC -> "العربية"
                AppLanguage.SYSTEM -> stringResource(R.string.language_phone)
              }
            )
          },
        )
      }
    }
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
