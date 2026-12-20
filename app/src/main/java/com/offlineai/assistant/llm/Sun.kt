package com.offlineai.assistant.llm

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Sunrise, sunset and the Qibla direction for the calculator, worked out on the phone with no
 * internet: "sunrise in Dubai", "sunset in Abu Dhabi tomorrow", "sunrise and sunset in London on
 * 2027-06-21" and "qibla from Manila". The sun's times use the NOAA solar equations (correct to
 * about a minute) for the middle of the city; the Qibla is the great-circle bearing to the Kaaba,
 * measured clockwise from true north.
 */
internal object Sun {
  /** A place: its latitude and longitude in degrees, and its time zone. */
  internal data class Place(val lat: Double, val lon: Double, val zone: String)

  private const val DUBAI = "Asia/Dubai"

  /** City centres, to about a kilometre. The first entry for a time zone is its main city. */
  internal val PLACES: Map<String, Place> =
    linkedMapOf(
      "dubai" to Place(25.2048, 55.2708, DUBAI),
      "abu dhabi" to Place(24.4539, 54.3773, DUBAI),
      "sharjah" to Place(25.3463, 55.4209, DUBAI),
      "ajman" to Place(25.4052, 55.5136, DUBAI),
      "umm al quwain" to Place(25.5647, 55.5552, DUBAI),
      "ras al khaimah" to Place(25.8007, 55.9762, DUBAI),
      "fujairah" to Place(25.1288, 56.3265, DUBAI),
      "al ain" to Place(24.2075, 55.7447, DUBAI),
      "khor fakkan" to Place(25.3392, 56.3561, DUBAI),
      "ruwais" to Place(24.1103, 52.7306, DUBAI),
      "muscat" to Place(23.5880, 58.3829, "Asia/Muscat"),
      "riyadh" to Place(24.7136, 46.6753, "Asia/Riyadh"),
      "jeddah" to Place(21.4858, 39.1925, "Asia/Riyadh"),
      "mecca" to Place(21.4225, 39.8262, "Asia/Riyadh"),
      "makkah" to Place(21.4225, 39.8262, "Asia/Riyadh"),
      "medina" to Place(24.4672, 39.6111, "Asia/Riyadh"),
      "dammam" to Place(26.4207, 50.0888, "Asia/Riyadh"),
      "doha" to Place(25.2854, 51.5310, "Asia/Qatar"),
      "manama" to Place(26.2285, 50.5860, "Asia/Bahrain"),
      "kuwait" to Place(29.3759, 47.9774, "Asia/Kuwait"),
      "kuwait city" to Place(29.3759, 47.9774, "Asia/Kuwait"),
      "baghdad" to Place(33.3152, 44.3661, "Asia/Baghdad"),
      "tehran" to Place(35.6892, 51.3890, "Asia/Tehran"),
      "amman" to Place(31.9454, 35.9284, "Asia/Amman"),
      "beirut" to Place(33.8938, 35.5018, "Asia/Beirut"),
      "damascus" to Place(33.5138, 36.2765, "Asia/Damascus"),
      "jerusalem" to Place(31.7683, 35.2137, "Asia/Jerusalem"),
      "cairo" to Place(30.0444, 31.2357, "Africa/Cairo"),
      "istanbul" to Place(41.0082, 28.9784, "Europe/Istanbul"),
      "karachi" to Place(24.8607, 67.0011, "Asia/Karachi"),
      "lahore" to Place(31.5204, 74.3587, "Asia/Karachi"),
      "islamabad" to Place(33.6844, 73.0479, "Asia/Karachi"),
      "delhi" to Place(28.6139, 77.2090, "Asia/Kolkata"),
      "new delhi" to Place(28.6139, 77.2090, "Asia/Kolkata"),
      "mumbai" to Place(19.0760, 72.8777, "Asia/Kolkata"),
      "bangalore" to Place(12.9716, 77.5946, "Asia/Kolkata"),
      "bengaluru" to Place(12.9716, 77.5946, "Asia/Kolkata"),
      "chennai" to Place(13.0827, 80.2707, "Asia/Kolkata"),
      "hyderabad" to Place(17.3850, 78.4867, "Asia/Kolkata"),
      "kolkata" to Place(22.5726, 88.3639, "Asia/Kolkata"),
      "kochi" to Place(9.9312, 76.2673, "Asia/Kolkata"),
      "thiruvananthapuram" to Place(8.5241, 76.9366, "Asia/Kolkata"),
      "kathmandu" to Place(27.7172, 85.3240, "Asia/Kathmandu"),
      "colombo" to Place(6.9271, 79.8612, "Asia/Colombo"),
      "dhaka" to Place(23.8103, 90.4125, "Asia/Dhaka"),
      "manila" to Place(14.5995, 120.9842, "Asia/Manila"),
      "quezon city" to Place(14.6760, 121.0437, "Asia/Manila"),
      "cebu" to Place(10.3157, 123.8854, "Asia/Manila"),
      "davao" to Place(7.1907, 125.4553, "Asia/Manila"),
      "jakarta" to Place(-6.2088, 106.8456, "Asia/Jakarta"),
      "kuala lumpur" to Place(3.1390, 101.6869, "Asia/Kuala_Lumpur"),
      "singapore" to Place(1.3521, 103.8198, "Asia/Singapore"),
      "bangkok" to Place(13.7563, 100.5018, "Asia/Bangkok"),
      "hong kong" to Place(22.3193, 114.1694, "Asia/Hong_Kong"),
      "beijing" to Place(39.9042, 116.4074, "Asia/Shanghai"),
      "shanghai" to Place(31.2304, 121.4737, "Asia/Shanghai"),
      "tokyo" to Place(35.6762, 139.6503, "Asia/Tokyo"),
      "seoul" to Place(37.5665, 126.9780, "Asia/Seoul"),
      "london" to Place(51.5074, -0.1278, "Europe/London"),
      "paris" to Place(48.8566, 2.3522, "Europe/Paris"),
      "berlin" to Place(52.5200, 13.4050, "Europe/Berlin"),
      "rome" to Place(41.9028, 12.4964, "Europe/Rome"),
      "madrid" to Place(40.4168, -3.7038, "Europe/Madrid"),
      "moscow" to Place(55.7558, 37.6173, "Europe/Moscow"),
      "lagos" to Place(6.5244, 3.3792, "Africa/Lagos"),
      "nairobi" to Place(-1.2921, 36.8219, "Africa/Nairobi"),
      "johannesburg" to Place(-26.2041, 28.0473, "Africa/Johannesburg"),
      "new york" to Place(40.7128, -74.0060, "America/New_York"),
      "toronto" to Place(43.6532, -79.3832, "America/Toronto"),
      "chicago" to Place(41.8781, -87.6298, "America/Chicago"),
      "los angeles" to Place(34.0522, -118.2437, "America/Los_Angeles"),
      "sydney" to Place(-33.8688, 151.2093, "Australia/Sydney"),
      "auckland" to Place(-36.8485, 174.7633, "Pacific/Auckland"),
      "reykjavik" to Place(64.1466, -21.9426, "Atlantic/Reykjavik"),
    )

