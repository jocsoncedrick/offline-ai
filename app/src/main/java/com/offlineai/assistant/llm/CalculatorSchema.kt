package com.offlineai.assistant.llm

/**
 * The calculator tool's description for the model, kept apart from [CalculatorTool] so tests and the
 * prompt check can read it without loading the on-device model library.
 *
 * The calculator knows far more than fits in a short description, and the model has to read the
 * description before every answer. So it is always told the everyday sums, and the rest only when the
 * question is about them: [forQuestion] picks those by the words in the question, English or Arabic.
 */
object CalculatorSchema {
  private const val ALWAYS =
    "The sum, written with numbers and + - * / ^ ( ), %, sqrt(x), round(x, digits), min() or max(). " +
      "Units: '5 km to mi', '30 C to F'. Percent: '15% of 240', 'increase 12000 by 10%', '45 as a percent of 180'. " +
      "Dates as YYYY-MM-DD: 'days between 2026-12-20 and 2027-03-25', '2026-12-20 + 90 days', 'days until 2027-02-08', " +
      "'what day is 2027-03-20'. Lists: 'average of 85, 90 and 78'. Example: (1250 * 3) / 4 + sqrt(16)"

  /** A kind of sum the calculator knows, how to write it, and the words in a question that call for it. */
  private class Topic(words: String, val how: String) {
    val asked = Regex("(?i)$words")
  }

