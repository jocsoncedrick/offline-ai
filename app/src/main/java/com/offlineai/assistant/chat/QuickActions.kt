package com.offlineai.assistant.chat

import com.offlineai.assistant.AppConfig

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The quick actions shown above the message box. Each one wraps the person's
 * text in a ready-made instruction for the AI model.
 */
enum class QuickAction(
  val id: String,
  val label: String,
  /** Hint for the main text box. */
  val inputHint: String,
  /** Hint for the optional second text box, if the action has one. */
  val extraHint: String? = null,
  /** Whether the calculator should be available for this action. */
  val usesCalculator: Boolean = false,
) {
  EMAIL("email", "Write email", "What should the email say? A few notes are enough."),
  REPLY(
    "reply",
    "Reply",
    "Paste the message you received",
    extraHint = "What do you want to say back? (optional)",
  ),
  GRAMMAR("grammar", "Fix grammar", "Paste or type the text to correct"),
  SUMMARISE("summarise", "Summarise", "Paste the text to summarise"),
  TRANSLATE("translate", "Translate", "Paste or type the text to translate"),
  REWRITE("rewrite", "Rewrite", "Paste or type the text to rewrite"),
  EXPLAIN("explain", "Explain simply", "Paste the text, or name the topic, to explain"),
  TODO("todo", "Make to-do list", "Paste notes, a message or a plan"),
  MEETING("meeting", "Meeting notes", "Paste your rough notes from the meeting"),
  MATH(
    "math",
    "Solve math",
    "Type a math problem, a conversion, a date, VAT, a bill to split or a loan",
    usesCalculator = true,
  );

  /** How freely the model may word the answer: steadier for jobs that must keep to the text. */
  val temperature: Double
    get() =
      when (this) {
        GRAMMAR, SUMMARISE, TRANSLATE, TODO, MEETING, MATH -> AppConfig.STEADY_TEMPERATURE
        else -> AppConfig.TEMPERATURE
      }

  companion object {
    fun byId(id: String?): QuickAction? = entries.firstOrNull { it.id == id }
  }
}

object QuickOptions {
  const val TONE = "tone"
  const val TONE_FORMAL = "formal"
  const val TONE_FRIENDLY = "friendly"

  const val LENGTH = "length"
  const val LENGTH_SHORT = "short"
  const val LENGTH_LONG = "long"

  const val LANGUAGE = "language"
  const val DEFAULT_LANGUAGE = "English"

  /** How Rewrite should change the text. */
  const val REWRITE_STYLE = "rewrite_style"
  const val REWRITE_CLEARER = "clearer"
  const val REWRITE_SHORTER = "shorter"
  const val REWRITE_FORMAL = "formal"
  const val REWRITE_FRIENDLY = "friendly"

  /** Rewrite styles in the order shown, with their labels. */
  val REWRITE_STYLES =
    listOf(
      REWRITE_CLEARER to "Clearer",
      REWRITE_SHORTER to "Shorter",
      REWRITE_FORMAL to "More formal",
      REWRITE_FRIENDLY to "Friendlier",
    )

  /** How long a Summarise answer should be. */
  const val SUMMARY = "summary"
  const val SUMMARY_POINTS = "points"
  const val SUMMARY_BRIEF = "brief"
  const val SUMMARY_DETAILED = "detailed"

  /** Whether Fix grammar also lists what it changed. */
  const val GRAMMAR_CHANGES = "grammar_changes"
  const val GRAMMAR_CHANGES_LIST = "list"
  const val GRAMMAR_CHANGES_NONE = "none"

  /** Choices the quick action sheet remembers for next time. */
  val REMEMBERED = listOf(LANGUAGE, SUMMARY, REWRITE_STYLE, GRAMMAR_CHANGES)

  /** Whether [value] is a real choice for [key], so an old or damaged saved value is ignored. */
  fun isValid(key: String, value: String?): Boolean =
    value != null &&
      when (key) {
        LANGUAGE -> value in LANGUAGES
        SUMMARY -> SUMMARIES.any { it.first == value }
        REWRITE_STYLE -> REWRITE_STYLES.any { it.first == value }
        GRAMMAR_CHANGES -> value == GRAMMAR_CHANGES_LIST || value == GRAMMAR_CHANGES_NONE
        else -> false
      }

  /** Summary kinds in the order shown, with their labels. */
  val SUMMARIES =
    listOf(
      SUMMARY_POINTS to "Key points",
      SUMMARY_BRIEF to "Two sentences",
      SUMMARY_DETAILED to "Detailed",
    )

