package com.offlineai.assistant.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import com.offlineai.assistant.chat.TextLanguage

/**
 * One piece of an answer. The model writes simple Markdown; the answer is split into
 * these pieces so headings, code and tables can each be drawn in their own way.
 * Text inside the pieces still holds the inline marks (**bold**, *italic*, `code`).
 */
sealed interface AnswerBlock {
  /** Ordinary lines, including bullet and numbered list items. */
  data class Text(val lines: List<String>) : AnswerBlock

  data class Heading(val level: Int, val text: String) : AnswerBlock

  /** A code block written between ``` fences, with the language named after the opening fence, if any. */
  data class Code(val code: String, val language: String = "") : AnswerBlock

  data class Table(val header: List<String>, val rows: List<List<String>>) : AnswerBlock

  /** Lines the model marked as a quote or a side note ("> …"), without the mark. */
  data class Quote(val lines: List<String>) : AnswerBlock

  /** A dividing line (---). */
  data object Rule : AnswerBlock
}

/**
 * Lines of an [AnswerBlock.Text] that are drawn alike: ordinary lines ([marker] is empty), or list
 * items at the same [depth] whose marks ("• ", "1. ") are equally long, so that wrapped lines can
 * line up under the words instead of under the mark.
 */
data class LineRun(val lines: List<String>, val depth: Int, val marker: String, val rtl: Boolean)

object AnswerFormat {
  private val HEADING = Regex("^(#{1,6})\\s+(.*?)(?:\\s+#+)?\\s*$")
  private val RULE = Regex("^(?:(?:\\*\\s*){3,}|(?:-\\s*){3,}|(?:_\\s*){3,})$")
  private val TABLE_SEPARATOR = Regex("^\\|?\\s*:?-{2,}:?\\s*(?:\\|\\s*:?-{2,}:?\\s*)*\\|?$")
  private val BULLET = Regex("^([*+-])\\s+")
  private val NUMBERED = Regex("^([0-9\u0660-\u0669]{1,3}[.)])\\s+(?=\\S)")

  /** "> text", but not "> 5 km", which means "more than 5 km". */
  private val QUOTE = Regex("^>\\s?(?![\\s=]*[0-9\u0660-\u0669])")
  private val NUMBER_CELL =
    Regex("^[~≈<>≤≥+\u2212-]?\\s*(?:\\p{L}{1,4}\\.?\\s?|\\p{Sc}\\s?)?[+\u2212-]?[0-9\u0660-\u0669][0-9\u0660-\u0669.,\u066B\u066C]*\\s?(?:%|\u066A|\\p{Sc}|\\p{L}{1,4}\\.?)?$")

  private val LANGUAGE_NAMES =
    mapOf(
      "kt" to "Kotlin", "kotlin" to "Kotlin", "py" to "Python", "python" to "Python",
      "js" to "JavaScript", "javascript" to "JavaScript", "ts" to "TypeScript",
      "typescript" to "TypeScript", "java" to "Java", "sh" to "Shell", "bash" to "Shell",
      "shell" to "Shell", "zsh" to "Shell", "json" to "JSON", "html" to "HTML", "css" to "CSS",
      "sql" to "SQL", "xml" to "XML", "yaml" to "YAML", "yml" to "YAML", "c" to "C",
      "cpp" to "C++", "c++" to "C++", "cs" to "C#", "csharp" to "C#", "go" to "Go",
      "rust" to "Rust", "rs" to "Rust", "swift" to "Swift", "php" to "PHP", "ruby" to "Ruby",
      "rb" to "Ruby", "dart" to "Dart", "md" to "Markdown", "markdown" to "Markdown",
    )

  /** A readable name for the language written after ``` ("py" becomes "Python"), or "" for none. */
  fun codeLanguage(tag: String): String {
    val word = tag.trim().substringBefore(' ').trim('{', '}', '.')
    if (word.isEmpty() || word.length > 20 || !word.all { it.isLetterOrDigit() || it in "+#-_" }) return ""
    return LANGUAGE_NAMES[word.lowercase()] ?: word.replaceFirstChar { it.uppercase() }
  }

