package com.offlineai.assistant.chat

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

/**
 * Reads a saved email on the phone: a .eml file (the standard format that Gmail, Apple Mail and
 * Thunderbird save) or an Outlook .msg file. The AI gets the subject, who sent it and to whom,
 * when, the names of attached files, and the message itself as plain text:
 *
 *     Email: Lease renewal
 *     From: Sara Ahmed <sara@example.com>
 *     To: Mark
 *     Date: 21 Dec 2026, 10:15 +04:00
 *     Attached files: lease.pdf
 *
 *     Hi Mark, ...
 *
 * Attached files are named, not read: the person can attach them on their own.
 */
object MailText {
  private val LATIN1: Charset = Charsets.ISO_8859_1
  private val CP1252: Charset = Charset.forName("windows-1252")
  private val SHOWN_DATE = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm xxx", Locale.ENGLISH)

  /** The longest list of attached files that is written out in full. */
  private const val MAX_FILES_LISTED = 20

  /** Parts of an email inside each other deeper than this are not opened. */
  private const val MAX_DEPTH = 8

  private class Mail(
    val subject: String,
    val from: String,
    val to: String,
    val cc: String,
    val date: String,
    val files: List<String>,
    val body: String,
  )

  private fun Mail.render(maxChars: Int): String {
    val lines = mutableListOf<String>()
    lines += "Email: " + subject.ifBlank { "(no subject)" }
    if (from.isNotBlank()) lines += "From: $from"
    if (to.isNotBlank()) lines += "To: $to"
    if (cc.isNotBlank()) lines += "Cc: $cc"
    if (date.isNotBlank()) lines += "Date: $date"
    if (files.isNotEmpty()) {
      val shown = files.take(MAX_FILES_LISTED).joinToString(", ")
      val more = files.size - MAX_FILES_LISTED
      lines += "Attached files: " + shown + if (more > 0) " and $more more" else ""
    }
    val head = lines.joinToString("\n")
    val text = body.trim().ifEmpty { "(The message has no text the AI can read.)" }
    return (head + "\n\n" + text).take(maxChars)
  }

  // ---------------------------------------------------------------- .eml

  /** The email in [raw] as text, or null if it doesn't look like an email. */
  fun extractEml(raw: ByteArray, maxChars: Int): String? {
    val all = String(raw, LATIN1).removePrefix("\u00EF\u00BB\u00BF")
    val (headers, body) = split(all)
    val looksLikeMail =
      headers.keys.count { it in setOf("from", "to", "subject", "date", "message-id", "mime-version") } >= 2
    if (!looksLikeMail) return null
    val found = Found()
    readPart(headers, body, found, 0)
    val text =
      found.plain ?: found.html?.let { PageText.extract(it, maxChars, withTitle = false) } ?: ""
    return Mail(
        subject = words(headers["subject"]),
        from = words(headers["from"]),
        to = words(headers["to"]),
        cc = words(headers["cc"]),
        date = date(headers["date"]),
        files = found.files,
        body = text,
      )
      .render(maxChars)
  }

  private class Found {
    var plain: String? = null
    var html: String? = null
    val files = mutableListOf<String>()
  }

  /** Splits [text] at its first empty line into unfolded headers (lower-case names) and the rest. */
  private fun split(text: String): Pair<Map<String, String>, String> {
    val end = Regex("\r?\n\r?\n").find(text)
    val head = if (end == null) text else text.substring(0, end.range.first)
    val body = if (end == null) "" else text.substring(end.range.last + 1)
    val headers = LinkedHashMap<String, String>()
    var name: String? = null
    for (line in head.split(Regex("\r?\n"))) {
      if ((line.startsWith(" ") || line.startsWith("\t")) && name != null) {
        headers[name] = headers[name] + " " + line.trim()
        continue
      }
      val colon = line.indexOf(':')
      if (colon <= 0) {
        name = null
        continue
      }
      name = line.substring(0, colon).trim().lowercase()
      // The first of a repeated header is kept, which for Received lines is the newest.
      if (name !in headers) headers[name] = line.substring(colon + 1).trim() else name = null
    }
    return headers to body
  }

