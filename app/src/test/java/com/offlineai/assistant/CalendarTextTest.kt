package com.offlineai.assistant

import com.offlineai.assistant.chat.CalendarText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarTextTest {
  private val invite =
    "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VTIMEZONE\r\nTZID:Asia/Dubai\r\nEND:VTIMEZONE\r\n" +
      "BEGIN:VEVENT\r\nSUMMARY:Project review\\, phase 2\r\n" +
      "DTSTART;TZID=Asia/Dubai:20261221T100000\r\nDTEND;TZID=Asia/Dubai:20261221T113000\r\n" +
      "LOCATION:Office 4\\, Dubai Marina\r\n" +
      "ORGANIZER;CN=\"Sara Ali\":mailto:sara@example.com\r\n" +
      "ATTENDEE;CN=Omar;ROLE=REQ-PARTICIPANT:mailto:omar@example.com\r\n" +
      "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20270131T000000Z\r\n" +
      "DESCRIPTION:Bring the budget.\\nAgenda to follow and a long line that\r\n  goes on.\r\n" +
      "END:VEVENT\r\nEND:VCALENDAR\r\n"

  @Test
  fun readsAnInviteAsPlainLines() {
    assertTrue(CalendarText.isCalendar(invite))
    assertEquals(
      "Event: Project review, phase 2\n" +
        "When: 2026-12-21 10:00 to 11:30 (Asia/Dubai)\n" +
        "Where: Office 4, Dubai Marina\n" +
        "Organiser: Sara Ali <sara@example.com>\n" +
        "Guests: Omar <omar@example.com>\n" +
        "Repeats: weekly on Monday, Wednesday until 2027-01-31\n" +
        "Details: Bring the budget.\nAgenda to follow and a long line that goes on.",
      CalendarText.extract(invite, 10_000),
    )
  }

  @Test
  fun allDayAndUtcEvents() {
    val ics = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:National Day\nDTSTART;VALUE=DATE:20261202\n" +
      "DTEND;VALUE=DATE:20261204\nEND:VEVENT\nBEGIN:VEVENT\nSUMMARY:Call\nDTSTART:20261222T060000Z\n" +
      "DTEND:20261222T063000Z\nSTATUS:CANCELLED\nEND:VEVENT\nEND:VCALENDAR\n"
    assertEquals(
      "Event: National Day\nWhen: 2026-12-02 to 2026-12-03 (all day)\n\n" +
        "Event: Call\nWhen: 2026-12-22 06:00 to 06:30 UTC\nStatus: cancelled",
      CalendarText.extract(ics, 10_000),
    )
  }

  @Test
  fun readsAContactCard() {
    val vcf = "BEGIN:VCARD\nVERSION:3.0\nN:Ali;Sara;;;\nFN:Sara Ali\nORG:Marina Co;Sales\n" +
      "TEL;TYPE=CELL:+971 50 123 4567\nEMAIL;TYPE=WORK:sara@example.com\n" +
      "ADR;TYPE=WORK:;;Building 4;Dubai;;;UAE\nEND:VCARD\n"
    assertTrue(CalendarText.isContact(vcf))
    assertFalse(CalendarText.isCalendar(vcf))
    assertEquals(
      "Contact: Sara Ali\nOrganisation: Marina Co Sales\nPhone: +971 50 123 4567 (mobile)\n" +
        "Email: sara@example.com (work)\nAddress: Building 4, Dubai, UAE",
      CalendarText.extract(vcf, 10_000),
    )
  }
}
