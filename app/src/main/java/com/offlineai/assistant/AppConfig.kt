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
    "You are Offline AI, a helpful assistant that runs privately on the user's phone. " +
      "You have no internet access, so you cannot look things up or know recent news. " +
      "Keep your answers short, clear and polite. " +
      "If you are not sure about something, say so plainly instead of guessing. " +
      "Reply in the same language the user writes in. " +
      "Write plain text only: never use LaTeX or dollar signs for maths, write 3 x 4 or 3 * 4 instead."

  /** Added to the instructions when the calculator is available. */
  const val CALCULATOR_PROMPT =
    " For any arithmetic, always call the calculate tool and use its result. " +
      "Never work out numbers yourself."

  /** How many earlier question-and-answer pairs the assistant remembers. */
  const val CONTEXT_TURNS = 4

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

  /** How long the app waits in the background before unloading the model. */
  const val UNLOAD_DELAY_MS = 5_000L

  /** Extra free space wanted on top of the download size. */
  const val STORAGE_MARGIN_BYTES = 500_000_000L
}
