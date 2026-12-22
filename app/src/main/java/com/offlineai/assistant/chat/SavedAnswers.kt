package com.offlineai.assistant.chat

/** Answers the person saved, to find again under Saved answers in the side menu. */
object SavedAnswers {
  /** How much of a saved answer the list shows. */
  const val SNIPPET = 120

  /** The saved answers in [chat], newest first, each pointing at its message. */
  fun of(chat: Chat): List<ChatMatch> {
    val summary = ChatSummary(chat.id, chat.title, chat.updatedAt)
    return chat.messages
      .filter { it.saved && !it.fromUser && !it.isError }
      .reversed()
      .map { ChatMatch(summary, ChatSearch.snippet(it.text, "", SNIPPET), it.id) }
  }
}
