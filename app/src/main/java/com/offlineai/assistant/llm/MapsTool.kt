package com.offlineai.assistant.llm

import com.google.ai.edge.litertlm.OpenApiTool
import com.offlineai.assistant.chat.MapPlace

/** Lets the AI offer a button that opens a place in the phone's maps app. */
class MapsTool(private val onProposed: (MapPlace) -> Boolean) : OpenApiTool {
  override fun getToolDescriptionJsonString(): String = MapPlace.DESCRIPTION

  override fun execute(paramsJsonString: String): String = MapPlace.handle(paramsJsonString, onProposed)
}
