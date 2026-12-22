package com.offlineai.assistant.llm

/**
 * Works out the sum in a question before the model answers, because small on-phone models often
 * skip the calculator and guess (a real-model check put 350 AED plus VAT at 364.50 and picked the
 * dearer pack of rice). The question is tried from each word onwards, so "What is the monthly
 * payment on a 120000 AED loan at 3.5% for 5 years?" finds "monthly payment on …". Only results
 * from the calculator's named helpers (VAT, loans, fuel and so on) or plain arithmetic with an
 * operator count, so a stray number or a date is never turned into a sum.
 */
object WorkedOut {
  private val PURE_MATH = Regex("^[\\d\\s.,+\\-*/×÷()%^]+$")
  private val DATE = Regex("\\b\\d{4}-\\d{1,2}-\\d{1,2}\\b|\\b\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}\\b")
  private val FILLER = Regex("(?i)[\\s,]+(please|pls|thanks|thank you|for me)\\s*$")
  private val SENTENCE_END = Regex("[?.!؟]+$")
  private val SPACED_MINUS = Regex("\\d\\s+-\\s+\\d")
  private const val LONGEST = 400
  // Helpers that need no number in the question: the time in another city, and days until a
  // named Islamic date. Anything else with no digits is left to the model.
  private val NO_NUMBER_NEEDED =
    Regex("^(?:what(?:'s| is) the |what )?(?:current )?time (?:is it )?(?:now )?in |^(?:what is the |what's the )?time difference |^(?:how many )?days (?:until|till|to|left until|left to|left for) (?:the )?(?:start of )?(?:ramadan|eid|hajj|islamic new year|arafat|mawlid|isra)|hijri|islamic date|^how many [a-z ]{2,20} (?:are |is )?in (?:a|an|one) [a-z ]{2,20}$|^(?:is |was |will )?(?:this year|it) (?:be )?a leap year|^(?:what|which) week (?:number )?(?:of the year )?(?:is it|is this|are we in|is today)|^(?:how many |number of )?(?:working|work|business) days (?:are )?(?:there )?in (?:this month|next month|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\??$|^how many days (?:are |is )?(?:there )?in (?:this month|january|february|march|april|may|june|july|august|september|october|november|december)$", RegexOption.IGNORE_CASE)
  private val UNIT_WORD = Regex("(?i)(?:feet|foot|ft|kg|kilos?|g|grams?|lbs?|pounds?|hours?|hrs?|h|km|m|metres?|meters?|miles?|years?|months?|weeks?|days?|aed|dhs?|usd|dirhams?|'|\")")

  private val OPERATOR_WORD = Regex("(?i)[x×*/÷+\\-−^]|times|plus|minus")

  data class Result(val expression: String, val result: String)

