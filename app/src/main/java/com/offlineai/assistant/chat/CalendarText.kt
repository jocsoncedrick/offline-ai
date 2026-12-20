package com.offlineai.assistant.chat

/**
 * Turns a calendar invite (.ics) or a contact card (.vcf) into plain lines the AI can read,
 * such as "Event: Team meeting" and "When: 2026-12-21 10:00 to 11:00 (Asia/Dubai)", instead of
 * the file's raw codes.
 */
object CalendarText {
  private class Field(val name: String, val params: Map<String, String>, val value: String)

  fun isCalendar(text: String): Boolean = text.trimStart().startsWith("BEGIN:VCALENDAR", ignoreCase = true)

  fun isContact(text: String): Boolean = text.trimStart().startsWith("BEGIN:VCARD", ignoreCase = true)

  fun extract(text: String, maxChars: Int): String {
    val out = StringBuilder()
    var block: MutableList<Field>? = null
    var kind = ""
    for (field in fields(text)) {
      when {
        field.name == "BEGIN" && field.value.uppercase() in KINDS -> {
          block = mutableListOf()
          kind = field.value.uppercase()
        }
        field.name == "END" && field.value.uppercase() == kind && block != null -> {
          val lines = describe(kind, block)
          if (lines.isNotEmpty()) {
            if (out.isNotEmpty()) out.append("\n\n")
            out.append(lines.joinToString("\n"))
          }
          block = null
          kind = ""
          if (out.length >= maxChars) break
        }
        block != null -> block.add(field)
      }
    }
    return out.toString().take(maxChars)
  }

  private val KINDS = setOf("VEVENT", "VTODO", "VCARD")

  private fun describe(kind: String, block: List<Field>): List<String> {
    fun first(name: String) = block.firstOrNull { it.name == name }
    fun value(name: String) = first(name)?.value?.let(::unescape)?.trim()?.takeIf { it.isNotEmpty() }
    val lines = mutableListOf<String>()
    when (kind) {
      "VEVENT", "VTODO" -> {
        lines += (if (kind == "VEVENT") "Event: " else "To-do: ") + (value("SUMMARY") ?: "(no title)")
        val start = first("DTSTART")?.let(::time)
        val end = first("DTEND")?.let(::time)
        val due = first("DUE")?.let(::time)
        if (start != null) lines += "When: " + span(start, end)
        if (due != null) lines += "Due: " + due.joined()
        value("LOCATION")?.let { lines += "Where: $it" }
        first("ORGANIZER")?.let { lines += "Organiser: " + person(it) }
        val guests = block.filter { it.name == "ATTENDEE" }.map(::person)
        if (guests.isNotEmpty()) {
          lines += "Guests: " + guests.take(MAX_GUESTS).joinToString(", ") +
            if (guests.size > MAX_GUESTS) " and ${guests.size - MAX_GUESTS} more" else ""
        }
        value("RRULE")?.let { lines += "Repeats: " + repeats(it) }
        value("STATUS")?.let { if (it.equals("CANCELLED", true)) lines += "Status: cancelled" }
        value("DESCRIPTION")?.let { lines += "Details: $it" }
      }
      "VCARD" -> {
        val name = value("FN") ?: value("N")?.split(';')?.filter { it.isNotBlank() }?.reversed()?.joinToString(" ")
        lines += "Contact: " + (name ?: "(no name)")
        value("ORG")?.let { lines += "Organisation: " + it.replace(';', ' ').trim() }
        value("TITLE")?.let { lines += "Job title: $it" }
        block.filter { it.name == "TEL" }.forEach { lines += "Phone: " + it.value.trim() + label(it) }
        block.filter { it.name == "EMAIL" }.forEach { lines += "Email: " + it.value.trim() + label(it) }
        value("ADR")?.let { a ->
          val parts = a.split(';').map { it.trim() }.filter { it.isNotEmpty() }
          if (parts.isNotEmpty()) lines += "Address: " + parts.joinToString(", ")
        }
        value("BDAY")?.let { lines += "Birthday: " + dateOnly(it) }
        value("NOTE")?.let { lines += "Note: $it" }
      }
    }
    return lines
  }

  private const val MAX_GUESTS = 10

  private class Time(val date: String, val clock: String?, val zone: String?) {
    fun joined(): String = listOfNotNull(date, clock).joinToString(" ") +
      (zone?.let { if (it == "UTC") " UTC" else " ($it)" } ?: if (clock == null) " (all day)" else "")
  }

