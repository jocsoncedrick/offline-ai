package com.offlineai.assistant.chat

import java.nio.charset.Charset

/**
 * Reads the words of a Rich Text file (.rtf), as saved by WordPad, TextEdit and many older
 * programs. RTF is text full of formatting codes; this keeps the words, paragraphs and table
 * rows and drops fonts, colours, pictures and hidden parts such as headers.
 */
object RtfText {
  /** Groups whose contents are never words the person wrote. */
  private val SKIPPED =
    setOf(
      "fonttbl", "colortbl", "stylesheet", "info", "pict", "header", "headerl", "headerr", "headerf",
      "footer", "footerl", "footerr", "footerf", "object", "themedata", "colorschememapping",
      "datastore", "latentstyles", "listtable", "listoverridetable", "rsidtbl", "generator",
      "xmlnstbl", "mmathPr", "fldinst", "listtext", "pntext", "pntxta", "pntxtb", "shppict",
      "nonshppict", "bkmkstart", "bkmkend", "filetbl", "revtbl", "fchars", "lchars", "expandedcolortbl",
    )

  /** True when the text is a Rich Text file. */
  fun isRtf(text: String) = text.trimStart().startsWith("{\\rtf")

  fun extract(rtf: String, maxChars: Int): String {
    val out = StringBuilder()
    // For each open group: whether it is skipped, and how many characters follow a \u letter.
    val skipStack = ArrayDeque<Boolean>()
    val ucStack = ArrayDeque<Int>()
    var skipping = false
    var uc = 1
    var pendingSkip = 0
    var charset: Charset = Charset.forName("windows-1252")
    val bytes = java.io.ByteArrayOutputStream()

    fun flushBytes() {
      if (bytes.size() > 0) {
        if (!skipping) out.append(String(bytes.toByteArray(), charset))
        bytes.reset()
      }
    }

    fun emit(s: String) {
      flushBytes()
      if (!skipping) out.append(s)
    }

    var i = 0
    var groupStart = false
    while (i < rtf.length && out.length < maxChars) {
      val c = rtf[i]
      when {
        c == '{' -> {
          flushBytes()
          skipStack.addLast(skipping)
          ucStack.addLast(uc)
          groupStart = true
          i++
          continue
        }
        c == '}' -> {
          flushBytes()
          skipping = skipStack.removeLastOrNull() ?: false
          uc = ucStack.removeLastOrNull() ?: 1
          i++
        }
        c == '\\' && i + 1 < rtf.length -> {
          val next = rtf[i + 1]
          if (next.isLetter()) {
            var j = i + 1
            while (j < rtf.length && rtf[j].isLetter()) j++
            val word = rtf.substring(i + 1, j)
            var k = j
            if (k < rtf.length && (rtf[k] == '-' || rtf[k].isDigit())) {
              k++
              while (k < rtf.length && rtf[k].isDigit()) k++
            }
            val param = rtf.substring(j, k).toIntOrNull()
            if (k < rtf.length && rtf[k] == ' ') k++
            i = k
            if (groupStart && word in SKIPPED) skipping = true
            when (word) {
              "par", "line", "row", "sect", "page" -> emit("\n")
              "tab" -> emit(" ")
              "cell" -> emit(" | ")
              "uc" -> uc = param ?: 1
              "u" ->
                if (param != null) {
                  val code = if (param < 0) param + 65536 else param
                  emit(code.toChar().toString())
                  pendingSkip = uc
                }
              "ansicpg" ->
                if (param != null) {
                  runCatching { charset = Charset.forName("windows-$param") }
                }
              "emdash" -> emit("—")
              "endash" -> emit("–")
              "bullet" -> emit("•")
              "lquote" -> emit("‘")
              "rquote" -> emit("’")
              "ldblquote" -> emit("“")
              "rdblquote" -> emit("”")
            }
          } else {
            when (next) {
              '*' -> if (groupStart) skipping = true
              '\'' -> {
                val hex = rtf.substring(i + 2, minOf(i + 4, rtf.length)).toIntOrNull(16)
                i += 2
                if (hex != null) {
                  i += 2
                  if (pendingSkip > 0) pendingSkip-- else bytes.write(hex)
                  groupStart = false
                  continue
                }
                continue
              }
              '~' -> emit(" ")
              '\n', '\r' -> emit("\n")
              '\\', '{', '}' -> if (pendingSkip > 0) pendingSkip-- else emit(next.toString())
            }
            i += 2
          }
          groupStart = false
          continue
        }
        c == '\r' || c == '\n' -> i++
        else -> {
          if (pendingSkip > 0) pendingSkip-- else emit(c.toString())
          i++
        }
      }
      groupStart = false
    }
    flushBytes()
    return out.toString()
      .lines()
      .joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim().removeSuffix(" |").removeSuffix("|").trim() }
      .replace(Regex("\\n{3,}"), "\n\n")
      .trim()
      .take(maxChars)
  }
}
