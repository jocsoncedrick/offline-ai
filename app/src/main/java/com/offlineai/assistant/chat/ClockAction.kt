package com.offlineai.assistant.chat

import android.content.Intent
import android.provider.AlarmClock
import java.util.Locale
import org.json.JSONObject

/**
 * A timer or an alarm the AI suggested. It is shown under the answer as a button that opens the
 * phone's clock app with the details filled in, where the person starts or saves it. Nothing is
 * set by itself.
 *
 * A timer has [seconds]; an alarm has [hour] and [minute] on a 24-hour clock.
 */
data class ClockAction(
  val kind: String,
  val label: String = "",
  val seconds: Int = 0,
  val hour: Int = 0,
  val minute: Int = 0,
) {
  val isTimer: Boolean get() = kind == TIMER

  /** "10:30" for an alarm, or a length such as "1:30:00" or "5:00" for a timer, in Western digits. */
  fun timeText(): String =
    if (isTimer) {
      val h = seconds / 3600
      val m = seconds % 3600 / 60
      val s = seconds % 60
      if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
      else String.format(Locale.ROOT, "%d:%02d", m, s)
    } else String.format(Locale.ROOT, "%02d:%02d", hour, minute)

  /** Opens the phone's clock app on this timer or alarm, showing it so the person can check it. */
  fun intent(): Intent =
    if (isTimer)
      Intent(AlarmClock.ACTION_SET_TIMER).apply {
        putExtra(AlarmClock.EXTRA_LENGTH, seconds)
        if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
      }
    else
      Intent(AlarmClock.ACTION_SET_ALARM).apply {
        putExtra(AlarmClock.EXTRA_HOUR, hour)
        putExtra(AlarmClock.EXTRA_MINUTES, minute)
        if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
      }

  fun toJson(): JSONObject =
    JSONObject().apply {
      put("kind", kind)
      if (label.isNotBlank()) put("label", label)
      if (isTimer) put("seconds", seconds) else put("time", timeText())
    }

  companion object {
    const val TIMER = "timer"
    const val ALARM = "alarm"
    const val NAME = "set_timer_or_alarm"

    /** The most buttons one answer can offer. */
    const val MAX_PER_ANSWER = 3

    /** The longest timer the clock app takes: 24 hours. */
    const val MAX_SECONDS = 24 * 3600

    private val TIME = Regex("""(\d{1,2})[:.](\d{2})""")

    fun fromJson(o: JSONObject): ClockAction? =
      parse(o.optString("kind"), o.optString("label"), o.optInt("seconds", 0), o.optString("time"))

    /**
     * A timer or alarm from what the AI asked for, or null when it makes no sense: a timer needs
     * between 1 second and 24 hours, an alarm a real time written HH:MM.
     */
    fun parse(kind: String, label: String = "", seconds: Int = 0, time: String = ""): ClockAction? {
      val name = label.trim().take(60)
      return when (kind.trim().lowercase(Locale.ROOT)) {
        TIMER -> if (seconds in 1..MAX_SECONDS) ClockAction(TIMER, name, seconds = seconds) else null
        ALARM -> {
          val m = TIME.matchEntire(time.trim()) ?: return null
          val h = m.groupValues[1].toInt()
          val min = m.groupValues[2].toInt()
          if (h > 23 || min > 59) null else ClockAction(ALARM, name, hour = h, minute = min)
        }
        else -> null
      }
    }

    /** Reads the AI's request, keeps it with [onProposed], and says what happened. */
    fun handle(paramsJsonString: String, onProposed: (ClockAction) -> Boolean): String {
      val o =
        try {
          JSONObject(paramsJsonString)
        } catch (e: Exception) {
          JSONObject()
        }
      val minutes = o.optDouble("minutes", 0.0)
      val seconds = o.optInt("seconds", 0) + (if (minutes.isNaN()) 0 else (minutes * 60).toInt())
      val action =
        parse(o.optString("kind"), o.optString("label"), seconds, o.optString("time"))
          ?: return JSONObject()
            .put("error", "For a timer give kind 'timer' and minutes; for an alarm give kind 'alarm' and time HH:MM")
            .toString()
      if (!onProposed(action)) {
        return JSONObject().put("error", "No more buttons can be offered in this answer").toString()
      }
      return JSONObject()
        .put(
          "result",
          "A button for this is now shown under your answer. It is not set yet: the person taps the " +
            "button, and the clock app opens for them to start or save it.",
        )
        .toString()
    }

    val DESCRIPTION =
      """
      {
        "name": "set_timer_or_alarm",
        "description": "Shows a button under the answer that opens the phone's clock app with a timer or an alarm filled in, for the person to start or save. Call it once for each timer or alarm the person asks for.",
        "parameters": {
          "type": "object",
          "properties": {
            "kind": { "type": "string", "enum": ["timer", "alarm"], "description": "'timer' to count down a length of time, 'alarm' to ring at a time of day." },
            "minutes": { "type": "number", "description": "For a timer: how many minutes it runs, such as 10 or 0.5." },
            "time": { "type": "string", "description": "For an alarm: the time of day, written HH:MM in 24-hour time, such as 06:30." },
            "label": { "type": "string", "description": "A short name, such as 'Eggs' or 'Gym', if useful." }
          },
          "required": ["kind"]
        }
      }
      """
        .trimIndent()

    private val WANTED =
      Regex(
        "(?i)\\b(timer|alarm|wake me|countdown|count down)" +
          "|منبه|منبّه|المنبه|مؤقت|المؤقت|أيقظني|ايقظني|صحيني|عداد"
      )

    /** Whether a message asks for a timer or an alarm, so the AI is offered the tool. */
    fun wanted(text: String): Boolean = WANTED.containsMatchIn(text)
  }
}
