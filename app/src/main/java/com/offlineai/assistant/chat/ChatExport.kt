package com.offlineai.assistant.chat

import com.offlineai.assistant.ui.AnswerFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A whole chat as plain text, for sharing or saving outside the app. */
object ChatExport {
  private val DATE = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH)

  /**
   * The chat's title, when it was last used, then each question and answer in order.
   * Answers lose their Markdown marks, photos and files are named but not included,
   * and failed answers are left out. Reasoning from "Think harder" is not included.
   */
  fun plainText(chat: Chat, zone: ZoneId = ZoneId.systemDefault()): String {
    val out = StringBuilder()
    out.append(chat.title.trim().ifEmpty { "Chat" }).append('\n')
    out.append("Offline AI chat, ")
      .append(DATE.format(Instant.ofEpochMilli(chat.updatedAt).atZone(zone)))
      .append('\n')
    for (m in chat.messages) {
      if (m.isError) continue
      val body = if (m.fromUser) m.text.trim() else AnswerFormat.plain(m.text).trim()
      if (body.isEmpty() && m.attachments.isEmpty()) continue
      out.append('\n').append(if (m.fromUser) "You:" else "Offline AI:").append('\n')
      for (a in m.attachments) {
        out.append(if (a.isImage) "[Photo: " else "[File: ").append(a.name).append("]\n")
      }
      if (body.isNotEmpty()) out.append(body).append('\n')
      if (!m.fromUser) {
        if (m.stopped) out.append("(Stopped before the end)\n")
        if (m.sources.isNotEmpty()) {
          out.append("Sources:\n")
          m.sources.forEach { out.append("- ").append(it.title).append(": ").append(it.url).append('\n') }
        }
      }
    }
    return out.toString().trimEnd() + "\n"
  }
}
