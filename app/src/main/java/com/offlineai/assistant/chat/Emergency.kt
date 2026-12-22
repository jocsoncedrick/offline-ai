package com.offlineai.assistant.chat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.TelephonyManager
import androidx.annotation.StringRes
import com.offlineai.assistant.R
import java.util.Locale

/**
 * Emergency numbers, shown as soon as an urgent question is sent, before the AI starts writing.
 * The numbers are fixed here (from u.ae, checked 20 Dec 2026) so a slow or wrong answer can never
 * hide them. Tapping one opens the phone's dialer with the number filled in; it never calls by
 * itself.
 */
object Emergency {
  data class Line(val number: String, @param:StringRes val label: Int)

  /** The UAE's numbers, the same in every emirate. */
  val UAE =
    listOf(
      Line("999", R.string.sos_police),
      Line("998", R.string.sos_ambulance),
      Line("997", R.string.sos_fire),
      Line("996", R.string.sos_coastguard),
    )

  private val URGENT =
    Regex(
      "(?i)\\b(emergenc(y|ies)(?!\\s+(fund|savings?|loan|budget|exit|brake|lights?|plan|kit))|ambulance|paramedics?|" +
        "heart attack|(having|had|has) a stroke|stroke symptoms|can'?t breathe|cannot breathe|not breathing|stopped breathing|unconscious|passed out|" +
        "fainted|choking|seizure|overdosed?|poisoned|bleeding (heavily|badly|a lot)|drowning|" +
        "(car|road|traffic) (crash|accident)|(had|in|saw) an accident|house fire|on fire|(there'?s|there is) a fire|" +
        "fire (brigade|department|station|fighters?)|civil defen[cs]e|call (the )?police|police number|" +
        "coast ?guard|(broke|breaking) into my|being (attacked|followed)|someone is attacking)\\b"
    )

  // Arabic letters are not "word" characters to the JVM's \b, so these are matched as plain text.
  private val URGENT_AR =
    Regex("(طوارئ|طوارىء|إسعاف|اسعاف|نجدة|النجدة|الدفاع المدني|حريق|حادث سير|حادث مروري|اتصل بالشرطة|رقم الشرطة|نوبة قلبية|سكتة|لا يتنفس|اختناق|يغرق|غرق|نزيف|خفر السواحل|إغماء|اغماء)")

  /** Whether [question] sounds like someone may need help now. */
  fun urgent(question: String): Boolean = URGENT.containsMatchIn(question) || URGENT_AR.containsMatchIn(question)

  /** The numbers for [country] (a two-letter code), or none when the app doesn't know them. */
  fun lines(country: String?): List<Line> = if (country.equals("AE", ignoreCase = true)) UAE else emptyList()

  /** The numbers to show for [question] on this phone, or none. */
  fun forQuestion(context: Context, question: String?): List<Line> =
    if (question != null && urgent(question)) lines(country(context)) else emptyList()

  /** The phone's country: the network's, then the SIM's, then the language setting's. */
  fun country(context: Context): String? {
    val phone = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val codes =
      listOf(
        runCatching { phone?.networkCountryIso }.getOrNull(),
        runCatching { phone?.simCountryIso }.getOrNull(),
        Locale.getDefault().country,
      )
    return codes.firstOrNull { !it.isNullOrBlank() && it.length == 2 }?.uppercase(Locale.US)
  }

  /** Opens the dialer with [number] filled in. The person presses call themselves. */
  fun dial(number: String): Intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
}
