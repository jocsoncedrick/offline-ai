package com.offlineai.assistant

import com.offlineai.assistant.download.DownloadEta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadEtaTest {
  private val mb = 1024L * 1024

  @Test fun speedIsSmoothed() {
    val first = DownloadEta.speed(null, 0, 0, 10 * mb, 1000)!!
    assertEquals(10.0 * mb, first, 1.0)
    val second = DownloadEta.speed(first, 10 * mb, 1000, 10 * mb, 2000)!!
    assertEquals(7.0 * mb, second, 1.0)
    assertEquals(second, DownloadEta.speed(second, 10 * mb, 2000, 11 * mb, 2100)!!, 0.0)
  }

  @Test fun timeLeftReadsNaturally() {
    assertNull(DownloadEta.text(100 * mb, null))
    assertEquals("Less than a minute left", DownloadEta.text(30 * mb, mb.toDouble()))
    assertEquals("About 1 minute left", DownloadEta.text(60 * mb, mb.toDouble()))
    assertEquals("About 12 minutes left", DownloadEta.text(700 * mb, mb.toDouble()))
    assertEquals("About 1 hour left", DownloadEta.text(3600 * mb, mb.toDouble()))
    assertEquals("About 2 hours 5 minutes left", DownloadEta.text(7500 * mb, mb.toDouble()))
    assertEquals("More than a day left", DownloadEta.text(200_000 * mb, mb.toDouble()))
  }
}
