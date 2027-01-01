package com.dashpilotauto.app.engine

/** Explicit receipt IDs or a bounded, single-order visit linked to a requested acceptance.
 * A scope is an internal dedup key, not a DoorDash order ID.
 */
class RealOrderContinuity {
    private var known: OrderIdentityEvidence? = null
    private var seen = -1L
    private var acceptance: String? = null
    private var acceptanceAt = -1L
    private var storeSeen = false
    private var scopeRecipient: String? = null
    private var explicitOrder: String? = null
    private var multiStopVisit: String? = null
    private var multiStopRecipient: String? = null
    private var multiStopSeen = -1L
    private val activeRecipients = linkedSetOf<String>()
    private val recipientOrderIds = linkedMapOf<String, MutableSet<String>>()

    fun clear() {
        known = null; seen = -1L; acceptance = null; acceptanceAt = -1L
        storeSeen = false; scopeRecipient = null; explicitOrder = null
        multiStopVisit = null; multiStopRecipient = null; multiStopSeen = -1L
        activeRecipients.clear()
        recipientOrderIds.clear()
    }

    fun accepted(fingerprint: String, single: Boolean, now: Long, verifiedStoreScreen: Boolean = false) {
        clear()
        if (fingerprint.isNotBlank()) {
            if (single) {
                acceptance = fingerprint; acceptanceAt = now
                storeSeen = verifiedStoreScreen
            } else {
                multiStopVisit = fingerprint; acceptanceAt = now
                storeSeen = verifiedStoreScreen
            }
        }
    }

    fun checkOffer(fingerprint: String?) {
        val active = acceptance ?: multiStopVisit
        if (fingerprint != null && active != null && active.substringBefore("|") != fingerprint) clear()
    }

    fun routeScope(): String? = (acceptance ?: multiStopVisit)?.takeIf { storeSeen } ?: explicitOrder?.let { "order:$it" }

    fun resolve(raw: OrderIdentityEvidence, stage: String, now: Long): OrderIdentityEvidence {
        if (stage == "FINALIZATION_PENDING") return raw
        if (stage == "DELIVERED") { clear(); return raw }
        if (stage == "OFFER") {
            if (acceptance == null || storeSeen || now - acceptanceAt > 12000L) clear()
            return raw
        }
        if (acceptance != null && !storeSeen && now - acceptanceAt > 12000L) clear()
        if (stage == "TO_STORE" && acceptance != null) storeSeen = true
        if (seen >= 0 && (now < seen || now - seen > 30 * 60 * 1000L)) clear()
        val previous = known
        if (!raw.recipientKey.isNullOrBlank() &&
            ((previous != null && raw.recipientKey != previous.recipientKey) ||
                (scopeRecipient != null && raw.recipientKey != scopeRecipient))) clear()
        if (!raw.orderKey.isNullOrBlank() && !raw.recipientKey.isNullOrBlank()) {
            if (explicitOrder != null && explicitOrder != raw.orderKey) clear()
            known = raw; explicitOrder = raw.orderKey; seen = now
        }
        if (acceptance != null && storeSeen && !raw.recipientKey.isNullOrBlank() &&
            stage in setOf("ARRIVED_STORE", "WAITING_ORDER", "RECEIPT_SCAN", "DELIVERY_CONTEXT",
                "PICKED_UP", "EN_ROUTE", "ARRIVED_DESTINATION", "ACCESS_NOTICE", "LOCATION_ISSUE")) {
            scopeRecipient = raw.recipientKey
            seen = now
            return OrderIdentityEvidence("visit:" + acceptance, raw.recipientKey)
        }
        if (!raw.orderKey.isNullOrBlank()) return raw
        val current = known
        if (!raw.recipientKey.isNullOrBlank() && current != null &&
            raw.recipientKey == current.recipientKey &&
            stage in setOf("ARRIVED_STORE", "WAITING_ORDER", "DELIVERY_CONTEXT", "PICKED_UP", "EN_ROUTE", "ARRIVED_DESTINATION", "ACCESS_NOTICE", "LOCATION_ISSUE")) {
            seen = now
            return current
        }
        return raw
    }

