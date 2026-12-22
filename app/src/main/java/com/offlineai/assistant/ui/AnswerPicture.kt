package com.offlineai.assistant.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import com.offlineai.assistant.R

/**
 * An answer drawn as a picture, with the question above it, for sharing in WhatsApp or a status
 * post where a picture reads better than a long text. Arabic is drawn right to left.
 */
object AnswerPicture {
  const val WIDTH = 1080
  private const val PAD = 72f
  /** The longest picture drawn; a longer answer is cut with "…". */
  const val MAX_HEIGHT = 5400

  private const val BACKGROUND = 0xFFF8F8F5.toInt()
  private const val TEXT = 0xFF1B1D1B.toInt()
  private const val MUTED = 0xFF5F6661.toInt()
  private const val BUBBLE = 0xFFE3E8E3.toInt()
  private const val ACCENT = 0xFF2F6B4F.toInt()

  private fun layout(text: CharSequence, paint: TextPaint, width: Int, maxLines: Int = Int.MAX_VALUE): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
      .setAlignment(Layout.Alignment.ALIGN_NORMAL)
      .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
      .setLineSpacing(0f, 1.3f)
      .setMaxLines(maxLines)
      .setEllipsize(TextUtils.TruncateAt.END)
      .build()

  /** Draws [answer] (plain text) under [question], with [footer] at the bottom. */
  fun draw(question: String?, answer: String, footer: String): Bitmap {
    val inner = (WIDTH - 2 * PAD).toInt()
    val askPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 40f; color = TEXT }
    val bodyPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 44f
        color = TEXT
        typeface = Typeface.SERIF
      }
    val footPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 32f; color = MUTED }

    val ask = question?.trim()?.takeIf { it.isNotEmpty() }?.let { layout(it, askPaint, inner - 80, maxLines = 6) }
    val footLayout = layout(footer, footPaint, inner, maxLines = 1)
    val askHeight = ask?.let { it.height + 56f + 48f } ?: 0f
    val fixed = PAD + askHeight + 40f + footLayout.height + PAD
    val bodyLines = ((MAX_HEIGHT - fixed) / (bodyPaint.fontSpacing * 1.3f)).toInt().coerceAtLeast(3)
    val body = layout(answer.trim(), bodyPaint, inner, maxLines = bodyLines)
    val height = (fixed + body.height).toInt().coerceAtMost(MAX_HEIGHT)

    val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(BACKGROUND)
    var y = PAD
    if (ask != null) {
      // The question in a bubble on the trailing side, as in the chat.
      val rtl = ask.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
      val width = (0 until ask.lineCount).maxOf { ask.getLineWidth(it) } + 80f
      val left = if (rtl) PAD else WIDTH - PAD - width
      val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BUBBLE }
      canvas.drawRoundRect(RectF(left, y, left + width, y + ask.height + 56f), 40f, 40f, bubble)
      canvas.save()
      // Lines are laid out across the full width; shift so they sit inside the bubble.
      val lineLeft = (0 until ask.lineCount).minOf { ask.getLineLeft(it) }
      canvas.translate(left + 40f - lineLeft, y + 28f)
      ask.draw(canvas)
      canvas.restore()
      y += ask.height + 56f + 48f
    }
    canvas.save()
    canvas.translate(PAD, y)
    body.draw(canvas)
    canvas.restore()
    y += body.height + 40f
    val line = Paint().apply { color = BUBBLE; strokeWidth = 2f }
    canvas.drawLine(PAD, y - 20f, WIDTH - PAD, y - 20f, line)
    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
    canvas.save()
    canvas.translate(PAD, y)
    footLayout.draw(canvas)
    canvas.restore()
    // The dot sits at the far end from where the footer text starts.
    val footRtl = footLayout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
    val dotX = if (footRtl) PAD + 10f else WIDTH - PAD - 10f
    canvas.drawCircle(dotX, y + footLayout.height / 2f, 10f, dot)
    return bitmap
  }
}

/** Shares an answer as a picture through any app the person picks. */
fun shareAnswerPicture(context: Context, question: String?, answer: String, usedWeb: Boolean = false) {
  try {
    val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val bitmap =
      AnswerPicture.draw(
        question?.let { plainAnswer(it) },
        plainAnswer(answer),
        // An answer that used a web search shouldn't be labelled as answered offline.
        context.getString(if (usedWeb) R.string.picture_footer_web else R.string.picture_footer),
      )
    val file = java.io.File(dir, "answer.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bitmap.recycle()
    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val send =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(Intent.createChooser(send, null))
  } catch (e: Exception) {
    android.widget.Toast.makeText(context, context.getString(R.string.picture_failed), android.widget.Toast.LENGTH_LONG).show()
  }
}
