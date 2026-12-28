package com.flipcharge.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

internal enum class ChargingObservation(
    val chargingNow: Boolean,
    val clearsSuppression: Boolean,
) {
    CONNECTED(true, false),
    DISCONNECTED(false, true),
    UNKNOWN(false, false),
}

object ChargingStateDetector {

    internal fun classify(status: Int?, plugged: Int?): ChargingObservation = when {
        status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            (plugged != null && plugged > 0) -> ChargingObservation.CONNECTED
        plugged == 0 -> ChargingObservation.DISCONNECTED
        else -> ChargingObservation.UNKNOWN
    }

    private fun observe(context: Context): ChargingObservation {
        val batteryIntent = context.applicationContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        ) ?: return ChargingObservation.UNKNOWN

        val status = if (batteryIntent.hasExtra(BatteryManager.EXTRA_STATUS)) {
            batteryIntent.getIntExtra(
                BatteryManager.EXTRA_STATUS,
                BatteryManager.BATTERY_STATUS_UNKNOWN,
            )
        } else null

        val plugged = if (batteryIntent.hasExtra(BatteryManager.EXTRA_PLUGGED)) {
            batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        } else null

        return classify(status, plugged)
    }

    fun isCharging(context: Context): Boolean = observe(context).chargingNow

    fun syncIntoPreferences(context: Context): FlipState {
        val prefs = AppPreferences(context)
        prefs.applyChargingObservation(observe(context))
        return prefs.readState()
    }
}