  /** Splits an answer into blocks. Works on half-written answers too (an open code fence runs to the end). */
  fun parse(text: String): List<AnswerBlock> {
    val lines = text.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<AnswerBlock>()
    val paragraph = mutableListOf<String>()
    fun flush() {
      if (paragraph.isNotEmpty()) {
        blocks.add(AnswerBlock.Text(paragraph.toList()))
        paragraph.clear()
      }
    }

    var i = 0
    while (i < lines.size) {
      val line = lines[i]
      val trimmed = line.trim()
      when {
        trimmed.startsWith("```") -> {
          flush()
          val language = codeLanguage(trimmed.removePrefix("```"))
          val code = mutableListOf<String>()
          i++
          while (i < lines.size && !lines[i].trim().startsWith("```")) {
            code.add(lines[i])
            i++
          }
          blocks.add(AnswerBlock.Code(code.joinToString("\n").trimEnd(), language))
        }
        trimmed.isEmpty() -> flush()
        HEADING.matches(trimmed) -> {
          flush()
          val m = HEADING.find(trimmed)!!
          blocks.add(AnswerBlock.Heading(m.groupValues[1].length, m.groupValues[2]))
        }
        '|' in trimmed &&
          i + 1 < lines.size &&
          lines[i + 1].contains('|') &&
          lines[i + 1].contains('-') &&
          TABLE_SEPARATOR.matches(lines[i + 1].trim()) -> {
          flush()
          val header = cells(trimmed)
          val piped = trimmed.startsWith("|")
          val rows = mutableListOf<List<String>>()
          i += 2
          while (i < lines.size) {
            val row = lines[i].trim()
            val isRow =
              if (piped) row.startsWith("|") else '|' in row && cells(row).size == header.size
            if (!isRow) break
            rows.add(cells(row))
            i++
          }
          blocks.add(AnswerBlock.Table(header, rows))
          continue
        }
        QUOTE.containsMatchIn(trimmed) -> {
          flush()
          val quoted = mutableListOf<String>()
          while (i < lines.size && lines[i].trim().startsWith(">")) {
            quoted.add(lines[i].trim().removePrefix(">").trim())
            i++
          }
          while (quoted.isNotEmpty() && quoted.last().isEmpty()) quoted.removeAt(quoted.lastIndex)
          if (quoted.isNotEmpty()) blocks.add(AnswerBlock.Quote(quoted))
          continue
        }
        RULE.matches(trimmed) -> {
          flush()
          blocks.add(AnswerBlock.Rule)
        }
        else -> paragraph.add(line.trimEnd())
      }
      i++
    }
    flush()
    return blocks
  }

  private fun cells(row: String): List<String> {
    var r = row
    if (r.startsWith("|")) r = r.substring(1)
    if (r.endsWith("|") && !r.endsWith("\\|")) r = r.dropLast(1)
    return r.split(Regex("(?<!\\\\)\\|")).map { it.trim().replace("\\|", "|") }
  }

  /** A text line with bullets made round: "* item" becomes "• item", keeping the indent. */
  fun bulletLine(line: String): String {
    val trimmed = line.trimStart()
    val indent = line.length - trimmed.length
    val m = BULLET.find(trimmed) ?: return line
    return " ".repeat(indent) + "• " + trimmed.substring(m.range.last + 1)
  }

  /** Splits text lines into runs that are drawn alike (see [LineRun]). */
  fun runs(lines: List<String>, answerRtl: Boolean = false): List<LineRun> {
    val runs = mutableListOf<LineRun>()
    // How far in the list items still open are, from the outermost.
    val indents = ArrayDeque<Int>()
    for (line in lines) {
      val text = bulletLine(line).trimStart()
      val indent = line.length - line.trimStart().length
      val marker =
        if (text.startsWith("• ")) "• " else NUMBERED.find(text)?.let { it.groupValues[1] + " " }.orEmpty()
      val depth =
        when {
          marker.isNotEmpty() -> {
            while (indents.isNotEmpty() && indents.last() >= indent) indents.removeLast()
            indents.addLast(indent)
            (indents.size - 1).coerceAtMost(MAX_DEPTH)
          }
          // A further line of the item above it.
          indent >= 2 && indents.isNotEmpty() -> indents.size.coerceAtMost(MAX_DEPTH)
          else -> {
            indents.clear()
            0
          }
        }
      val shown = if (marker.isEmpty()) text else marker + text.substring(marker.trimEnd().length).trimStart()
      val rtl = isRtl(text, answerRtl, listItem = marker.isNotEmpty())
      val last = runs.lastOrNull()
      if (last != null && last.depth == depth && last.marker.length == marker.length && last.rtl == rtl) {
        runs[runs.lastIndex] = last.copy(lines = last.lines + shown)
      } else {
        runs.add(LineRun(listOf(shown), depth, marker, rtl))
      }
    }
    return runs
  }

