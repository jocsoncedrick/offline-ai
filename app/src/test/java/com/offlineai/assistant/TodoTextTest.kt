package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.chat.TodoText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoTextTest {
  @Test fun aCommaListBecomesOneItemPerLine() {
    val text = "need to renew emirates id before 15 jan, car service due, pay DEWA, book dentist"
    assertEquals(
      listOf("need to renew emirates id before 15 jan", "car service due", "pay DEWA", "book dentist"),
      TodoText.items(text),
    )
    val prompt = Prompts.build(QuickAction.TODO, text)
    assertTrue(prompt.contains("The text has 4 items"))
    assertTrue(prompt.endsWith("Text:\n- need to renew emirates id before 15 jan\n- car service due\n- pay DEWA\n- book dentist"))
  }

  @Test fun shortTextsLinesAndNumbersStayAsTheyAre() {
    assertNull(TodoText.items("call the landlord on Monday"))
    assertNull(TodoText.items("buy milk, eggs"))
    assertNull(TodoText.items("pay rent\ncall mum, dad, Sara"))
    assertEquals(listOf("pay 1,500 rent", "call mum", "book gym"), TodoText.items("pay 1,500 rent, call mum, book gym."))
  }

  @Test fun arabicCommasSplitToo() {
    assertEquals(listOf("تجديد الهوية", "دفع ديوا", "حجز طبيب الأسنان"), TodoText.items("تجديد الهوية، دفع ديوا، حجز طبيب الأسنان"))
  }
}
