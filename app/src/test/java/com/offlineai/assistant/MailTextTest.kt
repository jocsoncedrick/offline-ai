package com.offlineai.assistant

import com.offlineai.assistant.chat.MailText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MailTextTest {
  private fun bytes(name: String): ByteArray =
    javaClass.classLoader!!.getResourceAsStream("files/$name")!!.use { it.readBytes() }

  @Test fun readsAnEmailWithPlainAndWebVersionsAndAFile() {
    val text = MailText.extractEml(bytes("renewal.eml"), 10_000)!!
    val lines = text.lines()
    assertEquals("Email: Lease renewal \u2013 sign by Thursday", lines[0])
    assertEquals("From: Sara Ahmed \u2708 <sara@example.com>", lines[1])
    assertEquals("To: Mark <mark@example.com>", lines[2])
    assertEquals("Cc: Omar <omar@example.com>, Lina <lina@example.com>", lines[3])
    assertEquals("Date: 21 Dec 2026, 10:15 +04:00", lines[4])
    assertEquals("Attached files: L\u00e9a lease.pdf", lines[5])
    // The plain version is used, decoded from quoted-printable, and not the web version.
    assertTrue(text.contains("renew the lease for 85,000 dirhams a year, paid in four cheques."))
    assertTrue(text.contains("Can you sign by Thursday 24 December?"))
    assertFalse(text.contains("web version"))
    assertFalse(text.contains("JVBER"))
  }

  @Test fun readsAWebPageOnlyEmail() {
    val text = MailText.extractEml(bytes("offers.eml"), 10_000)!!
    assertTrue(text.startsWith("Email: \u0639\u0631\u0648\u0636 \u062f\u064a\u0633\u0645\u0628\u0631\n"))
    assertTrue(text.contains("Date: 20 Dec 2026, 08:00 +00:00"))
    assertTrue(text.contains("December offers"))
    assertTrue(text.contains("Two coffees for 20 dirhams"))
    assertFalse(text.contains("Ignore me"))
    assertFalse(text.contains("p{}"))
  }

  @Test fun plainTextIsNotAnEmail() {
    assertNull(MailText.extractEml("Shopping list\n\nmilk\neggs".toByteArray(), 1000))
  }

  @Test fun readsAnOutlookMessage() {
    val text = bytes("quote.msg").inputStream().use { MailText.extractMsg(it, 10_000) }!!
    val lines = text.lines()
    assertEquals("Email: Quote for the AC service", lines[0])
    assertEquals("From: Cool Air Services <quotes@coolair.example>", lines[1])
    assertEquals("To: Mark", lines[2])
    assertTrue(lines[3].startsWith("Date: 21 Dec 2026, "))
    assertEquals("Attached files: quote.pdf, PHOTO~1.JPG", lines[4])
    assertTrue(text.contains("Servicing 3 split units costs 450 dirhams plus 5% VAT."))
  }

  @Test fun readsAnOlderOutlookMessageWithOnlyAWebPage() {
    val text = bytes("booking.msg").inputStream().use { MailText.extractMsg(it, 10_000) }!!
    assertTrue(text.startsWith("Email: Caf\u00e9 booking\n"))
    // An Exchange address is not an email address, so only the name is shown.
    assertTrue(text.contains("\nFrom: Booking Desk\n"))
    assertTrue(text.contains("Your table at the caf\u00e9 is booked for 8 pm."))
  }

  @Test fun anOldWordFileIsNotAnOutlookMessage() {
    assertNull(bytes("tenancy.doc").inputStream().use { MailText.extractMsg(it, 1000) })
  }

  @Test fun longMessagesAreCut() {
    val text = MailText.extractEml(bytes("renewal.eml"), 60)!!
    assertEquals(60, text.length)
  }
}