  /**
   * Whether a line reads from right to left. In an Arabic answer all of it does, names in English
   * too, except a whole sentence in English; in any other answer only the lines in Arabic do.
   */
  fun isRtl(line: String, answerRtl: Boolean, listItem: Boolean = false): Boolean {
    if (!answerRtl) return TextLanguage.isArabic(line)
    val arabic = line.any { it in '\u0600'..'\u06FF' && it.isLetter() }
    return arabic || listItem || line.none { it.isLetter() } || line.trim().split(' ').size < SENTENCE_WORDS
  }

  /** The columns of a table that hold only numbers, which are easier to compare lined up at the end. */
  fun numberColumns(table: AnswerBlock.Table): Set<Int> {
    val columns = maxOf(table.header.size, table.rows.maxOfOrNull { it.size } ?: 0)
    return (1 until columns)
      .filter { i ->
        val cells = table.rows.map { inlineMarks(it.getOrElse(i) { "" }, SpanStyle(), LINK).text.trim() }.filter { it.isNotEmpty() && it != "-" && it != "—" }
        cells.isNotEmpty() && cells.all { NUMBER_CELL.matches(it) }
      }
      .toSet()
  }

  private const val MAX_DEPTH = 3
  private const val SENTENCE_WORDS = 5

  /**
   * Turns **bold**, *italic* and `code` marks into real styles. A single "*" between spaces,
   * as in "3 * 4", stays a multiplication sign, and snake_case words keep their underscores.
   */
  fun inline(text: String, code: SpanStyle = SpanStyle(), link: SpanStyle = LINK): AnnotatedString =
    linked(inlineMarks(text, code, link), link)

  /** The look of a link when no colour is given: underlined. */
  val LINK = SpanStyle(textDecoration = TextDecoration.Underline)

  private val MARKDOWN_LINK = Regex("""\[([^\]\n]{1,200})\]\((https?://[^\s)]+)\)""")

  private fun inlineMarks(text: String, code: SpanStyle, link: SpanStyle): AnnotatedString = buildAnnotatedString {
    var bold = false
    var italic: Char? = null
    val run = StringBuilder()
    fun emit() {
      if (run.isEmpty()) return
      val style =
        SpanStyle(
          fontWeight = if (bold) FontWeight.Bold else null,
          fontStyle = if (italic != null) FontStyle.Italic else null,
        )
      if (bold || italic != null) withStyle(style) { append(run.toString()) } else append(run.toString())
      run.clear()
    }

    var i = 0
    while (i < text.length) {
      val c = text[i]
      val prev = if (i > 0) text[i - 1] else ' '
      val next = if (i + 1 < text.length) text[i + 1] else ' '
      val md = if (c == '[') MARKDOWN_LINK.matchAt(text, i) else null
      when {
        md != null -> {
          emit()
          val label = md.groupValues[1].replace("**", "").replace("`", "")
          val style =
            SpanStyle(fontWeight = if (bold) FontWeight.Bold else null).merge(link)
          withLink(LinkAnnotation.Url(md.groupValues[2], TextLinkStyles(style))) { append(label) }
          i = md.range.last
        }
        c == '`' -> {
          val end = text.indexOf('`', i + 1)
          if (end > i + 1) {
            emit()
            withStyle(code) { append(text.substring(i + 1, end)) }
            i = end
          } else {
            run.append(c)
          }
        }
        c == '*' && next == '*' -> {
          emit()
          bold = !bold
          i++
        }
        (c == '*' || c == '_') && italic == null && !next.isWhitespace() &&
          (prev.isWhitespace() || prev in "([{\"'") && closingMark(text, c, i + 2) > 0 -> {
          emit()
          italic = c
        }
        c == italic && closesItalic(text, i) -> {
          emit()
          italic = null
        }
        else -> run.append(c)
      }
      i++
    }
    emit()
  }

