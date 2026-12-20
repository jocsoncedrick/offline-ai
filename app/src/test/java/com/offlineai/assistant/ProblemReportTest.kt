package com.offlineai.assistant

import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ProblemReportTest {
  @Test
  fun causes() {
    val fg = RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    val bg = RunningAppProcessInfo.IMPORTANCE_CACHED
    assertEquals(ProblemReport.Cause.CRASH, ProblemReport.cause(ApplicationExitInfo.REASON_CRASH, fg))
    assertEquals(ProblemReport.Cause.CRASH, ProblemReport.cause(ApplicationExitInfo.REASON_CRASH_NATIVE, bg))
    assertEquals(ProblemReport.Cause.FROZE, ProblemReport.cause(ApplicationExitInfo.REASON_ANR, fg))
    assertEquals(ProblemReport.Cause.MEMORY, ProblemReport.cause(ApplicationExitInfo.REASON_LOW_MEMORY, fg))
    assertEquals(
      ProblemReport.Cause.MEMORY,
      ProblemReport.cause(ApplicationExitInfo.REASON_LOW_MEMORY, RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE),
    )
    // Android closing an app nobody is using is normal, not a problem.
    assertNull(ProblemReport.cause(ApplicationExitInfo.REASON_LOW_MEMORY, bg))
    assertNull(ProblemReport.cause(ApplicationExitInfo.REASON_USER_REQUESTED, fg))
    assertNull(ProblemReport.cause(ApplicationExitInfo.REASON_EXIT_SELF, fg))
  }

  @Test
  fun traceLeavesOutMessages() {
    val error =
      IllegalStateException("my secret question about my salary", NumberFormatException("For input string: \"ali@x.com\""))
    val trace = ProblemReport.trace(error)
    assertTrue(trace.startsWith("java.lang.IllegalStateException\n"))
    assertTrue(trace.contains("Caused by: java.lang.NumberFormatException"))
    assertTrue(trace.contains("    at com.offlineai.assistant.ProblemReportTest"))
    assertFalse(trace.contains("salary"))
    assertFalse(trace.contains("ali@x.com"))
  }

  @Test
  fun detailsSayWhatHappened() {
    val text =
      ProblemReport.details(
        cause = ProblemReport.Cause.MEMORY,
        at = 0L,
        appVersion = "0.1.0 (1)",
        reason = "LOW_MEMORY",
        description = null,
        memoryMb = 11800,
        pssMb = 4200,
        rssMb = 4600,
        trace = null,
      )
    assertTrue(text.contains("ran low on memory"))
    assertTrue(text.contains("Phone memory: 11800 MB"))
    assertTrue(text.contains("App version: 0.1.0 (1)"))
    assertFalse(text.contains("Where it happened"))
  }
}
