package com.offlineai.assistant

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.offlineai.assistant.model.Models
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the real app on a virtual Android phone in the cloud (see .github/workflows/device-test.yml),
 * the closest check to a real phone without one. The AI model itself (several gigabytes) is not
 * downloaded: a stand-in file lets the chat screen open, so its menus and settings can be used.
 * Pictures are saved in the app's files folder under "phone-test" and printed into the build log.
 */
@RunWith(AndroidJUnit4::class)
class PhoneTest {
  @get:Rule val compose = createEmptyComposeRule()

  @get:Rule
  val permissions: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

  private val app: OfflineAiApp
    get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OfflineAiApp

  private var scenario: ActivityScenario<MainActivity>? = null

  @Before fun startClean() {
    app.getSharedPreferences("models", 0).edit().clear().commit()
    app.modelStore.file(Models.E2B).delete()
    app.theme.set(ThemeMode.LIGHT)
    app.modelStore.refresh()
  }

  @After fun close() {
    scenario?.close()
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

  private fun picture(name: String) {
    compose.waitForIdle()
    val dir = File(app.getExternalFilesDir(null), "phone-test").apply { mkdirs() }
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun waitForText(text: String) =
    compose.waitUntil(20_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

  @Test fun firstLaunchOffersTheDownload() {
    open()
    waitForText("Welcome to Offline AI")
    compose.onNodeWithText("One-time download").assertExists()
    picture("p1-first-launch")
  }

  @Test fun chatScreenMenuThemeAndSettings() {
    withStandInModel()
    open()
    compose.waitUntil(20_000) {
      compose.onAllNodes(hasContentDescription("Chat history and settings")).fetchSemanticsNodes().isNotEmpty()
    }
    picture("p2-chat-screen")

    // The message box takes typing; nothing is sent, since there is no real model.
    compose.onNode(hasSetTextAction()).performTextInput("How many days until 1 January?")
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
}