  private fun readPart(headers: Map<String, String>, body: String, found: Found, depth: Int) {
    if (depth > MAX_DEPTH) return
    val type = headers["content-type"].orEmpty()
    val mime = type.substringBefore(';').trim().lowercase().ifEmpty { "text/plain" }
    val disposition = headers["content-disposition"].orEmpty()
    val fileName = param(disposition, "filename") ?: param(type, "name")
    if (mime.startsWith("multipart/")) {
      val boundary = param(type, "boundary") ?: return
      for (part in parts(body, boundary)) {
        val (h, b) = split(part)
        readPart(h, b, found, depth + 1)
      }
      return
    }
    val attached = disposition.trim().lowercase().startsWith("attachment")
    if (mime == "message/rfc822") {
      found.files += fileName ?: "a forwarded email"
      return
    }
    if (attached || (fileName != null && !mime.startsWith("text/"))) {
      found.files += fileName ?: mime
      return
    }
    val charset = charset(param(type, "charset"))
    val bytes = decodeBody(body, headers["content-transfer-encoding"])
    val text = String(bytes, charset)
    when (mime) {
      "text/plain" -> if (found.plain == null) found.plain = text.replace("\r\n", "\n")
      "text/html" -> if (found.html == null) found.html = text
      else -> if (fileName != null) found.files += fileName
    }
  }

  /** The parts between "--boundary" lines, without the preamble and the closing line. */
  private fun parts(body: String, boundary: String): List<String> {
    val out = mutableListOf<String>()
    val marker = "--$boundary"
    var current: StringBuilder? = null
    for (line in body.split("\n")) {
      val bare = line.trimEnd('\r')
      if (bare == "$marker--") {
        current?.let { out += it.toString() }
        return out
      }
      if (bare == marker) {
        current?.let { out += it.toString() }
        current = StringBuilder()
        continue
      }
      current?.append(line)?.append('\n')
    }
    current?.let { out += it.toString() }
    return out
  }

  private fun decodeBody(body: String, encoding: String?): ByteArray =
    when (encoding?.trim()?.lowercase()) {
      "base64" ->
        try {
          Base64.getMimeDecoder().decode(body.filter { !it.isWhitespace() })
        } catch (e: IllegalArgumentException) {
          ByteArray(0)
        }
      "quoted-printable" -> quotedPrintable(body, underscoreIsSpace = false)
      else -> body.toByteArray(LATIN1)
    }

  private fun quotedPrintable(text: String, underscoreIsSpace: Boolean): ByteArray {
    val out = java.io.ByteArrayOutputStream(text.length)
    var i = 0
    while (i < text.length) {
      val c = text[i]
      when {
        c == '=' && i + 1 < text.length && (text[i + 1] == '\n' || text[i + 1] == '\r') -> {
          // A soft line break: the line goes on.
          i += if (text[i + 1] == '\r' && i + 2 < text.length && text[i + 2] == '\n') 3 else 2
          continue
        }
        c == '=' && i + 2 < text.length && hex(text[i + 1]) >= 0 && hex(text[i + 2]) >= 0 -> {
          out.write(hex(text[i + 1]) * 16 + hex(text[i + 2]))
          i += 3
          continue
        }
        c == '_' && underscoreIsSpace -> out.write(' '.code)
        else -> out.write(c.code and 0xFF)
      }
      i++
    }
    return out.toByteArray()
  }

  private fun hex(c: Char): Int = Character.digit(c, 16)

  private fun charset(name: String?): Charset =
    try {
      when (name?.trim()?.lowercase()) {
        null, "", "us-ascii", "ascii" -> CP1252
        // Mail programs label Windows text as Latin-1; Windows-1252 reads both the same.
        "iso-8859-1", "latin1" -> CP1252
        else -> Charset.forName(name.trim())
      }
    } catch (e: Exception) {
      Charsets.UTF_8
    }

