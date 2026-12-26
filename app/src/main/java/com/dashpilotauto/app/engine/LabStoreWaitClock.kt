package com.dashpilotauto.app.engine

/**
 * Monotonic clock for observed waiting in the independent LAB simulator.
 * A gap, unknown screen or loss of focus invalidates continuity.
 * Repeated observations at the same timestamp cannot add time.
 */
class LabStoreWaitClock(private val maxGapMs: Long = 5_000L) {
    init { require(maxGapMs > 0L) }

    private var startedAt: Long? = null
    private var lastObservedAt: Long? = null

    fun reset() {
        startedAt = null
        lastObservedAt = null
    }

    fun observe(nowMs: Long, verifiedWaiting: Boolean) {
        if (!verifiedWaiting || nowMs < 0L) {
            reset()
            return
        }
        val last = lastObservedAt
        if (last == null || nowMs < last || nowMs - last > maxGapMs) {
            startedAt = nowMs
        }
        lastObservedAt = nowMs
    }

    fun elapsedMs(nowMs: Long): Long {
        val first = startedAt ?: return 0L
        val last = lastObservedAt ?: return 0L
        if (nowMs < last || nowMs - last > maxGapMs) return 0L
        // Never count time after the last verified observation.
        return (last - first).coerceAtLeast(0L)
    }

    fun remainingMs(nowMs: Long, thresholdMs: Long): Long =
        (thresholdMs.coerceAtLeast(1L) - elapsedMs(nowMs)).coerceAtLeast(0L)

    fun ready(nowMs: Long, thresholdMs: Long): Boolean =
        thresholdMs > 0L && elapsedMs(nowMs) >= thresholdMs
}
