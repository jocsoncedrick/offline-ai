package com.offlineai.assistant

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.model.Models
import com.offlineai.assistant.ui.BACKUP_PASSWORD_AGAIN_TAG
import com.offlineai.assistant.ui.BACKUP_PASSWORD_TAG
import com.offlineai.assistant.ui.MESSAGE_BOX_TAG
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the real app on a virtual Android phone in the cloud (see .github/workflows/device-test.yml),
 * the closest check to a real phone without one. The AI model itself (several gigabytes) is not
 * downloaded: a stand-in file lets the chat screen open, so its menus and settings can be used.
 * Pictures are collected by Gradle after the run and printed into the build log.
 */
@RunWith(AndroidJUnit4::class)
class PhoneTest {
  @get:Rule val compose = createEmptyComposeRule()

  @get:Rule
  val permissions: org.junit.rules.TestRule = allowNotifications()

  private val app: OfflineAiApp
    get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OfflineAiApp

  private var scenario: ActivityScenario<MainActivity>? = null

  @Before fun startClean() {
    // Chats left by other tests would push the ones a test looks for out of sight.
    runBlocking { app.chats.deleteAll() }
    app.getSharedPreferences("models", 0).edit().clear().commit()
    app.modelStore.file(Models.E2B).delete()
    app.theme.set(ThemeMode.LIGHT)
    app.modelStore.refresh()
  }

  @After fun close() {
    scenario?.close()
    com.offlineai.assistant.model.Device.mobileDataForTests = null
    com.offlineai.assistant.model.Heat.statusForTests = null
    com.offlineai.assistant.model.Battery.powerForTests = null
    runBlocking { app.engine.setFasterAnswers(false) }
    Languages.set(app, AppLanguage.SYSTEM)
    runBlocking { app.engine.useStandInForTests(Models.E2B.id, null) }
    runBlocking { SEEDED.forEach { app.chats.delete(it) } }
    startClean()
  }

  private fun open() {
    scenario = ActivityScenario.launch(MainActivity::class.java)
    compose.waitForIdle()
  }

  /** Pretends the AI model has been downloaded, so the app opens the chat screen. */
  private fun withStandInModel() {
    app.modelStore.file(Models.E2B).writeText("stand-in for the model, not a real one")
    app.getSharedPreferences("models", 0).edit().putBoolean("verified_${Models.E2B.id}", true).commit()
    app.modelStore.refresh()
  }

  /**
   * The calculator's patterns load on the phone. Phones compile them with ICU, which turned one away
   * in December 2026 and so stopped every answer, while the tests on the computer passed.
   */
  @Test
  fun calculatorLoadsAndWorksOnThePhone() {
    val sums =
      listOf(
        "What is 15% of 240?",
        "I earn 7920 a month, what is that a year?",
        "180 سم كم بالقدم والإنش",
        "A free beach in Dubai?",
      )
    for (q in sums) com.offlineai.assistant.llm.WorkedOut.find(q)
    assertNotNull(com.offlineai.assistant.llm.WorkedOut.find("What is 15% of 240?"))
    assertEquals(null, com.offlineai.assistant.llm.WorkedOut.find("A free beach in Dubai?"))
    assertEquals("240", com.offlineai.assistant.llm.Calculator.evaluate("12 * 20"))
  }

