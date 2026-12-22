package com.offlineai.assistant.model

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * How hot the phone is. Running the AI works the processor hard, and a hot phone (a parked car in
 * a UAE summer, or a long chat) slows itself down to cool off, so answers come more slowly. The app
 * says so instead of leaving the person to wonder why.
 */
object Heat {
  /** Set by tests to pretend the phone is at this thermal status. */
  @Volatile var statusForTests: Int? = null

  /** Whether this thermal status is hot enough that the phone is likely slowing itself down. */
  fun isHot(status: Int): Boolean = status >= PowerManager.THERMAL_STATUS_SEVERE

  /** Whether the phone is so hot that it may close apps soon. */
  fun isCritical(status: Int): Boolean = status >= PowerManager.THERMAL_STATUS_CRITICAL

  fun status(context: Context): Int =
    statusForTests
      ?: (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.currentThermalStatus
      ?: PowerManager.THERMAL_STATUS_NONE

  /** The thermal status now and each time it changes. */
  fun statuses(context: Context): Flow<Int> =
    callbackFlow {
        trySend(status(context))
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val listener = PowerManager.OnThermalStatusChangedListener { trySend(statusForTests ?: it) }
        power?.addThermalStatusListener(context.mainExecutor, listener)
        awaitClose { power?.removeThermalStatusListener(listener) }
      }
      .distinctUntilChanged()
}
