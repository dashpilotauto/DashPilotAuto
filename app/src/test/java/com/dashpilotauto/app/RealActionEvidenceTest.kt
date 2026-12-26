package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealActionEvidenceTest {
    @Test fun explicitOptInAndArmingRequired() {
        val off = RealOperationConfig(master = true, route = true, messagesRequested = true,
            armed = true, offersRequested = true)
        assertFalse(off.offersAllowed)
        assertFalse(off.messagesAllowed)
        val on = off.copy(fullAdapterOptIn = true)
        assertTrue(on.offersAllowed)
        assertTrue(on.messagesAllowed)
        assertFalse(on.copy(armed = false).offersAllowed)
        assertFalse(on.copy(simulatorEnabled = true).messagesAllowed)
    }
    @Test fun noActionFromIncompleteOffer() {
        assertNull(RealActionEvidence.offerAction(RealBasicOfferReview(RealBasicReviewState.INCOMPLETE),
            false, true, false, true, true))
    }
    @Test fun respectsEnabledDecisionsAndProtection() {
        val passed = RealBasicOfferReview(RealBasicReviewState.WITHIN_BASIC, 2)
        val failed = RealBasicOfferReview(RealBasicReviewState.OUTSIDE_BASIC, 2, listOf("pago"))
        assertEquals("ACCEPT", RealActionEvidence.offerAction(passed, false, false, false, true, true))
        assertEquals("DECLINE", RealActionEvidence.offerAction(failed, false, false, false, true, true))
        assertNull(RealActionEvidence.offerAction(failed, false, false, true, true, true))
        assertNull(RealActionEvidence.offerAction(passed, false, false, false, false, true))
    }
    @Test fun identityMustMatchOrderAndRecipient() {
        val a = OrderIdentityEvidence("DD-12345", "Cliente Uno")
        val verified = RealActionEvidence.chatIdentity(listOf("Order ID: DD-12345", "Chat con Cliente Uno"))
        assertTrue(RealActionEvidence.sameIdentity(a, verified))
        assertFalse(RealActionEvidence.sameIdentity(a, RealActionEvidence.chatIdentity(listOf("Chat con Cliente Uno"))))
        assertFalse(RealActionEvidence.sameIdentity(a, RealActionEvidence.chatIdentity(listOf("Order ID: DD-99999", "Chat con Cliente Uno"))))
        assertFalse(RealActionEvidence.sameIdentity(a, RealActionEvidence.chatIdentity(listOf("Order ID: DD-12345", "Chat con Cliente Dos"))))
    }
    @Test fun ambiguousConversationCannotMatch() {
        val a = OrderIdentityEvidence("DD-12345", "Cliente Uno")
        assertFalse(RealActionEvidence.sameIdentity(a, RealActionEvidence.chatIdentity(
            listOf("Order ID: DD-12345", "Order ID: DD-23456", "Chat con Cliente Uno"))))
    }
}
