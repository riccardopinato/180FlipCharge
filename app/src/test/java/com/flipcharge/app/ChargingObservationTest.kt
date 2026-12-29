package com.flipcharge.app

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingObservationTest {

    @Test
    fun confirmedConnected_preservesExistingChargingSemantics() {
        assertEquals(ChargingObservation.CONNECTED, ChargingStateDetector.classify(
            BatteryManager.BATTERY_STATUS_CHARGING, null,
        ))
        assertEquals(ChargingObservation.CONNECTED, ChargingStateDetector.classify(
            BatteryManager.BATTERY_STATUS_FULL, 0,
        ))
        assertEquals(ChargingObservation.CONNECTED, ChargingStateDetector.classify(
            BatteryManager.BATTERY_STATUS_NOT_CHARGING, BatteryManager.BATTERY_PLUGGED_USB,
        ))
    }

    @Test
    fun onlyExplicitUnplugClearsSuppression() {
        val unknown = listOf(
            ChargingStateDetector.classify(null, null),
            ChargingStateDetector.classify(BatteryManager.BATTERY_STATUS_UNKNOWN, null),
            ChargingStateDetector.classify(BatteryManager.BATTERY_STATUS_DISCHARGING, null),
            ChargingStateDetector.classify(null, -1),
        )
        for (observation in unknown) {
            assertEquals(ChargingObservation.UNKNOWN, observation)
            assertFalse(observation.chargingNow)
            assertFalse(observation.clearsSuppression)
        }
        assertEquals(ChargingObservation.DISCONNECTED, ChargingStateDetector.classify(
            BatteryManager.BATTERY_STATUS_NOT_CHARGING, 0,
        ))
        assertTrue(ChargingObservation.DISCONNECTED.clearsSuppression)
        assertFalse(ChargingObservation.CONNECTED.clearsSuppression)
    }

    @Test
    fun unknownSnapshotThenConnected_doesNotReactivateSuppressedCharging() {
        // Apply the same two-field write plan as AppPreferences.
        fun observe(state: FlipState, observation: ChargingObservation): FlipState =
            state.copy(
                chargingNow = observation.chargingNow,
                chargingSuppressed = if (observation.clearsSuppression) false
                    else state.chargingSuppressed,
            )

        val initiallySuppressed = FlipState(
            autoChargeEnabled = true, chargingNow = true, chargingSuppressed = true,
        )
        val uncertain = observe(initiallySuppressed, ChargingObservation.UNKNOWN)
        assertFalse(uncertain.active)
        assertTrue(uncertain.chargingSuppressed)
        val connectedAgain = observe(uncertain, ChargingObservation.CONNECTED)
        assertFalse(connectedAgain.active)
        assertTrue(connectedAgain.chargingSuppressed)
        assertTrue(connectedAgain.serviceNeeded)

        val unplugged = observe(connectedAgain, ChargingObservation.DISCONNECTED)
        assertFalse(unplugged.chargingSuppressed)
        assertTrue(observe(unplugged, ChargingObservation.CONNECTED).chargingContribution)
    }
}
