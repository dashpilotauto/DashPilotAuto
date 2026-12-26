package com.dashpilotauto.app

import com.dashpilotauto.app.engine.DoorDashParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoorDashParserIntegrationTest {

    @Test
    fun usesCentralMetricsParser() {
        val offer = requireNotNull(
            DoorDashParser.parseOffer(
                listOf(
                    "Nueva oferta",
                    "\$12,50",
                    "5,4 millas",
                    "20 minutos",
                    "Tienda: Comercio de prueba",
                    "2 pedidos",
                    "3 paradas"
                )
            )
        )

        assertEquals(12.50, offer.totalPayout ?: -1.0, 0.001)
        assertEquals(5.4, offer.totalMiles ?: -1.0, 0.001)
        assertEquals(20, offer.estimatedMinutes)
        assertEquals(2, offer.reportedOrdersCount)
        assertEquals(3, offer.reportedStopsCount)
        assertEquals("Comercio de prueba", offer.merchantName)
        assertTrue(offer.isStacked)
        assertTrue(offer.legs.isEmpty())
    }

    @Test
    fun ambiguousPaymentRemainsUnknown() {
        val offer = requireNotNull(
            DoorDashParser.parseOffer(
                listOf(
                    "\$12.50",
                    "\$25.00",
                    "5 mi",
                    "20 min"
                )
            )
        )

        assertNull(offer.totalPayout)
        assertNull(offer.dollarsPerMile)
    }

    @Test
    fun missingInformationIsNotInvented() {
        val offer = requireNotNull(
            DoorDashParser.parseOffer(
                listOf("\$12.50+", "20 min")
            )
        )

        assertNull(offer.totalMiles)
        assertNull(offer.reportedStopsCount)
        assertNull(offer.reportedOrdersCount)
        assertEquals("", offer.addressLine)
        assertEquals("", offer.merchantName)
        assertFalse(offer.isStacked)
    }

    @Test
    fun pickupScreenIsNotAnIncomingOffer() {
        val offer = DoorDashParser.parseOffer(
            listOf(
                "Orden para",
                "Comenzar retiro",
                "\$12.50",
                "5 mi",
                "20 min"
            )
        )

        assertNull(offer)
    }
}