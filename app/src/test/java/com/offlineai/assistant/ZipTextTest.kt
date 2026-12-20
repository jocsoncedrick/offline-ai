package com.offlineai.assistant

import com.offlineai.assistant.chat.ZipText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ZipTextTest {
  private fun zip(vararg files: Pair<String, ByteArray>): ByteArrayInputStream {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { z ->
      for ((name, body) in files) {
        z.putNextEntry(ZipEntry(name))
        z.write(body)
        z.closeEntry()
      }
    }
    return ByteArrayInputStream(bytes.toByteArray())
  }

  @Test
  fun whatsAppExportGivesTheChatAndCountsPictures() {
    val text =
      ZipText.extract(
        zip(
          "_chat.txt" to "[20/12/2026, 09:14] Sara: Dinner at 8?\n[20/12/2026, 09:15] Mark: Yes".toByteArray(),
          "IMG-001.jpg" to byteArrayOf(1, 2, 3),
          "PTT-002.opus" to byteArrayOf(4, 5),
        ),
        10_000,
      )
    assertEquals(
      "File: _chat.txt\n[20/12/2026, 09:14] Sara: Dinner at 8?\n[20/12/2026, 09:15] Mark: Yes\n\n" +
        "(2 other files in the archive, such as pictures, could not be read.)",
      text,
    )
  }

  @Test
  fun folderOfNotesSkipsMacCopiesAndReadsUnicodeFiles() {
    val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "ملاحظة".toByteArray(Charsets.UTF_16LE)
    val text =
      ZipText.extract(
        zip(
          "notes/a.md" to "# Plan\nBuy tickets".toByteArray(),
          "__MACOSX/notes/._a.md" to byteArrayOf(0, 1, 2),
          "notes/b.txt" to utf16,
        ),
        10_000,
      )
    assertEquals("File: notes/a.md\n# Plan\nBuy tickets\n\nFile: notes/b.txt\nملاحظة", text)
  }

  @Test
  fun invitesAndContactsInsideAZipAreReadAsLines() {
    val text =
      ZipText.extract(
        zip(
          "invite.ics" to
            "BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Dinner\nDTSTART:20261224T153000Z\nEND:VEVENT\nEND:VCALENDAR\n"
              .toByteArray(),
          "sara.vcf" to "BEGIN:VCARD\nFN:Sara Ali\nTEL:+971 50 000 0000\nEND:VCARD\n".toByteArray(),
        ),
        10_000,
      )
    assertEquals(
      "File: invite.ics\nEvent: Dinner\nWhen: 2026-12-24 15:30 UTC\n\n" +
        "File: sara.vcf\nContact: Sara Ali\nPhone: +971 50 000 0000",
      text,
    )
  }

  @Test
  fun archiveWithNoTextGivesNothing() {
    assertNull(ZipText.extract(zip("photo.jpg" to byteArrayOf(1, 2)), 100))
  }
}
