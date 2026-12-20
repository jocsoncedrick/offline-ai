package com.offlineai.assistant

import com.offlineai.assistant.chat.RtfText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RtfTextTest {
  @Test
  fun wordPadFileKeepsWordsAndParagraphs() {
    val rtf =
      "{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0\\fnil\\fcharset0 Calibri;}}" +
        "{\\colortbl ;\\red255\\green0\\blue0;}{\\*\\generator Riched20 10.0.19041}\\viewkind4\\uc1\n" +
        "\\pard\\sa200\\sl276\\slmult1\\b\\f0\\fs22 Shopping\\b0\\par\n" +
        "Milk, eggs \\'96 and caf\\'e9 beans\\tab x2\\par\n" +
        "}"
    assertTrue(RtfText.isRtf(rtf))
    assertEquals("Shopping\nMilk, eggs – and café beans x2", RtfText.extract(rtf, 1000))
  }

  @Test
  fun unicodeLettersTablesAndHiddenPartsAreHandled() {
    val rtf =
      "{\\rtf1\\ansi\\uc1{\\header Page header\\par}" +
        "\\u1605?\\u1585?\\u1581?\\u1576?\\u1575? \\{ok\\}\\par" +
        "\\trowd\\cellx1000\\cellx2000 Rent\\cell 5000\\cell\\row" +
        "{\\field{\\*\\fldinst HYPERLINK \"https://example.com\"}{\\fldrslt Site}}\\par}"
    assertEquals("مرحبا {ok}\nRent | 5000\nSite", RtfText.extract(rtf, 1000))
  }

  @Test
  fun plainTextIsNotRtf() {
    assertFalse(RtfText.isRtf("Just a note about {braces}"))
  }
}
