package com.offlineai.assistant

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.chat.AttachNotice
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AttachNoticeTest {
  private val context: Application = ApplicationProvider.getApplicationContext()
  private val en = context.resources

  private fun arabic() =
    context.createConfigurationContext(
      Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar")) }
    ).resources

  @Test
  fun everythingAttachedSaysNothing() {
    assertNull(AttachNotice.forBatch(en, emptyList(), 0, 3))
  }

  @Test
  fun problemsAndLeftOutFilesAreBothTold() {
    assertEquals("a.zip can't be read yet.", AttachNotice.forBatch(en, listOf("a.zip can't be read yet."), 0, 3))
    assertEquals(
      "2 of the files could not be read. a.zip can't be read yet. " +
        "One file was left out: you can attach up to 3 files at a time.",
      AttachNotice.forBatch(en, listOf("a.zip can't be read yet.", "b.rar can't be read yet."), 1, 3),
    )
    assertEquals(
      "4 files were left out: you can attach up to 3 files at a time.",
      AttachNotice.forBatch(en, emptyList(), 4, 3),
    )
  }

  @Test
  fun longFilesSayOnlyTheFirstPartWasRead() {
    assertEquals(
      "Report.pdf is long, so only its first part (about 20,000 words) was read.",
      AttachNotice.partRead(en, "Report.pdf", 120_000),
    )
    assertEquals(true, AttachNotice.reachedLimit(119_000, 120_000))
    assertEquals(false, AttachNotice.reachedLimit(40_000, 120_000))
  }

  @Test
  fun inArabicTheNumbersStayWestern() {
    val ar = arabic()
    assertEquals(
      "Report.pdf طويل، لذا قُرئ جزؤه الأول فقط (نحو 20,000 كلمة).",
      AttachNotice.partRead(ar, "Report.pdf", 120_000),
    )
    assertEquals(
      "تُركت 4 ملفات: يمكنك إرفاق 3 ملفات كحد أقصى في كل مرة.",
      AttachNotice.forBatch(ar, emptyList(), 4, 3),
    )
  }
}
