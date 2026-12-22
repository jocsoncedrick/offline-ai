package com.offlineai.assistant.llm

/**
 * Works out the sum in a question before the model answers, because small on-phone models often
 * skip the calculator and guess (a real-model check put 350 AED plus VAT at 364.50 and picked the
 * dearer pack of rice). The question is tried from each word onwards, so "What is the monthly
 * payment on a 120000 AED loan at 3.5% for 5 years?" finds "monthly payment on …". Only results
 * from the calculator's named helpers (VAT, loans, fuel and so on) or plain arithmetic with an
 * operator count, so a stray number or a date is never turned into a sum.
 */
object WorkedOut {
  private val PURE_MATH = Regex("^[\\d\\s.,+\\-*/×÷()%^]+$")
  private val DATE = Regex("\\b\\d{4}-\\d{1,2}-\\d{1,2}\\b|\\b\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}\\b")
  private val FILLER = Regex("(?i)[\\s,]+(please|pls|thanks|thank you|for me)\\s*$")
  private val SENTENCE_END = Regex("[?.!؟]+$")
  private val SPACED_MINUS = Regex("\\d\\s+-\\s+\\d")
  private const val LONGEST = 400

  data class Result(val expression: String, val result: String)

  /** The first sum found in [question], or null. */
  fun find(question: String): Result? {
    val q = question.trim()
    if (q.length > LONGEST || q.none { it.isDigit() }) return null
    val words = q.split(Regex("\\s+"))
    for (i in words.indices) {
      var part = words.drop(i).joinToString(" ")
      part = SENTENCE_END.replace(part, "").trim()
      part = FILLER.replace(part, "").trim()
      if (part.none { it.isDigit() }) return null
      val pure = PURE_MATH.matches(part)
      // A date or a phone number ("050-123-4567") is not a subtraction: plain minus needs spaces.
      if (pure && (DATE.containsMatchIn(part) || part.none { it in "+*/×÷^%" } && !SPACED_MINUS.containsMatchIn(part))) {
        continue
      }
      if (!pure && part.split(Regex("\\s+")).size < 2) continue
      val result =
        try {
          Calculator.evaluate(part)
        } catch (e: Exception) {
          null
        } ?: continue
      return Result(part, result)
    }
    return null
  }

  /** A line for the system prompt with the worked-out sum. */
  fun note(r: Result): String =
    " The app's calculator already worked this out from the question: \"${r.expression}\" = ${r.result}. " +
      "If this is what was asked, give this exact result and do not redo the sum yourself. " +
      "If it is not what was asked, ignore it."
}
