package com.offlineai.assistant.chat

import android.content.Intent
import android.provider.CalendarContract
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.json.JSONObject

/**
 * An event the AI suggested for the calendar. It is shown under the answer as a button that
 * opens the phone's own calendar app with the details filled in, where the person checks them
 * and saves it. Nothing goes into the calendar by itself.
 *
 * [start] is "YYYY-MM-DD" for an all-day event or "YYYY-MM-DDTHH:MM" for one at a set time.
 */
data class CalendarEvent(
  val title: String,
  val start: String,
  val minutes: Int = DEFAULT_MINUTES,
  val place: String = "",
  val notes: String = "",
) {
  val allDay: Boolean get() = !start.contains('T')

  /** When it starts, in milliseconds, on the phone's clock. */
  fun beginMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    if (allDay) LocalDate.parse(start).atStartOfDay(zone).toInstant().toEpochMilli()
    else LocalDateTime.parse(start).atZone(zone).toInstant().toEpochMilli()

  /** When it ends: a whole day later for an all-day event. */
  fun endMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    if (allDay) LocalDate.parse(start).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    else LocalDateTime.parse(start).plusMinutes(minutes.toLong()).atZone(zone).toInstant().toEpochMilli()

  /** The day and time as the person reads it, such as "Tue, 22 Dec 2026, 10:00", in Western digits. */
  fun whenText(locale: Locale): String =
    if (allDay) LocalDate.parse(start).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    else
      LocalDateTime.parse(start)
        .format(DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm", locale))

  /** Opens the phone's calendar app on a new event with these details filled in. */
  fun insertIntent(zone: ZoneId = ZoneId.systemDefault()): Intent =
    Intent(Intent.ACTION_INSERT).apply {
      data = CalendarContract.Events.CONTENT_URI
      putExtra(CalendarContract.Events.TITLE, title)
      putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis(zone))
      putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis(zone))
      if (allDay) putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
      if (place.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, place)
      if (notes.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, notes)
    }

  fun toJson(): JSONObject =
    JSONObject().apply {
      put("title", title)
      put("start", start)
      put("minutes", minutes)
      if (place.isNotBlank()) put("place", place)
      if (notes.isNotBlank()) put("notes", notes)
    }

  companion object {
    const val DEFAULT_MINUTES = 60

    /** The most events one answer can offer, so a long list doesn't fill the screen with buttons. */
    const val MAX_PER_ANSWER = 5

    private val DATE_TIME = Regex("""(\d{4}-\d{2}-\d{2})(?:[T ](\d{1,2}):(\d{2}))?""")

    fun fromJson(o: JSONObject): CalendarEvent? =
      parse(o.optString("title"), o.optString("start"), o.optInt("minutes", DEFAULT_MINUTES), o.optString("place"), o.optString("notes"))

    /**
     * An event from what the AI asked for, or null when the title is empty or the date isn't a
     * real one. [start] may use a space or a T between the date and the time.
     */
    fun parse(title: String, start: String, minutes: Int = DEFAULT_MINUTES, place: String = "", notes: String = ""): CalendarEvent? {
      val name = title.trim().take(120)
      if (name.isEmpty()) return null
      val m = DATE_TIME.matchEntire(start.trim()) ?: return null
      val day = try { LocalDate.parse(m.groupValues[1]) } catch (e: Exception) { return null }
      val clean =
        if (m.groupValues[2].isEmpty()) day.toString()
        else {
          val h = m.groupValues[2].toInt()
          val min = m.groupValues[3].toInt()
          if (h > 23 || min > 59) return null
          day.toString() + "T" + String.format(Locale.ROOT, "%02d:%02d", h, min)
        }
      return CalendarEvent(name, clean, minutes.coerceIn(5, 24 * 60), place.trim().take(200), notes.trim().take(500))
    }

    private val WANTED =
      Regex(
        "(?i)\\b(remind|reminder|calendar|appointment|meeting|schedule|event|diary|agenda)" +
          "|ذكرني|ذكّرني|تذكير|موعد|مواعيد|اجتماع|تقويم|التقويم|جدول|مناسبة"
      )

    /** Whether a message asks for something the calendar could hold, so the AI is offered the tool. */
    fun wanted(text: String): Boolean = WANTED.containsMatchIn(text)
  }
}