    /**
     * Resolución inteligente en vivo para DoorDash real:
     * - Soporta órdenes sencillas, stacks (2+ tiendas / 2+ clientes), add-ons y órdenes aceptadas manualmente.
     * - Asigna una clave única por destinatario individual para enviar mensajes a cada cliente sin duplicar.
     */
    fun resolveMultiStop(raw: OrderIdentityEvidence, stage: String, now: Long): OrderIdentityEvidence {
        if (multiStopSeen >= 0L && (now < multiStopSeen || now - multiStopSeen > 60 * 60 * 1000L)) {
            clear()
        }
        if (stage == "FINALIZATION_PENDING") return raw
        if (stage == "DELIVERED") {
            // A completed stop is not proof that an entire stack has ended.
            if (multiStopVisit == null && acceptance != null && activeRecipients.size <= 1) clear()
            return raw
        }
        if (stage == "OFFER") {
            // An observed offer is not evidence of a new accepted order.
            return raw
        }
        if (stage == "TO_STORE") {
            if (acceptance != null || multiStopVisit != null) storeSeen = true
            multiStopSeen = now
            return raw
        }
        val activeStages = setOf(
            "ARRIVED_STORE", "WAITING_ORDER", "RECEIPT_SCAN", "DELIVERY_CONTEXT",
            "PICKED_UP", "EN_ROUTE", "ARRIVED_DESTINATION", "ACCESS_NOTICE", "LOCATION_ISSUE"
        )
        if (!raw.orderKey.isNullOrBlank() && !raw.recipientKey.isNullOrBlank()) {
            val normRec = RouteLaunchProEngine.normalize(raw.recipientKey)
            activeRecipients.add(normRec)
            recipientOrderIds.getOrPut(normRec) { linkedSetOf() }.add(raw.orderKey)
            explicitOrder = raw.orderKey
            multiStopRecipient = raw.recipientKey
            multiStopSeen = now
            return raw
        }
        if (!raw.recipientKey.isNullOrBlank() && stage in activeStages) {
            val normRec = RouteLaunchProEngine.normalize(raw.recipientKey)
            // Si veníamos de una orden sencilla y aparece un 2do cliente (add-on/stack), promocionar sin borrar sesión
            if (acceptance != null && scopeRecipient != null &&
                RouteLaunchProEngine.normalize(scopeRecipient!!) != normRec && multiStopVisit == null) {
                multiStopVisit = acceptance
            }
            storeSeen = true
            activeRecipients.add(normRec)
            multiStopRecipient = raw.recipientKey
            multiStopSeen = now
            val knownIds = recipientOrderIds[normRec]
            if (knownIds != null && knownIds.size != 1) return OrderIdentityEvidence(null, raw.recipientKey)
            val batch = multiStopVisit ?: acceptance
            val key = knownIds?.singleOrNull() ?: if (batch != null) "visit:$batch|$normRec" else "session:$normRec"
            return OrderIdentityEvidence(key, raw.recipientKey)
        }
        return resolve(raw, stage, now)
    }

    fun conversationMatches(expected: OrderIdentityEvidence, lines: List<String>): Boolean {
        if (expected.orderKey.isNullOrBlank() || expected.recipientKey.isNullOrBlank()) return false
        val actual = RealActionEvidence.chatIdentity(lines)
        if (RealActionEvidence.sameIdentity(expected, actual)) return true
        val ids = RealActionEvidence.chatOrderIds(lines)
        val expectedNorm = expected.recipientKey?.let { RouteLaunchProEngine.normalize(it) }.orEmpty()
        if (expectedNorm.isBlank()) return false

        val key = expected.orderKey.orEmpty()
        if ((key.startsWith("session:") || key.startsWith("visit:")) &&
            (recipientOrderIds[expectedNorm]?.size ?: 0) > 1) return false
        val expectedId = when {
            key.startsWith("session:") -> {
                if (key != "session:$expectedNorm" || expectedNorm !in activeRecipients) return false
                recipientOrderIds[expectedNorm]?.singleOrNull()
            }
            key.startsWith("visit:") -> {
                val singleOk = acceptance != null && key == "visit:$acceptance" && expected.recipientKey == scopeRecipient
                val batch = multiStopVisit ?: acceptance
                val multiOk = batch != null && key == "visit:$batch|$expectedNorm" && expectedNorm in activeRecipients
                if (!singleOk && !multiOk) return false
                recipientOrderIds[expectedNorm]?.singleOrNull()
            }
            else -> key
        }
        val isMultiOrSession = key.startsWith("session:") ||
            (key.startsWith("visit:") && key.contains("|"))
        val headerLines = lines
            .flatMap { it.lines() }
            .map { RouteLaunchProEngine.normalize(it) }
            .filter { it.isNotBlank() }
            .take(4)
        val headerDirectMatch = isMultiOrSession &&
            actual.recipientKey == null &&
            expectedNorm in headerLines &&
            activeRecipients.none { other -> other != expectedNorm && other in headerLines }
        val visibleMatch = (actual.recipientKey != null && expectedNorm == actual.recipientKey) || headerDirectMatch
        return visibleMatch && ids.size <= 1 && (ids.isEmpty() || (expectedId != null && ids.single() == expectedId))
    }
}