  /** The launcher icon is the "AI under a crossed-out Wi-Fi sign" design, with a themed-icon version. */
  @Test
  fun launcherIconIsTheOfflineAiDesign() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val icon = context.packageManager.getApplicationIcon(context.packageName)
    assertTrue("Launcher icon should be adaptive", icon is android.graphics.drawable.AdaptiveIconDrawable)
    icon as android.graphics.drawable.AdaptiveIconDrawable
    assertEquals(0xFF141822.toInt(), (icon.background as android.graphics.drawable.ColorDrawable).color)
    if (android.os.Build.VERSION.SDK_INT >= 33) assertNotNull("Themed icon missing", icon.monochrome)
    val size = 432
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    icon.setBounds(0, 0, size, size)
    icon.draw(canvas)
    // The middle of the icon holds the white letters, so it shouldn't be plain background.
    val pixels = IntArray(size * size).also { bitmap.getPixels(it, 0, size, 0, 0, size, size) }
    assertTrue("Icon artwork didn't draw", pixels.count { it == 0xFFFFFFFF.toInt() } > 2_000)
    TestStorage().openOutputFile("launcher-icon.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun picture(name: String) {
    compose.waitForIdle()
    // A menu or a dialog opens a second window; then take the whole screen so both show.
    val bitmap =
      if (compose.onAllNodes(isRoot()).fetchSemanticsNodes().size == 1) {
        compose.onRoot().captureToImage().asAndroidBitmap()
      } else {
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
      }
    TestStorage().openOutputFile("$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun waitForText(text: String) {
    try {
      compose.waitUntil(20_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
      // Say what was missing, with the engine's state and a picture of the screen.
      runCatching { picture("failed-waiting-for-" + text.filter { it.isLetterOrDigit() }.take(20)) }
      throw AssertionError("Never saw \"$text\"; engine: ${app.engine.state.value}", e)
    }
  }

  /** Every button can be read out by a screen reader, and the screens hold up at the largest text size. */
  @Test fun buttonsHaveLabelsAtTheLargestTextSize() {
    shell("settings put system font_scale 2.0")
    try {
      open()
      waitForText("Welcome to Off-Grid AI")
      checkLabels("the welcome screen")
      picture("a1-welcome-largest-text")
      scenario?.close()

      withStandInModel()
      useStandIn { ANSWER }
      open()
      val box = hasTestTag(MESSAGE_BOX_TAG)
      waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
      checkLabels("the chat screen")
      typeAndSend(box, "What is the capital of the UAE?")
      waitForText("United Arab Emirates.")
      checkLabels("an answer")
      picture("a2-answer-largest-text")

      compose.onNodeWithContentDescription("Chat history and settings").performClick()
      waitForText("Settings and profile")
      checkLabels("the side menu")
      picture("a3-side-menu-largest-text")
      compose.onNodeWithText("Settings and profile").performClick()
      waitForText("Theme")
      checkLabels("settings")
      picture("a4-settings-largest-text")
      // With text this large the theme choices are a list of radio buttons, so no word breaks.
      compose.onNode(hasText("System") and androidx.compose.ui.test.isSelectable()).assertExists()
      compose.onNode(hasText("Light") and androidx.compose.ui.test.isSelectable()).performClick()
      assertEquals(ThemeMode.LIGHT, app.theme.mode.value)
      compose.onNode(hasScrollAction()).performScrollToNode(hasText("Web search"))
      checkLabels("settings, further down")
    } finally {
      shell("settings put system font_scale 1.0")
    }
  }

  private fun shell(command: String) {
    InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).close()
    Thread.sleep(1_000)
  }

  /** Fails with where they are if any button on screen has no words a screen reader can say. */
  private fun checkLabels(screen: String) {
    compose.waitForIdle()
    val missing =
      compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { node ->
        val c = node.config
        // Off-screen parts of a scrolled screen have no size; they are checked once scrolled into view.
        node.boundsInRoot.width > 0f && node.boundsInRoot.height > 0f &&
        c.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty() &&
          c.getOrNull(SemanticsProperties.Text).isNullOrEmpty() &&
          c.getOrNull(SemanticsProperties.EditableText) == null &&
          c.getOrNull(SemanticsProperties.StateDescription).isNullOrEmpty()
      }
    if (missing.isNotEmpty()) {
      picture("failed-labels-" + screen.filter { it.isLetter() }.take(20))
      throw AssertionError(
        "Buttons with no label on $screen: " +
          missing.joinToString { "${it.boundsInRoot} ${it.config}" }
      )
    }
  }

  @Test fun firstLaunchOffersTheDownload() {
    open()
    waitForText("Welcome to Off-Grid AI")
    compose.onNodeWithText("One-time download").assertExists()
    picture("p1-first-launch")
  }

  /** Find in this chat counts the matches and steps between them. */
  @Test fun findInThisChatStepsThroughMatches() {
    // Visa questions would search the web where the test phone is online, and the answer then
    // comes from the search and not from the stand-in, so the count of matches changes.
    val autoBefore = app.webSettings.auto.value
    app.webSettings.setAuto(false)
    try {
      findInThisChatSteps()
    } finally {
      app.webSettings.setAuto(autoBefore)
    }
  }

  private fun findInThisChatSteps() {
    withStandInModel()
    useStandIn { prompt -> "Here is what I know about ${prompt.substringAfterLast("\n").trim()}." }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    for ((n, q) in listOf("Oman visa", "Dubai metro", "Qatar visa").withIndex()) {
      typeAndSend(box, q)
      waitOrFail("answer ${n + 1}") {
        val chat = app.chats.summaries.value.firstOrNull()?.id?.let { runBlocking { app.chats.load(it) } }
        chat?.messages?.count { !it.fromUser && it.text.startsWith("Here is") } == n + 1
      }
    }
    compose.onNodeWithContentDescription("Find in this chat").performClick()
    compose.onNode(hasSetTextAction() and hasText("Find in this chat")).performTextInput("VISA")
    waitForText("4 of 4")
    compose.onNodeWithContentDescription("Earlier match").performClick()
    waitForText("3 of 4")
    waitOrFail("the keyboard to close") { !keyboardShowing() }
    picture("s1-find-in-chat")
    compose.onNodeWithContentDescription("Close find").performClick()
    compose.waitForIdle()
    assertTrue(compose.onAllNodes(hasText("3 of 4")).fetchSemanticsNodes().isEmpty())
  }

  /** "Remember that …" is saved for every chat and is in what the AI is told next time. */
  @Test fun rememberThatIsKeptForLaterAnswers() {
    val before = app.profileStore.profile.value
    try {
      withStandInModel()
      useStandIn { "Noted." }
      open()
      val box = hasTestTag(MESSAGE_BOX_TAG)
      waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
      typeAndSend(box, "Remember that my car is a white Suzuki Swift")
      waitForText("remember that in every chat")
      assertTrue(app.profileStore.profile.value.notes.contains("My car is a white Suzuki Swift."))
      picture("r1-remembered")
      waitOrFail("the first answer") { shows("Noted.") }
      typeAndSend(box, "What car do I drive?")
      waitOrFail("the second answer") {
        app.engine.standInSystemForTests?.contains("white Suzuki Swift") == true
      }
    } finally {
      app.profileStore.save(before)
    }
  }

  /** Undo straight after "Remember that …" takes the fact back out of Settings. */
  @Test fun aRememberedFactCanBeUndone() {
    val before = app.profileStore.profile.value
    try {
      withStandInModel()
      useStandIn { "Noted." }
      open()
      val box = hasTestTag(MESSAGE_BOX_TAG)
      waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
      typeAndSend(box, "Remember that my gym is in Al Barsha")
      waitForText("remember that in every chat")
      assertTrue(app.profileStore.profile.value.notes.contains("My gym is in Al Barsha."))
      picture("r2-remembered-undo")
      compose.onNodeWithText("Undo").performClick()
      waitOrFail("the fact to be taken out") {
        !app.profileStore.profile.value.notes.contains("My gym is in Al Barsha.")
      }
    } finally {
      app.profileStore.save(before)
    }
  }

  /** An answer saved from its menu shows under Saved answers in the side menu and opens again. */
  @Test fun savedAnswerCanBeFoundInTheSideMenu() {
    withStandInModel()
    useStandIn { "Kite Beach is free and open all day." }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "A free beach in Dubai?")
    waitForText("Kite Beach is free")
    waitOrFail("the answer to finish") { shows("More options") }
    compose.onAllNodesWithContentDescription("More options").onLast().performClick()
    compose.onNodeWithText("Save answer").performClick()
    waitForText("Find it under Saved answers")
    compose.onNodeWithContentDescription("Chat history and settings").performClick()
    waitForText("Saved answers (1)")
    compose.onNodeWithText("Saved answers (1)").performClick()
    waitOrFail("the saved answers list") { compose.onAllNodesWithContentDescription("Back to chats").fetchSemanticsNodes().isNotEmpty() }
    picture("v1-saved-answers")
    compose.onNodeWithText("Saved answers").assertExists()
    compose.onNodeWithContentDescription("Back to chats").performClick()
    waitForText("Saved answers (1)")
  }

