package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealOfferScope172Test {
    @Test fun uniqueCardDeterminesOfferNotHighestAmount() {
        val card = listOf("$9.00", "4.2 mi", "20 min", "Aceptar")
        val screen = card + listOf("$151.37", "Rechazar")
        val selected = RealOfferScopeEngine.select(screen, listOf(card))
        assertEquals("ACCEPT_CARD", selected.source)
        assertEquals(RealOfferReadOnly(9.0, 4.2, 20), selected.probe.metrics)
    }
    @Test fun bothAmountsInCardRemainAmbiguous() {
        val card = listOf("$9.00", "$12.00", "4.2 mi", "20 min", "Aceptar")
        assertNull(RealOfferScopeEngine.select(card + "Rechazar", listOf(card)).probe.metrics)
    }
    @Test fun noAcceptAnchorCannotSelectAValue() {
        val card = listOf("$9.00", "4.2 mi", "20 min")
        assertNull(RealOfferScopeEngine.select(card + listOf("$12.00", "Aceptar", "Rechazar"),
            listOf(card)).probe.metrics)
    }
    @Test fun conflictingRouteMetricsAreNotRescuedByCard() {
        val card = listOf("$9.00", "4.2 mi", "20 min", "Aceptar")
        assertNull(RealOfferScopeEngine.select(card + listOf("$12.00", "8.1 mi"), listOf(card)).probe.metrics)
    }
    @Test fun sameCardScopeAcrossNewOutsideAmount() {
        val card = listOf("$9.00", "4.2 mi", "20 min", "Aceptar 0:19")
        val before = RealOfferScopeEngine.select(card + "Rechazar", listOf(card))
        val after = RealOfferScopeEngine.select(card + listOf("Rechazar", "$55.00"), listOf(card))
        assertEquals(before, after)
    }
    @Test fun splitEarningsLabelCanIdentifyAuxiliaryCard() {
        assertTrue(RealOfferScopeEngine.isSeparateEarningsGroup(listOf("$151.37", "Este dash")))
        assertFalse(RealOfferScopeEngine.isSeparateEarningsGroup(listOf("$151.37", "Este dash", "Esta oferta")))
        assertFalse(RealOfferScopeEngine.isSeparateEarningsGroup(listOf("$151.37", "Este dash", "3 mi")))
        assertFalse(RealOfferScopeEngine.isSeparateEarningsGroup(listOf("$151.37", "Este dash", "Aceptar")))
        assertFalse(RealOfferScopeEngine.isSeparateEarningsGroup(listOf("$151.37", "$5.00", "Este dash")))
    }
}
