package com.offlineai.assistant

import com.offlineai.assistant.chat.Profile
import com.offlineai.assistant.chat.RememberThis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RememberThisTest {
  @Test
  fun findsTheFactInEnglish() {
    assertEquals("My car is a Suzuki Swift.", RememberThis.fact("Remember that my car is a Suzuki Swift"))
    assertEquals("I'm vegetarian.", RememberThis.fact("please remember: I'm vegetarian."))
    assertEquals("I work in Dubai Marina.", RememberThis.fact("Keep in mind that I work in Dubai Marina!"))
    assertEquals("My son is called Leo.", RememberThis.fact("Note that  my son\nis called Leo"))
  }

  @Test
  fun findsTheFactInArabic() {
    assertEquals("أنني نباتي.", RememberThis.fact("تذكر أنني نباتي"))
    assertEquals("سيارتي سوزوكي سويفت.", RememberThis.fact("من فضلك تذكّر أن سيارتي سوزوكي سويفت"))
  }

  @Test
  fun ignoresMessagesThatAreNotFacts() {
    assertNull(RememberThis.fact("Remember that film we talked about?"))
    assertNull(RememberThis.fact("Do you remember my name?"))
    assertNull(RememberThis.fact("remember to buy milk"))
    assertNull(RememberThis.fact("How do I remember that many names?"))
    assertNull(RememberThis.fact("تذكر ماذا قلت؟"))
    assertNull(RememberThis.fact("Remember that " + "x".repeat(300)))
  }

  @Test
  fun addsOnANewLineWithoutRepeating() {
    val first = RememberThis.add("", "I'm vegetarian.", 100)
    assertEquals(RememberThis.Result.Added("I'm vegetarian."), first)
    val second = RememberThis.add("I'm vegetarian.", "My car is a Swift.", 100)
    assertEquals(RememberThis.Result.Added("I'm vegetarian.\nMy car is a Swift."), second)
    assertEquals(RememberThis.Result.Already, RememberThis.add("I'm vegetarian.\nMy car is a Swift.", "my car is a swift", 100))
    assertEquals(RememberThis.Result.NoRoom, RememberThis.add("x".repeat(95), "Too long.", 100))
  }

  @Test
  fun everyRememberedLineReachesTheModel() {
    val text = Profile(notes = "I'm vegetarian.\nMy car is a Swift.").systemAddition()
    assertTrue(text.contains("\"I'm vegetarian.; My car is a Swift.\""))
  }
}
