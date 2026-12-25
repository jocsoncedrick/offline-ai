package com.offlineai.assistant

import android.graphics.Bitmap
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.offlineai.assistant.chat.AnswerSpeed
import com.offlineai.assistant.chat.CalendarEvent
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.model.Models
import com.offlineai.assistant.ui.MESSAGE_BOX_TAG
import com.offlineai.assistant.web.WebSource
import com.offlineai.assistant.web.WebUse
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walks through every screen of the app and takes a picture of each, in light, dark and Arabic, on a
 * virtual phone set to the size of a real one (see .github/workflows/screen-tour.yml). It is for
 * looking at, before and after a change to the design. A step that can't be done is noted and the
 * tour goes on, so one changed button doesn't lose all the other pictures; the test fails at the end.
 * Skipped unless asked for with "-e tour true".
 */
@RunWith(AndroidJUnit4::class)
class ScreenTour {
  @get:Rule(order = 0) val permissions: org.junit.rules.TestRule = allowNotifications()

  @get:Rule(order = 1) val compose = createEmptyComposeRule()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val app: OfflineAiApp
    get() = instrumentation.targetContext.applicationContext as OfflineAiApp

  private val folder by lazy { File(app.getExternalFilesDir(null), "tour").apply { mkdirs() } }
  private val missed = mutableListOf<String>()
  private var scenario: ActivityScenario<MainActivity>? = null
  private var prefix = ""

  @Before fun startClean() {
    assumeTrue(InstrumentationRegistry.getArguments().getString("tour") == "true")
    runBlocking { app.chats.deleteAll() }
    app.getSharedPreferences("models", 0).edit().clear().commit()
    app.modelStore.file(Models.E2B).delete()
    app.modelStore.refresh()
    app.webSettings.setAuto(false)
    app.getSharedPreferences("chat_options", 0).edit().putBoolean("think_harder", false).commit()
    app.profileStore.save(com.offlineai.assistant.chat.Profile(name = "Sam"))
  }

  @After fun close() {
    scenario?.close()
    com.offlineai.assistant.model.Heat.statusForTests = null
    com.offlineai.assistant.model.Battery.powerForTests = null
    com.offlineai.assistant.model.Device.mobileDataForTests = null
    Languages.set(app, AppLanguage.SYSTEM)
    app.theme.set(ThemeMode.LIGHT)
    if (missed.isNotEmpty()) {
      File(folder, "missed.txt").appendText(missed.joinToString("\n", postfix = "\n") { "$prefix: $it" })
    }
    assertTrue("Couldn't do: $missed", missed.isEmpty())
  }

  @Test fun light() = tour("light", ThemeMode.LIGHT)

  @Test fun dark() = tour("dark", ThemeMode.DARK)

  @Test
  fun arabic() {
    prefix = "arabic"
    app.theme.set(ThemeMode.LIGHT)
    Languages.set(app, AppLanguage.ARABIC)
    withStandInModel()
    seedChats()
    open()
    val words = Languages.wrap(app)
    step("01-welcome") { waitForTag(); picture(it) }
    step("02-side-menu") { tapLabel(words.getString(R.string.history_and_settings)); see(ARABIC_CHAT); picture(it) }
    step("03-answer") { tapText(ARABIC_CHAT); see("الشارقة"); picture(it) }
    step("04-tools") { tapLabel(words.getString(R.string.add_more)); see(words.getString(R.string.think_harder)); picture(it); back() }
    step("05-settings") {
      tapLabel(words.getString(R.string.history_and_settings))
      tapText(words.getString(R.string.settings_and_profile))
      Thread.sleep(800)
      pages(it, 3)
    }
  }

