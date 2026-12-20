package com.offlineai.assistant.chat

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import com.offlineai.assistant.Languages
import com.offlineai.assistant.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * A photo, sound recording or text file attached to a message. The data stays in the app's
 * private storage.
 */
data class Attachment(
  val id: String,
  val name: String,
  val isImage: Boolean,
  val isAudio: Boolean = false,
) {
  /** A file whose words are given to the model as text. */
  val isText: Boolean
    get() = !isImage && !isAudio

  fun toJson(): JSONObject {
    val o = JSONObject().put("id", id).put("name", name).put("image", isImage)
    if (isAudio) o.put("audio", true)
    return o
  }

  companion object {
    fun fromJson(o: JSONObject) =
      Attachment(
        o.getString("id"),
        o.optString("name", "file"),
        o.optBoolean("image", false),
        o.optBoolean("audio", false),
      )
  }
}

/** The result of trying to attach something. */
sealed interface AttachResult {
  /** [note] is told to the person, for example when only the first part of a long file was read. */
  data class Added(val attachment: Attachment, val note: String? = null) : AttachResult

  data class Problem(val message: String) : AttachResult
}

/**
 * Keeps attached photos and files on the phone. Photos are made smaller and saved as
 * JPEG so the model can read them without using too much memory. Text files are read
 * as plain text. Nothing is ever sent anywhere.
 */
class AttachmentStore(private val context: Context) {
  private val dir = File(context.filesDir, "attachments").apply { mkdirs() }

  private fun fileFor(a: Attachment) =
    File(dir, a.id + when {
      a.isImage -> ".jpg"
      a.isAudio -> ".wav"
      else -> ".txt"
    })

  private fun displayName(uri: Uri): String {
    val name =
      runCatching {
          context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }
        .getOrNull()
        ?.takeIf { it.isNotBlank() } ?: "file"
    return FileKinds.withExtension(name, runCatching { context.contentResolver.getType(uri) }.getOrNull())
  }

