package com.flipcharge.app

import org.junit.Assert.*
import org.junit.Test

class OverlayPermissionWatchTest {
    private val packageName = "com.flipcharge.app"
    private val operation = "android:system_alert_window"

    @Test fun ownPermissionRevocationAndRegrantReconcileFreshState() {
        var allowed = true
        val observed = mutableListOf<Boolean>()
        val watch = OverlayPermissionWatch(packageName, operation, { allowed }) {
            observed += allowed
        }
        watch.start()
        allowed = false
        assertTrue(watch.acceptsSignal(operation, packageName))
        watch.onSignal()
        allowed = true
        assertTrue(watch.acceptsSignal(operation, packageName))
        watch.onSignal()
        assertEquals(listOf(false, true), observed)
    }

    @Test fun unchangedSignalStillReconcilesPossibleCoalescedPermissionChange() {
        var count = 0
        val watch = OverlayPermissionWatch(packageName, operation, { true }) {
            count++
        }
        watch.start()
        repeat(2) { watch.onSignal() }
        assertEquals(2, count)
    }

    @Test fun rejectsUnrelatedOperationAndPackageButAcceptsGlobalSignal() {
        val watch = OverlayPermissionWatch(packageName, operation, { true }) {}
        assertFalse(watch.acceptsSignal(operation, packageName))
        watch.start()
        assertFalse(watch.acceptsSignal("android:get_usage_stats", packageName))
        assertFalse(watch.acceptsSignal(operation, "example.other"))
        assertTrue(watch.acceptsSignal(operation, packageName))
        assertTrue(watch.acceptsSignal(operation, ""))
        assertTrue(watch.acceptsSignal(operation, null))
    }

    @Test fun queuedSignalAndPollAfterStopCannotReconcile() {
        var reads = 0
        var reconciliations = 0
        val watch = OverlayPermissionWatch(packageName, operation, {
            reads++
            true
        }) { reconciliations++ }
        watch.start()
        assertTrue(watch.acceptsSignal(operation, packageName))
        watch.stop()
        watch.onSignal() // accepted by binder before teardown, delivered later
        watch.poll()
        assertFalse(watch.acceptsSignal(operation, packageName))
        assertFalse(watch.needsFallback(false, true, true))
        assertEquals(1, reads)
        assertEquals(0, reconciliations)
    }

    @Test fun fallbackOnlyWhenRunningActiveScreenAndRegistrationFailed() {
        val watch = OverlayPermissionWatch(packageName, operation, { true }) {}
        assertFalse(watch.needsFallback(false, true, true))
        watch.start()
        assertFalse(watch.needsFallback(true, true, true))
        assertFalse(watch.needsFallback(false, false, true))
        assertFalse(watch.needsFallback(false, true, false))
        assertTrue(watch.needsFallback(false, true, true))
        watch.stop()
        assertFalse(watch.needsFallback(false, true, true))
    }

    @Test fun fallbackOnlyReconcilesPermissionChanges() {
        var allowed = true
        val observed = mutableListOf<Boolean>()
        val watch = OverlayPermissionWatch(packageName, operation, { allowed }) {
            observed += allowed
        }
        watch.start()
        watch.poll()
        allowed = false
        watch.poll()
        watch.poll()
        allowed = true
        watch.poll()
        assertEquals(listOf(false, true), observed)
    }
}
