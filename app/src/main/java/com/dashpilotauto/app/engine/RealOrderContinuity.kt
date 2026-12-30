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

    fun clear() {
        known = null; seen = -1L; acceptance = null; acceptanceAt = -1L
        storeSeen = false; scopeRecipient = null; explicitOrder = null
        multiStopVisit = null; multiStopRecipient = null; multiStopSeen = -1L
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
        if (stage in setOf("DELIVERED", "FINALIZATION_PENDING")) { clear(); return raw }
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
     * Resolución en vivo para órdenes multi-tienda / multi-cliente (stacks):
     * conserva la sesión del stack cuando cambia del Cliente 1 al Cliente 2, asignando una
     * clave de visita individual por destinatario sin mezclar chats ni duplicar mensajes.
     */
    fun resolveMultiStop(raw: OrderIdentityEvidence, stage: String, now: Long): OrderIdentityEvidence {
        val batch = multiStopVisit
        if (batch == null) return resolve(raw, stage, now)
        if (stage == "OFFER") {
            if (storeSeen || now - acceptanceAt > 12000L) clear()
            return raw
        }
        if (multiStopSeen >= 0L && (now < multiStopSeen || now - multiStopSeen > 45 * 60 * 1000L)) {
            clear()
            return raw
        }
        if (stage == "TO_STORE") {
            storeSeen = true
            multiStopSeen = now
            return raw
        }
        if (!raw.orderKey.isNullOrBlank() && !raw.recipientKey.isNullOrBlank()) {
            multiStopRecipient = raw.recipientKey
            multiStopSeen = now
            return raw
        }
        if (!raw.recipientKey.isNullOrBlank() &&
            stage in setOf("ARRIVED_STORE", "WAITING_ORDER", "RECEIPT_SCAN", "DELIVERY_CONTEXT",
                "PICKED_UP", "EN_ROUTE", "ARRIVED_DESTINATION", "ACCESS_NOTICE", "LOCATION_ISSUE")) {
            storeSeen = true
            multiStopRecipient = raw.recipientKey
            multiStopSeen = now
            val normRec = RouteLaunchProEngine.normalize(raw.recipientKey)
            return OrderIdentityEvidence("visit:$batch|$normRec", raw.recipientKey)
        }
        return raw
    }

    fun conversationMatches(expected: OrderIdentityEvidence, lines: List<String>): Boolean {
        if (expected.orderKey.isNullOrBlank() || expected.recipientKey.isNullOrBlank()) return false
        val actual = RealActionEvidence.chatIdentity(lines)
        if (RealActionEvidence.sameIdentity(expected, actual)) return true
        val ids = RealActionEvidence.chatOrderIds(lines)
        val expectedId = if (expected.orderKey?.startsWith("visit:") == true) {
            val singleOk = acceptance != null && expected.orderKey == "visit:" + acceptance && expected.recipientKey == scopeRecipient
            val multiOk = multiStopVisit != null && expected.orderKey?.startsWith("visit:$multiStopVisit|") == true &&
                expected.recipientKey == multiStopRecipient
            if (!singleOk && !multiOk) return false
            explicitOrder
        } else expected.orderKey
        val expectedNorm = expected.recipientKey?.let { RouteLaunchProEngine.normalize(it) }.orEmpty()
        val visibleMatch = expectedNorm.isNotBlank() && expectedNorm == actual.recipientKey
        return visibleMatch && ids.size <= 1 && (ids.isEmpty() || (expectedId != null && ids.single() == expectedId))
    }
}
