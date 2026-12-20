package com.offlineai.assistant

import android.app.Application
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatSummary
import com.offlineai.assistant.ui.AssistantMessage
import com.offlineai.assistant.ui.OfflineAiTheme
import com.offlineai.assistant.ui.UserMessage
import com.offlineai.assistant.ui.Welcome
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Preview pictures of new icon and colour ideas for Mark to pick from. Nothing here changes
 * the app: the real icon and colours stay as they are until he chooses.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", application = Application::class)
class IconOptionsTest {
  @get:Rule val compose = createComposeRule()

  private class Option(
    val key: String,
    val name: String,
    val iconBackground: Color,
    val paths: List<Pair<String, Color>>,
    val light: ColorScheme,
    val dark: ColorScheme,
  )

  private val bubble =
    "M38,36h32a8,8 0,0 1,8 8v18a8,8 0,0 1,-8 8H52l-10,9v-9h-4a8,8 0,0 1,-8 -8V44a8,8 0,0 1,8 -8z"
  private val spark = "M54,43l2.6,6.4L63,52l-6.4,2.6L54,61l-2.6,-6.4L45,52l6.4,-2.6z"
  private val crescent =
    "M49.46,34.52A20,20 0,1 0,73.48 58.54A17,17 0,0 1,49.46 34.52z"
  private val smallSpark = "M71,31l1.8,4.4L77,37.2l-4.2,1.8L71,43.4l-1.8,-4.4L65,37.2l4.2,-1.8z"

  private val current =
    Option(
      "0-now", "Now", Color(0xFF2F6B4F),
      listOf(bubble to Color.White, spark to Color(0xFF2F6B4F)),
      lightColorScheme(), darkColorScheme(),
    )

