package com.offlineai.assistant

import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.ui.engineProblem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineProblemTest {
  @Test fun recognisesABrokenModelFile() {
    assertTrue(LlmEngine.looksLikeDamagedFile("Failed to create engine: INVALID_ARGUMENT: Invalid magic number or failed to read: x"))
    assertTrue(LlmEngine.looksLikeDamagedFile("Unexpected end of file while reading"))
    assertFalse(LlmEngine.looksLikeDamagedFile("Failed to create engine: INTERNAL: GPU delegate"))
    assertFalse(LlmEngine.looksLikeDamagedFile(null))
  }

  @Test fun explainsEachProblemPlainly() {
    val damaged = engineProblem(LlmEngine.State.Failed(false, "Invalid magic number", damaged = true))
    assertTrue(damaged.contains("Download it again"))
    val missing = engineProblem(LlmEngine.State.Failed(false, "The model file is missing.", damaged = true))
    assertTrue(missing.contains("Download it again"))
    val other = engineProblem(LlmEngine.State.Failed(false, "Failed to create engine: INTERNAL"))
    assertFalse(other.contains("INTERNAL"))
    assertTrue(engineProblem(LlmEngine.State.Failed(true, "oom")).contains("free memory"))
  }
}
