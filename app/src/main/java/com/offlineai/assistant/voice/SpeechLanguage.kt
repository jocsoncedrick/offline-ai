package com.offlineai.assistant.voice

/**
 * Works out which language to read an answer in from the letters it is written in, so an
 * Arabic or Hindi answer is not read with an English voice. Text in Latin letters returns
 * null: the phone's own language is used, because English, French or Filipino cannot be told
 * apart from the letters alone.
 */
object SpeechLanguage {
  /** A language tag such as "ar" or "hi" for the main script of [text], or null. */
  fun detect(text: String): String? {
    val counts = HashMap<String, Int>()
    var latin = 0
    var arabicScript = 0
    var urduOnly = 0
    var persianOnly = 0
    var i = 0
    while (i < text.length) {
      val cp = text.codePointAt(i)
      i += Character.charCount(cp)
      if (!Character.isLetter(cp)) continue
      when (cp) {
        // Letters used in Urdu and not in Arabic or Persian.
        0x0679, 0x0688, 0x0691, 0x06BA, 0x06BE, 0x06C1, 0x06D2 -> urduOnly++
        // Letters used in Persian (and Urdu) but not in Arabic.
        0x067E, 0x0686, 0x0698, 0x06AF, 0x06A9, 0x06CC -> persianOnly++
      }
      val tag =
        when (Character.UnicodeScript.of(cp)) {
          Character.UnicodeScript.LATIN -> {
            latin++
            null
          }
          Character.UnicodeScript.ARABIC -> {
            arabicScript++
            null
          }
          Character.UnicodeScript.DEVANAGARI -> "hi"
          Character.UnicodeScript.BENGALI -> "bn"
          Character.UnicodeScript.TAMIL -> "ta"
          Character.UnicodeScript.MALAYALAM -> "ml"
          Character.UnicodeScript.TELUGU -> "te"
          Character.UnicodeScript.GUJARATI -> "gu"
          Character.UnicodeScript.GURMUKHI -> "pa"
          Character.UnicodeScript.KANNADA -> "kn"
          Character.UnicodeScript.SINHALA -> "si"
          Character.UnicodeScript.THAI -> "th"
          Character.UnicodeScript.CYRILLIC -> "ru"
          Character.UnicodeScript.GREEK -> "el"
          Character.UnicodeScript.HEBREW -> "he"
          Character.UnicodeScript.HANGUL -> "ko"
          Character.UnicodeScript.HIRAGANA,
          Character.UnicodeScript.KATAKANA -> "ja"
          Character.UnicodeScript.HAN -> "zh"
          else -> null
        }
      if (tag != null) counts[tag] = (counts[tag] ?: 0) + 1
    }
    if (arabicScript > 0) {
      counts[
        when {
          urduOnly > 0 -> "ur"
          persianOnly > 0 -> "fa"
          else -> "ar"
        }] = arabicScript
    }
    // Japanese mixes kana with Chinese characters: any kana means Japanese.
    if ((counts["ja"] ?: 0) > 0 && counts.containsKey("zh")) {
      counts["ja"] = (counts["ja"] ?: 0) + (counts.remove("zh") ?: 0)
    }
    val best = counts.maxByOrNull { it.value } ?: return null
    // A few foreign words in a mostly Latin answer keep the phone's language.
    return if (best.value > latin) best.key else null
  }
}