  private fun time(f: Field): Time? {
    val m = Regex("^(\\d{4})(\\d{2})(\\d{2})(?:T(\\d{2})(\\d{2})\\d{0,2}(Z)?)?$").find(f.value.trim()) ?: return null
    val g = m.groupValues
    val date = "${g[1]}-${g[2]}-${g[3]}"
    val clock = if (g[4].isNotEmpty()) "${g[4]}:${g[5]}" else null
    val zone = when {
      g[6].isNotEmpty() -> "UTC"
      clock != null -> f.params["TZID"]?.trim('"')
      else -> null
    }
    return Time(date, clock, zone)
  }

  private fun span(start: Time, end: Time?): String {
    if (end == null) return start.joined()
    if (start.clock == null) {
      // An all-day event's end date is the day after it ends.
      val last = runCatching { java.time.LocalDate.parse(end.date).minusDays(1).toString() }.getOrNull()
      return if (last == null || last <= start.date) "${start.date} (all day)" else "${start.date} to $last (all day)"
    }
    return if (end.date == start.date && end.zone == start.zone) {
      start.joined().replace("${start.date} ${start.clock}", "${start.date} ${start.clock} to ${end.clock}")
    } else {
      start.joined() + " to " + end.joined()
    }
  }

  private fun person(f: Field): String {
    val mail = f.value.trim().removePrefix("mailto:").removePrefix("MAILTO:")
    val name = f.params["CN"]?.trim('"')?.takeIf { it.isNotBlank() }
    return if (name != null && !name.equals(mail, true)) "$name <$mail>" else mail
  }

  private fun repeats(rule: String): String {
    val parts = rule.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] } }.toMap()
    val freq = when (parts["FREQ"]?.uppercase()) {
      "DAILY" -> "daily"; "WEEKLY" -> "weekly"; "MONTHLY" -> "monthly"; "YEARLY" -> "yearly"
      else -> return rule
    }
    val every = parts["INTERVAL"]?.toIntOrNull()?.takeIf { it > 1 }?.let { n ->
      "every $n " + mapOf("daily" to "days", "weekly" to "weeks", "monthly" to "months", "yearly" to "years")[freq]
    } ?: freq
    val days = parts["BYDAY"]?.split(',')?.mapNotNull { DAYS[it.takeLast(2).uppercase()] }?.takeIf { it.isNotEmpty() }
    val until = parts["UNTIL"]?.let { dateOnly(it.take(8)) }
    val count = parts["COUNT"]
    return every + (days?.let { " on " + it.joinToString(", ") } ?: "") +
      (until?.let { " until $it" } ?: "") + (count?.let { ", $it times" } ?: "")
  }

  private val DAYS = mapOf("MO" to "Monday", "TU" to "Tuesday", "WE" to "Wednesday", "TH" to "Thursday",
    "FR" to "Friday", "SA" to "Saturday", "SU" to "Sunday")

  private fun dateOnly(s: String): String {
    val d = s.trim().replace("-", "")
    return if (Regex("^\\d{8}").containsMatchIn(d)) "${d.substring(0, 4)}-${d.substring(4, 6)}-${d.substring(6, 8)}" else s.trim()
  }

  private fun label(f: Field): String {
    val type = (f.params["TYPE"] ?: return "").split(',').map { it.trim('"').lowercase() }
      .firstOrNull { it in setOf("home", "work", "cell", "mobile") } ?: return ""
    return " (" + (if (type == "cell") "mobile" else type) + ")"
  }

  /** Unfolds continued lines and splits each into its name, parameters and value. */
  private fun fields(text: String): List<Field> {
    val lines = mutableListOf<String>()
    for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
      if ((raw.startsWith(" ") || raw.startsWith("\t")) && lines.isNotEmpty()) {
        lines[lines.size - 1] = lines.last() + raw.substring(1)
      } else if (raw.isNotBlank()) {
        lines += raw
      }
    }
    return lines.mapNotNull { line ->
      val colon = colonIndex(line).takeIf { it > 0 } ?: return@mapNotNull null
      val head = line.substring(0, colon).split(';')
      val name = head[0].substringAfter('.').uppercase()
      val params = head.drop(1).mapNotNull { p ->
        p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] }
      }.toMap()
      Field(name, params, line.substring(colon + 1))
    }
  }

  /** The colon that ends the name and parameters, skipping colons inside quoted parameters. */
  private fun colonIndex(line: String): Int {
    var quoted = false
    for ((i, c) in line.withIndex()) {
      if (c == '"') quoted = !quoted
      if (c == ':' && !quoted) return i
    }
    return -1
  }

  private fun unescape(s: String): String =
    s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")
}