  /** Backing up asks about a password and only lets a long enough, matching one through. */
  @Test fun backupAsksForAnOptionalPassword() {
    withStandInModel()
    app.backups.forgetLastForTests()
    useStandIn { "The Louvre Abu Dhabi is closed on Mondays." }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "Is the Louvre Abu Dhabi open on Monday?")
    waitForText("closed on Mondays")
    waitOrFail("the answer to finish") { shows("More options") }
    compose.onNodeWithContentDescription("Chat history and settings").performClick()
    waitForText("Back up chats to a file")
    waitForText("No backup yet")
    picture("k0-no-backup-yet")
    compose.onNodeWithText("Back up chats to a file").performClick()
    waitForText("Protect the backup with a password?")
    compose.onNodeWithText("Save without password").assertIsEnabled()
    compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performTextInput("abc")
    waitForText("Use at least 6 characters.")
    compose.onNodeWithText("Save with password").assertIsNotEnabled()
    compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performTextInput("defgh")
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextInput("abcdefgx")
    waitForText("The two passwords are different.")
    compose.onNodeWithText("Save with password").assertIsNotEnabled()
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextClearance()
    compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextInput("abcdefgh")
    waitOrFail("the save button to turn on") {
      compose.onAllNodes(hasText("Save with password") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
    }
    picture("k1-backup-password")
    compose.onNodeWithText("Cancel").performClick()
    waitOrFail("the password question to close") { !shows("Protect the backup with a password?") }
  }

