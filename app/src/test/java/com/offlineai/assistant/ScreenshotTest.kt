package com.offlineai.assistant

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.offlineai.assistant.chat.Attachment
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatSummary
import com.offlineai.assistant.chat.Profile
import com.offlineai.assistant.ui.ThemePicker
import com.offlineai.assistant.ui.LanguagePicker
import com.offlineai.assistant.ui.AnswerSettings
import com.offlineai.assistant.ui.VoiceSettingsSection
import com.offlineai.assistant.ui.AssistantMessage
import com.offlineai.assistant.ui.DayHeading
import com.offlineai.assistant.ui.EngineBanner
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.ui.HistoryDrawer
import com.offlineai.assistant.ui.KeepChatsSetting
import com.offlineai.assistant.ui.OfflineAiTheme
import com.offlineai.assistant.ui.PrivacySettings
import com.offlineai.assistant.ui.UserMessage
import com.offlineai.assistant.ui.Welcome
import com.offlineai.assistant.web.WebSource
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws screens of the app on the build computer and saves them as pictures in
 * app/build/outputs/roborazzi, so changes can be looked at without a phone. The build
 * keeps them with each run as "screenshots". These pictures are not compared with
 * earlier ones: a test only fails if a screen cannot be drawn.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", application = Application::class)
class ScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val now = System.currentTimeMillis()
  private val day = 24L * 60 * 60 * 1000
  private val chats =
    listOf(
      ChatSummary("1", "Trip to Oman", now),
      ChatSummary("2", "Email to my landlord about the heater", now - 1000),
      ChatSummary("3", "Dirham to euro", now - day),
      ChatSummary("4", "Summarise the lease", now - 5 * day),
    )

  private fun save(name: String) {
    captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    assertButtonsHaveLabels(name)
  }

  /**
   * Every button, switch and link on the screen has words a screen reader can say: its own text,
   * the text inside it, or a content description. A button with only an icon and no description
   * is read out as just "button".
   */
  private fun assertButtonsHaveLabels(screen: String) {
    val unlabelled =
      compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes().filter { node ->
        val c = node.config
        val text = c.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
        val description = c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("").orEmpty()
        val editable = c.contains(SemanticsProperties.EditableText)
        // A link inside a sentence is read out with that sentence, which holds its words.
        val inLinkedText =
          node.parent?.config?.getOrNull(SemanticsProperties.Text).orEmpty().any {
            it.getLinkAnnotations(0, it.length).isNotEmpty()
          }
        text.isBlank() && description.isBlank() && !editable && !inLinkedText
      }
    assertTrue(
      "$screen has ${unlabelled.size} button(s) a screen reader can't name, at " +
        unlabelled.joinToString { it.boundsInRoot.toString() },
      unlabelled.isEmpty(),
    )
  }

  /**
   * Shows [content]. Dialogs are left out: in a test their separate window never lets the
   * screen settle, so the rename dialog has no picture.
   */
  private fun show(dark: Boolean, content: @Composable () -> Unit) {
    compose.setContent {
      OfflineAiTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        // A Surface, like the app's Scaffold, so text without its own colour is drawn in the
        // theme's text colour (light on dark) rather than black.
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
      }
    }
    compose.waitForIdle()
  }

  @Composable
  private fun History(summaries: List<ChatSummary> = chats, darkNow: Boolean = false) {
    HistoryDrawer(
      summaries = summaries,
      searchResults = null,
      query = "",
      onQueryChange = {},
      openChatId = "1",
      profileName = "Mark",
      onNewChat = {},
      onOpen = {},
      onDelete = {},
      onShare = {},
      onRename = {},
      onDeleteAll = {},
      onOpenModel = {},
      onOpenProfile = {},
      darkNow = darkNow,
      onToggleTheme = {},
    )
  }

  @Composable
  private fun ThemeSettings(mode: ThemeMode, darkNow: Boolean) {
    Column {
      ThemePicker(mode = mode, onMode = {}, modifier = Modifier.padding(16.dp))
      Box(Modifier.weight(1f)) { History(darkNow = darkNow) }
    }
  }

  @Test fun themeSettingLight() {
    show(dark = false) { ThemeSettings(ThemeMode.LIGHT, darkNow = false) }
    save("23-theme-setting-light")
  }

  @Test fun themeSettingDark() {
    show(dark = true) { ThemeSettings(ThemeMode.DARK, darkNow = true) }
    save("24-theme-setting-dark")
  }

  @Test
  @Config(qualifiers = "+ar-ldrtl")
  fun arabicWelcome() {
    show(dark = false) {
      Column {
        LanguagePicker(AppLanguage.ARABIC, onLanguage = {}, modifier = Modifier.padding(16.dp))
        Box(Modifier.weight(1f)) {
          Welcome(
            name = "Mark",
            onAction = {},
            onPhoto = {},
            photosEnabled = true,
            recent = ChatSummary("t", "رحلة إلى عُمان", 1),
          )
        }
      }
    }
    save("26-arabic-welcome")
  }

  @Test
  @Config(qualifiers = "+ar-ldrtl")
  fun arabicSideMenuDark() {
    show(dark = true) { ThemeSettings(ThemeMode.DARK, darkNow = true) }
    save("27-arabic-side-menu-dark")
  }

  @Test fun welcomeLight() {
    show(dark = false) {
      Welcome(
        name = "Mark",
        onAction = {},
        onPhoto = {},
        photosEnabled = true,
        recent = ChatSummary("t", "Trip to Oman", 1),
      )
    }
    save("01-welcome-light")
  }

  @Test fun welcomeDark() {
    show(dark = true) { Welcome(name = "Mark", onAction = {}, onPhoto = {}, photosEnabled = true) }
    save("02-welcome-dark")
  }

  @Test fun conversation() {
    show(dark = false) { Conversation() }
    save("03-conversation")
  }

  @Test fun conversationLargestText() {
    show(dark = false) {
      val density = LocalDensity.current
      CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * TextSize.LARGEST.scale)
      ) {
        Conversation()
      }
    }
    save("12-conversation-largest-text")
  }

  @Test fun conversationOverTwoDaysWithStoppedAnswer() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DayHeading("Yesterday")
        UserMessage(
          ChatMessage("q1", true, "Explain simply: what is a security deposit?", now - day),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a1",
            false,
            "A security deposit is money you pay the landlord at the start, which you get back when you leave if nothing is damaged.",
            now - day,
          ),
          canRegenerate = false,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
        DayHeading("Today")
        UserMessage(
          ChatMessage("q2", true, "Write a short list of what to check before I move out.", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage("a2", false, "1. Clean the kitchen and bathroom.\n2. Take photos of every room.", now, stopped = true),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("13-conversation-day-headings-and-continue")
  }

  @Test fun answerWithCode() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "How do I add up a list of prices in Python?", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "Use **sum()** on the list:\n\n```py\nprices = [12.5, 30, 7.25]\ntotal = sum(prices)\nprint(total)  # 49.75\n```\n\n" +
              "The copy button on the code puts it on the clipboard.",
            now,
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("15-answer-with-code-dark")
  }

  @Test fun fileQuestionWithSum() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "What do I spend most on each month? And how big is the 1,200 sq ft flat in m²?",
            now,
            attachments = listOf(Attachment("x", "Budget 2027.xlsx", false)),
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "**Rent is the biggest cost** in your budget, then school fees.\n\n" +
              "| Item | Each month |\n|---|---|\n| Rent | 5,000 AED |\n| School fees | 2,400 AED |\n" +
              "| Groceries | 1,800 AED |\n\nThe flat is **111.5 m²**.",
            now,
            calculations = listOf("1200 sqft to m2 = 111.4836 m2"),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("16-excel-file-and-area-sum")
  }

  @Test fun zipChatWithClockAndHijri() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "What did Sara and I plan? When is 1 Ramadan, and what time is it in Manila now?",
            now,
            attachments = listOf(Attachment("x", "Chat with Sara.zip", false)),
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "You and Sara agreed to **book the flights by Friday** and meet at the airport at 6 pm.\n\n" +
              "**1 Ramadan 1448** falls on **Monday 8 February 2027** on the Umm al-Qura calendar " +
              "(it can be a day off where the month follows the moon sighting).\n\n" +
              "It is **21:30** in Manila now.",
            now,
            calculations =
              listOf(
                "1 Ramadan 1448 to gregorian = 2027-02-08, Monday",
                "time in Manila = 21:30 Sunday 20 Dec in Manila (GMT+8)",
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("18-zip-chat-clock-and-hijri")
  }

  @Test fun inviteWithVatAndBillSplit() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "When and where is this dinner? The bill will be about 1,200 AED before VAT, " +
              "with a 10% tip, split between 4 of us.",
            now,
            attachments = listOf(Attachment("x", "Team dinner.ics", false)),
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "The dinner is on **Thursday 24 December, 19:30 to 22:00** (Dubai time) at " +
              "**Pierchic, Al Qasr**, organised by Sara Ali.\n\n" +
              "- **With VAT:** 1,260 AED\n" +
              "- **With the 10% tip:** 1,386 AED in all\n" +
              "- **Each of 4 people:** 346.50 AED",
            now,
            calculations =
              listOf(
                "1200 AED with VAT = 1260 AED (1200 AED + 5% VAT of 60 AED)",
                "1260 AED split 4 ways with 10% tip = 346.50 AED each for 4 " +
                  "(1260 AED + 10% tip of 126 AED = 1386 AED)",
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("19-invite-vat-and-bill-split-dark")
  }

  @Test fun carLoanAndRamadanCountdown() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "What would I pay a month on a 100,000 AED car loan at 4% for 5 years? " +
              "And how many working days are left before Ramadan?",
            now,
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "- **Monthly payment:** 1,841.65 AED for 60 months\n" +
              "- **Paid in all:** 110,499 AED, of which 10,499 AED is interest\n\n" +
              "Banks that quote a flat rate will show a higher payment for the same 4%.\n\n" +
              "1 Ramadan 1448 is expected on **Monday 8 February 2027**, which leaves " +
              "**35 working days** from today (public holidays not taken off).",
            now,
            calculations =
              listOf(
                "monthly payment on 100000 AED at 4% for 5 years = 1841.65 AED a month for 60 months " +
                  "(110499.00 AED in all, 10499.00 AED interest)",
                "1 Ramadan 1448 to gregorian = 2027-02-08, Monday",
                "working days between 2026-12-21 and 2027-02-05 = 35 working days",
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("20-car-loan-and-ramadan-countdown")
  }

  @Test fun travelTimeAndHourlyPay() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "I start a part-time job at 45 AED an hour, 8 hours a day for 22 days. How much is that, " +
              "and how long is the 140 km drive at 120 km/h?",
            now,
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "- **Pay for the month:** 7,920 AED before any deductions\n" +
              "- **Drive:** about 1 hour 10 minutes at a steady 120 km/h\n\n" +
              "Traffic and stops will add time, so leave a little earlier on your first day.",
            now,
            calculations =
              listOf(
                "45 AED an hour, 8 hours a day for 22 days = 7,920 AED (45 × 8 hours × 22 days)",
                "140 km at 120 km/h = 1 hour 10 minutes (140 km at 120 km/h)",
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("65-travel-time-and-hourly-pay-dark")
  }

  /** The calculator line comes from the app's own worked-out sums, tidied for reading. */
  @Test fun shoppingAndFractionSums() {
    fun line(q: String) = com.offlineai.assistant.llm.WorkedOut.shown(com.offlineai.assistant.llm.WorkedOut.find(q)!!)
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "I have 200 AED and tickets are 45 each, how many can I buy? Also, what is 0.625 as a fraction?", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "- **Tickets:** you can buy **4**, with 20 AED left over\n" +
              "- **0.625:** that is **5/8**",
            now,
            calculations =
              listOf(
                line("I have 200 AED, tickets are 45 each, how many can I buy?"),
                line("what is 0.625 as a fraction"),
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("66-shopping-and-fraction-sums")
  }

  private val planned =
    "Here is a plan that keeps you **under 2,400 AED**.\n\n### Saturday\n" +
      "1. Leave Dubai at 8:00 and cross the border at Hatta. The drive takes about five hours.\n2. Check in near Mutrah.\n\n" +
      "* **Wadi Shab** in the morning. Bring water shoes, because the walk crosses wet stones.\n* Lunch in Tiwi\n  * Try the shuwa if it is on the menu today, they only make it on some days\n\n" +
      "| Cost | AED |\n|---|---|\n| Hotel, one night | 650 |\n| Petrol and border fees | 1,480 |\n| **Total** | **2,130** |\n\n" +
      "> Check the visa rules for your passport before you book, they changed this year."

  private fun answered(text: String, ending: String = "") {
    show(dark = false) {
      Column(Modifier.padding(16.dp)) {
        AssistantMessage(
          ChatMessage("a", false, text, now, ending = ending),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
  }

  @Test fun answerWithListsTableAndQuote() {
    answered(planned)
    save("83-lists-table-and-quote")
  }

  /** An Arabic answer reads from the right, also when the app is in English. */
  @Test fun arabicAnswerInTheEnglishApp() {
    answered(
      "إليك أفضل الأماكن للعائلات في الشارقة.\n\n1. واجهة المجاز المائية: نافورة وألعاب للأطفال ومطاعم كثيرة على الماء.\n2. مربى الشارقة للأحياء المائية\n" +
        "3. Al Qasba\n\n| المكان | السعر |\n|---|---|\n| المجاز | 0 |\n| المربى | 25 |\n\n> تحقق من ساعات العمل قبل الذهاب."
    )
    save("84-arabic-answer-in-english-app")
  }

  @Test fun automaticBackupsSetUp() {
    show(dark = false) {
      com.offlineai.assistant.ui.AutoBackupDialog(null, onPickFolder = { _, _ -> }, onEvery = {}, onBackUpNow = {}, onTurnOff = {}, onClose = {})
    }
    save("86-automatic-backups-set-up")
  }

  @Test fun automaticBackupsWithAProblem() {
    show(dark = true) {
      com.offlineai.assistant.ui.AutoBackupDialog(
        com.offlineai.assistant.chat.AutoBackupChoice(
          com.offlineai.assistant.chat.BackupEvery.WEEK,
          "Documents",
          locked = true,
          problem = com.offlineai.assistant.chat.BackupProblem.FOLDER,
        ),
        onPickFolder = { _, _ -> },
        onEvery = {},
        onBackUpNow = {},
        onTurnOff = {},
        onClose = {},
      )
    }
    save("87-automatic-backups-problem-dark")
  }

  @Test fun answerThatRanOutOfRoom() {
    answered("1. Kite Beach: open all day\n2. Al Mamzar Beach Park: 08:00 to", ending = com.offlineai.assistant.chat.AnswerEnding.NO_ROOM)
    compose.onNodeWithText("The answer reached its length limit").assertExists()
    compose.onNodeWithText("Continue").assertExists()
    save("85-ran-out-of-room")
  }

  /** When the model gets the sum wrong, the app puts the calculator's figure first. */
  @Test fun calculatorFigureAboveAWrongAnswer() {
    val q = "How much is 1 kg of mangoes if 250 g costs 6 AED?"
    val sum = com.offlineai.assistant.llm.WorkedOut.find(q)!!
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, q, now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "**The calculator got ${com.offlineai.assistant.llm.WorkedOut.differsFigure(sum)}**, which differs from the answer below.\n\n" +
              "1 kg of mangoes costs about 1.56 AED.",
            now,
            calculations = listOf(com.offlineai.assistant.llm.WorkedOut.shown(sum)),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("82-calculator-figure-above-wrong-answer")
  }

  @Test fun oldOfficeFilesWithChequeSplit() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "Does the rent in my old lease match the budget sheet? How much is each cheque?",
            now,
            attachments =
              listOf(
                Attachment("x", "Tenancy 2019.doc", false),
                Attachment("y", "Budget 2019.xls", false),
                Attachment("z", "Move plan.ppt", false),
              ),
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "**Yes, they match.** The lease says **AED 85,000 a year, paid in 4 cheques**, and the " +
              "Rent row of the budget sheet is 85,000.\n\n" +
              "- **Each cheque:** 21,250 AED\n" +
              "- **Deposit:** 4,250 AED, from the table in the lease\n\n" +
              "Slide 2 of the move plan lists the same rent.",
            now,
            calculations = listOf("85000 / 4 = 21250"),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("21-old-word-excel-powerpoint-files")
  }

  @Test fun longRecordingSummary() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "Write out what is said in this recording, then sum it up in a few lines.",
            now,
            attachments =
              listOf(Attachment("v", "Team meeting.m4a", isImage = false, isAudio = true)),
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "The team agreed to move the launch to 12 January and to test on Samsung phones first.\n\n" +
              "- **Dates:** launch on 12 January, test build by 5 January.\n" +
              "- **Names:** Aisha, Omar.\n" +
              "- **Tasks:** Omar sends the test build; Aisha books two Samsung phones.\n\n" +
              com.offlineai.assistant.chat.AudioPrompt.writtenOut(
                "What was said",
                listOf(
                  "Team meeting.m4a" to
                    listOf(
                      0 to "Morning all. We can't make the 5th, so let's move the launch to the 12th of January.",
                      29 to "Omar, can you have the test build ready by the 5th? Aisha, please book two Samsung phones.",
                      58 to "Great, thanks everyone.",
                    )
                ),
              ),
            now,
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("33-long-recording-summary")
  }

  @Test fun voiceNoteDark() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "What does Sara want me to bring on Friday?",
            now,
            attachments =
              listOf(Attachment("v", "Voice note from Sara.m4a", isImage = false, isAudio = true)),
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "**Sara asks you to bring the cake and 2 bottles of water.**\n\n" +
              "She says: \"Hi, it's Sara. For Friday, can you pick up the cake from the bakery " +
              "near you, and bring two bottles of water? Lunch is at 1, see you then.\"",
            now,
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("31-voice-note-recording-dark")
  }

  @Test fun recordVoiceNote() {
    show(dark = false) {
      Column(Modifier.padding(16.dp)) {
        com.offlineai.assistant.ui.RecordingPanel(seconds = 7.4f, level = 0.5f, onDone = {}, onCancel = {})
      }
    }
    save("32-record-a-voice-note")
  }

  @Test fun sunriseAndQiblaDark() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "When are sunrise and sunset in Dubai on Monday 21 December? And which way is the Qibla from here?",
            now,
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "- **Sunrise:** 06:59\n" +
              "- **Sunset:** 17:34, so about 10 h 34 min of daylight\n" +
              "- **Qibla:** 258° from true north, a little south of due west (west-southwest), " +
              "1,631 km to the Kaaba\n\n" +
              "A phone compass may point to magnetic north, which can be a few degrees off.",
            now,
            calculations =
              listOf(
                "sunrise and sunset in Dubai on 2026-12-21 = In Dubai on Monday 21 Dec 2026: " +
                  "sunrise 06:59, sunset 17:34 (10 h 34 min of daylight)",
                "qibla from Dubai = Qibla from Dubai: 258.2 degrees from true north, clockwise " +
                  "(west-southwest), 1,631 km to the Kaaba. A phone compass may show magnetic north, " +
                  "which can differ by a few degrees.",
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("22-sunrise-sunset-and-qibla-dark")
  }

  @Test fun arabicWeatherQuestion() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "كيف الجو في دبي غداً؟", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "غداً في دبي مشمس، والعظمى **27°** والصغرى **19°**، والرياح خفيفة.",
            now,
            sources = listOf(WebSource("Open-Meteo", "https://open-meteo.com")),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("17-arabic-weather-dark")
  }

  @Composable
  private fun Conversation() {
    val question = ChatMessage("q", true, "What's 250 dirhams in euros, and the weather in Muscat?", now)
    val answer =
      ChatMessage(
        "a",
        false,
        "**250 AED is about 61 EUR** at today's rate.\n\n" +
          "| Day | Muscat |\n|---|---|\n| Sunday | 27°C, sunny |\n| Monday | 26°C, clear |",
        now,
        sources =
          listOf(
            WebSource("ExchangeRate-API", "https://www.exchangerate-api.com"),
            WebSource("Open-Meteo", "https://open-meteo.com"),
          ),
      )
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
      UserMessage(question, canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {})
      AssistantMessage(
        answer,
        canRegenerate = true,
        speaking = false,
        onCopy = {},
        onShare = {},
        onRegenerate = {},
        onReport = {},
        onRate = {},
        onSpeak = {},
      )
    }
  }

  @Test fun historyPinnedAndBackup() {
    val withPins =
      listOf(ChatSummary("p", "Lease for the new flat", now - 40 * day, pinned = true)) + chats
    show(dark = false) { History(withPins) }
    save("10-history-pinned-and-backup")
  }

  @Test fun answerAndVoiceSettings() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        com.offlineai.assistant.ui.TextSizeSetting(TextSize.LARGE) {}
        AnswerSettings(answerLength = Profile.SHORT, style = Profile.TEACHER, onAnswerLength = {})
        VoiceSettingsSection(
          readAloud = true,
          handsFree = false,
          speed = com.offlineai.assistant.voice.SpeechSpeed.NORMAL,
          onReadAloud = {},
          onHandsFree = {},
          onSpeed = {},
          listenLanguage = "ar-AE",
        )
      }
    }
    save("11-settings-answers-text-size-voice")
  }

  @Test fun historyList() {
    show(dark = false) { History() }
    save("04-history")
  }

  @Test fun historyMenu() {
    show(dark = false) { History() }
    compose.onNodeWithText("Trip to Oman").performTouchInput { longClick() }
    compose.waitForIdle()
    save("05-history-menu-rename-share-delete")
  }

  @Test fun historyMenuDark() {
    show(dark = true) { History() }
    compose.onNodeWithText("Trip to Oman").performTouchInput { longClick() }
    compose.waitForIdle()
    save("06-history-menu-dark")
  }

  @Test fun privacySwitches() {
    show(dark = false) {
      Column(Modifier.padding(16.dp)) {
        PrivacySettings(
          lockOn = false,
          canLock = true,
          hideScreens = true,
          onLockChange = {},
          onHideScreensChange = {},
        )
      }
    }
    save("08-privacy-hide-from-screenshots")
  }

  @Test fun privacyWithLock() {
    show(dark = true) {
      Column(Modifier.padding(16.dp)) {
        PrivacySettings(
          lockOn = true,
          canLock = true,
          hideScreens = false,
          onLockChange = {},
          onHideScreensChange = {},
        )
      }
    }
    save("09-privacy-lock-on-dark")
  }

  @Test
  @Config(qualifiers = "+ar-ldrtl")
  fun arabicSettings() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        com.offlineai.assistant.ui.TextSizeSetting(TextSize.LARGE) {}
        AnswerSettings(answerLength = Profile.SHORT, style = Profile.TEACHER, onAnswerLength = {})
        VoiceSettingsSection(
          readAloud = true,
          handsFree = false,
          speed = com.offlineai.assistant.voice.SpeechSpeed.NORMAL,
          onReadAloud = {},
          onHandsFree = {},
          onSpeed = {},
          listenLanguage = "ar-AE",
        )
        PrivacySettings(lockOn = false, canLock = true, hideScreens = true, onLockChange = {}, onHideScreensChange = {})
        KeepChatsSetting(keep = com.offlineai.assistant.chat.KeepChats.DAYS_30, onKeep = {})
      }
    }
    save("28-arabic-settings")
  }

  @Test fun privacyAndKeepChats() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PrivacySettings(
          lockOn = true,
          canLock = true,
          hideScreens = true,
          onLockChange = {},
          onHideScreensChange = {},
        )
        KeepChatsSetting(keep = com.offlineai.assistant.chat.KeepChats.DAYS_30, onKeep = {})
      }
    }
    save("14-privacy-and-keep-chats")
  }

  @Test fun damagedModelFile() {
    show(dark = false) {
      Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EngineBanner(
          LlmEngine.State.Failed(false, "INVALID_ARGUMENT: Invalid magic number or failed to read", damaged = true),
          onRetry = {},
        )
        EngineBanner(LlmEngine.State.Failed(false, "Failed to create engine: INTERNAL"), onRetry = {})
        EngineBanner(LlmEngine.State.Failed(true, "Out of memory"), onRetry = {})
      }
    }
    save("25-model-problems-in-plain-words")
  }

  @Test
  @Config(qualifiers = "+ar-ldrtl")
  fun arabicModelProblemsDark() {
    show(dark = true) {
      Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EngineBanner(
          LlmEngine.State.Failed(false, "INVALID_ARGUMENT: Invalid magic number or failed to read", damaged = true),
          onRetry = {},
        )
        EngineBanner(LlmEngine.State.Failed(true, "Out of memory"), onRetry = {})
      }
    }
    save("29-arabic-model-problems-dark")
  }

  @Test
  @Config(qualifiers = "+ar-ldrtl")
  fun arabicQuickActionAndOfflineNote() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage(
            "q",
            true,
            "اعتذر لفريق العمل عن تأخير التقرير إلى يوم الخميس",
            now,
            action = "email",
            options = mapOf("tone" to "friendly", "length" to "short"),
          ),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "مرحبًا فريق العمل،\n\nأعتذر عن تأخير التقرير. سأرسله يوم الخميس",
            now,
            stopped = true,
            calculations = listOf("3 + 2 = 5"),
            web = com.offlineai.assistant.web.WebUse.OFFLINE,
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("30-arabic-quick-action-and-offline-note")
  }

  @Test fun addToCalendar() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "Remind me about the dentist on Tuesday at 10 and to pay the rent on 1 January", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "Here are both. Tap each button to add it to your calendar.",
            now,
            events =
              listOfNotNull(
                com.offlineai.assistant.chat.CalendarEvent.parse("Dentist", "2026-12-22 10:00", 30),
                com.offlineai.assistant.chat.CalendarEvent.parse("Pay the rent", "2027-01-01"),
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("34-add-to-calendar")
  }

  @Test fun timerAndAlarm() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "Set a 10 minute timer for the eggs and wake me at 6:30 tomorrow", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "Tap the buttons to start the timer and set the alarm in your clock app.",
            now,
            clocks =
              listOfNotNull(
                com.offlineai.assistant.chat.ClockAction.parse("timer", "Eggs", seconds = 600),
                com.offlineai.assistant.chat.ClockAction.parse("alarm", time = "06:30"),
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("35-timer-and-alarm-dark")
  }

  @Test fun openInMaps() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "How do I get to the Louvre Abu Dhabi from Dubai Marina?", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "By car it is a straight drive south on Sheikh Zayed Road (E11) towards Abu Dhabi, then " +
              "onto Saadiyat Island. Tap the button below for the map and live directions.",
            now,
            places =
              listOfNotNull(
                com.offlineai.assistant.chat.MapPlace.parse("Louvre Abu Dhabi, Saadiyat Island, Abu Dhabi", "Louvre Abu Dhabi")
              ),
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("36-open-in-maps")
  }

  @Test fun tappableLinks() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "How do I renew my car registration in Dubai?", now),
          canEdit = true,
          onCopy = {},
          onEdit = {},
          onSaveTemplate = {},
        )
        AssistantMessage(
          ChatMessage(
            "a",
            false,
            "You can renew it online on [the RTA website](https://www.rta.ae) or in the RTA app.\n\n" +
              "- **Before you start:** the car needs valid insurance and a passed test if it is over 3 years old.\n" +
              "- **Questions:** call 800 9090 or write to ask@rta.ae.",
            now,
          ),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("37-tappable-links")
  }

  @Test fun emailDraftButton() {
    val question = "Write an email to hr@example.com asking for 3 days of leave next week"
    val answer =
      "Here's a draft you can send:\n\n**Subject:** Leave request for 3 days next week\n\nDear HR team,\n\n" +
        "I would like to request three days of annual leave from Monday to Wednesday next week. " +
        "My tasks are up to date and a colleague has agreed to cover for me.\n\nThank you,\nMark"
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(ChatMessage("q", true, question, now), canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {})
        AssistantMessage(
          ChatMessage("a", false, answer, now, email = com.offlineai.assistant.chat.EmailDraft.from(question, answer)),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("39-open-email-in-email-app")
  }

  @Test fun whatsNewCard() {
    show(dark = false) {
      com.offlineai.assistant.ui.Welcome(
        name = "Mark",
        onAction = {},
        onPhoto = {},
        photosEnabled = true,
        showWhatsNew = true,
      )
    }
    save("40-whats-new")
  }

  @Test
  @Config(qualifiers = "+ar-ldrtl")
  fun arabicEmailAndWhatsNew() {
    val question = "اكتب ايميل لمديري أطلب إجازة يوم الخميس"
    val answer =
      "إليك مسودة:\n\n**الموضوع:** طلب إجازة يوم الخميس\n\nالسيد المدير المحترم،\n\n" +
        "أرجو الموافقة على منحي إجازة يوم الخميس القادم لظرف عائلي، وقد أنهيت المهام المطلوبة مني.\n\nمع الشكر،\nمارك"
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(ChatMessage("q", true, question, now), canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {})
        AssistantMessage(
          ChatMessage("a", false, answer, now, email = com.offlineai.assistant.chat.EmailDraft.from(question, answer)),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
        com.offlineai.assistant.ui.WhatsNewCard(onDismiss = {})
      }
    }
    save("41-arabic-email-and-whats-new")
  }

  @Test fun whatsAppMessageButton() {
    val question = "Write a WhatsApp message to my landlord saying the AC is broken"
    val answer =
      "Here's a message you can send:\n\nHi Ahmed, the AC in the flat stopped working last night. " +
        "Could someone come and look at it this week? Thank you."
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(ChatMessage("q", true, question, now), canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {})
        AssistantMessage(
          ChatMessage("a", false, answer, now, textMessage = com.offlineai.assistant.chat.MessageDraft.from(question, answer)),
          canRegenerate = true,
          speaking = false,
          onCopy = {},
          onShare = {},
          onRegenerate = {},
          onReport = {},
          onRate = {},
          onSpeak = {},
        )
      }
    }
    save("42-send-message")
  }

  @Test fun phoneAssistantSetting() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        com.offlineai.assistant.ui.AssistantSetting(isAssistant = false, onOpenSettings = {})
        com.offlineai.assistant.ui.AssistantSetting(isAssistant = true, onOpenSettings = {})
      }
    }
    save("45-phone-assistant-setting-dark")
  }

  @Test fun emergencyNumbers() {
    show(dark = false) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(
          ChatMessage("q", true, "Car accident near Mall of the Emirates, my friend is bleeding badly", now),
          canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {},
        )
        com.offlineai.assistant.ui.EmergencyCard(com.offlineai.assistant.chat.Emergency.UAE)
      }
    }
    save("46-emergency-numbers")
  }

  @Test
  @Config(qualifiers = "+ar-ldrtl")
  fun arabicEmergencyNumbers() {
    show(dark = true) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UserMessage(ChatMessage("q", true, "يوجد حريق في المطبخ، ماذا أفعل؟", now), canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {})
        com.offlineai.assistant.ui.EmergencyCard(com.offlineai.assistant.chat.Emergency.UAE)
      }
    }
    save("47-arabic-emergency-numbers-dark")
  }

  @Test fun closedLastTimeCard() {
    show(dark = false) {
      com.offlineai.assistant.ui.Welcome(
        name = "Mark",
        onAction = {},
        onPhoto = {},
        photosEnabled = true,
        problem = com.offlineai.assistant.ProblemReport.Report(com.offlineai.assistant.ProblemReport.Cause.MEMORY, 0L, ""),
      )
    }
    save("48-closed-last-time")
  }

  /** Text twice the normal size, the most Android's own font size setting allows. */
  @Composable
  private fun DoubleText(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, 2f), content = content)
  }

  @Test fun welcomeDoubleText() {
    show(dark = false) {
      DoubleText {
        com.offlineai.assistant.ui.Welcome(
          name = "Mark",
          onAction = {},
          onPhoto = {},
          photosEnabled = true,
          showWhatsNew = true,
          problem = com.offlineai.assistant.ProblemReport.Report(com.offlineai.assistant.ProblemReport.Cause.CRASH, 0L, ""),
        )
      }
    }
    save("49-welcome-double-text")
  }

  @Test fun answerButtonsDoubleText() {
    val question = "Car accident, call an ambulance. Then write a WhatsApp message to Ahmed saying I'll be late"
    val answer = "Here's a message you can send:\n\nHi Ahmed, I've been in a small accident and will be late. I'm fine."
    show(dark = true) {
      DoubleText {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
          UserMessage(ChatMessage("q", true, question, now), canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {})
          com.offlineai.assistant.ui.EmergencyCard(com.offlineai.assistant.chat.Emergency.UAE)
          AssistantMessage(
            ChatMessage("a", false, answer, now, textMessage = com.offlineai.assistant.chat.MessageDraft.from(question, answer)),
            canRegenerate = true,
            speaking = false,
            onCopy = {},
            onShare = {},
            onRegenerate = {},
            onReport = {},
            onRate = {},
            onSpeak = {},
          )
        }
      }
    }
    save("50-answer-buttons-double-text-dark")
  }
}
