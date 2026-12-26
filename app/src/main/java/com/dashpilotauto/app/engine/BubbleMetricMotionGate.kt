package com.dashpilotauto.app.engine

/**
 * Keeps decorative motion tied to a visible new reading, not to scan frequency.
 * The value itself is always rendered immediately, even if motion is suppressed.
 */
internal class BubbleMetricMotionGate {
    private var lastKey: Any? = null
    private var lastStartMs: Long? = null

    fun shouldAnimate(key: Any?, enabled: Boolean, nowMs: Long, forceReplay: Boolean = false): Boolean {
        val changed = key != lastKey
        lastKey = key
        if (!enabled || key == null || (!changed && !forceReplay)) return false
        val previous = lastStartMs
        if (!forceReplay && previous != null && nowMs - previous in 0L until BubbleMetricBounceMotion.DURATION_MS.toLong()) return false
        lastStartMs = nowMs
        return true
    }
}