  /**
   * Automatic backups with Android's real folder screen: pick a folder, get a first copy, lose
   * nothing when a chat is deleted, and get the chat and the profile back from the copy.
   */
  @Test fun automaticBackupsGoToThePickedFolder() {
    withStandInModel()
    val id = "auto-backup-${System.nanoTime()}"
    val chat = Chat(id, "Camping list", 1, System.currentTimeMillis(), listOf(ChatMessage("m", true, "Tent and lamp", 1)))
    runBlocking {
      app.backups.turnOff()
      app.chats.save(chat)
    }
    app.chats.setPinned(id, true)
    app.profileStore.save(com.offlineai.assistant.chat.Profile(name = "Sam"))
    open()
    try {
      waitOrFail("the chat screen") { shows("Chat history and settings") }
      compose.onNodeWithContentDescription("Chat history and settings").performClick()
      waitForText("Automatic backups")
      compose.onNodeWithText("Automatic backups").performScrollTo()
      picture("k2-automatic-backups-off")
      compose.onNodeWithText("Automatic backups").performClick()
      waitForText("Choose a folder")
      compose.onNode(hasTestTag(BACKUP_PASSWORD_TAG)).performTextInput("falcon-26")
      waitOrFail("the second password box") {
        compose.onAllNodes(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithText("Choose a folder").assertIsNotEnabled()
      compose.onNode(hasTestTag(BACKUP_PASSWORD_AGAIN_TAG)).performTextInput("falcon-26")
      waitOrFail("the folder button") {
        compose.onAllNodes(hasText("Choose a folder") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
      }
      picture("k3-automatic-backups-set-up")
      compose.onNodeWithText("Choose a folder").performClick()
      // Android's own folder screen, and its question whether the app may use the folder.
      tapInAndroid("Use this folder")
      tapInAndroid("Allow")
      waitOrFail("the first copy") { app.backups.auto.value != null && app.backups.last.value != null }
      waitForText("Saved 1 chat to the backup file.")
      val choice = app.backups.auto.value!!
      assertTrue(choice.locked)
      assertNull(choice.problem)

      // Nothing changed, so the daily look makes no second copy. A new message does.
      assertEquals(1, copies().size)
      runBlocking { assertTrue(app.backups.saveIfDue()) }
      assertEquals(1, copies().size)
      runBlocking { app.chats.save(chat.copy(title = "Camping list for Hatta")) }
      runBlocking { assertTrue(app.backups.saveIfDue(System.currentTimeMillis() + 8L * 24 * 60 * 60 * 1000)) }
      assertEquals(2, copies().size)

      compose.onNodeWithContentDescription("Chat history and settings").performClick()
      waitForText("Every week to")
      compose.onNodeWithText("Automatic backups").performScrollTo().performClick()
      waitForText("Back up now")
      picture("k4-automatic-backups-on")
      compose.onNodeWithText("Done").performClick()

      // The newest copy brings back the chat, its pin and the profile.
      runBlocking { app.chats.deleteAll() }
      app.profileStore.clear()
      val newest = copies().last()
      val result = runBlocking {
        app.contentResolver.openInputStream(newest)!!.use {
          app.chats.restoreFrom(com.offlineai.assistant.chat.BackupLock.unlock(it, "falcon-26".toCharArray()))
        }
      }
      assertEquals(1, result?.added)
      assertTrue(app.profileStore.restore(result?.profile))
      val back = app.chats.summaries.value.single { it.id == id }
      assertEquals("Camping list for Hatta", back.title)
      assertTrue("The pin comes back", back.pinned)
      assertEquals("Sam", app.profileStore.profile.value.name)
    } finally {
      runCatching { copies().forEach { android.provider.DocumentsContract.deleteDocument(app.contentResolver, it) } }
      runBlocking {
        app.backups.turnOff()
        app.chats.delete(id)
      }
      app.profileStore.clear()
    }
  }

  /** The finished copies in the folder of the automatic backups, oldest first. */
  private fun copies(): List<android.net.Uri> =
    app.getSharedPreferences("backup", 0).getString("auto_made", null).orEmpty().lines().filter { it.isNotBlank() }
      .map(android.net.Uri::parse)
      .onEach { uri -> app.contentResolver.openInputStream(uri)!!.close() }

  /** Taps a button on one of Android's own screens, which the app's test tools can't see. */
  private fun tapInAndroid(label: String) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val end = System.currentTimeMillis() + 30_000
    while (System.currentTimeMillis() < end) {
      val root = automation.rootInActiveWindow
      if (root != null && root.packageName != app.packageName) {
        val button =
          root.findAccessibilityNodeInfosByText(label).firstOrNull { it.text?.toString().equals(label, true) && it.isEnabled }
        var node = button
        while (node != null && !node.isClickable) node = node.parent
        if (node?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true) {
          Thread.sleep(700)
          return
        }
      }
      Thread.sleep(300)
    }
    runCatching {
      TestStorage().openOutputFile("failed-android-$label.png".replace(' ', '-')).use {
        automation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
      }
    }
    throw AssertionError("Never saw \"$label\" on Android's own screen")
  }

  /** The exact figure shows while the AI is still working, and a wrong time in its answer is pointed out. */
  @Test fun theExactFigureShowsBeforeTheAnswer() {
    withStandInModel()
    useStandIn {
      Thread.sleep(6_000)
      "You will arrive at 6:40 pm."
    }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "If I leave Dubai at 6 pm and drive 140 km at 100 km/h, when do I arrive?")
    waitForText("= 7:24 pm")
    assertTrue("It shows before the answer", shows("Stop answering"))
    picture("p75-exact-figure-first")
    waitForText("The calculator got 7:24 pm")
    waitForText("6:40 pm")
    picture("p76-wrong-time-pointed-out")
  }

  /** A very hot phone gets a notice that answers may be slower, which can be put away. */
  @Test fun aHotPhoneSaysAnswersMayBeSlower() {
    withStandInModel()
    useStandIn { "OK." }
    com.offlineai.assistant.model.Heat.statusForTests = android.os.PowerManager.THERMAL_STATUS_SEVERE
    open()
    waitForText("Your phone is very hot")
    picture("h1-hot-phone-notice")
    compose.onNodeWithText("Got it").performClick()
    waitOrFail("the notice to go") {
      compose.onAllNodes(hasText("Your phone is very hot", substring = true)).fetchSemanticsNodes().isEmpty()
    }
  }

  @Test fun aLowBatterySaysAnswersUseALotOfPower() {
    withStandInModel()
    useStandIn { "OK." }
    com.offlineai.assistant.model.Battery.powerForTests =
      com.offlineai.assistant.model.Battery.Power(9, charging = false, saver = false)
    open()
    waitForText("Your battery is at 9%")
    picture("b1-low-battery-notice")
    compose.onNodeWithText("Got it").performClick()
    waitOrFail("the notice to go") {
      compose.onAllNodes(hasText("Your battery is at", substring = true)).fetchSemanticsNodes().isEmpty()
    }
  }

  @Test fun mobileDataDownloadAsksFirstWithTheSize() {
    com.offlineai.assistant.model.Device.mobileDataForTests = true
    open()
    waitForText("Welcome to Off-Grid AI")
    // Without this, Android 13 and later would ask about notifications first.
    InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(
      "pm grant ${app.packageName} android.permission.POST_NOTIFICATIONS"
    ).close()
    compose.onNode(hasText("Download (", substring = true) and hasClickAction()).performScrollTo().performClick()
    waitForText("Use mobile data?")
    val size = com.offlineai.assistant.model.Device.formatSize(Models.E2B.sizeBytes)
    compose.onNodeWithText("This download is $size", substring = true).assertExists()
    compose.onNodeWithText("Download on mobile data").assertExists()
    compose.onNodeWithText("Wait for Wi-Fi").assertExists()
    picture("m1-mobile-data-question")
    // Closing the question without choosing must not start a download.
    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
    compose.waitForIdle()
    assertTrue("Question should have closed", compose.onAllNodes(hasText("Use mobile data?")).fetchSemanticsNodes().isEmpty())
    val work = androidx.work.WorkManager.getInstance(app)
      .getWorkInfosByTag(com.offlineai.assistant.download.Downloads.TAG_WIFI_ONLY).get()
    assertTrue("Nothing should be downloading", work.none { !it.state.isFinished })
    compose.onNode(hasText("Download (", substring = true) and hasClickAction()).assertExists()
  }

  /** The faster answers switch is off at first, and turning it on is kept. */
  @Test fun fasterAnswersSwitchIsOffUntilTurnedOn() {
    withStandInModel()
    useStandIn { "Noted." }
    open()
    waitOrFail("the model name") { shows("Gemma 4 E2B") }
    compose.onNode(hasText("Gemma 4 E2B", substring = true) and hasClickAction()).performClick()
    waitForText("AI model")
    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Faster answers (test)"))
    assertFalse(app.engine.fasterAnswers)
    compose.onNode(hasText("Faster answers (test)", substring = true) and hasClickAction()).performClick()
    compose.waitForIdle()
    waitOrFail("faster answers turned on") { app.engine.fasterAnswers }
    picture("f1-faster-answers-on")
  }

  @Test fun chatScreenMenuThemeAndSettings() {
    withStandInModel()
    open()
    compose.waitUntil(20_000) {
      compose.onAllNodes(hasContentDescription("Chat history and settings")).fetchSemanticsNodes().isNotEmpty()
    }
    picture("p2-chat-screen")

    // The message box takes typing; nothing is sent, since there is no real model.
    compose.onNode(hasTestTag(MESSAGE_BOX_TAG)).performTextInput("How many days until 1 January?")
    picture("p3-typing")

    // The side menu, and its quick switch to dark colours.
    compose.onNodeWithContentDescription("Chat history and settings").performClick()
    waitForText("Settings and profile")
    picture("p4-side-menu")
    compose.onNodeWithContentDescription("Switch to dark theme").performClick()
    compose.waitForIdle()
    assertEquals(ThemeMode.DARK, app.theme.mode.value)
    picture("p5-side-menu-dark")

    // Settings opens with the theme choice; pick System, then Light.
    compose.onNodeWithText("Settings and profile").performClick()
    waitForText("Theme")
    compose.onNodeWithText("System").performClick()
    assertEquals(ThemeMode.SYSTEM, app.theme.mode.value)
    compose.onNodeWithText("Light").performClick()
    assertEquals(ThemeMode.LIGHT, app.theme.mode.value)
    picture("p6-settings")
    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Web search"))
    picture("p7-settings-further-down")
    // Chips wrap onto another line instead of being squeezed into a thin column.
    for (label in listOf("Expert", "Largest")) {
      compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
      val height = compose.onNodeWithText(label).fetchSemanticsNode().size.height
      val width = compose.onNodeWithText(label).fetchSemanticsNode().size.width
      assertTrue("$label is squeezed: ${width}x$height", width > height)
    }
  }

  @Test fun themeChoiceIsKeptAfterClosingTheApp() {
    withStandInModel()
    app.theme.set(ThemeMode.DARK)
    open()
    compose.waitUntil(20_000) {
      compose.onAllNodes(hasContentDescription("Chat history and settings")).fetchSemanticsNodes().isNotEmpty()
    }
    scenario?.close()
    // A fresh store reads what was saved on the phone.
    assertEquals(ThemeMode.DARK, ThemeStore(app).mode.value)
    open()
    compose.waitUntil(20_000) {
      compose.onAllNodes(hasContentDescription("Chat history and settings")).fetchSemanticsNodes().isNotEmpty()
    }
    picture("p8-reopened-dark")
  }

  @Test fun savedChatsCanBeOpenedFoundAndDeleted() {
    withStandInModel()
    val now = System.currentTimeMillis()
    val day = 24 * 3600 * 1000L
    runBlocking {
      app.chats.save(
        Chat(SEEDED[0], "Rent for January", now - day, now - day, listOf(
          ChatMessage("r1", true, "When is rent due?", now - day),
          ChatMessage("r2", false, "Rent is due on the 1st of each month.", now - day),
        ))
      )
      app.chats.save(
        Chat(SEEDED[1], "Trip to Oman", now, now, listOf(
          ChatMessage("o1", true, "What should I pack for Muscat?", now),
          ChatMessage("o2", false, "Light clothes, a hat and sunscreen.", now),
        ))
      )
    }
    open()
    val history = hasContentDescription("Chat history and settings")
    compose.waitUntil(20_000) { compose.onAllNodes(history).fetchSemanticsNodes().isNotEmpty() }

    // Both chats are listed; open the older one.
    compose.onNode(history).performClick()
    waitForText("Trip to Oman")
    waitForText("Rent for January")
    picture("p9-history")
    compose.onNodeWithText("Rent for January").performClick()
    waitForText("Rent is due on the 1st of each month.")
    picture("p10-saved-chat")

    // Search finds one chat and hides the other.
    compose.onNode(history).performClick()
    waitForText("Trip to Oman")
    compose.onNode(hasSetTextAction() and hasAnyDescendant(hasText("Search chats")), useUnmergedTree = true)
      .performTextInput("Muscat")
    compose.waitUntil(10_000) { compose.onAllNodes(hasText("Rent for January")).fetchSemanticsNodes().isEmpty() }
    waitForText("Trip to Oman")
    picture("p11-search")

    // Hold the chat for its menu, delete it, and confirm.
    compose.onNodeWithText("Trip to Oman").performTouchInput { longClick() }
    waitForText("Rename")
    picture("p12-chat-menu")
    compose.onNodeWithText("Delete").performClick()
    waitForText("Delete this chat?")
    picture("p13-delete-confirm")
    compose.onNodeWithText("Delete").performClick()
    compose.waitUntil(10_000) { runBlocking { app.chats.load(SEEDED[1]) } == null }
    assertNull(runBlocking { app.chats.load(SEEDED[1]) })
    assertNotNull(runBlocking { app.chats.load(SEEDED[0]) })

    // Undo puts the deleted chat back.
    waitForText("Chat deleted")
    picture("p67-chat-deleted-undo")
    compose.onNodeWithText("Undo").performClick()
    compose.waitUntil(10_000) { runBlocking { app.chats.load(SEEDED[1]) } != null }
    waitForText("Trip to Oman")
  }

  @Test fun askingShowsTheAnswerAndClosesTheKeyboard() {
    withStandInModel()
    useStandIn { ANSWER }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }

    // Tapping the message box brings up the keyboard on the virtual phone.
    compose.onNode(box).performClick()
    // The virtual phone's keyboard is sometimes slow to appear the first time: tap once more if so.
    val keyboardCameUp =
      waitFor(8_000) { keyboardShowing() } ||
        run {
          compose.onNode(box).performClick()
          waitFor(8_000) { keyboardShowing() }
        }
    compose.onNode(box).performTextInput("What is the capital of the UAE?")
    picture("p14-asking")
    compose.onNodeWithContentDescription("Send").performClick()

    // The answer arrives in full and the keyboard has gone, so it doesn't cover the answer.
    waitForText("United Arab Emirates.")
    assertTrue("The keyboard should have come up when the box was tapped", keyboardCameUp)
    assertTrue("The keyboard should close after Send", waitFor(5_000) { !keyboardShowing() })
    picture("p15-answer")

    // The keyboard's own Send key (Enter) sends too.
    compose.onNode(box).performClick()
    compose.onNode(box).performTextInput("And of Oman?")
    compose.onNode(box).performImeAction()
    waitOrFail("a second answer after Enter") {
      compose.onAllNodes(hasText("United Arab Emirates.", substring = true)).fetchSemanticsNodes().size == 2
    }
    assertFalse(keyboardShowing())
  }

