package com.offlineai.assistant

import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.Template
import com.offlineai.assistant.chat.Templates
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplatesTest {
  @Test fun addPutsNewestFirstAndDropsDuplicates() {
    var list = Templates.add(emptyList(), "1", "Hello there")
    list = Templates.add(list, "2", "Second")
    list = Templates.add(list, "3", "  Hello there  ")
    assertEquals(listOf("Hello there", "Second"), list.map { it.text })
    assertEquals("3", list[0].id)
  }

  @Test fun blankIsIgnoredAndLimitsApply() {
    assertTrue(Templates.add(emptyList(), "1", "   ").isEmpty())
    var list = emptyList<Template>()
    for (i in 1..60) list = Templates.add(list, "$i", "text $i")
    assertEquals(Templates.MAX_COUNT, list.size)
    assertEquals("text 60", list[0].text)
    assertEquals(Templates.MAX_TITLE, Templates.titleFor("x".repeat(500)).length)
    assertEquals("a b", Templates.titleFor("a\n\n  b"))
  }

  @Test fun removeAndJsonRoundTrip() {
    val list = Templates.add(Templates.add(emptyList(), "1", "One"), "2", "Two")
    assertEquals(list, Templates.fromJson(Templates.toJson(list)))
    assertEquals(listOf("Two"), Templates.remove(list, "1").map { it.text })
  }

  @Test fun brokenJsonGivesEmptyList() {
    assertTrue(Templates.fromJson("not json").isEmpty())
    assertTrue(Templates.fromJson(null).isEmpty())
  }

  @Test fun ratingIsSavedAndClamped() {
    val m = ChatMessage("m", false, "ok", 1, rating = 1)
    assertEquals(1, ChatMessage.fromJson(JSONObject(m.toJson().toString())).rating)
    val odd = ChatMessage.fromJson(JSONObject("""{"id":"m","fromUser":false,"rating":7}"""))
    assertEquals(1, odd.rating)
    assertEquals(0, ChatMessage.fromJson(JSONObject("""{"id":"m","fromUser":false}""")).rating)
  }

  @Test fun mergeAddsOnlyNewTextsAfterTheSavedOnes() {
    val saved = listOf(Template("a", "Report", "Write my report"))
    val incoming =
      listOf(
        Template("a", "Other", "Plan my week"),
        Template("x", "Report again", "  Write my report  "),
        Template("y", "", "   "),
      )
    var n = 0
    val merged = Templates.merge(saved, incoming) { "new-${n++}" }
    assertEquals(listOf("Write my report", "Plan my week"), merged.map { it.text })
    assertEquals(listOf("a", "new-0"), merged.map { it.id })
    val full = (1..Templates.MAX_COUNT).map { Template("s$it", "T", "Text $it") }
    assertEquals(Templates.MAX_COUNT, Templates.merge(full, incoming) { "z" }.size)
  }
}
