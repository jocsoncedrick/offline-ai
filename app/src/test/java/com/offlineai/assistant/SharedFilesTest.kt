package com.offlineai.assistant

import android.app.Application
import android.content.Intent
import android.net.Uri
import com.offlineai.assistant.chat.SharedFile
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Photos and files shared from other apps, one or several at once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SharedFilesTest {
  private val photo = Uri.parse("content://gallery/1")
  private val photo2 = Uri.parse("content://gallery/2")
  private val pdf = Uri.parse("content://files/report.pdf")

  @Test fun onePhoto() {
    val intent = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, photo)
    assertEquals(listOf(SharedFile(photo, true)), SharedFile.fromIntent(intent))
  }

  @Test fun severalFilesOfMixedKinds() {
    val intent =
      Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType("*/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(photo, pdf, photo2, photo))
    val types = mapOf(photo to "image/png", photo2 to "image/jpeg", pdf to "application/pdf")
    assertEquals(
      listOf(SharedFile(photo, true), SharedFile(pdf, false), SharedFile(photo2, true)),
      SharedFile.fromIntent(intent) { types[it] },
    )
  }

  @Test fun textOnlyHasNoFiles() {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Hello")
    assertEquals(emptyList<SharedFile>(), SharedFile.fromIntent(intent))
  }
}
