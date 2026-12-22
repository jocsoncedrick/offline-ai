package com.offlineai.assistant.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.offlineai.assistant.Languages
import com.offlineai.assistant.R
import com.offlineai.assistant.readUpTo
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
        ?.takeIf { it.isNotBlank() }
        // Some apps share a plain file path, which has no name to look up: its last part is the name.
        ?: uri.lastPathSegment?.takeIf { uri.scheme == "file" && it.isNotBlank() }
        ?: "file"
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
        AttachResult.Problem(say(R.string.attach_photo_not_opened))
      }
    }

  /** A message about a file, in the app's language. */
  private fun say(id: Int, vararg args: Any): String = Languages.wrap(context).getString(id, *args)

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
      if (ArchiveText.handles(lower)) return@withContext addArchive(uri, name, lower)
      if (lower.endsWith(".rar")) {
        return@withContext AttachResult.Problem(say(R.string.attach_rar, name))
      }
      if (UNSUPPORTED.any { lower.endsWith(it) }) {
        return@withContext AttachResult.Problem(
          say(R.string.attach_unsupported, name)
        )
      }
      try {
        val raw =
          context.contentResolver.openInputStream(uri)?.use { it.readUpTo(MAX_FILE_BYTES) }
            ?: return@withContext AttachResult.Problem(say(R.string.attach_file_not_opened))
        val decoded =
          TextDecoding.decode(raw)
            ?: return@withContext AttachResult.Problem(
              say(R.string.attach_not_text, name)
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
            // A WhatsApp chat export: the date once a day and no times, so more of the chat fits.
            WhatsAppText.isChat(decoded) -> {
              val chat = WhatsAppText.compact(decoded)
              if (chat.isBlank()) decoded.take(MAX_TEXT_CHARS) else chat.take(MAX_TEXT_CHARS)
            }
            // Subtitles (.srt, .vtt): the spoken words without cue numbers and timings.
            SubtitleText.isSubtitles(decoded) -> {
              val words = SubtitleText.compact(decoded)
              if (words.isBlank()) decoded.take(MAX_TEXT_CHARS) else words.take(MAX_TEXT_CHARS)
            }
            else -> decoded.take(MAX_TEXT_CHARS)
          }
        if (text.isBlank()) return@withContext AttachResult.Problem(say(R.string.attach_empty, name))
        val plain =
          !PageText.isSavedPage(name, decoded) && !RtfText.isRtf(decoded) &&
            !CalendarText.isCalendar(decoded) && !CalendarText.isContact(decoded) &&
            !WhatsAppText.isChat(decoded) && !SubtitleText.isSubtitles(decoded)
        val cut =
          raw.size >= MAX_FILE_BYTES ||
            (if (plain) decoded.length > MAX_TEXT_CHARS
            else AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
        saved(name, text, cut)
      } catch (e: Exception) {
        AttachResult.Problem(say(R.string.attach_file_not_opened))
      }
    }

  /** Keeps a file's text for the chat, with a note when only its first part was read. */
  private fun saved(name: String, text: String, cut: Boolean): AttachResult {
    val att = Attachment(UUID.randomUUID().toString(), name, false)
    fileFor(att).writeText(text)
    return AttachResult.Added(att, if (cut) AttachNotice.partRead(Languages.wrap(context).resources, name, text.length) else null)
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
        } ?: return AttachResult.Problem(say(R.string.attach_file_not_opened))
      val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
      if (clean.isEmpty()) {
        // A scanned PDF has pictures of pages and no text: the AI looks at its first page instead.
        return scannedPage(uri, name, pages) ?: AttachResult.Problem(say(R.string.attach_pdf_scan, name))
      }
      saved(name, clean.take(MAX_TEXT_CHARS), cut = pages > MAX_PDF_PAGES || clean.length > MAX_TEXT_CHARS)
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_protected_or_damaged, name))
    }
  }

  /**
   * The first page of a scanned PDF drawn as a picture, sized like an attached photo, or null when
   * the phone can't draw it.
   */
  private fun scannedPage(uri: Uri, name: String, pages: Int): AttachResult? =
    try {
      context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
        PdfRenderer(fd).use { pdf ->
          if (pdf.pageCount == 0) return null
          pdf.openPage(0).use { page ->
            val longest = max(page.width, page.height).coerceAtLeast(1)
            val scale = MAX_IMAGE_SIDE.toFloat() / longest
            val bitmap =
              Bitmap.createBitmap(
                (page.width * scale).toInt().coerceAtLeast(1),
                (page.height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
              )
            // PDF pages are drawn on a clear background, so paint it white like paper first.
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val att = Attachment(UUID.randomUUID().toString(), name, true)
            fileFor(att).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
            val count = maxOf(pages, pdf.pageCount)
            val note =
              if (count > 1) say(R.string.attach_pdf_scan_first_page, name, count.toString())
              else say(R.string.attach_pdf_scan_page, name)
            AttachResult.Added(att, note)
          }
        }
      }
    } catch (e: Exception) {
      null
    }

  private fun addWord(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { WordText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(say(R.string.attach_not_word, name))
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_text, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_protected_or_damaged, name))
    }
  }

  /** An old Word file's text, or null when the file is not one (so it is read as text). */
  private fun addOldWord(uri: Uri, name: String): AttachResult? {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { DocText.extract(it, MAX_TEXT_CHARS) }
          ?: return null
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_text, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: DocText.Locked) {
      AttachResult.Problem(say(R.string.attach_locked, name))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_damaged, name))
    }
  }

  private fun addExcel(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { ExcelText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(say(R.string.attach_not_excel, name))
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_cells, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_protected_or_damaged, name))
    }
  }

  /** An old Excel file's cells, or null when the file is not one (so it is read as text). */
  private fun addOldExcel(uri: Uri, name: String): AttachResult? {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { XlsText.extract(it, MAX_TEXT_CHARS) }
          ?: return null
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_cells, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: XlsText.Locked) {
      AttachResult.Problem(say(R.string.attach_locked, name))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_damaged, name))
    }
  }

  private fun addSlides(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { SlidesText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(say(R.string.attach_not_powerpoint, name))
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_text, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_protected_or_damaged, name))
    }
  }

  private fun addOldPowerPoint(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { PptText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(say(R.string.attach_not_powerpoint, name))
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_text, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: PptText.Locked) {
      AttachResult.Problem(say(R.string.attach_locked, name))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_damaged, name))
    }
  }

  /** An Outlook message's details and text. */
  private fun addOutlookMessage(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { MailText.extractMsg(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(say(R.string.attach_not_outlook, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: MailText.Locked) {
      AttachResult.Problem(say(R.string.attach_outlook_encrypted, name))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_damaged, name))
    }
  }

  /** A saved email's details and text, or null when the file is not one (so it is read as text). */
  private fun addEmail(uri: Uri, name: String): AttachResult? {
    return try {
      val raw = context.contentResolver.openInputStream(uri)?.use { it.readUpTo(MAX_EMAIL_BYTES) } ?: return null
      val text = MailText.extractEml(raw, MAX_TEXT_CHARS) ?: return null
      saved(name, text, cut = raw.size >= MAX_EMAIL_BYTES || AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_damaged, name))
    }
  }

  private fun addOpenDocument(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { OdfText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(say(R.string.attach_not_opendocument, name))
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_text, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_password_or_damaged, name))
    }
  }

  private fun addZip(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { ZipText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(
            say(R.string.attach_zip_no_text, name)
          )
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_zip_not_opened, name))
    }
  }

  /** A 7-Zip, .tar or gzip-packed file. A 7-Zip file is copied to the cache first, as it is read out of order. */
  private fun addArchive(uri: Uri, name: String, lower: String): AttachResult {
    var copy: File? = null
    return try {
      val text =
        if (lower.endsWith(".7z")) {
          val tmp = File(context.cacheDir, "archive-${UUID.randomUUID()}.7z").also { copy = it }
          val copied =
            context.contentResolver.openInputStream(uri)?.use { input ->
              tmp.outputStream().use { out -> copyAtMost(input, out, MAX_ARCHIVE_BYTES) }
            } ?: return AttachResult.Problem(say(R.string.attach_file_not_opened))
          if (copied > MAX_ARCHIVE_BYTES) return AttachResult.Problem(say(R.string.attach_archive_too_big, name))
          java.nio.file.Files.newByteChannel(tmp.toPath()).use { ArchiveText.extract7z(it, MAX_TEXT_CHARS) }
        } else {
          context.contentResolver.openInputStream(uri)?.use { input ->
            if (lower.endsWith(".tar")) ArchiveText.extractTar(input, MAX_TEXT_CHARS)
            else ArchiveText.extractGzip(input, name, MAX_TEXT_CHARS)
          } ?: return AttachResult.Problem(say(R.string.attach_file_not_opened))
        } ?: return AttachResult.Problem(say(R.string.attach_zip_no_text, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: ArchiveText.Locked) {
      AttachResult.Problem(say(R.string.attach_archive_locked, name))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_zip_not_opened, name))
    } catch (e: OutOfMemoryError) {
      AttachResult.Problem(say(R.string.attach_zip_not_opened, name))
    } finally {
      copy?.delete()
    }
  }

  /** Copies up to one byte more than [limit], so the caller can tell when a file is too big. */
  private fun copyAtMost(input: java.io.InputStream, out: java.io.OutputStream, limit: Long): Long {
    val buf = ByteArray(64 * 1024)
    var total = 0L
    while (total <= limit) {
      val n = input.read(buf)
      if (n < 0) break
      out.write(buf, 0, n)
      total += n
    }
    return total
  }

  private fun addEbook(uri: Uri, name: String): AttachResult {
    return try {
      val text =
        context.contentResolver.openInputStream(uri)?.use { EbookText.extract(it, MAX_TEXT_CHARS) }
          ?: return AttachResult.Problem(say(R.string.attach_not_ebook, name))
      if (text.isBlank()) return AttachResult.Problem(say(R.string.attach_no_text, name))
      saved(name, text, cut = AttachNotice.reachedLimit(text.length, MAX_TEXT_CHARS))
    } catch (e: EbookText.Locked) {
      AttachResult.Problem(say(R.string.attach_ebook_locked, name))
    } catch (e: Exception) {
      AttachResult.Problem(say(R.string.attach_damaged, name))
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

  /**
   * Deletes photos, recordings and files that no chat uses any more, such as ones left behind
   * when an earlier message was edited, or attached and never sent before the app closed.
   * Only files older than [minAgeMs] go, so nothing being attached or restored right now is
   * touched. Returns how many were deleted.
   */
  fun deleteUnused(inUse: Set<String>, now: Long = System.currentTimeMillis(), minAgeMs: Long = UNUSED_AFTER_MS): Int {
    val old = unused(dir.listFiles().orEmpty().toList(), inUse, now - minAgeMs)
    return old.count { runCatching { it.delete() }.getOrDefault(false) }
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

    /** The biggest 7-Zip file copied to be read. */
    const val MAX_ARCHIVE_BYTES = 100L * 1024 * 1024

    /** A file that no chat uses is kept this long before it is cleared away. */
    const val UNUSED_AFTER_MS = 24L * 60 * 60 * 1000

    /** The files among [files] that no chat in [inUse] needs and that were last changed before [before]. */
    fun unused(files: List<File>, inUse: Set<String>, before: Long): List<File> =
      files.filter { f ->
        f.isFile && f.nameWithoutExtension !in inUse && f.lastModified() in 1 until before
      }
    private val ODF_ENDINGS = listOf(".odt", ".ods", ".odp")
    private val UNSUPPORTED =
      listOf(".apk")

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
