package com.offlineai.assistant.chat

import org.json.JSONObject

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
  /** How long answers should be: [SHORT], [DETAILED], or "" for the usual length. */
  val answerLength: String = "",
  /** Anything else the assistant should always keep in mind, in the person's own words. */
  val notes: String = "",
  /** How the assistant talks: [TEACHER], [COACH], [EXPERT], or "" for an everyday helper. */
  val style: String = "",
) {
  /** Always safe to store and send to the model: trimmed, single-purpose, and not too long. */
  fun cleaned(): Profile =
    Profile(
      name = name.trim().take(MAX_SHORT),
      job = job.trim().take(MAX_SHORT),
      tone = if (tone == QuickOptions.TONE_FRIENDLY) QuickOptions.TONE_FRIENDLY else QuickOptions.TONE_FORMAL,
      signature = signature.trim().take(MAX_SIGNATURE),
      replyLanguage = replyLanguage.takeIf { it in QuickOptions.LANGUAGES }.orEmpty(),
      answerLength = answerLength.takeIf { it == SHORT || it == DETAILED }.orEmpty(),
      notes = notes.trim().take(MAX_NOTES),
      style = style.takeIf { it in STYLES }.orEmpty(),
    )

  /** Everything filled in, as text for a backup, or null when there is nothing. */
  fun toJson(): String? {
    val p = cleaned()
    if (p == Profile()) return null
    return JSONObject()
      .put("name", p.name)
      .put("job", p.job)
      .put("tone", p.tone)
      .put("signature", p.signature)
      .put("replyLanguage", p.replyLanguage)
      .put("answerLength", p.answerLength)
      .put("notes", p.notes)
      .put("style", p.style)
      .toString()
  }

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
    when (p.answerLength) {
      SHORT ->
        text += " The user prefers very short answers: one to three sentences, unless they ask for more."
      DETAILED ->
        text += " The user prefers fuller answers: explain more, with steps or examples where they help, instead of keeping answers short."
    }
    when (p.style) {
      TEACHER ->
        text += " Act as a patient teacher: explain step by step in simple words, check understanding with a short question at the end, and give a small example when it helps."
      COACH ->
        text += " Act as an encouraging coach: be warm and practical, break goals into small next steps, and end with one clear thing the user can do now."
      EXPERT ->
        text += " Act as a precise expert: be direct and exact, use the correct technical terms, and say when something is uncertain."
    }
    if (p.notes.isNotEmpty()) {
      // Each line is a separate fact (see RememberThis), so each ends as a sentence of its own.
      val kept =
        p.notes.lines().map { oneLine(it).trim() }.filter { it.isNotEmpty() }
          .joinToString(" ") { if (it.last() in ".!?؟。") it else "$it." }
      text += " The user asked you to keep this in mind when it is relevant: \"$kept\" Always follow these facts where they apply: for example, with a diet, never suggest food that goes against it, not even as an option. Don't mention them when they don't matter to the question."
    }
    return text
  }

  private fun oneLine(s: String) = s.replace(Regex("\\s+"), " ")

  companion object {
    const val MAX_SHORT = 80
    const val MAX_SIGNATURE = 300
    const val MAX_NOTES = 1000
    const val SHORT = "short"
    const val DETAILED = "detailed"
    const val TEACHER = "teacher"
    const val COACH = "coach"
    const val EXPERT = "expert"
    val STYLES = listOf(TEACHER, COACH, EXPERT)

    /** Reads what [toJson] wrote, or null if it isn't that. */
    fun fromJson(json: String?): Profile? {
      val o = runCatching { JSONObject(json.orEmpty()) }.getOrNull() ?: return null
      return Profile(
          name = o.optString("name"),
          job = o.optString("job"),
          tone = o.optString("tone"),
          signature = o.optString("signature"),
          replyLanguage = o.optString("replyLanguage"),
          answerLength = o.optString("answerLength"),
          notes = o.optString("notes"),
          style = o.optString("style"),
        )
        .cleaned()
    }
  }
}