  /** Other names people use for the places above. */
  private val ALIASES =
    mapOf(
      "uae" to "dubai", "rak" to "ras al khaimah", "uaq" to "umm al quwain",
      "khorfakkan" to "khor fakkan", "makka" to "mecca", "madinah" to "medina",
      "nyc" to "new york", "new york city" to "new york",
      "la" to "los angeles", "kl" to "kuala lumpur", "cochin" to "kochi",
      "trivandrum" to "thiruvananthapuram", "bombay" to "mumbai", "madras" to "chennai",
      "calcutta" to "kolkata", "saudi arabia" to "riyadh", "qatar" to "doha",
      "bahrain" to "manama", "oman" to "muscat", "philippines" to "manila",
      "india" to "new delhi", "pakistan" to "islamabad", "egypt" to "cairo",
      "uk" to "london", "england" to "london",
    )

  /** The Kaaba in Mecca. */
  private const val KAABA_LAT = 21.4225
  private const val KAABA_LON = 39.8262

  private const val PLACE = "([\\p{L} .'-]{2,40}?)"
  private const val DAY = "(today|tomorrow|on \\d{4}-\\d{2}-\\d{2}|\\d{4}-\\d{2}-\\d{2})"
  private val SUN =
    Regex(
      "^(?:what time is |what time's |when is |when's |time of )?(?:the )?" +
        "(sunrise and sunset|sunset and sunrise|sunrise|sunset|sun ?rise|sun ?set)" +
        "(?: times?)?(?: $DAY)?(?: (?:in|at|for) $PLACE)?(?: $DAY)?\\??$"
    )
  private val QIBLA =
    Regex(
      "^(?:what is the |what's the |which way is (?:the )?|where is (?:the )?|find (?:the )?)?" +
        "(?:qibla|qiblah|kibla)(?: direction)?(?: (?:in|from|for|at) $PLACE)?\\??$"
    )

