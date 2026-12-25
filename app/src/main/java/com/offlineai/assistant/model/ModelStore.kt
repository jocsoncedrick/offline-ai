package com.offlineai.assistant.model

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Keeps track of which model files are on the phone and which one is in use.
 * Model files live in the app's private storage, where other apps cannot read them.
 */
class ModelStore(context: Context) {
  private val prefs = context.getSharedPreferences("models", Context.MODE_PRIVATE)
  val dir: File = File(context.filesDir, "models").apply { mkdirs() }

  private val _active = MutableStateFlow(computeActive())
  /** The model the app should use right now, or null if none is downloaded yet. */
  val active: StateFlow<ModelSpec?> = _active

  private val _version = MutableStateFlow(0)
  /** Changes whenever a model is added or removed, so screens can refresh. */
  val version: StateFlow<Int> = _version

  fun file(spec: ModelSpec): File = File(dir, spec.fileName)

  /** The partly downloaded file. It only replaces [file] after it has been verified. */
  fun partFile(spec: ModelSpec): File = File(dir, spec.fileName + ".part")

  fun isInstalled(spec: ModelSpec): Boolean =
    prefs.getBoolean("verified_${spec.id}", false) && file(spec).exists()

  fun markInstalled(spec: ModelSpec) {
    prefs.edit().putBoolean("verified_${spec.id}", true).commit()
    // A freshly downloaded optional model becomes the one in use.
    if (spec.id != Models.E2B.id) prefs.edit().putString("preferred", spec.id).commit()
    refresh()
  }

  fun preferredId(): String? = prefs.getString("preferred", null)

  fun setPreferred(spec: ModelSpec) {
    prefs.edit().putString("preferred", spec.id).commit()
    refresh()
  }

  fun delete(spec: ModelSpec) {
    prefs.edit().putBoolean("verified_${spec.id}", false).commit()
    file(spec).delete()
    partFile(spec).delete()
    clearSpeedUpFiles(file(spec), dir)
    clearSpeedUpFiles(file(spec), fullPrecisionFolder(file(spec)))
    if (preferredId() == spec.id) prefs.edit().remove("preferred").commit()
    refresh()
  }

  /** Remembered details about the file being downloaded (its checksum and exact size). */
  fun expectedSha256(spec: ModelSpec): String? = prefs.getString("sha_${spec.id}", null)

  fun expectedSize(spec: ModelSpec): Long = prefs.getLong("size_${spec.id}", 0L)

  fun rememberExpected(spec: ModelSpec, sha256: String?, size: Long?) {
    val e = prefs.edit()
    if (sha256 != null) e.putString("sha_${spec.id}", sha256)
    if (size != null && size > 0) e.putLong("size_${spec.id}", size)
    e.commit()
  }

  fun refresh() {
    _active.value = computeActive()
    _version.value = _version.value + 1
  }

  private fun computeActive(): ModelSpec? {
    val preferred = Models.byId(prefs.getString("preferred", null))
    if (preferred != null && isInstalled(preferred)) return preferred
    return Models.all.firstOrNull { isInstalled(it) }
  }

  companion object {
    /**
     * Where the engine keeps its speed-up files for a model running at full precision. It doesn't
     * note which precision it made them for, so they can't sit with the half-precision ones, which
     * it keeps next to the model.
     */
    fun fullPrecisionFolder(model: File): File = File(model.parentFile, "full-precision")

    /**
     * Deletes the speed-up files the engine made for [model] in [folder]. It makes them again when needed.
     *
     * @param keepProcessors leaves the ones for the main processor, which don't depend on precision.
     */
    fun clearSpeedUpFiles(model: File, folder: File?, keepProcessors: Boolean = false) {
      folder?.listFiles()?.forEach { f ->
        val made = f.name.startsWith(model.name) && f.name != model.name && !f.name.endsWith(".part")
        if (made && f.isFile && !(keepProcessors && f.name.endsWith(PROCESSOR_FILES))) f.delete()
      }
    }

    /** How the engine ends the names of the speed-up files it makes for the main processor. */
    private const val PROCESSOR_FILES = ".xnnpack_cache"
  }
}
