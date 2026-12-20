package com.offlineai.assistant

import com.offlineai.assistant.web.CurrencyQuestion
import com.offlineai.assistant.web.SavedRates
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedRatesTest {
  private val dir = Files.createTempDirectory("rates").toFile()
  private val rates = SavedRates(dir)

  @Test fun gulfPegsWorkWithoutAnySavedRates() {
    val usd = rates.answer(CurrencyQuestion(100.0, "USD", "AED"))!!
    assertTrue(usd.text, usd.text.contains("100 USD = 367.25 AED"))
    assertTrue(usd.text.contains("pegged to the US dollar"))
    val sar = rates.answer(CurrencyQuestion(1.0, "AED", "SAR"))!!
    assertTrue(sar.text, sar.text.contains("1 AED = 1.0211 SAR"))
    val omr = rates.answer(CurrencyQuestion(1.0, "OMR", "AED"))!!
    assertTrue(omr.text, omr.text.contains("1 OMR = 9.5514 AED"))
  }

  @Test fun otherCurrenciesUseTheLastSavedRates() {
    assertNull(rates.answer(CurrencyQuestion(1.0, "EUR", "INR")))
    rates.save(
      "AED",
      """{"result":"success","time_last_update_utc":"Sun, 20 Dec 2026 00:02:31 +0000","rates":{"AED":1,"INR":24.1,"EUR":0.25}}""",
    )
    val inr = rates.answer(CurrencyQuestion(500.0, "AED", "INR"))!!
    assertTrue(inr.text, inr.text.contains("500 AED = 12050 INR"))
    assertTrue(inr.text.contains("from Sun, 20 Dec 2026 00:02:31 UTC"))
    assertTrue(inr.text.contains("may be out of date"))
    // The other way round uses the same saved rates.
    val back = rates.answer(CurrencyQuestion(1.0, "EUR", "AED"))!!
    assertTrue(back.text, back.text.contains("1 EUR = 4 AED"))
  }

  @Test fun badNamesAndFilesAreIgnored() {
    rates.save("../x", "{}")
    assertEquals(0, dir.listFiles()!!.size)
    rates.save("GBP", "not json")
    assertNull(rates.answer(CurrencyQuestion(1.0, "GBP", "INR")))
    assertNotNull(SavedRates.fixed(CurrencyQuestion(1.0, "QAR", "BHD")))
    assertNull(SavedRates.fixed(CurrencyQuestion(1.0, "AED", "AED")))
  }
}
