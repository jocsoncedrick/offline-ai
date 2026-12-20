package com.offlineai.assistant

import android.app.Application
import android.content.Intent
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.MapPlace
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MapPlaceTest {
  @Test fun readsAPlace() {
    val p = MapPlace.parse("  Dubai   Mall,  Dubai ", "Dubai Mall")!!
    assertEquals("Dubai Mall, Dubai", p.query)
    assertEquals("Dubai Mall", p.title)
    assertEquals("Dubai Mall, Dubai", MapPlace.parse("Dubai Mall, Dubai")!!.title)
    assertEquals("", MapPlace.parse("Louvre Abu Dhabi", "louvre abu dhabi")!!.label)
    assertNull(MapPlace.parse(" "))
  }

  @Test fun opensTheMapsAppAtASearch() {
    val i = MapPlace.parse("Dubai Mall, Dubai")!!.intent()
    assertEquals(Intent.ACTION_VIEW, i.action)
    assertEquals("geo", i.data!!.scheme)
    assertEquals("0,0?q=Dubai Mall, Dubai", i.data!!.schemeSpecificPart)
    val ar = MapPlace.parse("دبي مول، دبي")!!.intent()
    assertEquals("0,0?q=دبي مول، دبي", ar.data!!.schemeSpecificPart)
  }

  @Test fun theToolKeepsThePlace() {
    val got = mutableListOf<MapPlace>()
    val keep: (MapPlace) -> Boolean = { got.add(it) }
    val ok = JSONObject(MapPlace.handle("""{"place":"Dubai Mall, Dubai","label":"Dubai Mall"}""", keep))
    assertTrue(ok.has("result"))
    assertEquals("Dubai Mall", got.single().title)
    assertTrue(JSONObject(MapPlace.handle("""{}""", keep)).has("error"))
    assertEquals(MapPlace.NAME, JSONObject(MapPlace.DESCRIPTION).getString("name"))
  }

  @Test fun noticesWhereAndHowToGetThereQuestions() {
    assertTrue(MapPlace.wanted("How do I get to Dubai Mall from Al Barsha?"))
    assertTrue(MapPlace.wanted("Where is the nearest pharmacy?"))
    assertTrue(MapPlace.wanted("directions to the Louvre Abu Dhabi"))
    assertTrue(MapPlace.wanted("كيف أصل إلى برج خليفة؟"))
    assertTrue(MapPlace.wanted("وين أقرب صيدلية"))
    assertFalse(MapPlace.wanted("Write a poem about the sea"))
    assertFalse(MapPlace.wanted("What is 15% of 240?"))
  }

  @Test fun isKeptWithTheChat() {
    val m = ChatMessage("a", false, "Here", 1L, places = listOfNotNull(MapPlace.parse("Dubai Mall, Dubai", "Dubai Mall")))
    assertEquals(m.places, ChatMessage.fromJson(m.toJson()).places)
  }
}
