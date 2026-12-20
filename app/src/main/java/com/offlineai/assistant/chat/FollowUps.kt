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
