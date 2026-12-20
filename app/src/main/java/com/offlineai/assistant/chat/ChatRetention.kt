package com.offlineai.assistant.chat

/** How long chats are kept before they are deleted by themselves. */
enum class KeepChats(val label: String, val days: Int) {
  FOREVER("Forever", 0),
  DAYS_90("90 days", 90),
  DAYS_30("30 days", 30),
  DAYS_7("7 days", 7);

  companion object {
    fun fromName(name: String?): KeepChats = entries.firstOrNull { it.name == name } ?: FOREVER
  }
}

/** Picks the chats that have been kept long enough. */
object ChatRetention {
  private const val DAY_MS = 24L * 60 * 60 * 1000

  /**
   * The ids of chats not used for more than [days] days. Pinned chats and [keepId] (the chat
   * on screen) always stay, and nothing is picked when [days] is 0 (keep forever).
   */
  fun expired(summaries: List<ChatSummary>, days: Int, now: Long, keepId: String? = null): List<String> {
    if (days <= 0) return emptyList()
    val cutoff = now - days * DAY_MS
    return summaries.filter { !it.pinned && it.id != keepId && it.updatedAt < cutoff }.map { it.id }
  }
}
