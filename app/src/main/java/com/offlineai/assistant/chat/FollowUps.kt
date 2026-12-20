package com.offlineai.assistant.chat

/**
 * One-tap requests about the newest answer, offered in its "More options" menu. Each is sent as
 * the person's next message, so the chat shows what was asked.
 */
enum class FollowUp(val label: String, val prompt: String) {
  SHORTER("Make it shorter", "Please make that answer shorter, keeping only what matters most."),
  SIMPLER("Explain more simply", "Please explain that again in simpler, everyday words."),
  MORE_DETAIL("Tell me more", "Please give more detail on that answer, with an example if it helps."),
}

/** "Translate to …" under the newest answer: which language to offer, and what to ask. */
object TranslateFollowUp {
  /**
   * The language to offer for [answer]. An answer mostly in another script goes to English;
   * otherwise the language last picked in Translate, or Arabic when that was English or none.
   */
  fun target(answer: String, lastLanguage: String?): String {
    val letters = answer.filter { it.isLetter() }
    val latin = letters.count { it in 'a'..'z' || it in 'A'..'Z' || it in '\u00C0'..'\u024F' }
    val mostlyOther = letters.isNotEmpty() && latin * 2 < letters.length
    if (mostlyOther) return "English"
    return lastLanguage?.takeIf { it in QuickOptions.LANGUAGES && it != "English" } ?: "Arabic"
  }

  fun label(language: String) = "Translate to $language"

  fun prompt(language: String) =
    "Please translate that answer into $language. Keep its meaning, numbers and names, and its " +
      "headings and lists."
}
