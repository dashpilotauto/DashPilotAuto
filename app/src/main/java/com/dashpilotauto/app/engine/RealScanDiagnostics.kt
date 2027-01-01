package com.dashpilotauto.app.engine

/** Main-thread diagnostic aggregation; never used to authorize an action. */
internal class RealScanDiagnostics {
    private val reasons = listOf("epoch", "window", "ime", "license", "slow", "nullTree", "userPause", "disconnected", "error", "busyWithPendingChat", "coalesced", "throttled")
    private val counts = LongArray(reasons.size)
    private var since: Long? = null
    private var samples = 0L
    private var readMax = 0L
    private var mainMax = 0L

    fun count(reason: String) {
        val index = reasons.indexOf(reason)
        if (index >= 0) counts[index]++
    }

    fun timing(readMs: Long, mainMs: Long) {
        samples++
        readMax = maxOf(readMax, readMs)
        mainMax = maxOf(mainMax, mainMs)
    }

    fun report(now: Long): String? {
        val start = since ?: run { since = now; return null }
        if (now - start < 30_000L) return null
        val result = "REAL_SCAN_SUMMARY elapsedMs=${now - start} " +
            reasons.indices.joinToString(" ") { "${reasons[it]}=${counts[it]}" } +
            " samples=$samples readMaxMs=$readMax mainMaxMs=$mainMax"
        counts.fill(0)
        samples = 0
        readMax = 0
        mainMax = 0
        since = now
        return result
    }
}

/** Bounded, thread-safe counters; no Android calls or customer data. */
internal object RealActionDiagnostics {
    private val roles = listOf("click", "voiceCurrent", "voiceStale", "bubbleAttach")
    private val counts = LongArray(4)
    private val successes = LongArray(4)
    private val maxima = LongArray(4)
    @Synchronized fun sample(role: String, ms: Long, ok: Boolean) {
        val i = roles.indexOf(role)
        if (i < 0) return
        counts[i]++
        if (ok) successes[i]++
        maxima[i] = maxOf(maxima[i], ms)
    }
    @Synchronized fun drain(): String {
        val result = roles.indices.joinToString(" ") { i ->
            "${roles[i]}Count=${counts[i]} ${roles[i]}Ok=${successes[i]} ${roles[i]}MaxMs=${maxima[i]}"
        }
        counts.fill(0); successes.fill(0); maxima.fill(0)
        return result
    }
}