  val LANGUAGES =
    listOf(
      "English",
      "Arabic",
      "Hindi",
      "Urdu",
      "Filipino",
      "Spanish",
      "French",
      "German",
      "Italian",
      "Portuguese",
      "Russian",
      "Turkish",
      "Chinese (Simplified)",
      "Japanese",
      "Korean",
      "Indonesian",
      "Bengali",
      "Malayalam",
      "Tamil",
      "Persian",
    )
}

/** Builds the exact instruction sent to the AI model for each quick action. */
object Prompts {
  /**
   * A message with figures in it is answered with the steadier setting: at the chat setting the
   * small model sometimes changed a digit while copying a number.
   */
  fun temperatureFor(chosen: Double, texts: List<String>): Double =
    if (chosen > AppConfig.STEADY_TEMPERATURE && texts.any { t -> t.any { it.isDigit() } }) AppConfig.STEADY_TEMPERATURE
    else chosen


  /**
   * @param action the quick action, or null for an ordinary chat message.
   * @param text the person's own text.
   * @param options choices such as tone, length or language.
   * @param extra the optional second text (for Reply: what to say back).
   */
  /** For Arabic text: the slips a quick Arabic proofread most often catches. */
  private fun arabicGrammarHints(text: String): Array<String> =
    if (!TextLanguage.isArabic(text)) emptyArray()
    else arrayOf(
      "The text is in Arabic, so the corrected text must stay in Arabic. Check the hamza on alif (أ, إ, آ), " +
        "taa marbuta (ة) and alif maqsura (ى), the plural and case of a noun after a number, and letters " +
        "that are joined or split wrongly, such as و written apart from the next word.",
    )

  private val ME_AND = Regex("(?i)\\b(me and|i and|myself and)\\s+\\w+")

  /**
   * For English text that names the writer together with someone else ("me and my friend went"):
   * a small model often turns it into "I and my friend", so the usual order is spelled out.
   */
  private fun englishGrammarHints(text: String): Array<String> =
    if (TextLanguage.isArabic(text) || !ME_AND.containsMatchIn(text)) emptyArray()
    else arrayOf(
      "When the writer is named with other people, put the others first: \"my friend and I went\" " +
        "when they do something, and \"with my friend and me\" after a word such as with, for or to. " +
        "Never write \"I and\" or \"me and\" at the start of such a list.",
    )