  private fun tour(name: String, mode: ThemeMode) {
    prefix = name
    app.theme.set(mode)
    val w = Languages.wrap(app)

    // The first start, before the model is on the phone.
    open()
    step("01-setup") { see("Off-Grid AI"); pages(it, 2) }
    scenario?.close()

    withStandInModel()
    seedChats()
    useStandIn { ANSWER }
    // As if the app had just been updated, so the card that says what is new shows once.
    app.getSharedPreferences("whats_new", 0).edit().putInt("seen", 0).commit()
    open()
    step("02-welcome-after-update") { waitForTag(); see(w.getString(R.string.whats_new_title)); picture(it) }
    step("02-welcome") { tapText(w.getString(R.string.got_it)); picture(it) }

    // The side menu and the menu of one chat.
    step("03-side-menu") { tapLabel(w.getString(R.string.history_and_settings)); see(RICH_CHAT); picture(it) }
    step("04-chat-menu") {
      compose.onAllNodes(hasText(RICH_CHAT)).onFirst().performTouchInput { longClick() }
      see(w.getString(R.string.rename))
      picture(it)
    }
    step("05-rename") { tapText(w.getString(R.string.rename)); see(w.getString(R.string.rename_chat)); Thread.sleep(700); picture(it) }
    step("(close rename)") { tapText(w.getString(R.string.cancel)); Thread.sleep(500) }

    // Answers of every kind.
    step("06-answer") { openChat(RICH_CHAT); see("Total"); picture("$it-end"); up(); picture("$it-middle"); up(); picture("$it-start") }
    step("07-answer-menu") {
      openChat(SHORT_CHAT)
      see("Kite Beach")
      picture("$it-closed")
      compose.onAllNodes(hasContentDescription(w.getString(R.string.more_options))).onLast().performClick()
      Thread.sleep(500)
      picture(it)
      back()
    }
    step("08-message-menu") {
      compose.onAllNodes(hasText("A free beach", substring = true)).onLast().performTouchInput { longClick() }
      Thread.sleep(500)
      picture(it)
      back()
    }
    step("09-stopped-and-error") { openChat(PROBLEM_CHAT); see("ran out"); picture(it) }
    step("10-arabic-answer") { openChat(ARABIC_CHAT); see("الشارقة"); picture(it) }
    step("11-find") {
      tapLabel(w.getString(R.string.find_in_chat))
      compose.onNode(hasSetTextAction() and hasText(w.getString(R.string.find_in_chat))).performTextInput("الشارقة")
      Thread.sleep(700)
      picture(it)
      tapLabel(w.getString(R.string.find_close))
    }

    // Writing a message, with everything that can sit in the message box at once.
    step("12-tools") { tapLabel(w.getString(R.string.add_more)); see(w.getString(R.string.think_harder)); Thread.sleep(500); picture(it) }
    step("(think harder)") { tapText(w.getString(R.string.think_harder)); Thread.sleep(400); back() }
    step("13-typing") {
      newChat(w)
      compose.onNode(hasTestTag(MESSAGE_BOX_TAG)).performClick()
      Thread.sleep(1_500)
      compose.onNode(hasTestTag(MESSAGE_BOX_TAG)).performTextInput("Plan a weekend in Ras Al Khaimah for four people, with one easy hike and somewhere good for dinner")
      Thread.sleep(700)
      picture(it)
    }
    step("14-writing") {
      useStandIn { (1..14).joinToString("\n") { n -> "$n. Something to do on Saturday in Ras Al Khaimah, with a short reason why it is worth the drive." } }
      send(w)
      see("3. Something")
      picture(it)
      tapLabel(w.getString(R.string.stop_answering))
      Thread.sleep(800)
      picture("$it-stopped")
    }

    // One quick action of each kind.
    for ((i, action) in listOf(R.string.start_email, R.string.start_translate, R.string.start_maths).withIndex()) {
      step("15-action-${i + 1}") {
        newChat(w)
        tapText(w.getString(action))
        Thread.sleep(900)
        picture(it)
        back()
        Thread.sleep(300)
        if (compose.onAllNodes(hasTestTag(MESSAGE_BOX_TAG)).fetchSemanticsNodes().isEmpty()) back()
      }
    }

    // The AI model's page and settings, a screenful at a time.
    step("16-model") {
      compose.onAllNodes(hasText("Gemma 4 E2B", substring = true)).onFirst().performClick()
      Thread.sleep(900)
      pages(it, 5)
      back()
      Thread.sleep(500)
    }
    step("17-settings") {
      tapLabel(w.getString(R.string.history_and_settings))
      tapText(w.getString(R.string.settings_and_profile))
      Thread.sleep(900)
      pages(it, 14)
      back()
      Thread.sleep(500)
    }

    // Notices above the message box.
    scenario?.close()
    com.offlineai.assistant.model.Heat.statusForTests = android.os.PowerManager.THERMAL_STATUS_SEVERE
    com.offlineai.assistant.model.Battery.powerForTests =
      com.offlineai.assistant.model.Battery.Power(9, charging = false, saver = false)
    open()
    step("18-notices") { waitForTag(); Thread.sleep(1_500); picture(it) }
  }

  // --- The chats the tour looks at ---

