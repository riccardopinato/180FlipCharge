package com.flipcharge.app

/** One bounded retry requested by a permission event, deferred until an
 * already-admitted rotation mode is eligible to attach. Main thread only. */
internal class OverlayPermissionRecovery {
    private var pending = false

    fun request() { pending = true }
    fun cancel() { pending = false }

    fun take(allowedToAttach: Boolean): Boolean {
        if (!allowedToAttach || !pending) return false
        pending = false
        return true
    }
}

internal enum class OverlayRemovalOutcome {
    REMOVED,
    NOT_REGISTERED,
    UNKNOWN,
}

/** AOSP WindowManagerGlobal.findViewLocked reports an unregistered View
 * with this diagnostic. Other exceptions (including vendor variants) are
 * ambiguous; we also require local detached evidence below. */
internal fun classifyOverlayRemovalFailure(error: RuntimeException): OverlayRemovalOutcome =
    if (error is IllegalArgumentException &&
        error.message?.contains("not attached to window manager") == true
    ) OverlayRemovalOutcome.NOT_REGISTERED else OverlayRemovalOutcome.UNKNOWN

/** A failing or deferred removal is never treated as safely detached
 * without explicit local evidence. In particular UNKNOWN is not proof
 * even if the current View appears detached. */
internal fun isOverlayRemovalConfirmed(
    outcome: OverlayRemovalOutcome,
    attached: Boolean,
    hasParent: Boolean,
): Boolean = outcome != OverlayRemovalOutcome.UNKNOWN && !attached && !hasParent

/** First update/add follows the normal path. Only a permission-triggered
 * failed update of an existing View gets one fresh-attach attempt, and
 * only after successful cleanup and a new authorization/state check. */
internal fun applyOverlayWithBoundedRecovery(
    hadExistingView: Boolean,
    allowFreshRecovery: Boolean,
    apply: () -> Boolean,
    safelyRemove: () -> Boolean,
    canFreshAttach: () -> Boolean,
): Boolean {
    if (apply()) return true
    val removed = safelyRemove()
    if (!hadExistingView || !allowFreshRecovery || !removed || !canFreshAttach()) return false
    if (apply()) return true
    safelyRemove()
    return false
}