  /**
   * Arabic words the calculator's helpers know in English, so "كم تكلفة البنزين لرحلة 300 كم …"
   * and "350 درهم مع ضريبة القيمة المضافة" are worked out too. "كم" is "how much" on its own
   * and "km" after a number.
   */
  private val ARABIC =
    listOf(
      // A bill then and now, extras for several people, every working day, toll gates, a target by a date and daily driving.
      Regex("(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:في\\s+)?(?:ال)?(?:شهر|أسبوع|اسبوع|سنة)\\s+(?:الماضي|الماضية|اللي\\s+فات|السابق|السابقة)") to " $1 last month ",
      Regex("(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:في\\s+)?(?:هذا|هذه|هال)\\s*(?:ال)?(?:شهر|أسبوع|اسبوع|سنة)") to " $1 this month ",
      Regex("(?:كم|بكم)\\s+(?:زادت|زاد|ارتفعت|ارتفع|طلعت|طلع|نقصت|نقص|قلت|قل)") to " how much did it go up ",
      Regex("(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:زائد|زايد|\\+|و)\\s*(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:لل|ل)?(?:شنطة|الشنطة|شنط|الشنط|الأمتعة|الامتعة|عفش|العفش|الوزن\\s+الإضافي|التأمين|الفيزا|الضريبة)") to " $1 plus $2 baggage ",
      Regex("(?<!\\p{L})ل\\s*شخصين") to " for 2 people ",
      Regex("(?<!\\p{L})ل\\s*(\\d+)\\s*(?:أشخاص|اشخاص|أفراد|افراد|ركاب)") to " for $1 people ",
      Regex("(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:على\\s+\\S+\\s+)?كل\\s+يوم\\s+(?:عمل|دوام)") to " $1 AED every working day ",
      Regex("(?:للبوابة|لكل\\s+بوابة|عن\\s+كل\\s+بوابة|للبوابه|لكل\\s+بوابه)") to " per gate ",
      Regex("(\\d+)\\s*(?:بوابات|بوابة|بوابه)") to " $1 gates ",
      Regex("مرتين") to " twice ",
      Regex("(?:أبغى|ابغى|أبغي|ابغي|أبي|ابي|أريد|اريد|أحتاج|احتاج)\\s+(?:يكون\\s+عندي\\s+)?(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:بعد|خلال|في)\\s+(\\d+)\\s*(?:شهور|أشهر|اشهر|شهر)") to " i want $1 in $2 months ",
      Regex("كم\\s+(?:أوفر|اوفر|أدخر|ادخر|أحوش|احوش)\\s+(?:كل|في\\s+ال)\\s*(?:أسبوع|اسبوع)(?!\\s*(?:عشان|حتى|لكي|علشان|لين))") to " how much should i save every week ",
      Regex("كم\\s+(?:أوفر|اوفر|أدخر|ادخر|أحوش|احوش)\\s+(?:كل|في\\s+ال)\\s*شهر(?!\\s*(?:عشان|حتى|لكي|علشان|لين))") to " how much should i save every month ",
      Regex("(?:أسوق|اسوق|أقطع|اقطع|أمشي|امشي)\\s+(\\d[\\d,.]*)\\s*(?:كم|كيلو(?:متر)?)\\s+(?:في|كل|ب)\\s*(?:ال)?يوم") to " i drive $1 km a day ",
      Regex("(?:و\\s*)?(?:البنزين|بنزين|الوقود)\\s+(?:ب\\s*|سعره\\s+|سعر\\s+اللتر\\s+)?(?=\\d)") to " petrol is ",
      // Several monthly bills added up for a year.
      Regex("كم\\s+(?:المجموع|الإجمالي|الاجمالي|المجموع\\s+الكلي)\\s+(?:في|بال|كل)\\s*(?:ال)?سنة") to " total a year ",
      // Hours worked less a break, months to clear a debt and a taxi's price per km before its starting charge.
      Regex("(?:اشتغلت|عملت|دوامي|الدوام|شفتي|نوبتي|أشتغل|اشتغل)\\s+من\\s+(?=\\d)") to " worked from ",
      Regex("مع\\s+(?:استراحة|استراحه|بريك|راحة)\\s+(?:غداء\\s+|الغداء\\s+)?(?:لمدة\\s+|مدتها\\s+)?(?:ساعة|ساعه)") to " with a 1 hour break ",
      Regex("مع\\s+(?:استراحة|استراحه|بريك|راحة)\\s+(?:غداء\\s+|الغداء\\s+)?(?:لمدة\\s+|مدتها\\s+)?(?:ساعتين)") to " with a 2 hour break ",
      Regex("مع\\s+(?:استراحة|استراحه|بريك|راحة)\\s+(?:غداء\\s+|الغداء\\s+)?(?:لمدة\\s+|مدتها\\s+)?(?:نص|نصف)\\s+(?:ساعة|ساعه)") to " with a 30 minute break ",
      Regex("مع\\s+(?:استراحة|استراحه|بريك|راحة)\\s+(?:غداء\\s+|الغداء\\s+)?(?:لمدة\\s+|مدتها\\s+)?(\\d{1,3})\\s*(?:دقيقة|دقائق|دقيقه)") to " with a $1 minute break ",
      Regex("(?:عل[يّ]+|عليه)\\s+(?:دين|ديون|مبلغ)\\s+(\\d[\\d,.]*)") to " i owe $1 ",
      Regex("(?:عندي\\s+)?(?:قرض|سلفة|سلفه)\\s+(?:ب\\s*|بقيمة\\s+)?(\\d[\\d,.]*)(?=[^،,?؟%]{0,30}(?:أدفع|ادفع|أسدد|اسدد|أقسط|اقسط|أرجع|ارجع))") to " a loan of $1 ",
      Regex("و?(?:أدفع|ادفع|أسدد|اسدد|أسدّد|أقسط|اقسط|أرجع|ارجع)\\s+(?=\\d)") to " and pay ",
      Regex("كم\\s+(?:شهر|شهرا|شهراً|أشهر|اشهر|شهور)\\s+(?:حتى|عشان|لين|إلى\\s+أن|الى\\s+ان)\\s+(?:أخلص|اخلص|أسدد|اسدد|يخلص|أنتهي|انتهي)") to " how many months to clear it ",
      Regex("كم\\s+(?:شهر|شهرا|شهراً|أشهر|اشهر|شهور)\\s+(?:أحتاج|احتاج|يحتاج|يلزمني)") to " how many months to clear it ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:درهم\\s+)?(?:لكل|عن كل|في كل|لل)\\s*(?:كم|كيلو(?:متر)?)\\s+(?:زائد|زايد|\\+|و)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:درهم)?\\s*(?:فتح\\s+(?:ال)?عداد|فتحة\\s+(?:ال)?عداد|رسوم\\s+(?:ال)?ركوب|بداية|أجرة\\s+البداية)?") to " $2 AED plus $1 per km ",
      Regex("(?<!\\p{L})(?:لمسافة|ل\\s*مسافة|ل)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:كم|كيلو(?:متر)?)") to " for $1 km ",
      // A meeting's start and length, pay by the hour, a share of pay saved, a recipe and part of an hour.
      Regex("(\\d{1,3})\\s*(?:دقيقة|دقائق)\\s+(?:كم\\s+)?(?:جزء|كسر)\\s+من\\s+الساعة") to " $1 minutes as a fraction of an hour ",
      Regex("(اجتماع|الاجتماع|موعد|الموعد|درس|الدرس|حصة|الحصة|محاضرة|المحاضرة|فيلم|الفيلم|مباراة|المباراة)\\s+(?:في\\s+)?الساعة\\s+(?=\\d)") to " $1 at ",
      Regex("(?:ومدته|مدته|ومدتها|مدتها|ويستمر|يستمر|وتستمر|تستمر)\\s+(?:ساعة|ساعه)\\s+(?:و\\s*)?(\\d{1,2})\\s*(?:دقيقة|دقائق)") to " lasts 1 hour $1 minutes ",
      Regex("(?:ومدته|ومدتها|ويستمر|وتستمر)\\s+(?:ساعتين|ساعتان)") to " lasts 2 hours ",
      Regex("راتبي\\s+(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:في|بال|كل)\\s*(?:ال)?شهر") to " i earn $1 a month ",
      Regex("(?:كم\\s+)?(?:أوفر|اوفر|أدخر|ادخر)\\s+(?:في|خلال)\\s+(?:السنة|سنة)") to " how much in a year ",
      Regex("(?:تحتاج|يحتاج|فيها|فيه|تتطلب|يتطلب)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:غرام|جرام|غم|غ)") to " needs $1 g ",
      // Ratio splits, things shared out, a running pace, a height in feet and monthly or yearly prices.
      Regex("(?:قسم|قسّم|اقسم|وزع|وزّع|قسمة)\\s+(\\d[\\d,.]*)\\s+(?:[^\\s\\d]+\\s+){0,4}?(?:بنسبة|على\\s+نسبة)\\s+(\\d+)\\s*(?::|إلى|الى|ل)\\s*(\\d+)\\s*(?::|إلى|الى|ل)\\s*(\\d+)") to " split $1 in the ratio $2:$3:$4 ",
      Regex("(?:قسم|قسّم|اقسم|وزع|وزّع|قسمة)\\s+(\\d[\\d,.]*)\\s+(?:[^\\s\\d]+\\s+){0,4}?(?:بنسبة|على\\s+نسبة)\\s+(\\d+)\\s*(?::|إلى|الى|ل)\\s*(\\d+)") to " split $1 in the ratio $2:$3 ",
      Regex("(?:ركضت|جريت|مشيت|ركض|مشي)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:كم|كيلو|كيلومتر|كيلومترات)\\s+(?:في|خلال)\\s+(\\d+)\\s*(?:دقيقة|دقائق)") to " ran $1 km in $2 minutes ",
      Regex("كم\\s+(?:سرعتي|معدلي|وتيرتي)\\s+(?:لكل|في\\s+كل|بال)\\s*(?:كيلو|كم|كيلومتر)") to " what's my pace per km ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:سم|سنتيمتر|سنتي)\\b?(?:.{0,25}?)(?:بالقدم|قدم)\\s*(?:و\\s*)?(?:بالإنش|بالانش|الإنش|الانش|إنش|انش)") to " $1 cm in feet and inches ",
      Regex("(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:في|بال|كل)\\s*(?:ال)?شهر\\s+(?:أو|او)\\s+(\\d[\\d,.]*)\\s*(?:درهم\\s+)?(?:في|بال|كل)\\s*(?:ال)?سنة") to " $1 a month or $2 a year ",
      Regex("(?:أيهما|ايهما|أيها|ايها|أي\\s+واحد|اي\\s+واحد)\\s+(?:أرخص|ارخص|أوفر|اوفر|أفضل|افضل)") to " which is cheaper ",
      Regex("(\\d+)\\s+(?:قطعة|قطع|حبة|حبات|شريحة|شرائح)\\s+(?:بين|على)\\s+(\\d+)\\s+(?:أشخاص|اشخاص|أطفال|اطفال|أصدقاء|اصدقاء|أولاد|اولاد)") to " $1 slices between $2 people ",
      Regex("كم\\s+(?:لكل|حق\\s+كل)\\s+(?:واحد|شخص|طفل)") to " how many each ",
      // A price that was cut, a commission, bottles for litres and saving up for a target.
      Regex("(?:كم\\s+)?(?:نسبة|كم\\s+نسبة)\\s+(?:الخصم|التخفيض)") to " what percent off ",
      Regex("كان\\s+(?:السعر|سعره|سعرها|سعر(?:\\s+(?:ال)?[^\\s\\d]+)?)?\\s*(\\d[\\d,.]*)\\s*(?:درهم)?\\s*و\\s*(?:الآن|الان|صار|أصبح|اصبح)\\s+(\\d[\\d,.]*)") to " was $1 now $2 ",
      Regex("عمولة\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s+(?:على|من)\\s+(?:[^\\s\\d]+\\s+){0,3}?(\\d[\\d,.]*)") to " $1% commission on $2 ",
      Regex("كم\\s+(?:العمولة|عمولتي)") to " how much commission ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:لتر|لترات|ليتر)\\s+(?:ماء|مياه|من\\s+الماء)") to " $1 litres of water ",
      Regex("كم\\s+(?:قارورة|قنينة|علبة|زجاجة)\\s+(\\d+)\\s*(?:مل|ملل)") to " how many $1 ml bottles ",
      Regex("(?:قارورة|قنينة|زجاجة)\\s+(\\d+)\\s*(?:مل|ملل)") to " $1 ml bottles ",
      Regex("(?:كم\\s+)?(?:أوفر|اوفر|أدخر|ادخر)\\s+كل\\s+(شهر|أسبوع|اسبوع)\\s+(?:عشان|حتى|لكي|علشان)\\s+(?:يكون\\s+)?(?:عندي\\s+)?(\\d[\\d,.]*)\\s+(?:بعد|خلال|في)\\s+") to " how much should i save each $1 to have $2 in ",
      Regex("save each شهر") to "save each month",
      Regex("save each (?:أسبوع|اسبوع)") to "save each week",
      Regex("to have (\\d[\\d,.]*) in سنتين") to "to have $1 in 2 years",
      Regex("to have (\\d[\\d,.]*) in سنة") to "to have $1 in 1 year",
      Regex("to have (\\d[\\d,.]*) in (\\d+)\\s*(?:سنوات|سنة)") to "to have $1 in $2 years",
      Regex("to have (\\d[\\d,.]*) in (\\d+)\\s*(?:أشهر|اشهر|شهور|شهر)") to "to have $1 in $2 months",
      // Shares of a salary and what is left, how long savings last and workers on a job.
      Regex("(?:كم\\s+)?(?:يبقى|يتبقى|يبقى\\s+لي|الباقي|المتبقي)") to " how much is left ",
      Regex("(?:و\\s*)?(?:أصرف|اصرف|أدفع|ادفع)\\s+(\\d+(?:\\.\\d+)?)\\s*%") to " and spend $1% ",
      Regex("و\\s*(?:أصرف|اصرف)\\s+(\\d[\\d,.]*)") to " and spend $1 ",
      Regex("كم\\s+(?:شهر|شهرا|شهراً)\\s+(?:تكفيني|تكفي|يكفي|يكفيني|تكفيه|تكفينا)") to " how many months will it last ",
      Regex("(\\d+)\\s+(?:عمال|عامل|أشخاص|اشخاص)\\s+(?:[^\\s\\d]+\\s+){0,3}?(?:في|خلال)\\s+(\\d+)\\s+(?:أيام|ايام|يوم)") to " $1 workers take $2 days ",
      Regex("كم\\s+يوم\\s+(?:يحتاج|يحتاجون|ياخذ|يأخذ)\\s+(\\d+)\\s+(?:عمال|عامل)") to " how long for $1 workers ",
      // Cups a day, a break's end, school terms, a second discount, months paid for, a flat loan,
      // litres for a trip and a tip on a shared bill.
      Regex("(?:الفاتورة|فاتورة)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:درهم)?\\s+(?:مع|و)\\s+(?:بقشيش|إكرامية|اكرامية)\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s*[,،]?\\s*(?:مقسمة|تقسم|مقسومة|نقسمها|نقسمها)\\s+(?:على|بين)\\s+(\\d+)") to " $2% tip on $1 split between $3 ",
      Regex("(?:أكواب|اكواب|كوب|فناجين|فنجان|كاسات|كاس)\\s+(?:من\\s+)?(?:ال)?(?:قهوة|شاي)") to " cups of coffee ",
      Regex("متى\\s+(?:أرجع|ارجع|أعود|اعود|يجب\\s+أن\\s+أرجع)") to " when do i need to be back ",
      Regex("(?:لكل|في\\s+كل|عن\\s+كل)\\s+(?:فصل|ترم|فصل\\s+دراسي)") to " per term ",
      Regex("(\\d+)\\s+(?:فصول|ترمات|فصلين)\\s+(?:في|ب|كل)\\s*(?:ال)?سنة") to " $1 terms a year ",
      Regex("ثم\\s+خصم\\s+(?:إضافي|اضافي|آخر|اخر)\\s+(\\d+(?:\\.\\d+)?)\\s*%") to " and then another $1% off ",
      Regex("(?:مقابل|عن)\\s+(\\d+)\\s+(?:شهر|شهور|أشهر|اشهر)") to " for $1 months of ",
      Regex("(?:قرض|تمويل)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:درهم)?\\s+(?:ب|مع\\s+)?(?:فائدة|نسبة)\\s+ثابتة\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s+(?:لمدة|على|ل)\\s*(\\d+)\\s+(?:سنوات|سنة|سنين)") to " a loan of $1 at $2% flat for $3 years ",
      Regex("(?:القسط|الدفعة)\\s+(?:ال)?شهري(?:ة)?") to " monthly payment ",
      Regex("كم\\s+(?:لتر|ليتر|لترات)") to " how many litres ",
      Regex("(?<![\\u0600-\\u06FF])(?:لـ|ل)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:كم|كيلو|كيلومتر)(?![\\u0600-\\u06FF])") to " for $1 km ",
      // A taxi's starting charge and price per km, a value lost each year, a salary's share and a
      // bill paid for a group.
      Regex("(\\d+(?:\\.\\d+)?)\\s*درهم\\s+(?:زائد|زايد|\\+|و)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:درهم\\s*)?(?:لكل|عن كل|في كل|لل)\\s*(?:كم|كيلو(?:متر)?)") to " $1 AED plus $2 per km ",
      Regex("كم\\s+(?:ال)?(?:تكلفة|كلفة|الأجرة|الاجرة|أجرة|اجرة)\\s+(?:ل|لمسافة|ل\\s*مسافة)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:كم|كيلو(?:متر)?)") to " how much for $1 km ",
      Regex("(?:تفقد|تخسر|تنخفض|ينخفض|يفقد|يخسر)\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s+من\\s+قيمت(?:ها|ه)\\s+(?:كل|في كل|سنويا|سنوياً)\\s*(?:سنة|سنه|عام)?") to " loses $1% of its value each year ",
      Regex("بعد\\s+(\\d+)\\s*(?:سنوات|سنة|سنين|أعوام|اعوام|عام)") to " after $1 years ",
      Regex("راتبي\\s+(\\d+(?:\\.\\d+)?)\\s*(?:درهم)?\\s*[,،]?\\s*و\\s*(?:ال)?(?:إيجار|ايجار)\\s+(\\d+(?:\\.\\d+)?)") to " my salary is $1 and rent is $2 ",
      Regex("(?:كم|ما)\\s+(?:هي\\s+)?نسبة\\s+(?:ال)?(?:إيجار|ايجار)\\s+من\\s+(?:ال)?راتب") to " what percent goes on rent ",
      Regex("دفعت\\s+(\\d+(?:\\.\\d+)?)\\s*(?:درهم)?\\s+(?:عن|ل|لـ|مقابل)\\s*(\\d+)\\s+(?:أشخاص|اشخاص|شخص|أصدقاء|اصدقاء)") to " I paid $1 for $2 people ",
      Regex("كم\\s+على\\s+كل\\s+(?:شخص|واحد|فرد)\\s+من\\s+(\\d+)\\s+(?:أشخاص|اشخاص)") to " how much each for $1 people ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:رسوم\\s+)?(?:خدمة|بقشيش|إكرامية|اكرامية)") to " $1% service ",
      Regex("بسعر\\s+(\\d+(?:\\.\\d+)?)\\s*(?:درهم)?\\s+(?:للواحد|للقطعة|لكل واحد|لكل قطعة|الواحد|للحبة)") to " at $1 each ",
      Regex("مع\\s+خصم\\s+(\\d+(?:\\.\\d+)?)\\s*%") to " and got $1% off ",
      Regex("كم\\s+(?:أدفع|ادفع|سأدفع|راح ادفع)") to " what do i pay ",
      Regex("(?:زجاجة|عبوة|علبة|قارورة|جالون)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:لتر|ليتر)\\s+(?:بسعر|ب|سعرها|تكلف|ثمنها)\\s*(\\d+(?:\\.\\d+)?)") to " a $1 litre bottle costs $2 ",
      Regex("(?:كيس|علبة|عبوة|كرتون|شوال)\\s+(?:[^\\s\\d]+\\s+)?(\\d+(?:\\.\\d+)?)\\s*(?:كيلو|كغ|كجم)\\s+(?:بسعر|ب|سعره|سعرها|يكلف|تكلف|ثمنه)\\s*(\\d+(?:\\.\\d+)?)") to " a $1 kg bag costs $2 ",
      Regex("كم\\s+سعر\\s+(?:ال)?(?:لتر|ليتر)(?!\\s+(?:إذا|اذا|لو))") to " how much per litre ",
      Regex("كم\\s+سعر\\s+(?:ال)?(?:كيلو|كغ)(?!\\s+(?:إذا|اذا|لو))") to " how much per kg ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:درهم)?\\s+(?:في|ب|كل)\\s*(?:ال)?(?:سنة|سنه|عام)(?=\\s*[,،]|\\s+كم)") to " $1 a year ",
      Regex("(?:أنام|انام|نمت)\\s+من") to " i sleep from ",
      Regex("كم\\s+ساعة\\s+(?:أنام|انام|نمت|نوم)") to " how many hours of sleep ",
      Regex("كم\\s+(?:كيلومتر|كيلو|كم)\\s+(?:أقدر|اقدر|أستطيع|استطيع|يمكنني|ممكن)\\s+(?:أقطع|اقطع|أمشي|امشي|أسوق|اسوق)") to " how far can i drive ",
      Regex("(?:بـ|ب|مع)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:لتر|ليتر)\\s+(?:إذا|اذا|و)\\s*(?:كانت\\s+)?(?:ال)?سيارة\\s+(?:تستهلك|تصرف)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:لتر|ليتر)\\s+(?:لكل|في كل|ل)\\s*100\\s*(?:كم|كيلو(?:متر)?)") to " with $1 litres at $2 litres per 100 km ",
      Regex("كم\\s+على\\s+كل\\s+(?:شخص|واحد|فرد)") to " how much does each person owe ",
      // Instalments, a daily habit with a price, rent per day, weekly saving, a down payment and a
      // speed from distance and time.
      Regex("(?:على|في|ب)\\s*(\\d+)\\s*(?:أقساط|اقساط|دفعات|قسط)") to " in $1 instalments ",
      Regex("كم\\s+(?:في|ب|كل)\\s*(?:ال)?شهر") to " how much a month ",
      Regex("كم\\s+(?:في|ب|كل)\\s*(?:ال)?(?:سنة|سنه|عام)") to " how much a year ",
      Regex("كم\\s+(?:في|ب|كل)\\s*(?:ال)?(?:أسبوع|اسبوع)") to " how much a week ",
      Regex("كم\\s+(?:في|ب|كل)\\s*(?:ال)?يوم") to " how much a day ",
      Regex("(?<!(?:وفرت|وفّرت|ادخرت|إدخرت)\\s{1,3})(?<![\\d,.])(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s+(?:في|ب|كل)\\s*(?:ال)?شهر") to " $1 a month ",
      Regex("(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s+(?:في|ب|كل)\\s*(?:ال)?(?:أسبوع|اسبوع)") to " $1 a week ",
      Regex("(\\d[\\d,.]*)\\s+(?!لتر|لترات|ليتر|ليترات|درهم|دراهم|كوب|أكواب|اكواب)[^\\s\\d]+\\s+(?:في|ب|كل)\\s*(?:ال)?يوم") to " $1 a day ",
      Regex("بسعر\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?") to " at $1 aed ",
      Regex("(?:ال)?(?:دفعة|دفعه)\\s+(?:ال)?(?:أولى|اولى|مقدمة|مقدمه)\\s+(?:هي\\s+)?(\\d+(?:\\.\\d+)?)\\s*%|(?:ال)?مقدم\\s+(\\d+(?:\\.\\d+)?)\\s*%") to " $1$2% down ",
      Regex("(\\d[\\d,.]*)\\s*(?:كيلو|كيلومتر|كيلومترات|كم)\\s+(?:في|خلال)\\s+(\\d[\\d,.]*)\\s*(?:ساعة|ساعات)") to " $1 km in $2 hours ",
      Regex("كم\\s+سرعت(?:ه|ها|ي|ك|نا)") to " what speed ",
      // Recipes for more people, a rate the user gives ("1 dollar = 3.67 dirhams") and a price for
      // a number of kilos.
      Regex("(?<!\\p{L})(?:ل|لـ|ل\\s*ـ)\\s*(\\d+)\\s+(?:أشخاص|اشخاص|شخص|أفراد|افراد|ضيوف|حصص|أطفال|اطفال)") to " for $1 people ",
      Regex("(?<=for \\d{1,3} people\\s{0,3})(?:تحتاج|يحتاج|تتطلب|يتطلب|يلزمها|يلزمه|فيها|تستخدم|يستخدم)\\s+") to " needs ",
      Regex("(?:ال)?دولار(?:\\s+(?:ال)?(?:واحد|أمريكي|امريكي))?\\s*(?:=|يساوي|يعادل|بـ|ب|سعره)\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)") to " 1 usd is $1 aed ",
      Regex("(?<=1 usd is [^\\n]{0,80})(\\d[\\d,.]*)\\s*(?:دولار|دولارات)") to " $1 usd ",
      Regex("(?:ال)?يورو(?:\\s+(?:ال)?(?:واحد))?\\s*(?:=|يساوي|يعادل|بـ|ب|سعره)\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)") to " 1 euro is $1 aed ",
      Regex("(?<=1 euro is [^\\n]{0,80})(\\d[\\d,.]*)\\s*(?:يورو|يورو)") to " $1 euro ",
      Regex("(?:ال)?ريال(?:\\s+(?:ال)?(?:واحد|سعودي))?\\s*(?:=|يساوي|يعادل|بـ|ب|سعره)\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)") to " 1 sar is $1 aed ",
      Regex("(?<=1 sar is [^\\n]{0,80})(\\d[\\d,.]*)\\s*(?:ريال|ريالات)") to " $1 sar ",
      Regex("(?:ال)?جنيه(?:\\s+(?:ال)?(?:واحد|استرليني|إسترليني))?\\s*(?:=|يساوي|يعادل|بـ|ب|سعره)\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)") to " 1 gbp is $1 aed ",
      Regex("(?<=1 gbp is [^\\n]{0,80})(\\d[\\d,.]*)\\s*(?:جنيه|جنيهات)") to " $1 gbp ",
      // A kilo's price from a price for some grams.
      Regex("(\\d[\\d,.]*)\\s*(?:غرام|غرامات|جرام|جم|غ)\\s+(?:ب|بـ\\s*|بسعر\\s+|يكلف\\s+|تكلف\\s+|سعرها\\s+)(\\d[\\d,.]*)") to " $1 g costs $2 ",
      Regex("(?:سعر|ثمن|كم)\\s+(?:ال)?(?:كيلو|كيلوغرام|كيلوجرام)") to " how much is 1 kg ",
      Regex("(\\d[\\d,.]*)\\s*(?:كيلو|كغ|كجم)\\s+(?:[^\\s\\d]+\\s+)?(?:بـ|ب|ب\\s*ـ|سعرها|سعره|بسعر|ثمنها|تكلف)\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?") to " $1 kg cost $2 aed ",
      Regex("(?<=kg cost [^\\n]{0,60})كم\\s+(?:سعر|ثمن|تكلفة)?\\s*(\\d[\\d,.]*)\\s*(?:كيلو|كغ|كجم)") to " how much $1 kg ",
      // A screen's width and height, and times every few hours.
      Regex("(?:كم\\s+)?(?:عرض|طول|ارتفاع|مقاس|أبعاد|ابعاد|حجم)\\s+(?:ال)?(?:شاشة|تلفزيون|تلفاز|تلفزيونه|شاشتي|تلفزيوني)\\s+(?:ال)?(\\d{2,3})\\s*(?:بوصة|إنش|انش)") to " how big is a $1 inch tv ",
      Regex("كل\\s+(\\d{1,2})\\s*(?:ساعات|ساعة)\\s+(?:بدءاً|بدءا|ابتداءً|ابتداء|بداية)?\\s*(?:من\\s+)?(?:ال)?(?:الساعة\\s+|ساعة\\s+)?") to " every $1 hours from ",
      // Overweight luggage: "كيلو" here is kilograms, not kilometres.
      Regex("(?:وزن\\s+)?(?:شنطتي|حقيبتي|الشنطة|الحقيبة|شنطة|حقيبة)\\s+(?:وزنها\\s+)?(\\d[\\d,.]*)\\s*(?:كيلو|كغ|كجم|كيلوغرام|كيلوجرام)") to " bag is $1 kg ",
      Regex("(?:و)?(?:ال)?(?:حد\\s+)?(?:المسموح|مسموح|الأقصى)(?:\\s+به)?\\s+(?:هو\\s+)?(\\d[\\d,.]*)\\s*(?:كيلو|كغ|كجم)?") to " limit is $1 kg ",
      Regex("(\\d[\\d,.]*)\\s*(?:درهم|دراهم)\\s+(?:لكل|عن\\s+كل|على\\s+كل)\\s+(?:كيلو|كغ|كجم)") to " $1 aed per kg ",
      Regex("(?<=bag is [^\\n]{0,120})(?:كم\\s+(?:ال)?زيادة|كم\\s+(?:أدفع|ادفع|سأدفع))") to " how much over ",
      // Tip then split, dollars and dirhams, weeks or months between dates, working days in a
      // month, a fraction as a decimal and a screen size in inches.
      Regex("(?:بقشيش|إكرامية|اكرامية|تيب|خدمة)\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s+(?:على|من|ل)\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s*[,،]?\\s*(?:و\\s*)?(?:مقسم(?:ة|ه)?|مقسوم(?:ة|ه)?|نقسم(?:ها|ه)?|تقسيم(?:ها|ه)?|قسم(?:ها|ه)?|يقسم|تقسم)\\s+(?:على|بين)\\s+(\\d+)") to " split $2 between $3 with $1% tip ",
      Regex("(?:دفعت|صرفت)\\s+(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s+(?:على|ل|مقابل|في|عن)\\s*(\\d+)\\s+\\S+") to " paid $1 for $2 items ",
      Regex("كم\\s+(?:سعر|ثمن|تكلفة)\\s+(?:ال)?[^\\s\\d]+(?:\\s+(?:الواحدة|الواحد))?(?=\\s|$|[؟?.,،])|كم\\s+(?:لكل\\s+واحد|للواحد|للواحدة|الواحد|الواحدة)") to " how much each ",
      Regex("(?:معي|عندي|لدي|معاي)\\s+(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?") to " i have $1 ",
      Regex("(?:سعر|ثمن)\\s+(?:ال)?[^\\s\\d]+\\s+(?:هو\\s+)?(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?") to " price is $1 ",
      Regex("كم\\s+[^\\s\\d]+\\s+(?:أستطيع|استطيع|يمكنني|أقدر|اقدر)\\s+(?:أن\\s+)?(?:أشتري|اشتري)") to " how many can i buy ",
      Regex("(?:في|كل|ب)\\s*(?:ال)?(?:ليلة|ليله)(?=\\s|$|[؟?.,،])") to " a night ",
      Regex("(?:في|ب)\\s*(?:ال)?(?:أسبوع|اسبوع)(?=\\s|$|[؟?.,،])") to " a week ",
      Regex("متى\\s+(?:يجب\\s+(?:أن|ان)\\s+|لازم\\s+)?(?:أخرج|اخرج|أغادر|اغادر|أطلع|اطلع|أتحرك|اتحرك|أنطلق|انطلق)") to " when do i leave ",
      Regex("(?:رحلتي|طيارتي|موعدي|اجتماعي|الاجتماع|الموعد|الرحلة)\\s+(?:في\\s+)?(?:الساعة\\s+)?(?=\\d)") to " it is at ",
      Regex("كم\\s+(?:أحتاج|احتاج|نحتاج|يلزمني|يلزم)\\s+(?:من\\s+)?(?:ال)?وقت") to " how long ",
      Regex("كل\\s+[^\\s\\d]+\\s+(?:تستغرق|يستغرق|تأخذ|يأخذ|مدتها|مدته|مدة)\\s+") to " each item takes ",
      Regex("(?<=each item takes [^\\n]{0,80})(?<!\\p{L})(?:ل|لـ|ل\\s*ـ)\\s*(\\d+)\\s+(?!دقيقة|دقائق|ساعة|ساعات|يوم|أيام)[^\\s\\d؟?.,،]+") to " for $1 items ",
      Regex("(?<!كم\\s)(?<!كم)(?:وأحتاج|واحتاج|أحتاج|احتاج|ويستغرق|يستغرق|ويأخذ|يأخذ)\\s+") to " i need ",
      Regex("يومين") to " 2 days ",
      Regex("ساعتين") to " 2 hours ",
      Regex("أسبوعين|اسبوعين") to " 2 weeks ",
      Regex("شهرين") to " 2 months ",
      Regex("كم\\s+(?:دولار|دولارا)\\s+(?:في\\s+|هي\\s+|يساوي\\s+|تساوي\\s+)?(\\d[\\d,.]*)\\s*(?:درهم|دراهم)") to " $1 AED to USD ",
      Regex("كم\\s+(?:درهم|درهما|دراهم)\\s+(?:في\\s+|هي\\s+|يساوي\\s+|تساوي\\s+)?(\\d[\\d,.]*)\\s*(?:دولار|دولارا|دولارات)(?:\\s+(?:أمريكي|امريكي))?") to " $1 USD to AED ",
      Regex("(\\d[\\d,.]*)\\s*(?:دولار|دولارا|دولارات)(?:\\s+(?:أمريكي|امريكي))?\\s+(?:إلى|الى|ل|كم|ب)\\s*(?:ال)?(?:درهم|دراهم)") to " $1 USD to AED ",
      Regex("(\\d[\\d,.]*)\\s*(?:درهم|دراهم)\\s+(?:إلى|الى|ل|كم|ب)\\s*(?:ال)?(?:دولار|دولارات)") to " $1 AED to USD ",
      Regex("كم\\s+(?:أسبوعا?|أسابيع|اسبوعا?|اسابيع)\\s+(?:بين|من)\\s+(?=\\d)") to " how many weeks between ",
      Regex("كم\\s+(?:شهرا?|أشهر|اشهر|شهور)\\s+(?:بين|من)\\s+(?=\\d)") to " how many months between ",
      Regex("كم\\s+(?:سنة|سنوات|عاما?|أعوام)\\s+(?:بين|من)\\s+(?=\\d)") to " how many years between ",
      Regex("كم\\s+(?:يوم|يوما|أيام|ايام)\\s+(?:عمل|دوام)\\s+(?:في|ب)\\s+(?:شهر\\s+)?") to " how many working days in ",
      Regex("(?<=working days in )(?:يناير|كانون الثاني)") to "january",
      Regex("(?<=working days in )(?:فبراير|شباط)") to "february",
      Regex("(?<=working days in )(?:مارس|آذار)") to "march",
      Regex("(?<=working days in )(?:أبريل|ابريل|نيسان)") to "april",
      Regex("(?<=working days in )(?:مايو|أيار)") to "may",
      Regex("(?<=working days in )(?:يونيو|حزيران)") to "june",
      Regex("(?<=working days in )(?:يوليو|تموز)") to "july",
      Regex("(?<=working days in )(?:أغسطس|اغسطس|آب)") to "august",
      Regex("(?<=working days in )(?:سبتمبر|أيلول)") to "september",
      Regex("(?<=working days in )(?:أكتوبر|اكتوبر|تشرين الأول)") to "october",
      Regex("(?<=working days in )(?:نوفمبر|تشرين الثاني)") to "november",
      Regex("(?<=working days in )(?:ديسمبر|كانون الأول)") to "december",
      Regex("(\\d+\\s*/\\s*\\d+)\\s*(?:ك|إلى|الى)?\\s*(?:رقم\\s+)?عشري") to " $1 ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:بوصة|إنش|انش)\\s*(?:[,،]?\\s*كم|ب|إلى|الى)\\s*(?:ال)?(?:سم|سنتيمتر)") to " $1 inches in cm ",
      // Sums of the calculator's own kinds, asked in Arabic. These come first, before "بنسبة" and
      // "من" mean something else further down.
      Regex("(?<![\\d.])(\\d{1,2}(?::\\d{2})?)\\s*(?:صباحاً|صباحًا|صباحا|صباح|ص)(?=\\s|$|[؟?.,،])") to "$1 am ",
      Regex("(?<![\\d.])(\\d{1,2}(?::\\d{2})?)\\s*(?:مساءً|مساءا|مساء|م)(?=\\s|$|[؟?.,،])") to "$1 pm ",
      // Landing times, prices a night, and download times.
      Regex("(?:تقلع|تغادر|تنطلق|تبدأ|يبدأ|ينطلق|يغادر|يقلع)\\s+(?:في\\s+)?(?:ال)?(?:الساعة\\s+|ساعة\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)|\\d{1,2}:\\d{2})") to " leaves at $1 ",
      Regex("(?:تستغرق|تأخذ|مدتها|تدوم|مدته|يستغرق|يدوم)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:ساعات|ساعة)\\s*و\\s*(\\d{1,2})\\s*(?:دقيقة|دقائق)") to " takes $1 hours $2 minutes ",
      Regex("(?:تستغرق|تأخذ|مدتها|تدوم|مدته|يستغرق|يدوم)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:ساعات|ساعة)") to " takes $1 hours ",
      Regex("متى\\s+(?:تصل|تهبط|نصل|أصل|اصل|ينتهي|تنتهي|يصل)|(?:في\\s+)?(?:أي|اي)\\s+ساعة\\s+(?:تصل|تهبط|نصل|ينتهي|تنتهي)") to " what time does it arrive ",
      Regex("(?:لليلة|في\\s+الليلة|الليلة\\s+الواحدة|لكل\\s+ليلة)") to " a night ",
      Regex("(\\d+)\\s*(?:ليالي|ليال|ليلة)") to " $1 nights ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:ميجابت|ميغابت|ميجا\\s+بت|ميغا\\s+بت)(?:\\s*(?:في|/)\\s*(?:الثانية|ث))?") to " $1 Mbps ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:جيجابايت|غيغابايت|جيجا|غيغا|جيغا)") to " $1 GB ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*(?:ميجابايت|ميغابايت|ميجا|ميغا)") to " $1 MB ",
      Regex("كم\\s+(?:يستغرق|تستغرق|يأخذ|وقت)\\s+(?:ال)?(?:تنزيل|تحميل|نقل)") to " how long to download ",
      Regex("(?<=download[^\\n]{0,60})بسرعة") to " at ",
      Regex("كم\\s+(?:يوم|أيام|يوما)\\s+عمل\\s+(?:باقية?\\s+)?(?:حتى|إلى|الى|لغاية|على)") to " how many working days until ",
      Regex("رأس\\s+(?:ال)?سنة(?:\\s+(?:ال)?ميلادية)?|(?:ال)?سنة\\s+(?:ال)?جديدة|(?:ال)?عام\\s+(?:ال)?جديد") to " new year ",
      Regex("(?:ال)?كريسماس|عيد\\s+(?:ال)?ميلاد\\s+(?:ال)?مجيد") to " christmas ",
      Regex("(?:ال)?يوم\\s+(?:ال)?وطني(?:\\s+(?:ال)?إماراتي)?") to " national day ",
      Regex("نهاية\\s+(?:ال)?(?:سنة|عام)") to " the end of the year ",
      Regex("(?:ما|أي|اي)\\s+(?:هو\\s+)?(?:ال)?تاريخ\\s+(?:بعد|خلال)\\s+(\\d+)\\s+(?:أسابيع|اسابيع|أسبوع|اسبوع)(?:\\s+من\\s+(?:ال)?يوم)?") to " what date will it be in $1 weeks ",
      Regex("(?:ما|أي|اي)\\s+(?:هو\\s+)?(?:ال)?تاريخ\\s+(?:بعد|خلال)\\s+(\\d+)\\s+(?:أيام|ايام|يوم|يوما)(?:\\s+من\\s+(?:ال)?يوم)?") to " what date will it be in $1 days ",
      Regex("(?:ما|أي|اي)\\s+(?:هو\\s+)?(?:ال)?تاريخ(?:\\s+(?:يوم|في))?(?=\\s+(?:يوم\\s+)?(?:ال)?(?:جمعة|سبت|أحد|احد|إثنين|اثنين|ثلاثاء|أربعاء|اربعاء|خميس))") to " what date is ",
      Regex("(?:ال)?(?:إثنين|اثنين|أثنين)(?:\\s+(?:ال)?(?:قادم|جاي))?") to " monday ",
      Regex("(?:ال)?ثلاثاء(?:\\s+(?:ال)?(?:قادم|جاي))?") to " tuesday ",
      Regex("(?:ال)?(?:أربعاء|اربعاء)(?:\\s+(?:ال)?(?:قادم|جاي))?") to " wednesday ",
      Regex("(?:ال)?خميس(?:\\s+(?:ال)?(?:قادم|جاي))?") to " thursday ",
      Regex("(?:ال)?جمعة(?:\\s+(?:ال)?(?:قادمة|جاية))?") to " friday ",
      Regex("(?:ال)?سبت(?:\\s+(?:ال)?(?:قادم|جاي))?") to " saturday ",
      Regex("(?:الأحد|الاحد)(?:\\s+(?:ال)?(?:قادم|جاي))?(?=\\s|$|[؟?.,،])") to " sunday ",
      Regex("نهاية\\s+(?:ال)?شهر") to " the end of the month ",
      Regex("^\\s*(?:ما|كم)\\s+(?:هو\\s+)?(?:تاريخ\\s+)?اليوم\\s*[؟?]?\\s*$|^\\s*(?:أي|اي)\\s+يوم\\s+(?:هو\\s+)?اليوم\\s*[؟?]?\\s*$") to " what day is it today ",
      Regex("كم\\s+الساعة\\s+(?:الآن\\s+)?(?:في|ب)\\s+") to " what time is it in ",
      Regex("(?:كم|ما)\\s+(?:هي\\s+)?(?:ال)?نسبة(?:\\s+(?:ال)?مئوية)?\\s+(\\d+(?:\\.\\d+)?)\\s+من\\s+(\\d+(?:\\.\\d+)?)") to " $1 is what percent of $2 ",
      Regex("(\\d+(?:\\.\\d+)?)\\s+من\\s+(\\d+(?:\\.\\d+)?)\\s*[,،]?\\s*(?:كم|ما)\\s+(?:هي\\s+)?(?:ال)?نسبة(?:\\s+(?:ال)?مئوية)?") to " $1 is what percent of $2 ",
      Regex("(\\d+(?:\\.\\d+)?\\s*[%٪])\\s+(?:منه|منها|من\\s+ذلك|من\\s+هذا|من\\s+هذه)") to " $1 of it ",
      Regex("(?:بـ|ب|بسعر|على)\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:درهم|دراهم)?\\s*(?:للواحد|لكل\\s+واحد|للقطعة|لكل\\s+قطعة|الواحد|للحبة|الحبة|لكل\\s+حبة)") to " at $1 each ",
      Regex("كم\\s+(?:سعر|ثمن|يكلف|تكلف|تكلفة)\\s+(?=\\d)") to " how much for ",
      Regex("كم\\s+(?:هو\\s+)?(?:ال)?(?:إجمالي|اجمالي)|كم\\s+دفعت|كم\\s+(?:ال)?حساب") to " total ",
      Regex("(?:أنام|نمت|أبدأ|ابدأ|بدأت|أخرج|خرجت|أغادر|غادرت|أطلع|طلعت)(?:\\s+(?:ال)?[^\\s\\d]+)?\\s+(?:(?:في|على)\\s+)?(?:الساعة\\s+)?(?=\\d)") to " start at ",
      Regex("(?:أستيقظ|استيقظ|استيقظت|أصحو|اصحى|صحيت|أنتهي|انتهي|انتهيت|أخلص|خلصت|أصل|وصلت|أرجع|رجعت)(?:\\s+(?:من\\s+)?(?:ال)?[^\\s\\d]+)?\\s+(?:(?:في|على)\\s+)?(?:الساعة\\s+)?(?=\\d)") to " finish at ",
      Regex("كم\\s+ساعة(?!\\s+(?:من|بين|في|ب)\\s)") to " how many hours ",
      Regex("كم\\s+(?:من\\s+)?(?:ال)?وقت") to " how long ",
      Regex("(\\d)\\s+(?:مقسوم(?:ة|ا)?\\s+على|تقسيم)\\s+(?=\\d)") to "$1 divided by ",
      Regex("(\\d)\\s+(?:ناقص|منها|سالب)\\s+(?=\\d)") to "$1 minus ",
      // Adding a percent, a difference, people sharing a bill, a kilo's price from grams and months of a plan.
      Regex("(?:أضف|اضف|أضيف|اضيف|زد)\\s+(\\d[\\d,.]*)\\s*%\\s*(?:إلى|الى|على|ل)\\s*(?=\\d)") to " add $1% to ",
      Regex("(?:ال)?فرق\\s+بين\\s+(\\d[\\d,.]*)\\s*(%?)\\s*(?:درهم|دراهم)?\\s+و\\s*(\\d[\\d,.]*)\\s*(%?)") to " difference between $1$2 and $3$4 ",
      Regex("(\\d+)\\s+(?:أشخاص|اشخاص|أصدقاء|اصدقاء|زملاء)\\s+(?:يتقاسمون|يتشاركون|يقسمون|يتقسمون)\\s+(?:(?:ال)?(?:إيجار|ايجار|فاتورة|مبلغ|حساب)\\s+)?(\\d[\\d,.]*)") to " $1 people share $2 ",
      Regex("اشتراك\\s+(?:ب\\s*)?(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s+(?:لمدة|ل|على)\\s*(\\d+)\\s*(?:شهر|شهرا|أشهر|اشهر|شهور)") to " $2 months of a $1 subscription ",
      Regex("(?:عندما|حين|لما|إذا|اذا|لو)\\s+(?:تكون|يكون|كانت|كان)\\s+(?:الساعة\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\s+(?:في|ب)\\s+") to " when it's $1 in ",
      Regex("(?:إذا|اذا|لو)\\s+(?:وفرت|وفّرت|ادخرت|إدخرت)\\s+(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s+(?:في|كل)\\s+(?:ال)?شهر\\s*[,،]?\\s*كم\\s+(?:شهرا?|أشهر|من\\s+الوقت|مدة)\\s+(?:أحتاج\\s+|احتاج\\s+)?(?:حتى|لكي|كي|ل)\\s*(?:أجمع|اجمع|أوفر|اوفر|يصبح\\s+لدي|أصل\\s+إلى)\\s+(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?") to " if i save $1 a month, how long until i have $2 ",
      Regex("(?:إذا|اذا|لو)\\s+(?:وفرت|وفّرت|ادخرت|إدخرت)\\s+(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s+(?:في|كل)\\s+(?:ال)?أسبوع\\s*[,،]?\\s*كم\\s+(?:أسبوعا?|أسابيع|من\\s+الوقت|مدة)\\s+(?:أحتاج\\s+|احتاج\\s+)?(?:حتى|لكي|كي|ل)\\s*(?:أجمع|اجمع|أوفر|اوفر|يصبح\\s+لدي|أصل\\s+إلى)\\s+(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?") to " if i save $1 a week, how long until i have $2 ",
      Regex("(?:ارتفع|ارتفعت|زاد|زادت|انخفض|انخفضت|نقص|نقصت|تغير|تغيرت|صار|أصبح)\\s+(?:[^\\s\\d]+\\s+){0,2}من\\s+(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s+(?:إلى|الى|ل)\\s*(\\d[\\d,.]*)\\s*(?:درهم|دراهم)?\\s*[,،.]?\\s*(?:كم|ما)\\s+(?:هي\\s+)?(?:ال)?نسبة(?:\\s+(?:ال)?(?:مئوية|زيادة|تغير|انخفاض))?") to " the price went from $1 to $2, what percent ",
      Regex("(?:ال)?نصف\\s+(?=\\d)") to " half of ",
      Regex("(?:ال)?ربع\\s+(?=\\d)") to " a quarter of ",
      Regex("(?:ال)?ثلث\\s+(?=\\d)") to " a third of ",
      Regex("ضعف\\s+(?=\\d)") to " double ",
      Regex("(\\d)\\s*(?:كم|كيلو(?:متر)?)\\s*(?:/\\s*(?:س|ساعة)|في\\s+(?:ال)?ساعة|بال?ساعة)") to "$1 km/h ",
      Regex("(?:^|\\s)(?:ل)?(?:قطع|قيادة|سياقة|السفر|سفر|مشي|المشي)(?=\\s+\\d)") to " cover ",
      Regex("بسرعة|على\\s+سرعة") to " at ",
      Regex("كم\\s+(?:من\\s+)?(?:ال)?وقت\\s+(?:ي|س|ت)?(?:يستغرق|تستغرق|أحتاج|احتاج)?|كم\\s+(?:ي|س)?ستغرق|كم\\s+تستغرق") to " how long ",
      Regex("(?:ما|كم)\\s+(?:هي\\s+)?(?:ال)?سرعة(?:\\s+(?:ال)?متوسطة)?") to " what speed ",
      Regex("كم\\s+(?:مسافة|المسافة)|ما\\s+(?:هي\\s+)?المسافة|إلى\\s+أي\\s+مدى") to " how far ",
      Regex("كم\\s+(?:أسبوعا?|اسبوعا?|أسابيع)\\s+(?:في|ب)\\s+(?:ال)?(?:سنة|عام)") to " how many weeks in a year ",
      Regex("كم\\s+(?:يوما?|أيام)\\s+(?:في|ب)\\s+(?:ال)?(?:سنة|عام)") to " how many days in a year ",
      Regex("(?:ال)?وسيط\\s+(?:[^\\s\\d]+\\s+){0,2}(?=\\d)") to " median of ",
      Regex("(?:في|ب|ل)\\s*(?:ال)?ساعة(?=\\s|$|[؟?.,،])|بالساعة|للساعة") to " an hour ",
      Regex("(\\d[\\d,.]*)\\s*(?:لتر|لترات|ليتر|ليترات|درهم|دراهم|كوب|أكواب|اكواب)\\s+(?=يوميا|يومياً|في\\s+اليوم|باليوم|في\\s+الليلة|بالليلة|لليلة)") to "$1 ",
      Regex("لمدة\\s+(\\d+)\\s*(?:يوما?|أيام|ايام)") to " for $1 days ",
      Regex("لمدة\\s+(\\d+)\\s*(?:ليلة|ليال|ليالي|ليلات)") to " for $1 nights ",
      Regex("(\\d*\\.\\d+)\\s*(?:ك|إلى\\s+|الى\\s+)?(?:نسبة\\s+مئوية|النسبة\\s+المئوية)") to " $1 as a percent ",
      Regex("(\\d*\\.\\d+)\\s*(?:ك|إلى\\s+|الى\\s+)(?:كسر|كسرا)") to " $1 as a fraction ",
      Regex("يوميا|يومياً|في\\s+اليوم|باليوم") to " a day ",
      Regex("(?:^|\\s)(?:أكسب|اكسب|أتقاضى|اتقاضى|أحصل\\s+على)(?=\\s)") to " I earn ",
      Regex("(?:ما\\s+(?:هي\\s+)?|كم\\s+)?(?:ال)?مساحة\\s+(?:[^\\s\\d]+\\s+){0,2}(\\d+(?:\\.\\d+)?)\\s*(?:م|متر|أمتار)?\\s*(?:في|×|x|\\*)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:م|متر|أمتار|مترا)?(?=\\s|$|[؟?.,،])") to " area of $1 m by $2 m ",
      Regex("(?:ما\\s+(?:هو\\s+)?)?رقم\\s+(?:هذا\\s+)?(?:ال)?أسبوع(?:\\s+(?:الحالي|اليوم))?|(?:في\\s+)?(?:أي|اي)\\s+أسبوع\\s+(?:نحن|من\\s+السنة)") to " what week number is it ",
      Regex("كم\\s+(?:بلاطة|بلاط)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:في|×|x)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:سم|سنتيمتر)") to " how many tiles of $1 x $2 cm ",
      Regex("(?:ل|ل?غرفة|لأرضية)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:م|متر)?\\s*(?:في|×|x)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:م|متر|أمتار)(?=\\s|$|[؟?.,،])") to " for a $1 m by $2 m room ",
      Regex("كم\\s+ساعة\\s+(?:من|بين)\\s+") to " hours from ",
      Regex("(\\d(?:\\s*[ap]m)?)\\s+(?:إلى|الى|حتى)\\s+(?=\\d)") to "$1 to ",
      Regex("(\\d)\\s+و\\s*(?=\\d)") to "$1 and ",
      Regex("(\\d)\\s*(?:ساعات|ساعة)") to "$1 hours ",
      Regex("(\\d)\\s*(?:دقائق|دقيقة)") to "$1 minutes ",
      Regex("كم\\s+دقيقة\\s+(?:في|ب)\\s+") to " how many minutes in ",
      Regex("كم\\s+ثانية\\s+(?:في|ب)\\s+") to " how many seconds in ",
      Regex("كم\\s+ساعة\\s+(?:في|ب)\\s+") to " how many hours in ",
      Regex("(?:ال)?متوسط\\s+(?:[^\\s\\d]+\\s+){0,2}(?=\\d)") to " average of ",
      Regex("(?:ال)?مجموع\\s+(?:[^\\s\\d]+\\s+){0,2}(?=\\d)") to " total of ",
      Regex("(?:ال)?متوسط(?=\\s|$|[؟?.,،])") to " average ",
      Regex("(?:ال)?مجموع(?=\\s|$|[؟?.,،])") to " total ",
      Regex("(?:ال)?جذر\\s+(?:ال)?تربيعي\\s+(?:لـ|ل)?\\s*") to " square root of ",
      Regex("(\\d)\\s*(?:هي|هو|تساوي|يساوي)\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s*من\\s+(?:كم|أي\\s+رقم|ماذا)") to "$1 is $2% of what",
      Regex("(?:^|\\s)هل\\s+(?:سنة|عام)?\\s*(\\d{4})\\s+(?:هي\\s+|هو\\s+)?(?:سنة|عام)\\s+كبيس(?:ة|ه)?") to " is $1 a leap year ",
      Regex("كم\\s+(?:يوما?|أيام)\\s+في\\s+(?:شهر\\s+)?(?:فبراير|شباط)\\s*(\\d{4})?") to " how many days in february $1 ",
      Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*من\\s+(?=\\d|درهم|دراهم)") to "$1% of ",
      Regex("زيادة\\s+(?:بنسبة\\s+)?(\\d+(?:\\.\\d+)?)\\s*%\\s+(?:على|في|ل)\\s*") to " a $1% raise on ",
      Regex("خصم\\s+(?:بنسبة\\s+)?(\\d+(?:\\.\\d+)?)\\s*%\\s+(?:على|من)\\s*") to " $1% off ",
      Regex("لتر\\s*(?:لكل|في|/)\\s*(?:ال)?100\\s*(?:كم|كيلو(?:متر)?)") to " l/100km ",
      Regex("(?:كم|كيلو(?:متر)?)\\s*(?:لكل|/)\\s*(?:ال)?لتر") to " km/l ",
      Regex("(\\d)\\s*(?:كم|كيلو(?:متر|مترات)?)(?=\\s|$|[؟?.,،])") to "$1 km ",
      Regex("و?سعر\\s+(?:ال)?لتر") to " price ",
      Regex("(?:ال)?قسط(?:\\s+(?:ال)?شهري)?\\s+(?:ل|على\\s+|لل)?(?:ال)?(?:قرض|تمويل)") to " monthly payment on loan ",
      Regex("(?:ل|لل|ال)?(?:قرض|تمويل)") to " loan ",
      Regex("مكافأة\\s+نهاية\\s+(?:ال)?خدمة|نهاية\\s+(?:ال)?خدمة") to " gratuity ",
      Regex("(?:ال)?راتب(?:ي)?\\s+(?:ال)?أساسي") to " basic salary ",
      Regex("ب?(?:ال)?فائدة|بنسبة|بمعدل") to " at ",
      Regex("لمدة|على\\s+مدى") to " for ",
      Regex("(\\d)\\s*(?:سنوات|سنين|سنة|أعوام|عام)") to "$1 years ",
      Regex("(\\d)\\s*(?:أشهر|شهور|شهرا|شهر)") to "$1 months ",
      Regex("و(?=\\d)") to " and ",
      Regex("(?:يوما?|أيام)\\s+(?:باقية?\\s+)?(?:حتى|لغاية|على|إلى)") to " days until ",
      Regex("(?:باقي|بقي)\\s+على") to " days until ",
      Regex("(?:^|\\s)(?:أي|اي)\\s+يوم\\s+(?:من\\s+(?:أيام\\s+)?الأسبوع\\s+)?(?:يصادف|يوافق|هو|كان|سيكون|يكون)") to " what day is ",
      Regex("(?:^|\\s)ما\\s+(?:هو\\s+)?(?:اليوم|يوم)\\s+(?:الذي\\s+)?(?:يصادف|يوافق|هو|في)?") to " what day is ",
      Regex("ضريبة\\s+القيمة\\s+المضافة|الضريبة|ضريبة") to " VAT ",
      Regex("(?:^|\\s)(?:مع|زائد|شامل)(?=\\s)") to " plus ",
      Regex("دراهم|درهم") to " AED ",
      Regex("(?:ال)?بنزين|(?:ال)?وقود|(?:ال)?ديزل") to " petrol ",
      Regex("تكلفة|كلفة|يكلف|تكلف") to " cost ",
      Regex("(?:ل|ال)?رحلة|(?:ال)?مشوار") to " trip ",
      Regex("ذهابا?\\s+و\\s*(?:إيابا?|عودة)") to " return ",
      Regex("(\\d\\s*%)\\s*من\\s*(?=\\d)") to "$1 of ",
      Regex("(?:^|\\s)كم(?=\\s)") to " how much ",
      Regex("عيد\\s+(?:ال)?فطر") to " eid al-fitr ",
      Regex("عيد\\s+(?:ال)?[أا]ضحى") to " eid al-adha ",
      Regex("رمضان") to " ramadan ",
      Regex("(\\d)\\s*(?:مليون|ملايين)") to "$1 million ",
      Regex("(\\d)\\s*(?:ألف|آلاف|الف)") to "$1 thousand ",
      Regex("(?:ال)?تاريخ\\s+(?:ال)?هجري\\s+(?:لل|ل)?(?:ال)?يوم|(?:تاريخ\\s+)?اليوم\\s+(?:بال|ب|في\\s+ال|ال)?هجري") to " hijri date today ",
      Regex("(?:ال)?تاريخ\\s+(?:ال)?هجري|(?:ال)?هجري") to " hijri ",
      Regex("(\\d)\\s*(?:يوما|يوم|أيام)") to "$1 days ",
      Regex("(\\d)\\s*(?:أسابيع|أسبوعا|أسبوع)") to "$1 weeks ",
      Regex("من\\s+(?:اليوم|الآن)") to " from today ",
      Regex("قبل\\s+(\\d+\\s+(?:days|weeks|months|years))") to " $1 ago ",
      Regex("بعد\\s+(\\d+\\s+(?:days|weeks|months|years))(?!\\s+from)") to " $1 from today ",
    )

  private fun english(text: String): String =
    ARABIC.fold(Calculator.westernDigits(text)) { t, (r, w) -> r.replace(t, w) }
      .replace('،', ',').replace('٫', '.').replace(Regex("\\s+"), " ").trim()

  /** The first sum found in [question], or null. */
  fun find(question: String): Result? {
    if (question.any { it in '\u0600'..'\u06FF' }) {
      // The note quotes the question as asked, not the English it was read as.
      return search(english(question))?.copy(expression = question.trim().trimEnd('؟', '?', '.'))?.let { flightNote(question, it, english(question)) }
    }
    return search(question)?.let { flightNote(question, it, question) }
  }

  private fun flightNote(question: String, r: Result, english: String): Result =
    run {
      // A flight's landing time is by the clock where it left; the local time there may differ.
      val sum = Regex("(?i)\\b\\d{1,2}(?::\\d{2})?(?: [ap]m)? \\+ ").containsMatchIn(r.expression) || Regex("(?i)\\bleaves at\\b").containsMatchIn(english)
      val plain = Regex("^-?\\d+(?:\\.\\d+)?$").matches(r.result)
      val points = PERCENT_POINTS.find(english)
      val part = if (WHOLE_ASK.containsMatchIn(english)) PART_PRICE.find(english) else null
      if (FLIGHT.containsMatchIn(question) && sum && Regex("(?i)\\b[ap]m\\b|:\\d{2}").containsMatchIn(r.result)) {
        r.copy(result = "${r.result} by the clock where it left (the local time where it lands may differ)")
      } else if (points != null && plain) {
        // "5" alone reads as 5%, which is not what the gap between two percents is.
        r.copy(result = "${r.result} percentage points (from ${points.groupValues[1]}% to ${points.groupValues[2]}%)")
      } else if (part != null && plain) {
        val whole = if (part.groupValues[2].lowercase().startsWith("g")) "kg" else "litre"
        r.copy(result = "${r.result} a $whole (${part.groupValues[3]} for ${part.groupValues[1]} ${part.groupValues[2]})")
      } else {
        r
      }
    }

  private val FLIGHT = Regex("(?i)\\b(?:flight|fly|flying|plane|land|lands|landing)\\b|الطائرة|طائرة|تقلع|تهبط|الرحلة الجوية|رحلة الطيران")

  /** "1.2 million" is 1200000, "50k" is 50000, "half of 375" is 0.5 of 375. */
  private val SCALE = Regex("(?i)\\b(\\d+(?:\\.\\d+)?)\\s*(million|mln|billion|bn|thousand|k)(?![\\p{L}])")
  private val SHARE_WORD =
    Regex("(?i)\\b(half|a half|a quarter|quarter|a third|one third|two thirds|three quarters|double|twice|triple)\\s+(?:of\\s+)?(?=\\d)")

  internal fun plainNumbers(text: String): String {
    val degrees = Regex("(?i)(\\d)\\s*(?:degrees?|deg|°)\\s*(celsius|centigrade|fahrenheit|c|f)\\b").replace(text, "$1 $2")
    val scaled =
      SCALE.replace(degrees) { m ->
        val factor =
          when (m.groupValues[2].lowercase()) {
            "million", "mln" -> "1000000"
            "billion", "bn" -> "1000000000"
            else -> "1000"
          }
        java.math.BigDecimal(m.groupValues[1]).multiply(java.math.BigDecimal(factor)).stripTrailingZeros().toPlainString()
      }
    return SHARE_WORD.replace(scaled) { m ->
      when (m.groupValues[1].lowercase()) {
        "half", "a half" -> "1/2 of "
        "a quarter", "quarter" -> "1/4 of "
        "a third", "one third" -> "1/3 of "
        "two thirds" -> "2/3 of "
        "three quarters" -> "3/4 of "
        "double", "twice" -> "2 * "
        else -> "3 * "
      }
    }
  }

  private val WORKING = Regex("(?i)\\b(?:working|work|business) days?\\b")

  /**
   * Days with a name become dates: "days until Christmas" is "days until 2026-12-25". "Working days
   * until 31 January" counts from today, "days until my birthday on 15 March" is "days until 15
   * March", and "what day is it today" asks for today's weekday.
   */
  internal fun namedDays(text: String, today: java.time.LocalDate = java.time.LocalDate.now()): String {
    fun next(month: Int, day: Int): java.time.LocalDate {
      val d = java.time.LocalDate.of(today.year, month, day)
      return if (d.isBefore(today)) d.plusYears(1) else d
    }
    var t = text
    t = Regex("(?i)\\b(until|till|to|before|for)\\s+(?:my|our|his|her|their|the)\\s+[a-z' ]{2,25}?\\s+(?:on|which is on|is on)\\s+(?=\\d|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)").replace(t, "$1 ")
    t = Regex("(?i)\\b(until|till|to|before|for|left until|left to)\\s+(?:the\\s+)?(?:new year'?s?(?:\\s+day)?|new years? eve)").replace(t) { m ->
      m.groupValues[1] + " " + (if (m.value.lowercase().contains("eve")) next(12, 31) else next(1, 1)).toString()
    }
    t = Regex("(?i)\\b(until|till|to|before|for|left until|left to)\\s+christmas(?:\\s+day)?").replace(t) { m -> m.groupValues[1] + " " + next(12, 25) }
    t = Regex("(?i)\\b(until|till|to|before|for|left until|left to)\\s+(?:the\\s+)?(?:uae\\s+)?national day").replace(t) { m -> m.groupValues[1] + " " + next(12, 2) }
    t = Regex("(?i)\\b(until|till|to|before)\\s+(?:the\\s+)?end of (?:the |this )?year|\\bleft in (?:the|this) year").replace(t) { m ->
      (if (m.value.lowercase().startsWith("left")) "until " else m.groupValues[1] + " ") + java.time.LocalDate.of(today.year, 12, 31)
    }
    t = Regex("(?i)\\b(until|till|to|before)\\s+(?:the\\s+)?end of (?:the |this )?month|\\bleft in (?:the|this) month").replace(t) { m ->
      (if (m.value.lowercase().startsWith("left")) "until " else m.groupValues[1] + " ") + today.withDayOfMonth(today.lengthOfMonth())
    }
    t = Regex("(?i)\\bdays\\s+(?:are\\s+)?left\\s+until\\b").replace(t, "days until")
    t = Regex("(?i)\\bhow many weeks (until|till|to|before)\\b").replace(t, "how many days $1")
    t = Regex("(?i)\\b((?:working|work|business) days)\\s+(?:are\\s+)?(?:left\\s+)?(?:until|till|to|before)\\s+").replace(t, "$1 between ${today} and ")
    // "What date is next Friday?", "how many days until Friday?": the coming one, a week on if
    // today is that day and it says "next". Only in a question about dates, so "my meeting on
    // Friday at 3 …" is left alone.
    if (Regex("(?i)\\b(?:what(?:'s| is)? (?:the )?date|what day|which date|how many days|days (?:until|till|left|to)|date (?:is|will))").containsMatchIn(t)) {
      t = Regex("(?i)\\b(?:(this|next|coming|on|until|till|by|to)\\s+)?(?:the\\s+)?(?:coming\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b").replace(t) { m ->
        val day = java.time.DayOfWeek.valueOf(m.groupValues[2].uppercase())
        var d = today.with(java.time.temporal.TemporalAdjusters.nextOrSame(day))
        if (d == today && m.groupValues[1].lowercase() != "this") d = d.plusWeeks(1)
        val lead = m.groupValues[1].lowercase().let { if (it in setOf("until", "till", "by", "to")) "$it " else "" }
        lead + d.toString()
      }
      t = Regex("(?i)^\\s*(?:what|which)(?:'s| is)?\\s+(?:the\\s+)?date\\s+(?:is\\s+(?:it\\s+)?)?(?:on\\s+)?(?=\\d{4}-)").replace(t, "what day is ")
    }
    t = Regex("(?i)\\b(?:what|which)\\s+day\\s+(?:is|does)\\s+(?:the\\s+)?(christmas(?:\\s+day)?|new year'?s?\\s+eve|new year'?s?(?:\\s+day)?|(?:uae\\s+)?national day)(?:\\s+(?:fall\\s+)?on)?(?:\\s+this\\s+year)?").replace(t) { m ->
      val name = m.groupValues[1].lowercase()
      val d = when {
        name.startsWith("christmas") -> next(12, 25)
        name.contains("eve") -> next(12, 31)
        name.startsWith("new year") -> next(1, 1)
        else -> next(12, 2)
      }
      "what day is $d"
    }
    // "What date will it be in 3 weeks?": that many days from today.
    t = Regex("(?i)^\\s*what\\s+(?:date|day)\\s+(?:will\\s+it\\s+be|is\\s+it)\\s+in\\s+(\\d+)\\s+(day|week)s?\\b").replace(t) { m ->
      val n = m.groupValues[1].toLong() * (if (m.groupValues[2].lowercase() == "week") 7 else 1)
      "$n days from today"
    }
    t = Regex("(?i)^\\s*(?:what(?:'s| is)\\s+)?(?:the\\s+)?(?:date|day)\\s+(?:is\\s+it\\s+)?today|^\\s*what\\s+day\\s+is\\s+(?:it\\s+)?today|^\\s*(?:what(?:'s| is)\\s+)?today'?s\\s+date|^\\s*what\\s+day\\s+is\\s+it(?=\\s*\\??\\s*$)").replace(t, "what day is $today")
    return t
  }

  private const val CLOCK = "\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|a\\.m\\.|p\\.m\\.)?"
  private val SLEEP_WAKE =
    Regex(
      "(?i)\\b(?:sleep|slept|go to bed|went to bed|start(?:ed)?|leave|left|begin|began)(?:\\s+(?!at\\b)[a-z]+)?\\s+(?:at\\s+)?($CLOCK)\\b" +
        ".*?\\b(?:wake up|woke up|wake|get up|got up|finish(?:ed)?|end(?:ed)?|arrive[d]?|stop(?:ped)?)(?:\\s+(?!at\\b)[a-z]+)?\\s+(?:at\\s+)?($CLOCK)",
    )
  private val HOW_LONG = Regex("(?i)\\bhow (?:long|many hours|many minutes|much time)\\b")
  private val LIST_THEN_AVERAGE =
    Regex(
      "(?i)\\b(\\d+(?:\\.\\d+)?(?:(?:\\s*,\\s*|,?\\s+and\\s+)\\d+(?:\\.\\d+)?)*(?:,?\\s+and\\s+\\d+(?:\\.\\d+)?))\\b" +
        "[^?\\d]{0,40}?\\b(?:what(?:'s| is) )?(?:the |their |my |our )?(average|mean|total|sum)\\b",
    )
  private val AVERAGE_NOUN =
    Regex("(?i)\\b(average|mean|total|sum) (?:age|ages|score|scores|mark|marks|grade|grades|price|prices|cost|costs|height|weight|time|times|speed|temperature) of\\b")
  private val WORD_SIGN = Regex("(?i)(?<=\\d)\\s+(plus|minus|divided by)\\s+(?=\\d)")

  private val EACH_ITEM =
    Regex("(?i)\\b(\\d+)\\s+(?:[^\\s\\d,]+\\s+){1,3}?(?:at|for|@)\\s*(?:aed\\s*|dhs\\s*)?(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:aed|dhs|dirhams?)?\\s+(?:each|apiece|a piece|per piece)\\b")
  private val TOTAL_ASK = Regex("(?i)\\b(?:total|altogether|in all|all together|how much (?:is|did|do|will|in|for)|what (?:did|do|will|should) i (?:pay|owe))\\b")
  private val SPLIT_NOUN =
    Regex("(?i)\\bsplit\\s+(\\d[\\d,]*(?:\\.\\d+)?\\s*(?:aed|dhs|dirhams?)?)\\s+(?:(?!between|among|by|for\\b)[a-z]+\\s+){1,2}(between|among|by)\\b")
  private const val NUM = "\\d+(?:,\\d{3})*(?:\\.\\d+)?"
  private val WHAT_PERCENT = Regex("(?i)\\bwhat\\s+(?:percent(?:age)?|%)\\s+(?:is|are|was)\\s+($NUM)\\s+(?:of|out of|from|in)\\s+($NUM)")
  private val WHAT_PERCENT_OF = Regex("(?i)\\bwhat\\s+(?:percent(?:age)?|%)\\s+of\\s+($NUM)\\s+(?:is|are|was)\\s+($NUM)")
  private val OUT_OF_PERCENT =
    Regex("(?i)\\b($NUM)\\s+(?:out of|of)\\s+($NUM)\\b[^?\\d]{0,40}?\\b(?:as\\s+a|in|what(?:'s| is)?(?:\\s+the)?|which)\\s+(?:percent(?:age)?|%)[^?]*")
  private val OF_IT = Regex("(?i)($NUM\\s*%)\\s+of\\s+(?:it|that|this|them)\\b")
  private val BARE_OF = Regex("^\\s*\\d[\\d,]*(?:\\.\\d+)?\\s+of\\s+\\d[\\d,]*(?:\\.\\d+)?\\s*$")
  private val TRAILING_PURPOSE = Regex("(?i)(?:\\s+|,\\s*)(?:for (?:my|the|a|an|our) [a-z ]{2,20}|please|thanks|thank you|rounded(?: off)?)\\s*([?.!]?)\\s*$")

  /**
   * Everyday wordings rewritten into the forms the calculator knows: "I sleep at 11:30 pm and
   * wake up at 6:15 am, how long" is "how long from 11:30 pm to 6:15 am"; "my kids are 4, 7 and
   * 10, what's their average age" is "average of 4, 7 and 10"; "1/3 plus 1/4" is "1/3 + 1/4".
   */
  /** "1 day and 7 hours", "2 hours, 30 minutes": parts of one length of time. */
  private val TIME_PART = Regex("(?i)(\\d+(?:\\.\\d+)?)\\s*(weeks?|days?|hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b")
  private val TIME_PARTS =
    Regex("(?i)\\d+(?:\\.\\d+)?\\s*(?:weeks?|days?|hours?|hrs?|minutes?|mins?|seconds?|secs?)(?:\\s*(?:,|and|,\\s*and)?\\s*\\d+(?:\\.\\d+)?\\s*(?:weeks?|days?|hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b)+")
  private val TIME_TARGET = Regex("(?i)\\b(?:in|to|into) (?:weeks|days|hours|minutes|seconds)\\b|^\\s*how many (?:weeks|days|hours|minutes|seconds)\\b")
  private val SECONDS = mapOf("w" to 604800L, "d" to 86400L, "h" to 3600L, "m" to 60L, "s" to 1L)
  private val UNIT_NAME = mapOf("w" to "weeks", "d" to "days", "h" to "hours", "m" to "minutes", "s" to "seconds")

  /** "18% tip on 260 split between 4" is "260 split between 4 with 18% tip". */
  private val TIP_THEN_SPLIT =
    Regex("(?i)(\\d+(?:\\.\\d+)?)\\s*%\\s*(tip|service(?: charge)?)\\s+(?:on|for|of)\\s+(?:an?\\s+|the\\s+|my\\s+|our\\s+)?(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:bill|meal|dinner|lunch|check|tab)?\\s*,?\\s*(?:and\\s+)?split(?:\\s+it)?\\s+(?:between|among|by|in|into|for)\\s+(\\d+)")

  /** "What day of the week was I born on 1992-07-15?" is "what day is 1992-07-15". */
  private val DAY_ON = Regex("(?i)\\bwhat day(?: of the week)? (?:was|is|will|did|does)\\b[^?\\d]{0,40}?\\bon\\s+(?=\\d|[a-z]+ \\d)")

  /** "I paid 450 for 3 tickets, how much per ticket?" is "450 / 3". */
  private val PER_ITEM =
    Regex("(?i)\\b(?:paid|spent|cost|costs|costing|was|were|is|for)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:for|on)\\s+(\\d+)\\s+[a-z]+.{0,30}?\\bhow much\\b.{0,25}?\\b(?:per|each|a piece|apiece|for one|for each|one)\\b")

  /** "A pizza costs 45 and I have 200, how many can I buy?" */
  private val AFFORD_ASK =
    Regex("(?i)\\b(?:costs?|is|are|at|for)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?(?:\\s+each)?\\b.{0,40}?\\bi (?:have|got|only have)\\s+(?:aed\\s*)?($NUM).{0,30}?\\bhow many\\b")
  private val AFFORD_ASK_FIRST =
    Regex("(?i)\\bi (?:have|got|only have)\\s+(?:aed\\s*)?($NUM)\\b.{0,60}?\\b(?:costs?|is|are|at)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?(?:\\s+each)?\\b.{0,30}?\\bhow many\\b")

  /** "I sleep 7 hours a night, how many hours a week?" is "7 * 7". */
  private val DAILY_TO =
    Regex("(?i)($NUM)\\s*([a-z]+(?:\\s+(?:of\\s+)?[a-z]+){0,2})?\\s+(?:a|per|each|every)\\s+(?:night|day)\\b.{0,40}?\\bhow (?:many|much)(?:\\s+[a-z]+)?\\s+(?:a|per|in a|each|every)\\s+(week|month|year)\\b")

  private val DAILY_PRICE =
    Regex("(?i)\\b(?:at|for|@|costs?|is)\\s*(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:each|apiece|a piece|a cup|a time)?\\b")

  /** "My rent is 7500 a month, how much is that per day?" is "7500 * 12 / 365". */
  private val MONTH_TO_DAY =
    Regex("(?i)($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:a|per|each|every)\\s+month\\b.{0,40}?\\b(?:a|per|each|every)\\s+day\\b")

  /** "3499 AED in 6 instalments, how much each month?" is "3499 / 6". */
  private val INSTALMENTS =
    Regex("(?i)($NUM)\\s*(?:aed|dhs|dirhams?)?\\b[^?!\\d]{0,40}?\\b(?:in|over|into|by|with|pay|paying|split into)\\s+(\\d+)\\s+(?:equal\\s+|monthly\\s+)?(?:instal?lments?|monthly payments|payments|cheques|checks|post-dated cheques)\\b")

  /** "28 students and 4 groups, how many in each group?" is 28 shared into 4. */
  private val INTO_GROUPS =
    Regex("(?i)(?<![\\d.])(\\d+)\\s+(?:students|people|kids|children|players|guests|employees|staff|workers)\\b[^?!\\d]{0,30}?(\\d+)\\s+(groups|teams|tables|cars|rooms|buses|classes)\\b[^?!]{0,20}?\\bhow many\\b[^?!]{0,20}?\\b(?:each|every|per|a)\\s+(?:group|team|table|car|room|bus|class)\\b")

  /** "3 meetings of 45 minutes and 2 of 30 minutes" is 3 * 45 + 2 * 30 minutes. */
  private val BATCH_DURATION =
    Regex("(?i)(?<![\\d.:])(\\d+)\\s+(?:[a-z]+\\s+)?(?:of|lasting|at)\\s+(\\d+(?:\\.\\d+)?)\\s*(minutes?|mins?|hours?|hrs?)\\b")

  /** "My battery is at 35% and drops 10% an hour, how long until it is empty?" */
  private val BATTERY =
    Regex("(?i)\\bbattery\\b[^?!\\d]{0,20}(\\d+(?:\\.\\d+)?)\\s*%[^?!\\d]{0,30}?\\b(?:drops?|goes down|loses?|uses?|drains?|falls?)\\s+(?:by\\s+)?(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:an|a|per|every|each)\\s+hour\\b")

  /** "I was born in 1992, when do I turn 40?" is "1992 + 40". */
  private val TURN_AGE =
    Regex("(?i)\\bborn in\\s+((?:19|20)\\d\\d)\\b[^?!\\d]{0,30}?\\b(?:when|what year|which year)\\b[^?!\\d]{0,20}?\\b(?:turn|be|reach)\\s+(\\d{1,3})\\b")

  /** "A car costs 85000 and I pay 20% down" is "20% of 85000". */
  private val DOWN_PAYMENT =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\b[^?!\\d]{0,40}?\\b(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:down|deposit|down ?payment|advance|upfront|up front)\\b")

  /** "If a train goes 300 km in 2.5 hours, what's its speed?" is "speed for 300 km in 2.5 hours". */
  private val SPEED_ASK = Regex("(?i)\\b(?:speed|how fast|km/h|kmh|average speed)\\b")
  private val DISTANCE_IN_TIME = Regex("(?i)($NUM\\s*(?:km|kms|kilomet(?:re|er)s?|miles?)\\s+in\\s+\\d+(?:\\.\\d+)?\\s*(?:hours?|hrs?|minutes?|mins?)(?:\\s+(?:and\\s+)?\\d+\\s*(?:minutes?|mins?))?)")

  /** "I save 50 a week, how much in a year?" is "50 * 52". */
  private val WEEKLY_TO =
    Regex("(?i)($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:a|per|each|every)\\s+week\\b.{0,40}?\\bhow (?:much|many)(?:\\s+[a-z]+)?\\s+(?:in a|a|per|each|every|in one)\\s+(year|month)\\b")

  /** "My flight is at 3 pm, I need 2 hours at the airport, when do I leave?" is "3 pm - 2 hours". */
  private val LEAVE_BEFORE =
    Regex("(?i)\\bat\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\b.{0,60}?\\b(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|minutes?|mins?)\\b(?:\\s+(?:and\\s+)?(\\d+)\\s*(minutes?|mins?))?.{0,50}?\\bwhen (?:do|should|must|shall|will) (?:i|we) (?:leave|go|start|set off|head out|wake up)\\b")

  /** "7 percent of 1,250,000" is "7% of 1,250,000"; it was once read as "7 as a percent of". */
  private val PERCENT_WORD = Regex("(?i)(\\d)\\s*(?:percent|per cent)\\b")

  /** "reverse VAT on 1050" and "1050 minus VAT" take the VAT back out: "1050 including VAT". */
  private val REVERSE_VAT =
    Regex("(?i)\\b(?:reverse vat|remove (?:the )?vat|take (?:the )?vat out|vat (?:inside|included in))\\s+(?:on|from|of|in)?\\s*(?:aed\\s*)?($NUM)")
  private val MINUS_VAT = Regex("(?i)($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:minus|before|less|excluding|ex|net of) vat\\b")

  /** "divide 1000 by 7", "multiply 45 by 12", "subtract 30 from 200", "add 15 and 27". */
  private val VERB_SUM =
    Regex("(?i)\\b(divide|multiply|subtract|add)\\s+($NUM)\\s+(by|and|from|to|with)\\s+($NUM)\\b")
  private val POWER_WORD = Regex("(?i)(\\d)\\s+(squared|cubed)\\b")

  /** Circles and rectangles: "area of a circle with radius 5", "perimeter of a 10 by 4 rectangle". */
  private val CIRCLE =
    Regex("(?i)\\b(area|circumference|perimeter) of (?:a |the )?circle (?:with (?:a )?|of |whose )?(radius|diameter)\\s*(?:of |is |=\\s*)?($NUM)")
  private val RECT_PERIMETER =
    Regex("(?i)\\bperimeter of (?:a |the )?(?:rectangle |room |garden |plot |field )?(?:of |that is )?($NUM)\\s*(?:m|cm|ft|feet|metres?|meters?)?\\s*(?:by|x|×)\\s*($NUM)")

  /** "how many days old am I if I was born on 1995-03-10" is "days since 1995-03-10". */
  private val DAYS_OLD = Regex("(?i)\\bhow many (?:days|weeks) old am i\\b.{0,30}?\\b(?:born|birthday is|birthday was)\\b(?:\\s+(?:on|in))?\\s*")

  /** "20% off 150 plus VAT": the discount first, then VAT on what is left. */
  private val OFF_THEN_VAT =
    Regex("(?i)(\\d+(?:\\.\\d+)?)\\s*%\\s*off\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:plus|with|and|\\+|then add|then)\\s+(?:the\\s+)?(\\d+(?:\\.\\d+)?\\s*%\\s*)?vat\\b")

  /** "I earn 12000 a month and spend 8500, how much do I save a year?" */
  private val SAVE_PER =
    Regex("(?i)\\b(?:earn|make|get|salary is|income is|take home)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:a|per|each|every)\\s+month\\b.{0,30}?\\bspend\\s+(?:aed\\s*)?($NUM)\\b.{0,40}?\\bsave\\b.{0,10}?\\b(?:a|per|in a|each|every)\\s+(month|year)\\b")

  /** "12 km per litre and petrol is 2.85, how much for 300 km?" is a fuel cost. */
  private val EFFICIENCY = Regex("(?i)($NUM)\\s*(?:km per (?:liter|litre)|km/l|kmpl|kilomet(?:re|er)s? per (?:liter|litre)|km (?:to|on) a (?:liter|litre))")
  private val FUEL_PRICE = Regex("(?i)\\b(?:petrol|fuel|gas|diesel|super|special)\\s+(?:is|costs?|at|price is|price)\\s+(?:aed\\s*)?($NUM)")
  private val TRIP_KM = Regex("(?i)\\b(?:for|drive|driving|trip of|journey of|travel)\\s+(?:a\\s+)?($NUM)\\s*(?:km|kms|kilomet(?:re|er)s?)\\b")

  /** "2 eggs per cake, how many eggs for 7 cakes?" is "2 * 7". */
  /** "Electricity costs 0.38 per kWh, how much for 450 kWh?" is "0.38 * 450". */
  private val UNIT_PRICE =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?|fils)?\\s*(?:per|a|an|each|/|for (?:one|1|each|every))\\s+(kwh|units?|litres?|liters?|kg|kilos?|hours?|nights?|days?|kms?|gb|minutes?|sqm|square met(?:re|er)s?|met(?:re|er)s?|sq ?ft|square feet|kilowatt hours?)\\b")
  private val UNIT_PRICE_ASK = Regex("(?i)\\btotal\\s*\\?|\\b(?:what(?:'s| is) the total|in total)\\b|\\b(?:how much|what(?:'s| is| will be| would be)? the (?:cost|bill|total|price)|cost of|total cost|what will it cost|what would it cost)\\b|,\\s*(?:for\\s+)?\\d+(?:\\.\\d+)?\\s*(?:kms?|kilomet\\w*)\\s*\\?\\s*$")

  /** "The flight leaves at 2:45 pm and takes 7 hours 20 minutes, what time does it land?" is "2:45 pm + 7 hours 20 minutes". */
  private val LEAVES_TAKES =
    Regex("(?i)\\b(?:leaves?|leaving|departs?|departing|starts?|starting|begins?|takes off|set off|sets off|left|started)\\s+(?:(?:work|my shift|the shift|school|class|the class|the meeting)\\s+)?(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)|\\d{1,2}:\\d{2})\\b.{0,30}?\\b(?:takes|lasts|is|will take|will last|it's|for|work|works|study|stay|drive|sleep)\\s+(?:about\\s+|for\\s+)?(\\d+(?:\\.\\d+)?\\s*(?:hours?|hrs?|h)(?:\\s*(?:and\\s*)?\\d{1,2}\\s*(?:minutes?|mins?))?|\\d+\\s*(?:minutes?|mins?))\\b")
  /** "a meeting at 3:15 pm that lasts 1 hour 45 minutes, when does it end?" is "3:15 pm + 1 hour 45 minutes". */
  private val AT_TIME_LASTS =
    Regex("(?i)\\bat\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)|\\d{1,2}:\\d{2})\\b.{0,30}?\\b(?:lasts?|takes?|runs?|will last|will take|goes on)\\s+(?:about\\s+|for\\s+)?(\\d+(?:\\.\\d+)?\\s*(?:hours?|hrs?|h)(?:\\s*(?:and\\s*)?\\d{1,2}\\s*(?:minutes?|mins?))?|\\d+\\s*(?:minutes?|mins?))\\b")
  private val ARRIVE_ASK = Regex("(?i)\\b(?:what time|when)\\b.{0,30}\\b(?:land|arrive|arrival|get there|reach|finish|end|be done|be back|over)\\b|\\b(?:arrival|landing|finish|end) time\\b")

  /** "Add 15% to 800" is "800 + 15%". */
  private val ADD_PERCENT = Regex("(?i)\\badd\\s+($NUM)\\s*%\\s+(?:to|on)\\s+(?:aed\\s*)?($NUM)\\b")
  /** "The difference between 4500 and 3875" is "4500 - 3875". */
  private val DIFFERENCE = Regex("(?i)\\bdifference\\s+between\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+and\\s+(?:aed\\s*)?($NUM)\\b(?!\\s*%)")
  /** "3 people share 1250 AED rent" and "water bill 180 split between 3 flatmates" are "split 1250 between 3". */
  private val SHARE_PEOPLE =
    Regex("(?i)\\b(\\d+)\\s+(?:people|persons|friends|flatmates|roommates|of us|colleagues)\\s+(?:share|split|divide)\\s+(?:a\\s+|the\\s+)?(?:aed\\s*)?($NUM)")
  private val SPLIT_AFTER = Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:split|shared)\\s+(?:equally\\s+)?(?:between|among)\\s+(\\d+)\\b")
  /** "A pack of 24 bottles costs 18 AED, price per bottle?" is "18 / 24". */
  private val PACK_PRICE =
    Regex("(?i)\\b(?:pack|box|bag|set|carton|case|crate|tray|bundle|roll)\\s+of\\s+(\\d+)\\s+([a-z]+?)(?:e?s)?\\s+(?:costs?|is|for|at|sells for|priced at)\\s+(?:aed\\s*)?($NUM)")
  private val EACH_ASK = Regex("(?i)\\b(?:per|each|a piece|apiece|for one|one|a single)\\b")
  /** "12 months of a 49 AED subscription" is "49 * 12". */
  private val MONTHS_OF =
    Regex("(?i)\\b(\\d+)\\s+months?\\s+of\\s+(?:a|an|the|my)?\\s*(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:a month\\s+|monthly\\s+)?(?:subscription|plan|membership|package|bill)")

  /** "The difference between 20% and 25%" is 5 percentage points, not 25%. */
  private val PERCENT_POINTS = Regex("(?i)\\bdifference\\s+between\\s+($NUM)\\s*%\\s+and\\s+($NUM)\\s*%")
  /** "2.5 litres of paint per room and I have 4 rooms" is "2.5 * 4". */
  private val PER_HAVE =
    Regex("(?i)(?<![\\d.])($NUM)\\s+([a-z]+)\\s+(?:of\\s+[a-z]+\\s+)?(?:per|for each|for every|each)\\s+([a-z]+?)(?:e?s)?\\b.{0,40}?\\b(?:have|got|there are|need|for)\\s+($NUM)\\s+\\3(?:e?s)?\\b")
  private val AMOUNT_ASK = Regex("(?i)\\b(?:how many|how much|total|altogether|in all)\\b")
  /** "250 g costs 6 AED, how much is 1 kg?" is "6 / 250 * 1000". */
  private val PART_PRICE =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(g|grams?|ml|millilit(?:re|er)s?)\\s+(?:of\\s+[a-z ]{1,20}?\\s+)?(?:costs?|is|are|for|at|sells? for)\\s+(?:aed\\s*)?($NUM)")
  private val WHOLE_ASK = Regex("(?i)\\b(?:1|one|a)\\s*(kg|kilos?|kilograms?|lit(?:re|er)s?|l)\\b")

  /** Words a unit is written as, so "3.5 m" counts as metres and "2 hrs" as hours. */
  private fun unitWords(unit: String): String = when {
    unit.startsWith("met") -> "met[a-z]*|m"
    unit.startsWith("lit") -> "lit[a-z]*|l"
    unit.startsWith("hour") -> "hour[a-z]*|hrs?|h"
    unit.startsWith("kg") || unit.startsWith("kilo") -> "kg|kilo[a-z]*"
    unit.startsWith("km") -> "km[a-z]*|kilomet[a-z]*"
    else -> "${Regex.escape(unit)}[a-z]*"
  }

  /** "My battery lasts 14 hours, I've used 5 hours 20 minutes, how long left?" is "14 hours - 5 hours 20 minutes". */
  private const val DUR = "\\d+(?:\\.\\d+)?\\s*(?:hours?|hrs?)(?:\\s*(?:and\\s*)?\\d+\\s*(?:minutes?|mins?))?|\\d+\\s*(?:minutes?|mins?)"
  private val LASTS_USED =
    Regex("(?i)\\b(?:lasts?|takes?|is|runs? for|have|has)\\s+(?:about\\s+)?($DUR)\\b.{0,40}?\\b(?:used|done|spent|watched|been|gone|finished|driven|worked)\\s+(?:for\\s+)?($DUR)\\b.{0,30}?\\b(?:left|remaining|to go|remain)\\b")

  /** "3 coffees at 18 and 2 cakes at 22" is "3 * 18 + 2 * 22" (two or more items). */
  private val ITEM_AT = Regex("(?i)(?<![\\d.])(\\d+)\\s+([a-z]+?s)\\s+(?:at|for|@)\\s*(?:aed\\s*)?($NUM)\\b(?!\\s*(?:%|each|apiece|per|a\\s|an\\s))")
  /** "My flight is at 2:45 am, I need to be there 3 hours early" is "3 hours before 2:45 am". */
  private val EARLY =
    Regex("(?i)\\b(?:at|is|leaves|starts|boards)\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\b.{0,50}?\\b(\\d+(?:\\.\\d+)?\\s*(?:hours?|hrs?|minutes?|mins?)(?:\\s*(?:and\\s*)?\\d+\\s*(?:minutes?|mins?))?)\\s+(?:early|earlier|before|ahead)\\b")
  private val WHEN_ASK = Regex("(?i)\\b(?:when|what time)\\b")
  /** Fees added to a price per day or night: "plus 200 insurance". */
  private val ADDED_FEE =
    Regex("(?i)\\b(?:plus|\\+|and|with)\\s+(?:a\\s+|an\\s+)?(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:for\\s+)?(?:the\\s+)?(?:insurance|fee|fees|deposit|delivery|service charge|service|cleaning|parking|booking fee|admin fee|tip)\\b")
  /** A starting charge before a price per km: "12 AED plus 2.2 per km". */
  private val BASE_PLUS =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:plus|\\+|and then|then|and)\\s+(?:aed\\s*)?$NUM\\s*(?:aed|dhs|dirhams?|fils)?\\s*(?:per|a|an|/)\\s+(?:kwh|units?|kms?|kilomet\\w*|minutes?|hours?|kg|kilos?|litres?|liters?|nights?|days?|gb)\\b")
  /** "A car loses 15% of its value each year, worth after 3 years?" is "round(90000 * (1 - 15/100)^3, 2)". */
  private val LOSES_YEARLY =
    Regex("(?i)\\b(?:loses?|depreciates?|drops?|falls?|goes down|decreases?|declines?)\\s+(?:by\\s+)?(\\d+(?:\\.\\d+)?)\\s*%\\s+(?:of its value\\s+|in value\\s+)?(?:a|per|each|every)\\s+year\\b")
  private val AFTER_YEARS = Regex("(?i)\\b(?:after|in|over)\\s+(\\d+)\\s+years?\\b")
  /** "My battery drops 12% an hour, how long will 80% last?" */
  private val BATTERY_LAST =
    Regex("(?i)\\b(?:drops?|goes down|loses?|uses?|drains?|falls?)\\s+(?:by\\s+)?(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:an|a|per|every|each)\\s+hour\\b[^?!]{0,30}?\\bhow long\\b[^?!\\d]{0,20}(\\d+(?:\\.\\d+)?)\\s*%")
  /** "15% of 2400 plus 5% VAT" is "2400 * 15 / 100 + 5%". */
  private val PERCENT_OF_PLUS =
    Regex("(?i)(?<![\\d.])(\\d+(?:\\.\\d+)?)\\s*%\\s+of\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:plus|with|\\+|and|including)\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:vat|tax)\\b")
  /** "I earn 45 AED an hour, how much for 37.5 hours?" is "45 * 37.5". */
  private val HOURLY_FOR =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:an|a|per)\\s+hour\\b[^?!\\d]{0,30}?\\bfor\\s+($NUM)\\s*(?:hours?|hrs?)\\b")
  /** "I paid 180 for 4 people, how much does one person owe?" is "split 180 between 4". */
  private val PAID_FOR_PEOPLE =
    Regex("(?i)\\b(?:paid|spent|cost|costs|came to|was)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+for\\s+(?:the\\s+)?(\\d+)\\s+(?:people|persons|of us|friends|guests|flatmates|roommates|colleagues)\\b")
  private val PERSON_ASK = Regex("(?i)\\b(?:each|per person|one person|a person|everyone|every person|owes?|share)\\b")
  /** "My salary is 12000 and rent is 4500, what percent goes on rent?" */
  private val GOES_ON_PERCENT =
    Regex("(?i)\\bwhat\\s+(?:percent(?:age)?|%|part|share)\\s+(?:of it\\s+|of my money\\s+)?(?:goes|is spent|do i spend|i spend|is)\\s+(?:on|to|for)\\s+(?:my|the|our)?\\s*([a-z]{3,20})\\b")

  /** "A 1.5 litre bottle costs 2.5 AED, how much per litre?" is "round(2.5 / 1.5, 2)". */
  private val SIZE_PRICE =
    Regex("(?i)\\b(?:a|an|one)\\s+($NUM)\\s*(litres?|liters?|l|kg|kilos?)(?:\\s+[a-z]+){1,3}?\\s+(?:costs?|is|for|at|sells for)\\s+(?:aed\\s*)?($NUM)")
  private val PER_SIZE_ASK = Regex("(?i)\\b(?:per|a|each|for one|for 1|for a|is 1|is one|is a|does 1|does one)\\s+(litre|liter|kg|kilo)\\b")
  /** "8 people eat 2 kg of rice, how much for 20 people?" is "2 / 8 * 20". */
  private val PEOPLE_USE =
    Regex("(?i)\\b(\\d+)\\s+(?:people|persons|guests|kids|adults)\\s+(?:eat|need|use|drink|get through|go through)\\s+($NUM)\\b[^?!]{0,40}?\\bfor\\s+(\\d+)\\s+(?:people|persons|guests|kids|adults)\\b")
  /** "3 tiles per square metre, how many for 24 sqm?" is "3 * 24". */
  private val PER_AREA =
    Regex("(?i)(?<![\\d.])($NUM)\\s+[a-z]+\\s+(?:per|a|each|for every|for each)\\s+(?:square met(?:re|er)|sqm|m2|sq ?ft|square foot)\\b[^?!]{0,40}?\\b(?:for|in|cover|covers|on)\\s+(?:a\\s+)?($NUM)\\s*(?:square met(?:re|er)s?|sqm|m2|sq ?ft|square feet)\\b")
  /** "The bill is 420 AED with 10% service, how much each for 3 people?" is "round((420 + 10%) / 3, 2)". */
  private val SERVICE_EACH =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:with|plus|\\+|and)\\s+(?:a\\s+)?(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:service(?: charge)?|tip)\\b[^?!]{0,40}?\\b(?:for|between|among|by)\\s+(\\d+)(?:\\s+(?:people|persons|of us|friends|ways|guests))?\\b")
  /** "My rent is 65000 a year, how much a month?" is "round(65000 / 12, 2)". */
  private val YEAR_TO_MONTH =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:a|per|each)\\s+year\\b[^?!]{0,30}?\\bhow much\\s+(?:is (?:that|it)\\s+)?(?:a|per|each)\\s+(month|week)\\b")
  /** "45 km each way to work 5 days a week" is "45 * 2 * 5" a week. */
  private val EACH_WAY =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(km|kms|kilomet\\w*|miles?)\\s+each way\\b[^?!]{0,40}?\\b(\\d)\\s+days?\\s+a\\s+week\\b")
  /** "How far can I drive with 40 litres at 8 litres per 100 km?" is "40 / 8 * 100". */
  private val FUEL_RANGE =
    Regex("(?i)\\bwith\\s+(?:a\\s+)?($NUM)\\s*(?:litres?|liters?|l)\\b[^?!]{0,30}?\\b(?:at|using|uses?|doing)\\s+($NUM)\\s*(?:litres?|liters?|l)\\s*(?:per|/|every|for every)\\s*100\\s*km")
  private val RANGE_ASK = Regex("(?i)\\b(?:how many (?:km|kms|kilomet\\w*)|how far)\\b")
  /** "I sleep from 11:30 pm to 6 am, how many hours?" */
  /** A taxi's starting charge named after the price per km: "1.97 per km plus 5 AED flag fall". */
  private val RATE_THEN_BASE =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:per|a|an|/)\\s*(kms?|kilomet\\w*)\\s+(?:plus|\\+|and)\\s+(?:a\\s+|an\\s+)?(?:aed\\s*)?($NUM)(?!\\s*(?:aed|dhs|dirhams?)?\\s*(?:per|an?|/)\\s)\\s*(?:aed|dhs|dirhams?)?(?:\\s+(?:flag\\s*-?\\s*fall|starting (?:fare|charge|fee)|start(?:ing)? fee|base fare|booking fee|pick-?up fee|minimum fare))?")
  /** "5 AED flag fall plus 1.97 per km" reads as "5 AED plus 1.97 per km". */
  private val BASE_WORDS =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:flag\\s*-?\\s*fall|starting (?:fare|charge|fee)|start(?:ing)? fee|base fare|booking fee|pick-?up fee)(?=\\s+(?:plus|\\+|and|then)\\b)")
  /** "I owe 6000 and pay 450 a month, how many months?" is "ceil(6000 / 450)". */
  private val OWE_PAY =
    Regex("(?i)\\b(?:owe|debt (?:of|is)|loan(?: of| is)?|borrowed|balance (?:of|is))\\s+(?:aed\\s*)?($NUM)\\b[^?!%]{0,40}?\\bpay(?:ing)?\\s+(?:back\\s+|off\\s+)?(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:a|per|each|every)\\s+month\\b")
  private val MONTHS_ASK = Regex("(?i)\\b(?:how many months|how long)\\b")
  /** Clock times from the start to the end of a working day: "worked 7:45 am to 6:10 pm". */
  private val WORK_SPAN =
    Regex("(?i)\\b(?:from|worked|work|working|shift(?:\\s+is|\\s+was)?)\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\s*(?:to|until|till|-)\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)")
  /** A break taken off the hours worked: "with a 1 hour break", "minus a 45 minute lunch break". */
  private val BREAK =
    Regex("(?i)\\b(?:with|minus|less|including|and|excluding)\\s+(?:a\\s+|an\\s+)?(?:(half an|an|\\d+(?:\\.\\d+)?)[\\s-]*(hours?|hrs?|h)(?:\\s*(?:and\\s+)?(\\d{1,2})[\\s-]*(?:minutes?|mins?))?|(\\d{1,3})[\\s-]*(?:minutes?|mins?))[\\s-]+(?:lunch\\s+|tea\\s+|prayer\\s+|unpaid\\s+)?break\\b")

  /** Several monthly costs added up: "Netflix 39 a month, Spotify 22 a month, total a year?". */
  private val MONTHLY_ITEM =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:a|per|/|each|every)\\s+month\\b")
  private val ADD_UP_ASK = Regex("(?i)\\b(?:total|altogether|in all|all together|add up|combined|how much (?:in|a|per|for)\\b)")
  /** Two pack sizes and prices: "a 2 kg bag is 18.50 and a 5 kg bag is 39.75, which is cheaper?". */
  private val PACK_SIZE_PRICE =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(kg|kilos?|g|grams?|litres?|liters?|l|ml|rolls?|pieces?|pcs)\\b[^\\d?!]{0,30}?\\b(?:is|are|for|at|costs?|=)\\s*(?:aed\\s*)?($NUM)(?!\\s*(?:kg|kilos?|g|grams?|litres?|liters?|l|ml|rolls?|pieces?|pcs)\\b)")
  private val CHEAPER_ASK = Regex("(?i)\\b(?:cheaper|better value|better deal|best value|best deal|which is better|which one is better|good deal)\\b")

  /** "I want 6000 in 6 months, how much should I save every week?" reads as "save every week to have 6000 in 6 months". */
  private val WANT_IN_SAVE =
    Regex("(?i)\\b(?:want|need|have|reach|get|save|saving for)\\s+(?:to\\s+(?:have|save|reach|get)\\s+)?(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:in|within|by)\\s+(\\d+)\\s+(years?|months?)\\b[^?!\\d]{0,30}?\\bsave\\s+(?:each|every|per|a)\\s+(month|week)\\b")
  /** A bill last month against this month: "420 last month and 510 this month". */
  private val THEN_NOW =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:last|the previous|previous)\\s+(?:month|week|year|time)\\s*(?:,|and|but|و)?\\s*(?:it(?:'s| is)\\s+)?(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:this|now|today)\\b|\\bwent\\s+(?:up\\s+|down\\s+)?from\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+to\\s+(?:aed\\s*)?($NUM)")
  private val WENT_UP_ASK = Regex("(?i)\\b(?:how much|by how much|go up|went up|gone up|go down|went down|increase|decrease|change|difference|more|less|percent|%)")
  /** "I earn 14000 a month and my rent is 6000, what percent of my salary is rent?" */
  private val EARN_AMOUNT =
    Regex("(?i)\\b(?:earn|make|salary is|salary of|income is|income of|paid|take home)\\s+(?:aed\\s*)?($NUM)")
  private val PERCENT_ASK = Regex("(?i)\\bwhat\\s+(?:percent(?:age)?|%|share|part)\\b|\\bhow much (?:percent|%)")
  /** "Flight is 1450 plus 150 baggage for 2 people" is "(1450 + 150) * 2". */
  private val PLUS_EXTRA_PEOPLE =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:plus|\\+|and|with)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:for\\s+)?(?:the\\s+)?(?:baggage|bags?|luggage|seats?|meals?|insurance|visa|fees?|tax(?:es)?)\\b[^?!\\d]{0,20}?\\b(?:for|x|times)\\s+(\\d+)\\s*(?:people|persons|passengers|adults|of us|travellers|travelers)?\\b")
  /** "35 AED on lunch every working day, how much a month?" uses 22 working days a month. */
  private val EACH_WORKING_DAY =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:on\\s+(?:[a-z]+\\s+){1,2})?(?:every|each|a|per)\\s+(?:working|work|business|office|week)\\s*day\\b")
  /** "Salik is 4 AED per gate, I pass 3 gates twice a day for 22 days." */
  private val TOLL_GATES =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:per|a|each|every)\\s+(?:gate|crossing|toll)\\b[^?!\\d]{0,30}?\\b(\\d+)\\s+(?:gates?|tolls?|crossings?)\\b[^?!\\d]{0,10}?\\b(?:(once|twice)|(\\d+)\\s+times)\\s+(?:a|per|each)\\s+day\\b[^?!\\d]{0,10}?\\b(?:for\\s+)?(\\d+)\\s+(?:working\\s+)?days\\b")
  /** Daily driving for a week or a month: "drive 60 km a day … 8 litres per 100 km … petrol is 2.85". */
  private val DAILY_KM = Regex("(?i)\\b(?:drive|driving|commute|travel)\\s+(?:about\\s+)?($NUM)\\s*(?:km|kms|kilomet(?:re|er)s?)\\s+(?:a|per|each|every)\\s+day\\b")
  private val PER_100 = Regex("(?i)($NUM)\\s*(?:litres?|liters?|l)\\s*(?:per|/|every|for each)\\s*100\\s*(?:km|kms|kilomet(?:re|er)s?)")

  private val FROM_TO_TIME =
    Regex("(?i)\\bfrom\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\s+(?:to|until|till)\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))")
  private val HOURS_ASK = Regex("(?i)\\b(?:how many hours|how long|how much sleep|hours of sleep)\\b")

  /** "How many 330 ml cans make 2 litres?" is "ceil(2000 / 330)". */
  private val CANS_MAKE =
    Regex("(?i)\\bhow many\\s+($NUM)\\s*(ml|g)\\s+[a-z]+\\s+(?:make|makes|fill|fills|for|to make|in)\\s+(?:a\\s+)?($NUM)\\s*(l|litres?|liters?|kg|kilos?)\\b")

  /** "150 a day for 5 days" with a fee after it: "150 * 5 + 200". */
  private val RATE_FOR =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:a|per|each|an)\\s+(day|night|hour|week|month)\\s+for\\s+($NUM)\\s+\\2s?\\b")

  private val PER_EACH =
    Regex("(?i)($NUM)\\s+([a-z]+)\\s+(?:per|for each|for every|for one|each)\\s+([a-z]+?)(?:e?s)?\\b.{0,30}?\\bhow many\\s+\\2\\s+(?:for|in|do i need for|to make|would i need for)\\s+($NUM)\\s+\\3")

  /** "3 workers take 6 days, how long for 9 workers?" is "3 * 6 / 9" days. */
  private val WORKERS =
    Regex("(?i)($NUM)\\s+(workers|people|men|women|persons|painters|cleaners|staff|machines|builders|pumps)\\s+(?:take|need|finish in|can do it in|do it in|complete it in|(?:[a-z]+\\s+){1,3}?in)\\s+($NUM)\\s+(days|hours|weeks|minutes)\\b.{0,30}?\\bhow long\\b.{0,25}?\\b($NUM)\\s+\\2\\b")

  /** "bought a phone for 3200 and sold it for 2700, what's the loss percent?" */
  private val BOUGHT_SOLD =
    Regex("(?i)\\bbought\\b.{0,25}?\\bfor\\s+(?:aed\\s*)?($NUM)\\b.{0,20}?\\bsold\\b.{0,10}?\\bfor\\s+(?:aed\\s*)?($NUM)\\b(.{0,40})")
  /** "A shirt was 150, now 120, what's the discount?" */
  private val WAS_NOW =
    Regex("(?i)\\bwas\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:,|and|but)?\\s*(?:it'?s\\s+|it is\\s+|is\\s+)?now\\s+(?:it'?s\\s+|it is\\s+|is\\s+)?(?:aed\\s*)?($NUM)\\b.{0,30}?\\b(?:discount|percent|%|off|saving|cheaper)\\b")

  /** "Salary 9500, rent 4000, food 1500, what's left?" */
  private val INCOME_FIRST = Regex("(?i)\\b(?:salary|income|earn|budget|i have|have|pay|paid)\\s*(?:is|of)?\\s*(?:aed\\s*)?($NUM)")
  private val LEFT_ASK = Regex("(?i)\\b(?:what'?s left|what is left|how much (?:is )?left|left over|remaining|how much remains|what remains)\\b")

  /** "3/8 as a decimal" is "3/8". */
  /** "0.15 as a percent" is "0.15 is what percent of 1". */
  private val DECIMAL_AS_PERCENT =
    Regex("(?i)(?<![\\d/])(\\d*\\.\\d+)\\s+(?:as|in|to|into)\\s+(?:a\\s+)?(?:percent|percentage)s?\\b")

  /** "15% as a decimal" is "15 / 100". */
  private val PERCENT_AS_DECIMAL =
    Regex("(?i)(\\d+(?:\\.\\d+)?)\\s*%\\s+(?:as|in|to|into)\\s+(?:a\\s+)?decimals?\\b")

  /** "2 liters a day for 30 days" and "450 a night for 5 nights" are "2 * 30" and "450 * 5". */
  private val DAILY_FOR =
    Regex("(?i)($NUM)\\s*(?:[a-z]+\\s+)?(?:a|per|each|every)\\s+(night|day|week|month|hour)\\b.{0,30}?\\bfor\\s+(\\d+)\\s+(nights?|days?|weeks?|months?|hours?)\\b")

  /** "0.625 as a fraction" is "625/1000 + 0/1", which the calculator prints as "5/8 (0.625)". */
  private val AS_FRACTION =
    Regex("(?i)(?<![\\d/])(\\d*)\\.(\\d{1,6})\\s+(?:as|in|to|into)\\s+(?:a\\s+)?(?:fraction|ratio)s?\\b")

  /**
   * "Each task takes 15 minutes, how long for 3 tasks?" and "6 lessons of 45 minutes each, how many
   * hours?" are a duration times a count, written as a duration sum the calculator prints.
   */
  private val EACH_DURATION =
    Regex("(?i)(?:\\b(?:each|every|one|a|per)\\s+[a-z]+\\s+(?:takes?|lasts?|is)\\s+(\\d+(?:\\.\\d+)?)\\s*(minutes?|mins?|hours?|hrs?)\\b|(\\d+(?:\\.\\d+)?)\\s*(minutes?|mins?|hours?|hrs?)\\s+(?:each|apiece|per\\s+[a-z]+|a\\s+(?!day|night|week|month|year)[a-z]+|for\\s+each(?:\\s+[a-z]+)?)\\b)")
  private val DURATION_ASK = Regex("(?i)\\bhow long\\b|\\bhow much time\\b|\\bhow many (?:hours|minutes)\\b|\\btotal\\b|\\bin all\\b|\\baltogether\\b")
  private val COUNT_THING = Regex("(?i)(?<![\\d.:])(\\d+)\\s+(?!minutes?\\b|mins?\\b|hours?\\b|hrs?\\b|days?\\b|weeks?\\b|months?\\b|years?\\b|am\\b|pm\\b|aed\\b|km\\b)([a-z]+)")

  /**
   * "My bag is 27 kg and the limit is 23 kg, how much over?" is "27 - 23", and with "50 AED per
   * extra kg" it is "(27 - 23) * 50". The limit may come first too.
   */
  private val WEIGHT = "(?:kg|kgs|kilos?|kilograms?|lbs?|pounds?)"
  private val OVER_LIMIT =
    Regex("(?i)\\b(?:bag|suitcase|luggage|baggage|case|parcel|box)\\b[^.?!]{0,25}?($NUM)\\s*$WEIGHT\\b[^?!]{0,50}?\\b(?:limit|allowance|allowed|max(?:imum)?)\\s*(?:is|of)?\\s*($NUM)\\s*$WEIGHT?")
  private val LIMIT_FIRST =
    Regex("(?i)\\b(?:limit|allowance|allowed|max(?:imum)?)\\s*(?:is|of)?\\s*($NUM)\\s*$WEIGHT?\\b[^?!]{0,50}?\\b(?:bag|suitcase|luggage|baggage|case|parcel|box)\\b[^.?!]{0,25}?($NUM)\\s*$WEIGHT\\b")
  private val EXTRA_FEE =
    Regex("(?i)(?:aed|dhs?|dirhams?)?\\s*($NUM)\\s*(?:aed|dhs?|dirhams?)?\\s*(?:a|per|for each|each|for every)\\s+(?:extra\\s+|excess\\s+|additional\\s+)?(?:kg|kilo|kilogram|lb|pound)\\b")
  private val OVER_ASK = Regex("(?i)\\bhow (?:much|many (?:kg|kilos?))\\b|\\bover\\b|\\bextra\\b|\\bexcess\\b|\\bpay\\b|\\bfee\\b|\\bcost\\b")

  /**
   * "My salary is 12000 and rent is 4500, what percent of my salary is rent?" is "4500 is what
   * percent of 12000". Both things must be named with a number earlier in the question.
   */
  private val NAMED_PERCENT =
    Regex("(?i)\\bwhat\\s+(?:percent(?:age)?|%|part)\\s+of\\s+(?:my|the|our|his|her|their)?\\s*([a-z]{3,20})\\s+(?:is|are|goes (?:on|to)|do i spend on|did i spend on)\\s+(?:my|the|our|on)?\\s*([a-z]{3,20})\\b")

  /** "A recipe for 4 people needs 300 g, how much for 6 people?" is "300 / 4 * 6". */
  private val SERVES = "(?:people|persons|servings|guests|portions|kids|adults)"
  /** "250 g flour for 4 people, how much for 10 people?" is "250 / 4 * 10". */
  private val RECIPE_AMOUNT_FIRST =
    Regex("(?i)\\b(?:needs?|uses?|takes?|calls for|requires?|is)\\s+($NUM)\\s*(?:g|grams?|kg|kilos?|ml|l|litres?|liters?|cups?|tbsp|tsp|spoons?|eggs?|pieces?|cloves?)?\\b[^?!]{0,30}?\\bfor\\s+(\\d+)\\s+$SERVES\\b[^?!]{0,40}?\\bfor\\s+(\\d+)\\s+$SERVES\\b")

  /** "9500 a month, 48 hours a week, per hour?" is "round(9500 * 12 / (48 * 52), 2)". */
  private val MONTH_PAY_WEEK_HOURS =
    Regex("(?i)\\b(?:earn|make|get|salary is|paid|pay is)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs?|dirhams?)?\\s*(?:a|per|each|every)\\s+month\\b[^?!]{0,40}?\\b(\\d+(?:\\.\\d+)?)\\s*(?:hours?|hrs?)\\s+(?:a|per|each|every)\\s+week\\b")
  private val PER_HOUR_ASK = Regex("(?i)\\b(?:per hour|an hour|hourly|each hour|by the hour)\\b")

  /** "save 15% of 12000 every month, how much in a year?" is "12000 * 15 / 100 * 12". */
  private val PERCENT_EACH_MONTH =
    Regex("(?i)\\b(\\d+(?:\\.\\d+)?)\\s*%\\s+of\\s+(?:my\\s+)?(?:salary\\s+(?:of\\s+)?)?(?:aed\\s*)?($NUM)\\s*(?:aed|dhs?|dirhams?)?\\s+(?:every|each|a|per)\\s+month\\b")
  private val IN_A_YEAR_ASK = Regex("(?i)\\b(?:in a year|in one year|a year|per year|each year|yearly|in 12 months)\\b")

  /** "45 minutes as a fraction of an hour" is "45/60 + 0/1", which keeps the fraction exact. */
  private val MINUTES_FRACTION =
    Regex("(?i)\\b(\\d{1,3})\\s*(?:minutes?|mins?)\\s+(?:as\\s+)?(?:a\\s+)?(?:fraction|part)\\s+of\\s+an?\\s+hour\\b|(?i)\\bwhat\\s+fraction\\s+of\\s+an\\s+hour\\s+is\\s+(\\d{1,3})\\s*(?:minutes?|mins?)\\b")

  private val RECIPE_SCALE =
    Regex("(?i)\\bfor\\s+(\\d+)(?:\\s+$SERVES)?\\b[^?!]{0,40}?\\b(?:needs?|uses?|takes?|calls for|is|requires?)\\s+($NUM)\\b[^?!]{0,40}?\\bfor\\s+(\\d+)\\s+$SERVES\\b")

  /** "8 litres per 100 km, how much fuel for 350 km?" is "8 * 350 / 100". */
  private val PER_100_KM =
    Regex("(?i)($NUM)\\s*(?:l|litres?|liters?)\\s*(?:per|/|every|for each|a)\\s*100\\s*(?:km|kms|kilomet(?:re|er)s?)\\b")
  private val KM_AMOUNT = Regex("(?i)(?<![\\d.])($NUM)\\s*(?:km|kms|kilomet(?:re|er)s?)\\b")
  private val FUEL_ASK = Regex("(?i)\\bhow (?:much|many litres|many liters)\\b|\\bfuel\\b|\\bpetrol\\b|\\bneed\\b")

  /** "My phone has 128 GB and 47 GB is used, how much is free?" is "128 - 47". */
  private val STORAGE_USED =
    Regex("(?i)($NUM)\\s*(gb|tb|mb)\\b[^?!]{0,40}?($NUM)\\s*(?:gb|tb|mb)?\\s*(?:is|are|has been|have been)?\\s*(?:used|taken|full|in use)\\b")
  private val FREE_ASK = Regex("(?i)\\b(?:free|left|available|remaining|space)\\b")

  /** "My bill went from 420 to 510, what is the percentage increase?" is "percent change from 420 to 510". */
  private val FROM_TO = Regex("(?i)\\bfrom\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|kg|%)?\\s+to\\s+(?:aed\\s*)?($NUM)")
  private val CHANGE_ASK =
    Regex("(?i)\\b(?:percent(?:age)?|%)\\s*(?:increase|decrease|change|rise|drop|difference|jump|fall|up|down|raise|hike|cut|gain|growth|increment)\\b|\\bby (?:what|how many) (?:percent|%)|\\bhow much (?:percent|%)")

  /** "2500 a month for 4 years" is "2500 * 12 * 4". */
  private val MONTHLY_YEARS =
    Regex("(?i)($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:a|per|each|every)\\s+month\\b.{0,30}?\\b(?:for|over|in)\\s+(?:the\\s+next\\s+)?(\\d+(?:\\.\\d+)?)\\s+years?\\b")

  /** "1200 after a 20% discount, what was the original price?" is "1200 / 0.8". */
  private val AFTER_DISCOUNT =
    Regex("(?i)($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:after|with)\\s+(?:a\\s+|the\\s+)?($NUM)\\s*%\\s*(?:discount|off)\\b")
  private val ORIGINAL_ASK = Regex("(?i)\\b(?:original|before the discount|before discount|full price|normal price|old price|usual price|was it)\\b")

  /** "3 kg of apples cost 21, how much do 5 kg cost?" is "21 / 3 * 5". */
  private val SAME_RATE =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(kg|kilos?|g|grams?|litres?|liters?|l|metres?|meters?|m|pieces?|items?|boxes|box|packs?|bottles?|cans?|bags?)\\b(?:\\s+of\\s+[a-z]+)?\\s+(?:costs?|is|are|for|=)\\s+(?:aed\\s*)?($NUM)\\b[^?!]{0,40}?\\b(?:how much|what)\\b[^?!\\d]{0,20}($NUM)\\s*([a-z]+)\\b")

  /** "320 pages in 8 days, how many pages a day?" is "320 / 8". */
  private val AMOUNT_IN =
    Regex("(?i)(?<![\\d.])($NUM)\\s+([a-z]{3,15})\\s+in\\s+(\\d+)\\s+(days?|weeks?|months?|hours?)\\b")
  private val RATE_ASK = Regex("(?i)\\bhow many\\b[^?!]{0,20}?\\b(?:a|per|each|every)\\s+(day|week|month|hour)\\b")

  /** "1 USD is 3.67 AED, how much is 250 USD?" is "250 * 3.67". */
  private val GIVEN_RATE =
    Regex("(?i)\\b1\\s+([a-z]{3,8})\\s+(?:is|=|equals|is worth|gets)\\s+($NUM)\\s+([a-z]{3,8})\\b")

  private val AS_DECIMAL = Regex("(?i)(\\d+\\s*/\\s*\\d+)\\s+(?:as|in|to|into)\\s+(?:a\\s+)?decimals?\\b")

  /** "55 inch TV in cm" is "55 inches in cm". */
  private val SCREEN_SIZE_ASK =
    Regex("(?i)\\b(?:how (?:big|wide|tall|high)|width|height|dimensions|measure(?:ments)?|(?:what|which) size)\\b")
  private val SCREEN = Regex("(?i)(\\d+(?:\\.\\d+)?)\\s*(?:-\\s*)?(?:inch(?:es)?|in|\"|'')\\s+(?:tv|television|screen|monitor|laptop|tablet|phone|display)s?\\b")

  /** "240 minus 20% discount", "399 with 25% off" are "20% off 240". */
  private val DISCOUNT =
    Regex("(?i)($NUM)\\s+(?:minus|less|with|after|at|-)\\s+(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:discount|off)\\b")

  /**
   * "1 day and 7 hours" as one amount in its smallest unit ("31 hours"), but only when the
   * question converts it, so "2 hours 45 minutes + 1 hour 30 minutes" stays a time sum.
   */
  private fun joinTimeParts(text: String): String {
    if (!TIME_TARGET.containsMatchIn(text) || text.contains('+') || Regex("\\d\\s+-\\s+\\d").containsMatchIn(text)) return text
    return TIME_PARTS.replace(text) { whole ->
      val parts = TIME_PART.findAll(whole.value).map { p ->
        val key = p.groupValues[2].lowercase().let { if (it.startsWith("mi")) "m" else it.take(1) }
        java.math.BigDecimal(p.groupValues[1]) to key
      }.toList()
      if (parts.map { it.second }.distinct().size != parts.size) return@replace whole.value
      val smallest = parts.minByOrNull { SECONDS.getValue(it.second) }!!.second
      val total = parts.fold(java.math.BigDecimal.ZERO) { acc, (n, k) ->
        acc + n.multiply(java.math.BigDecimal(SECONDS.getValue(k) / SECONDS.getValue(smallest)))
      }
      "${total.stripTrailingZeros().toPlainString()} ${UNIT_NAME.getValue(smallest)}"
    }
  }

  /** "45 minutes for lunch starting at 12:50" and "a 7 hour 40 minute flight leaving at 23:15" are "12:50 + 45 minutes". */
  private val TAKES_LEAVES =
    Regex("(?i)(\\d+(?:\\.\\d+)?\\s*(?:hours?|hrs?|h)(?:\\s*(?:and\\s*)?\\d{1,2}\\s*(?:minutes?|mins?))?|\\d+\\s*(?:minutes?|mins?))\\b.{0,30}?\\b(?:leaves?|leaving|departs?|departing|starts?|starting|begins?|beginning|from)\\s+(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)|\\d{1,2}:\\d{2})\\b")
  /** "I paid 480 for 12 months of Netflix, how much a month?" is "round(480 / 12, 2)". */
  private val PAID_FOR_PERIODS =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?|kg|kgs|kilos?|km|kms|pages|books|litres|liters)?\\s+(?:for|covers|covering|in)\\s+(\\d+)\\s+(month|week|day|year)s\\b")
  private val PER_PERIOD_ASK = Regex("(?i)\\b(?:a|per|each|every)\\s+(month|week|day|year)\\b[^0-9]*$")
  /** "1800 per term, 3 terms a year" is "1800 * 3". */
  private val PER_TERM_TERMS =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?(?:\\s+[^\\s\\d,،]+){0,3}?\\s+(?:a|per|each|every)\\s+(term|semester|quarter|trimester|session|instalment|installment)\\b.{0,25}?\\b(\\d+)\\s+(?:terms|semesters|quarters|trimesters|sessions|instalments|installments)\\s+(?:a|per|each|every|in a)\\s+year\\b")
  /** "14 km per litre, how many litres for 350 km?" is "round(350 / 14, 2)". */
  private val LITRES_ASK = Regex("(?i)\\bhow many (?:litres|liters|l)\\b|\\bhow much (?:fuel|petrol|diesel)\\b")
  /** "30% off 1250, then another 10% off" is "1250 * (1 - 30/100) * (1 - 10/100)". */
  private val OFF_THEN_OFF =
    Regex("(?i)($NUM)\\s*%\\s*off\\s+(?:of\\s+)?(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\b.{0,30}?\\b(?:another|an extra|a further|extra|further|then)\\s+($NUM)\\s*%\\s*(?:off|discount)\\b")
  /** "A loan of 50000 at 4% flat for 3 years, monthly payment?" is "round((50000 + 50000 * 4 / 100 * 3) / 36, 2)". */
  private val FLAT_LOAN =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:at|with)\\s+(?:a\\s+)?($NUM)\\s*%\\s+flat(?:\\s+(?:rate|interest))?\\s+(?:for|over)\\s+(\\d+)\\s+years?\\b")
  private val MONTHLY_ASK = Regex("(?i)\\bmonthly\\b|\\b(?:a|per|each)\\s+month\\b")

  private fun hoursIn(days: String, hours: String, period: String) =
    when (period.lowercase()) {
      "week" -> "$days * $hours"
      "month" -> "round($days * $hours * 52 / 12, 2)"
      else -> "$days * $hours * 52"
    }

  /** "My bill is 1,245.50 AED, how much with 5% VAT?" is "1245.50 + 5%". */
  private val WITH_VAT =
    Regex("(?i)(?<![\\d.%])($NUM)\\s*(?:aed|dhs|dirhams?)?\\b[^%\\d]{0,30}?\\b(?:with|plus|add|adding|after)\\s+($NUM)\\s*%\\s*vat\\b")
  /** "I am 34, how old will I be in 2040?" is "34 + 2040 - 2026". */
  private val AGE_IN_YEAR =
    Regex("(?i)\\bi(?:'m| am)\\s+(\\d{1,3})(?:\\s+years?(?:\\s+old)?)?\\b.{0,30}?\\bhow old\\b.{0,25}?\\bin\\s+((?:19|20)\\d\\d)\\b")
  /** "Service every 10000 km and I'm at 43500, when is the next one?" is "ceil(43500 / 10000) * 10000". */
  private val EVERY_KM_AT =
    Regex("(?i)\\bevery\\s+($NUM)\\s*(?:km|kms|kilomet(?:re|er)s?)\\b.{0,40}?\\b(?:at|on|done|reached|reading|shows)\\s+($NUM)\\s*(?:km|kms)?\\b")
  private val NEXT_ASK = Regex("(?i)\\bnext\\b")

  /** "A pizza has 8 slices and 3 people eat 2 each, how many are left?" is "8 - 3 * 2". */
  private val EACH_TAKE_LEFT =
    Regex("(?i)\\b(\\d+)\\s+(?:slices|pieces|cookies|sweets|chocolates|apples|cupcakes|biscuits|eggs|bottles|cans|tickets|seats|chairs|items)\\b.{0,40}?\\b(\\d+)\\s+(?:people|persons|friends|kids|children|guests|of us)\\s+(?:each\\s+)?(?:eat|eats|take|takes|get|gets|have|has|use|uses|buy|buys)\\s+(\\d+)(?:\\s+each)?\\b.{0,30}?\\b(?:left|remain|remaining|leftover)\\b")
  /** "2 kids at 450 each a month, how much a year?" is "2 * 450 * 12". */
  private val COUNT_EACH_MONTH =
    Regex("(?i)\\b(\\d+)\\s+(?:kids|children|cars|people|phones|lines|staff|employees|workers|rooms|flats|pets)\\b.{0,40}?(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:each|per (?:kid|child|car|person|phone|line|head|room|flat|pet))\\s+(?:a|per|every)\\s+month\\b.{0,40}?\\b(?:a|per|in a|each|every)\\s+year\\b")
  /** "680 AED for 1700 kWh, price per kWh?" is "round(680 / 1700, 3)". */
  private val PRICE_FOR_UNITS =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+for\\s+($NUM)\\s*(kwh|units|gb|minutes|mins|sms|messages|litres|liters|kg|km)\\b.{0,40}?\\b(?:per|a|each|for one|for 1)\\s+(?:kwh|unit|gb|minute|min|sms|message|litre|liter|kg|km)\\b")
  /** "5 days a week, 9 hours a day, how many hours a month?" is "5 * 9 * 52 / 12". */
  private val DAYS_HOURS =
    Regex("(?i)\\b(\\d)\\s+days?\\s+(?:a|per|each|every)\\s+week\\b.{0,20}?\\b(\\d+(?:\\.\\d+)?)\\s+(?:hours?|hrs?)\\s+(?:a|per|each|every)\\s+day\\b.{0,30}?\\bhow many hours\\s+(?:a|per|in a|each|every)\\s+(week|month|year)\\b")
  private val HOURS_DAYS =
    Regex("(?i)\\b(\\d+(?:\\.\\d+)?)\\s+(?:hours?|hrs?)\\s+(?:a|per|each|every)\\s+day\\b.{0,20}?\\b(\\d)\\s+days?\\s+(?:a|per|each|every)\\s+week\\b.{0,30}?\\bhow many hours\\s+(?:a|per|in a|each|every)\\s+(week|month|year)\\b")
  /** "I have 15000 and spend 1800 a month, how many months will it last?" is "round(15000 / 1800, 2)". */
  private val LAST_MONTHS =
    Regex("(?i)\\b(?:i have|i've got|i got|savings of|saved)\\s+(?:aed\\s*)?($NUM)\\b.{0,30}?\\b(?:spend|spending|use|using|need|burn)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:a|per|each|every)\\s+(month|week|day)\\b.{0,30}?\\bhow (?:many|long)\\b.{0,20}?\\blast\\b")
  /** "Rent goes up 5% each year from 60000, what in 3 years?" is "round(60000 * (1 + 5/100)^3, 2)". */
  private val UP_YEARLY_FROM =
    Regex("(?i)\\b(?:goes up|go up|increases?|rises?|grows?|climbs?)\\s+(?:by\\s+)?($NUM)\\s*%\\s+(?:each|every|a|per)\\s+year\\s+from\\s+(?:aed\\s*)?($NUM)\\b.{0,40}?\\b(?:in|after)\\s+(\\d+)\\s+years?\\b")

  /** "Save each month to have 60000 in 2 years" is "round(60000 / (2 * 12), 2)". */
  private val SAVE_EACH_TO_HAVE =
    Regex("(?i)\\bsave\\s+(?:each|every|per|a)\\s+(month|week)\\s+to\\s+(?:have|reach|get|save|hit|collect)\\s+(?:aed\\s*)?($NUM)\\s*(?:aed|dhs|dirhams?)?\\s+(?:in|within|by)\\s+(\\d+)\\s+(year|month)s?\\b")

  /** "My salary is 18000, I spend 30% on rent and 20% on food, how much is left?" is "18000 * (100 - 30 - 20) / 100". */
  private val PERCENTS_OFF_BASE =
    Regex("(?i)(?<![\\d.%])($NUM)\\s*(?:aed|dhs|dirhams?)?\\b(?!\\s*%)(.{0,80}?\\b(?:spend|spent|pay|paid|use|used|put|save|send|give|goes?)\\b.{0,80})")
  /** "Fill 45 litres at 2.91 AED" is "2.91 * 45". */
  private val AMOUNT_AT_PRICE =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:litres|liters|l|kg|kgs|kilos|metres|meters|m)\\s+(?:of\\s+[a-z]+\\s+)?(?:at|@)\\s+(?:aed\\s*)?($NUM)(?!\\d|[.,]\\d)\\s*(?:aed|dhs|dirhams?)?\\b(?!\\s*%)(?!\\s*(?:per|a|an|each|/)\\s*+(?!(?:litres?|liters?|l|kg|kilos?|metres?|meters?|m)\\b))")
  private val REPEATS = Regex("(?i)\\b(?:every|each|a|per)\\s+(day|week|month)\\b|\\b(daily|weekly|monthly)\\b")
  private val PERIOD_ASK = Regex("(?i)\\b(?:a|per|in a|each|every|in one)\\s+(week|month|year)\\s*\\??$|\\b(?:a|per|in a|each)\\s+(week|month|year)\\b[^,.;]*$")
  /** "3% commission on a 1.2 million sale" is "3% of 1200000". */
  private val PERCENT_FEE_ON =
    Regex("(?i)($NUM)\\s*%\\s+(?:commission|agency fee|agent fee|fee|deposit|down payment|tax|service fee)\\s+(?:on|of|for)\\s+(?:an?\\s+|the\\s+|my\\s+)?(?:aed\\s*)?($NUM)\\s*(million|mn|m|thousand|k)?\\b")
  /** "2 litres a day, how many 500 ml bottles?" is "ceil(2 * 1000 / 500)". */
  private val HOW_MANY_ML = Regex("(?i)\\bhow many\\s+($NUM)\\s*ml\\s+(?:bottles|cans|cups|glasses|packs|cartons)\\b")
  private val LITRES_AMOUNT = Regex("(?i)(?<![\\d.])($NUM)\\s*(?:litres|liters|l)\\b")
  /** "25000 AED in USD at 3.6725" is "round(25000 / 3.6725, 2)". */
  private val AED_TO_AT =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)\\s+(?:in|to|into)\\s+(?:usd|us dollars?|dollars?|eur|euros?|gbp|pounds?|inr|rupees?|php|pesos?)\\s+(?:at|with a rate of|at a rate of)\\s+($NUM)\\b")
  private val TO_AED_AT =
    Regex("(?i)(?<![\\d.])($NUM)\\s*(?:usd|us dollars?|dollars?|eur|euros?|gbp|pounds?|inr|rupees?|php|pesos?)\\s+(?:in|to|into)\\s+(?:aed|dirhams?)\\s+(?:at|with a rate of|at a rate of)\\s+($NUM)\\b")

  /** "Worked 7:45 am to 6:10 pm with a 1 hour break" is "625 minutes - 60 minutes", so 9 hours 25 minutes. */
  private fun workedLessBreak(t: String, b: MatchResult): String? {
    val w = WORK_SPAN.find(t) ?: return null
    val g = w.groupValues
    fun clock(h: String, m: String, half: String): Int? {
      val hour = h.toInt()
      if (hour !in 1..12) return null
      return (hour % 12 + if (half.lowercase() == "pm") 12 else 0) * 60 + (if (m.isEmpty()) 0 else m.toInt())
    }
    val start = clock(g[1], g[2], g[3]) ?: return null
    val end = clock(g[4], g[5], g[6]) ?: return null
    val span = Math.floorMod(end - start, 24 * 60)
    val bg = b.groupValues
    val pause = if (bg[4].isNotEmpty()) bg[4].toInt() else {
      val hours = when (bg[1].lowercase()) { "an" -> 1.0; "half an" -> 0.5; else -> bg[1].toDoubleOrNull() ?: return null }
      Math.round(hours * 60).toInt() + (bg[3].toIntOrNull() ?: 0)
    }
    if (span == 0 || pause <= 0 || pause >= span) return null
    return "$span minutes - $pause minutes"
  }

  internal fun everyday(text: String): String {
    var t = text
    t = RATE_THEN_BASE.replace(t) { m -> "${m.groupValues[3]} AED plus ${m.groupValues[1]} per ${m.groupValues[2]}" }
    t = BASE_WORDS.replace(t) { m -> "${m.groupValues[1]} AED" }
    if (ADD_UP_ASK.containsMatchIn(t) && !t.contains("%")) {
      val items = MONTHLY_ITEM.findAll(t).toList()
      if (items.size >= 2 && Regex(NUM).findAll(t).count() == items.size) {
        val sum = items.joinToString(" + ") { it.groupValues[1].replace(",", "") }
        return if (Regex("(?i)\\b(?:a|per|in a|each|every|one)\\s+year\\b|yearly|annual").containsMatchIn(t)) "($sum) * 12" else sum
      }
    }
    WANT_IN_SAVE.find(t)?.let { m ->
      t = t.replaceRange(m.range, "save every ${m.groupValues[4]} to have ${m.groupValues[1]} in ${m.groupValues[2]} ${m.groupValues[3]}")
    }
    if (WENT_UP_ASK.containsMatchIn(t) && !t.contains("%")) THEN_NOW.find(t)?.let { m ->
      val a = (m.groups[1]?.value ?: m.groupValues[3]).replace(",", "")
      val b = (m.groups[2]?.value ?: m.groupValues[4]).replace(",", "")
      if (Regex(NUM).findAll(t).count() == 2) return "percent change from $a to $b"
    }
    if (PERCENT_ASK.containsMatchIn(t) && !t.contains("%")) EARN_AMOUNT.find(t)?.let { m ->
      val nums = Regex(NUM).findAll(t).toList()
      val other = nums.singleOrNull { it.range.first !in m.range }
      if (nums.size == 2 && other != null) return "${other.value.replace(",", "")} as a percent of ${m.groupValues[1].replace(",", "")}"
    }
    if (TOTAL_ASK.containsMatchIn(t) || Regex("(?i)\\btotal\\b").containsMatchIn(t)) PLUS_EXTRA_PEOPLE.find(t)?.let { m ->
      if (Regex(NUM).findAll(t).count() == 3) return "(${m.groupValues[1].replace(",", "")} + ${m.groupValues[2].replace(",", "")}) * ${m.groupValues[3]}"
    }
    EACH_WORKING_DAY.find(t)?.let { m ->
      if (Regex(NUM).findAll(t).count() == 1) {
        val a = m.groupValues[1].replace(",", "")
        if (Regex("(?i)\\b(?:a|per|in a|each|every|one)\\s+month\\b|monthly").containsMatchIn(t.substring(m.range.last + 1))) return "$a * 22"
        if (Regex("(?i)\\b(?:a|per|in a|each|every|one)\\s+year\\b|yearly|annual").containsMatchIn(t.substring(m.range.last + 1))) return "$a * 5 * 52"
        if (Regex("(?i)\\b(?:a|per|in a|each|every|one)\\s+week\\b|weekly").containsMatchIn(t.substring(m.range.last + 1))) return "$a * 5"
      }
    }
    TOLL_GATES.find(t)?.let { m ->
      val times = when (m.groupValues[3].lowercase()) { "once" -> "1"; "twice" -> "2"; else -> m.groupValues[4] }
      return "${m.groupValues[1]} * ${m.groupValues[2]} * $times * ${m.groupValues[5]}"
    }
    DAILY_KM.find(t)?.let { d ->
      val use = PER_100.find(t)
      val price = FUEL_PRICE.find(t) ?: Regex("(?i)(?<![\\d.])($NUM)\\s*(?:aed|dhs|dirhams?)?\\s*(?:a|per|/)\\s*(?:litre|liter|l)\\b").find(t)
      val days = when {
        Regex("(?i)\\b(?:a|per|in a|each|every|one)\\s+week\\b|weekly").containsMatchIn(t) -> 7
        Regex("(?i)\\b(?:a|per|in a|each|every|one)\\s+month\\b|monthly").containsMatchIn(t) -> 30
        Regex("(?i)\\b(?:a|per|in a|each|every|one)\\s+year\\b|yearly").containsMatchIn(t) -> 365
        else -> null
      }
      if (use != null && price != null && days != null) {
        val km = java.math.BigDecimal(d.groupValues[1].replace(",", "")).multiply(java.math.BigDecimal(days)).stripTrailingZeros().toPlainString()
        return "fuel cost for $km km at ${use.groupValues[1]} l/100km and ${price.groupValues[1]} per litre"
      }
    }
    if (CHEAPER_ASK.containsMatchIn(t)) {
      val packs = PACK_SIZE_PRICE.findAll(t).toList()
      if (packs.size >= 2 && Regex(NUM).findAll(t).count() == packs.size * 2) {
        return "compare " + packs.joinToString(" and ") { "${it.groupValues[1]} ${it.groupValues[2]} for ${it.groupValues[3].replace(",", "")}" }
      }
    }
    if (LEFT_ASK.containsMatchIn(t)) PERCENTS_OFF_BASE.find(t)?.let { m ->
      val shares = Regex("(?i)($NUM)\\s*%").findAll(m.groupValues[2]).map { it.groupValues[1] }.toList()
      if (shares.isNotEmpty() && Regex(NUM).findAll(m.groupValues[2]).count() == shares.size) {
        return "${m.groupValues[1].replace(",", "")} * (100 - ${shares.joinToString(" - ")}) / 100"
      }
    }
    if (UNIT_PRICE_ASK.containsMatchIn(t) || Regex("(?i)\\bhow much\\b").containsMatchIn(t)) AMOUNT_AT_PRICE.find(t)?.let { m ->
      if (Regex(NUM).findAll(t).count() == 2) {
        val price = m.groupValues[2].replace(",", "")
        val amount = m.groupValues[1].replace(",", "")
        // "50 litres at 2.85 every week, how much a month?" repeats, so it is scaled to the period asked.
        val every = REPEATS.find(t.substring(m.range.last + 1))
        if (every == null) return "$price * $amount"
        val from = (every.groups[1]?.value ?: every.groupValues[2].removeSuffix("ly").replace("dai", "day")).lowercase()
        val ask = PERIOD_ASK.find(t)?.let { (it.groups[1]?.value ?: it.groupValues[2]).lowercase() }
        val factor = when (from to ask) {
          "day" to "week" -> "7"
          "day" to "month" -> "365 / 12"
          "day" to "year" -> "365"
          "week" to "month" -> "52 / 12"
          "week" to "year" -> "52"
          "month" to "year" -> "12"
          else -> null
        }
        if (factor != null) return "round($price * $amount * $factor, 2)"
      }
    }
    PERCENT_FEE_ON.find(t)?.let { m ->
      val scale = when (m.groupValues[3].lowercase()) { "million", "mn", "m" -> " * 1000000"; "thousand", "k" -> " * 1000"; else -> "" }
      return "${m.groupValues[2].replace(",", "")}$scale * ${m.groupValues[1]} / 100"
    }
    HOW_MANY_ML.find(t)?.let { m ->
      LITRES_AMOUNT.find(t)?.let { l -> return "ceil(${l.groupValues[1]} * 1000 / ${m.groupValues[1]})" }
    }
    AED_TO_AT.find(t)?.let { m -> return "round(${m.groupValues[1].replace(",", "")} / ${m.groupValues[2]}, 2)" }
    TO_AED_AT.find(t)?.let { m -> return "round(${m.groupValues[1].replace(",", "")} * ${m.groupValues[2]}, 2)" }
    SAVE_EACH_TO_HAVE.find(t)?.let { m ->
      val per = m.groupValues[1].lowercase()
      val span = m.groupValues[4].lowercase()
      val count = when {
        per == span -> m.groupValues[3]
        span == "year" && per == "month" -> "(${m.groupValues[3]} * 12)"
        span == "year" && per == "week" -> "(${m.groupValues[3]} * 52)"
        span == "month" && per == "week" -> "(${m.groupValues[3]} * 52 / 12)"
        else -> null
      }
      if (count != null) return "round(${m.groupValues[2].replace(",", "")} / $count, 2)"
    }
    EACH_TAKE_LEFT.find(t)?.let { m -> return "${m.groupValues[1]} - ${m.groupValues[2]} * ${m.groupValues[3]}" }
    COUNT_EACH_MONTH.find(t)?.let { m -> return "${m.groupValues[1]} * ${m.groupValues[2].replace(",", "")} * 12" }
    PRICE_FOR_UNITS.find(t)?.let { m -> return "round(${m.groupValues[1].replace(",", "")} / ${m.groupValues[2].replace(",", "")}, 3)" }
    DAYS_HOURS.find(t)?.let { m -> return hoursIn(m.groupValues[1], m.groupValues[2], m.groupValues[3]) }
    HOURS_DAYS.find(t)?.let { m -> return hoursIn(m.groupValues[2], m.groupValues[1], m.groupValues[3]) }
    LAST_MONTHS.find(t)?.let { m -> return "round(${m.groupValues[1].replace(",", "")} / ${m.groupValues[2].replace(",", "")}, 2)" }
    UP_YEARLY_FROM.find(t)?.let { m -> return "round(${m.groupValues[2].replace(",", "")} * (1 + ${m.groupValues[1]}/100)^${m.groupValues[3]}, 2)" }
    // "15% of 2400 plus 5% VAT" is a share first, which a rule further on works out.
    if (!Regex("(?i)%\\s*of\\b|\\b(?:off|discount)\\b").containsMatchIn(t)) WITH_VAT.find(t)?.let { m -> return "round(${m.groupValues[1].replace(",", "")} * (1 + ${m.groupValues[2]}/100), 2)" }
    AGE_IN_YEAR.find(t)?.let { m -> return "${m.groupValues[1]} + ${m.groupValues[2]} - ${java.time.LocalDate.now().year}" }
    if (NEXT_ASK.containsMatchIn(t)) EVERY_KM_AT.find(t)?.let { m ->
      return "ceil(${m.groupValues[2].replace(",", "")} / ${m.groupValues[1].replace(",", "")}) * ${m.groupValues[1].replace(",", "")}"
    }
    OFF_THEN_OFF.find(t)?.let { m ->
      return "${m.groupValues[2].replace(",", "")} * (1 - ${m.groupValues[1]}/100) * (1 - ${m.groupValues[3]}/100)"
    }
    if (MONTHLY_ASK.containsMatchIn(t)) FLAT_LOAN.find(t)?.let { m ->
      val p = m.groupValues[1].replace(",", "")
      val years = m.groupValues[3].toInt()
      return "round(($p + $p * ${m.groupValues[2]} / 100 * $years) / ${years * 12}, 2)"
    }
    PER_TERM_TERMS.find(t)?.let { m -> return "${m.groupValues[1].replace(",", "")} * ${m.groupValues[3]}" }
    PER_PERIOD_ASK.find(t)?.let { ask ->
      PAID_FOR_PERIODS.find(t)?.let { m ->
        val have = m.groupValues[3].lowercase()
        val want = ask.groupValues[1].lowercase()
        // "60000 in 2 years, how much each month?" is 60000 / (2 * 12).
        val each = when {
          have == want -> "1"
          have == "year" && want == "month" -> "12"
          have == "year" && want == "week" -> "52"
          have == "week" && want == "day" -> "7"
          else -> null
        }
        if (each != null) {
          val count = if (each == "1") m.groupValues[2] else "(${m.groupValues[2]} * $each)"
          return "round(${m.groupValues[1].replace(",", "")} / $count, 2)"
        }
      }
    }
    if (LITRES_ASK.containsMatchIn(t) && FUEL_PRICE.find(t) == null) EFFICIENCY.find(t)?.let { e ->
      KM_AMOUNT.findAll(t).firstOrNull { k -> k.range.first !in e.range }?.let { k ->
        return "round(${k.groupValues[1].replace(",", "")} / ${e.groupValues[1]}, 2)"
      }
    }
    if (ARRIVE_ASK.containsMatchIn(t) && LEAVES_TAKES.find(t) == null) {
      TAKES_LEAVES.find(t)?.let { m -> return "${m.groupValues[2].trim()} + ${m.groupValues[1].trim()}" }
      AT_TIME_LASTS.find(t)?.let { m -> return "${m.groupValues[1].trim()} + ${m.groupValues[2].trim()}" }
    }
    OFF_THEN_VAT.find(t)?.let { m ->
      val rate = java.math.BigDecimal(m.groupValues[1])
      val price = java.math.BigDecimal(m.groupValues[2].replace(",", ""))
      val after = price.multiply(java.math.BigDecimal(100).subtract(rate)).divide(java.math.BigDecimal(100), 2, java.math.RoundingMode.HALF_UP)
      return "${after.stripTrailingZeros().toPlainString()} plus ${m.groupValues[3].trim()}${if (m.groupValues[3].isNotBlank()) " " else ""}VAT".replace("  ", " ")
    }
    SAVE_PER.find(t)?.let { m ->
      val a = m.groupValues[1].replace(",", "")
      val b = m.groupValues[2].replace(",", "")
      return if (m.groupValues[3].lowercase() == "year") "($a - $b) * 12" else "$a - $b"
    }
    EFFICIENCY.find(t)?.let { e ->
      val price = FUEL_PRICE.find(t)
      val km = TRIP_KM.find(t)
      if (price != null && km != null) {
        return "fuel cost for ${km.groupValues[1].replace(",", "")} km at ${e.groupValues[1]} km/l and ${price.groupValues[1]} per litre"
      }
    }
    PER_EACH.find(t)?.let { m -> return "${m.groupValues[1].replace(",", "")} * ${m.groupValues[4].replace(",", "")}" }
    WORKERS.find(t)?.let { m -> return "${m.groupValues[1]} * ${m.groupValues[3]} / ${m.groupValues[5]}" }
    BOUGHT_SOLD.find(t)?.let { m ->
      val buy = m.groupValues[1].replace(",", "")
      val sell = m.groupValues[2].replace(",", "")
      val rest = m.groupValues[3].lowercase()
      if (Regex("percent|%|percentage").containsMatchIn(rest)) return "percent change from $buy to $sell"
      if (Regex("profit|loss|lose|lost|gain|make|made").containsMatchIn(rest)) return "$sell - $buy"
    }
    WAS_NOW.find(t)?.let { m -> return "percent change from ${m.groupValues[1].replace(",", "")} to ${m.groupValues[2].replace(",", "")}" }
    if (LEFT_ASK.containsMatchIn(t)) {
      INCOME_FIRST.find(t)?.let { first ->
        val rest = t.substring(first.range.last + 1)
        // "I earn 45 an hour for 160 hours and spend 500" is pay first: that is left to the pay sums.
        val hourly = Regex("(?i)^\\s*(?:aed|dirhams?|dhs)?\\s*(?:an?|per|each|every)\\s+(?:hour|day|week)\\b|\\d\\s*(?:hours?|hrs?|days?|weeks?)\\b").containsMatchIn(rest)
        val costs = if (hourly) emptyList() else Regex("(?i)[a-z]+\\s*(?:is|of|:)?\\s*(?:aed\\s*)?($NUM)").findAll(rest)
          .map { it.groupValues[1].replace(",", "") }.toList()
        if (costs.size >= 2 && costs.size <= 12) return "${first.groupValues[1].replace(",", "")} - " + costs.joinToString(" - ")
      }
    }
    CIRCLE.find(t)?.let { m ->
      val n = m.groupValues[3].replace(",", "")
      val r = if (m.groupValues[2].lowercase() == "radius") n else "($n / 2)"
      return if (m.groupValues[1].lowercase() == "area") "pi * $r^2" else "2 * pi * $r"
    }
    RECT_PERIMETER.find(t)?.let { m -> return "2 * (${m.groupValues[1].replace(",", "")} + ${m.groupValues[2].replace(",", "")})" }
    VERB_SUM.find(t)?.let { m ->
      val a = m.groupValues[2].replace(",", "")
      val b = m.groupValues[4].replace(",", "")
      val ok = when (m.groupValues[1].lowercase()) {
        "divide" -> m.groupValues[3].lowercase() == "by"
        "multiply" -> m.groupValues[3].lowercase() in setOf("by", "and", "with")
        "subtract" -> m.groupValues[3].lowercase() == "from"
        else -> m.groupValues[3].lowercase() in setOf("and", "to", "with")
      }
      if (ok) {
        return when (m.groupValues[1].lowercase()) {
          "divide" -> "$a / $b"
          "multiply" -> "$a * $b"
          "subtract" -> "$b - $a"
          else -> "$a + $b"
        }
      }
    }
    PER_ITEM.find(t)?.let { m -> return "${m.groupValues[1].replace(",", "")} / ${m.groupValues[2]}" }
    AFFORD_ASK.find(t)?.let { m -> return "how many at ${m.groupValues[1]} with ${m.groupValues[2]}" }
    AFFORD_ASK_FIRST.find(t)?.let { m -> return "how many at ${m.groupValues[2]} with ${m.groupValues[1]}" }
    if (CHANGE_ASK.containsMatchIn(t)) {
      FROM_TO.find(t)?.let { m -> return "percent change from ${m.groupValues[1].replace(",", "")} to ${m.groupValues[2].replace(",", "")}" }
    }
    MONTHLY_YEARS.find(t)?.let { m ->
      if (t.substring(0, m.range.first).none { it.isDigit() }) return "${m.groupValues[1].replace(",", "")} * 12 * ${m.groupValues[2]}"
    }
    if (ORIGINAL_ASK.containsMatchIn(t)) {
      AFTER_DISCOUNT.find(t)?.let { m ->
        val off = java.math.BigDecimal(m.groupValues[2].replace(",", ""))
        if (off > java.math.BigDecimal.ZERO && off < java.math.BigDecimal(100)) {
          val keep = (java.math.BigDecimal(100) - off).divide(java.math.BigDecimal(100)).stripTrailingZeros().toPlainString()
          return "${m.groupValues[1].replace(",", "")} / $keep"
        }
      }
    }
    SAME_RATE.find(t)?.let { m ->
      fun unit(u: String) = u.lowercase().removeSuffix("s").let { if (it == "kilo") "kg" else if (it == "liter" || it == "litre") "l" else if (it == "gram") "g" else if (it == "meter" || it == "metre") "m" else if (it == "boxe") "box" else it }
      if (unit(m.groupValues[2]) == unit(m.groupValues[5])) {
        return "${m.groupValues[3].replace(",", "")} / ${m.groupValues[1].replace(",", "")} * ${m.groupValues[4].replace(",", "")}"
      }
    }
    RATE_ASK.find(t)?.let { ask ->
      AMOUNT_IN.find(t)?.let { m ->
        if (m.groupValues[4].lowercase().removeSuffix("s") == ask.groupValues[1].lowercase()) return "${m.groupValues[1].replace(",", "")} / ${m.groupValues[3]}"
      }
    }
    GIVEN_RATE.find(t)?.let { m ->
      val from = Regex.escape(m.groupValues[1])
      val amounts = Regex("(?i)(?<![\\d.])($NUM)\\s*$from\\b").findAll(t).filter { a -> a.range.first !in m.range && a.groupValues[1] != "1" }.toList()
      if (amounts.size == 1) return "${amounts[0].groupValues[1].replace(",", "")} * ${m.groupValues[2].replace(",", "")}"
    }
    ADDED_FEE.findAll(t).toList().takeIf { it.isNotEmpty() }?.let { fees ->
      RATE_FOR.find(t)?.let { m ->
        return "${m.groupValues[1].replace(",", "")} * ${m.groupValues[3]}" + fees.joinToString("") { " + ${it.groupValues[1].replace(",", "")}" }
      }
    }
    if (WHEN_ASK.containsMatchIn(t)) EARLY.find(t)?.let { m -> return "${m.groupValues[2]} before ${m.groupValues[1]}" }
    if (PER_SIZE_ASK.containsMatchIn(t)) {
      SIZE_PRICE.find(t)?.let { m ->
        val ask = PER_SIZE_ASK.find(t)!!.groupValues[1].lowercase()
        if (m.groupValues[2].lowercase().startsWith(ask.take(1))) return "round(${m.groupValues[3].replace(",", "")} / ${m.groupValues[1]}, 2)"
      }
    }
    PEOPLE_USE.find(t)?.let { m -> return "${m.groupValues[2].replace(",", "")} / ${m.groupValues[1]} * ${m.groupValues[3]}" }
    PER_AREA.find(t)?.let { m -> return "${m.groupValues[1].replace(",", "")} * ${m.groupValues[2].replace(",", "")}" }
    if (Regex("(?i)\\b(?:each|per person|a person|one person|everyone)\\b").containsMatchIn(t)) {
      SERVICE_EACH.find(t)?.let { m -> return "round((${m.groupValues[1].replace(",", "")} + ${m.groupValues[2]}%) / ${m.groupValues[3]}, 2)" }
    }
    YEAR_TO_MONTH.find(t)?.let { m ->
      return "round(${m.groupValues[1].replace(",", "")} / ${if (m.groupValues[2].lowercase() == "week") "52" else "12"}, 2)"
    }
    if (Regex("(?i)\\b(?:a|per|each|every)\\s+week\\b[^?!]*\\?|weekly").containsMatchIn(t)) {
      EACH_WAY.find(t)?.let { m -> return "${m.groupValues[1].replace(",", "")} * 2 * ${m.groupValues[3]}" }
    }
    if (RANGE_ASK.containsMatchIn(t)) FUEL_RANGE.find(t)?.let { m -> return "${m.groupValues[1].replace(",", "")} / ${m.groupValues[2]} * 100" }
    if (HOURS_ASK.containsMatchIn(t)) BREAK.find(t)?.let { b -> workedLessBreak(t, b)?.let { return it } }
    if (HOURS_ASK.containsMatchIn(t)) FROM_TO_TIME.find(t)?.let { m -> return "hours between ${m.groupValues[1]} and ${m.groupValues[2]}" }
    if (MONTHS_ASK.containsMatchIn(t) && !t.contains("%")) OWE_PAY.find(t)?.let { m ->
      return "ceil(${m.groupValues[1].replace(",", "")} / ${m.groupValues[2].replace(",", "")})"
    }
    LOSES_YEARLY.find(t)?.let { m ->
      val years = AFTER_YEARS.find(t)?.groupValues?.get(1)
      val prices = Regex("(?i)(?<![\\d.])($NUM)(?!\\s*%|\\s*years?|\\d)").findAll(t)
        .map { it.groupValues[1].replace(",", "") }.filter { it != years && it != m.groupValues[1] }.toList()
      if (years != null && prices.size == 1) return "round(${prices[0]} * (1 - ${m.groupValues[1]} / 100)^$years, 2)"
    }
    BATTERY_LAST.find(t)?.let { m ->
      val drop = m.groupValues[1].toDouble()
      val left = m.groupValues[2].toDouble()
      if (drop > 0 && left <= 100) return "${Math.round(left / drop * 60)} minutes + 0 minutes"
    }
    PERCENT_OF_PLUS.find(t)?.let { m ->
      return "${m.groupValues[2].replace(",", "")} * ${m.groupValues[1]} / 100 + ${m.groupValues[3]}%"
    }
    HOURLY_FOR.find(t)?.takeIf { UNIT_PRICE_ASK.containsMatchIn(t) || Regex("(?i)\\b(?:earn|make|get|paid|pay)\\b").containsMatchIn(t) }
      ?.takeIf { !Regex("(?i)\\b(?:left|spend|spent|minus|tax|after)\\b").containsMatchIn(t) }
      ?.let { m -> return "${m.groupValues[1].replace(",", "")} * ${m.groupValues[2].replace(",", "")}" }
    if (!t.contains('%') && !Regex("(?i)\\b(?:tip|tips|vat|tax|service|discount|off)\\b").containsMatchIn(t) && PERSON_ASK.containsMatchIn(t)) {
      PAID_FOR_PEOPLE.find(t)?.let { m -> return "split ${m.groupValues[1].replace(",", "")} between ${m.groupValues[2]}" }
    }
    GOES_ON_PERCENT.find(t)?.let { m ->
      fun valueOf(noun: String) =
        Regex("(?i)\\b${Regex.escape(noun)}s?\\s+(?:is|of|=|costs?|was|are|comes to)\\s+(?:aed\\s*)?($NUM)").find(t)?.groupValues?.get(1)?.replace(",", "")
      val part = valueOf(m.groupValues[1])
      val whole = listOf("salary", "income", "pay", "earnings", "budget", "wage").firstNotNullOfOrNull { valueOf(it) }
      if (whole != null && part != null) return "$part is what percent of $whole"
    }
    CANS_MAKE.find(t)?.let { m -> return "ceil(${m.groupValues[3]} * 1000 / ${m.groupValues[1]})" }
    ITEM_AT.findAll(t).toList().takeIf { it.size >= 2 }?.let { items ->
      return items.joinToString(" + ") { "${it.groupValues[1]} * ${it.groupValues[3].replace(",", "")}" }
    }
    LASTS_USED.find(t)?.let { m -> return "${m.groupValues[1]} - ${m.groupValues[2]}" }
    PERCENT_POINTS.find(t)?.let { m ->
      val a = m.groupValues[1].replace(",", "")
      val b = m.groupValues[2].replace(",", "")
      return if (a.toDouble() >= b.toDouble()) "$a - $b" else "$b - $a"
    }
    if (AMOUNT_ASK.containsMatchIn(t)) {
      PER_HAVE.find(t)?.takeIf { m -> !Regex("(?i)^(?:sec|min|hour|hr|day|week|month|year)").containsMatchIn(m.groupValues[2]) }
        ?.let { m -> return "${m.groupValues[1].replace(",", "")} * ${m.groupValues[4].replace(",", "")}" }
    }
    WHOLE_ASK.find(t)?.let { w ->
      PART_PRICE.find(t)?.let { m ->
        val grams = m.groupValues[2].lowercase().startsWith("g")
        val whole = w.groupValues[1].lowercase()
        if (grams == whole.startsWith("k")) return "round(${m.groupValues[3].replace(",", "")} / ${m.groupValues[1].replace(",", "")} * 1000, 2)"
      }
    }
    ADD_PERCENT.find(t)?.let { m -> return "${m.groupValues[2].replace(",", "")} + ${m.groupValues[1]}%" }
    DIFFERENCE.find(t)?.let { m ->
      val a = m.groupValues[1].replace(",", "")
      val b = m.groupValues[2].replace(",", "")
      return if (a.toDouble() >= b.toDouble()) "$a - $b" else "$b - $a"
    }
    if (!t.contains('%') && !Regex("(?i)\\b(?:tip|tips|vat|tax|service|discount|off)\\b").containsMatchIn(t)) {
      SHARE_PEOPLE.find(t)?.let { m -> return "split ${m.groupValues[2].replace(",", "")} between ${m.groupValues[1]}" }
      SPLIT_AFTER.find(t)?.let { m -> return "split ${m.groupValues[1].replace(",", "")} between ${m.groupValues[2]}" }
    }
    if (EACH_ASK.containsMatchIn(t)) {
      PACK_PRICE.find(t)?.let { m -> return "round(${m.groupValues[3].replace(",", "")} / ${m.groupValues[1]}, 2)" }
    }
    MONTHS_OF.find(t)?.let { m -> return "${m.groupValues[2].replace(",", "")} * ${m.groupValues[1]}" }
    if (ARRIVE_ASK.containsMatchIn(t)) {
      LEAVES_TAKES.find(t)?.let { m -> return "${m.groupValues[1].trim()} + ${m.groupValues[2].trim()}" }
    }
    // Pay and spending with something taken off ("how much is left") is more than one price times an amount.
    if (UNIT_PRICE_ASK.containsMatchIn(t) && !Regex("(?i)\\b(?:left|remain|remaining|save|saving|spend|spent|earn|earned|salary|minus|per\\s+100\\s*km|drive|trip|journey)\\b").containsMatchIn(t)) {
      // Each price per unit goes with the one amount in that unit, so "2 kg of rice at 8.50 per kg
      // and 3 litres of milk at 6 per litre" is 8.50 * 2 + 6 * 3.
      val prices = UNIT_PRICE.findAll(t).toList()
      val parts =
        prices.mapNotNull { m ->
          val unit = m.groupValues[2].lowercase().removeSuffix("s").take(4)
          val amounts =
            Regex("(?i)(?<![\\d.])($NUM)\\s*(${unitWords(unit)})\\b").findAll(t)
              .filter { a -> prices.none { p -> a.range.first in p.range } && a.groupValues[1] != "1" }.toList()
          // With the same unit twice ("3 kg apples at 7.5 a kg and 2 kg bananas at 6 a kg"), each
          // price goes with the amount just before it.
          val sameUnit = prices.count { p -> p.groupValues[2].lowercase().removeSuffix("s").take(4) == unit }
          val amount = if (amounts.size == 1) amounts[0] else if (amounts.size != sameUnit) null else amounts.lastOrNull { a -> a.range.last < m.range.first && prices.none { p -> p !== m && p.range.first > a.range.last && p.range.first < m.range.first } }
          if (amount != null) "${m.groupValues[1].replace(",", "")} * ${amount.groupValues[1].replace(",", "")}" else null
        }
      if (parts.isNotEmpty() && parts.size == prices.size) {
        val fees = ADDED_FEE.findAll(t).joinToString("") { " + ${it.groupValues[1].replace(",", "")}" }
        val base = BASE_PLUS.find(t)?.let { "${it.groupValues[1].replace(",", "")} + " }.orEmpty()
        return base + parts.joinToString(" + ") + fees
      }
    }
    MINUTES_FRACTION.find(t)?.let { m -> return "${m.groups[1]?.value ?: m.groupValues[2]}/60 + 0/1" }
    if (PER_HOUR_ASK.containsMatchIn(t)) {
      MONTH_PAY_WEEK_HOURS.find(t)?.let { m -> return "round(${m.groupValues[1].replace(",", "")} * 12 / (${m.groupValues[2]} * 52), 2)" }
    }
    if (IN_A_YEAR_ASK.containsMatchIn(t)) {
      PERCENT_EACH_MONTH.find(t)?.let { m -> return "${m.groupValues[2].replace(",", "")} * ${m.groupValues[1]} / 100 * 12" }
    }
    RECIPE_AMOUNT_FIRST.find(t)?.let { m -> return "${m.groupValues[1].replace(",", "")} / ${m.groupValues[2]} * ${m.groupValues[3]}" }
    RECIPE_SCALE.find(t)?.let { m -> return "${m.groupValues[2].replace(",", "")} / ${m.groupValues[1]} * ${m.groupValues[3]}" }
    // A price per litre makes it a trip cost, which the fuel cost rule further on works out.
    if (FUEL_ASK.containsMatchIn(t) && FUEL_PRICE.find(t) == null && !Regex("(?i)\\b(?:cost|costs|price|spend)\\b").containsMatchIn(t)) {
      PER_100_KM.find(t)?.let { m ->
        val trip = KM_AMOUNT.findAll(t).filter { k -> k.range.first !in m.range }.toList()
        if (trip.size == 1) return "${m.groupValues[1].replace(",", "")} * ${trip[0].groupValues[1].replace(",", "")} / 100"
      }
    }
    if (FREE_ASK.containsMatchIn(t)) {
      STORAGE_USED.find(t)?.let { m ->
        val total = m.groupValues[1].replace(",", "")
        val used = m.groupValues[3].replace(",", "")
        if (total.toDouble() > used.toDouble()) return "$total - $used"
      }
    }
    NAMED_PERCENT.find(t)?.let { m ->
      fun valueOf(noun: String) =
        Regex("(?i)\\b${Regex.escape(noun)}s?\\s+(?:is|of|=|costs?|was|are|comes to)\\s+(?:aed\\s*)?($NUM)").find(t)?.groupValues?.get(1)?.replace(",", "")
      val whole = valueOf(m.groupValues[1])
      val part = valueOf(m.groupValues[2])
      if (whole != null && part != null) return "$part is what percent of $whole"
    }
    DAILY_FOR.find(t)?.let { m ->
      val per = m.groupValues[2].lowercase().let { if (it == "night") "day" else it }
      val over = m.groupValues[4].lowercase().removeSuffix("s").let { if (it == "night") "day" else it }
      // "I earn 45 an hour and work 8 hours a day for 22 days" is a pay sum, not "8 * 22".
      if (per == over && t.substring(0, m.range.first).none { it.isDigit() }) return "${m.groupValues[1].replace(",", "")} * ${m.groupValues[3]}"
    }
    DAILY_TO.find(t)?.let { m ->
      val n = m.groupValues[1].replace(",", "")
      val days = when (m.groupValues[3].lowercase()) {
        "week" -> "7"
        "month" -> "30"
        else -> "365"
      }
      // "3 coffees a day at 12 AED each, how much a month?" is "3 * 12 * 30", not "3 * 30".
      val others = Regex(NUM).findAll(t).filter { o -> o.range.first !in m.groups[1]!!.range }.toList()
      if (others.isEmpty()) return "$n * $days"
      val price = DAILY_PRICE.find(t)
      if (others.size == 1 && price != null && price.groups[1]!!.range.first == others[0].range.first) {
        return "$n * ${price.groupValues[1].replace(",", "")} * $days"
      }
    }
    DOWN_PAYMENT.find(t)?.let { m -> return "${m.groupValues[2]}% of ${m.groupValues[1].replace(",", "")}" }
    if (SPEED_ASK.containsMatchIn(t)) DISTANCE_IN_TIME.find(t)?.let { m -> return "speed for ${m.groupValues[1]}" }
    WEEKLY_TO.find(t)?.let { m ->
      if (Regex(NUM).findAll(t).count() == 1) {
        val n = m.groupValues[1].replace(",", "")
        return if (m.groupValues[2].lowercase() == "year") "$n * 52" else "round($n * 52 / 12, 2)"
      }
    }
    MONTH_TO_DAY.find(t)?.let { m ->
      if (Regex(NUM).findAll(t).count() == 1) return "round(${m.groupValues[1].replace(",", "")} * 12 / 365, 2)"
    }
    INSTALMENTS.find(t)?.let { m -> return "round(${m.groupValues[1].replace(",", "")} / ${m.groupValues[2]}, 2)" }
    INTO_GROUPS.find(t)?.let { m -> return "how many at ${m.groupValues[2]} with ${m.groupValues[1]}" }
    if (DURATION_ASK.containsMatchIn(t)) {
      val parts = BATCH_DURATION.findAll(t).toList()
      if (parts.size >= 2 && Regex(NUM).findAll(t).count() == parts.size * 2) {
        val minutes = parts.sumOf { p -> p.groupValues[1].toDouble() * p.groupValues[2].toDouble() * (if (p.groupValues[3].lowercase().startsWith("h")) 60 else 1) }
        return "${Math.round(minutes)} minutes + 0 minutes"
      }
    }
    BATTERY.find(t)?.let { m ->
      val left = m.groupValues[1].toDouble()
      val drop = m.groupValues[2].toDouble()
      if (drop > 0 && left <= 100) return "${Math.round(left / drop * 60)} minutes + 0 minutes"
    }
    TURN_AGE.find(t)?.let { m -> return "${m.groupValues[1]} + ${m.groupValues[2]}" }
    LEAVE_BEFORE.find(t)?.let { m ->
      val extra = if (m.groupValues[4].isNotEmpty()) " ${m.groupValues[4]} minutes" else ""
      val unit = if (m.groupValues[3].lowercase().startsWith("h")) "hours" else "minutes"
      return "${m.groupValues[1]} - ${m.groupValues[2]} $unit$extra"
    }
    TIP_THEN_SPLIT.find(t)?.let { m -> return "split ${m.groupValues[3]} between ${m.groupValues[4]} with ${m.groupValues[1]}% ${m.groupValues[2]}" }
    t = joinTimeParts(t)
    t = PERCENT_WORD.replace(t, "$1%")
    t = REVERSE_VAT.replace(t, "$1 including VAT")
    t = MINUS_VAT.replace(t, "$1 including VAT")
    t = POWER_WORD.replace(t) { "${it.groupValues[1]}^${if (it.groupValues[2].lowercase() == "squared") 2 else 3}" }
    t = DAYS_OLD.replace(t, "days since ")
    t = Regex("(?i)\\buntil midnight\\b").replace(t, "until 12 am")
    t = Regex("(?i)\\bbetween (?:today|now) and\\b").replace(t, "until")
    t = Regex("(?i)\\buntil noon\\b").replace(t, "until 12 pm")
    t = DAY_ON.replace(t, "what day is ")
    if (DURATION_ASK.containsMatchIn(t)) {
      EACH_DURATION.find(t)?.let { m ->
        val amount = (m.groupValues[1].ifEmpty { m.groupValues[3] }).toDouble()
        val unit = m.groupValues[2].ifEmpty { m.groupValues[4] }.lowercase()
        val counts = COUNT_THING.findAll(t).filter { c -> c.range.first !in m.range }.toList()
        if (counts.size == 1 && !Regex("\\d\\s*[+*/×x]\\s*\\d").containsMatchIn(t)) {
          val minutes = Math.round(amount * (if (unit.startsWith("h")) 60 else 1) * counts[0].groupValues[1].toLong())
          return "$minutes minutes + 0 minutes"
        }
      }
    }
    if (OVER_ASK.containsMatchIn(t)) {
      val over = OVER_LIMIT.find(t)?.let { it.groupValues[1] to it.groupValues[2] }
        ?: LIMIT_FIRST.find(t)?.let { it.groupValues[2] to it.groupValues[1] }
      if (over != null) {
        val (weight, limit) = over.first.replace(",", "") to over.second.replace(",", "")
        if (weight.toDouble() > limit.toDouble()) {
          val fee = EXTRA_FEE.find(t)?.groupValues?.get(1)?.replace(",", "")
          return if (fee != null) "($weight - $limit) * $fee" else "$weight - $limit"
        }
      }
    }
    t = AS_DECIMAL.replace(t, "$1")
    AS_FRACTION.find(t)?.let { m ->
      val digits = m.groupValues[2]
      val whole = m.groupValues[1].ifEmpty { "0" }.toLong()
      val top = whole * Math.pow(10.0, digits.length.toDouble()).toLong() + digits.toLong()
      return "$top/1${"0".repeat(digits.length)} + 0/1"
    }
    t = PERCENT_AS_DECIMAL.replace(t, "$1 / 100")
    t = DECIMAL_AS_PERCENT.replace(t, "$1 is what percent of 1")
    // "How wide is a 55 inch TV?" keeps the TV, so the calculator gives its width and height.
    SCREEN.find(t)?.let { m ->
      if (SCREEN_SIZE_ASK.containsMatchIn(t)) {
        return "how big is a ${m.groupValues[1]} inch tv"
      }
    }
    t = SCREEN.replace(t, "$1 inches")
    t = DISCOUNT.replace(t, "$2% off $1")
    // "3 shirts at 89 each and 2 pants at 120 each, what's the total?" is 3 * 89 + 2 * 120.
    val items = EACH_ITEM.findAll(t).toList()
    if (items.isNotEmpty() && (items.size > 1 || TOTAL_ASK.containsMatchIn(t))) {
      val sum = items.joinToString(" + ") { "${it.groupValues[1]} * ${it.groupValues[2].replace(",", "")}" }
      // "...and got 10% off" or "plus 5% VAT" after the items is taken off or added to the whole total.
      val after = t.substring(items.last().range.last + 1)
      val off = Regex("(?i)(?<![\\d.])($NUM)\\s*%\\s*(?:off|discount)\\b|\\b(?:discount|off)\\s+of\\s+($NUM)\\s*%").find(after)
      val vat = Regex("(?i)(?<![\\d.])($NUM)\\s*%\\s*(?:vat|tax)\\b|\\b(?:vat|tax)\\b").find(after)
      var total = if (off != null) "($sum) - ${off.groupValues[1].ifEmpty { off.groupValues[2] }}%" else sum
      if (vat != null) total = "($total) + ${vat.groupValues[1].ifEmpty { "5" }}%"
      return total
    }
    // "What percent is 45 of 180?", "what % of 180 is 45?" and "45 out of 60 as a percentage"
    // are "45 is what percent of 180".
    t = WHAT_PERCENT.replace(t, "$1 is what percent of $2")
    t = WHAT_PERCENT_OF.replace(t, "$2 is what percent of $1")
    t = OUT_OF_PERCENT.replace(t, "$1 is what percent of $2")
    // "My salary is 15000, how much is 5% of it?" is "5% of 15000".
    OF_IT.find(t)?.let { m ->
      Regex(NUM).findAll(t.substring(0, m.range.first)).lastOrNull()?.let { n ->
        t = t.replaceRange(m.range, "${m.groupValues[1]} of ${n.value}")
      }
    }
    // "split 1250 rent between 3 people" is "split 1250 between 3 people".
    t = SPLIT_NOUN.replace(t, "split $1 $2")
    // "convert 180 C to F for my oven" is "convert 180 C to F".
    t = TRAILING_PURPOSE.replace(t, "")
    if (HOW_LONG.containsMatchIn(t) || HOURS_ASK.containsMatchIn(t)) {
      SLEEP_WAKE.find(t)?.let { m -> return "how long from ${m.groupValues[1].trim()} to ${m.groupValues[2].trim()}" }
    }
    t = AVERAGE_NOUN.replace(t) { "${it.groupValues[1]} of" }
    LIST_THEN_AVERAGE.find(t)?.let { m ->
      // Years are a list of dates, not numbers to add up: "2019, 2020 and 2021 sales".
      val years = Regex("\\d+").findAll(m.groupValues[1]).all { it.value.length == 4 && it.value.toInt() in 1900..2100 }
      if (!years) return "${m.groupValues[2].lowercase()} of ${m.groupValues[1]}"
    }
    t =
      WORD_SIGN.replace(t) {
        when (it.groupValues[1].lowercase()) {
          "plus" -> " + "
          "minus" -> " - "
          else -> " / "
        }
      }
    return t
  }

  private fun search(question: String): Result? {
    val q = NaturalDates.toIso(namedDays(plainNumbers(everyday(question.trim()))))
    if (q.length > LONGEST) return null
    val words = q.split(Regex("\\s+"))
    for (i in words.indices) {
      var part = words.drop(i).joinToString(" ")
      part = SENTENCE_END.replace(part, "").trim()
      part = FILLER.replace(part, "").trim()
      if (part.none { it.isDigit() } && !NO_NUMBER_NEEDED.containsMatchIn(part)) continue
      val pure = PURE_MATH.matches(part)
      // A date or a phone number ("050-123-4567") is not a subtraction: plain minus needs spaces.
      if (pure && (DATE.containsMatchIn(part) || part.none { it in "+*/×÷^%" } && !SPACED_MINUS.containsMatchIn(part))) {
        continue
      }
      if (!pure && part.split(Regex("\\s+")).size < 2) continue
      // Starting just after an amount would drop part of it: "5 feet 8 inches in cm" is not
      // "8 inches in cm", and "5 kg 200 g" is not "200 g".
      // "12% of 3500 …" is one sum: starting at "3500" would drop the percent.
      if (i > 1 && words[i - 1].equals("of", true) && words[i - 2].endsWith("%")) continue
      // Starting just after a sign would drop the start of the sum: "7 x 8 + 12" is not "8 + 12".
      if (i > 1 && OPERATOR_WORD.matches(words[i - 1]) && words[i - 2].any { it.isDigit() }) continue
      // "45 of 180" alone is not a sum: "of" means times only after a percent or a fraction.
      if (BARE_OF.matches(part)) continue
      if (i > 0 && (words[i - 1].any { it.isDigit() } || i > 1 && words[i - 2].any { it.isDigit() } && UNIT_WORD.matches(words[i - 1]))) continue
      val result =
        try {
          Calculator.evaluate(part)
        } catch (e: Exception) {
          null
        } ?: continue
      // "Working days until …" must never be answered with calendar days.
      if (WORKING.containsMatchIn(q) && !result.contains("working day")) continue
      return Result(part, result)
    }
    return null
  }

  /**
   * The line shown under the answer. The helper sums are tidied ("625/1000 + 0/1" is "625/1000",
   * "how many at 45 with 200" is "200 / 45"), and a whole question in Arabic, or a long one, shows
   * only the result, since the sum reads left to right.
   */
  fun shown(r: Result): String {
    var e = r.expression.trim().removeSuffix("?").trim()
    e = e.replace(Regex(" \\+ 0/1$"), "").replace(Regex(" \\+ 0 minutes$"), "")
    e = Regex("^how many at (\\S+) with (\\S+)$").replace(e, "$2 / $1")
    e = Regex("^round\\((.+), 2\\)$").replace(e, "$1")
    e = Regex("(?i)^(?:how much is|what is|what's|whats|convert|calculate|work out)\\s+").replace(e, "")
    // A long result already says what was worked out.
    if (Regex("\\p{IsArabic}").containsMatchIn(e) || e.length > 60 || r.result.length > 60 || e.equals(r.result, true)) {
      return r.result
    }
    return "$e = ${r.result}"
  }

  /** The expression with helper parts taken out, so the model reads "200 / 45", not "how many at 45 with 200". */
  private fun readable(expression: String): String =
    Regex("^how many at (\\S+) with (\\S+)$").replace(
      expression.replace(Regex(" \\+ 0/1$"), "").replace(Regex(" \\+ 0 minutes$"), "").replace(Regex("^round\\((.+), 2\\)$"), "$1"),
      "$2 / $1",
    )

  /** The result before any brackets: "76.70 each for 4" from "76.70 each for 4 (260 + 18% tip ...)". */
  internal fun answerPart(result: String): String = result.substringBefore(" (").trim().ifEmpty { result }

  /**
   * True when the model's answer leaves out the worked-out figure, so the app can say what the
   * calculator got. Only plain numbers are checked: times, dates and words can be written many ways.
   */
  fun differs(r: Result, answer: String): Boolean {
    val part = answerPart(r.result)
    if (part.contains(':')) return false
    val want = Regex("^-?\\d[\\d,]*(?:\\.\\d+)?").find(part.trim())?.value?.let { number(it) } ?: return false
    if (answer.isBlank()) return false
    return NUMBER.findAll(latinDigits(answer)).none { m ->
      val got = number(m.value) ?: return@none false
      close(got, want)
    }
  }

  private val NUMBER = Regex("-?\\d[\\d,]*(?:\\.\\d+)?")

  private fun latinDigits(text: String): String =
    buildString {
      for (c in text) {
        append(
          when (c) {
            in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
            '\u066B' -> '.'
            '\u066C' -> ','
            else -> c
          },
        )
      }
    }

  private fun number(text: String): java.math.BigDecimal? =
    text.replace(",", "").toBigDecimalOrNull()

  /** Equal, or the same once rounded to the fewer decimal places of the two (33.33 and 33.333). */
  private fun close(a: java.math.BigDecimal, b: java.math.BigDecimal): Boolean {
    if (a.compareTo(b) == 0) return true
    val places = minOf(a.stripTrailingZeros().scale(), b.stripTrailingZeros().scale())
    // A whole number only matches itself, so "1 bottle" doesn't pass for 0.75.
    if (places <= 0) return false
    return a.setScale(places, java.math.RoundingMode.HALF_UP).compareTo(b.setScale(places, java.math.RoundingMode.HALF_UP)) == 0
  }

  /** The line the app adds above an answer that left out the worked-out figure. */
  fun differsFigure(r: Result): String = r.result

  /** A line for the system prompt with the worked-out sum. */
  fun note(r: Result): String =
    " The app's calculator already worked this out from the question: \"${readable(r.expression)}\" = ${r.result}. " +
      "If this is what was asked, the answer is ${answerPart(r.result)}: give that exact figure first and do not " +
      "work the sum out again in your head, since it is already right. Any part in brackets only shows how it was " +
      "worked out. " +
      "If it is not what was asked, ignore it." +
      (if (r.expression.any { it in '\u0600'..'\u06FF' }) {
        " The question is in Arabic, so answer in Arabic: write every word of the result in Arabic, " +
          "such as days, months, hours and minutes, and keep the figures as they are. " +
          "Answer in one short sentence and do not repeat the question."
      } else {
        ""
      })
}
