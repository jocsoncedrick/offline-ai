package com.offlineai.assistant.llm

/**
 * Reads an Arabic question about changing one unit into another, such as "كم كيلومتر في 5 أميال؟",
 * "حوّل 70 كيلو إلى رطل" or "كم 30 درجة مئوية بالفهرنهايت؟", as the English the calculator knows
 * ("5 miles to km"). On its own the small model said it couldn't convert these.
 */
internal object ArabicUnits {
  private enum class Kind { LENGTH, AREA, MASS, VOLUME, SPEED, TEMPERATURE, DATA, POWER, PRESSURE }

  /** A unit's Arabic [names], longest first, and the word the calculator uses for it. */
  private class Name(val kind: Kind, val english: String, vararg val names: String)

  private val NAMES =
    listOf(
      Name(Kind.SPEED, "km/h", "كيلومتر في الساعة", "كيلو متر في الساعة", "كيلو في الساعة", "كيلومتر بالساعة", "كيلو بالساعة", "كم في الساعة", "كم/ساعة", "كم/س"),
      Name(Kind.SPEED, "mph", "ميل في الساعة", "أميال في الساعة", "ميل بالساعة", "ميل/ساعة"),
      Name(Kind.AREA, "sqm", "أمتار مربعة", "متر مربع", "مترا مربعا", "م2", "م²"),
      Name(Kind.AREA, "sqft", "أقدام مربعة", "قدم مربعة", "قدم مربع", "قدما مربعا", "قدم2"),
      Name(Kind.AREA, "acres", "فدان", "فدانا", "أفدنة"),
      Name(Kind.AREA, "hectares", "هكتار", "هكتارا", "هكتارات"),
      Name(Kind.LENGTH, "km", "كيلومترات", "كيلو مترات", "كيلومترا", "كيلومتر", "كيلو متر", "كم"),
      Name(Kind.LENGTH, "cm", "سنتيمترات", "سنتيمترا", "سنتيمتر", "سنتمتر", "سانتيمتر", "سنتي", "سم"),
      Name(Kind.LENGTH, "mm", "ملليمترات", "ملليمتر", "مليمترات", "مليمتر", "ميليمتر", "ملم", "مم"),
      Name(Kind.LENGTH, "m", "أمتار", "مترا", "متر"),
      Name(Kind.LENGTH, "miles", "أميال", "ميلا", "ميل"),
      Name(Kind.LENGTH, "feet", "أقدام", "قدما", "قدم"),
      Name(Kind.LENGTH, "inches", "بوصات", "بوصة", "إنشات", "إنش", "انشات", "انش"),
      Name(Kind.LENGTH, "yards", "ياردات", "ياردة"),
      Name(Kind.MASS, "kg", "كيلوغرامات", "كيلوغرام", "كيلوجرامات", "كيلوجرام", "كيلو غرام", "كيلو جرام", "كجم", "كغم", "كغ"),
      Name(Kind.MASS, "grams", "غرامات", "غراما", "غرام", "جرامات", "جراما", "جرام", "غم", "جم"),
      Name(Kind.MASS, "pounds", "أرطال", "رطلا", "رطل", "باوندات", "باوند", "باون"),
      Name(Kind.MASS, "ounces", "أونصات", "أونصة", "أوقيات", "أوقية"),
      Name(Kind.MASS, "tonnes", "أطنان", "طنا", "طن"),
      Name(Kind.VOLUME, "ml", "ملليلترات", "ملليلتر", "مليلترات", "مليلتر", "ميليلتر", "ملي", "مل"),
      Name(Kind.VOLUME, "litres", "لترات", "ليترات", "لترا", "لتر", "ليتر"),
      Name(Kind.VOLUME, "gallons", "جالونات", "جالونا", "جالون", "غالونات", "غالون"),
      Name(Kind.VOLUME, "cups", "أكواب", "كوبا", "كوب"),
      Name(Kind.VOLUME, "tablespoons", "ملاعق كبيرة", "ملعقة كبيرة", "ملعقة طعام"),
      Name(Kind.VOLUME, "teaspoons", "ملاعق صغيرة", "ملعقة صغيرة", "ملعقة شاي"),
      Name(Kind.TEMPERATURE, "C", "درجة مئوية", "درجات مئوية", "مئوية", "مئوي", "سيلسيوس", "سلسيوس", "سيليزية"),
      Name(Kind.TEMPERATURE, "F", "درجة فهرنهايت", "درجات فهرنهايت", "فهرنهايت", "فهرنهايتية"),
      Name(Kind.DATA, "GB", "جيجابايت", "غيغابايت", "جيجا بايت", "جيجا", "غيغا"),
      Name(Kind.DATA, "MB", "ميجابايت", "ميغابايت", "ميجا بايت", "ميجا", "ميغا"),
      Name(Kind.DATA, "TB", "تيرابايت", "تيرا"),
      Name(Kind.POWER, "hp", "حصانا", "حصان", "أحصنة"),
      Name(Kind.POWER, "kW", "كيلوواط", "كيلو واط"),
      Name(Kind.PRESSURE, "bar", "بار"),
      Name(Kind.PRESSURE, "psi", "رطل لكل بوصة مربعة", "psi"),
    )

