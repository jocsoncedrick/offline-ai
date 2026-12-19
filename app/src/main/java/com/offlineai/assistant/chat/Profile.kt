package com.offlineai.assistant.chat

/**
 * What the person chooses to tell the app about themselves, so that emails and
 * replies sound like them. It is stored only on the phone and every field is optional.
 */
data class Profile(
  val name: String = "",
  val job: String = "",
  /** Default tone for emails: [QuickOptions.TONE_FORMAL] or [QuickOptions.TONE_FRIENDLY]. */
  val tone: String = QuickOptions.TONE_FORMAL,
  /** Text placed at the end of emails, such as "Best regards, Sam". */
  val signature: String = "",
  /** A language from [QuickOptions.LANGUAGES] the assistant should always answer in, or "" for the language the person writes in. */
  val replyLanguage: String = "",
) {
  /** Always safe to store and send to the model: trimmed, single-purpose, and not too long. */
  fun cleaned(): Profile =
    Profile(
      name = name.trim().take(MAX_SHORT),
      job = job.trim().take(MAX_SHORT),
      tone = if (tone == QuickOptions.TONE_FRIENDLY) QuickOptions.TONE_FRIENDLY else QuickOptions.TONE_FORMAL,
      signature = signature.trim().take(MAX_SIGNATURE),
      replyLanguage = replyLanguage.takeIf { it in QuickOptions.LANGUAGES }.orEmpty(),
    )

  /** Extra sentence(s) for the model's fixed instructions, or "" when nothing is filled in. */
  fun systemAddition(): String {
    val p = cleaned()
    val parts = mutableListOf<String>()
    if (p.name.isNotEmpty()) parts.add("The user's name is ${oneLine(p.name)}.")
    if (p.job.isNotEmpty()) parts.add("Their job or role: ${oneLine(p.job)}.")
    var text = ""
    if (parts.isNotEmpty()) {
      text += " " + parts.joinToString(" ") + " Use this only when it is relevant, for example when writing as them."
    }
    if (p.replyLanguage.isNotEmpty()) {
      text += " Always answer in ${p.replyLanguage}, even if the user writes in another language, unless they ask for a different language."
    }
    return text
  }

  private fun oneLine(s: String) = s.replace(Regex("\\s+"), " ")

  companion object {
    const val MAX_SHORT = 80
    const val MAX_SIGNATURE = 300
  }
}
