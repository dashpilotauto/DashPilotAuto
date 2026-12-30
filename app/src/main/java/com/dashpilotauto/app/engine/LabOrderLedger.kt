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
    private val stopRecords = mutableMapOf<String, LabOrderState>()
    private var activeStopKey: String? = null

    val state: LabOrderState?
        get() = activeStopKey?.let { stopRecords[it] } ?: active?.let { records[it.orderId]?.second }

    fun selectStop(identity: LabOrderIdentity): Boolean {
        val stopKey = "${identity.orderId}|${identity.recipient.trim().lowercase()}|${identity.store.trim().lowercase()}"
        stopRecords.getOrPut(stopKey) { LabOrderState() }
        activeStopKey = stopKey
        active = identity
        return true
    }

    fun select(identity: LabOrderIdentity): Boolean {
        activeStopKey = null
        val existing = records[identity.orderId]
        if (existing != null && existing.first != identity) {
            active = null
            return false
        }
        if (existing == null) records[identity.orderId] = identity to LabOrderState()
        active = identity
        return true
    }

    fun deactivate() { active = null; activeStopKey = null }
}
