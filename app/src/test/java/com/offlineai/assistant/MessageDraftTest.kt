package com.offlineai.assistant

import android.content.Intent
import com.offlineai.assistant.chat.MessageDraft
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
class MessageDraftTest {
  @Test
  fun readsTheMessageAndDropsTheAiChat() {
    val d =
      MessageDraft.from(
        "Write a WhatsApp message to my landlord saying the AC is broken",
        "Here's a message you can send:\n\n\"Hi Ahmed, the AC in the flat stopped working last night. Could someone come and look at it this week? Thank you.\"\n\n---\n\nWant it more formal?",
      )!!
    assertTrue(d.text.startsWith("Hi Ahmed"))
    assertTrue(d.text.endsWith("Thank you."))
    assertFalse(d.text.contains("formal"))
  }

  @Test
  fun onlyWhenAMessageWasAskedForAndNotAnEmail() {
    assertTrue(MessageDraft.wanted("what should I reply to her text message"))
    assertTrue(MessageDraft.wanted("اكتب رسالة واتساب لصديقي"))
    assertFalse(MessageDraft.wanted("Write an email message to HR"))
    assertFalse(MessageDraft.wanted("What is WhatsApp?"))
    assertNull(MessageDraft.from("What is the weather?", "Sunny and 30 degrees."))
  }

  @Test
  fun intentGoesToWhatsAppOrTheShareSheet() {
    val d = MessageDraft("Running 10 minutes late, sorry!")
    val wa = d.intent("com.whatsapp")
    assertEquals(Intent.ACTION_SEND, wa.action)
    assertEquals("com.whatsapp", wa.`package`)
    assertEquals("Running 10 minutes late, sorry!", wa.getStringExtra(Intent.EXTRA_TEXT))
    assertEquals(Intent.ACTION_CHOOSER, d.intent(null).action)
    assertEquals(d, MessageDraft.fromJson(d.toJson()))
  }

  @Test
  fun noButtonForQuestionsAboutAMessage() {
    assertFalse(MessageDraft.wanted("Should I reply to this WhatsApp message from my boss?"))
    assertFalse(MessageDraft.wanted("What does this text message mean?"))
    assertTrue(MessageDraft.wanted("Help me reply to this WhatsApp message from my boss"))
  }
}
