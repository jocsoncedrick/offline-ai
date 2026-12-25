package com.offlineai.assistant

import com.offlineai.assistant.chat.AnswerEnding
import com.offlineai.assistant.chat.Calculations
import com.offlineai.assistant.chat.RepeatGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerEndingTest {
  private val invoices = (1..60).joinToString("\n") { "$it. Invoice INV-${2000 + it}: ${it * 137} AED, due on ${it % 28 + 1} March" }

  @Test
  fun anAnswerCutOffInTheMiddleOfALineIsNoticed() {
    val cut = invoices.take(2900) + "\n61. Invoice INV-20"
    assertTrue(AnswerEnding.ranOut(cut, "", pieces = 700, room = 1024))
    // Every token used: cut off, even though the last line happens to end with a full stop.
    assertTrue(AnswerEnding.ranOut("All done.", "", pieces = 1023, room = 1024))
    // The reasoning uses the same room.
    assertTrue(AnswerEnding.ranOut("The best option is the", "Let me think. ".repeat(400), pieces = 0, room = 2048))
  }

  @Test
  fun anOrdinaryAnswerIsLeftAlone() {
    assertFalse(AnswerEnding.ranOut("Paris", "", pieces = 2, room = 1024))
    assertFalse(AnswerEnding.ranOut("Pack these:\n- Hat\n- Sunscreen", "", pieces = 12, room = 1024))
    assertFalse(AnswerEnding.ranOut(invoices.take(2900) + "\nThat is all of them.", "", pieces = 800, room = 1024))
    assertFalse(AnswerEnding.ranOut("", "Thinking", pieces = 1024, room = 1024))
  }

  @Test
  fun whatCountsAsAnEnding() {
    for (t in listOf("Done.", "هل تريد المزيد؟", "| Total | 1,650 |", "**1,650 AED**", "See you soon 😊", "```\ncode\n```", "(about 5 km)")) {
      assertTrue(t, AnswerEnding.looksFinished(t))
    }
    for (t in listOf("and then the", "1,", "the figure is 12", "```\nval x = 1.", "the following:", "ثم ذهبنا إلى")) {
      assertFalse(t, AnswerEnding.looksFinished(t))
    }
  }

  @Test
  fun aStuckAnswerIsNoticedAndTrimmedToOneCopy() {
    val start = "Here is the plan.\n"
    val line = "Drive to the beach early and bring enough water for everyone.\n"
    val stuck = start + line.repeat(9) + "Drive to the be"
    assertTrue(RepeatGuard.stuck(stuck))
    assertEquals(start + line.trim(), RepeatGuard.trimmed(stuck))
    // Several lines that come round again and again.
    val verse = "We checked the first shop.\nThe price was the same as before.\nSo we went to the next one.\n"
    assertEquals(start + verse.trim(), RepeatGuard.trimmed(start + verse.repeat(6)))
    // One word.
    assertTrue(RepeatGuard.stuck("It is " + "very ".repeat(60)))
  }

  @Test
  fun aStuckListThatKeepsCountingIsNoticedToo() {
    val list = (1..14).joinToString("\n") { "$it. Check the tyre pressure before you leave for the desert" }
    assertTrue(RepeatGuard.stuck("Before you go:\n$list"))
    assertEquals("Before you go:\n1. Check the tyre pressure before you leave for the desert", RepeatGuard.trimmed("Before you go:\n$list"))
  }

  @Test
  fun ordinaryWritingIsNeverStuck() {
    val timesTable = (1..20).joinToString("\n") { "7 x $it = ${7 * it}" }
    val payments = (1..24).joinToString("\n") { "| Month $it | 1,250.00 AED | ${240 - it}.00 AED |" }
    val emptyTable = "| Name | Date | Signed |\n|---|---|---|\n" + "|  |  |  |\n".repeat(20)
    for (t in listOf(invoices, timesTable, payments, emptyTable, "Ha ha ha ha ha ha!", "- Yes\n".repeat(8), "-".repeat(300))) {
      assertFalse(t.take(40), RepeatGuard.stuck(t))
      assertEquals(t, RepeatGuard.trimmed(t))
    }
  }

  @Test
  fun aRepeatThatWasAskedForIsKept() {
    assertTrue(RepeatGuard.askedFor("Write \"I will not be late\" 50 times"))
    assertTrue(RepeatGuard.askedFor("Repeat this number exactly: 1122334455"))
    assertTrue(RepeatGuard.askedFor("اكتب الجملة 20 مرة"))
    assertFalse(RepeatGuard.askedFor("What time is it in London?"))
  }

  @Test
  fun theSameSumIsListedOnce() {
    val list = mutableListOf<String>()
    Calculations.add(list, "5 miles to km = 8.0467 km")
    Calculations.add(list, "5 mi to km = 8.0467 km")
    Calculations.add(list, "5 * 1.60934 = 8.0467")
    assertEquals(listOf("5 miles to km = 8.0467 km"), list)
    Calculations.add(list, "8.0467 / 2 = 4.02335")
    assertEquals(2, list.size)
    // Said in the app's own words, with the working in brackets.
    val vat = mutableListOf("17.50 (5% VAT on 350)")
    Calculations.add(vat, "350 * 0.05 = 17.5")
    assertEquals(1, vat.size)
    val times = mutableListOf("9:00 am + 1 hour = 10:00 am")
    Calculations.add(times, "9:00 am + 1 hour 15 minutes = 10:15 am")
    Calculations.add(times, "a = 5 days")
    Calculations.add(times, "b = 5 weeks")
    assertEquals(4, times.size)
  }
}
