package com.dashpilotauto.app.engine

enum class DispatchTransactionStatus {
    PREPARED,
    ATTEMPTED,
    CONFIRMED,
    UNCERTAIN,
    CANCELLED
}

data class DispatchTransactionKey(
    val orderKey: String,
    val recipientKey: String,
    val stage: String
)

data class DispatchTransactionToken(
    val key: DispatchTransactionKey,
    val transactionId: Long
)

data class DispatchConfirmationEvidence(
    val key: DispatchTransactionKey,
    val conversationKey: String,
    val messageId: String,
    val outgoing: Boolean,
    val bodyMatches: Boolean,
    val transportConfirmed: Boolean,
    val observedAtMs: Long
)

class MessageDispatchTransactionEngine(
    private val timeoutMs: Long = 15000L,
    private val maxRecords: Int = 2048
) {

    private data class Record(
        val token: DispatchTransactionToken,
        val conversationKey: String,
        val baselineMessageIds: Set<String>,
        val createdAtMs: Long,
        var attemptedAtMs: Long? = null,
        var status: DispatchTransactionStatus =
            DispatchTransactionStatus.PREPARED
    )

    private val records =
        mutableMapOf<DispatchTransactionKey, Record>()

    private var nextId = 0L

    init {
        require(timeoutMs > 0L)
        require(maxRecords > 0)
    }

    @Synchronized
    fun prepare(
        key: DispatchTransactionKey,
        conversationKey: String,
        baselineMessageIds: Set<String>,
        baselineVerified: Boolean,
        guardAllowed: Boolean,
        nowMs: Long
    ): DispatchTransactionToken? {

        if (!guardAllowed || !baselineVerified) {
            return null
        }

        if (
            key.orderKey.isBlank() ||
            key.recipientKey.isBlank() ||
            key.stage.isBlank() ||
            conversationKey.isBlank()
        ) {
            return null
        }

        val previous = records[key]

        if (
            previous != null &&
            previous.status !=
                DispatchTransactionStatus.CANCELLED
        ) {
            return null
        }

        if (
            previous == null &&
            records.size >= maxRecords
        ) {
            return null
        }

        val token = DispatchTransactionToken(
            key = key,
            transactionId = ++nextId
        )

        records[key] = Record(
            token = token,
            conversationKey = conversationKey,
            baselineMessageIds =
                baselineMessageIds.toSet(),
            createdAtMs = nowMs
        )

        return token
    }

    @Synchronized
    fun markAttempted(
        token: DispatchTransactionToken,
        conversationKey: String,
        freshGuardAllowed: Boolean,
        nowMs: Long
    ): Boolean {

        val record = records[token.key]
            ?: return false

        if (
            record.token != token ||
            record.status !=
                DispatchTransactionStatus.PREPARED
        ) {
            return false
        }

        if (
            !freshGuardAllowed ||
            conversationKey != record.conversationKey ||
            nowMs < record.createdAtMs ||
            nowMs - record.createdAtMs >= timeoutMs
        ) {

            record.status =
                DispatchTransactionStatus.CANCELLED

            return false
        }

        record.attemptedAtMs = nowMs

        record.status =
            DispatchTransactionStatus.ATTEMPTED

        return true
    }

    @Synchronized
    fun confirm(
        token: DispatchTransactionToken,
        evidence: DispatchConfirmationEvidence
    ): Boolean {

        val record = records[token.key]
            ?: return false

        if (record.token != token) {
            return false
        }

        if (
            record.status !=
                DispatchTransactionStatus.ATTEMPTED &&
            record.status !=
                DispatchTransactionStatus.UNCERTAIN
        ) {
            return false
        }

        val attemptedAt = record.attemptedAtMs
            ?: return false

        val verified =
            evidence.key == token.key &&
            evidence.conversationKey ==
                record.conversationKey &&
            evidence.messageId.isNotBlank() &&
            evidence.messageId !in
                record.baselineMessageIds &&
            evidence.outgoing &&
            evidence.bodyMatches &&
            evidence.transportConfirmed &&
            evidence.observedAtMs >= attemptedAt

        if (!verified) {
            return false
        }

        record.status =
            DispatchTransactionStatus.CONFIRMED

        return true
    }

    @Synchronized
    fun cancelBeforeSend(
        token: DispatchTransactionToken
    ): Boolean {

        val record = records[token.key]
            ?: return false

        if (
            record.token != token ||
            record.status !=
                DispatchTransactionStatus.PREPARED
        ) {
            return false
        }

        record.status =
            DispatchTransactionStatus.CANCELLED

        return true
    }

    @Synchronized
    fun markUncertain(
        token: DispatchTransactionToken
    ): Boolean {

        val record = records[token.key]
            ?: return false

        if (
            record.token != token ||
            record.status !=
                DispatchTransactionStatus.ATTEMPTED
        ) {
            return false
        }

        record.status =
            DispatchTransactionStatus.UNCERTAIN

        return true
    }

    @Synchronized
    fun expire(nowMs: Long) {

        records.values.forEach { record ->

            when (record.status) {

                DispatchTransactionStatus.PREPARED -> {

                    if (
                        nowMs >= record.createdAtMs &&
                        nowMs - record.createdAtMs >=
                            timeoutMs
                    ) {
                        record.status =
                            DispatchTransactionStatus.CANCELLED
                    }
                }

                DispatchTransactionStatus.ATTEMPTED -> {

                    val attemptedAt =
                        record.attemptedAtMs

                    if (
                        attemptedAt != null &&
                        nowMs >= attemptedAt &&
                        nowMs - attemptedAt >= timeoutMs
                    ) {
                        record.status =
                            DispatchTransactionStatus.UNCERTAIN
                    }
                }

                else -> Unit
            }
        }
    }

    @Synchronized
    fun status(
        key: DispatchTransactionKey
    ): DispatchTransactionStatus? {
        return records[key]?.status
    }
}