  fun build(
    action: QuickAction?,
    text: String,
    options: Map<String, String> = emptyMap(),
    extra: String? = null,
    profile: Profile = Profile(),
  ): String {
    val body = text.trim()
    val me = profile.cleaned()
    return when (action) {
      null -> body
      QuickAction.EMAIL -> {
        val tone =
          if (options[QuickOptions.TONE] == QuickOptions.TONE_FRIENDLY) "warm and friendly"
          else "formal and professional"
        val length =
          if (options[QuickOptions.LENGTH] == QuickOptions.LENGTH_LONG)
            "longer, about two to four short paragraphs"
          else "short, about three to five sentences"
        wrap(
          listOf(
            "Write an email based on the notes below.",
            "Tone: $tone.",
            "Length: $length.",
            "Start with a line that begins \"Subject:\", then write the email with a greeting and a sign-off.",
            "Put the greeting, each paragraph and the sign-off on lines of their own, with an empty line between them.",
            *signOffInstructions(me),
            "Use only the facts in the notes. Do not invent names, dates, prices or other details. Where something needed is missing, put a placeholder in square brackets such as [Name].",
            if (TextLanguage.isArabic(body)) "The notes are in Arabic, so write the subject and the whole email in Arabic, starting with \"الموضوع:\". Write any placeholder in Arabic too, such as [الاسم]."
            else "Write the email in the same language as the notes.",
            "Give only the email, with no explanation before or after it.",
          ),
          "Notes:",
          body,
        )
      }
      QuickAction.REPLY -> {
        val wish = extra?.trim().orEmpty()
        wrap(
          listOf(
            "Write a reply to the message below, as if you were me.",
            if (wish.isEmpty()) "Write a polite, suitable reply."
            else "What I want to say in my reply: $wish",
            if (TextLanguage.isArabic(body)) "The message I received is in Arabic, so write the reply in Arabic, matching its level of formality."
            else "Match the language and the level of formality of the message I received.",
            *replyNameInstructions(me),
            "Keep it brief and natural. Do not invent facts I did not give you.",
            "Give only the reply text, with no explanation before or after it.",
          ),
          "Message I received:",
          body,
        )
      }
      QuickAction.GRAMMAR -> {
        val output =
          if (options[QuickOptions.GRAMMAR_CHANGES] == QuickOptions.GRAMMAR_CHANGES_LIST) {
            "First write a short list headed \"Changes:\" with each correction as \"old → new\" and a few words on why. " +
              "Then write \"Corrected text:\" on its own line, followed by the whole text with every listed change made, " +
              "with no quotation marks around it. If nothing needed fixing, say so in one sentence instead."
          } else {
            "Give only the corrected text, with no explanation and no quotation marks around it."
          }
        wrap(
          listOf(
            "Correct the spelling, grammar and punctuation of the text below.",
            "Keep the meaning, the tone and the language exactly the same. Do not add or remove information and do not rewrite more than needed.",
            *arabicGrammarHints(body),
            *englishGrammarHints(body),
            output,
          ),
          "Text:",
          body,
        )
      }
      QuickAction.SUMMARISE -> {
        val shape =
          when (options[QuickOptions.SUMMARY]) {
            QuickOptions.SUMMARY_BRIEF ->
              "Give the summary in no more than two sentences, with no list."
            QuickOptions.SUMMARY_DETAILED ->
              "First give a short paragraph that says what it is about. Then list up to ten important points as bullet points, keeping names, dates, amounts and decisions."
            else ->
              "First give one sentence that says what it is about. Then list the three to five most important points as short bullet points."
          }
        wrap(
          listOf(
            "Summarise the text below, in the same language as the text.",
            shape,
            "Use only what is in the text. Do not add opinions or outside facts.",
          ),
          "Text:",
          body,
        )
      }
      QuickAction.TRANSLATE -> {
        val language = options[QuickOptions.LANGUAGE] ?: QuickOptions.DEFAULT_LANGUAGE
        wrap(
          listOf(
            "Translate the text below into $language.",
            "Keep the meaning, the tone and the line breaks. Translate naturally, not word for word.",
            "Give only the translation, with no explanation and no quotation marks around it.",
          ),
          "Text:",
          body,
        )
      }
      QuickAction.REWRITE -> {
        val how =
          when (options[QuickOptions.REWRITE_STYLE]) {
            QuickOptions.REWRITE_SHORTER ->
              listOf(
                "Rewrite the text below so it is much shorter, about half the length or less.",
                "Keep every important fact and the same language. Drop repetition and filler. Do not add new facts.",
              )
            QuickOptions.REWRITE_FORMAL ->
              listOf(
                "Rewrite the text below in a more formal, professional tone.",
                "Keep the meaning, the language and roughly the same length. Do not add new facts.",
              )
            QuickOptions.REWRITE_FRIENDLY ->
              listOf(
                "Rewrite the text below in a warmer, friendlier tone.",
                "Keep the meaning, the language and roughly the same length. Do not add new facts.",
              )
            else ->
              listOf(
                "Rewrite the text below so it is clearer, smoother and easier to read.",
                "Keep the meaning, the language and roughly the same length. Do not add new facts.",
              )
          }
        wrap(
          how + "Give only the rewritten text, with no explanation and no quotation marks around it.",
          "Text:",
          body,
        )
      }
      QuickAction.EXPLAIN ->
        wrap(
          listOf(
            "Explain the text or topic below in simple, everyday words, for someone who is new to it.",
            "Start with one or two plain sentences that give the main idea. Then add one short everyday example or comparison if it helps.",
            "If you must use a hard word, say what it means. Keep the whole explanation short.",
            "Answer in the same language as the text.",
          ),
          "Text or topic:",
          body,
        )
      QuickAction.TODO -> {
        // A small model tends to skip an item in one long comma-separated line, so the app splits
        // such a line into one item per line first and says how many there are.
        val items = TodoText.items(body)
        wrap(
          listOfNotNull(
            "Turn the text below into a to-do list of the tasks it asks for or mentions.",
            "Include every task the text mentions, also ones with no date or person, and leave none out. Something only said to be due, like \"visa renewal due\", is a task too.",
            items?.let { "The text has ${it.size} items, one per line, so the list should have ${it.size} tasks unless two lines are the same task." },
            "Give a numbered list. Start each task with a verb, keep it to one short line, and add any date, time or person the text gives for it.",
            "Put tasks with the nearest dates first. Use only what is in the text and do not invent tasks, dates or names.",
            "If the text has no tasks, say so in one sentence.",
            "Write the list in the same language as the text, with nothing before or after it.",
          ),
          "Text:",
          items?.joinToString("\n") { "- $it" } ?: body,
        )
      }
      QuickAction.MEETING ->
        wrap(
          listOf(
            "Turn the rough meeting notes below into tidy meeting notes with these parts, each under a short heading:",
            "Summary: two or three sentences on what the meeting was about.",
            "Decisions: what was agreed, as a list.",
            "Action items: who does what, and by when, as a list. Write \"not given\" where the notes name no person or date.",
            "Open questions: anything left unanswered, as a list.",
            "Keep who said what as the notes give it. A view someone gave is not a task for them.",
            "Leave out a part the notes have nothing for. Use only what is in the notes and do not invent names, dates or decisions.",
            "Write in the same language as the notes.",
          ),
          "Notes:",
          body,
        )
      QuickAction.MATH ->
        wrap(
          listOf(
            "Solve the problem below.",
            "For every piece of arithmetic, unit conversion, date sum, percentage, VAT sum, bill split or loan payment, call the calculate tool and use the result it returns. Never work out numbers yourself.",
            "Show the steps briefly, then finish with a line that begins \"Answer:\".",
          ),
          "Problem:",
          body,
        )
    }
  }

