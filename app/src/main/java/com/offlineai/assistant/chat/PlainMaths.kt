package com.offlineai.assistant.chat

/**
 * Turns maths written in LaTeX into plain characters. The model is asked for plain text, but it
 * slips now and then, and the chat would show "\frac{3}{4} \times 100" as it stands.
 *
 * Only text that really is LaTeX is changed: code is left alone, and so is a dollar sign that is
 * just money.
 */
object PlainMaths {
  private val CODE = Regex("(?s)```.*?(?:```|$)|`[^`\n]*`")

  /** Whether [question] is about LaTeX itself, whose answer should stay as it is. */
  fun wantsLatex(question: String): Boolean = Regex("(?i)\\b(?:la|ka)?tex\\b|mathjax").containsMatchIn(question)

  fun tidy(answer: String): String {
    if ('\\' !in answer && '$' !in answer) return answer
    val out = StringBuilder()
    var at = 0
    for (code in CODE.findAll(answer)) {
      out.append(tidyText(answer.substring(at, code.range.first))).append(code.value)
      at = code.range.last + 1
    }
    return out.append(tidyText(answer.substring(at))).toString()
  }

  /** Dollar signs around something that holds a command, a power or an equation. */
  private val DOLLARS = Regex("(?s)\\$\\$(.+?)\\$\\$|\\$(?=\\S)([^$\n]*[\\\\^=_][^$\n]*)(?<=\\S)\\$(?!\\d)")
  private val BRACKETS = Regex("(?s)\\\\\\((.+?)\\\\\\)|\\\\\\[(.+?)\\\\\\]")

  private fun tidyText(text: String): String {
    var t = text
    t = BRACKETS.replace(t) { m -> plain(m.groupValues[1] + m.groupValues[2]).trim() }
    t = DOLLARS.replace(t) { m -> plain(m.groupValues[1] + m.groupValues[2]).trim() }
    // Commands that were written without any signs around them.
    return if (KNOWN.containsMatchIn(t)) plain(t, powers = false) else t
  }

  private val SYMBOLS =
    mapOf(
      "times" to "×", "cdot" to "·", "div" to "÷", "pm" to "±", "mp" to "∓",
      "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠",
      "approx" to "≈", "sim" to "~", "equiv" to "≡", "infty" to "∞", "degree" to "°", "circ" to "°",
      "rightarrow" to "→", "to" to "→", "Rightarrow" to "⇒", "implies" to "⇒", "therefore" to "∴",
      "pi" to "π", "alpha" to "α", "beta" to "β", "gamma" to "γ", "theta" to "θ", "lambda" to "λ",
      "mu" to "μ", "sigma" to "σ", "omega" to "ω", "Omega" to "Ω", "phi" to "φ", "rho" to "ρ",
      "Delta" to "Δ", "delta" to "δ", "sum" to "Σ", "int" to "∫",
      "ldots" to "…", "cdots" to "…", "dots" to "…",
      "sin" to "sin", "cos" to "cos", "tan" to "tan", "log" to "log", "ln" to "ln",
      "quad" to " ", "qquad" to " ", "left" to "", "right" to "", "displaystyle" to "",
    )
  private const val INNER = "\\{((?:[^{}]|\\{[^{}]*\\})*)\\}"
  private val WORDS = Regex("\\\\(?:text|textbf|textit|mathrm|mathbf|mathit|operatorname|boxed|mbox)\\s*$INNER")
  private val FRACTION = Regex("\\\\[dt]?frac\\s*$INNER\\s*$INNER")
  private val ROOT = Regex("\\\\sqrt\\s*$INNER")
  private val SYMBOL = Regex("\\\\(${SYMBOLS.keys.sortedByDescending { it.length }.joinToString("|")})(?![a-zA-Z])")
  private val KNOWN =
    Regex("\\\\(?:[dt]?frac|sqrt|text|textbf|mathrm|mathbf|boxed)\\s*\\{|\\\\(?:times|cdot|div|pm|leq?|geq?|neq?|approx|degree|circ|rightarrow|pi)(?![a-zA-Z])")

  private fun plain(text: String, powers: Boolean = true): String {
    var t = text
    // From the inside out: a fraction can hold a root, and a root a fraction.
    for (round in 1..5) {
      val before = t
      t = WORDS.replace(t) { it.groupValues[1] }
      t = ROOT.replace(t) { m -> "√" + grouped(m.groupValues[1]) }
      t = FRACTION.replace(t) { m -> grouped(m.groupValues[1]) + "/" + grouped(m.groupValues[2]) }
      if (t == before) break
    }
    // "30^\circ" is 30 degrees.
    t = t.replace(Regex("\\^\\s*(?:\\{\\s*)?\\\\(?:circ|degree)(?![a-zA-Z])(?:\\s*\\})?"), "°")
    t = SYMBOL.replace(t) { SYMBOLS.getValue(it.groupValues[1]) }
    if (powers) {
      t = Regex("\\^(?:\\{(-?\\d+)\\}|(\\d))").replace(t) { m -> raised(m.groupValues[1] + m.groupValues[2]) }
      t = Regex("([\\^_])\\{([^{}]*)\\}").replace(t) { m -> m.groupValues[1] + grouped(m.groupValues[2]) }
    }
    t = t.replace("{,}", ",")
    // A backslash before a sign only says that the sign is meant: "\%" and "\$".
    t = t.replace(Regex("\\\\([%$&#_{}])"), "$1").replace(Regex("\\\\[,;:! ]"), " ")
    // Two spaces at the end of a line are a line break, so only those inside a line go.
    return t.replace(Regex("(?<=\\S) {2,}(?=\\S)"), " ")
  }

  private val SIMPLE = Regex("[\\p{L}\\d.,%√πθ°]+")

  /** Brackets around a part that would otherwise read differently: (a + b)/c. */
  private fun grouped(part: String): String = part.trim().let { if (it.isEmpty() || SIMPLE.matches(it)) it else "($it)" }

  private fun raised(digits: String): String =
    digits.map { if (it == '-') '⁻' else "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")
}
