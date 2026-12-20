package com.offlineai.assistant.llm

import com.google.ai.edge.litertlm.OpenApiTool
import com.offlineai.assistant.chat.ClockAction

/**
 * Lets the AI suggest a timer or an alarm. Nothing is set: it is shown under the answer as a
 * button that opens the phone's clock app with the details filled in.
 */
class ClockTool(private val onProposed: (ClockAction) -> Boolean) : OpenApiTool {
  override fun getToolDescriptionJsonString(): String = ClockAction.DESCRIPTION

  override fun execute(paramsJsonString: String): String = ClockAction.handle(paramsJsonString, onProposed)
}
