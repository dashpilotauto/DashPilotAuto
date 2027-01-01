package com.dashpilotauto.app.engine

import java.util.Locale

/** Evidence for real actions. Never substitutes simulated IDs or guesses customer identity. */
object RealActionEvidence {
    private val order = Regex("""^(?:order id|order number|id del pedido|numero de pedido)\s*[:#]\s*([a-z0-9-]{4,40})$""")
    private val chat = Regex("""^(?:chat con|chat with|conversation with|conversacion con|mensaje a|message to)\s*[: ]\s*(.+)$""")
    fun chatOrderIds(texts: List<String>): List<String> {
        val receipt = Regex("""^#([a-z0-9-]{4,40})\s*[·•]\s*doordash$""")
        return texts.flatMap { it.lines() }.map { RouteLaunchProEngine.normalize(it) }
            .mapNotNull { (order.matchEntire(it) ?: receipt.matchEntire(it))?.groupValues?.get(1) }.distinct()
    }
    fun chatIdentity(texts: List<String>): OrderIdentityEvidence {
        val lines = texts.flatMap { it.lines() }.map { RouteLaunchProEngine.normalize(it) }
        val orders = chatOrderIds(texts)
        val nonblank = lines.filter { it.isNotBlank() }
        val headers = nonblank.take(12)
        val adjacent = headers.mapIndexedNotNull { index, line ->
            if (line in setOf("tu cliente", "your customer")) headers.getOrNull(index + 1) else null
        }
        val inline = headers.take(4).map { DoorDashLabels.customerHeader(it) }.filter { it.isNotBlank() }
        val recipients = (lines.mapNotNull { chat.matchEntire(it)?.groupValues?.get(1)?.trim() } + adjacent + inline)
            .filter { it !in setOf("dasher", "tu cliente", "your customer", "llamar", "call", "mensaje", "message", "cerrar", "close", "escribir mensaje", "write message") }
            .filter { it.matches(Regex("""[\p{L}][\p{L}\p{M} .'-]{1,59}""")) }.distinct()
        return OrderIdentityEvidence(orders.singleOrNull(), recipients.singleOrNull())
    }
    fun sameIdentity(a: OrderIdentityEvidence, b: OrderIdentityEvidence): Boolean {
        fun norm(s: String?) = s?.let { RouteLaunchProEngine.normalize(it) }?.takeIf { it.isNotBlank() }
        return norm(a.orderKey) != null && norm(a.recipientKey) != null &&
            norm(a.orderKey) == norm(b.orderKey) && norm(a.recipientKey) == norm(b.recipientKey)
    }
    // Only a visible, unique explicit order ID can disambiguate two identical offers.
    // Missing IDs retain the conservative historical fingerprint.
    fun offerReservationKey(fingerprint: String, lines: List<String>): String =
        chatOrderIds(lines).singleOrNull()?.let { "$fingerprint|id:$it" } ?: fingerprint

    fun singleVisitVerified(stops: Int?, orders: Int?, stacked: Boolean): Boolean =
        !stacked && (orders == null || orders == 1) &&
            (stops == 2 || (stops == null && orders == 1))

    fun offerAction(review: RealBasicOfferReview, extraFailures: Boolean, override: Boolean,
                    protected: Boolean, acceptEnabled: Boolean, rejectEnabled: Boolean): String? {
        if (protected || review.state == RealBasicReviewState.INCOMPLETE) return null
        val accept = (!extraFailures && review.failed.isEmpty()) || override
        // With no active rules, never treat "no filters" as blanket approval.
        if (review.state == RealBasicReviewState.NO_FILTERS && !extraFailures && !override) return null
        return if (accept && acceptEnabled) "ACCEPT" else if (!accept && rejectEnabled) "DECLINE" else null
    }
}