  private val midnight =
    Option(
      "1-midnight", "Midnight", Color(0xFF3A3F9E),
      listOf(crescent to Color.White, smallSpark to Color(0xFFFFC857)),
      lightColorScheme(
        primary = Color(0xFF4B4FC8), onPrimary = Color.White,
        primaryContainer = Color(0xFFE1E1FF), onPrimaryContainer = Color(0xFF14155A),
        secondaryContainer = Color(0xFFE4E3F3), onSecondaryContainer = Color(0xFF1E1E33),
        background = Color(0xFFF8F8FC), onBackground = Color(0xFF1B1B22),
        surface = Color(0xFFF8F8FC), onSurface = Color(0xFF1B1B22),
        surfaceVariant = Color(0xFFECECF4), onSurfaceVariant = Color(0xFF5D5D6B),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F2F8),
        surfaceContainer = Color(0xFFEDEDF4), surfaceContainerHigh = Color(0xFFE7E7EF),
        surfaceContainerHighest = Color(0xFFE1E1EA),
        outline = Color(0xFF85859A), outlineVariant = Color(0xFFDCDCE6),
      ),
      darkColorScheme(
        primary = Color(0xFFBDBEFF), onPrimary = Color(0xFF1F2170),
        primaryContainer = Color(0xFF34379A), onPrimaryContainer = Color(0xFFE1E1FF),
        secondaryContainer = Color(0xFF34344A), onSecondaryContainer = Color(0xFFE3E2F5),
        background = Color(0xFF14151C), onBackground = Color(0xFFE5E5EE),
        surface = Color(0xFF14151C), onSurface = Color(0xFFE5E5EE),
        surfaceVariant = Color(0xFF2A2B36), onSurfaceVariant = Color(0xFFB7B7C6),
        surfaceContainerLowest = Color(0xFF0F1016), surfaceContainerLow = Color(0xFF1A1B23),
        surfaceContainer = Color(0xFF1F2029), surfaceContainerHigh = Color(0xFF272833),
        surfaceContainerHighest = Color(0xFF31323E),
        outline = Color(0xFF8B8B9C), outlineVariant = Color(0xFF3B3C48),
      ),
    )

  private val desert =
    Option(
      "2-desert", "Desert", Color(0xFF0F5F5A),
      listOf(bubble to Color.White, spark to Color(0xFFE0A93B)),
      lightColorScheme(
        primary = Color(0xFF0F6B64), onPrimary = Color.White,
        primaryContainer = Color(0xFFCDEBE6), onPrimaryContainer = Color(0xFF00302C),
        secondaryContainer = Color(0xFFF3E6C8), onSecondaryContainer = Color(0xFF3D2E05),
        tertiary = Color(0xFFA8741A),
        background = Color(0xFFFBF8F2), onBackground = Color(0xFF1D1B17),
        surface = Color(0xFFFBF8F2), onSurface = Color(0xFF1D1B17),
        surfaceVariant = Color(0xFFEFEAE0), onSurfaceVariant = Color(0xFF625C50),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F2EA),
        surfaceContainer = Color(0xFFF1ECE3), surfaceContainerHigh = Color(0xFFEBE6DC),
        surfaceContainerHighest = Color(0xFFE4DFD5),
        outline = Color(0xFF8C8577), outlineVariant = Color(0xFFE0DACD),
      ),
      darkColorScheme(
        primary = Color(0xFF7FD3C8), onPrimary = Color(0xFF003733),
        primaryContainer = Color(0xFF1A4F4A), onPrimaryContainer = Color(0xFFC9EEE8),
        secondaryContainer = Color(0xFF4A3F26), onSecondaryContainer = Color(0xFFF3E3BD),
        tertiary = Color(0xFFE9C46A),
        background = Color(0xFF141817), onBackground = Color(0xFFE7E3DA),
        surface = Color(0xFF141817), onSurface = Color(0xFFE7E3DA),
        surfaceVariant = Color(0xFF2A2F2D), onSurfaceVariant = Color(0xFFBDB7AA),
        surfaceContainerLowest = Color(0xFF0F1211), surfaceContainerLow = Color(0xFF1A1F1D),
        surfaceContainer = Color(0xFF1F2422), surfaceContainerHigh = Color(0xFF272C2A),
        surfaceContainerHighest = Color(0xFF313634),
        outline = Color(0xFF8E9590), outlineVariant = Color(0xFF3C423F),
      ),
    )

  private val graphite =
    Option(
      "3-graphite", "Graphite", Color(0xFF1C2124),
      listOf(bubble to Color(0xFFC6F36B), spark to Color(0xFF1C2124)),
      lightColorScheme(
        primary = Color(0xFF3E6B12), onPrimary = Color.White,
        primaryContainer = Color(0xFFD7F5A8), onPrimaryContainer = Color(0xFF142400),
        secondaryContainer = Color(0xFFE3E6DF), onSecondaryContainer = Color(0xFF1E211C),
        background = Color(0xFFF7F8F6), onBackground = Color(0xFF1A1C19),
        surface = Color(0xFFF7F8F6), onSurface = Color(0xFF1A1C19),
        surfaceVariant = Color(0xFFECEEE9), onSurfaceVariant = Color(0xFF5B605A),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F3EF),
        surfaceContainer = Color(0xFFECEEE9), surfaceContainerHigh = Color(0xFFE6E8E3),
        surfaceContainerHighest = Color(0xFFE0E2DD),
        outline = Color(0xFF858A84), outlineVariant = Color(0xFFDADDD7),
      ),
      darkColorScheme(
        primary = Color(0xFFB8F25E), onPrimary = Color(0xFF1F3500),
        primaryContainer = Color(0xFF2F4D0A), onPrimaryContainer = Color(0xFFD7F5A8),
        secondaryContainer = Color(0xFF2C3235), onSecondaryContainer = Color(0xFFDDE2E5),
        background = Color(0xFF121416), onBackground = Color(0xFFE3E5E2),
        surface = Color(0xFF121416), onSurface = Color(0xFFE3E5E2),
        surfaceVariant = Color(0xFF262A2D), onSurfaceVariant = Color(0xFFB5BAB5),
        surfaceContainerLowest = Color(0xFF0D0F10), surfaceContainerLow = Color(0xFF181B1D),
        surfaceContainer = Color(0xFF1D2023), surfaceContainerHigh = Color(0xFF25292C),
        surfaceContainerHighest = Color(0xFF2F3336),
        outline = Color(0xFF898F8A), outlineVariant = Color(0xFF383D40),
      ),
    )

  private val options = listOf(midnight, desert, graphite)

  /** Draws the visible middle of an adaptive icon (72 of its 108 units), as the launcher shows it. */
  @Composable
  private fun AppIcon(option: Option, size: Int) {
    Box(
      Modifier.size(size.dp).clip(CircleShape).background(option.iconBackground),
      contentAlignment = Alignment.Center,
    ) {
      Image(iconVector(option), contentDescription = null, modifier = Modifier.size(size.dp))
    }
  }

  private fun iconVector(option: Option): ImageVector {
    val builder =
      ImageVector.Builder(defaultWidth = 72.dp, defaultHeight = 72.dp, viewportWidth = 72f, viewportHeight = 72f)
    builder.addGroup(translationX = -18f, translationY = -18f)
    for ((data, colour) in option.paths) builder.addPath(pathData = addPathNodes(data), fill = SolidColor(colour))
    builder.clearGroup()
    return builder.build()
  }

  private fun save(name: String) = captureScreenRoboImage("build/outputs/roborazzi/options/$name.png")

  @Test fun iconsOnHomeScreen() {
    compose.setContent {
      Box(
        Modifier.fillMaxSize()
          .background(Brush.verticalGradient(listOf(Color(0xFF41607E), Color(0xFFB98F72), Color(0xFFE6C29A)))),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
          Text("Offline AI icon ideas", color = Color.White, fontSize = 22.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            for (o in listOf(current) + options) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(o, 64)
                Text(
                  if (o === current) "Today" else o.name,
                  color = Color.White,
                  fontSize = 13.sp,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(top = 6.dp),
                )
              }
            }
          }
        }
      }
    }
    compose.waitForIdle()
    save("icons-on-home-screen")
  }

  private fun themed(option: Option, dark: Boolean, content: @Composable () -> Unit) {
    compose.setContent {
      OfflineAiTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        MaterialTheme(
          colorScheme = if (dark) option.dark else option.light,
          typography = MaterialTheme.typography,
          shapes = MaterialTheme.shapes,
        ) {
          Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
        }
      }
    }
    compose.waitForIdle()
  }

  @Composable
  private fun Chat(option: Option) {
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(option, 40)
        Text("Offline AI", style = MaterialTheme.typography.titleLarge)
      }
      UserMessage(
        ChatMessage("q", true, "What should I pack for a weekend in Hatta?", now),
        canEdit = true, onCopy = {}, onEdit = {}, onSaveTemplate = {},
      )
      AssistantMessage(
        ChatMessage(
          "a", false,
          "For a cool December weekend in Hatta:\n\n1. **A warm jacket** for the evenings.\n2. **Hiking shoes** for the dam trails.\n3. **Water and snacks**, since shops are few.",
          now,
        ),
        canRegenerate = true, speaking = false,
        onCopy = {}, onShare = {}, onRegenerate = {}, onReport = {}, onRate = {}, onSpeak = {},
      )
    }
  }

  private fun light(o: Option) {
    themed(o, dark = false) {
      Welcome(name = "Mark", onAction = {}, onPhoto = {}, photosEnabled = true, recent = ChatSummary("t", "Trip to Oman", 1))
    }
    save("${o.key}-light")
  }

  private fun dark(o: Option) {
    themed(o, dark = true) { Chat(o) }
    save("${o.key}-dark")
  }

  @Test fun midnightLight() = light(midnight)

  @Test fun midnightDark() = dark(midnight)

  @Test fun desertLight() = light(desert)

  @Test fun desertDark() = dark(desert)

  @Test fun graphiteLight() = light(graphite)

  @Test fun graphiteDark() = dark(graphite)
}
