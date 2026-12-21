package com.offlineai.assistant.chat

import com.offlineai.assistant.ui.AnswerFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A whole chat as plain text, for sharing or saving outside the app. */
object ChatExport {
  private val DATE = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH)
  private val DAY = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)

  /**
   * The chat's title, when it was last used, then each question and answer in order.
   * Answers lose their Markdown marks, photos and files are named but not included,
   * and failed answers are left out. Reasoning from "Think harder" is not included.
   * A chat that runs over more than one day gets a line with the full date (never "Today",
   * which would be wrong by the time someone reads it) before each day's first message.
   */
  fun plainText(chat: Chat, zone: ZoneId = ZoneId.systemDefault()): String {
    val out = StringBuilder()
    out.append(chat.title.trim().ifEmpty { "Chat" }).append('\n')
    out.append("Off-Grid AI chat, ")
      .append(DATE.format(Instant.ofEpochMilli(chat.updatedAt).atZone(zone)))
      .append('\n')
    val shown =
      chat.messages.filter { m ->
        !m.isError &&
          (m.attachments.isNotEmpty() ||
            (if (m.fromUser) m.text.isNotBlank() else AnswerFormat.plain(m.text).isNotBlank()))
      }
    val dayOf = { m: ChatMessage -> Instant.ofEpochMilli(m.time).atZone(zone).toLocalDate() }
    val manyDays = shown.map(dayOf).distinct().size > 1
    var lastDay: java.time.LocalDate? = null
    for (m in shown) {
      val body = if (m.fromUser) m.text.trim() else AnswerFormat.plain(m.text).trim()
      if (manyDays && dayOf(m) != lastDay) {
        lastDay = dayOf(m)
        out.append("\n--- ").append(DAY.format(lastDay)).append(" ---\n")
      }
      out.append('\n').append(if (m.fromUser) "You:" else "Off-Grid AI:").append('\n')
      for (a in m.attachments) {
        val kind = if (a.isImage) "[Photo: " else if (a.isAudio) "[Recording: " else "[File: "
        out.append(kind).append(a.name).append("]\n")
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
