package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class OperationalRecovery2124Test {
    @Test fun bonusIsNotSecondOffer() {
        assertEquals(RealOfferReadOnly(29.15, 7.0, 38),
            RealOfferReadOnlyEngine.read(listOf("$29.15+", "Con mucha demanda +$1", "+$1", "7 mi · 38 min")))
        assertNull(RealOfferReadOnlyEngine.read(listOf("$29.15", "$23.00", "7 mi · 38 min")))
    }
    @Test fun timerAloneNeverAccepts() {
        assertTrue(RealButtonSemantics.isAccept("Aceptar, 0:34"))
        assertFalse(RealButtonSemantics.isAccept("0:34"))
    }
    @Test fun secondDirectionsRequiresDifferentFreshControl() {
        assertFalse(OperationalRecovery2124.mayRepeatDirections("a", "a", 1, 2000))
        assertFalse(OperationalRecovery2124.mayRepeatDirections("a", "b", 1, 100))
        assertTrue(OperationalRecovery2124.mayRepeatDirections("a", "b", 1, 2000))
        assertFalse(OperationalRecovery2124.mayRepeatDirections("a", "c", 2, 2000))
        assertFalse(OperationalRecovery2124.mayRepeatDirections("a", "b", 1, 13000))
    }
    @Test fun exitNavigationDoesNotMeanArrival() {
        val before = listOf("Entregar a Cliente A", "Mensaje", "Indicaciones")
        assertFalse(OperationalRecovery2124.customerArrival("DELIVERY_CONTEXT", before, true))
        assertFalse(OperationalRecovery2124.customerArrival("DELIVERY_CONTEXT", before + "Continuar", false))
        assertTrue(OperationalRecovery2124.customerArrival("DELIVERY_CONTEXT", before + "Continuar", true))
        assertTrue(OperationalRecovery2124.blocksDirections("DELIVERY_CONTEXT", before + "Continuar"))
        assertFalse(OperationalRecovery2124.blocksDirections("DELIVERY_CONTEXT", before))
    }
    @Test fun customerTitleAndVerifiedSentStatus() {
        assertEquals("cliente a", RealActionEvidence.chatIdentity(listOf("Tu cliente", "Cliente A", "Dasher", "Escribir mensaje")).recipientKey)
        assertNull(RealActionEvidence.chatIdentity(listOf("Dasher", "Escribir mensaje")).recipientKey)
        assertEquals(0, RealMessageVisibility.confirmedOutgoingCount(listOf("Ya estoy en camino"), "Ya estoy en camino"))
        assertEquals(1, RealMessageVisibility.confirmedOutgoingCount(listOf("Ya estoy en camino", "Enviado el justo ahora"), "Ya estoy en camino"))
        assertEquals(1, RealMessageVisibility.confirmedOutgoingCount(listOf("Sent: Ya estoy en camino"), "Ya estoy en camino"))
    }
    @Test fun explicitOrderSurvivesNextScreenWithoutId() {
        val continuity = RealOrderContinuity()
        val first = OrderIdentityEvidence("dd-12345", "Cliente A")
        assertEquals(first, continuity.resolveMultiStop(first, "ARRIVED_STORE", 1000))
        assertEquals(first, continuity.resolveMultiStop(OrderIdentityEvidence(null,"Cliente A"), "DELIVERY_CONTEXT", 2000))
        assertNotEquals(OperationalRecovery2124.identityKey(first), OperationalRecovery2124.identityKey(first.copy(orderKey="dd-54321")))
    }
    @Test fun pendingFinalizationPreservesSingleVisit() {
        val flow = RealOrderContinuity()
        val first = OrderIdentityEvidence("dd-12345", "Cliente A")
        flow.accepted("offer-a", true, 1000, verifiedStoreScreen = true)
        flow.resolveMultiStop(first, "ARRIVED_STORE", 2000)
        flow.resolveMultiStop(first, "FINALIZATION_PENDING", 3000)
        assertEquals("offer-a", flow.routeScope())
        flow.resolveMultiStop(first, "DELIVERED", 4000)
        assertNull(flow.routeScope())
    }
    @Test fun completedStopDoesNotClearStack() {
        val flow = RealOrderContinuity()
        flow.accepted("stack", false, 1000, verifiedStoreScreen = true)
        val a = OrderIdentityEvidence("dd-12345", "Cliente A")
        val b = OrderIdentityEvidence("dd-54321", "Cliente B")
        flow.resolveMultiStop(a, "ARRIVED_STORE", 2000)
        flow.resolveMultiStop(b, "ARRIVED_STORE", 2100)
        flow.resolveMultiStop(a, "DELIVERED", 3000)
        assertEquals("stack", flow.routeScope())
        assertEquals(b, flow.resolveMultiStop(OrderIdentityEvidence(null, "Cliente B"), "DELIVERY_CONTEXT", 4000))
    }
    @Test fun ambiguousSyntheticRecipientCannotMatchByName() {
        val flow = RealOrderContinuity()
        flow.accepted("stack", false, 1000, verifiedStoreScreen = true)
        val synthetic = flow.resolveMultiStop(OrderIdentityEvidence(null, "Cliente A"), "ARRIVED_STORE", 1100)
        flow.resolveMultiStop(OrderIdentityEvidence("dd-12345", "Cliente A"), "ARRIVED_STORE", 1200)
        flow.resolveMultiStop(OrderIdentityEvidence("dd-54321", "Cliente A"), "ARRIVED_STORE", 1300)
        assertFalse(flow.conversationMatches(synthetic, listOf("Chat con Cliente A")))
    }
    @Test fun expiredStackClearsEvenOnPendingFinalization() {
        val flow = RealOrderContinuity()
        flow.accepted("stack", false, 1000, verifiedStoreScreen = true)
        val a = OrderIdentityEvidence("dd-12345", "Cliente A")
        flow.resolveMultiStop(a, "ARRIVED_STORE", 2000)
        flow.resolveMultiStop(a, "FINALIZATION_PENDING", 3602001)
        assertNull(flow.routeScope())
    }
    @Test fun syntheticRecipientRejectsOtherCustomerId() {
        val flow = RealOrderContinuity()
        flow.accepted("stack", false, 1000, verifiedStoreScreen = true)
        val a = flow.resolveMultiStop(OrderIdentityEvidence(null, "Cliente A"), "ARRIVED_STORE", 1100)
        flow.resolveMultiStop(OrderIdentityEvidence("dd-12345", "Cliente A"), "ARRIVED_STORE", 1200)
        flow.resolveMultiStop(OrderIdentityEvidence("dd-54321", "Cliente B"), "ARRIVED_STORE", 1300)
        assertFalse(flow.conversationMatches(a, listOf("Chat con Cliente A", "Order ID: DD-54321")))
        assertTrue(flow.conversationMatches(a, listOf("Chat con Cliente A", "Order ID: DD-12345")))
    }
    @Test fun configuredDelayStartsAfterSpeech() {
        val sequence = RealDecisionSequence()
        assertEquals(RealDecisionSequence.State.START_VOICE, sequence.observe("offer", true, 3000, 1000))
        assertEquals(RealDecisionSequence.State.WAIT_VOICE, sequence.observe("offer", true, 3000, 7000))
        sequence.voiceResult(sequence.token(), true, 8000)
        assertEquals(RealDecisionSequence.State.WAIT_DELAY, sequence.observe("offer", true, 3000, 10000))
        assertEquals(RealDecisionSequence.State.READY, sequence.observe("offer", true, 3000, 11000))
        assertEquals(RealDecisionSequence.State.WAIT_DELAY, sequence.observe("next", false, 3000, 12000))
        assertEquals(RealDecisionSequence.State.READY, sequence.observe("next", false, 3000, 15000))
    }
}
