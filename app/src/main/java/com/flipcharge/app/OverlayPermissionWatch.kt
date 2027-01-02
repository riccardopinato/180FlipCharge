package com.flipcharge.app

/**
 * Event admission is safe from binder callbacks; start/stop/onSignal/poll
 * run on the service main thread. A permission callback is only a reason
 * to re-read the real platform permission, never a grant in itself.
 */
internal class OverlayPermissionWatch(
    private val ownPackage: String,
    private val operation: String,
    private val readPermission: () -> Boolean,
    private val reconcile: () -> Unit,
) {
    @Volatile
    private var running = false
    private var lastPermission: Boolean? = null

    fun start() {
        lastPermission = readPermission()
        running = true
    }

    fun stop() {
        running = false
        lastPermission = null
    }

    fun acceptsSignal(op: String?, changedPackage: String?): Boolean =
        running && op == operation &&
            (changedPackage.isNullOrEmpty() || changedPackage == ownPackage)

    fun onSignal() {
        if (!running) return
        lastPermission = readPermission()
        // Even an unchanged permission can reflect a coalesced revoke/grant.
        // Reconcile and invalidate any cached platform orientation request.
        reconcile()
    }

    fun needsFallback(watcherRegistered: Boolean, screenOn: Boolean, active: Boolean): Boolean =
        running && !watcherRegistered && screenOn && active

    fun poll() {
        if (!running) return
        val allowed = readPermission()
        if (allowed == lastPermission) return
        lastPermission = allowed
        reconcile()
    }
}
