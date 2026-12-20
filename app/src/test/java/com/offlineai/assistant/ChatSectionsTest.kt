package com.offlineai.assistant

import com.offlineai.assistant.chat.ChatSearch
import com.offlineai.assistant.chat.ChatSummary
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatSectionsTest {
  private val day = 86_400_000L
  private val now = 100 * day + 12 * 3_600_000L

  @Test
  fun pinnedChatsComeFirstWhateverTheirAge() {
    val chats =
      listOf(
        ChatSummary("today", "Today", now - 1_000),
        ChatSummary("old-pin", "Old pin", now - 60 * day, pinned = true),
        ChatSummary("yesterday", "Yesterday", now - day),
        ChatSummary("new-pin", "New pin", now - 2_000, pinned = true),
      )
    val sections = ChatSearch.sections(chats, now, ZoneOffset.UTC)
    assertEquals(listOf("Pinned", "Today", "Yesterday"), sections.map { it.first })
    assertEquals(listOf("new-pin", "old-pin"), sections[0].second.map { it.id })
    assertEquals(listOf("today"), sections[1].second.map { it.id })
  }

  @Test
  fun noPinnedHeadingWithoutPinnedChats() {
    val chats = listOf(ChatSummary("a", "A", now - 1_000), ChatSummary("b", "B", now - 40 * day))
    val sections = ChatSearch.sections(chats, now, ZoneOffset.UTC)
    assertEquals(listOf("Today", "Older"), sections.map { it.first })
  }

  @Test
  fun emptyListHasNoSections() {
    assertEquals(emptyList<Pair<String, List<ChatSummary>>>(), ChatSearch.sections(emptyList(), now))
  }
}
