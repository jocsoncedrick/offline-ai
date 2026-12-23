package com.offlineai.assistant.web

/**
 * Decides whether a question needs up-to-date information from the web, and which kind:
 * weather, a currency rate, or anything else that changes (news, prices, results).
 */
object WebIntent {
  private val WEATHER =
    Regex(
      "\\b(weather|forecast|rain|rains|raining|rainy|humid|humidity|snow|snowing|storms?|" +
        "thunderstorms?|windy|sunny|cloudy|heat ?waves?|umbrella|" +
        "temperatures? (in|at|outside|today|tonight|tomorrow|now|this)|" +
        "how (hot|cold|warm) (is it|will it be|is it going to be))\\b"
    )
  private val NEWS =
    Regex(
      "\\b(news|headlines?|breaking|current events|" +
        "happening (now|today|right now|in the world)|going on in the world|" +
        "what('s| is| has)? (just )?happened (today|yesterday|last night|this week|recently|lately)|" +
        "what('s| is) going on (in|with|today|now|right now))\\b"
    )
  /** Words that mean the answer changes over time and a book cannot have it. */
  private val FRESH =
    Regex(
      "\\b(latest|newest|right now|at the moment|currently|recent|recently|upcoming|" +
        "prices?|priced|stock price|share price|scores?|live score|" +
        "(election|match|game|race|exam) results?|won|winners?|elections?|fixtures?|" +
        "standings|open now|release date|released|launched|still alive|" +
        "exchange rates?|(prayer|flight|train|bus|match|game) (times|timings|schedule)|" +
        "next (game|games|match|matches|fixture|fixtures)|play(s|ing)? next|" +
        "(nba|nfl|mlb|nhl|mls|wnba|premier league|la liga|team|season|game|match) schedule|" +
        "schedule (for|of) the|" +
        "traffic (in|on|at|near|now|today)|" +
        "current (president|prime minister|ceo|leader|king|queen|ruler|champion|record|" +
        "price|rate|events|situation|status)|" +
        "how much (does|do|is|are|did) .{1,60}\\b(cost|costs))\\b"
    )
  /** "Today" and "tomorrow" alone prove nothing ("what should I cook tonight?"). */
  private val TIME_BOUND =
    Regex("\\b(today|today's|tonight|tomorrow|yesterday|this (week|weekend|month|year))\\b")
  private val TIME_NOUN =
    Regex(
      "\\b(events?|happening|things to do|open|opening|hours|schedule|showtimes?|movies?|" +
        "concerts?|flights?|traffic|scores?|results?|fixtures?|matches|games?|prices?|rates?|" +
        "prayer|timings?|times)\\b"
    )
  private val RECENT_YEAR = Regex("\\b20(2[5-9]|[3-9][0-9])\\b")
  /** The model knows the date and time already: no need to search for them. */
  private val DATE_ONLY =
    Regex("^\\W*(what|what's|whats)( is)? (the )?(day|date|time)( is it)?( today| now)?\\W*$")
  /** With one currency named, only a question about its value or rate counts. */
  private val RATE_WORDS = Regex("\\b(rate|rates|exchange|convert|conversion|worth|value of)\\b")

  /** Jobs to do with the person's own words (writing, translating, maths) are never looked up. */
  private val TASK =
    Regex(
      "^\\W*(please\\s+)?((can|could|would|will) you\\s+(please\\s+)?|help me\\s+|" +
        "i need you to\\s+|i want you to\\s+|i'd like you to\\s+|i need to\\s+|i want to\\s+)?" +
        "(write|draft|compose|rewrite|rephrase|reword|translate|summari[sz]e|proofread|correct|" +
        "fix|edit|improve|shorten|expand|reply|respond|polish|make|create|generate|explain|" +
        "describe|solve|calculate|brainstorm|suggest|plan|outline|review)\\b"
    )
  private val QUESTION_START =
    Regex(
      "^\\W*(please\\s+)?(what|what's|whats|who|who's|whom|whose|when|where|where's|which|why|how|" +
        "is|are|was|were|will|would|does|do|did|can|could|should|has|have|had|any|tell me|" +
        "show me|give me|find|search|look up|check|get me|list|i want to know|i'd like to know)\\b"
    )
  /** Someone telling about themselves ("my flight is tomorrow") is not asking for anything. */
  private val ABOUT_ME = Regex("^\\W*(i|i'm|i've|i'll|i'd|my|we|our|me|let's)\\b")

