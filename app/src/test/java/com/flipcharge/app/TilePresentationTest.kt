package com.flipcharge.app

import org.junit.Assert.assertEquals
import org.junit.Test

class TilePresentationTest {

    @Test
    fun tilePriority_matchesRuntimePriority() {
        assertEquals(
            TileMode.FORCE_180,
            FlipState(
                manualEnabled = true,
                permanentAutoEnabled = true,
                autoChargeEnabled = true,
                chargingNow = true,
            ).tileMode(),
        )

        assertEquals(
            TileMode.CHARGING,
            FlipState(
                permanentAutoEnabled = true,
                autoChargeEnabled = true,
                chargingNow = true,
            ).tileMode(),
        )

        assertEquals(
            TileMode.AUTO_180,
            FlipState(permanentAutoEnabled = true).tileMode(),
        )
    }

    @Test
    fun chargingAutomationWaiting_isDistinctFromOff() {
        assertEquals(
            TileMode.WAITING,
            FlipState(autoChargeEnabled = true).tileMode(),
        )
        assertEquals(TileMode.OFF, FlipState().tileMode())
    }

    @Test
    fun notificationOnlyClaimsActiveRotationForActiveRuntimeHealth() {
        val expected = mapOf(
            RuntimeHealth.ACTIVE_MANUAL to R.string.notification_manual_active,
            RuntimeHealth.ACTIVE_CHARGING to R.string.notification_charging_active,
            RuntimeHealth.ACTIVE_AUTO to R.string.notification_permanent_auto,
        )
        expected.forEach { (health, text) ->
            assertEquals(text, health.notificationTextRes())
        }
        val activeTexts = expected.values.toSet()
        for (health in RuntimeHealth.entries.filterNot { expected.containsKey(it) }) {
            org.junit.Assert.assertFalse(health.notificationTextRes() in activeTexts)
        }
    }

    @Test
    fun notificationReportsUnavailableSuspendedAndWaitingStates() {
        val expected = mapOf(
            RuntimeHealth.IDLE to R.string.tile_off,
            RuntimeHealth.STARTING to R.string.runtime_starting,
            RuntimeHealth.WAITING_CHARGER to R.string.notification_waiting_charge,
            RuntimeHealth.SUSPENDED_APP_EXCEPTION to R.string.runtime_suspended_exception,
            RuntimeHealth.SUSPENDED_SCREEN_OFF to R.string.runtime_screen_off,
            RuntimeHealth.MISSING_OVERLAY_PERMISSION to R.string.runtime_overlay_missing,
            RuntimeHealth.OVERLAY_ERROR to R.string.runtime_overlay_error,
            RuntimeHealth.SENSOR_UNAVAILABLE to R.string.runtime_sensor_unavailable,
            RuntimeHealth.SERVICE_START_BLOCKED to R.string.runtime_service_blocked,
            RuntimeHealth.SERVICE_STOPPED to R.string.runtime_service_stopped,
        )
        expected.forEach { (health, text) ->
            assertEquals(text, health.notificationTextRes())
        }
    }

    @Test
    fun screenOffSuspendsOnlyActiveSensorDrivenRotationAndIsIdempotent() {
        for (health in RuntimeHealth.entries) {
            val expected = if (health == RuntimeHealth.ACTIVE_AUTO) {
                RuntimeHealth.SUSPENDED_SCREEN_OFF
            } else health
            val screenOff = health.afterScreenOff()
            assertEquals(expected, screenOff)
            assertEquals(expected, screenOff.afterScreenOff())
        }
    }
}
