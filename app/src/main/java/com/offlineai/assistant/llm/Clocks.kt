package com.offlineai.assistant.llm

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * World clock for the calculator, worked out on the phone from its own time zone data:
 * "time in London" gives the time there now, and "3 pm Dubai to Manila" gives the same moment
 * in another city. Cities are matched by the names in the time zone data (London, New York,
 * Manila) and by a list of common places and countries that the data names differently.
 */
internal object Clocks {
  private val ALIASES =
    mapOf(
      "uae" to "Asia/Dubai", "abu dhabi" to "Asia/Dubai", "sharjah" to "Asia/Dubai",
      "ajman" to "Asia/Dubai", "al ain" to "Asia/Dubai", "ras al khaimah" to "Asia/Dubai",
      "fujairah" to "Asia/Dubai", "oman" to "Asia/Muscat", "saudi arabia" to "Asia/Riyadh",
      "saudi" to "Asia/Riyadh", "jeddah" to "Asia/Riyadh", "mecca" to "Asia/Riyadh",
      "makkah" to "Asia/Riyadh", "medina" to "Asia/Riyadh", "qatar" to "Asia/Qatar",
      "doha" to "Asia/Qatar", "bahrain" to "Asia/Bahrain", "manama" to "Asia/Bahrain",
      "kuwait" to "Asia/Kuwait", "egypt" to "Africa/Cairo", "jordan" to "Asia/Amman",
      "lebanon" to "Asia/Beirut", "philippines" to "Asia/Manila", "cebu" to "Asia/Manila",
      "davao" to "Asia/Manila", "india" to "Asia/Kolkata", "mumbai" to "Asia/Kolkata",
      "delhi" to "Asia/Kolkata", "new delhi" to "Asia/Kolkata", "bangalore" to "Asia/Kolkata",
      "bengaluru" to "Asia/Kolkata", "chennai" to "Asia/Kolkata", "kerala" to "Asia/Kolkata",
      "pakistan" to "Asia/Karachi", "islamabad" to "Asia/Karachi", "lahore" to "Asia/Karachi",
      "bangladesh" to "Asia/Dhaka", "nepal" to "Asia/Kathmandu", "sri lanka" to "Asia/Colombo",
      "china" to "Asia/Shanghai", "beijing" to "Asia/Shanghai", "japan" to "Asia/Tokyo",
      "korea" to "Asia/Seoul", "south korea" to "Asia/Seoul", "indonesia" to "Asia/Jakarta",
      "bali" to "Asia/Makassar", "vietnam" to "Asia/Ho_Chi_Minh", "thailand" to "Asia/Bangkok",
      "malaysia" to "Asia/Kuala_Lumpur", "uk" to "Europe/London", "england" to "Europe/London",
      "britain" to "Europe/London", "france" to "Europe/Paris", "germany" to "Europe/Berlin",
      "italy" to "Europe/Rome", "spain" to "Europe/Madrid", "turkey" to "Europe/Istanbul",
      "russia" to "Europe/Moscow", "nigeria" to "Africa/Lagos", "kenya" to "Africa/Nairobi",
      "south africa" to "Africa/Johannesburg", "new york city" to "America/New_York",
      "nyc" to "America/New_York", "washington" to "America/New_York",
      "boston" to "America/New_York", "miami" to "America/New_York",
      "san francisco" to "America/Los_Angeles", "la" to "America/Los_Angeles",
      "seattle" to "America/Los_Angeles", "houston" to "America/Chicago",
      "dallas" to "America/Chicago", "texas" to "America/Chicago", "canada" to "America/Toronto",
      "brazil" to "America/Sao_Paulo", "australia" to "Australia/Sydney",
      "new zealand" to "Pacific/Auckland", "utc" to "UTC", "gmt" to "UTC",
      // Arabic names of common places.
      "دبي" to "Asia/Dubai", "أبوظبي" to "Asia/Dubai", "ابوظبي" to "Asia/Dubai", "أبو ظبي" to "Asia/Dubai",
      "الشارقة" to "Asia/Dubai", "الإمارات" to "Asia/Dubai", "لندن" to "Europe/London",
      "باريس" to "Europe/Paris", "برلين" to "Europe/Berlin", "روما" to "Europe/Rome",
      "مدريد" to "Europe/Madrid", "إسطنبول" to "Europe/Istanbul", "اسطنبول" to "Europe/Istanbul",
      "موسكو" to "Europe/Moscow", "نيويورك" to "America/New_York", "واشنطن" to "America/New_York",
      "لوس أنجلوس" to "America/Los_Angeles", "تورونتو" to "America/Toronto", "الرياض" to "Asia/Riyadh",
      "جدة" to "Asia/Riyadh", "مكة" to "Asia/Riyadh", "السعودية" to "Asia/Riyadh", "الدوحة" to "Asia/Qatar",
      "قطر" to "Asia/Qatar", "الكويت" to "Asia/Kuwait", "المنامة" to "Asia/Bahrain", "البحرين" to "Asia/Bahrain",
      "مسقط" to "Asia/Muscat", "عمان" to "Asia/Muscat", "القاهرة" to "Africa/Cairo", "مصر" to "Africa/Cairo",
      "بيروت" to "Asia/Beirut", "دمشق" to "Asia/Damascus", "بغداد" to "Asia/Baghdad",
      "مانيلا" to "Asia/Manila", "الفلبين" to "Asia/Manila", "مومباي" to "Asia/Kolkata",
      "دلهي" to "Asia/Kolkata", "الهند" to "Asia/Kolkata", "كراتشي" to "Asia/Karachi",
      "باكستان" to "Asia/Karachi", "دكا" to "Asia/Dhaka", "كاتماندو" to "Asia/Kathmandu",
      "طوكيو" to "Asia/Tokyo", "بكين" to "Asia/Shanghai", "الصين" to "Asia/Shanghai",
      "سنغافورة" to "Asia/Singapore", "جاكرتا" to "Asia/Jakarta", "سيدني" to "Australia/Sydney",
    )

