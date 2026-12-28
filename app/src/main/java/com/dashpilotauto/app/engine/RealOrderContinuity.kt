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
    fun clear() {
        known = null; seen = -1L; acceptance = null; acceptanceAt = -1L
        storeSeen = false; scopeRecipient = null; explicitOrder = null
    }
    fun accepted(fingerprint: String, single: Boolean, now: Long, verifiedStoreScreen: Boolean = false) {
        clear()
        if (single && fingerprint.isNotBlank()) {
            acceptance = fingerprint; acceptanceAt = now
            storeSeen = verifiedStoreScreen
        }
    }
    fun checkOffer(fingerprint: String?) {
        if (fingerprint != null && acceptance != null && acceptance?.substringBefore("|") != fingerprint) clear()
    }
    fun routeScope(): String? = acceptance?.takeIf { storeSeen } ?: explicitOrder?.let { "order:$it" }
    fun resolve(raw: OrderIdentityEvidence, stage: String, now: Long): OrderIdentityEvidence {
        if (stage in setOf("DELIVERED", "FINALIZATION_PENDING")) { clear(); return raw }
        if (stage == "OFFER") {
            // The same offer may remain visible immediately after the click.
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
    fun conversationMatches(expected: OrderIdentityEvidence, lines: List<String>): Boolean {
        if (expected.orderKey.isNullOrBlank() || expected.recipientKey.isNullOrBlank()) return false
        val actual = RealActionEvidence.chatIdentity(lines)
        if (RealActionEvidence.sameIdentity(expected, actual)) return true
        // Only a transaction opened from a verified unique order screen can use
        // the linked recipient. Reject conflicting/multiple explicit IDs.
        val ids = RealActionEvidence.chatOrderIds(lines)
        val expectedId = if (expected.orderKey?.startsWith("visit:") == true) {
            if (expected.orderKey != "visit:" + acceptance || expected.recipientKey != scopeRecipient) return false
            explicitOrder
        } else expected.orderKey
        val expectedNorm = expected.recipientKey?.let { RouteLaunchProEngine.normalize(it) }.orEmpty()
        val firstToken = expectedNorm.substringBefore(" ").takeIf { it.length >= 3 }.orEmpty()
        val visibleMatch = expectedNorm.isNotBlank() && (
            expectedNorm == actual.recipientKey ||
            lines.map(RouteLaunchProEngine::normalize).any { line ->
                line == expectedNorm || line.contains(expectedNorm) ||
                    (firstToken.isNotBlank() && line == firstToken)
            }
        )
        return visibleMatch &&
            ids.size <= 1 && (ids.isEmpty() || (expectedId != null && ids.single() == expectedId))
    }
}