  /** A short message of keywords, such as "dubai weather tomorrow" or "bitcoin price". */
  private const val MAX_KEYWORD_WORDS = 8

  /** Longer messages are pasted text to work on, not questions to look up. */
  private const val MAX_QUESTION_CHARS = 400

  /**
   * An Arabic word, with the little words that join onto the front of it in Arabic ("and",
   * "with", "for", "the"), so "والطقس" counts as "طقس". Java's \b does not work with Arabic
   * letters, so the edges of the word are checked by hand.
   */
  private fun arabicWords(vararg words: String) =
    Regex("(?<!\\p{L})(?:[وبلفك]?(?:ال|لل)?)(?:" + words.joinToString("|") + ")(?!\\p{L})")

  private val ARABIC_WEATHER =
    arabicWords(
      "طقس", "جو", "حرارة", "درجة الحرارة", "درجات الحرارة", "أمطار", "امطار", "مطر", "ممطر",
      "رطوبة", "غبار", "عاصفة", "عواصف", "ضباب", "رياح", "توقعات الطقس",
    )
  private val ARABIC_NEWS = arabicWords("أخبار", "اخبار", "خبر", "عاجل", "مستجدات")
  private val ARABIC_FRESH =
    arabicWords(
      "سعر", "أسعار", "اسعار", "نتيجة", "نتائج", "أحدث", "احدث", "حاليا", "حالياً",
      "مواقيت الصلاة", "أوقات الصلاة", "اوقات الصلاة", "موعد مباراة", "سعر الصرف",
    )
  private val ARABIC_RATE = arabicWords("سعر", "صرف", "تحويل", "يساوي", "كم")
  /** Arabic for write, translate, summarise, correct, explain, calculate and the like. */
  private val ARABIC_TASK =
    Regex(
      "^[\\s\\p{P}]*(من فضلك\\s+|لو سمحت\\s+|ممكن\\s+|أريد(ك)? أن\\s+|اريد(ك)? ان\\s+)?" +
        "(اكتب|أكتب|ترجم|لخص|لخّص|صحح|صحّح|اشرح|حسّن|حسن|أعد صياغة|اعد صياغة|احسب|ساعدني|" +
        "رتب|نظم|اقترح|اعمل|سو)(?!\\p{L})"
    )
  private val ARABIC_QUESTION_START =
    Regex(
      "^[\\s\\p{P}]*[وف]?(ما|ماذا|كم|كيف|هل|متى|أين|اين|من|شو|وش|ايش|إيش|أي|اي|قل لي|اعطني|أعطني|ابحث|" +
        "ابحث عن|شنو|شلون|ليش|لماذا)(?!\\p{L})"
    )

  private val ABOUT_THE_WEB =
    Regex(
      "\\b(internet|web|online|google|browse|browsing)\\b|" +
        "\\bsearch(es|ing)? (for me|the)\\b|\\b(can|do) you search\\b|" +
        "الإنترنت|الانترنت|إنترنت|انترنت"
    )

  /** Whether a message is about the internet itself, such as "can you search the web?". */
  fun asksAboutTheWeb(text: String): Boolean = ABOUT_THE_WEB.containsMatchIn(text.lowercase())

  fun classify(text: String): WebNeed {
    val t = text.lowercase().trim()
    if (t.length > MAX_QUESTION_CHARS || DATE_ONLY.matches(t)) return WebNeed.NONE
    // "Summarise the latest news" is a request for the news, not a job on the person's own text.
    val newsRequest = isNewsRequest(t)
    if ((!newsRequest && (TASK.containsMatchIn(t) || ARABIC_TASK.containsMatchIn(t))) ||
        (!newsRequest && !looksLikeLookup(t))) {
      return WebNeed.NONE
    }
    val codes = Currencies.find(t).map { it.second }.distinct()
    // "100 dollars in dirhams", "euro to peso", "what is the dollar worth".
    val rateWords = RATE_WORDS.containsMatchIn(t) || ARABIC_RATE.containsMatchIn(t)
    if (codes.size >= 2 || (codes.size == 1 && rateWords)) {
      return WebNeed.CURRENCY
    }
    if (WEATHER.containsMatchIn(t) || ARABIC_WEATHER.containsMatchIn(t)) return WebNeed.WEATHER
    if (NEWS.containsMatchIn(t) || ARABIC_NEWS.containsMatchIn(t)) return WebNeed.NEWS
    if (ARABIC_FRESH.containsMatchIn(t)) return WebNeed.GENERAL
    if (FRESH.containsMatchIn(t) || RECENT_YEAR.containsMatchIn(t)) return WebNeed.GENERAL
    if (TIME_BOUND.containsMatchIn(t) && TIME_NOUN.containsMatchIn(t)) return WebNeed.GENERAL
    // Official rules and fees (visas, fines, tolls) change, and a small model often gets the figure wrong.
    if (com.offlineai.assistant.chat.RulesQuestion.wanted(t)) return WebNeed.GENERAL
    return WebNeed.NONE
  }

