package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class MessageProIntegrationTest {

    private val evidence = MessageDispatchEvidence(
        stage = AutoMessageProStage.ARRIVAL,
        expectedOrderKey = "test-order",
        observedOrderKey = "test-order",
        expectedRecipientKey = "test-client",
        observedRecipientKey = "test-client",
        stageVerified = true,
        freshObservation = true,
        chatVerified = true,
        correctPackage = true,
        ruleEnabled = true,
        delaySatisfied = true,
        alreadyAttempted = false,
        draftEmpty = true,
        incidentConfirmed = false,
        message = "I have arrived at the restaurant."
    )

    @Test
    fun blocksUnverifiedChat() {

        val result = MessageDispatchGuard.evaluate(
            evidence.copy(chatVerified = false)
        )

        assertFalse(result.allowed)

        val engine = MessageDispatchTransactionEngine()

        assertNull(
            engine.prepare(
                DispatchTransactionKey(
                    "test-order", "test-client", "ARRIVAL"
                ),
                "test-chat",
                emptySet(),
                true,
                result.allowed,
                100L
            )
        )
    }

    @Test
    fun blocksIncorrectRecipient() {

        val result = MessageDispatchGuard.evaluate(
            evidence.copy(
                observedRecipientKey = "other-client"
            )
        )

        assertFalse(result.allowed)
    }

    @Test
    fun verifiesSimulatedTransaction() {

        val allowed =
            MessageDispatchGuard.evaluate(evidence).allowed

        val engine = MessageDispatchTransactionEngine()

        val key = DispatchTransactionKey(
            "test-order", "test-client", "ARRIVAL"
        )

        val token = requireNotNull(
            engine.prepare(
                key,
                "test-chat",
                emptySet(),
                true,
                allowed,
                100L
            )
        )

        assertTrue(
            engine.markAttempted(
                token, "test-chat", true, 200L
            )
        )

        assertTrue(
            engine.confirm(
                token,
                DispatchConfirmationEvidence(
                    key,
                    "test-chat",
                    "simulated-message",
                    true,
                    true,
                    true,
                    300L
                )
            )
        )

        assertEquals(
            DispatchTransactionStatus.CONFIRMED,
            engine.status(key)
        )

        assertNull(
            engine.prepare(
                key, "test-chat", emptySet(),
                true, true, 400L
            )
        )
    }
}
