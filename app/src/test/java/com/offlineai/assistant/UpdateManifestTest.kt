package com.offlineai.assistant

import com.offlineai.assistant.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateManifestTest {
  private val commit = "a".repeat(40)

  private val sha = "0123456789abcdef".repeat(4)

  private fun model(id: String = "e9", repo: String = "litert-community/x", size: Long = 3_000_000_000L, sha256: String = sha) =
    """{"id":"$id","displayName":"Test","repo":"$repo","commit":"$commit","fileName":"m.litertlm","sizeBytes":$size,"minRamGb":8,"sha256":"$sha256"}"""

  @Test
  fun readsAGoodFile() {
    val offer =
      UpdateManifest.parse(
        """{"version":1,"models":[${model()}],"templates":[{"title":"T","text":"Hello"}]}""",
        setOf("e2b"),
      )
    assertNotNull(offer)
    assertEquals(1, offer!!.models.size)
    assertEquals(sha, offer.models[0].sha256)
    assertEquals("Hello", offer.templates[0].text)
  }

  @Test
  fun dropsBadModels() {
    val bad = listOf(model(id = "e2b"), model(repo = "evil host/x"), model(size = 5), model(sha256 = ""), model(sha256 = "abc"))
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
