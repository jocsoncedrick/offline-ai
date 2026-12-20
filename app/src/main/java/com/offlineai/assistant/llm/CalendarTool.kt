package com.offlineai.assistant.llm

import com.google.ai.edge.litertlm.OpenApiTool
import com.offlineai.assistant.chat.CalendarEvent
import com.offlineai.assistant.chat.CalendarRequests

/**
 * Lets the AI suggest an event for the calendar. Nothing is saved: the event is shown under the
 * answer as a button that opens the phone's calendar app with the details filled in.
 *
 * @param onProposed called with each event the AI suggests.
 */
class CalendarTool(private val onProposed: (CalendarEvent) -> Boolean) : OpenApiTool {
  override fun getToolDescriptionJsonString(): String = DESCRIPTION

  override fun execute(paramsJsonString: String): String =
    CalendarRequests.handle(paramsJsonString, onProposed)

  companion object {
    const val NAME = CalendarRequests.NAME
    private val DESCRIPTION = CalendarRequests.DESCRIPTION
  }
}