  private val DATE_SHOWN = DateTimeFormatter.ofPattern("EEEE d MMM yyyy", Locale.ENGLISH)
  private val TIME_SHOWN = DateTimeFormatter.ofPattern("HH:mm")

  /** The answer if [text] asks for sunrise, sunset or the Qibla, or null if it does not. */
  fun evaluate(
    text: String,
    now: Instant = Instant.now(),
    phoneZone: ZoneId = ZoneId.systemDefault(),
  ): String? {
    val t = text.trim().lowercase(Locale.ENGLISH).replace(Regex("\\s+"), " ")
    SUN.matchEntire(t)?.let { m ->
      val what = m.groupValues[1].replace(" ", "")
      val day = m.groupValues[2].ifEmpty { m.groupValues[4] }
      val (name, place) = find(m.groupValues[3], phoneZone) ?: return null
      val zone = ZoneId.of(place.zone)
      val date =
        when {
          day.isEmpty() || day == "today" -> now.atZone(zone).toLocalDate()
          day == "tomorrow" -> now.atZone(zone).toLocalDate().plusDays(1)
          else ->
            try {
              LocalDate.parse(day.removePrefix("on "))
            } catch (e: DateTimeParseException) {
              throw Calculator.CalcException("That is not a real date")
            }
        }
      return sunAnswer(what, name, place, date)
    }
    QIBLA.matchEntire(t)?.let { m ->
      val (name, place) = find(m.groupValues[1], phoneZone) ?: return null
      return qiblaAnswer(name, place)
    }
    return null
  }

  /** The place named in [words], or the main city of the phone's time zone when none is named. */
  private fun find(words: String, phoneZone: ZoneId): Pair<String, Place>? {
    val key = words.trim().removePrefix("the ").trim()
    if (key.isEmpty()) {
      val home = PLACES.entries.firstOrNull { it.value.zone == phoneZone.id } ?: return null
      return title(home.key) to home.value
    }
    val real = ALIASES[key] ?: key
    val place = PLACES[real] ?: return null
    return title(key) to place
  }

  private fun title(name: String) =
    name.split(' ').joinToString(" ") { w ->
      if (w in setOf("uae", "uk", "nyc", "la", "kl", "rak", "uaq")) w.uppercase()
      else w.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
    }

  private fun sunAnswer(what: String, name: String, place: Place, date: LocalDate): String {
    val zone = ZoneId.of(place.zone)
    val times = times(place.lat, place.lon, date)
    val shownDate = DATE_SHOWN.format(date)
    if (times == null) {
      val up = isPolarDay(place.lat, date)
      return if (up) "The sun does not set in $name on $shownDate"
      else "The sun does not rise in $name on $shownDate"
    }
    fun clock(minutesUtc: Double): String =
      TIME_SHOWN.format(
        date.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds((minutesUtc * 60).roundToInt().toLong())
          .atZone(zone)
      )
    val rise = clock(times.first)
    val set = clock(times.second)
    val length = (times.second - times.first).roundToInt()
    val daylight = "${length / 60} h ${length % 60} min of daylight"
    return when (what) {
      "sunrise" -> "Sunrise in $name on $shownDate: $rise (sunset $set, $daylight)"
      "sunset" -> "Sunset in $name on $shownDate: $set (sunrise $rise, $daylight)"
      else -> "In $name on $shownDate: sunrise $rise, sunset $set ($daylight)"
    }
  }

  private fun qiblaAnswer(name: String, place: Place): String {
    val km = distanceKm(place.lat, place.lon, KAABA_LAT, KAABA_LON)
    if (km < 1) return "The Kaaba is in $name itself"
    val bearing = qibla(place.lat, place.lon)
    val shown = (bearing * 10).roundToInt() / 10.0
    val degrees = if (shown == shown.toInt().toDouble()) shown.toInt().toString() else shown.toString()
    return "Qibla from $name: $degrees degrees from true north, clockwise (${compass(bearing)}), " +
      "${"%,d".format(Locale.ENGLISH, km.roundToInt())} km to the Kaaba. " +
      "A phone compass may show magnetic north, which can differ by a few degrees."
  }

