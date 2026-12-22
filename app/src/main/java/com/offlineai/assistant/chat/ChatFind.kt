package com.offlineai.assistant.chat

import java.text.Normalizer

/** Finds words in the open chat, for "Find in this chat". */
object ChatFind {
  // Arabic short vowels and marks, and the tatweel stretch, which people rarely type.
  private val arabicMarks = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
  private val accents = Regex("\\p{Mn}+")

  /** Makes text easy to compare: lower case, no accents or Arabic marks, one space between words. */
  fun normalize(text: String): String {
    val noMarks = arabicMarks.replace(text, "")
    val decomposed = Normalizer.normalize(noMarks, Normalizer.Form.NFD)
    return accents.replace(decomposed, "")
      .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
      .replace('ى', 'ي').replace('ة', 'ه')
      .lowercase()
      .replace(Regex("\\s+"), " ")
  }

  /**
   * The ids of the messages that contain [query], oldest first. [plain] turns an
   * answer's formatting into the text people see, so "**bold**" matches "bold".
   */
  fun matches(messages: List<ChatMessage>, query: String, plain: (String) -> String = { it }): List<String> {
    val wanted = normalize(query).trim()
    if (wanted.length < 2) return emptyList()
    return messages.filter { m ->
      normalize(if (m.fromUser) m.text else plain(m.text)).contains(wanted)
    }.map { it.id }
  }
}