  private fun seedChats() {
    val now = System.currentTimeMillis()
    val day = 24 * 3600 * 1000L
    val tag = System.nanoTime()
    fun user(id: String, text: String, at: Long) = ChatMessage("$id-$tag", true, text, at)
    fun chat(id: String, title: String, at: Long, vararg m: ChatMessage) = Chat("$id-$tag", title, at, at, m.toList(), renamed = true)
    runBlocking {
      app.chats.save(
        chat(
          "rich", RICH_CHAT, now - 60_000,
          user("a1", "Plan a weekend in Oman for two with a budget of 2,400 AED", now - 120_000),
          ChatMessage(
            "a2-$tag", false, RICH, now - 60_000,
            calculations = listOf("2400 ÷ 2 = 1200"),
            thought = "They want a weekend plan for two people. The budget is 2,400 AED in all, so 1,200 AED each. I should list the costs and leave something over.",
            web = WebUse.SEARCHED,
            sources = listOf(WebSource("Wadi Shab travel guide", "https://en.wikipedia.org/wiki/Wadi_Shab"), WebSource("Oman visa rules", "https://www.example.com/visa")),
            events = listOf(CalendarEvent("Drive to Muscat", "2027-01-08T08:00", 300)),
            speed = AnswerSpeed(21.0, 2.0, 180),
          ),
        )
      )
      app.chats.save(
        chat(
          "short", SHORT_CHAT, now - 3 * 60_000,
          user("b1", "Is Kite Beach free?", now - 5 * 60_000),
          ChatMessage("b2-$tag", false, "Yes. Kite Beach is free and open all day, and there are showers.", now - 5 * 60_000),
          user("b3", "A free beach with shade near Jumeirah?", now - 3 * 60_000),
          ChatMessage("b4-$tag", false, "Kite Beach has a few shaded spots near the cafés. For more trees, try **Al Mamzar Beach Park**, which costs 5 AED to enter.", now - 3 * 60_000, rating = 1),
        )
      )
      app.chats.save(
        chat(
          "problem", PROBLEM_CHAT, now - day,
          user("c1", "Write a long story about a falcon", now - day),
          ChatMessage("c2-$tag", false, "Once upon a time, a young falcon lived above the dunes near Liwa. Every morning it watched the camels", now - day, stopped = true),
          user("c3", "Summarise the attached file", now - day),
          ChatMessage("c4-$tag", false, "The phone ran out of memory while answering. Close other apps and try again.", now - day, isError = true),
          user("c5", "List every beach in the UAE with its opening hours", now - day),
          ChatMessage("c6-$tag", false, "1. Kite Beach: open all day\n2. Jumeirah Public Beach: 07:30 to 22:00\n3. Al Mamzar Beach Park: 08:00 to", now - day, ending = com.offlineai.assistant.chat.AnswerEnding.NO_ROOM),
        )
      )
      app.chats.save(
        chat(
          "arabic", ARABIC_CHAT, now - 3 * day,
          user("d1", "ما هي أفضل الأماكن للعائلات في الشارقة؟", now - 3 * day),
          ChatMessage("d2-$tag", false, ARABIC, now - 3 * day),
        )
      )
      app.chats.save(chat("old", "Email to my landlord about the water heater in the kitchen", now - 12 * day, user("e1", "Hi", now - 12 * day)))
    }
  }

  // --- Moving about ---

  private fun open() {
    scenario = ActivityScenario.launch(MainActivity::class.java)
    compose.waitForIdle()
    Thread.sleep(700)
  }

  private fun withStandInModel() {
    app.modelStore.file(Models.E2B).writeText("stand-in for the model, not a real one")
    app.getSharedPreferences("models", 0).edit().putBoolean("verified_${Models.E2B.id}", true).commit()
    app.modelStore.refresh()
    useStandIn { ANSWER }
  }

  private fun useStandIn(answer: (String) -> String) =
    runBlocking { app.engine.useStandInForTests(Models.E2B.id, answer) }

  private fun openChat(title: String) {
    tapLabel(Languages.wrap(app).getString(R.string.history_and_settings))
    see(title)
    Thread.sleep(400)
    compose.onAllNodes(hasText(title)).onFirst().performClick()
    Thread.sleep(900)
  }

  private fun newChat(w: android.content.Context) {
    val button = hasContentDescription(w.getString(R.string.start_new_chat))
    if (compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty()) compose.onNode(button).performClick()
    Thread.sleep(600)
  }

  private fun send(w: android.content.Context) {
    val send = hasContentDescription(w.getString(R.string.send)) and isEnabled()
    waitFor("the Send button") { compose.onAllNodes(send).fetchSemanticsNodes().isNotEmpty() }
    compose.onNode(send).performClick()
  }

  private fun tapLabel(label: String) {
    waitFor(label) { compose.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty() }
    compose.onAllNodes(hasContentDescription(label)).onFirst().performClick()
    compose.waitForIdle()
    Thread.sleep(500)
  }

  private fun tapText(text: String) {
    see(text)
    val node = compose.onAllNodes(hasText(text)).onLast()
    runCatching { node.performScrollTo() }
    node.performClick()
    compose.waitForIdle()
    Thread.sleep(400)
  }