  /** The bearing from a place to the Kaaba, in degrees clockwise from true north. */
  internal fun qibla(lat: Double, lon: Double): Double {
    val p1 = rad(lat)
    val p2 = rad(KAABA_LAT)
    val dl = rad(KAABA_LON - lon)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (deg(atan2(y, x)) + 360) % 360
  }

  private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dp = rad(lat2 - lat1)
    val dl = rad(lon2 - lon1)
    val a = sin(dp / 2) * sin(dp / 2) + cos(rad(lat1)) * cos(rad(lat2)) * sin(dl / 2) * sin(dl / 2)
    return 6371.0 * 2 * atan2(sqrt(a), sqrt(1 - a))
  }

  private fun compass(bearing: Double): String {
    val names =
      listOf(
        "north", "north-northeast", "northeast", "east-northeast", "east", "east-southeast",
        "southeast", "south-southeast", "south", "south-southwest", "southwest", "west-southwest",
        "west", "west-northwest", "northwest", "north-northwest",
      )
    return names[((bearing / 22.5).roundToInt()) % 16]
  }

  /**
   * Sunrise and sunset on [date] at a place, as minutes after midnight UTC on that date, or null
   * when the sun stays up or stays down all day. Each time is worked out twice, the second time
   * with the sun's position at the first answer, which keeps it within about a minute.
   */
  internal fun times(lat: Double, lon: Double, date: LocalDate): Pair<Double, Double>? {
    val jd0 = date.toEpochDay() + 2440587.5
    fun event(rising: Boolean): Double? {
      var minutes = 720.0 - 4 * lon
      repeat(3) {
        val c = (jd0 + minutes / 1440.0 - 2451545.0) / 36525.0
        val (decl, eqTime) = sunPosition(c)
        val cosH =
          cos(rad(90.833)) / (cos(rad(lat)) * cos(decl)) - tan(rad(lat)) * tan(decl)
        if (cosH > 1 || cosH < -1) return null
        val h = deg(acos(cosH))
        minutes = 720 - 4 * (lon + if (rising) h else -h) - eqTime
      }
      return minutes
    }
    val rise = event(true) ?: return null
    val set = event(false) ?: return null
    return rise to set
  }

  private fun isPolarDay(lat: Double, date: LocalDate): Boolean {
    val c = (date.toEpochDay() + 2440587.5 + 0.5 - 2451545.0) / 36525.0
    val decl = sunPosition(c).first
    return (lat > 0) == (decl > 0)
  }

  /** The sun's declination (radians) and the equation of time (minutes), from NOAA's equations. */
  private fun sunPosition(c: Double): Pair<Double, Double> {
    val l0 = (280.46646 + c * (36000.76983 + c * 0.0003032)) % 360
    val m = 357.52911 + c * (35999.05029 - 0.0001537 * c)
    val e = 0.016708634 - c * (0.000042037 + 0.0000001267 * c)
    val center =
      sin(rad(m)) * (1.914602 - c * (0.004817 + 0.000014 * c)) +
        sin(rad(2 * m)) * (0.019993 - 0.000101 * c) + sin(rad(3 * m)) * 0.000289
    val omega = 125.04 - 1934.136 * c
    val lambda = l0 + center - 0.00569 - 0.00478 * sin(rad(omega))
    val eps0 = 23 + (26 + (21.448 - c * (46.815 + c * (0.00059 - c * 0.001813))) / 60) / 60
    val eps = eps0 + 0.00256 * cos(rad(omega))
    val decl = asin(sin(rad(eps)) * sin(rad(lambda)))
    val y = tan(rad(eps / 2)) * tan(rad(eps / 2))
    val eq =
      y * sin(2 * rad(l0)) - 2 * e * sin(rad(m)) + 4 * e * y * sin(rad(m)) * cos(2 * rad(l0)) -
        0.5 * y * y * sin(4 * rad(l0)) - 1.25 * e * e * sin(2 * rad(m))
    return decl to 4 * deg(eq)
  }

  private fun rad(d: Double) = d * PI / 180
  private fun deg(r: Double) = r * 180 / PI
}
