package com.offlineai.assistant

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Writes every regular expression the app keeps in a field to build/regex-patterns.tsv.
 *
 * Phones compile regular expressions with ICU, which turns away a few patterns that Java accepts,
 * like a "?" after "\b". One such pattern stopped every answer on the phone in December 2026, while
 * these tests passed. The build then checks the file with ICU (tools/icu-regex-check.py).
 */
class RegexPatternsTest {
  @Test
  fun writesEveryPatternForTheIcuCheck() {
    // The app's own classes, not this test's: they sit in their own folder or jar.
    val home = File(com.offlineai.assistant.llm.WorkedOut::class.java.protectionDomain!!.codeSource.location.toURI())
    val names =
      if (home.isDirectory) {
        val root = File(home, "com/offlineai/assistant")
        root.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }
          .map { "com.offlineai.assistant." + it.relativeTo(root).path.removeSuffix(".class").replace(File.separatorChar, '.') }.toList()
      } else {
        java.util.zip.ZipFile(home).use { zip ->
          zip.entries().asSequence().map { it.name }
            .filter { it.startsWith("com/offlineai/assistant/") && it.endsWith(".class") }
            .map { it.removeSuffix(".class").replace('/', '.') }.toList()
        }
      }
    val out = StringBuilder()
    val seen = HashSet<String>()
    fun add(where: String, value: Any?, depth: Int = 0) {
      if (depth > 3) return
      when (value) {
        is Regex -> add(where, value.toPattern(), depth)
        is java.util.regex.Pattern -> {
          val key = value.pattern() + "\u0000" + value.flags()
          if (seen.add(key)) {
            val text = value.pattern().replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t")
            out.append(where).append('\t').append(value.flags()).append('\t').append(text).append('\n')
          }
        }
        is Iterable<*> -> value.forEachIndexed { i, x -> add("$where[$i]", x, depth + 1) }
        is Array<*> -> value.forEachIndexed { i, x -> add("$where[$i]", x, depth + 1) }
        is Map<*, *> -> value.entries.forEachIndexed { i, e -> add("$where{$i}", e.key, depth + 1); add("$where{$i}", e.value, depth + 1) }
        is Pair<*, *> -> { add("$where.first", value.first, depth + 1); add("$where.second", value.second, depth + 1) }
        is Triple<*, *, *> -> { add("$where.first", value.first, depth + 1); add("$where.second", value.second, depth + 1); add("$where.third", value.third, depth + 1) }
      }
    }
    names.forEach { name ->
      val c = runCatching { Class.forName(name, true, javaClass.classLoader) }.getOrNull() ?: return@forEach
      val instance = runCatching { c.getDeclaredField("INSTANCE").get(null) }.getOrNull()
      // Some classes need Android to load their fields; those keep no calculator patterns.
      val fields = runCatching { c.declaredFields }.getOrNull() ?: return@forEach
      for (field in fields) {
        runCatching {
          field.isAccessible = true
          val isStatic = java.lang.reflect.Modifier.isStatic(field.modifiers)
          val value = if (isStatic) field.get(null) else if (instance != null) field.get(instance) else null
          add(c.simpleName + "." + field.name, value)
        }
      }
    }
    val file = File("build/regex-patterns.tsv")
    file.absoluteFile.parentFile!!.mkdirs()
    file.writeText(out.toString())
    // The calculator alone keeps hundreds, so a small count means the search above broke.
    assertTrue("Found only ${seen.size} patterns in ${names.size} classes at $home", seen.size > 500)
  }
}
