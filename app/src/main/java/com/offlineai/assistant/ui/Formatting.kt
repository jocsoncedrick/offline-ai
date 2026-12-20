package com.offlineai.assistant.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.offlineai.assistant.AppConfig
import com.offlineai.assistant.BuildConfig

/** The answer as plain text without Markdown marks, for copying, sharing and reading aloud. */
fun plainAnswer(text: String): String = AnswerFormat.plain(text)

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