  @Test fun aLongChatRemembersHowItStarted() {
    withStandInModel()
    useStandIn { prompt ->
      if (prompt.startsWith("Below is the earlier part")) "They are planning a trip to Oman in March."
      else "Noted."
    }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    // The model sees the last four questions and answers; the sixth question pushes the first out.
    for (n in 1..6) {
      typeAndSend(box, if (n == 1) "I'm going to Oman in March" else "Question $n")
      // Older answers scroll out of sight, so count the answers in the saved chat.
      waitOrFail("answer $n") {
        val chat = app.chats.summaries.value.firstOrNull()?.id?.let { runBlocking { app.chats.load(it) } }
        chat?.messages?.count { it.text == "Noted." } == n && compose.onAllNodes(hasText("Noted.")).fetchSemanticsNodes().isNotEmpty()
      }
    }
    val id = app.chats.summaries.value.first().id
    val saved = runBlocking { app.chats.load(id) }!!
    val earlier = runBlocking { app.chats.loadEarlier(id) }
    assertNotNull("A summary of the start of the chat should be kept", earlier)
    assertEquals(saved.messages[1].id, earlier!!.coversId)
    assertTrue(app.engine.standInSystemForTests.orEmpty().contains("trip to Oman in March"))
    // Deleting the chat deletes its summary too.
    runBlocking { app.chats.delete(id) }
    assertNull(runBlocking { app.chats.loadEarlier(id) })
  }

