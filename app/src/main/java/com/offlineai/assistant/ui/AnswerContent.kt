package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offlineai.assistant.chat.TextLanguage

/** Draws an answer: paragraphs, lists, headings, code blocks and tables, each in its own style. */
@Composable
fun AnswerContent(text: String, modifier: Modifier = Modifier) {
  val blocks = remember(text) { AnswerFormat.parse(text) }
  // An Arabic answer is laid out from the right, and any other from the left, whatever language
  // the app itself is in.
  val rtl = remember(text) { TextLanguage.isArabic(text) }
  val direction =
    when {
      rtl -> LayoutDirection.Rtl
      remember(text) { text.any { it.isLetter() } } -> LayoutDirection.Ltr
      else -> LocalLayoutDirection.current
    }
  val codeSpan =
    SpanStyle(
      fontFamily = FontFamily.Monospace,
      fontSize = 15.sp,
      background = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
  val link =
    SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
  val context = LocalContext.current
  // Opens a tapped link, and says so instead of closing the app when no app can open it.
  val opener =
    remember(context) {
      object : UriHandler {
        override fun openUri(uri: String) {
          try {
            context.startActivity(
              android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uri))
            )
          } catch (e: Exception) {
            android.widget.Toast.makeText(context, context.getString(R.string.no_app_for_link), android.widget.Toast.LENGTH_LONG).show()
          }
        }
      }
    }
  CompositionLocalProvider(LocalUriHandler provides opener, LocalLayoutDirection provides direction) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    for (block in blocks) {
      when (block) {
        is AnswerBlock.Text -> Lines(block.lines, rtl, codeSpan, link)
        is AnswerBlock.Quote ->
          Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
              Modifier.width(3.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(12.dp))
            Lines(block.lines, rtl, codeSpan, link, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        is AnswerBlock.Heading ->
          Text(
            AnswerFormat.inline(block.text, codeSpan, link),
            style =
              AnswerTextStyle.copy(
                fontSize = if (block.level <= 2) 20.sp else 18.sp,
                lineHeight = if (block.level <= 2) 28.sp else 26.sp,
              ),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
          )
        is AnswerBlock.Code -> CodeBlock(block.code, block.language)
        is AnswerBlock.Table -> TableBlock(block, codeSpan)
        AnswerBlock.Rule -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }
    }
  }
  }
}

/** Ordinary lines and list items. A long list item wraps under its words, not under its mark. */
@Composable
private fun Lines(
  lines: List<String>,
  answerRtl: Boolean,
  codeSpan: SpanStyle,
  link: SpanStyle,
  color: Color = Color.Unspecified,
) {
  val style = AnswerTextStyle
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    for (run in AnswerFormat.runs(lines, answerRtl)) {
      val hang =
        if (run.marker.isEmpty()) 0.sp
        else remember(run.marker, style, density) { with(density) { measurer.measure(run.marker, style).size.width.toSp() } }
      Text(
        buildAnnotatedString {
          run.lines.forEachIndexed { index, line ->
            append(AnswerFormat.inline(line, codeSpan, link))
            if (index < run.lines.lastIndex) append('\n')
          }
        },
        color = color,
        style =
          style.copy(
            textDirection = if (run.rtl) TextDirection.Rtl else TextDirection.Ltr,
            textIndent = TextIndent(firstLine = 0.sp, restLine = hang),
          ),
        modifier = Modifier.fillMaxWidth().padding(start = LIST_STEP * run.depth),
      )
    }
  }
}

/** How much further in each deeper level of a list sits. */
private val LIST_STEP = 18.dp

/** Code always reads from left to right, in an Arabic answer too. */
@Composable
private fun CodeBlock(code: String, language: String) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { CodeBox(code, language) }
}

@Composable
private fun CodeBox(code: String, language: String) {
  val context = LocalContext.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box {
      Column {
        if (language.isNotEmpty()) {
          Text(
            language,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 10.dp),
          )
        }
        Text(
        code,
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall,
        softWrap = false,
        modifier =
          Modifier.horizontalScroll(rememberScrollState())
            .padding(
              start = 12.dp,
              end = 44.dp,
              top = if (language.isEmpty()) 10.dp else 4.dp,
              bottom = 10.dp,
            ),
      )
      }
      IconButton(
        onClick = { copyToClipboard(context, code) },
        modifier = Modifier.align(Alignment.TopEnd).size(40.dp),
      ) {
        Icon(
          Icons.Outlined.ContentCopy,
          contentDescription = stringResource(R.string.copy_code),
          modifier = Modifier.size(18.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun TableBlock(table: AnswerBlock.Table, codeSpan: SpanStyle) {
  val columns = maxOf(table.header.size, table.rows.maxOfOrNull { it.size } ?: 0)
  // Up to three columns share the bubble's width; wider tables scroll sideways.
  val scrolls = columns > 3
  val numbers = remember(table) { AnswerFormat.numberColumns(table) }
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.card,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = if (scrolls) Modifier else Modifier.fillMaxWidth(),
  ) {
    val inner = if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier
    Column(modifier = inner.width(IntrinsicSize.Max)) {
      TableRow(table.header, columns, header = true, scrolls = scrolls, codeSpan = codeSpan, numbers = numbers)
      for (row in table.rows) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        TableRow(row, columns, header = false, scrolls = scrolls, codeSpan = codeSpan, numbers = numbers)
      }
    }
  }
}

@Composable
private fun TableRow(
  cells: List<String>,
  columns: Int,
  header: Boolean,
  scrolls: Boolean,
  codeSpan: SpanStyle,
  numbers: Set<Int>,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(IntrinsicSize.Min)
        .then(if (header) Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow) else Modifier)
  ) {
    for (i in 0 until columns) {
      val cell = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
      Text(
        AnswerFormat.inline(cells.getOrElse(i) { "" }, codeSpan),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (header) FontWeight.SemiBold else null,
        textAlign = if (i in numbers) TextAlign.End else null,
        modifier = if (scrolls) cell.width(140.dp) else Modifier.weight(1f).then(cell),
      )
    }
  }
}