  suspend fun addImage(uri: Uri, name: String? = null): AttachResult =
    withContext(Dispatchers.IO) {
      try {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap =
          ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_IMAGE_SIDE) {
              val scale = MAX_IMAGE_SIDE.toFloat() / longest
              decoder.setTargetSize(
                (info.size.width * scale).toInt().coerceAtLeast(1),
                (info.size.height * scale).toInt().coerceAtLeast(1),
              )
            }
          }
        val att = Attachment(UUID.randomUUID().toString(), name ?: "Photo", true)
        fileFor(att).outputStream().use {
          bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it)
        }
        bitmap.recycle()
        AttachResult.Added(att)
      } catch (e: Exception) {
        AttachResult.Problem("That photo could not be opened.")
      }
    }

  suspend fun addFile(uri: Uri): AttachResult =
    withContext(Dispatchers.IO) {
      val name = displayName(uri)
      val lower = name.lowercase()
      if (AudioClip.isAudioName(name)) return@withContext addAudio(uri, name)
      if (lower.endsWith(".pdf")) return@withContext addPdf(uri, name)
      if (lower.endsWith(".docx")) return@withContext addWord(uri, name)
      // Some apps save Rich Text or web pages as .doc: those are read as text below.
      if (lower.endsWith(".doc")) addOldWord(uri, name)?.let { return@withContext it }
      if (lower.endsWith(".xlsx")) return@withContext addExcel(uri, name)
      // Banks and other sites often save web pages or CSV text as .xls: those are read as text below.
      if (lower.endsWith(".xls")) addOldExcel(uri, name)?.let { return@withContext it }
      if (lower.endsWith(".pptx")) return@withContext addSlides(uri, name)
      if (lower.endsWith(".ppt")) return@withContext addOldPowerPoint(uri, name)
      if (lower.endsWith(".msg")) return@withContext addOutlookMessage(uri, name)
      if (lower.endsWith(".eml")) addEmail(uri, name)?.let { return@withContext it }
      if (lower.endsWith(".epub")) return@withContext addEbook(uri, name)
      if (ODF_ENDINGS.any { lower.endsWith(it) }) return@withContext addOpenDocument(uri, name)
      if (lower.endsWith(".zip")) return@withContext addZip(uri, name)
      if (UNSUPPORTED.any { lower.endsWith(it) }) {
        return@withContext AttachResult.Problem(
          "$name can't be read yet. Text files, PDFs, Word (.docx and .doc), Excel (.xlsx and .xls), " +
            "PowerPoint (.pptx and .ppt), OpenDocument (.odt, .ods, .odp), Rich Text (.rtf), " +
            "saved emails (.eml and Outlook .msg), " +
            "e-book (.epub), .zip files of text and sound recordings work. " +
            "For other files, copy the text and paste it into the message."
        )
      }
      try {
        val raw =
          context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_FILE_BYTES) }
            ?: return@withContext AttachResult.Problem("That file could not be opened.")
        val decoded =
          TextDecoding.decode(raw)
            ?: return@withContext AttachResult.Problem(
              "$name isn't a text file, so the AI can't read it. Text files work best."
            )
        // A saved web page: its words only, not its code.
        val text =
          when {
            PageText.isSavedPage(name, decoded) -> PageText.extract(decoded, MAX_TEXT_CHARS)
            // A Rich Text file (WordPad, TextEdit): its words, not its formatting codes.
            RtfText.isRtf(decoded) -> RtfText.extract(decoded, MAX_TEXT_CHARS)
            // A calendar invite (.ics) or a contact card (.vcf): events and contacts as lines.
            CalendarText.isCalendar(decoded) || CalendarText.isContact(decoded) ->
              CalendarText.extract(decoded, MAX_TEXT_CHARS).ifBlank { decoded.take(MAX_TEXT_CHARS) }
            else -> decoded.take(MAX_TEXT_CHARS)
          }
        if (text.isBlank()) return@withContext AttachResult.Problem("$name is empty.")
        val plain =
          !PageText.isSavedPage(name, decoded) && !RtfText.isRtf(decoded) &&
            !CalendarText.isCalendar(decoded) && !CalendarText.isContact(decoded)
        val cut =
          raw.size >= MAX_FILE_BYTES ||
            (if (plain) decoded.length > MAX_TEXT_CHARS
            else AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
        saved(name, text, cut)
      } catch (e: Exception) {
        AttachResult.Problem("That file could not be opened.")
      }
    }

  /** Keeps a file's text for the chat, with a note when only its first part was read. */
  private fun saved(name: String, text: String, cut: Boolean): AttachResult {
    val att = Attachment(UUID.randomUUID().toString(), name, false)
    fileFor(att).writeText(text)
    return AttachResult.Added(att, if (cut) AttachNotice.partRead(name, text.length) else null)
  }

  private fun addPdf(uri: Uri, name: String): AttachResult {
    return try {
      com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
      var pages = 0
      val text =
        context.contentResolver.openInputStream(uri)?.use { input ->
          com.tom_roush.pdfbox.pdmodel.PDDocument.load(input).use { doc ->
            pages = doc.numberOfPages
            val stripper = com.tom_roush.pdfbox.text.PDFTextStripper()
            stripper.endPage = MAX_PDF_PAGES
            stripper.getText(doc)
          }
        } ?: return AttachResult.Problem("That file could not be opened.")
      val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
      if (clean.isEmpty()) {
        return AttachResult.Problem(
          "$name has no text the AI can read (it may be a scan). Take a photo of the page instead."
        )
      }
      saved(name, clean.take(MAX_TEXT_CHARS), cut = pages > MAX_PDF_PAGES || clean.length > MAX_TEXT_CHARS)
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be protected or damaged.")
    }
  }

  private fun addWord(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { WordText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem("$name could not be read. It may not be a Word file.")
      if (text.isBlank()) return AttachResult.Problem("$name has no text the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be protected or damaged.")
    }
  }

  /** An old Word file's text, or null when the file is not one (so it is read as text). */
  private fun addOldWord(uri: Uri, name: String): AttachResult? {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { DocText.extract(it, MAX_TEXT_CHARS) }
          ?: return null
      if (text.isBlank()) return AttachResult.Problem("$name has no text the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: DocText.Locked) {
      AttachResult.Problem("$name is locked with a password, so the AI can't read it.")
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be damaged.")
    }
  }

  private fun addExcel(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { ExcelText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem("$name could not be read. It may not be an Excel file.")
      if (text.isBlank()) return AttachResult.Problem("$name has no cells the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be protected or damaged.")
    }
  }

  /** An old Excel file's cells, or null when the file is not one (so it is read as text). */
  private fun addOldExcel(uri: Uri, name: String): AttachResult? {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { XlsText.extract(it, MAX_TEXT_CHARS) }
          ?: return null
      if (text.isBlank()) return AttachResult.Problem("$name has no cells the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: XlsText.Locked) {
      AttachResult.Problem("$name is locked with a password, so the AI can't read it.")
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be damaged.")
    }
  }

  private fun addSlides(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { SlidesText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem("$name could not be read. It may not be a PowerPoint file.")
      if (text.isBlank()) return AttachResult.Problem("$name has no text the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be protected or damaged.")
    }
  }

  private fun addOldPowerPoint(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { PptText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem("$name could not be read. It may not be a PowerPoint file.")
      if (text.isBlank()) return AttachResult.Problem("$name has no text the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: PptText.Locked) {
      AttachResult.Problem("$name is locked with a password, so the AI can't read it.")
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be damaged.")
    }
  }

  /** An Outlook message's details and text. */
  private fun addOutlookMessage(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { MailText.extractMsg(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem("$name could not be read. It may not be an Outlook message.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: MailText.Locked) {
      AttachResult.Problem("$name is encrypted, so the AI can't read it. Open it in Outlook and copy the text.")
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be damaged.")
    }
  }

  /** A saved email's details and text, or null when the file is not one (so it is read as text). */
  private fun addEmail(uri: Uri, name: String): AttachResult? {
    return try {
      val raw = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_EMAIL_BYTES) } ?: return null
      val text = MailText.extractEml(raw, MAX_TEXT_CHARS) ?: return null
      saved(name, text, cut = raw.size >= MAX_EMAIL_BYTES || AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be damaged.")
    }
  }

  private fun addOpenDocument(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { OdfText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem("$name could not be read. It may not be an OpenDocument file.")
      if (text.isBlank()) return AttachResult.Problem("$name has no text the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be password-protected or damaged.")
    }
  }

  private fun addZip(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { ZipText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(
            "$name has no text files the AI can read. It can read the .txt, .csv and similar files in a .zip."
          )
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be opened. It may be password-protected or damaged.")
    }
  }

  private fun addEbook(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { EbookText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem("$name could not be read. It may not be an e-book.")
      if (text.isBlank()) return AttachResult.Problem("$name has no text the AI can read.")
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: EbookText.Locked) {
      AttachResult.Problem("$name is locked by the shop that sold it, so the AI can't read it.")
    } catch (e: Exception) {
      AttachResult.Problem("$name could not be read. It may be damaged.")
    }
  }

  /**
   * A sound recording (voice note, music, a meeting). Its first [AudioClip.MAX_SECONDS]
   * seconds are kept as a small WAV file the model can listen to.
   */
  suspend fun addAudio(uri: Uri, name: String): AttachResult =
    withContext(Dispatchers.IO) {
      val decoded =
        AudioDecoder.decode(context, uri, AudioClip.MAX_TOTAL_SECONDS)
          ?: return@withContext AttachResult.Problem(
            Languages.wrap(context).getString(R.string.audio_unreadable, name)
          )
      val pcm = AudioClip.prepare(decoded.samples, decoded.sampleRate, decoded.channels)
      if (pcm.isEmpty()) {
        return@withContext AttachResult.Problem(
          Languages.wrap(context).getString(R.string.audio_unreadable, name)
        )
      }
      val att = Attachment(UUID.randomUUID().toString(), name, isImage = false, isAudio = true)
      try {
        fileFor(att).writeBytes(AudioClip.wav(pcm))
      } catch (e: Exception) {
        return@withContext AttachResult.Problem(
          Languages.wrap(context).getString(R.string.audio_unreadable, name)
        )
      }
      val words = Languages.wrap(context).resources
      val parts = AudioClip.partCount(pcm.size)
      val note =
        when {
          decoded.longer ->
            words.getString(R.string.audio_cut, name, (AudioClip.MAX_TOTAL_SECONDS / 60).toString())
          parts > 1 ->
            words.getQuantityString(
              R.plurals.audio_in_parts,
              parts,
              name,
              AudioClip.clock(AudioClip.seconds(pcm)),
              parts.toString(),
            )
          else -> null
        }
      AttachResult.Added(att, note)
    }

  /** A voice note recorded in the app, already in the model's format. */
  suspend fun addRecording(pcm: ShortArray, name: String): AttachResult =
    withContext(Dispatchers.IO) {
      val att = Attachment(UUID.randomUUID().toString(), name, isImage = false, isAudio = true)
      try {
        fileFor(att).writeBytes(AudioClip.wav(pcm))
        AttachResult.Added(att)
      } catch (e: Exception) {
        AttachResult.Problem(Languages.wrap(context).getString(R.string.recording_not_saved))
      }
    }

  /** How many parts a saved recording is heard in. */
  fun audioParts(a: Attachment): Int =
    AudioClip.partCount((runCatching { fileFor(a).length() }.getOrDefault(0L).toInt() - 44).coerceAtLeast(0) / 2)

  fun audioBytes(a: Attachment): ByteArray? =
    runCatching { fileFor(a).readBytes() }.getOrNull()

  fun imageBytes(a: Attachment): ByteArray? =
    runCatching { fileFor(a).readBytes() }.getOrNull()

  fun text(a: Attachment): String? = runCatching { fileFor(a).readText() }.getOrNull()

  fun delete(list: List<Attachment>) {
    list.forEach { runCatching { fileFor(it).delete() } }
  }

  fun deleteAll() {
    dir.listFiles()?.forEach { it.delete() }
  }

  /** A small copy of a photo for showing in the chat. */
  fun thumbnail(a: Attachment): android.graphics.Bitmap? =
    runCatching {
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
        android.graphics.BitmapFactory.decodeFile(fileFor(a).path, opts)
      }
      .getOrNull()

  companion object {
    const val MAX_IMAGE_SIDE = 1024
    const val MAX_FILE_BYTES = 400_000
    const val MAX_TEXT_CHARS = 120_000

    /** Saved emails carry their attached files, so more of the file is read to reach the text. */
    const val MAX_EMAIL_BYTES = 8_000_000

    const val MAX_PDF_PAGES = 30
    private val ODF_ENDINGS = listOf(".odt", ".ods", ".odp")
    private val UNSUPPORTED =
      listOf(".rar", ".7z", ".apk")

    /** Gives a message's text plus the text of any attached files, ready for the model. */
    fun withFiles(prompt: String, files: List<Pair<String, String>>): String {
      if (files.isEmpty()) return prompt
      val sb = StringBuilder()
      for ((name, text) in files) {
        sb.append("The person attached a file named \"").append(name).append("\". Its contents:\n")
        sb.append("---\n").append(text).append("\n---\n\n")
      }
      return sb.append(prompt).toString()
    }
  }
}