  @Test fun aLongPastedTextIsReadInParts() {
    withStandInModel()
    val notes = java.util.concurrent.atomic.AtomicInteger()
    useStandIn { prompt ->
      if (prompt.startsWith("This is part")) {
        notes.incrementAndGet()
        "Camels walk far."
      } else "The text is about camels in the desert."
    }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    // Far more than the model can hold at once, so it has to be read in parts.
    val long = (1..900).joinToString(" ") { "Camels can walk a long way across the desert, line $it." }
    typeAndSend(box, long)
    waitForText("The text is about camels in the desert.")
    assertTrue("The pasted text should be read in more than one part", notes.get() >= 2)
    assertTrue(notes.get() <= com.offlineai.assistant.chat.LongText.MAX_CHUNKS)
  }

  /** Answer again on a long attached file reads it in parts again, as the first answer did. */
  @Test fun aLongFileIsReadInPartsAgainWhenAnsweredAgain() {
    withStandInModel()
    val notes = java.util.concurrent.atomic.AtomicInteger()
    var finals = 0
    useStandIn { prompt ->
      if (prompt.startsWith("This is part")) {
        notes.incrementAndGet()
        "Falcons fly fast."
      } else {
        finals++
        if (finals == 1) "The file is about falcons." else "Falcons again, read in parts."
      }
    }
    val file = java.io.File(app.cacheDir, "falcons.txt")
    file.writeText((1..900).joinToString("\n") { "Falcons are the fastest birds in the UAE, line $it." })
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    app.sharedFiles.value = listOf(com.offlineai.assistant.chat.SharedFile(android.net.Uri.fromFile(file), isImage = false))
    waitForText("falcons.txt")
    typeAndSend(box, "What is this about?")
    waitForText("The file is about falcons.")
    val firstParts = notes.get()
    assertTrue("The file should be read in more than one part", firstParts >= 2)

    waitOrFail("the Answer again button") { shows("Answer again") }
    compose.onNode(hasContentDescription("Answer again") or hasText("Answer again"), useUnmergedTree = true).performClick()
    waitForText("Falcons again, read in parts.")
    assertTrue("Answer again should read the file in parts too", notes.get() >= firstParts * 2)
  }

