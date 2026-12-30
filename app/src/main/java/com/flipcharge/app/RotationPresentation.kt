package com.flipcharge.app

enum class TileMode {
    FORCE_180,
    CHARGING,
    AUTO_180,
    WAITING,
    OFF,
}

fun FlipState.tileMode(): TileMode = when (source) {
    ActivationSource.MANUAL -> TileMode.FORCE_180
    ActivationSource.CHARGING -> TileMode.CHARGING
    ActivationSource.PERMANENT_AUTO -> TileMode.AUTO_180
    ActivationSource.NONE -> if (autoChargeEnabled) TileMode.WAITING else TileMode.OFF
}

/** The ongoing notification describes observed service health, not requested mode. */
internal fun RuntimeHealth.notificationTextRes(): Int = when (this) {
    RuntimeHealth.IDLE -> R.string.tile_off
    RuntimeHealth.STARTING -> R.string.runtime_starting
    RuntimeHealth.WAITING_CHARGER -> R.string.notification_waiting_charge
    RuntimeHealth.ACTIVE_MANUAL -> R.string.notification_manual_active
    RuntimeHealth.ACTIVE_CHARGING -> R.string.notification_charging_active
    RuntimeHealth.ACTIVE_AUTO -> R.string.notification_permanent_auto
    RuntimeHealth.SUSPENDED_APP_EXCEPTION -> R.string.runtime_suspended_exception
    RuntimeHealth.SUSPENDED_SCREEN_OFF -> R.string.runtime_screen_off
    RuntimeHealth.MISSING_OVERLAY_PERMISSION -> R.string.runtime_overlay_missing
    RuntimeHealth.OVERLAY_ERROR -> R.string.runtime_overlay_error
    RuntimeHealth.SENSOR_UNAVAILABLE -> R.string.runtime_sensor_unavailable
    RuntimeHealth.SERVICE_START_BLOCKED -> R.string.runtime_service_blocked
    RuntimeHealth.SERVICE_STOPPED -> R.string.runtime_service_stopped
}

/** Only active sensor-driven rotation is suspended by the screen-off callback.
 * Fixed rotation/charging overlays are not removed there; preserve their health,
 * and don't hide waiting, failure or app-exception status. */
internal fun RuntimeHealth.afterScreenOff(): RuntimeHealth = when (this) {
    RuntimeHealth.ACTIVE_AUTO -> RuntimeHealth.SUSPENDED_SCREEN_OFF
    else -> this
}
