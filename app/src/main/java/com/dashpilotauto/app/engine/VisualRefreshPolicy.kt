package com.dashpilotauto.app.engine

/** Presentation-only scheduling. No effect on filtering or command timing. */
object VisualRefreshPolicy {
    fun remainingUntilExpiry(nowMs: Long, observedAtMs: Long, ttlMs: Long): Long? {
        if (observedAtMs <= 0L || nowMs < observedAtMs || ttlMs <= 0L) return null
        val age = nowMs - observedAtMs
        return if (age < ttlMs) ttlMs - age else null
    }

    fun nextOfferRefresh(nowMs: Long, capturedAtMs: Long, ttlSeconds: Int, expanded: Boolean): Long? {
        val remaining = remainingUntilExpiry(nowMs, capturedAtMs, ttlSeconds.coerceIn(10, 180) * 1000L)
            ?: return null
        return if (expanded) minOf(1000L, remaining) else remaining
    }
}

/** One decoded copy per preference key. Changes to raw storage invalidate immediately. */
class PreferenceDecodeCache<T : Any> {
    private var last: Pair<String?, T>? = null

    @Synchronized
    fun read(raw: String?, decode: (String?) -> T): T {
        val cached = last
        if (cached != null && cached.first == raw) return cached.second
        return decode(raw).also { last = raw to it }
    }
}