  /** Words that show the person means text they already have, not the news of the day. */
  private val OWN_TEXT =
    Regex("\\b(article|pasted|text|following|below|above|attached|file|document|email|essay|story i)\\b")

  /** A short message that asks for the news with a task word, such as "summarise today's news". */
  private fun isNewsRequest(t: String): Boolean =
    NEWS.containsMatchIn(t) && t.split(Regex("\\s+")).size <= 15 && !OWN_TEXT.containsMatchIn(t) &&
      !ABOUT_ME.containsMatchIn(t)

  /** Whether a message asks for something to be found out, rather than telling or asking for a job. */
  private fun looksLikeLookup(t: String): Boolean {
    if (t.endsWith("?") || t.endsWith("؟") || QUESTION_START.containsMatchIn(t)) return true
    if (ARABIC_QUESTION_START.containsMatchIn(t)) return true
    if (ABOUT_ME.containsMatchIn(t)) return false
    return t.split(Regex("\\s+")).size <= MAX_KEYWORD_WORDS
  }

  private val NEWS_FILLER =
    setOf(
      "news", "latest", "newest", "today", "today's", "tonight", "this", "week", "weekend", "month",
      "year", "right", "now", "current", "events", "headlines", "headline", "breaking", "top",
      "recent", "recently", "what", "what's", "whats", "is", "are", "the", "a", "an", "any", "in",
      "on", "of", "about", "for", "from", "me", "tell", "give", "show", "please", "happening",
      "going", "world", "worldwide", "global", "around", "there", "anything", "new", "update",
      "updates", "summary", "brief", "briefing", "morning", "evening", "stories", "story", "can",
      "you", "do", "have", "i", "get", "see", "know", "read", "my", "and", "to", "with", "all",
      // Arabic: news, latest, today, what, about, in, the world.
      "أخبار", "اخبار", "الأخبار", "الاخبار", "خبر", "عاجل", "آخر", "اخر", "أحدث", "احدث",
      "اليوم", "ما", "هي", "هو", "شو", "ايش", "وش", "عن", "في", "العالم", "مستجدات", "ماذا",
      "يحدث", "الآن", "الان", "أعطني", "اعطني", "قل", "لي",
    )

  /**
   * What a news question is about, such as "economy", or null for plain "what's the news?",
   * which is answered with the big stories of the day.
   */
  fun newsTopic(text: String): String? {
    val words =
      text.lowercase().replace(Regex("[^\\p{L}\\p{N}'\\s-]"), " ").split(Regex("\\s+")).filter {
        it.isNotBlank() && it !in NEWS_FILLER
      }
    return words.joinToString(" ").ifEmpty { null }
  }

  private val FOLLOW_UP_START = Regex("^\\W*(and|also|what about|how about|same for|then)\\b")
  private val FOLLOW_UP_PLACE = Regex("^\\W*(in|for|at)\\b.*\\?\\s*$")
  private val FOLLOW_UP_TIME =
    Regex(
      "\\b(today|tonight|tomorrow|yesterday|now|weekend|week|morning|afternoon|evening|next|later|" +
        "monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b"
    )

