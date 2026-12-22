package com.offlineai.assistant.chat

/**
 * A small model often answers a quick action in English when the instructions are English and only
 * the person's text is Arabic, even when told to "use the same language". Naming the language
 * outright works better, so the prompts ask [isArabic] and say "in Arabic" when it is.
 */
object TextLanguage {
  /** True when Arabic letters are at least as many as Latin letters in [text]. */
  fun isArabic(text: String): Boolean {
    var arabic = 0
    var latin = 0
    for (c in text) {
      when {
        c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' || c in '\u08A0'..'\u08FF' ||
          c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFF' -> if (c.isLetter()) arabic++
        c.isLetter() && c < '\u0250' -> latin++
      }
    }
    return arabic > 0 && arabic >= latin
  }
}
