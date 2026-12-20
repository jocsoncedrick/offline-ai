package com.offlineai.assistant

import com.offlineai.assistant.chat.ChatRetention
import com.offlineai.assistant.chat.ChatSummary
import com.offlineai.assistant.chat.KeepChats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRetentionTest {
  private val day = 24L * 60 * 60 * 1000
  private val now = 100 * day
  private val chats =
    listOf(
      ChatSummary("new", "Used today", now - 1000),
      ChatSummary("old", "Used 40 days ago", now - 40 * day),
      ChatSummary("pinned", "Pinned, 200 days", now - 200 * day + 0, pinned = true),
      ChatSummary("open", "On screen, 60 days", now - 60 * day),
    )

  @Test fun foreverKeepsEverything() {
    assertTrue(ChatRetention.expired(chats, KeepChats.FOREVER.days, now).isEmpty())
  }

  @Test fun oldChatsGoButPinnedAndOpenOnesStay() {
    assertEquals(listOf("old"), ChatRetention.expired(chats, 30, now, keepId = "open"))
    assertEquals(listOf("old", "open"), ChatRetention.expired(chats, 30, now))
    assertTrue(ChatRetention.expired(chats, 90, now).isEmpty())
  }

  @Test fun unknownSettingsMeanForever() {
    assertEquals(KeepChats.FOREVER, KeepChats.fromName(null))
    assertEquals(KeepChats.FOREVER, KeepChats.fromName("ALWAYS"))
    assertEquals(KeepChats.DAYS_7, KeepChats.fromName("DAYS_7"))
  }
}