  /** Every city in the time zone data, by its name in lower case ("new york" for America/New_York). */
  private val CITIES: Map<String, String> by lazy {
    ZoneId.getAvailableZoneIds()
      .filter { it.contains('/') && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
      .associateBy { it.substringAfterLast('/').replace('_', ' ').lowercase() }
  }

  private const val PLACE = "([\\p{L} .'-]{2,40}?)"
  private val NOW =
    Regex("^(?:what(?:'s| is) the |what )?(?:current )?time (?:is it )?(?:now )?in $PLACE(?: (?:right )?now)?\\??$")
  private val CONVERT =
    Regex("^(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)? (?:in )?$PLACE (?:to|in) $PLACE\\??$")

  private const val AT = "(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)"
  private const val IT_IS = "(?:it(?:'s| is| will be) )?"
  private const val ASK = "what(?:'s| is)? (?:the )?time (?:is it |will it be |is that |is it then )?in $PLACE"

  /** "what time is it in London when it's 3pm in Dubai" and "if it's 3pm in Dubai, what time is it in London". */
  private val ASKED_FIRST = Regex("^$ASK (?:when|if) $IT_IS$AT (?:in )?$PLACE\\??$")
  private val TIME_FIRST = Regex("^(?:when|if) $IT_IS$AT (?:in )?$PLACE,? $ASK\\??$")

  private val DIFFERENCE =
    Regex("^(?:what is the |what's the )?time difference (?:between|from) $PLACE (?:and|to) $PLACE\\??$")

  private val SHOWN = DateTimeFormatter.ofPattern("HH:mm EEEE d MMM", Locale.ENGLISH)

  /** The answer if [text] asks about a time somewhere, or null if it does not. */
  fun evaluate(text: String, now: Instant = Instant.now()): String? {
    var t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    ASKED_FIRST.matchEntire(t)?.let { m -> t = "${m.groupValues[2]} in ${m.groupValues[3]} to ${m.groupValues[1]}" }
    TIME_FIRST.matchEntire(t)?.let { m -> t = "${m.groupValues[1]} in ${m.groupValues[2]} to ${m.groupValues[3]}" }
    NOW.matchEntire(t)?.let { m ->
      val zone = zone(m.groupValues[1]) ?: return null
      val there = now.atZone(zone)
      return "${SHOWN.format(there)} in ${name(m.groupValues[1])} (${offset(there)})"
    }
    DIFFERENCE.matchEntire(t)?.let { m ->
      val a = zone(m.groupValues[1]) ?: return null
      val b = zone(m.groupValues[2]) ?: return null
      val minutes =
        (b.rules.getOffset(now).totalSeconds - a.rules.getOffset(now).totalSeconds) / 60
      val first = name(m.groupValues[1])
      val second = name(m.groupValues[2])
      if (minutes == 0) return "$first and $second have the same time now"
      val h = Math.abs(minutes) / 60
      val min = Math.abs(minutes) % 60
      val gap =
        listOfNotNull(
          if (h > 0) "$h hour" + (if (h == 1) "" else "s") else null,
          if (min > 0) "$min minutes" else null,
        ).joinToString(" ")
      return "$second is $gap " + (if (minutes > 0) "ahead of" else "behind") + " $first now"
    }
    CONVERT.matchEntire(t)?.let { m ->
      val from = zone(m.groupValues[4]) ?: return null
      val to = zone(m.groupValues[5]) ?: return null
      var hour = m.groupValues[1].toInt()
      val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
      when (m.groupValues[3]) {
        "am" -> if (hour == 12) hour = 0
        "pm" -> if (hour < 12) hour += 12
      }
      val time =
        try {
          LocalTime.of(hour, minute)
        } catch (e: DateTimeException) {
          throw Calculator.CalcException("That is not a time of day")
        }
      // Today's date in the first place, so summer time is taken into account.
      val start = ZonedDateTime.of(now.atZone(from).toLocalDate(), time, from)
      val end = start.withZoneSameInstant(to)
      val days = ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate())
      val day =
        when (days) {
          0L -> "same day"
          1L -> "next day"
          -1L -> "day before"
          else -> "$days days"
        }
      val hhmm = DateTimeFormatter.ofPattern("HH:mm")
      return "${hhmm.format(start)} in ${name(m.groupValues[4])} is ${hhmm.format(end)} in " +
        "${name(m.groupValues[5])} ($day, ${offset(end)})"
    }
    return null
  }

  private fun zone(place: String): ZoneId? {
    val key = place.trim().removePrefix("the ").trim()
    val id = ALIASES[key] ?: CITIES[key] ?: return null
    return ZoneId.of(id)
  }

  private fun name(place: String) =
    place.trim().split(' ').joinToString(" ") { w ->
      if (w.length <= 3 && w in setOf("uae", "uk", "nyc", "la", "utc", "gmt")) w.uppercase()
      else w.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
    }

  private fun offset(time: ZonedDateTime): String {
    val seconds = time.offset.totalSeconds
    if (seconds == 0) return "GMT"
    val sign = if (seconds < 0) "-" else "+"
    val h = Math.abs(seconds) / 3600
    val m = Math.abs(seconds) % 3600 / 60
    return if (m == 0) "GMT$sign$h" else "GMT$sign$h:" + m.toString().padStart(2, '0')
  }
}
