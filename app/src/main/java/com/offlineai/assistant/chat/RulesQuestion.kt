package com.offlineai.assistant.chat

/**
 * Spots a question about an official rule, fee or procedure (a visa, a fine, a toll, an ID card),
 * so the AI is told to give what it knows instead of only pointing to a website.
 */
object RulesQuestion {
  private val WANTED =
    Regex(
      "(?i)\\b(visas?|residency|residence permit|grace period|fines|fine for|fine (is|amount)|(traffic|parking|speeding) fine|penalt(y|ies)|black points?|salik|darb|tolls?|" +
        "emirates id|driving licen[cs]e|licen[cs]e renewal|mulkiya|vehicle registration|traffic violation|" +
        "work permit|labour card|labor card|gratuity rules?|overstay|" +
        "vat (rules?|registration|returns?|refunds?|threshold|exempt\\w*|zero[- ]rated)|reverse charge|corporate tax|excise tax|tax residency)\\b" +
        "|تأشيرة|تاشيرة|فيزا|إقامة|اقامة|غرامة|غرامات|مخالفة|مخالفات|نقاط سوداء|سالك|الهوية الإماراتية|رخصة القيادة|ملكية السيارة|ضريبة الشركات|الضريبة الانتقائية|استرداد ضريبة القيمة المضافة"
    )

  /** Whether a message asks about a rule, fee or procedure. */
  fun wanted(text: String): Boolean = WANTED.containsMatchIn(text)
}
