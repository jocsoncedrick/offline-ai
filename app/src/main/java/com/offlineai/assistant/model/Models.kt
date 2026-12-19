package com.offlineai.assistant.model

/**
 * One downloadable AI model file.
 *
 * The download address is pinned to an exact version ([commit]) of the file on
 * Hugging Face, so the app always gets the same file that was tested.
 */
data class ModelSpec(
  val id: String,
  val displayName: String,
  val repo: String,
  val commit: String,
  val fileName: String,
  val sizeBytes: Long,
  val minRamGb: Int,
) {
  val url: String
    get() = "https://huggingface.co/$repo/resolve/$commit/$fileName?download=true"
}

/** The models this app can use. Values come from Google's AI Edge Gallery model list. */
object Models {
  val E2B =
    ModelSpec(
      id = "e2b",
      displayName = "Gemma 4 E2B",
      repo = "litert-community/gemma-4-E2B-it-litert-lm",
      commit = "6e5c4f1e395deb959c494953478fa5cec4b8008f",
      fileName = "gemma-4-E2B-it.litertlm",
      sizeBytes = 2_588_147_712L,
      minRamGb = 8,
    )

  val E4B =
    ModelSpec(
      id = "e4b",
      displayName = "Gemma 4 E4B",
      repo = "litert-community/gemma-4-E4B-it-litert-lm",
      commit = "28299f30ee4d43294517a4ac93abd6163412f07f",
      fileName = "gemma-4-E4B-it.litertlm",
      sizeBytes = 3_659_530_240L,
      minRamGb = 12,
    )

  /** The models built into the app. */
  val builtIn = listOf(E2B, E4B)

  /** Newer models the weekly update check has offered. */
  @Volatile private var extra: List<ModelSpec> = emptyList()

  val all: List<ModelSpec>
    get() = builtIn + extra

  fun setExtra(list: List<ModelSpec>) {
    extra = list.filter { e -> builtIn.none { it.id == e.id } }
  }

  fun byId(id: String?): ModelSpec? = all.firstOrNull { it.id == id }
}
