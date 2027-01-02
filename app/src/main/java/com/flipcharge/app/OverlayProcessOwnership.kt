package com.flipcharge.app

internal enum class OwnedOverlayRemoval {
    CLEARED,
    NOT_OWNED,
    UNRESOLVED,
}

/**
 * One process-local slot for the exact existing or potentially added window.
 * All methods are called on the service main thread; a new generation
 * supersedes the old one before it can reserve a new window. No inference
 * about windows across process death is made.
 */
internal class OverlayProcessOwnership<T : Any> {
    class Owner internal constructor()

    private class Slot<T : Any>(val owner: Owner, val handle: T)

    private var currentOwner: Owner? = null
    private var slot: Slot<T>? = null
    private var clearing: Slot<T>? = null

    fun begin(): Owner = Owner().also { currentOwner = it }

    fun isCurrent(owner: Owner): Boolean = currentOwner === owner

    fun hasOwnedHandle(owner: Owner): Boolean = slot?.owner === owner

    fun ownsHandle(owner: Owner, handle: T): Boolean {
        val existing = slot ?: return false
        return clearing !== existing && existing.owner === owner && existing.handle === handle
    }

    /**
     * Reserve immediately before addView, even if add might fail. A failed
     * add remains tracked until detach is positively established.
     */
    fun reserve(owner: Owner, handle: T): Boolean {
        if (!isCurrent(owner) || slot != null || clearing != null) return false
        slot = Slot(owner, handle)
        return true
    }

    /**
     * A current generation may remove the predecessor with the predecessor's
     * exact handle. Never reserve another slot unless that removal succeeds.
     */
    fun clearPredecessor(owner: Owner, cleanup: (T) -> Boolean): Boolean {
        if (!isCurrent(owner)) return false
        val existing = slot ?: return true
        if (existing.owner === owner) return clearing !== existing
        if (!clear(existing, cleanup)) return false
        return isCurrent(owner) && slot == null
    }

    /**
     * Old onDestroy may clean only its exact retained handle. It can never
     * remove or clear another generation's window or ownership.
     */
    fun removeOwned(owner: Owner, handle: T, cleanup: (T) -> Boolean): OwnedOverlayRemoval {
        val existing = slot
        if (existing == null || existing.owner !== owner || existing.handle !== handle) {
            return OwnedOverlayRemoval.NOT_OWNED
        }
        return if (clear(existing, cleanup)) {
            OwnedOverlayRemoval.CLEARED
        } else {
            OwnedOverlayRemoval.UNRESOLVED
        }
    }

    private fun clear(existing: Slot<T>, cleanup: (T) -> Boolean): Boolean {
        // Keep the slot occupied throughout cleanup. Failed or ambiguous
        // removal is never treated as proof; reentrant changes cannot clear
        // a different slot.
        if (slot !== existing || clearing != null) return false
        clearing = existing
        val detached = try {
            cleanup(existing.handle)
        } catch (_: RuntimeException) {
            false
        } finally {
            clearing = null
        }
        if (!detached || slot !== existing) return false
        slot = null
        return true
    }

    /** End generation without discarding unresolved window custody. */
    fun end(owner: Owner) {
        if (isCurrent(owner)) currentOwner = null
    }
}