  @Test fun answerKeepsGoingWhileTheAppIsInTheBackground() {
    withStandInModel()
    val long = (1..40).joinToString(" ") { "word$it" } + " finished."
    useStandIn { long }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "Write forty words")
    waitForText("word3")

    // Switch away mid-answer, as when another app is opened, and come back later.
    scenario!!.moveToState(Lifecycle.State.CREATED)
    Thread.sleep(5_000)
    scenario!!.moveToState(Lifecycle.State.RESUMED)
    waitForText("finished.")
    picture("p16-finished-in-background")
    val saved = runBlocking { app.chats.load(app.chats.summaries.value.first().id) }
    assertTrue(saved!!.messages.last().text.endsWith("word40 finished."))
  }

  @Test fun stopKeepsWhatWasWrittenSoFar() {
    withStandInModel()
    val long = (1..200).joinToString(" ") { "word$it" }
    useStandIn { long }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "Write two hundred words")
    waitForText("word5")
    compose.onNodeWithContentDescription("Stop answering").performClick()
    waitForText("Stopped")
    picture("p17-stopped")
    Thread.sleep(2_000)
    assertTrue(compose.onAllNodes(hasText("word200", substring = true)).fetchSemanticsNodes().isEmpty())
    val saved = runBlocking { app.chats.load(app.chats.summaries.value.first().id) }!!
    val kept = saved.messages.last().text
    assertTrue("Kept: $kept", kept.startsWith("word1 word2") && !kept.contains("word200"))
  }

  /** The model can't be interrupted while it reads the question, but the screen moves on at once. */
  @Test fun stopWhileTheQuestionIsStillBeingRead() {
    withStandInModel()
    useStandIn { prompt ->
      if (prompt.contains("slow")) Thread.sleep(8_000)
      "Here is the answer to that."
    }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "A slow question")
    waitOrFail("the Stop button") { shows("Stop answering") }
    val pressed = System.currentTimeMillis()
    compose.onNodeWithContentDescription("Stop answering").performClick()
    waitForText("Stopped.")
    val took = System.currentTimeMillis() - pressed
    assertTrue("Stop took $took ms", took < 4_000)
    // The next question waits for the model by itself, and is answered.
    typeAndSend(box, "And a quick one")
    waitForText("Here is the answer to that.")
    val saved = runBlocking { app.chats.load(app.chats.summaries.value.first().id) }!!
    assertEquals(4, saved.messages.size)
    assertEquals("Here is the answer to that.", saved.messages.last().text)
  }

  /** An answer stuck on one line is ended by the app, and the copies are taken off. */
  @Test fun anAnswerThatRepeatsItselfIsEnded() {
    withStandInModel()
    useStandIn { "Dubai has many parks. " + "Visit the park near the lake. ".repeat(80) }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "Which parks should I see?")
    waitForText("Stopped because it began to repeat itself")
    picture("p70-stopped-repeating")
    val answer = runBlocking { app.chats.load(app.chats.summaries.value.first().id) }!!.messages.last()
    assertEquals("Dubai has many parks. Visit the park near the lake.", answer.text)
    assertEquals(com.offlineai.assistant.chat.AnswerEnding.REPEATED, answer.ending)
  }

  /** What is typed in Settings is kept without a Save button, also when leaving straight away. */
  @Test fun theProfileIsSavedAsItIsTyped() {
    val before = app.profileStore.profile.value
    try {
      app.profileStore.clear()
      withStandInModel()
      open()
      waitOrFail("the menu button") { shows("Chat history and settings") }
      compose.onNodeWithContentDescription("Chat history and settings").performClick()
      waitForText("Settings and profile")
      compose.onNodeWithText("Settings and profile").performClick()
      waitForText("Theme")
      compose.onNode(hasScrollAction()).performScrollToNode(hasText("Your job or role"))
      compose.onNode(hasSetTextAction() and hasText("Your name")).performTextInput("Noor")
      compose.onNodeWithContentDescription("Back").performClick()
      waitOrFail("the name to be saved") { app.profileStore.profile.value.name == "Noor" }
    } finally {
      app.profileStore.save(before)
    }
  }

  @Test fun emailAndMessageAnswersGetTheirButtons() {
    withStandInModel()
    useStandIn { prompt ->
      if (prompt.contains("email", ignoreCase = true)) {
        "Subject: January rent\n\nHi Sara,\n\nThe January rent is ready and I will transfer it on Monday.\n\nBest regards,\nMark"
      } else {
        "Sorry Ali, I'm running about 15 minutes late. See you soon."
      }
    }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }

    typeAndSend(box, "Write an email to sara@example.com about the January rent")
    waitForText("transfer it on Monday")
    waitOrFail("the Open in email app button") { shows("Open in email app") }
    picture("p18-email-button")

    typeAndSend(box, "Write a WhatsApp message to Ali saying I'm running late")
    waitForText("See you soon.")
    // The virtual phone has no WhatsApp, so the button offers the phone's share menu instead.
    waitOrFail("the Send in WhatsApp or Send as a message button") {
      shows("Send in WhatsApp") || shows("Send as a message")
    }
    picture("p19-message-button")
  }

  @Test fun aGrammarFixOffersToCopyOnlyTheCorrectedText() {
    withStandInModel()
    useStandIn { "Changes:\n- me → I (pronoun)\n- buyed → bought (past tense)\n\nCorrected text:\nMy friend and I bought two shirts." }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    compose.onNode(box).performTextClearance()
    typeAndSend(box, "Fix the grammar: me and my friend buyed two shirt")
    waitForText("My friend and I bought two shirts.")
    waitOrFail("the Copy corrected text button") { shows("Copy corrected text") }
    compose.onNodeWithContentDescription("Copy corrected text").performClick()
    var copied = ""
    waitOrFail("the corrected text on the clipboard") {
      InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val cm = app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        copied = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
      }
      copied.isNotEmpty()
    }
    assertEquals("My friend and I bought two shirts.", copied)
    picture("p66-copy-corrected-text")
  }

  @Test fun arabicInterfaceAsksAndAnswersInArabic() {
    withStandInModel()
    Languages.set(app, AppLanguage.ARABIC)
    useStandIn { "أبوظبي هي عاصمة دولة الإمارات العربية المتحدة." }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    // The screen is in Arabic and laid out right to left.
    waitOrFail("the Arabic menu button") { shows("سجل المحادثات والإعدادات") }
    var rtl = false
    scenario?.onActivity { rtl = it.window.decorView.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL }
    assertTrue("The layout should run right to left", rtl)
    picture("p20-arabic-chat")

    compose.onNode(box).performTextInput("ما هي عاصمة الإمارات؟")
    compose.onNodeWithContentDescription("إرسال").performClick()
    waitForText("عاصمة دولة الإمارات العربية المتحدة.")
    picture("p21-arabic-answer")

    compose.onNodeWithContentDescription("سجل المحادثات والإعدادات").performClick()
    waitOrFail("the Arabic chat list") { shows("محادثة جديدة") }
    picture("p22-arabic-side-menu")
  }

  @Test fun continueAfterStopAndAnswerAgain() {
    withStandInModel()
    var calls = 0
    useStandIn {
      calls++
      when (calls) {
        1 -> (1..200).joinToString(" ") { "part$it" }
        2 -> "and that is the rest of the answer."
        else -> "Here is a fresh answer instead."
      }
    }
    open()
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitOrFail("the message box") { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    typeAndSend(box, "Tell me a long story")
    waitForText("part5")
    compose.onNodeWithContentDescription("Stop answering").performClick()
    waitForText("Stopped")

    // Continue asks the AI to carry on where it stopped.
    compose.onNodeWithText("Continue").performClick()
    waitForText("that is the rest of the answer.")
    picture("p23-continued")

    // Answer again replaces the newest answer with a new one.
    waitOrFail("the Answer again button") { shows("Answer again") }
    compose.onNode(hasContentDescription("Answer again") or hasText("Answer again"), useUnmergedTree = true).performClick()
    waitForText("Here is a fresh answer instead.")
    waitOrFail("the old answer to go") {
      compose.onAllNodes(hasText("that is the rest of the answer.", substring = true)).fetchSemanticsNodes().isEmpty()
    }
    picture("p24-answered-again")
    assertEquals(3, calls)
  }

  /**
   * Types [text] into the message box and taps Send once the button is ready. On a slow virtual
   * phone the tap could come before the typed text had reached the box, and nothing was sent.
   */
  private fun typeAndSend(box: SemanticsMatcher, text: String) {
    compose.onNode(box).performTextInput(text)
    val send = hasContentDescription("Send") and isEnabled()
    waitOrFail("the Send button") { compose.onAllNodes(send).fetchSemanticsNodes().isNotEmpty() }
    compose.onNode(send).performClick()
  }

  private fun useStandIn(answer: (String) -> String) =
    runBlocking { app.engine.useStandInForTests(Models.E2B.id, answer) }

  private fun shows(label: String): Boolean =
    compose.onAllNodes(hasText(label) or hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

  private fun waitOrFail(what: String, check: () -> Boolean) {
    if (!waitFor(20_000, check)) {
      runCatching { picture("failed-waiting-for-" + what.filter { it.isLetterOrDigit() }.take(20)) }
      throw AssertionError("Never saw $what; engine: ${app.engine.state.value}")
    }
  }

  private fun keyboardShowing(): Boolean {
    var shown = false
    scenario?.onActivity { activity ->
      shown = ViewCompat.getRootWindowInsets(activity.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    }
    return shown
  }

  private fun waitFor(ms: Long, check: () -> Boolean): Boolean {
    val end = System.currentTimeMillis() + ms
    while (System.currentTimeMillis() < end) {
      compose.waitForIdle()
      if (check()) return true
      Thread.sleep(100)
    }
    return check()
  }

  /** Fresh ids each run: the app won't save a chat again once it was deleted while running. */
  private val ANSWER = "Abu Dhabi is the capital of the United Arab Emirates."

  private val SEEDED = System.nanoTime().let { listOf("phone-test-rent-$it", "phone-test-oman-$it") }
}