  /**
   * A short reply that carries on from the last searched answer, such as "and tomorrow?" or
   * "what about Abu Dhabi". "Thanks!" and "explain that simpler" are not.
   */
  fun isShortFollowUp(text: String): Boolean {
    val t = text.lowercase().trim()
    val words = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty() || words.size > 6 || TASK.containsMatchIn(t)) return false
    if (ARABIC_TASK.containsMatchIn(t)) return false
    return FOLLOW_UP_START.containsMatchIn(t) ||
      FOLLOW_UP_PLACE.containsMatchIn(t) ||
      (t.endsWith("?") && FOLLOW_UP_TIME.containsMatchIn(t)) ||
      isArabicFollowUp(t)
  }

  private val ARABIC_FOLLOW_UP_START =
    Regex("^[\\s\\p{P}]*(وماذا عن|ماذا عن|وشو عن|شو عن|وش عن|طيب و|وكيف|وفي|وبكرة|وبكره|وغدا|واليوم)")
  private val ARABIC_FOLLOW_UP_TIME =
    arabicWords(
      "غدا", "بكرة", "بكره", "باكر", "اليوم", "الآن", "الان", "الحين", "الليلة", "الأسبوع",
      "الاسبوع", "الصباح", "المساء", "السبت", "الأحد", "الاحد", "الاثنين", "الإثنين",
      "الثلاثاء", "الأربعاء", "الاربعاء", "الخميس", "الجمعة", "بعد بكرة", "بعد غد",
    )

  /**
   * "وبكرة؟" (and tomorrow?), "وماذا عن أبوظبي" (what about Abu Dhabi), "في الشارقة؟" (in
   * Sharjah?). A message that only starts with "و" (and) is a follow-up only when it asks
   * something, since "وشكراً" (and thanks) is not.
   */
  private fun isArabicFollowUp(t: String): Boolean {
    val asks = t.endsWith("?") || t.endsWith("؟")
    return ARABIC_FOLLOW_UP_START.containsMatchIn(t) ||
      (asks && Regex("^[\\s\\p{P}]*(في|و)").containsMatchIn(t)) ||
      (asks && ARABIC_FOLLOW_UP_TIME.containsMatchIn(t))
  }

  /**
   * The city of the phone's time zone, such as "Dubai" for Asia/Dubai: a guess at where the
   * person is, used for "what's the weather?" without asking for their location.
   */
  fun homeCity(zoneId: String): String? {
    if (!zoneId.contains('/') || zoneId.startsWith("Etc/") || zoneId.startsWith("SystemV/")) {
      return null
    }
    return zoneId.substringAfterLast('/').replace('_', ' ').ifBlank { null }
  }

  private val NOT_PLACE =
    setOf(
      "weather", "forecast", "temperature", "temperatures", "temp", "rain", "rains", "raining",
      "rainy", "humid", "humidity", "snow", "snowing", "storm", "storms", "thunderstorm",
      "thunderstorms", "wind", "windy", "sunny", "cloudy", "heat", "heatwave", "wave", "hot", "cold",
      "warm", "umbrella", "degrees", "celsius", "fahrenheit", "today", "today's", "tonight",
      "tomorrow", "now", "right", "current", "currently", "this", "next", "week", "weekend",
      "weekly", "days", "day", "morning", "afternoon", "evening", "night", "hourly", "will", "it",
      "be", "is", "are", "was", "the", "a", "an", "what", "what's", "whats", "how", "how's",
      "hows", "in", "at", "for", "on", "like", "outside", "going", "to", "please", "tell",
      "me", "check", "there", "and", "do", "does", "did", "i", "need", "should", "wear", "can",
      "you", "get", "give", "show", "report", "update", "expected", "chance", "any", "much",
      "there's", "theres", "my", "near", "around", "local", "live", "latest", "monday", "tuesday",
      "wednesday", "thursday", "friday", "saturday", "sunday", "jacket", "coat", "sweater",
      "shorts", "bring", "take", "go", "out", "outdoors", "beach", "walk", "run", "here",
      "january", "february", "march", "april", "may", "june", "july", "august", "september",
      "october", "november", "december", "work", "home", "trip", "holiday", "vacation",
      // Arabic: weather words, today, tomorrow, now, this week, how, what, in.
      "طقس", "الطقس", "جو", "الجو", "حرارة", "الحرارة", "درجة", "درجات", "أمطار", "امطار",
      "الأمطار", "الامطار", "مطر", "المطر", "ممطر", "رطوبة", "الرطوبة", "غبار", "الغبار",
      "عاصفة", "رياح", "الرياح", "ضباب", "الضباب", "توقعات", "حار", "بارد", "كيف", "ما", "هو",
      "هي", "هل", "في", "اليوم", "غدا", "بكرة", "بكره", "باكر", "الآن", "الان", "الحين", "هذا",
      "هذه", "الأسبوع", "الاسبوع", "نهاية", "عطلة", "سيكون", "يكون", "رح", "راح", "شو", "وش",
      "ايش", "إيش", "كم", "شلون", "صباح", "مساء", "الليلة", "الصباح", "المساء", "حالة",
      "سوف", "تمطر", "ستمطر", "ماذا", "وماذا", "عن", "طيب", "وشو", "وكيف", "وبكرة", "وبكره",
      "وغدا", "واليوم",
    )

  private val PREPOSITIONS = setOf("in", "at", "for", "near", "around", "في")

  /**
   * Arabic names of nearby cities, in English for the place search. Other Arabic names are
   * searched as written.
   */
  private val ARABIC_PLACES =
    mapOf(
      "دبي" to "Dubai", "ابوظبي" to "Abu Dhabi", "أبوظبي" to "Abu Dhabi",
      "ابو ظبي" to "Abu Dhabi", "أبو ظبي" to "Abu Dhabi", "الشارقة" to "Sharjah",
      "الشارقه" to "Sharjah", "عجمان" to "Ajman", "رأس الخيمة" to "Ras al-Khaimah",
      "راس الخيمة" to "Ras al-Khaimah", "راس الخيمه" to "Ras al-Khaimah",
      "الفجيرة" to "Fujairah", "الفجيره" to "Fujairah", "أم القيوين" to "Umm al-Quwain",
      "ام القيوين" to "Umm al-Quwain", "العين" to "Al Ain", "الرياض" to "Riyadh",
      "جدة" to "Jeddah", "جده" to "Jeddah", "مكة" to "Mecca", "مكه" to "Mecca",
      "المدينة" to "Medina", "الدمام" to "Dammam", "الدوحة" to "Doha", "الدوحه" to "Doha",
      "مسقط" to "Muscat", "الكويت" to "Kuwait City", "المنامة" to "Manama",
      "المنامه" to "Manama", "القاهرة" to "Cairo", "القاهره" to "Cairo", "عمان" to "Amman",
      "عمّان" to "Amman", "بيروت" to "Beirut", "بغداد" to "Baghdad", "دمشق" to "Damascus",
      "لندن" to "London", "باريس" to "Paris", "اسطنبول" to "Istanbul", "إسطنبول" to "Istanbul",
      "مانيلا" to "Manila", "كراتشي" to "Karachi", "مومباي" to "Mumbai",
    )

  /** The place a weather question is about, such as "abu dhabi", or null if none is named. */
  fun weatherPlace(text: String): String? {
    val all =
      text.lowercase().replace(Regex("[^\\p{L}\\p{N}'\\s-]"), " ").split(Regex("\\s+")).filter {
        it.isNotBlank()
      }
    fun placeWords(words: List<String>) =
      words.filter { it !in NOT_PLACE && !it.first().isDigit() }.joinToString(" ").trim()
    // "...in Abu Dhabi tomorrow": the place follows the last in / at / for / near.
    val last = all.indexOfLast { it in PREPOSITIONS }
    if (last >= 0) {
      val after = placeWords(all.drop(last + 1))
      if (after.isNotEmpty()) return englishPlace(after)
    }
    return placeWords(all).ifEmpty { null }?.let { englishPlace(it) }
  }

  /** "دبي" → "Dubai". Places with no Arabic entry are kept as they are. */
  private fun englishPlace(place: String): String {
    ARABIC_PLACES[place]?.let { return it }
    // "بدبي" is "in Dubai" and "ودبي" "and Dubai", written as one word.
    for (prefix in listOf("وب", "و", "ب")) {
      if (place.startsWith(prefix)) ARABIC_PLACES[place.removePrefix(prefix)]?.let { return it }
    }
    return place
  }

  private const val MONTH =
    "(jan(uary)?|feb(ruary)?|mar(ch)?|apr(il)?|may|june?|july?|aug(ust)?|sep(t(ember)?)?|oct(ober)?|nov(ember)?|dec(ember)?)"
  private val DATES =
    listOf(
      Regex("\\b\\d{4}-\\d{1,2}-\\d{1,2}\\b"),
      Regex("\\b\\d{1,2}[/.]\\d{1,2}[/.]\\d{2,4}\\b"),
      Regex("\\b\\d{1,2}(st|nd|rd|th)?\\s+(of\\s+)?$MONTH\\b(,?\\s+\\d{4})?"),
      Regex("\\b$MONTH\\s+\\d{1,2}(st|nd|rd|th)?\\b(,?\\s+\\d{4})?"),
      Regex("\\b$MONTH\\s+\\d{4}\\b"),
    )
  private val YEAR_AFTER_WORD = Regex("\\b(in|of|by|since|during|year|for)\\s+((19|20)\\d{2})\\b")

  /**
   * The text with dates taken out, so "dollar to dirham on 20 December 2026" is not read as
   * 20 dollars. A year is kept when a currency follows it ("in 2000 dollars").
   */
  private fun withoutDates(text: String): String {
    var t = text
    for (date in DATES) t = date.replace(t, " ")
    return YEAR_AFTER_WORD.replace(t) { m ->
      val rest = t.substring(m.range.last + 1).trimStart()
      if (Currencies.find(rest.take(16)).any { it.first <= 1 }) m.value else m.groupValues[1] + " "
    }
  }

  private val NUMBER = Regex("(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d+)?\\s*(k|thousand|million)?\\b")

  /**
   * Reads a currency question such as "how many dirhams is 100 dollars?".
   *
   * @param defaultTo the currency to convert to when only one is named, usually the
   *   currency of the phone's country.
   */
  fun currency(text: String, defaultTo: String): CurrencyQuestion? {
    val t = withoutDates(westernDigits(text.lowercase()))
    val found = Currencies.find(t, home = defaultTo)
    if (found.isEmpty()) return null
    val number = NUMBER.find(t)
    var amount = 1.0
    if (number != null) {
      val whole = number.groupValues[1].replace(",", "")
      amount = (whole + number.groupValues[2]).toDoubleOrNull() ?: 1.0
      amount *=
        when (number.groupValues[3]) {
          "k", "thousand" -> 1_000.0
          "million" -> 1_000_000.0
          else -> 1.0
        }
    }
    val codes = found.map { it.second }.distinct()
    // The currency right after the amount (or a symbol right before it) is the one to convert from.
    val from =
      if (number != null && codes.size > 1) {
        found
          .firstOrNull { (pos, _) ->
            pos >= number.range.last && pos - number.range.last <= 12 ||
              pos < number.range.first && number.range.first - pos <= 2
          }
          ?.second ?: codes.first()
      } else {
        codes.first()
      }
    val to =
      codes.firstOrNull { it != from }
        ?: if (defaultTo != from) defaultTo else if (from == "USD") "EUR" else "USD"
    return CurrencyQuestion(amount, from, to)
  }
}

