package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealDecisionHistoryPolicyTest {
    private fun screen(stage: String, ambiguous: Boolean = false, input: Int = 0, directions: Int = 0) =
        RealScreenProbe(stage, ambiguous, SmartChatRecognition(SmartChatState.UNKNOWN, 0, input, 0, 0),
            directions, 0, emptyList(), true, false)
    @Test fun manualCaptureRequiresActiveAndFreshEvidence() {
        assertTrue(RealDecisionHistoryPolicy.manualCaptureValid(true, 1000L, 6000L))
        assertFalse(RealDecisionHistoryPolicy.manualCaptureValid(true, 1000L, 6001L))
        assertFalse(RealDecisionHistoryPolicy.manualCaptureValid(true, 1000L, 999L))
        assertFalse(RealDecisionHistoryPolicy.manualCaptureValid(false, 1000L, 1001L))
    }
    @Test fun onlyVerifiedDifferentFingerprintInvalidatesPendingOffer() {
        assertTrue(RealDecisionHistoryPolicy.differentOffer("A", "B"))
        assertFalse(RealDecisionHistoryPolicy.differentOffer("A", "A"))
        assertFalse(RealDecisionHistoryPolicy.differentOffer("A", null))
        assertFalse(RealDecisionHistoryPolicy.differentOffer("A", ""))
        assertFalse(RealDecisionHistoryPolicy.differentOffer("", "B"))
    }
    @Test fun matchingPickupScreenConfirmsAcceptanceObservation() {
        assertTrue(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE"), listOf("Recoger desde", "Pizza Local"), "Pizza Local"))
        assertFalse(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE"), listOf("Otra tienda"), "Pizza Local"))
        assertFalse(RealDecisionHistoryPolicy.acceptedScreen(screen("OFFER"), listOf("Pizza Local"), "Pizza Local"))
        assertFalse(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE", ambiguous = true), listOf("Pizza Local"), "Pizza Local"))
    }
    @Test fun rejectRequiresRecognizedScreenNotJustEmptyTree() {
        assertTrue(RealDecisionHistoryPolicy.closedRejectScreen(screen("UNKNOWN"), listOf("Buscando ofertas")))
        assertTrue(RealDecisionHistoryPolicy.closedRejectScreen(screen("UNKNOWN"), listOf("End dash")))
        assertFalse(RealDecisionHistoryPolicy.closedRejectScreen(screen("UNKNOWN"), emptyList()))
        assertFalse(RealDecisionHistoryPolicy.closedRejectScreen(screen("UNKNOWN"), listOf("Cargando")))
        assertFalse(RealDecisionHistoryPolicy.closedRejectScreen(screen("UNKNOWN"), listOf("Rechazar oferta", "Cancelar")))
        assertFalse(RealDecisionHistoryPolicy.closedRejectScreen(screen("OFFER"), listOf("Buscando ofertas")))
        assertFalse(RealDecisionHistoryPolicy.closedRejectScreen(screen("UNKNOWN", input = 1), listOf("Buscando ofertas")))
    }
    @Test fun stackedOfferIsConfirmedByItsFirstStore() {
        val stack = "Zalat Pizza + Wingstop"
        assertTrue(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE"), listOf("Recoger desde", "Zalat Pizza"), stack))
        assertTrue(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE"), listOf("Recoger desde", "Wingstop (Main St)"), stack))
        assertTrue(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE"), listOf("Wingstop"), "Wingstop (Main St)"))
        assertFalse(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE"), listOf("Recoger desde", "Pizza"), stack))
        assertFalse(RealDecisionHistoryPolicy.acceptedScreen(screen("TO_STORE"), listOf("Recoger desde", "Chipotle"), stack))
        assertFalse(RealDecisionHistoryPolicy.acceptedScreen(screen("OFFER"), listOf("Zalat Pizza"), stack))
    }
}
