package com.offlineai.assistant

import com.offlineai.assistant.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateManifestTest {
  private val commit = "a".repeat(40)

  private fun model(id: String = "e9", repo: String = "litert-community/x", size: Long = 3_000_000_000L) =
    """{"id":"$id","displayName":"Test","repo":"$repo","commit":"$commit","fileName":"m.litertlm","sizeBytes":$size,"minRamGb":8}"""

  @Test
  fun readsAGoodFile() {
    val offer =
      UpdateManifest.parse(
        """{"version":1,"models":[${model()}],"templates":[{"title":"T","text":"Hello"}]}""",
        setOf("e2b"),
      )
    assertNotNull(offer)
    assertEquals(1, offer!!.models.size)
    assertEquals("Hello", offer.templates[0].text)
  }

  @Test
  fun dropsBadModels() {
    val bad = listOf(model(id = "e2b"), model(repo = "evil host/x"), model(size = 5))
    val offer =
      UpdateManifest.parse("""{"version":1,"models":[${bad.joinToString(",")}]}""", setOf("e2b"))
    assertEquals(0, offer!!.models.size)
  }

  @Test
  fun rejectsGarbageAndWrongVersion() {
    assertNull(UpdateManifest.parse("not json", emptySet()))
    assertNull(UpdateManifest.parse("""{"version":2}""", emptySet()))
  }
}
