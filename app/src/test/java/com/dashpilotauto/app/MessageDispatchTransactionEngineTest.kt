package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class MessageDispatchTransactionEngineTest {

    private val key = DispatchTransactionKey(
        orderKey = "order-001",
        recipientKey = "recipient-001",
        stage = "ARRIVAL"
    )

    private fun prepare(
        engine: MessageDispatchTransactionEngine
    ): DispatchTransactionToken {

        return requireNotNull(
            engine.prepare(
                key = key,
                conversationKey = "chat-001",
                baselineMessageIds = setOf("old-001"),
                baselineVerified = true,
                guardAllowed = true,
                nowMs = 100L
            )
        )
    }

    private fun proof() =
        DispatchConfirmationEvidence(
            key = key,
            conversationKey = "chat-001",
            messageId = "new-001",
            outgoing = true,
            bodyMatches = true,
            transportConfirmed = true,
            observedAtMs = 300L
        )

    @Test
    fun marksPreparedWithoutMarkingSent() {

        val engine =
            MessageDispatchTransactionEngine()

        prepare(engine)

        assertEquals(
            DispatchTransactionStatus.PREPARED,
            engine.status(key)
        )
    }

    @Test
    fun blocksDuplicatePreparation() {

        val engine =
            MessageDispatchTransactionEngine()

        prepare(engine)

        assertNull(
            engine.prepare(
                key,
                "chat-001",
                emptySet(),
                true,
                true,
                200L
            )
        )
    }

    @Test
    fun cancelsWhenConversationChanges() {

        val engine =
            MessageDispatchTransactionEngine()

        val token = prepare(engine)

        assertFalse(
            engine.markAttempted(
                token,
                "different-chat",
                true,
                200L
            )
        )

        assertEquals(
            DispatchTransactionStatus.CANCELLED,
            engine.status(key)
        )
    }

    @Test
    fun confirmsVerifiedOutgoingMessage() {

        val engine =
            MessageDispatchTransactionEngine()

        val token = prepare(engine)

        assertTrue(
            engine.markAttempted(
                token,
                "chat-001",
                true,
                200L
            )
        )

        assertTrue(
            engine.confirm(token, proof())
        )

        assertEquals(
            DispatchTransactionStatus.CONFIRMED,
            engine.status(key)
        )
    }

    @Test
    fun rejectsOldMessageAsConfirmation() {

        val engine =
            MessageDispatchTransactionEngine()

        val token = prepare(engine)

        engine.markAttempted(
            token,
            "chat-001",
            true,
            200L
        )

        assertFalse(
            engine.confirm(
                token,
                proof().copy(
                    messageId = "old-001"
                )
            )
        )
    }

    @Test
    fun rejectsIncomingMessageAsConfirmation() {

        val engine =
            MessageDispatchTransactionEngine()

        val token = prepare(engine)

        engine.markAttempted(
            token,
            "chat-001",
            true,
            200L
        )

        assertFalse(
            engine.confirm(
                token,
                proof().copy(outgoing = false)
            )
        )
    }

    @Test
    fun rejectsUnconfirmedTransport() {

        val engine =
            MessageDispatchTransactionEngine()

        val token = prepare(engine)

        engine.markAttempted(
            token,
            "chat-001",
            true,
            200L
        )

        assertFalse(
            engine.confirm(
                token,
                proof().copy(
                    transportConfirmed = false
                )
            )
        )
    }

    @Test
    fun preventsRetryAfterUncertainAttempt() {

        val engine =
            MessageDispatchTransactionEngine(
                timeoutMs = 1000L
            )

        val token = prepare(engine)

        engine.markAttempted(
            token,
            "chat-001",
            true,
            200L
        )

        engine.expire(1200L)

        assertEquals(
            DispatchTransactionStatus.UNCERTAIN,
            engine.status(key)
        )

        assertNull(
            engine.prepare(
                key,
                "chat-001",
                emptySet(),
                true,
                true,
                1300L
            )
        )
    }

    @Test
    fun rejectsExpiredPreparation() {

        val engine =
            MessageDispatchTransactionEngine(
                timeoutMs = 1000L
            )

        val token = prepare(engine)

        assertFalse(
            engine.markAttempted(
                token,
                "chat-001",
                true,
                1100L
            )
        )
    }

    @Test
    fun allowsIndependentDeliveryStages() {

        val engine =
            MessageDispatchTransactionEngine()

        prepare(engine)

        val differentStage = key.copy(
            stage = "PICKUP"
        )

        assertNotNull(
            engine.prepare(
                differentStage,
                "chat-001",
                emptySet(),
                true,
                true,
                200L
            )
        )
    }
}
