package com.offlineai.assistant.llm

import com.google.ai.edge.litertlm.OpenApiTool
import org.json.JSONObject

/**
 * Lets the AI model ask the phone to do arithmetic ("function calling").
 * The model sends an expression; this code works it out exactly and hands the
 * result back, so sums are done by code and not by the model.
 *
 * @param question what was asked, so only the kinds of sum it needs are described to the model.
 * @param onUsed called with the expression and its result, so the chat can show
 *   that the calculator was used.
 */
class CalculatorTool(
  question: String,
  private val onUsed: (expression: String, result: String) -> Unit,
) : OpenApiTool {
  private val description = CalculatorSchema.forQuestion(question)

  override fun getToolDescriptionJsonString(): String = description

  override fun execute(paramsJsonString: String): String {
    val expression =
      try {
        JSONObject(paramsJsonString).optString("expression", "")
      } catch (e: Exception) {
        ""
      }
    return try {
      val result = WorkedOut.calculate(expression)
      onUsed(expression, result)
      JSONObject().put("result", result).toString()
    } catch (e: Calculator.CalcException) {
      JSONObject().put("error", e.message ?: "That cannot be calculated").toString()
    }
  }

  companion object {
    const val NAME = "calculate"
  }
}