  private val WEB = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"]+""")
  private val EMAIL = Regex("""(?<![\w.+-])[\w.+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")
  private val PHONE =
    Regex(
      """(?<![\w+])(?:\+\d{1,3}[ -]?\(?\d{1,4}\)?(?:[ -]?\d{2,4}){2,4}|0(?:5\d|[2-9])[ -]?\d{3}[ -]?\d{4}|(?:800|600)[ -]\d{3,7})(?![\w])"""
    )

  /**
   * Makes web addresses, emails and phone numbers in [text] tappable. A web address opens the
   * browser, an email the mail app, and a phone number the dialer, where the person still has to
   * press call. Parts that are already links are left alone.
   */
  fun linked(text: AnnotatedString, link: SpanStyle = LINK): AnnotatedString {
    val plain = text.text
    val taken = text.getLinkAnnotations(0, plain.length).map { it.start until it.end }.toMutableList()
    val found = mutableListOf<Triple<Int, Int, String>>()
    fun add(start: Int, end: Int, url: String) {
      if (end <= start) return
      val r = start until end
      if (taken.any { it.first < r.last + 1 && r.first < it.last + 1 }) return
      taken.add(r)
      found.add(Triple(start, end, url))
    }
    for (m in WEB.findAll(plain)) {
      var end = m.range.last + 1
      while (end > m.range.first && plain[end - 1] in ".,;:!?'\")]}") {
        // Keep a closing bracket that belongs to the address, as in Wikipedia links.
        if (plain[end - 1] == ')' && plain.substring(m.range.first, end).count { it == '(' } >
          plain.substring(m.range.first, end - 1).count { it == ')' }) break
        end--
      }
      val raw = plain.substring(m.range.first, end)
      add(m.range.first, end, if (raw.startsWith("www.", ignoreCase = true)) "https://$raw" else raw)
    }
    for (m in EMAIL.findAll(plain)) add(m.range.first, m.range.last + 1, "mailto:" + m.value)
    for (m in PHONE.findAll(plain)) {
      val digits = m.value.count { it.isDigit() }
      if (digits in 7..15) add(m.range.first, m.range.last + 1, "tel:" + m.value.filter { it.isDigit() || it == '+' })
    }
    if (found.isEmpty()) return text
    return AnnotatedString.Builder(text).apply {
      for ((start, end, url) in found) addLink(LinkAnnotation.Url(url, TextLinkStyles(link)), start, end)
    }.toAnnotatedString()
  }

  /** Where the italic mark [c] that opens before [from] is closed, or -1 if it never is. */
  private fun closingMark(text: String, c: Char, from: Int): Int {
    var j = from
    while (j < text.length) {
      if (text[j] == c && closesItalic(text, j)) return j
      j++
    }
    return -1
  }

  /** A closing italic mark follows a letter and comes before a space, punctuation or the end. */
  private fun closesItalic(text: String, at: Int): Boolean {
    val before = text[at - 1]
    val after = if (at + 1 < text.length) text[at + 1] else ' '
    return !before.isWhitespace() && (after.isWhitespace() || !after.isLetterOrDigit()) &&
      !(text[at] == '*' && after == '*')
  }

  /**
   * The answer as it should be read aloud: code is named but not read out symbol by symbol,
   * each table row is read with its column names ("Phone: S24, RAM: 12 GB."), and bullets and
   * dividing lines are left out.
   */
  fun spoken(text: String): String =
    parse(text)
      .mapNotNull { block ->
        when (block) {
          is AnswerBlock.Text ->
            block.lines.joinToString("\n") { inline(bulletLine(it)).text.trimStart().removePrefix("• ") }
          is AnswerBlock.Quote ->
            block.lines.joinToString("\n") { inline(bulletLine(it)).text.trimStart().removePrefix("• ") }
          is AnswerBlock.Heading -> inline(block.text).text
          is AnswerBlock.Code ->
            if (block.language.isEmpty()) "(A piece of code, not read aloud.)"
            else "(A piece of ${block.language} code, not read aloud.)"
          is AnswerBlock.Table ->
            block.rows.joinToString("\n") { row ->
              row.mapIndexedNotNull { i, cell ->
                val value = inline(cell).text.trim()
                val name = inline(block.header.getOrElse(i) { "" }).text.trim()
                when {
                  value.isEmpty() -> null
                  name.isEmpty() -> value
                  else -> "$name: $value"
                }
              }.joinToString(", ") + "."
            }
          AnswerBlock.Rule -> null
        }
      }
      .filter { it.isNotBlank() }
      .joinToString("\n\n")

  /** The answer as plain text without any marks, for copying and sharing. */
  fun plain(text: String): String =
    parse(text).joinToString("\n\n") { block ->
      when (block) {
        is AnswerBlock.Text -> block.lines.joinToString("\n") { inline(bulletLine(it)).text }
        is AnswerBlock.Quote -> block.lines.joinToString("\n") { inline(bulletLine(it)).text }
        is AnswerBlock.Heading -> inline(block.text).text
        is AnswerBlock.Code -> block.code
        is AnswerBlock.Table ->
          (listOf(block.header) + block.rows).joinToString("\n") { row ->
            row.joinToString(" | ") { inline(it).text }
          }
        AnswerBlock.Rule -> "———"
      }
    }
}
