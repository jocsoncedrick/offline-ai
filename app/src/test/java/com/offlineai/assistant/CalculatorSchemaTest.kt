package com.offlineai.assistant

import com.offlineai.assistant.llm.CalculatorSchema
import com.offlineai.assistant.llm.WorkedOut
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the model is told about the calculator: short, always right, and with what the question needs. */
class CalculatorSchemaTest {
  private fun how(json: String) =
    JSONObject(json).getJSONObject("parameters").getJSONObject("properties").getJSONObject("expression").getString("description")

  @Test
  fun everyExampleGivenToTheModelWorks() {
    val examples = Regex("'([^']+)'").findAll(how(CalculatorSchema.JSON)).map { it.groupValues[1] }.toList()
    assertTrue(examples.size > 50)
    // Said as words to add to a sum, not sums themselves.
    val additions = setOf("compounded monthly", "with 20 unpaid days")
    val broken =
      (examples - additions).mapNotNull { e -> runCatching { WorkedOut.calculate(e) }.exceptionOrNull()?.let { "$e: ${it.message}" } }
    assertTrue(broken.joinToString("\n"), broken.isEmpty())
  }

  @Test
  fun anOrdinaryQuestionGetsTheShortDescription() {
    for (q in listOf("Tell me about falcons", "What is 48 * 17?", "اقترح وجبة عشاء خفيفة")) {
      val said = CalculatorSchema.forQuestion(q)
      assertTrue("$q: ${said.length}", said.length < 900)
      assertTrue(how(said).contains("5 km to mi"))
    }
    // However much a question touches on, the description stays well under what it used to be.
    val all = "loan VAT split bill Ramadan sunrise gratuity fuel petrol usd cheque tv download pace working days born cheaper 9:15 am square feet"
    assertTrue(CalculatorSchema.forQuestion(all).length < 2_400)
  }

  @Test
  fun aQuestionBringsTheSumsItNeeds() {
    fun has(question: String, example: String) =
      assertTrue("$question should bring \"$example\"", how(CalculatorSchema.forQuestion(question)).contains(example))
    has("Monthly payment on a 120000 loan?", "monthly payment on 100000")
    has("كم القسط الشهري على قرض 120000؟", "monthly payment on 100000")
    has("How much is 350 plus VAT?", "200 with VAT")
    has("How many days until Ramadan?", "days until Ramadan")
    has("كم يوم باقي على رمضان؟", "days until Ramadan")
    has("What time is it in Manila?", "time in London")
    has("My shift is 9:15 am to 5:40 pm", "hours between")
    has("What is my gratuity after 4 years?", "gratuity on")
    has("Which way is the Qibla?", "qibla from")
    has("كم تكلفة البنزين لرحلة 300 كم", "fuel cost for")
    assertFalse(how(CalculatorSchema.forQuestion("Tell me about falcons")).contains("gratuity"))
  }

  @Test
  fun sumsWrittenAsWordsWorkButNonsenseDoesNot() {
    assertEquals("9 hours 25 minutes", WorkedOut.calculate("worked 7:45 am to 6:10 pm with a 1 hour break").substringBefore(" ("))
    assertEquals("36", WorkedOut.calculate("15% of 240"))
    // Nothing is dropped to reach a sum: a part that can't be read means no answer.
    for (bad in listOf("price of gold * 3", "total cost + 45 * 2", "", "hello")) {
      assertTrue(bad, runCatching { WorkedOut.calculate(bad) }.isFailure)
    }
  }
}
