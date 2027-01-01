package com.dashpilotauto.app.engine

/** One stable decision. Speech errors never authorize a click. Delay starts after speech. */
class RealDecisionSequence {
    enum class State { START_VOICE, WAIT_VOICE, VOICE_FAILED, WAIT_DELAY, READY }
    private var key: String? = null
    private var speech: Boolean? = null
    private var startedAt = -1L
    private var readyAt = -1L
    private var generation = 0L
    private var lastObservedAt = -1L
    fun retainAcrossGap(now: Long): Boolean = key != null && lastObservedAt >= 0L && now - lastObservedAt in 0L..1500L
    companion object { const val VOICE_TIMEOUT_MS = 16_000L }
    fun token(): Long = generation
    fun remaining(delayMs: Long, now: Long): Long {
        val delay = delayMs.coerceAtLeast(0L)
        if (readyAt < 0L || now < readyAt) return delay
        return (delay - (now - readyAt)).coerceIn(0L, delay)
    }
    fun reset() { lastObservedAt = -1L; key = null; speech = null; readyAt = -1L; startedAt = -1L; generation++ }
    fun voiceResult(token: Long, ok: Boolean, now: Long) {
        if (token != generation || key == null || speech != null) return
        speech = ok && now >= startedAt && now - startedAt < VOICE_TIMEOUT_MS
        if (speech == true) readyAt = now
    }
    fun observe(decision: String, voice: Boolean, delayMs: Long, now: Long): State {
        val identity = "$decision|$voice|$delayMs"
        if (key != identity || now < startedAt || (lastObservedAt >= 0L && now < lastObservedAt)) {
            reset(); key = identity; startedAt = now
            lastObservedAt = now
            if (voice) return State.START_VOICE
            speech = true; readyAt = now
        }
        lastObservedAt = now
        if (speech == null && now - startedAt >= VOICE_TIMEOUT_MS) speech = false
        if (speech == null) return State.WAIT_VOICE
        if (speech == false) return State.VOICE_FAILED
        return if (now - readyAt >= delayMs.coerceAtLeast(0L)) State.READY else State.WAIT_DELAY
    }
}
