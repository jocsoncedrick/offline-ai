package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * After a prompt check (see .github/workflows/prompt-check.yml), works out each calculator call the
 * model made with the app's own calculator, so the report shows whether the model's sums can be read
 * and what the person would be told. Does nothing unless ANSWERS names the answers file.
 */
class ToolCallCheck {
  @Test fun workOutCalls() {
    val answers = System.getenv("ANSWERS")
    assumeTrue(!answers.isNullOrBlank() && File(answers).exists())
    val report = StringBuilder()
    val list = JSONArray(File(answers).readText())
    for (i in 0 until list.length()) {
      val a = list.getJSONObject(i)
      val calls = a.optJSONArray("tool_calls") ?: continue
      if (calls.length() == 0) {
        if (a.getString("id").startsWith("calc-")) report.append("== ").append(a.getString("id")).append(" ==\nno calculator call\n\n")
        continue
      }
      report.append("== ").append(a.getString("id")).append(" ==\n")
      for (j in 0 until calls.length()) {
        val call = calls.getJSONObject(j)
        val expression =
          try {
            JSONObject(call.optString("arguments")).optString("expression")
          } catch (e: Exception) {
            ""
          }
        val result =
          try {
            com.offlineai.assistant.llm.WorkedOut.calculate(expression)
          } catch (e: Calculator.CalcException) {
            "ERROR " + e.message
          }
        report.append(expression).append("\n  => ").append(result).append('\n')
      }
      report.append('\n')
    }
    val out = System.getenv("TOOL_REPORT")
    if (!out.isNullOrBlank()) File(out).writeText(report.toString()) else println(report)
  }
}
