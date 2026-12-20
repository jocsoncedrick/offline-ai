package com.offlineai.assistant.chat

import java.io.File
import java.util.Locale

/** How much room the saved chats, with their photos and files, take on the phone. */
object ChatStorage {
  private const val KB = 1024L
  private const val MB = KB * 1024
  private const val GB = MB * 1024

  /** The total size of the files directly inside [dirs]. Folders that don't exist count as 0. */
  fun bytesIn(vararg dirs: File): Long =
    dirs.sumOf { d -> d.listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() } }

  /** A size in words a person reads easily, such as "820 KB", "3.4 MB" or "18 MB". */
  fun size(bytes: Long): String =
    when {
      bytes < MB -> "${maxOf(if (bytes > 0) 1 else 0, ((bytes + KB / 2) / KB).toInt())} KB"
      bytes < 10 * MB -> String.format(Locale.US, "%.1f MB", bytes.toDouble() / MB)
      bytes < GB -> "${(bytes + MB / 2) / MB} MB"
      else -> String.format(Locale.US, "%.1f GB", bytes.toDouble() / GB)
    }

  /** One line for the settings screen. */
  fun describe(chats: Int, bytes: Long): String =
    when (chats) {
      0 -> "No chats are saved on this phone."
      1 -> "1 chat is saved on this phone, using ${size(bytes)}."
      else -> "$chats chats are saved on this phone, using ${size(bytes)}."
    }
}
