package com.offlineai.assistant.chat

import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * An email the AI wrote because the person asked for one. It is shown under the answer as a
 * button that opens the phone's email app with the subject and text filled in, so the person can
 * check it and send it themselves. Nothing is ever sent by the app.
 *
 * [to] only holds addresses the person typed in their own question, never ones the AI made up.
 */
data class EmailDraft(val subject: String, val body: String, val to: List<String> = emptyList()) {
  /** Opens the phone's email app with this draft. [plain] turns the answer's marks into plain text. */
  fun intent(plain: (String) -> String = { it }): Intent {
    val subjectText = plain(subject).trim()
    val bodyText = plain(body).trim()
    // Filled in both ways, because some email apps read only the address and others only the extras.
    val query = buildList {
      if (subjectText.isNotEmpty()) add("subject=" + Uri.encode(subjectText))
      add("body=" + Uri.encode(bodyText))
    }.joinToString("&")
    return Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + to.joinToString(",") { Uri.encode(it, "@") } + "?" + query)).apply {
      if (to.isNotEmpty()) putExtra(Intent.EXTRA_EMAIL, to.toTypedArray())
      if (subjectText.isNotEmpty()) putExtra(Intent.EXTRA_SUBJECT, subjectText)
      putExtra(Intent.EXTRA_TEXT, bodyText)
    }
  }

  fun toJson(): JSONObject =
    JSONObject().apply {
      if (subject.isNotBlank()) put("subject", subject)
      put("body", body)
      if (to.isNotEmpty()) put("to", JSONArray(to))
    }

  companion object {
    private val ASKED =
      Regex(
        "(?i)\\b(e-?mails?|mail to|email to|reply to (his|her|their|this|the) (mail|email|message))\\b" +
          "|إيميل|ايميل|بريد|البريد الإلكتروني|رسالة إلكترونية"
      )
    /** Asking for writing, said at the start: "write…", "can you draft…", "I need an email…". */
    internal val WRITE =
      Regex(
        "(?i)^[\\s\\p{P}\\p{S}]*(please\\s+)?((can|could|would|will) you\\s+)?(please\\s+)?(help me\\s+(to\\s+)?)?" +
          "(write|draft|compose|reply|respond|answer|prepare|create|send|text|rewrite|make|i need|i want|give me|what (should|do|can) i (say|reply|write|text|send))\\b" +
          "|^[\\s\\p{P}\\p{S}]*(من فضلك\\s+|ممكن\\s+|لو سمحت\\s+)?(تكتب|تكتبلي|اكتبلي|اكتب|أكتب|اكتبي|صغ|صياغة|جهز|حضر|رد|أرسل|ارسل|ساعدني|أريد|اريد|بماذا أرد|شو أرد|شو ارد|ماذا أقول|شو أقول)"
      )
    private val ADDRESS = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val SUBJECT =
      Regex("^\\s*[*_#>\\s]*(subject(?: line)?|re|الموضوع|عنوان الرسالة)\\s*[*_]*\\s*[:：]\\s*[*_]*\\s*(.*?)[*_\\s]*$", RegexOption.IGNORE_CASE)
    private val GREETING =
      Regex("(?im)^[\\s\\p{P}\\p{S}]*(hi|hello|hey|dear|good (morning|afternoon|evening)|to whom|السلام|مرحبا|مرحباً|عزيزي|عزيزتي|السيد|السيدة|الأستاذ|صباح|مساء)\\b")
    private val SIGN_OFF =
      Regex("(?im)^[\\s\\p{P}\\p{S}]*(regards|best|kind regards|best regards|warm regards|thanks|thank you|many thanks|sincerely|yours|cheers|مع (خالص )?(الشكر|التحية|التقدير)|شكرا|شكرًا|وتفضلوا|تحياتي)\\b")
    private val INTRO = Regex("(?i)^(here('| i)s|here is|sure|of course|certainly|below is|إليك|اليك|بالتأكيد|طبعا).*[:：]\\s*$")
    private val RULE = Regex("^\\s*(-{3,}|\\*{3,}|_{3,}|```.*)\\s*$")

    /** Whether the person asked for an email to be written. */
    fun wanted(question: String): Boolean = ASKED.containsMatchIn(question) && WRITE.containsMatchIn(question)

    /** The email in [answer], when [question] asked for one, or null. */
    fun from(question: String, answer: String): EmailDraft? {
      if (!wanted(question)) return null
      val lines = answer.lines()
      val subjectAt = lines.indexOfFirst { SUBJECT.matches(it) }
      val subject = if (subjectAt >= 0) SUBJECT.find(lines[subjectAt])!!.groupValues[2].trim() else ""
      var start = if (subjectAt >= 0) subjectAt + 1 else 0
      // Skip the AI's own opening line, such as "Here's a draft:", and the rule under it.
      while (start < lines.size && (lines[start].isBlank() || INTRO.matches(lines[start].trim()) || RULE.matches(lines[start]))) start++
      var end = lines.size
      // Stop at a rule after the email: what follows is the AI talking to the person again.
      val ruleAfter = (start until lines.size).firstOrNull { RULE.matches(lines[it]) }
      if (ruleAfter != null && ruleAfter - start >= 2) end = ruleAfter
      val body = lines.subList(start, end).joinToString("\n").trim()
      if (body.length < 20) return null
      // Only an answer that reads like an email, not a summary or an explanation of one.
      if (subject.isEmpty() && !GREETING.containsMatchIn(body) && !SIGN_OFF.containsMatchIn(body)) return null
      val to = ADDRESS.findAll(question).map { it.value.trimEnd('.') }.distinct().take(5).toList()
      return EmailDraft(subject.take(200), body.take(8000), to)
    }

    fun fromJson(o: JSONObject?): EmailDraft? =
      o?.let {
        val to = it.optJSONArray("to")?.let { a -> (0 until a.length()).map(a::optString) } ?: emptyList()
        EmailDraft(it.optString("subject"), it.optString("body"), to.filter { s -> ADDRESS.matches(s) })
      }?.takeIf { it.body.isNotBlank() }
  }
}