  /** "كيلو" on its own is a weight, unless the other unit is a length ("كم كيلو في 5 أميال"). */
  private val KILO = plain("كيلو")

  /** Every name as [plain] writes it, longest first so "كيلومتر في الساعة" isn't read as "كيلومتر". */
  private val BY_NAME: List<Pair<String, Name>> =
    NAMES.flatMap { n -> n.names.map { plain(it) to n } }.distinctBy { it.first }.sortedByDescending { it.first.length }

  private val UNIT = "(" + (BY_NAME.map { it.first } + KILO).sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")"
  private const val AMOUNT = "(\\d[\\d,]*(?:\\.\\d+)?)"
  private const val END = "(?![\\p{L}\\d])"

  /** "ال", "بال", "لل" and "ب" are joined to the word after them: "بالكيلومتر" is "in kilometres". */
  private const val JOINED = "(?:بال|بـال|لل|ال|بـ|ب|ل)?"
  private const val ASK = "(?:^|\\s)(?:كم|كام|قديش)\\s+"
  private const val SAME_AS = "(?:يساوي|تساوي|يعادل|تعادل|هو|هي|يعني)"

  /** "how many [to] in [amount] [from]". */
  private val TO_FIRST =
    Regex("$ASK(?:عدد\\s+)?$JOINED$UNIT$END\\s*(?:(?:$SAME_AS|في|ب|بـ)\\s*(?:$AMOUNT|ال)?|$AMOUNT)\\s*$UNIT$END(?:\\s+(?:واحد|واحده))?")

  /** "convert [amount] [from] to [to]", "how much is [amount] [from] in [to]" and "[amount] [from] in [to]". */
  private val FROM_FIRST =
    Regex("(?<![\\d.,])$AMOUNT\\s*(?:درجه\\s+)?$UNIT$END\\s*,?\\s*(?:(?:$SAME_AS|كم|كام)\\s+){0,2}(?:(?:الي|ل|لـ|في|ب|بـ)\\s+)?$JOINED$UNIT$END")

  private val FEET_AND_INCHES = Regex("قدم\\s*و\\s*(?:ال|بال)?(?:انش|بوصه)")

  /** [question] as "[amount] [from] to [to]", or null when it asks for something else. */
  fun toEnglish(question: String): String? {
    val q = plain(Calculator.westernDigits(question).replace('٫', '.').replace('٬', ','))
    // More to it than one amount ("5 miles in 40 minutes, what is that in km an hour"): left alone.
    if (Regex("\\d[\\d,.]*").findAll(q).count() > 1) return null
    // A height asked for in feet and inches has its own answer ("5 ft 10.9 in").
    if (FEET_AND_INCHES.containsMatchIn(q)) return null
    TO_FIRST.find(q)?.let { m ->
      val (to, amount, bare, from) = m.destructured
      return conversion(amount.ifEmpty { bare }.ifEmpty { "1" }, from, to)
    }
    FROM_FIRST.find(q)?.let { m ->
      val (amount, from, to) = m.destructured
      return conversion(amount, from, to)
    }
    return null
  }

  private fun conversion(amount: String, fromName: String, toName: String): String? {
    val from = unit(fromName, other = toName) ?: return null
    val to = unit(toName, other = fromName) ?: return null
    if (from.first != to.first || from.second == to.second) return null
    // A person's height: "5 ft 10.9 in" says more than "5.9055 feet".
    if (from.second == "cm" && to.second == "feet" && amount.toDoubleOrNull()?.let { it in 100.0..250.0 } == true) {
      return "$amount cm in feet and inches"
    }
    return "${amount.replace(",", "")} ${from.second} to ${to.second}"
  }

  private fun unit(name: String, other: String): Pair<Kind, String>? {
    if (name == KILO) {
      val kind = BY_NAME.firstOrNull { it.first == other }?.second?.kind
      return if (kind == Kind.LENGTH) Kind.LENGTH to "km" else Kind.MASS to "kg"
    }
    return BY_NAME.firstOrNull { it.first == name }?.second?.let { it.kind to it.english }
  }

  /** Without vowel marks, and with the spellings of alef, yeh and teh marbuta made the same. */
  private fun plain(text: String): String =
    text
      .replace(Regex("[\u064B-\u0652\u0640\u0670]"), "")
      .replace(Regex("[أإآ]"), "ا")
      .replace('ى', 'ي')
      .replace('ة', 'ه')
      .replace('،', ',')
      .replace(Regex("\\s+"), " ")
      .trim()
}