  private fun waitForTag() =
    waitFor("the message box") { compose.onAllNodes(hasTestTag(MESSAGE_BOX_TAG)).fetchSemanticsNodes().isNotEmpty() }

  private fun see(text: String) =
    waitFor(text) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

  private fun waitFor(what: String, check: () -> Boolean) {
    val end = System.currentTimeMillis() + 10_000
    while (System.currentTimeMillis() < end) {
      compose.waitForIdle()
      if (check()) return
      Thread.sleep(100)
    }
    throw AssertionError("never saw \"$what\"")
  }

  private fun back() {
    instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
    compose.waitForIdle()
    Thread.sleep(500)
  }

  /** Drags the longest scrolling part of the screen up or down by most of a screenful. */
  private fun drag(down: Boolean) {
    val size = android.graphics.Point(app.resources.displayMetrics.widthPixels, app.resources.displayMetrics.heightPixels)
    val x = size.x / 2
    val (from, to) = if (down) size.y * 72 / 100 to size.y * 26 / 100 else size.y * 30 / 100 to size.y * 76 / 100
    // Slowly, so the page stops where the finger does and no part of it is skipped.
    shell("input swipe $x $from $x $to 1100")
    compose.waitForIdle()
    Thread.sleep(700)
  }

  private fun up() = drag(down = false)

  /** Pictures of a long page, a screenful at a time, until it stops moving. */
  private fun pages(name: String, most: Int) {
    var last: Bitmap? = null
    for (n in 1..most) {
      compose.waitForIdle()
      val now = instrumentation.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
      if (last != null && sameBelowTheStatusBar(last, now)) return
      save("$name-$n", now)
      last = now
      drag(down = true)
    }
  }

  private fun sameBelowTheStatusBar(a: Bitmap, b: Bitmap): Boolean {
    val top = a.height / 12
    val pa = Bitmap.createBitmap(a, 0, top, a.width, a.height - top)
    val pb = Bitmap.createBitmap(b, 0, top, b.width, b.height - top)
    return pa.sameAs(pb)
  }

  private fun picture(name: String) {
    compose.waitForIdle()
    save(name, instrumentation.uiAutomation.takeScreenshot())
  }

  private fun save(name: String, bitmap: Bitmap) =
    File(folder, "$prefix-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

  private fun shell(command: String) {
    android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
      .use { it.readBytes() }
  }

  /** Does one part of the tour; when it can't be done, notes why and carries on. */
  private fun step(name: String, what: (String) -> Unit) {
    try {
      what(name)
    } catch (e: Throwable) {
      missed += "$name (${e.message.orEmpty().lineSequence().first().take(160)})"
      runCatching { picture("missed-$name") }
    }
  }

  private companion object {
    const val RICH_CHAT = "Weekend in Oman"
    const val SHORT_CHAT = "Free beaches"
    const val PROBLEM_CHAT = "The falcon story"
    const val ARABIC_CHAT = "أماكن للعائلات"
    const val ANSWER = "Abu Dhabi is the capital of the United Arab Emirates."

    val RICH =
      """
      ## A weekend in Muscat for two

      Here is a plan that keeps you **under 2,400 AED** in total, with room for a souvenir or two.

      ### Saturday
      1. Leave Dubai at 8:00 and cross the border at Hatta. The drive takes about five hours with one stop for coffee.
      2. Check in near Mutrah and walk along the Corniche before sunset.
      3. Have dinner at a grilled fish place in the old souq.

      ### Sunday
      - **Wadi Shab** in the morning. Bring water shoes, because the walk to the pools crosses wet stones.
      - Lunch in Tiwi
        - Try the shuwa if it is on the menu
      - Drive home by the coast road

      | Cost | AED |
      |---|---:|
      | Hotel, one night | 650 |
      | Petrol and border fees | 480 |
      | Food for two | 520 |
      | **Total** | **1,650** |

      > Check the visa rules for your nationality before you book.

      ```
      hotel + petrol + food = 1650
      ```

      That leaves 750 AED. Would you like a packing list?
      """.trimIndent()

    val ARABIC =
      """
      ## أماكن مناسبة للعائلات في الشارقة

      هذه بعض الأماكن التي تناسب **العائلات مع الأطفال**:

      1. مركز الشارقة للحياة البرية، وفيه حيوانات من شبه الجزيرة العربية.
      2. القصباء، وهي ممشى على القناة فيه مطاعم وألعاب للأطفال.
      3. متحف الشارقة العلمي، وفيه تجارب يمكن للأطفال لمسها.

      - الدخول إلى القصباء مجاني.
      - يفتح المتحف من الساعة 8 صباحًا إلى 8 مساءً.
      """.trimIndent()
  }
}
