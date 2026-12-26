package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class MessageDispatchGuardTest {

    private val valid = MessageDispatchEvidence(
        stage = AutoMessageProStage.ARRIVAL,
        expectedOrderKey = "order-test-A",
        observedOrderKey = "order-test-A",
        expectedRecipientKey = "recipient-test-A",
        observedRecipientKey = "recipient-test-A",
        stageVerified = true,
        freshObservation = true,
        chatVerified = true,
        correctPackage = true,
        ruleEnabled = true,
        delaySatisfied = true,
        alreadyAttempted = false,
        draftEmpty = true,
        incidentConfirmed = false,
        message = "Hello!"
    )

    @Test
    fun validEvidencePasses() {
        assertTrue(
            MessageDispatchGuard.evaluate(valid).allowed
        )
    }

    @Test
    fun differentOrderIsBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(observedOrderKey = "other")
            ).allowed
        )
    }

    @Test
    fun unknownRecipientIsBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(observedRecipientKey = null)
            ).allowed
        )
    }

    @Test
    fun differentRecipientIsBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(observedRecipientKey = "other")
            ).allowed
        )
    }

    @Test
    fun duplicateAttemptIsBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(alreadyAttempted = true)
            ).allowed
        )
    }

    @Test
    fun expiredObservationIsBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(freshObservation = false)
            ).allowed
        )
    }

    @Test
    fun existingDraftIsProtected() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(draftEmpty = false)
            ).allowed
        )
    }

    @Test
    fun unresolvedVariablesAreBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(message = "Hola {cliente}")
            ).allowed
        )
    }

    @Test
    fun accessRequestNeedsConfirmation() {

        val access = valid.copy(
            stage = AutoMessageProStage.ACCESS
        )

        assertFalse(
            MessageDispatchGuard.evaluate(access).allowed
        )

        assertTrue(
            MessageDispatchGuard.evaluate(
                access.copy(incidentConfirmed = true)
            ).allowed
        )
    }

    @Test
    fun unverifiedChatIsBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(chatVerified = false)
            ).allowed
        )
    }

    @Test
    fun disabledRuleIsBlocked() {
        assertFalse(
            MessageDispatchGuard.evaluate(
                valid.copy(ruleEnabled = false)
            ).allowed
        )
    }
}
