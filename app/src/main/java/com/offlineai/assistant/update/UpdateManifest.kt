package com.offlineai.assistant.update

import com.offlineai.assistant.chat.Templates
import com.offlineai.assistant.model.ModelSpec
import org.json.JSONObject

/** A prompt template offered by the update file. */
data class OfferedTemplate(val title: String, val text: String)

/** What a successful read of the update file holds. */
data class UpdateOffer(val models: List<ModelSpec>, val templates: List<OfferedTemplate>)

/**
 * Reads and strictly checks the small update file. The file only ever carries data
 * (model download details and template text), never code. Anything that looks wrong is
 * dropped, so a damaged or tampered file cannot make the app misbehave.
 */
object UpdateManifest {
  const val MAX_BYTES = 100_000
  private const val MAX_TEMPLATES = 20
  private const val MAX_MODELS = 3
  private val ID = Regex("[a-z0-9_-]{1,24}")
  private val REPO = Regex("[A-Za-z0-9_.-]{1,64}/[A-Za-z0-9_.-]{1,96}")
  private val COMMIT = Regex("[0-9a-f]{40}")
  private val SHA256 = Regex("[0-9a-f]{64}")
  private val FILE = Regex("[A-Za-z0-9_.-]{1,96}\\.litertlm")

  /** @return null when the text is not a readable update file. */
  fun parse(json: String, reservedIds: Set<String>): UpdateOffer? {
    if (json.length > MAX_BYTES) return null
    return try {
      val root = JSONObject(json)
      if (root.optInt("version") != 1) return null
      val models = mutableListOf<ModelSpec>()
      root.optJSONArray("models")?.let { arr ->
        for (i in 0 until minOf(arr.length(), MAX_MODELS)) {
          val o = arr.optJSONObject(i) ?: continue
          val spec =
            ModelSpec(
              id = o.optString("id"),
              displayName = o.optString("displayName").trim(),
              repo = o.optString("repo"),
              commit = o.optString("commit"),
              fileName = o.optString("fileName"),
              sizeBytes = o.optLong("sizeBytes"),
              minRamGb = o.optInt("minRamGb"),
              sha256 = o.optString("sha256").lowercase(),
            )
          val ok =
            ID.matches(spec.id) &&
              spec.id !in reservedIds &&
              spec.displayName.length in 1..40 &&
              REPO.matches(spec.repo) &&
              COMMIT.matches(spec.commit) &&
              FILE.matches(spec.fileName) &&
              // The finished download is checked against this, so a model without it is never offered.
              SHA256.matches(spec.sha256.orEmpty()) &&
              spec.sizeBytes in 100_000_000L..16_000_000_000L &&
              spec.minRamGb in 1..64
          if (ok && models.none { it.id == spec.id }) models.add(spec)
        }
      }
      val templates = mutableListOf<OfferedTemplate>()
      root.optJSONArray("templates")?.let { arr ->
        for (i in 0 until minOf(arr.length(), MAX_TEMPLATES)) {
          val o = arr.optJSONObject(i) ?: continue
          val text = o.optString("text").trim()
          if (text.isEmpty() || text.length > Templates.MAX_TEXT) continue
          val title = o.optString("title").trim().take(Templates.MAX_TITLE)
          templates.add(OfferedTemplate(title.ifEmpty { Templates.titleFor(text) }, text))
        }
      }
      UpdateOffer(models, templates)
    } catch (e: Exception) {
      null
    }
  }
}
