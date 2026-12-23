package com.flipcharge.app

import org.junit.Assert.*
import org.junit.Test

class OverlayOrientationStateTest {
    @Test fun repeatedSuccessfulRequestCanBeNoOp() {
        val state = OverlayOrientationState()
        var calls = 0
        assertTrue(state.ensure(1) { calls++ })
        assertTrue(state.ensure(1) { calls++ })
        assertEquals(1, calls)
    }

    @Test fun failedUpdateDoesNotCacheRejectedOrientationAndSameRequestRetries() {
        val state = OverlayOrientationState()
        var calls = 0
        var mutableParamsOrientation = 1
        assertTrue(state.ensure(1) { calls++ })
        assertFalse(state.ensure(9) {
            calls++
            // Exactly the previous bug: params can mutate before platform failure.
            mutableParamsOrientation = 9
            throw IllegalArgumentException("window unavailable")
        })
        assertEquals(9, mutableParamsOrientation)
        assertTrue(state.ensure(9) { calls++ })
        assertEquals(3, calls)
        assertTrue(state.ensure(9) { calls++ })
        assertEquals(3, calls)
    }

    @Test fun failedAttachAndFailedRecoveryStayUnapplied() {
        val state = OverlayOrientationState()
        var calls = 0
        repeat(2) {
            assertFalse(state.ensure(1) { calls++; throw SecurityException("permission denied") })
        }
        assertTrue(state.ensure(1) { calls++ })
        assertEquals(3, calls)
    }

    @Test fun removedOverlayInvalidatesEvenUnchangedOrientation() {
        val state = OverlayOrientationState()
        var calls = 0
        assertTrue(state.ensure(1) { calls++ })
        state.invalidate()
        assertTrue(state.ensure(1) { calls++ })
        assertEquals(2, calls)
    }

    @Test fun failureMakesPreviousOrientationUnknownToo() {
        val state = OverlayOrientationState()
        var calls = 0
        assertTrue(state.ensure(1) { calls++ })
        assertFalse(state.ensure(9) { calls++; throw IllegalStateException("update failed") })
        assertTrue(state.ensure(1) { calls++ })
        assertEquals(3, calls)
    }
}