  /** A parameter of a header, such as the boundary or a file name, unquoted and decoded. */
  private fun param(header: String, name: String): String? {
    // RFC 2231: name*=utf-8''L%C3%A9a.pdf, sometimes split as name*0*=, name*1*= ...
    val pieces =
      Regex("(?i)(?:^|;)\\s*" + Regex.escape(name) + "\\*(\\d+)?(\\*)?\\s*=\\s*(\"[^\"]*\"|[^;]*)")
        .findAll(header)
        .map {
          // "name*=" alone is encoded; "name*0=" is not, "name*0*=" is.
          val encoded = it.groupValues[1].isEmpty() || it.groupValues[2] == "*"
          Triple(it.groupValues[1].toIntOrNull() ?: 0, encoded, it.groupValues[3].trim('"', ' '))
        }
        .sortedBy { it.first }
        .toList()
    if (pieces.isNotEmpty()) {
      var charset = Charsets.UTF_8 as Charset
      val joined = StringBuilder()
      for ((index, encoded, value) in pieces) {
        var v = value
        if (index == 0 && encoded && v.count { it == '\'' } >= 2) {
          charset = charset(v.substringBefore('\''))
          v = v.substringAfter('\'').substringAfter('\'')
        }
        joined.append(if (encoded) percent(v, charset) else v)
      }
      return joined.toString().ifBlank { null }
    }
    val plain =
      Regex("(?i)(?:^|;)\\s*" + Regex.escape(name) + "\\s*=\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|[^;\\s]*)")
        .find(header) ?: return null
    val value = plain.groupValues[2].ifEmpty { plain.groupValues[1] }.replace("\\\"", "\"")
    return words(value).ifBlank { null }
  }

  private fun percent(text: String, charset: Charset): String {
    val out = java.io.ByteArrayOutputStream()
    var i = 0
    while (i < text.length) {
      if (text[i] == '%' && i + 2 < text.length && hex(text[i + 1]) >= 0 && hex(text[i + 2]) >= 0) {
        out.write(hex(text[i + 1]) * 16 + hex(text[i + 2]))
        i += 3
      } else {
        out.write(text[i].code and 0xFF)
        i++
      }
    }
    return String(out.toByteArray(), charset)
  }

  private val ENCODED_WORD = Regex("=\\?([^?]+)\\?([bBqQ])\\?([^?]*)\\?=")
  private val BETWEEN_WORDS = Regex("(\\?=)\\s+(=\\?)")

  /** A header's words, with "=?utf-8?B?...?=" pieces (RFC 2047) turned back into text. */
  private fun words(header: String?): String {
    if (header.isNullOrBlank()) return ""
    // Spaces between two encoded pieces are not part of the text.
    val joined = header.replace(BETWEEN_WORDS, "$1$2")
    val decoded =
      ENCODED_WORD.replace(joined) { m ->
        val charset = charset(m.groupValues[1].substringBefore('*'))
        val data = m.groupValues[3]
        val bytes =
          if (m.groupValues[2].equals("B", ignoreCase = true)) {
            try {
              Base64.getDecoder().decode(data.padEnd((data.length + 3) / 4 * 4, '='))
            } catch (e: IllegalArgumentException) {
              data.toByteArray(LATIN1)
            }
          } else {
            quotedPrintable(data, underscoreIsSpace = true)
          }
        String(bytes, charset)
      }
    // Header bytes outside an encoded piece are usually UTF-8 in newer mail.
    val raw = decoded.toByteArray(LATIN1)
    val asUtf8 = if (decoded.all { it.code < 256 }) String(raw, Charsets.UTF_8) else decoded
    val text = if ('\uFFFD' in asUtf8) decoded else asUtf8
    return text.replace(Regex("\\s+"), " ").trim()
  }

  private fun date(header: String?): String {
    if (header.isNullOrBlank()) return ""
    val clean = header.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()
    return try {
      SHOWN_DATE.format(ZonedDateTime.parse(clean, DateTimeFormatter.RFC_1123_DATE_TIME))
    } catch (e: Exception) {
      clean
    }
  }

  // ---------------------------------------------------------------- .msg

  /** Thrown for an Outlook message that is signed or locked so its text can't be read. */
  class Locked : Exception("The message is encrypted")

