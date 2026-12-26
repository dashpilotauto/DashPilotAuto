package com.dashpilotauto.app.engine

/** Synthetic identities only; never infer a customer from a merchant or a previous screen. */
data class LabOrderIdentity(val orderId: String, val recipient: String, val store: String) {
    companion object {
        fun read(lines: List<String>): LabOrderIdentity? {
            val markers = lines.flatMap { it.lines() }.map { it.trim() }
                .filter { it.startsWith("LAB pedido: ") }.distinct()
            val marker = markers.singleOrNull() ?: return null
            val parts = marker.removePrefix("LAB pedido: ").split(" | ")
            if (parts.size != 3 || !Regex("""DD-\d{5}""").matches(parts[0]) ||
                parts[1].isBlank() || parts[2].isBlank()) return null
            return LabOrderIdentity(parts[0], parts[1], parts[2])
        }
    }
}

class LabOrderState {
    val messageAttempts = mutableSetOf<AutoMessageProStage>()
    val chatStarts = mutableMapOf<AutoMessageProStage, Int>()
    val routeAttempts = mutableSetOf<String>()
    var customerNavigation = false
}

/** Retains attempts for all observed synthetic orders in this service lifetime. */
class LabOrderLedger {
    private val records = mutableMapOf<String, Pair<LabOrderIdentity, LabOrderState>>()
    var active: LabOrderIdentity? = null
        private set
    val state: LabOrderState?
        get() = active?.let { records[it.orderId]?.second }

    fun select(identity: LabOrderIdentity): Boolean {
        val existing = records[identity.orderId]
        if (existing != null && existing.first != identity) {
            active = null
            return false
        }
        if (existing == null) records[identity.orderId] = identity to LabOrderState()
        active = identity
        return true
    }

    fun deactivate() { active = null }
}
