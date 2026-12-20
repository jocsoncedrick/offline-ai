package com.offlineai.assistant

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every English label has an Arabic one, with the same %1$s, %2$s… slots. */
class TranslationsTest {
  private fun read(path: String): Map<String, String> {
    val file = File(path)
    assertTrue("$path is missing", file.exists())
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
    val nodes = doc.getElementsByTagName("string")
    return (0 until nodes.length).associate { i ->
      val node = nodes.item(i)
      node.attributes.getNamedItem("name").nodeValue to node.textContent
    }
  }

  private val english = read("src/main/res/values/strings.xml")
  private val arabic = read("src/main/res/values-ar/strings.xml")

  private fun slots(text: String) = Regex("%\\d+\\$[sd]").findAll(text).map { it.value }.sorted().toList()

  @Test
  fun everyLabelHasAnArabicOne() {
    val missing = english.keys.filter { it !in arabic && it != "app_name" }
    assertEquals("No Arabic for: $missing", emptyList<String>(), missing)
  }

  @Test
  fun arabicHasNoLeftoverLabels() {
    val extra = arabic.keys.filter { it !in english }
    assertEquals("Arabic only: $extra", emptyList<String>(), extra)
  }

  @Test
  fun sameSlotsInBothLanguages() {
    val wrong = english.filter { (k, v) -> k in arabic && slots(v) != slots(arabic.getValue(k)) }.keys
    assertEquals("Different %s slots in: $wrong", emptyList<String>(), wrong.toList())
  }

  @Test
  fun numbersAreNotFormattedAsArabicDigits() {
    // %d would show ١٢٣ in Arabic; the app passes numbers as text so they stay 123.
    val withD = (english.values + arabic.values).filter { it.contains(Regex("%\\d+\\\$d")) }
    assertEquals(emptyList<String>(), withD)
  }
}
