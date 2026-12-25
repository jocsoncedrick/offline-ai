package com.offlineai.assistant.chat

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Keeps the person's [Profile] in the app's private storage on the phone. */
class ProfileStore(context: Context) {
  private val prefs = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

  private val _profile = MutableStateFlow(read())
  val profile: StateFlow<Profile> = _profile

  fun save(profile: Profile) {
    val p = profile.cleaned()
    prefs
      .edit()
      .putString("name", p.name)
      .putString("job", p.job)
      .putString("tone", p.tone)
      .putString("signature", p.signature)
      .putString("replyLanguage", p.replyLanguage)
      .putString("answerLength", p.answerLength)
      .putString("notes", p.notes)
      .putString("style", p.style)
      .commit()
    _profile.value = p
  }

  /**
   * Brings back the profile from a backup, but only when nothing is filled in on this phone, so it
   * never overwrites what the person chose here. Returns whether it did.
   */
  fun restore(json: String?): Boolean {
    val saved = Profile.fromJson(json) ?: return false
    if (_profile.value != Profile() || saved == Profile()) return false
    save(saved)
    return true
  }

  fun clear() {
    prefs.edit().clear().commit()
    _profile.value = Profile()
  }

  private fun read(): Profile =
    Profile(
        name = prefs.getString("name", "").orEmpty(),
        job = prefs.getString("job", "").orEmpty(),
        tone = prefs.getString("tone", QuickOptions.TONE_FORMAL).orEmpty(),
        signature = prefs.getString("signature", "").orEmpty(),
        replyLanguage = prefs.getString("replyLanguage", "").orEmpty(),
        answerLength = prefs.getString("answerLength", "").orEmpty(),
        notes = prefs.getString("notes", "").orEmpty(),
        style = prefs.getString("style", "").orEmpty(),
      )
      .cleaned()
}
