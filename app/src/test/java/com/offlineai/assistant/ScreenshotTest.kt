package com.offlineai.assistant

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatSummary
import com.offlineai.assistant.ui.AssistantMessage
import com.offlineai.assistant.ui.HistoryDrawer
import com.offlineai.assistant.ui.OfflineAiTheme
import com.offlineai.assistant.ui.PrivacySettings
import com.offlineai.assistant.ui.RenameChatDialog
import com.offlineai.assistant.ui.UserMessage
import com.offlineai.assistant.ui.Welcome
import com.offlineai.assistant.web.WebSource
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

  private fun save(name: String) = captureScreenRoboImage("build/outputs/roborazzi/$name.png")

  /**
   * Shows [content]. With [still], the clock is moved on by hand instead, for screens whose
   * blinking text cursor never lets the test wait until everything is idle.
   */
  private fun show(dark: Boolean, still: Boolean = false, content: @Composable () -> Unit) {
    if (still) compose.mainClock.autoAdvance = false
    compose.setContent {
      OfflineAiTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
      }
    }
    if (still) compose.mainClock.advanceTimeBy(1_000) else compose.waitForIdle()
  }

  @Composable
  private fun History() {
    HistoryDrawer(
      summaries = chats,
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
    )
  }

  @Test fun welcomeLight() {
    show(dark = false) { Welcome(name = "Mark", onAction = {}, onPhoto = {}, photosEnabled = true) }
    save("01-welcome-light")
  }

  @Test fun welcomeDark() {
    show(dark = true) { Welcome(name = "Mark", onAction = {}, onPhoto = {}, photosEnabled = true) }
    save("02-welcome-dark")
  }

  @Test fun conversation() {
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
    show(dark = false) {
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
    save("03-conversation")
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

  @Test fun renameDialog() {
    show(dark = false, still = true) {
      History()
      RenameChatDialog(chats[0], onSave = {}, onDismiss = {})
    }
    save("07-rename-chat")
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
}
