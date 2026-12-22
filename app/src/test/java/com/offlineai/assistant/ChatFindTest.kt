package com.offlineai.assistant

import com.offlineai.assistant.chat.ChatFind
import com.offlineai.assistant.chat.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatFindTest {
  private fun msg(id: String, text: String, user: Boolean = false) = ChatMessage(id, user, text, 0L)

  private val chat =
    listOf(
      msg("1", "What's the visa fee for Oman?", user = true),
      msg("2", "The **Oman** tourist visa costs about 20 rials."),
      msg("3", "And for Qatar?", user = true),
      msg("4", "Café opening hours are 8 to 5."),
      msg("5", "مَرْحَبًا بِكَ في دبي"),
    )

  @Test fun findsInQuestionsAndAnswersOldestFirst() {
    assertEquals(listOf("1", "2"), ChatFind.matches(chat, "oman", plain = { it.replace("**", "") }))
  }

  @Test fun ignoresCaseAccentsAndArabicMarks() {
    assertEquals(listOf("4"), ChatFind.matches(chat, "CAFE"))
    assertEquals(listOf("5"), ChatFind.matches(chat, "مرحبا"))
  }

  @Test fun oneLetterOrNoMatchFindsNothing() {
    assertEquals(emptyList<String>(), ChatFind.matches(chat, "o"))
    assertEquals(emptyList<String>(), ChatFind.matches(chat, "Tokyo"))
  }

  @Test fun formattingAcrossWordsStillMatches() {
    assertEquals(listOf("2"), ChatFind.matches(chat, "oman tourist", plain = { it.replace("**", "") }))
  }
}
