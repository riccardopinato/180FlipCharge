package com.flipcharge.app

import org.junit.Assert.*
import org.junit.Test

class StableOrientationApplyStateTest {
    @Test fun failedStableRequestRetriesOnlyAtCooldownThenCachesSuccess() {
        val state = StableOrientationApplyState()
        var calls = 0
        state.offer(9, 380L) { calls++; false }
        assertNull(state.lastApplied)
        state.offer(9, 381L) { calls++; true }
        state.offer(9, 1379L) { calls++; true }
        assertEquals(1, calls)
        state.offer(9, 1380L) { calls++; true }
        assertEquals(9, state.lastApplied ?: -1)
        state.offer(9, 5000L) { calls++; true }
        assertEquals(2, calls)
    }

    @Test fun failedChangeInvalidatesPreviousSuccessfulOrientationToo() {
        val state = StableOrientationApplyState()
        var calls = 0
        state.offer(1, 380L) { calls++; true }
        state.offer(9, 1000L) { calls++; false }
        assertNull(state.lastApplied)
        state.offer(1, 1999L) { calls++; true }
        assertEquals(2, calls)
        state.offer(1, 2000L) { calls++; true }
        assertEquals(1, state.lastApplied ?: -1)
        assertEquals(3, calls)
    }

    @Test fun repeatedFailureBacksOffAndExplicitResetAllowsFreshAttempt() {
        val state = StableOrientationApplyState()
        var calls = 0
        state.offer(9, 0L) { calls++; false }
        state.offer(9, 1000L) { calls++; false }
        state.offer(9, 1999L) { calls++; true }
        assertEquals(2, calls)
        state.resetRetry()
        state.offer(9, 1999L) { calls++; true }
        assertEquals(9, state.lastApplied ?: -1)
        state.invalidate()
        state.offer(9, 2000L) { calls++; true }
        assertEquals(4, calls)
    }
}
