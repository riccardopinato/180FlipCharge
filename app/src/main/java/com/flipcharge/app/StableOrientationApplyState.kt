package com.flipcharge.app

/** Stable sensor samples are attempted at most once per retry interval after a failed platform write. */
internal class StableOrientationApplyState(private val retryDelayMillis: Long = 1_000L) {
    var lastApplied: Int? = null
        private set
    private var retryNotBefore = 0L

    fun offer(requested: Int, elapsedMillis: Long, apply: (Int) -> Boolean) {
        if (requested == lastApplied || elapsedMillis < retryNotBefore) return
        if (apply(requested)) {
            lastApplied = requested
            retryNotBefore = 0L
        } else {
            // Caller removes failed overlay; previous orientation is unknown too.
            lastApplied = null
            retryNotBefore = elapsedMillis + retryDelayMillis
        }
    }

    fun resetRetry() { retryNotBefore = 0L }
    fun invalidate() { lastApplied = null; resetRetry() }
}