  private fun signOffInstructions(p: Profile): Array<String> =
    when {
      p.signature.isNotEmpty() ->
        arrayOf(
          "End the email with exactly this signature, word for word, and nothing after it:\n${p.signature}"
        )
      p.name.isNotEmpty() -> arrayOf("Sign off with the name ${p.name}.")
      else -> emptyArray()
    }

  private fun replyNameInstructions(p: Profile): Array<String> =
    if (p.name.isNotEmpty()) arrayOf("My name is ${p.name}; use it only if a sign-off is natural.")
    else emptyArray()

  /** Puts the instructions first, then a heading, then the person's own text. */
  private fun wrap(instructions: List<String>, heading: String, body: String): String =
    instructions.joinToString("\n") + "\n\n" + heading + "\n" + body

  /** A short description shown above a quick-action message in the chat. */
  fun describe(action: QuickAction, options: Map<String, String>): String =
    when (action) {
      QuickAction.EMAIL -> {
        val tone =
          if (options[QuickOptions.TONE] == QuickOptions.TONE_FRIENDLY) "friendly" else "formal"
        val length =
          if (options[QuickOptions.LENGTH] == QuickOptions.LENGTH_LONG) "long" else "short"
        "${action.label} · $tone · $length"
      }
      QuickAction.TRANSLATE ->
        "${action.label} · ${options[QuickOptions.LANGUAGE] ?: QuickOptions.DEFAULT_LANGUAGE}"
      QuickAction.SUMMARISE -> {
        val kind = QuickOptions.SUMMARIES.firstOrNull { it.first == options[QuickOptions.SUMMARY] }
        if (kind == null || kind.first == QuickOptions.SUMMARY_POINTS) action.label
        else "${action.label} · ${kind.second}"
      }
      QuickAction.GRAMMAR ->
        if (options[QuickOptions.GRAMMAR_CHANGES] == QuickOptions.GRAMMAR_CHANGES_LIST) {
          "${action.label} · with changes listed"
        } else {
          action.label
        }
      QuickAction.REWRITE -> {
        val style = QuickOptions.REWRITE_STYLES.firstOrNull { it.first == options[QuickOptions.REWRITE_STYLE] }
        if (style == null || style.first == QuickOptions.REWRITE_CLEARER) action.label
        else "${action.label} · ${style.second}"
      }
      else -> action.label
    }

  /**
   * Tells the model today's date and the time on the phone, which it cannot know by itself,
   * so it can answer "what day is it" or write "see you next Monday" correctly.
   */
  fun dateLine(now: ZonedDateTime = ZonedDateTime.now()): String =
    " Today is " + now.format(DATE_FORMAT) + " and the time is " + now.format(TIME_FORMAT) + "."

  private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)
  private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

  /**
   * A cautious estimate of how many tokens a text uses. English averages about four
   * letters per token; other scripts can need a token per character.
   */
  fun estimateTokens(text: String): Int {
    var ascii = 0
    var other = 0
    for (c in text) if (c.code < 128) ascii++ else other++
    return ascii / 3 + other + 4
  }
}
