package com.offlineai.assistant

import android.content.Intent
import com.offlineai.assistant.chat.EmailDraft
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
class EmailDraftTest {
  private val answer =
    "Here's a draft you can use:\n\n**Subject:** Leave request\n\nDear HR team,\n\nI would like three days of leave next week.\n\nThank you,\nMark\n\n---\n\nWant me to make it more formal?"

  @Test
  fun readsSubjectAndBodyAndDropsTheAiChat() {
    val d = EmailDraft.from("Write an email to hr@example.com asking for leave", answer)!!
    assertEquals("Leave request", d.subject)
    assertTrue(d.body.startsWith("Dear HR team"))
    assertTrue(d.body.endsWith("Mark"))
    assertFalse(d.body.contains("formal"))
    assertEquals(listOf("hr@example.com"), d.to)
  }

  @Test
  fun onlyWhenAnEmailWasAskedFor() {
    assertNull(EmailDraft.from("What is the capital of the UAE?", answer))
    assertNull(EmailDraft.from("What does my email say?", answer))
    assertTrue(EmailDraft.wanted("draft a reply email to my landlord"))
    assertTrue(EmailDraft.wanted("اكتب إيميل لمديري"))
  }

  @Test
  fun neverInventsAddresses() {
    val d = EmailDraft.from("Write an email to my manager", "Subject: Hi\n\nTo: boss@made-up.com\nPlease see the report attached today.")!!
    assertTrue(d.to.isEmpty())
  }

  @Test
  fun arabicSubjectAndNoSubject() {
    val ar = EmailDraft.from("اكتب ايميل للمدير", "الموضوع: طلب إجازة\n\nالسيد المدير المحترم،\nأرجو الموافقة على إجازة لمدة ثلاثة أيام.")!!
    assertEquals("طلب إجازة", ar.subject)
    val none = EmailDraft.from("compose an email thanking the team", "Hi team,\n\nThank you all for the hard work this month.")!!
    assertEquals("", none.subject)
    assertTrue(none.body.startsWith("Hi team"))
  }

  @Test
  fun intentFillsTheEmailApp() {
    val i = EmailDraft("Leave request", "Dear HR,\n\nThree days please.", listOf("hr@example.com")).intent()
    assertEquals(Intent.ACTION_SENDTO, i.action)
    assertTrue(i.data.toString().startsWith("mailto:hr@example.com?subject=Leave%20request&body="))
    assertEquals("Leave request", i.getStringExtra(Intent.EXTRA_SUBJECT))
    assertEquals("Dear HR,\n\nThree days please.", i.getStringExtra(Intent.EXTRA_TEXT))
    val back = EmailDraft.fromJson(EmailDraft("S", "Body text here", listOf("a@b.co")).toJson())
    assertEquals(EmailDraft("S", "Body text here", listOf("a@b.co")), back)
  }
}
