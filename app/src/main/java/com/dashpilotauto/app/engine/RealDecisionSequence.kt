package com.dashpilotauto.app.engine

/** One stable decision. Speech errors never authorize a click. Delay starts after speech. */
class RealDecisionSequence {
    enum class State { START_VOICE, WAIT_VOICE, VOICE_FAILED, WAIT_DELAY, READY }
    private var key: String? = null
    private var speech: Boolean? = null
    private var startedAt = -1L
    private var readyAt = -1L
    private var generation = 0L
    fun token(): Long = generation
    fun remaining(delayMs: Long, now: Long): Long = (delayMs - (now - readyAt)).coerceIn(0L, delayMs.coerceAtLeast(0L))
    fun reset() { key = null; speech = null; readyAt = -1L; startedAt = -1L; generation++ }
    fun voiceResult(token: Long, ok: Boolean, now: Long) {
        if (token != generation || key == null || speech != null) return
        speech = ok
        if (ok) readyAt = now
    }
    fun observe(decision: String, voice: Boolean, delayMs: Long, now: Long): State {
        val identity = "$decision|$voice|$delayMs"
        if (key != identity || now < startedAt) {
            reset(); key = identity; startedAt = now
            if (voice) return State.START_VOICE
            speech = true; readyAt = now
        }
        if (speech == null) return State.WAIT_VOICE
        if (speech == false) return State.VOICE_FAILED
        return if (now - readyAt >= delayMs.coerceAtLeast(0L)) State.READY else State.WAIT_DELAY
    }
}