/** "١٠٠" → "100": Arabic and Persian digits as the digits 0 to 9. */
private fun westernDigits(text: String): String =
  buildString(text.length) {
    for (c in text) {
      append(
        when (c) {
          in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
          in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
          '\u066B' -> '.'
          '\u066C' -> ','
          else -> c
        }
      )
    }
  }

/** The currencies people name, by their usual names, codes and symbols. */
object Currencies {
  private val NAMES: List<Pair<String, String>> =
    listOf(
      "uae dirhams" to "AED", "uae dirham" to "AED", "emirati dirhams" to "AED",
      "emirati dirham" to "AED", "dirhams" to "AED", "dirham" to "AED", "aed" to "AED",
      "us dollars" to "USD", "us dollar" to "USD", "american dollars" to "USD",
      "canadian dollars" to "CAD", "canadian dollar" to "CAD", "australian dollars" to "AUD",
      "australian dollar" to "AUD", "singapore dollars" to "SGD", "singapore dollar" to "SGD",
      "hong kong dollars" to "HKD", "hong kong dollar" to "HKD", "new zealand dollars" to "NZD",
      "new zealand dollar" to "NZD", "dollars" to "USD", "dollar" to "USD", "usd" to "USD",
      "euros" to "EUR", "euro" to "EUR", "eur" to "EUR",
      "british pounds" to "GBP", "british pound" to "GBP", "pounds sterling" to "GBP",
      "pound sterling" to "GBP", "sterling" to "GBP", "gbp" to "GBP",
      "egyptian pounds" to "EGP", "egyptian pound" to "EGP", "egp" to "EGP",
      "philippine pesos" to "PHP", "philippine peso" to "PHP", "mexican pesos" to "MXN",
      "mexican peso" to "MXN", "pesos" to "PHP", "peso" to "PHP",
      "pakistani rupees" to "PKR", "pakistani rupee" to "PKR", "pkr" to "PKR",
      "sri lankan rupees" to "LKR", "sri lankan rupee" to "LKR", "lkr" to "LKR",
      "nepalese rupees" to "NPR", "nepalese rupee" to "NPR", "npr" to "NPR",
      "indian rupees" to "INR", "indian rupee" to "INR", "rupees" to "INR", "rupee" to "INR",
      "inr" to "INR",
      "saudi riyals" to "SAR", "saudi riyal" to "SAR", "qatari riyals" to "QAR",
      "qatari riyal" to "QAR", "qar" to "QAR", "riyals" to "SAR", "riyal" to "SAR",
      "sar" to "SAR", "omani rials" to "OMR", "omani rial" to "OMR", "omr" to "OMR",
      "kuwaiti dinars" to "KWD", "kuwaiti dinar" to "KWD", "kwd" to "KWD",
      "bahraini dinars" to "BHD", "bahraini dinar" to "BHD", "bhd" to "BHD",
      "jordanian dinars" to "JOD", "jordanian dinar" to "JOD", "jod" to "JOD",
      "dinars" to "KWD", "dinar" to "KWD",
      "japanese yen" to "JPY", "yen" to "JPY", "jpy" to "JPY",
      "chinese yuan" to "CNY", "yuan" to "CNY", "renminbi" to "CNY", "rmb" to "CNY",
      "cny" to "CNY", "korean won" to "KRW", "krw" to "KRW",
      "swiss francs" to "CHF", "swiss franc" to "CHF", "francs" to "CHF", "franc" to "CHF",
      "chf" to "CHF", "turkish lira" to "TRY", "lira" to "TRY",
      "russian rubles" to "RUB", "rubles" to "RUB", "ruble" to "RUB", "roubles" to "RUB",
      "rouble" to "RUB", "brazilian reais" to "BRL", "brazilian real" to "BRL", "brl" to "BRL",
      "south african rand" to "ZAR", "zar" to "ZAR", "thai baht" to "THB", "baht" to "THB",
      "thb" to "THB", "malaysian ringgit" to "MYR", "ringgit" to "MYR", "myr" to "MYR",
      "indonesian rupiah" to "IDR", "rupiah" to "IDR", "idr" to "IDR",
      "vietnamese dong" to "VND", "vnd" to "VND", "bangladeshi taka" to "BDT", "taka" to "BDT",
      "bdt" to "BDT", "nigerian naira" to "NGN", "naira" to "NGN", "ngn" to "NGN",
      "kenyan shillings" to "KES", "kenyan shilling" to "KES", "kes" to "KES",
      "cad" to "CAD", "aud" to "AUD", "sgd" to "SGD", "hkd" to "HKD", "nzd" to "NZD",
      "mxn" to "MXN", "$" to "USD", "€" to "EUR", "£" to "GBP", "¥" to "JPY", "₹" to "INR",
      "₱" to "PHP",
      // Arabic, with "the" and "in" joined on, as people write them.
      "درهم" to "AED", "دراهم" to "AED", "الدرهم" to "AED", "بالدرهم" to "AED",
      "دولار" to "USD", "دولارات" to "USD", "الدولار" to "USD", "بالدولار" to "USD",
      "يورو" to "EUR", "اليورو" to "EUR", "باليورو" to "EUR",
      "جنيه إسترليني" to "GBP", "جنيه استرليني" to "GBP", "الجنيه الإسترليني" to "GBP",
      "الجنيه الاسترليني" to "GBP", "جنيه مصري" to "EGP", "الجنيه المصري" to "EGP",
      "جنيه" to "EGP", "الجنيه" to "EGP",
      "ريال سعودي" to "SAR", "الريال السعودي" to "SAR", "ريال قطري" to "QAR",
      "الريال القطري" to "QAR", "ريال عماني" to "OMR", "ريال عُماني" to "OMR",
      "الريال العماني" to "OMR", "ريال" to "SAR", "الريال" to "SAR", "بالريال" to "SAR",
      "دينار كويتي" to "KWD", "الدينار الكويتي" to "KWD", "دينار بحريني" to "BHD",
      "الدينار البحريني" to "BHD", "دينار أردني" to "JOD", "دينار اردني" to "JOD",
      "دينار" to "KWD", "الدينار" to "KWD",
      "روبية" to "INR", "روبيه" to "INR", "الروبية" to "INR", "بيسو" to "PHP", "البيسو" to "PHP",
      "ين" to "JPY", "الين" to "JPY", "ليرة" to "TRY", "الليرة" to "TRY",
      // These words also mean other things: see NEEDS_COMPANY.
      "pounds" to "GBP", "pound" to "GBP", "php" to "PHP",
    )

