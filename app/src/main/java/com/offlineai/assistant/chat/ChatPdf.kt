package com.offlineai.assistant.chat

import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream

/** Writes a chat's text (from [ChatExport.plainText]) as a simple A4 PDF. */
object ChatPdf {
  private const val PAGE_WIDTH = 595 // A4 in points
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 48

  /** Writes [text] to [out] and returns how many pages it took. */
  fun write(text: String, out: OutputStream): Int {
    val paint =
      TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f
        typeface = Typeface.SANS_SERIF
      }
    val width = PAGE_WIDTH - 2 * MARGIN
    val usable = PAGE_HEIGHT - 2 * MARGIN
    val layout =
      StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(2f, 1f)
        .build()
    val doc = PdfDocument()
    try {
      var line = 0
      var pages = 0
      while (line < layout.lineCount || pages == 0) {
        val top = if (line < layout.lineCount) layout.getLineTop(line) else 0
        // Take whole lines until the page is full.
        var end = line
        while (end < layout.lineCount && layout.getLineBottom(end) - top <= usable) end++
        if (end == line && line < layout.lineCount) end = line + 1 // a line taller than a page
        pages++
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pages).create())
        val canvas = page.canvas
        if (line < layout.lineCount) {
          val bottom = layout.getLineBottom(end - 1)
          canvas.save()
          canvas.translate(MARGIN.toFloat(), (MARGIN - top).toFloat())
          canvas.clipRect(0, top, width, bottom)
          layout.draw(canvas)
          canvas.restore()
        }
        doc.finishPage(page)
        line = end
      }
      doc.writeTo(out)
      return pages
    } finally {
      doc.close()
    }
  }
}
