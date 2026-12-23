package com.flipcharge.app

/** Keep successful overlay requests separate from mutable LayoutParams. A failed
 * platform call leaves the applied orientation unknown, so it cannot be a no-op. */
internal class OverlayOrientationState {
    private var applied: Int? = null

    fun ensure(requested: Int, apply: () -> Unit): Boolean {
        if (applied == requested) return true
        return try {
            apply()
            applied = requested
            true
        } catch (_: Exception) {
            applied = null
            false
        }
    }

    fun invalidate() {
        applied = null
    }
}
