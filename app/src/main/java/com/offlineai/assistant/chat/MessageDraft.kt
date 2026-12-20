package com.offlineai.assistant.chat

import android.content.Context
import android.content.Intent
import org.json.JSONObject

/**
 * A text message the AI wrote because the person asked for one, such as a WhatsApp message to a
 * friend or the landlord. It is shown under the answer as a button that hands the text to
 * WhatsApp (or any app, when WhatsApp isn't on the phone), where the person picks who gets it
 * and sends it themselves. Nothing is ever sent by the app.
 */
data class MessageDraft(val text: String) {
  fun toJson(): JSONObject = JSONObject().put("text", text)

  /** The WhatsApp app on this phone, ordinary or Business, or null when neither is installed. */
  fun whatsApp(context: Context): String? =
    WHATSAPP.firstOrNull {
      try {
        context.packageManager.getPackageInfo(it, 0)
        true
      } catch (e: Exception) {
        false
      }
    }

  /** Hands the text to [app], or to the phone's share sheet when [app] is null. */
  fun intent(app: String?, plain: (String) -> String = { it }): Intent {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, plain(text).trim())
    return if (app != null) send.setPackage(app) else Intent.createChooser(send, null)
  }

  companion object {
    val WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")

    private val ASKED =
      Regex(
        "(?i)\\b(whats ?app|text message|sms|a text to|message (to|for)|msg (to|for)|reply to (his|her|their|this|the|my) (text|message|msg))\\b" +
          "|واتساب|واتس|رسالة نصية|رسالة إلى|رسالة الى|رسالة ل"
      )
    private val WRITE =
      Regex(
        "(?i)\\b(write|draft|compose|reply|respond|prepare|make|create|send|text|help me (write|reply|answer)|rewrite|what (should|do) i (say|reply|text))\\b" +
          "|اكتب|أكتب|صياغة|صغ|جهز|حضر|رد على|أرسل|ارسل|بماذا أرد|شو أرد|شو ارد"
      )
    private val INTRO = Regex("(?i)^(here('| i)s|here is|sure|of course|certainly|below is|you could (say|send)|إليك|اليك|بالتأكيد|طبعا).*[:：]\\s*$")
    private val RULE = Regex("^\\s*(-{3,}|\\*{3,}|_{3,}|```.*)\\s*$")
    private val QUOTED = Regex("^\\s*>\\s?")

    /** Whether the person asked for a text or WhatsApp message to be written, and not an email. */
    fun wanted(question: String): Boolean =
      ASKED.containsMatchIn(question) && WRITE.containsMatchIn(question) && !EmailDraft.wanted(question)

    /** The message in [answer], when [question] asked for one, or null. */
    fun from(question: String, answer: String): MessageDraft? {
      if (!wanted(question)) return null
      val lines = answer.lines()
      var start = 0
      while (start < lines.size && (lines[start].isBlank() || INTRO.matches(lines[start].trim()) || RULE.matches(lines[start]))) start++
      var end = lines.size
      val ruleAfter = (start until lines.size).firstOrNull { RULE.matches(lines[it]) }
      if (ruleAfter != null && ruleAfter - start >= 1) end = ruleAfter
      val text =
        lines.subList(start, end).joinToString("\n") { it.replace(QUOTED, "") }.trim().removeSurrounding("\"").trim()
      if (text.length < 5) return null
      return MessageDraft(text.take(4000))
    }

    fun fromJson(o: JSONObject?): MessageDraft? = o?.optString("text")?.takeIf { it.isNotBlank() }?.let(::MessageDraft)
  }
}
