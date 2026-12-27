package com.dashpilotauto.app.engine

import java.util.Locale

enum class OrderIdentityState {
    UNVERIFIED,
    IDENTIFIED,
    CONFLICT
}

data class OrderIdentityEvidence(
    val orderKey: String?,
    val recipientKey: String?
)

data class MultiOrderSessionResult(
    val state: OrderIdentityState,
    val activeSessions: Int
)

class MultiOrderSessionEngine(
    private val expirationMs: Long = 4 * 60 * 60 * 1000L,
    private val maxSessions: Int = 32
) {

    private data class Session(
        val orderKey: String,
        val recipientKey: String,
        var stage: String,
        var lastSeenMs: Long,
        var conflict: Boolean = false
    )

    private val sessions =
        linkedMapOf<String, Session>()

    init {
        require(expirationMs > 0)
        require(maxSessions > 0)
    }

    @Synchronized
    fun observe(
        evidence: OrderIdentityEvidence,
        stage: String,
        nowMs: Long
    ): MultiOrderSessionResult {

        sessions.entries.removeAll {
            nowMs >= it.value.lastSeenMs &&
                nowMs - it.value.lastSeenMs >= expirationMs
        }

        val order = evidence.orderKey
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()

        val recipient = evidence.recipientKey
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()

        if (order.isBlank() || recipient.isBlank()) {
            return MultiOrderSessionResult(
                OrderIdentityState.UNVERIFIED,
                sessions.size
            )
        }

        val previous = sessions[order]

        if (previous != null) {

            if (
                previous.conflict ||
                previous.recipientKey != recipient
            ) {
                previous.conflict = true

                return MultiOrderSessionResult(
                    OrderIdentityState.CONFLICT,
                    sessions.size
                )
            }

            previous.stage = stage
            previous.lastSeenMs = nowMs

        } else {

            if (sessions.size >= maxSessions) {
                sessions.minByOrNull {
                    it.value.lastSeenMs
                }?.key?.let {
                    sessions.remove(it)
                }
            }

            sessions[order] = Session(
                orderKey = order,
                recipientKey = recipient,
                stage = stage,
                lastSeenMs = nowMs
            )
        }

        return MultiOrderSessionResult(
            OrderIdentityState.IDENTIFIED,
            sessions.size
        )
    }

    @Synchronized
    fun clear() {
        sessions.clear()
    }

    companion object {

        private val supportedStages = setOf(
            "ARRIVED_STORE",
            "RECEIPT_SCAN",
            "DELIVERY_CONTEXT",
            "PICKED_UP"
        )

        private val orderPattern = Regex(
            """^(?:order id|order number|id del pedido|numero de pedido|número de pedido)\s*[:#]\s*([a-z0-9-]{4,40})$""",
            RegexOption.IGNORE_CASE
        )

        private val receiptPattern = Regex(
            """^#([a-z0-9-]{4,40})\s*[·•]\s*doordash$""",
            RegexOption.IGNORE_CASE
        )

        private val namePattern = Regex(
            """^[\p{L}][\p{L}\p{M} .'-]{1,59}$"""
        )

        private val invalidNames = setOf(
            "mensaje",
            "message",
            "cliente",
            "customer",
            "llamar",
            "call",
            "continuar",
            "continue",
            "indicaciones",
            "directions",
            "sin recibo",
            "no receipt"
        )

        fun extractEvidence(
            texts: List<String>,
            stage: String
        ): OrderIdentityEvidence {

            if (stage !in supportedStages) {
                return OrderIdentityEvidence(null, null)
            }

            val lines = texts
                .flatMap { it.lines() }
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val ids = mutableSetOf<String>()
            val names = mutableSetOf<String>()

            val prefixes = when (stage) {

                "RECEIPT_SCAN" -> listOf(
                    "centrarse en",
                    "focus on"
                )

                "DELIVERY_CONTEXT" -> listOf(
                    "entregar a",
                    "entrega para",
                    "entrega a",
                    "deliver to"
                )

                else -> listOf(
                    "orden para",
                    "pedido para",
                    "order for"
                )
            }

            for ((index, line) in lines.withIndex()) {

                val orderMatch =
                    orderPattern.matchEntire(line)

                orderMatch?.groupValues?.getOrNull(1)
                    ?.let {
                        ids.add(it.lowercase(Locale.ROOT))
                    }

                if (stage in supportedStages) {

                    receiptPattern.matchEntire(line)
                        ?.groupValues?.getOrNull(1)
                        ?.let {
                            ids.add(
                                it.lowercase(Locale.ROOT)
                            )
                        }
                }

                val lower =
                    line.lowercase(Locale.ROOT)

                for (prefix in prefixes) {

                    val candidate = when {

                        lower == prefix ->
                            lines.getOrNull(index + 1)

                        lower.startsWith("$prefix ") ->
                            line.substring(prefix.length)
                                .trim()

                        else -> null
                    }

                    if (
                        candidate != null &&
                        namePattern.matches(candidate)
                    ) {

                        val key = candidate
                            .trim()
                            .lowercase(Locale.ROOT)
                            .replace(
                                Regex("\\s+"),
                                " "
                            )

                        if (key !in invalidNames) {
                            names.add(key)
                        }
                    }
                }
            }

            val resolvedRecipient = names.singleOrNull()
            // A name is not an order ID. Continuity is verified by the caller.
            val resolvedOrder = ids.singleOrNull()
            return OrderIdentityEvidence(
                orderKey = resolvedOrder,
                recipientKey = resolvedRecipient
            )
        }
    }
}