  /** The Outlook message as text, or null if [input] is not an Outlook .msg file. */
  fun extractMsg(input: InputStream, maxChars: Int): String? {
    val ole = OleFile.open(input) ?: return null
    val top = ole.list()
    if (top.none { it.startsWith("__substg1.0_", ignoreCase = true) }) return null
    val props = ole.stream(listOf("__properties_version1.0"))
    val codepage = props?.let { fixedProperty(it, 32, 0x3FFD, 0x0003) }?.toInt()
    val eightBit =
      try {
        if (codepage != null && codepage > 0) Charset.forName("cp$codepage") else CP1252
      } catch (e: Exception) {
        CP1252
      }

    fun text(path: List<String>, id: Int): String? {
      val tag = "%04X".format(id)
      ole.stream(path + "__substg1.0_${tag}001F")?.let { return String(it, Charsets.UTF_16LE).trimEnd('\u0000') }
      ole.stream(path + "__substg1.0_${tag}001E")?.let { return String(it, eightBit).trimEnd('\u0000') }
      return null
    }

    val messageClass = text(emptyList(), 0x001A).orEmpty()
    if (messageClass.startsWith("IPM.Note.SMIME", ignoreCase = true) &&
      !messageClass.contains("MultipartSigned", ignoreCase = true)) {
      throw Locked()
    }
    val senderName = text(emptyList(), 0x0C1A).orEmpty().trim()
    val senderAddress =
      (text(emptyList(), 0x5D01) ?: text(emptyList(), 0x0C1F)).orEmpty().trim().takeIf { '@' in it }
    val from =
      when {
        senderName.isNotEmpty() && senderAddress != null && !senderName.equals(senderAddress, true) ->
          "$senderName <$senderAddress>"
        senderName.isNotEmpty() -> senderName
        else -> senderAddress.orEmpty()
      }
    val html =
      text(emptyList(), 0x1013)
        ?: ole.stream(listOf("__substg1.0_10130102"))?.let { String(it, htmlCharset(it, eightBit)) }
    val plain = text(emptyList(), 0x1000)?.replace("\r\n", "\n")
    val body =
      when {
        !plain.isNullOrBlank() -> plain
        !html.isNullOrBlank() -> PageText.extract(html, maxChars, withTitle = false)
        else -> ""
      }
    val files = mutableListOf<String>()
    for (folder in top.filter { it.startsWith("__attach_version1.0_", ignoreCase = true) }.sorted()) {
      val path = listOf(folder)
      val name =
        text(path, 0x3707)?.takeIf { it.isNotBlank() }
          ?: text(path, 0x3704)?.takeIf { it.isNotBlank() }
          ?: text(path, 0x3001)?.takeIf { it.isNotBlank() }
          ?: if (ole.list(path).any { it.startsWith("__substg1.0_3701000D", ignoreCase = true) }) "an attached email"
          else "a file"
      files += name.trim()
    }
    val sent =
      props?.let { fixedProperty(it, 32, 0x0039, 0x0040) ?: fixedProperty(it, 32, 0x0E06, 0x0040) }
    return Mail(
        subject = text(emptyList(), 0x0037).orEmpty().trim(),
        from = from,
        to = text(emptyList(), 0x0E04).orEmpty().trim(),
        cc = text(emptyList(), 0x0E03).orEmpty().trim(),
        date = sent?.let(::fileTime).orEmpty(),
        files = files,
        body = body,
      )
      .render(maxChars)
  }

  /** The charset a web page names in its meta tag, or [fallback]. */
  private fun htmlCharset(html: ByteArray, fallback: Charset): Charset {
    val start = String(html, 0, minOf(html.size, 2048), LATIN1)
    val name = Regex("(?i)charset\\s*=\\s*[\"']?([A-Za-z0-9_\\-]+)").find(start)?.groupValues?.get(1)
    return try {
      if (name != null) Charset.forName(name) else fallback
    } catch (e: Exception) {
      fallback
    }
  }

  /**
   * The 8-byte value of property [id] of [type] in a "__properties" stream, whose entries of 16
   * bytes start after a header of [headerSize] bytes. Null if the message has none.
   */
  private fun fixedProperty(stream: ByteArray, headerSize: Int, id: Int, type: Int): Long? {
    val buf = ByteBuffer.wrap(stream).order(ByteOrder.LITTLE_ENDIAN)
    var at = headerSize
    while (at + 16 <= stream.size) {
      val tag = buf.getInt(at)
      if ((tag ushr 16) == id && (tag and 0xFFFF) == type) return buf.getLong(at + 8)
      at += 16
    }
    return null
  }

  /** A Windows date (100-nanosecond steps since 1601) as the phone's local time. */
  private fun fileTime(value: Long): String {
    if (value <= 0) return ""
    val seconds = value / 10_000_000L - 11_644_473_600L
    if (seconds < 0 || seconds > 8_000_000_000L) return ""
    return SHOWN_DATE.format(Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()))
  }
}
