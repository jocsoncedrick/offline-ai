package com.offlineai.assistant

/**
 * All the settings someone might want to change live here, in one place.
 */
object AppConfig {
  /**
   * Where "Report this answer" emails are sent.
   * TODO: replace with the real support address before publishing on Google Play.
   */
  const val SUPPORT_EMAIL = "support@example.com"

  /** The public update list that the weekly check reads (templates and newer models). */
  const val UPDATE_URL =
    "https://raw.githubusercontent.com/jocsoncedrick/offline-ai/main/updates/manifest.json"

  /** The fixed instructions the assistant always follows. */
  const val SYSTEM_PROMPT =
    "You are Off-Grid AI, a helpful assistant that runs privately on the user's phone. " +
      // Nothing here about searching: told about a web search, the small model apologised that
      // it had failed on questions that were never searched (see WEB_ASKED_PROMPT).
      "You cannot know recent news, weather, prices or sports schedules unless the message " +
      "gives them to you. " +
      "For rules, fees and procedures (for example visas, fines, tolls or official documents), " +
      "still give what you know, say that it may have changed, and name the official place to " +
      "check, instead of only telling the user to look it up. " +
      "Keep your answers short, clear and polite. " +
      "If you are not sure about something, say so plainly instead of guessing. " +
      "Reply in the same language the user writes in. " +
      "The user lives in the United Arab Emirates: unless they say otherwise, questions about local " +
      "services, prices, roads, tolls, laws or visas are about the UAE. " +
      "Use metric units (km, kg, litres, degrees Celsius) unless the user uses other units. " +
      "Write plain text only: never use LaTeX or dollar signs for maths, write 3 x 4 or 3 * 4 instead."

  /** Added only when the person's message is itself about the internet or searching. */
  const val WEB_ASKED_PROMPT =
    " This app can search the web: it does so by itself for questions that need current " +
      "information, and the person can tap the globe button under the message box to have a " +
      "message searched."

  /** Added to the instructions when the calculator is available. */
  const val CALCULATOR_PROMPT =
    " For any arithmetic, unit conversion, counting of days between dates, the time in another " +
      "city, a Hijri date, an age, days until a date, VAT, splitting a bill, a percentage change, a loan " +
      "payment, a savings goal, interest on savings, which pack or size is cheaper, fuel for a drive and what it costs, sunrise or sunset times, the Qibla direction or an end-of-service " +
      "gratuity, always call the " +
      "calculate tool and use its result. Never work out numbers yourself."

  /** Added when the person's message is about a reminder, meeting or the calendar. */
  const val CALENDAR_PROMPT =
    " When the person asks to be reminded of something or to put something in their calendar, call " +
      "the add_to_calendar tool once for each event, working out the date from today's date. It only " +
      "shows a button: never say the event was added or saved. Say they can tap the button under the " +
      "answer to add it."

  /** Added when the person's message asks about a rule, fee or procedure, such as a visa or a fine. */
  const val RULES_PROMPT =
    " This question is about an official rule, fee or procedure. If the message includes web results, " +
      "answer from them and say where the figure comes from. Otherwise give the usual figure or steps only " +
      "if you are sure of them, and add one short sentence saying that it may have changed. Never guess a " +
      "number, and never guess the name of an authority or a website. If you are not sure, say so plainly " +
      "in one sentence."

  /** Added when the person's message asks for a timer or an alarm. */
  const val CLOCK_PROMPT =
    " When the person asks for a timer or an alarm, call the set_timer_or_alarm tool once for each. " +
      "It only shows a button: never say the timer was started or the alarm was set. Say they can tap " +
      "the button under the answer to start it in their clock app."

  /** Added when the person's message asks where a place is or how to get there. */
  const val MAPS_PROMPT =
    " When the person asks where a place is or how to get somewhere, call the open_in_maps tool for " +
      "the place, with its city. Do not make up addresses, opening hours or exact travel times; " +
      "say they can tap the button under the answer for the map and directions."

  /**
   * Sent with every web search, so the services know which app is asking (Wikipedia asks
   * apps to say who they are). It names the app and its public project page, never the person
   * using it.
   */
  const val WEB_USER_AGENT = "OfflineAI/0.1 (Android app; https://github.com/jocsoncedrick/offline-ai)"

  /** The longest a web search may take before the AI answers without it. */
  const val WEB_TIMEOUT_MS = 15_000L

  /** The most web text the model reads for one question, in characters. */
  const val MAX_WEB_CHARS = 6_000

  /** How many earlier question-and-answer pairs the assistant remembers. */
  const val CONTEXT_TURNS = 4

  /** How freely the model picks its words in ordinary chat (Google's setting for Gemma 4). */
  const val TEMPERATURE = 1.0

  /**
   * A steadier setting for jobs that must stay close to the text given: fixing grammar, translating,
   * to-do lists, meeting notes, summaries, sums, and the app's own helper jobs (notes on long files,
   * search words, the summary of a long chat, writing out a voice note).
   */
  const val STEADY_TEMPERATURE = 0.3

  /** The longest answer the assistant may write, in tokens (roughly 750 words). */
  const val MAX_ANSWER_TOKENS = 1024

  /** With "Think harder" on, the model also writes out its reasoning, so it gets more room. */
  const val MAX_ANSWER_TOKENS_THINKING = 2048

  /** Working memory of the model, in tokens. Bigger phones get more room for long texts. */
  const val CONTEXT_TOKENS_STANDARD = 4096
  const val CONTEXT_TOKENS_LARGE = 8192

  /** Tokens set aside for the fixed instructions and the calculator description. */
  const val RESERVED_TOKENS = 500

  /** After this many messages the app suggests starting a new chat. */
  const val LONG_CHAT_MESSAGES = 20

  /**
   * How long the app waits in the background before unloading the model. Long enough that a
   * quick look at another app (copying a number, reading a message) doesn't mean waiting for the
   * model to load again; Android asking for memory back unloads it sooner (see OfflineAiApp).
   */
  const val UNLOAD_DELAY_MS = 60_000L

  /** Extra free space wanted on top of the download size. */
  const val STORAGE_MARGIN_BYTES = 500_000_000L
}
