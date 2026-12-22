package com.offlineai.assistant

import com.offlineai.assistant.chat.RulesQuestion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesQuestionTest {
  @Test fun spotsRuleFeeAndProcedureQuestions() {
    listOf(
      "How many days do I have to leave the UAE after my visa is cancelled?",
      "How much is a Salik toll gate charge?",
      "What is the fine for using my phone while driving?",
      "How do I renew my Emirates ID?",
      "Parking fines in Sharjah",
      "كم غرامة استخدام الهاتف أثناء القيادة؟",
      "كيف أجدد الإقامة؟",
    ).forEach { assertTrue(it, RulesQuestion.wanted(it)) }
  }

  @Test fun leavesOrdinaryQuestionsAlone() {
    listOf(
      "I'm fine, thanks. Can you write a poem?",
      "Suggest a quick dinner I can make tonight.",
      "Translate this into Arabic: see you tomorrow",
      "What is a fine-tuned model?",
    ).forEach { assertFalse(it, RulesQuestion.wanted(it)) }
  }
}
