package com.flipcharge.app

import org.junit.Assert.*
import org.junit.Test

class OverlayPermissionRecoveryTest {
    @Test fun failedExistingUpdateGetsOneFreshAttachAfterConfirmedRemoval() {
        var attempts = 0
        var removals = 0
        val order = mutableListOf<String>()
        val success = applyOverlayWithBoundedRecovery(
            hadExistingView = true,
            allowFreshRecovery = true,
            apply = { order += "apply"; ++attempts == 2 },
            safelyRemove = { order += "remove"; removals++; true },
            canFreshAttach = { order += "recheck"; true },
        )
        assertTrue(success)
        assertEquals(2, attempts)
        assertEquals(1, removals)
        assertEquals(listOf("apply", "remove", "recheck", "apply"), order)
    }

    @Test fun healthyDuplicateNeverRemovesOrReattaches() {
        var attempts = 0
        val success = applyOverlayWithBoundedRecovery(
            true, true, { attempts++; true },
            { fail("unexpected removal"); false },
            { fail("unexpected retry"); false },
        )
        assertTrue(success)
        assertEquals(1, attempts)
    }

    @Test fun ambiguousRemovalNeverCreatesDuplicate() {
        var attempts = 0
        val success = applyOverlayWithBoundedRecovery(
            true, true, { attempts++; false }, { false },
            { fail("unexpected retry authorization"); false },
        )
        assertFalse(success)
        assertEquals(1, attempts)
    }

    @Test fun permissionOrModeLostAfterRemovalNeverReattaches() {
        var attempts = 0
        assertFalse(applyOverlayWithBoundedRecovery(
            true, true, { attempts++; false }, { true }, { false },
        ))
        assertEquals(1, attempts)
    }

    @Test fun failedFreshAttachCleansUpButNeverRetriesAgain() {
        var attempts = 0
        var removals = 0
        assertFalse(applyOverlayWithBoundedRecovery(
            true, true, { attempts++; false }, { removals++; true }, { true },
        ))
        assertEquals(2, attempts)
        assertEquals(2, removals)
    }

    @Test fun ordinaryFailureAndInitialAddFailureNeverGetFreshRetry() {
        for ((existing, allowed) in listOf(false to true, true to false)) {
            var attempts = 0
            assertFalse(applyOverlayWithBoundedRecovery(
                existing, allowed, { attempts++; false }, { true }, { true },
            ))
            assertEquals(1, attempts)
        }
    }

    @Test fun autoScreenOffDefersSinglePermissionRetryUntilEligibleRequest() {
        val recovery = OverlayPermissionRecovery()
        recovery.request()
        assertFalse(recovery.take(allowedToAttach = false))
        assertFalse(recovery.take(allowedToAttach = false))
        assertTrue(recovery.take(allowedToAttach = true))
        assertFalse(recovery.take(allowedToAttach = true))
    }

    @Test fun disabledTerminalModeOrDestroyedServiceCancelsPendingRetry() {
        val recovery = OverlayPermissionRecovery()
        recovery.request()
        recovery.cancel()
        assertFalse(recovery.take(allowedToAttach = true))
    }

    @Test fun onlyConfirmedDetachAllowsFreshView() {
        for (outcome in listOf(OverlayRemovalOutcome.REMOVED, OverlayRemovalOutcome.NOT_REGISTERED)) {
            assertTrue(isOverlayRemovalConfirmed(outcome, false, false))
            assertFalse(isOverlayRemovalConfirmed(outcome, true, false))
            assertFalse(isOverlayRemovalConfirmed(outcome, false, true))
            assertFalse(isOverlayRemovalConfirmed(outcome, true, true))
        }
        assertFalse(isOverlayRemovalConfirmed(OverlayRemovalOutcome.UNKNOWN, false, false))
        assertFalse(isOverlayRemovalConfirmed(OverlayRemovalOutcome.UNKNOWN, true, true))
    }
    @Test fun onlyKnownUnregisteredDiagnosticCanBeCombinedWithDetachedEvidence() {
        assertEquals(OverlayRemovalOutcome.NOT_REGISTERED,
            classifyOverlayRemovalFailure(IllegalArgumentException("View=x not attached to window manager")))
        assertEquals(OverlayRemovalOutcome.UNKNOWN,
            classifyOverlayRemovalFailure(IllegalArgumentException("unknown vendor error")))
        assertEquals(OverlayRemovalOutcome.UNKNOWN,
            classifyOverlayRemovalFailure(IllegalStateException("not attached to window manager")))
    }

}
