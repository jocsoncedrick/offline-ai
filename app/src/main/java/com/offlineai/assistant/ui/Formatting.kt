package com.offlineai.assistant.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.BuildConfig

/**
 * Tidies the model's answer for display. The model writes simple Markdown
 * ("**bold**", "# Heading", "* bullet"); this turns it into real bold text and bullets.
 */
fun formatAnswer(text: String): AnnotatedString = buildAnnotatedString {
  val lines = text.lines()
  lines.forEachIndexed { index, raw ->
    val trimmed = raw.trimStart()
    val indent = raw.length - trimmed.length
    var line = raw
    var heading = false
    if (trimmed.startsWith("#")) {
      line = trimmed.trimStart('#').trim()
      heading = true
    } else if (trimmed.startsWith("* ") || trimmed.startsWith("- ")) {
      line = " ".repeat(indent) + "• " + trimmed.substring(2)
    }

    var position = 0
    var bold = heading
    while (position <= line.length) {
      val marker = line.indexOf("**", position)
      val end = if (marker < 0) line.length else marker
      val piece = line.substring(position, end)
      if (piece.isNotEmpty()) {
        if (bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(piece) }
        else append(piece)
      }
      if (marker < 0) break
      if (!heading) bold = !bold
      position = marker + 2
    }
    if (index < lines.lastIndex) append('\n')
  }
}

/** The answer as plain text, for copying and sharing. */
fun plainAnswer(text: String): String = formatAnswer(text).text

fun copyToClipboard(context: Context, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  clipboard.setPrimaryClip(ClipData.newPlainText("Offline AI", text))
}

fun readClipboard(context: Context): String {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  val clip = clipboard.primaryClip ?: return ""
  if (clip.itemCount == 0) return ""
  return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}

fun shareText(context: Context, text: String) {
  val send =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, text)
    }
  try {
    context.startActivity(Intent.createChooser(send, "Share answer"))
  } catch (e: ActivityNotFoundException) {
    Toast.makeText(context, "No app found to share with.", Toast.LENGTH_LONG).show()
  }
}

/**
 * Opens the phone's email app with a draft to the support address. Nothing is sent
 * until the person presses Send in their email app.
 */
fun reportAnswer(context: Context, question: String?, answer: String, modelName: String) {
  val subject = "Offline AI: report an answer"
  val body = buildString {
    append("What was wrong with this answer?\n\n\n")
    append("--------\n")
    if (!question.isNullOrBlank()) append("Question:\n${question.take(2000)}\n\n")
    append("Answer:\n${answer.take(3000)}\n\n")
    append("App version: ${BuildConfig.VERSION_NAME}\n")
    append("AI model: $modelName\n")
  }
  val uri =
    Uri.parse(
      "mailto:${AppConfig.SUPPORT_EMAIL}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
    )
  val intent =
    Intent(Intent.ACTION_SENDTO, uri).apply {
      putExtra(Intent.EXTRA_EMAIL, arrayOf(AppConfig.SUPPORT_EMAIL))
      putExtra(Intent.EXTRA_SUBJECT, subject)
      putExtra(Intent.EXTRA_TEXT, body)
    }
  try {
    context.startActivity(intent)
  } catch (e: ActivityNotFoundException) {
    Toast.makeText(
        context,
        "No email app found. You can write to ${AppConfig.SUPPORT_EMAIL}.",
        Toast.LENGTH_LONG,
      )
      .show()
  }
}
