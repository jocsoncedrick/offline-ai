package com.offlineai.assistant.llm

import com.google.ai.edge.litertlm.OpenApiTool
import org.json.JSONObject

/**
 * Lets the AI model ask the phone to do arithmetic ("function calling").
 * The model sends an expression; this code works it out exactly and hands the
 * result back, so sums are done by code and not by the model.
 *
 * @param onUsed called with the expression and its result, so the chat can show
 *   that the calculator was used.
 */
class CalculatorTool(private val onUsed: (expression: String, result: String) -> Unit) :
  OpenApiTool {

  override fun getToolDescriptionJsonString(): String = DESCRIPTION

  override fun execute(paramsJsonString: String): String {
    val expression =
      try {
        JSONObject(paramsJsonString).optString("expression", "")
      } catch (e: Exception) {
        ""
      }
    return try {
      val result = Calculator.evaluate(expression)
      onUsed(expression, result)
      JSONObject().put("result", result).toString()
    } catch (e: Calculator.CalcException) {
      JSONObject().put("error", e.message ?: "That cannot be calculated").toString()
    }
  }

  companion object {
    const val NAME = "calculate"

    private val DESCRIPTION get() = CalculatorSchema.JSON
  }
}
