package com.flipcharge.app

import org.junit.Assert.*
import org.junit.Test

class OverlayProcessOwnershipTest {
    private class Handle(val label: String)

    @Test fun failedRemovalThenNewServiceCannotReserveUntilExactPredecessorClears() {
        val custody = OverlayProcessOwnership<Handle>()
        val first = custody.begin()
        val old = Handle("old")
        assertTrue(custody.reserve(first, old))
        assertEquals(OwnedOverlayRemoval.UNRESOLVED,
            custody.removeOwned(first, old) { false })
        custody.end(first) // stop is allowed despite unresolved removal
        val second = custody.begin()
        val fresh = Handle("new")
        assertFalse(custody.clearPredecessor(second) {
            assertSame(old, it)
            false
        })
        assertFalse(custody.reserve(second, fresh))
        assertTrue(custody.clearPredecessor(second) {
            assertSame(old, it)
            true
        })
        assertTrue(custody.reserve(second, fresh))
        assertTrue(custody.ownsHandle(second, fresh))
    }

    @Test fun lateOldCallbackCannotClearOrReserveAfterGenerationChanges() {
        val custody = OverlayProcessOwnership<Handle>()
        val first = custody.begin()
        val old = Handle("old")
        assertTrue(custody.reserve(first, old))
        val second = custody.begin()
        assertFalse(custody.isCurrent(first))
        assertFalse(custody.clearPredecessor(first) {
            fail("stale callback cleanup"); false
        })
        assertFalse(custody.reserve(first, Handle("stale duplicate")))
        assertTrue(custody.clearPredecessor(second) { it === old })
        val fresh = Handle("new")
        assertTrue(custody.reserve(second, fresh))
        assertEquals(OwnedOverlayRemoval.NOT_OWNED,
            custody.removeOwned(first, old) { fail("old destroy touched new window"); false })
        custody.end(first)
        assertTrue(custody.isCurrent(second))
        assertTrue(custody.ownsHandle(second, fresh))
    }

    @Test fun oldDestroyMayOnlyClearExactOutstandingOldHandle() {
        val custody = OverlayProcessOwnership<Handle>()
        val first = custody.begin()
        val old = Handle("old")
        assertTrue(custody.reserve(first, old))
        val second = custody.begin()
        assertEquals(OwnedOverlayRemoval.NOT_OWNED,
            custody.removeOwned(first, Handle("other")) {
                fail("wrong handle cleanup"); false
            })
        assertEquals(OwnedOverlayRemoval.CLEARED,
            custody.removeOwned(first, old) { it === old })
        custody.end(first)
        assertTrue(custody.isCurrent(second))
        assertTrue(custody.reserve(second, Handle("replacement")))
    }

    @Test fun reservationBeforeFailedAddKeepsSingleSlotUntilProof() {
        val custody = OverlayProcessOwnership<Handle>()
        val first = custody.begin()
        val attempted = Handle("add may have failed")
        assertTrue(custody.reserve(first, attempted))
        assertFalse(custody.reserve(first, Handle("duplicate")))
        custody.end(first)
        val second = custody.begin()
        assertFalse(custody.clearPredecessor(second) {
            assertSame(attempted, it)
            throw IllegalStateException("unknown remove")
        })
        assertFalse(custody.reserve(second, Handle("duplicate")))
        assertTrue(custody.clearPredecessor(second) { it === attempted })
        assertTrue(custody.reserve(second, Handle("fresh")))
    }

    @Test fun reentrantGenerationCannotReserveWhileCleanupInFlight() {
        val custody = OverlayProcessOwnership<Handle>()
        val first = custody.begin()
        val old = Handle("old")
        assertTrue(custody.reserve(first, old))
        val second = custody.begin()
        var third: OverlayProcessOwnership.Owner? = null
        assertFalse(custody.clearPredecessor(second) {
            val next = custody.begin()
            third = next
            assertFalse(custody.reserve(next, Handle("duplicate")))
            assertFalse(custody.clearPredecessor(next) {
                fail("reentrant cleanup"); false
            })
            true
        })
        val newest = checkNotNull(third)
        assertFalse(custody.isCurrent(second))
        assertTrue(custody.clearPredecessor(newest) {
            fail("old handle already cleared"); false
        })
        assertTrue(custody.reserve(newest, Handle("fresh")))
    }

    @Test fun normalConfirmedStopClearsSlotAndAllowsNextGeneration() {
        val custody = OverlayProcessOwnership<Handle>()
        val first = custody.begin()
        val old = Handle("old")
        assertTrue(custody.reserve(first, old))
        assertEquals(OwnedOverlayRemoval.CLEARED,
            custody.removeOwned(first, old) { it === old })
        custody.end(first)
        val second = custody.begin()
        assertTrue(custody.clearPredecessor(second) {
            fail("normal cleanup should be empty"); false
        })
        assertTrue(custody.reserve(second, Handle("fresh")))
    }
}
