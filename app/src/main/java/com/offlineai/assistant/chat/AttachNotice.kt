package com.offlineai.assistant.chat

import android.content.res.Resources
import com.offlineai.assistant.R
import java.util.Locale

/** What to tell the person after they pick several files at once. */
object AttachNotice {
  /**
   * [problems] are the messages for files that could not be read, [skipped] the number of
   * picked files left out because only [max] fit. Null when everything was attached.
   */
  fun forBatch(res: Resources, problems: List<String>, skipped: Int, max: Int): String? {
    val parts = mutableListOf<String>()
    when (problems.size) {
      0 -> {}
      1 -> parts.add(problems[0])
      else -> {
        parts.add(res.getString(R.string.attach_some_failed, problems.size.toString()))
        parts.add(problems[0])
      }
    }
    if (skipped == 1) parts.add(res.getString(R.string.attach_one_left_out, max.toString()))
    if (skipped > 1) {
      parts.add(res.getString(R.string.attach_many_left_out, skipped.toString(), max.toString()))
    }
    return parts.joinToString(" ").ifEmpty { null }
  }

  /** Told when a file was too long and only its first [keptChars] characters were kept. */
  fun partRead(res: Resources, name: String, keptChars: Int): String {
    val words = (keptChars / 6 / 1000).coerceAtLeast(1) * 1000
    return res.getString(R.string.attach_part_read, name, String.format(Locale.ROOT, "%,d", words))
  }

  /**
   * Whether text from a reader that stops near [max] characters was cut there. The readers stop
   * at the end of a line, so a little under the limit still counts.
   */
  fun reachedLimit(length: Int, max: Int) = length >= max - 2_000
}
