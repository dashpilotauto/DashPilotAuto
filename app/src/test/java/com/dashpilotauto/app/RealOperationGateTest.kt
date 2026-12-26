package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealOperationGateTest {
    @Test fun defaultsOff() {
        assertFalse(RealOperationConfig().routeAllowed)
        assertFalse(RealOperationConfig(true, true, true, true).messagesAllowed)
    }
    @Test fun explicitArmingRequired() {
        assertFalse(RealOperationConfig(true, true, true, false).routeAllowed)
        assertTrue(RealOperationConfig(true, true, false, true).routeAllowed)
    }
    @Test fun stableAndDelayed() {
        val gate = RealRouteStabilityGate()
        assertFalse(gate.observe("A", true, 2000, 1000))
        assertFalse(gate.observe("A", true, 2000, 2500))
        assertTrue(gate.observe("A", true, 2000, 3000))
    }
    @Test fun changingDestinationResetsTimer() {
        val gate = RealRouteStabilityGate()
        assertFalse(gate.observe("A", true, 0, 1000))
        assertFalse(gate.observe("B", true, 0, 2000))
        assertTrue(gate.observe("B", true, 0, 3000))
    }
    @Test fun stopAndInterruptionResetTimer() {
        val gate = RealRouteStabilityGate()
        gate.observe("A", true, 0, 1000)
        assertFalse(gate.observe("A", false, 0, 2000))
        assertFalse(gate.observe("A", true, 0, 3000))
        gate.interrupt()
        assertFalse(gate.observe("A", true, 0, 4000))
    }
    @Test fun staleObservationAndClockReversal() {
        val gate = RealRouteStabilityGate()
        gate.observe("A", true, 0, 1000)
        assertFalse(gate.observe("A", true, 0, 7000))
        assertFalse(gate.observe("A", true, 0, 6000))
    }
    @Test fun reserveBlocksUntilExpiration() {
        val saved = 1000L
        assertTrue(RealRouteReservationPolicy.active(saved, saved + 1))
        assertTrue(RealRouteReservationPolicy.active(saved, 999L))
        assertFalse(RealRouteReservationPolicy.active(saved, saved + RealRouteReservationPolicy.TTL_MS))
        assertFalse(RealRouteReservationPolicy.active(0, 1000))
    }
    @Test fun readsCompleteOffer() {
        val r = RealOfferReadOnlyEngine.read(listOf("25.10", "$25.10", "4 paradas (7.1 mi) · 33 min"))
        assertEquals(RealOfferReadOnly(25.10, 7.1, 33), r)
    }
    @Test fun ambiguousOrIncompleteOfferRejected() {
        assertNull(RealOfferReadOnlyEngine.read(listOf("$5.00", "$10.00", "3 mi", "20 min")))
        assertNull(RealOfferReadOnlyEngine.read(listOf("$10.00", "3 mi")))
        assertNull(RealOfferReadOnlyEngine.read(listOf("$10.00", "3 mi", "0 min")))
    }
}
