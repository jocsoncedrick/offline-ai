package com.offlineai.assistant

import android.app.Application
import android.graphics.Bitmap
import com.offlineai.assistant.ui.AnswerPicture
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class AnswerPictureTest {
  private fun save(bitmap: Bitmap, name: String) {
    val file = File("build/outputs/roborazzi/$name.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  @Test
  fun drawsQuestionAnswerAndFooter() {
    val bitmap =
      AnswerPicture.draw(
        "What should I pack for a weekend camping trip in Hatta in January?",
        "Nights in Hatta in January can drop to around 10°C, so pack layers.\n\n" +
          "• A warm jacket and a hat for the evening\n" +
          "• A sleeping bag rated for cool nights\n" +
          "• 4 to 5 litres of water a person each day\n" +
          "• A torch, power bank and first aid kit\n" +
          "• Sunscreen and sunglasses for the day\n\n" +
          "Check the weather the day before, as wadis can flood after rain.",
        "Answered offline by Off-Grid AI",
      )
    assertEquals(AnswerPicture.WIDTH, bitmap.width)
    assertTrue(bitmap.height in 600..AnswerPicture.MAX_HEIGHT)
    save(bitmap, "43-answer-as-picture")
  }

  @Test
  fun drawsArabicRightToLeft() {
    val bitmap =
      AnswerPicture.draw(
        "ما هي أفضل الأوقات لزيارة برج خليفة؟",
        "أفضل وقت للزيارة هو قبل غروب الشمس بقليل، لترى المدينة في النهار ثم أضواءها في الليل.\n\n" +
          "• احجز التذاكر مسبقاً لأن أوقات الغروب تنفد بسرعة\n" +
          "• أيام الأسبوع أهدأ من عطلة نهاية الأسبوع",
        "أجاب عنه Off-Grid AI بدون إنترنت",
      )
    save(bitmap, "44-arabic-answer-as-picture")
  }

  @Test
  fun longAnswerIsCut() {
    val bitmap = AnswerPicture.draw(null, "A long line of text. ".repeat(3000), "Footer")
    assertTrue(bitmap.height <= AnswerPicture.MAX_HEIGHT)
  }
}
