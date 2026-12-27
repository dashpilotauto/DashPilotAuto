package com.dashpilotauto.app.engine

data class RealOperationConfig(
    val master: Boolean = false,
    val route: Boolean = false,
    val messagesRequested: Boolean = false,
    val armed: Boolean = false,
    val simulatorEnabled: Boolean = false,
    val offersRequested: Boolean = false,
    val fullAdapterOptIn: Boolean = false
) {
    val canArm: Boolean get() = master && !simulatorEnabled &&
        (route || (fullAdapterOptIn && (messagesRequested || offersRequested)))
    val routeAllowed: Boolean get() = master && route && armed && !simulatorEnabled
    val messagesAllowed: Boolean get() = master && messagesRequested && armed && !simulatorEnabled && fullAdapterOptIn
    val offersAllowed: Boolean get() = master && offersRequested && armed && !simulatorEnabled && fullAdapterOptIn
}

class RealRouteStabilityGate {
    private var current: String? = null
    private var firstAt = -1L
    private var lastAt = -1L

    fun interrupt() {
        current = null
        firstAt = -1L
        lastAt = -1L
    }

    fun observe(key: String?, allowed: Boolean, delayMs: Long, nowMs: Long): Boolean {
        if (!allowed || key.isNullOrBlank()) {
            interrupt()
            return false
        }
        if (key != current || lastAt < 0L || nowMs < lastAt || nowMs - lastAt > 5000L) {
            current = key
            firstAt = nowMs
            lastAt = nowMs
            return false
        }
        lastAt = nowMs
        return nowMs - firstAt >= delayMs.coerceIn(0L, 15000L)
    }
}

// A reservation precedes the action request; uncertain actions are never retried automatically.
object RealRouteReservationPolicy {
    const val TTL_MS = 4 * 60 * 60 * 1000L
    fun key(destination: String, verifiedVisit: String?, lines: List<String>): String {
        val ids = RealActionEvidence.chatOrderIds(lines)
        val scope = verifiedVisit?.takeIf { it.isNotBlank() }
            ?: ids.singleOrNull()?.let { "order:$it" }
        return if (scope == null) destination else "$scope|$destination"
    }
    fun active(savedAt: Long, now: Long): Boolean =
        savedAt > 0L && (now < savedAt || now - savedAt < TTL_MS)
}

// Simulator actions never use the real DoorDash package, even in a delayed callback.
object SimulatorExecutionPolicy {
    const val SIM = "com.dashersim.pro"
    const val MAIN = "com.dashpilotauto.app"
    const val LAB = "com.dashpilotauto.app.lab"
    fun hostAllowed(host: String, enabled: Boolean): Boolean =
        host == LAB || (host == MAIN && enabled)
    fun actionAllowed(host: String, foreground: String?, enabled: Boolean): Boolean =
        hostAllowed(host, enabled) && foreground == SIM
}