  /**
   * Words that also mean other things. They count only next to another currency, or, for
   * "pound", with words such as "exchange rate" and no weights in sight.
   */
  private val NEEDS_COMPANY = setOf("pounds", "pound", "php")

  private val PHRASE: Regex =
    Regex(
      "(?<![\\p{L}])(" +
        NAMES.map { it.first }.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } +
        ")(?![\\p{L}])"
    )
  private val CODE_OF = NAMES.toMap()
  private val RATE = Regex("\\b(exchange|rate|rates|convert)\\b")
  private val WEIGHT =
    Regex("\\b(kg|kilos?|kilograms?|grams?|lbs?|ounces?|oz|weighs?|weight|stone)\\b")

  /**
   * Names that several countries share. A "dinar" is Kuwaiti, Bahraini, Jordanian and more,
   * so the phone's own currency decides when it is one of them.
   */
  private val FAMILIES: Map<String, List<String>> =
    mapOf(
      "dinar" to listOf("KWD", "BHD", "JOD", "IQD", "LYD", "TND", "DZD"),
      "riyal" to listOf("SAR", "QAR", "OMR", "YER", "IRR"),
      "peso" to listOf("PHP", "MXN", "ARS", "CLP", "COP", "UYU", "DOP", "CUP"),
      "rupee" to listOf("INR", "PKR", "LKR", "NPR", "MUR", "SCR"),
      "pound" to listOf("GBP", "EGP", "LBP", "SDG", "SYP"),
      "lira" to listOf("TRY", "LBP", "SYP"),
      "franc" to listOf("CHF", "XOF", "XAF", "CDF", "RWF", "BIF", "DJF", "GNF", "KMF"),
    )
  private val FAMILY_OF =
    mapOf(
      "dinars" to "dinar", "dinar" to "dinar", "riyals" to "riyal", "riyal" to "riyal",
      "pesos" to "peso", "peso" to "peso", "rupees" to "rupee", "rupee" to "rupee",
      "pounds" to "pound", "pound" to "pound", "lira" to "lira", "francs" to "franc",
      "franc" to "franc", "ريال" to "riyal", "الريال" to "riyal", "بالريال" to "riyal",
      "دينار" to "dinar", "الدينار" to "dinar", "روبية" to "rupee", "روبيه" to "rupee",
      "الروبية" to "rupee", "بيسو" to "peso", "البيسو" to "peso", "جنيه" to "pound",
      "الجنيه" to "pound", "ليرة" to "lira", "الليرة" to "lira",
    )

  /**
   * The currencies named in lower-case text, as (position, code), in order.
   *
   * @param home the phone's own currency, which settles shared names such as "dinar".
   */
  fun find(text: String, home: String? = null): List<Pair<Int, String>> {
    val all = PHRASE.findAll(text).map { it.range.first to it.value }.toList()
    val sure = all.filter { it.second !in NEEDS_COMPANY }
    return all
      .filter { (_, word) ->
        when (word) {
          "pounds", "pound" ->
            !WEIGHT.containsMatchIn(text) && (sure.isNotEmpty() || RATE.containsMatchIn(text))
          "php" -> sure.isNotEmpty()
          else -> true
        }
      }
      .map { (pos, word) ->
        val family = FAMILY_OF[word]?.let { FAMILIES[it] }
        pos to if (home != null && family != null && home in family) home else CODE_OF.getValue(word)
      }
  }
}
