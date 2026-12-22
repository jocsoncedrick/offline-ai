package com.offlineai.assistant.llm

/**
 * "Faster answers" (speculative decoding): the engine guesses a few words ahead and
 * checks them in one step. Not every model file supports it, so the app tries with it
 * first and falls back to the normal way if the model won't start.
 */
object FasterAnswers {
  /** The ways to start the model, in order: with faster answers first when it is switched on. */
  fun attempts(switchedOn: Boolean): List<Boolean> = if (switchedOn) listOf(true, false) else listOf(false)
}
