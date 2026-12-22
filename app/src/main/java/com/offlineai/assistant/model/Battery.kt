package com.offlineai.assistant.model

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The phone's battery. Running the AI works the processor hard, so a long answer on a nearly empty
 * battery can drain it fast, and Battery saver slows the processor so answers come more slowly. The
 * app says so instead of leaving the person to wonder why.
 */
object Battery {
  data class Power(val percent: Int, val charging: Boolean, val saver: Boolean)

  enum class Notice { NONE, LOW, SAVER }

  /** At or below this, and not charging, the battery counts as low. */
  const val LOW_PERCENT = 15

  /** Set by tests to pretend the battery is in this state. */
  @Volatile var powerForTests: Power? = null

  /** Which notice to show, if any. A low battery matters more than Battery saver. */
  fun notice(power: Power): Notice =
    when {
      !power.charging && power.percent in 0..LOW_PERCENT -> Notice.LOW
      power.saver && !power.charging -> Notice.SAVER
      else -> Notice.NONE
    }

  fun power(context: Context): Power = powerForTests ?: read(context, null)

  /** The battery now and each time it changes. */
  fun powers(context: Context): Flow<Power> =
    callbackFlow {
        val receiver =
          object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
              trySend(powerForTests ?: read(context, intent.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }))
            }
          }
        val filter =
          IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
          }
        // The battery broadcast is sticky, so registering also delivers the current state.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(power(context))
        awaitClose { runCatching { context.unregisterReceiver(receiver) } }
      }
      .distinctUntilChanged()

  private fun read(context: Context, batteryIntent: Intent?): Power {
    val intent =
      batteryIntent
        ?: ContextCompat.registerReceiver(
          context,
          null,
          IntentFilter(Intent.ACTION_BATTERY_CHANGED),
          ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val saver = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    return Power(percent, charging, saver)
  }
}