  private val TOPICS =
    listOf(
      Topic(
        "\\b(?:sq|square|sqft|sqm|gb|mb|tb|psi|bar|tolas?|ounces?|oz|kcal|calories|kj|hp|kw|mpg|acres?|gallons?|cups?|stone)\\b|مربع|جيجا|ميجا|تولة|أونصة|سعرة|حصان|جالون|كوب",
        "More units: '1200 sqft to m2', '1.5 GB to MB', '32 psi to bar', '2 tola to grams', '1 troy oz to g', '500 kcal to kJ', '150 hp to kW', '8 l/100km to km/l', '30 mpg to l/100km'.",
      ),
      Topic(
        "\\d\\s*(?:am|pm|a\\.m|p\\.m)\\b|\\d:\\d\\d|\\b(?:hours?|minutes?|mins?|hrs?|shift|worked)\\b|ساعة|ساعات|دقيقة|دقائق|دوام",
        "Times: 'hours between 9:15 am and 5:40 pm', '9:15 am + 3 hours 50 minutes', '2 hours 45 minutes + 1 hour 30 minutes', 'worked 7:45 am to 6:10 pm with a 1 hour break', 'every 8 hours from 7 am', '90 min to hours'.",
      ),
      Topic(
        "\\b(?:time (?:in|now|difference|zone)|o'?clock|timezone|gmt|utc)\\b|\\bwhat time\\b|الساعة في|كم الساعة|فرق التوقيت|توقيت",
        "World times: 'time in London', '3 pm Dubai to Manila', 'time difference between Dubai and London'.",
      ),
      Topic("\\b(?:working|business|work) days?\\b|أيام عمل|ايام عمل|يوم عمل", "Working days, Monday to Friday: 'working days between 2026-12-21 and 2027-01-08', '2026-12-24 + 10 working days'."),
      Topic("\\b(?:born|age|old|birthday|ago|from today|from now|after)\\b|عمر|مولود|ولدت|ميلاد|بعد|قبل", "Ages and dates from today: 'age of someone born 1990-05-14', 'age of someone born in 1990', '90 days from today', '30 days ago', '2 weeks after 2027-01-10', 'days since 2026-01-01'."),
      Topic("\\b(?:hijri|ramadan|eid|islamic|muharram|rajab|shaaban|shawwal|hajj|gregorian)\\b|هجري|رمضان|عيد|محرم|رجب|شعبان|شوال|الحج|ميلادي", "Hijri dates: 'today in hijri', '2026-12-20 to hijri', '1 Ramadan 1448 to gregorian', 'days until Ramadan', 'days until Eid al-Fitr'."),
      Topic("\\b(?:vat|tax)\\b|ضريبة", "VAT, 5% unless another rate is given: '200 with VAT', '210 including VAT', 'VAT on 250'."),
      Topic("\\b(?:split|bill|tip|share|shared|each|between|ratio|divide|per person|slices)\\b|قسم|بيننا|بقشيش|إكرامية|حساب|لكل واحد|نسبة", "Bills and shares: 'split 450 between 4', '450 AED split 3 ways with 10% tip', '15% tip on 380', 'split 2400 in the ratio 3:5', '12 slices between 5 people, how many each'."),
      Topic("\\b(?:loan|instal?ments?|mortgage|borrow|finance|emi|repay)\\b|\\bmonthly payments?\\b|قرض|قسط|أقساط|تمويل", "Loans: 'monthly payment on 100000 at 4% for 5 years'."),
      Topic("\\b(?:sav(?:e|ing|ings)|interest|invest(?:ed|ment)?|deposit|compound(?:ed)?)\\b|توفير|أوفر|ادخر|أدخر|فائدة|استثمار", "Savings: '50000 saved at 6% for 10 years' (add 'compounded monthly' if so), 'saving 1000 a month at 5% for 10 years', 'start with 10000 and add 500 a month at 4% for 5 years'."),
      Topic("\\b(?:sunrise|sunset|qibla|maghrib|dawn|dusk)\\b|شروق|غروب|قبلة", "Sun and Qibla: 'sunrise in Dubai', 'sunset in Abu Dhabi tomorrow', 'sunrise and sunset in London on 2027-06-21', 'qibla from Manila'."),
      Topic("\\b(?:gratuity|end[ -]of[ -]service|eosb)\\b|مكافأة|نهاية الخدمة", "UAE end-of-service gratuity from the monthly basic salary: 'gratuity on 10000 AED basic for 3 years 4 months', 'gratuity on basic 8500 from 2019-03-01 to 2026-12-20', adding 'with 20 unpaid days' for unpaid leave."),
      Topic("\\b(?:cheaper|cheapest|better value|better deal|best value|compare|pack|packs)\\b|أرخص|ارخص|أوفر", "Prices by unit: 'compare 1.5 kg for 12.50 and 2 kg for 15.75', 'compare 12 rolls for 18.95, 32 rolls for 45', '250 a month or 2500 a year, which is cheaper'."),
      Topic("\\b(?:fuel|petrol|gas|diesel|drive|driving|km/l|l/100km|litres? per|mpg)\\b|بنزين|وقود|ديزل|رحلة", "Fuel for a drive: 'fuel cost for 250 km at 8 l/100km and 2.95 per litre', 'petrol for a return trip of 120 km at 12 km/l, 2.85 a litre'."),
      Topic("\\b(?:usd|dollars?|aed|dirhams?)\\b|\\$|دولار", "US dollars and dirhams at the fixed rate: '2500 USD to AED', '1000 AED to USD'."),
      Topic("\\b(?:cheque|check|in words|spell)\\b|شيك|كتابة|بالحروف", "Amounts in words: '1250.50 AED in words'."),
      Topic("\\b(?:tv|screen|monitor|inch(?:es)?|tall|height|feet|foot|ft|cm)\\b|شاشة|بوصة|إنش|طول|قدم", "Heights and screens: '180 cm in feet and inches', 'how big is a 55 inch tv'."),
      Topic("\\b(?:download|upload|mbps|internet speed)\\b|تحميل|تنزيل", "Download time: 'how long to download 4 GB at 50 Mbps'."),
      Topic("\\b(?:pace|ran|run|running|marathon|jog|jogged)\\b|ركضت|جري|أركض", "Running pace: 'ran 10 km in 52 minutes, pace'."),
      Topic("\\b(?:fractions?|half|quarter|third|\\d+/\\d+)\\b|\\bpercent(?:age)?\\b|%|نصف|ربع|ثلث|بالمئة|٪", "More percent: '30 is 20% of what', '3/4 as a percent', 'percent change from 80 to 100'."),
    )

  /** At most this many extra kinds of sum are described, so a long question can't bring them all back. */
  private const val MOST_TOPICS = 5

  /**
   * The description for one answer.
   *
   * @param text the question, with the one before it when it carries on from it ("and for 7 years?").
   */
  fun forQuestion(text: String): String = json(TOPICS.filter { it.asked.containsMatchIn(text) }.take(MOST_TOPICS).map { it.how })

  /** The description with nothing left out, to check every example against the calculator. */
  val JSON: String = json(TOPICS.map { it.how })

  private fun json(topics: List<String>): String {
    val how = (listOf(ALWAYS) + topics).joinToString(" ").replace("\\", "\\\\").replace("\"", "\\\"")
    return """{"name": "calculate", "description": "Works out a sum exactly and returns the result. Use it for every calculation.", """ +
      """"parameters": {"type": "object", "properties": {"expression": {"type": "string", "description": "$how"}}, "required": ["expression"]}}"""
  }
}
