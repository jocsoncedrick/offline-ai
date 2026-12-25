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
import com.offlineai.assistant.R

/** The answer as plain text without Markdown marks, for copying, sharing and reading aloud. */
fun plainAnswer(text: String): String = AnswerFormat.plain(text)

/** An answer as it is read aloud (see [AnswerFormat.spoken]). */
fun spokenAnswer(text: String): String = AnswerFormat.spoken(text)

fun copyToClipboard(context: Context, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  clipboard.setPrimaryClip(ClipData.newPlainText("Off-Grid AI", text))
}

fun readClipboard(context: Context): String {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  val clip = clipboard.primaryClip ?: return ""
  if (clip.itemCount == 0) return ""
  return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}

fun shareText(context: Context, text: String, title: String? = null) {
  val send =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, text)
    }
  try {
    context.startActivity(Intent.createChooser(send, title ?: words(context, R.string.share_answer)))
  } catch (e: ActivityNotFoundException) {
    Toast.makeText(context, words(context, R.string.no_app_to_share), Toast.LENGTH_LONG).show()
  }
}

/**
 * Opens the phone's email app with a draft to the support address. Nothing is sent
 * until the person presses Send in their email app.
 */
fun reportAnswer(context: Context, question: String?, answer: String, modelName: String) {
  val subject = "Off-Grid AI: report an answer"
  val body = buildString {
    append("What was wrong with this answer?\n\n\n")
    append("--------\n")
    if (!question.isNullOrBlank()) append("Question:\n${question.take(2000)}\n\n")
    append("Answer:\n${answer.take(3000)}\n\n")
    append("App version: ${BuildConfig.VERSION_NAME}\n")
    append("AI model: $modelName\n")
  }
  if (AppConfig.SUPPORT_EMAIL.isEmpty()) {
    shareText(context, body, subject)
    return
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
        words(context, R.string.no_email_app, AppConfig.SUPPORT_EMAIL),
        Toast.LENGTH_LONG,
      )
      .show()
  }
}

/** Saves a table from an answer as an Excel or CSV file and offers it to other apps. */
fun shareTable(context: Context, table: AnswerBlock.Table, excel: Boolean) {
  try {
    val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val name = if (excel) "table.xlsx" else "table.csv"
    val bytes =
      if (excel) com.offlineai.assistant.chat.SpreadsheetExport.xlsx(table.header, table.rows)
      else com.offlineai.assistant.chat.SpreadsheetExport.csv(table.header, table.rows)
    val file = java.io.File(dir, name).apply { writeBytes(bytes) }
    val uri =
      androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val send =
      Intent(Intent.ACTION_SEND).apply {
        type =
          if (excel) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
          else "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(Intent.createChooser(send, words(context, R.string.share_spreadsheet)))
  } catch (e: Exception) {
    Toast.makeText(context, words(context, R.string.spreadsheet_not_saved), Toast.LENGTH_LONG).show()
  }
}

/** Text in the language chosen in the app, which may differ from the phone's. */
private fun words(context: Context, id: Int, vararg args: String): String =
  com.offlineai.assistant.Languages.wrap(context).getString(id, *args)
