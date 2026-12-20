package com.offlineai.assistant

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** The language of the app's own buttons and labels. The AI answers in whatever language you write in. */
enum class AppLanguage(val tag: String?) {
  /** Follow the phone's language (or the app's language in Android's own settings). */
  SYSTEM(null),
  ENGLISH("en"),
  ARABIC("ar");

  companion object {
    fun fromName(name: String?): AppLanguage = entries.firstOrNull { it.name == name } ?: SYSTEM
  }
}

/** Remembers the chosen [AppLanguage] and applies it to the app's screens. */
object Languages {
  private const val PREFS = "appearance"
  private const val KEY = "language"

  fun get(context: Context): AppLanguage =
    AppLanguage.fromName(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

  /** Saves the choice. The screen has to be recreated for it to show. */
  fun set(context: Context, language: AppLanguage) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language.name).commit()
  }

  /**
   * The same [base] context, but with its labels in the chosen language and laid out right to
   * left for Arabic. With "follow the phone" chosen, [base] is returned unchanged.
   */
  fun wrap(base: Context): Context {
    val tag = get(base).tag ?: return base
    val locale = Locale.forLanguageTag(tag)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return base.createConfigurationContext(config)
  }
}
