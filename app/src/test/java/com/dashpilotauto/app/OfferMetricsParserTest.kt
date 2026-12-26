package com.dashpilotauto.app

import com.dashpilotauto.app.engine.OfferMetricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferMetricsParserTest {

    @Test
    fun separatesMilesFromMinutes() {
        val offer = OfferMetricsParser.parse(
            listOf("\$12.50", "20 minutos", "5.0 mi")
        )

        assertEquals(12.50, offer.payout ?: -1.0, 0.001)
        assertEquals(5.0, offer.miles ?: -1.0, 0.001)
        assertEquals(20, offer.estimatedMinutes)
        assertEquals(2.50, offer.dollarsPerMile ?: -1.0, 0.001)
        assertEquals(37.50, offer.dollarsPerHour ?: -1.0, 0.001)
        assertTrue(offer.hasCompleteMetrics)
    }

    @Test
    fun supportsSpanishDecimalFormat() {
        val offer = OfferMetricsParser.parse(
            listOf("\$12,50", "5,4 millas", "20 minutos")
        )

        assertEquals(12.50, offer.payout ?: -1.0, 0.001)
        assertEquals(5.4, offer.miles ?: -1.0, 0.001)
        assertEquals(20, offer.estimatedMinutes)
    }

    @Test
    fun supportsEnglishFormat() {
        val offer = OfferMetricsParser.parse(
            listOf("\$18.00", "6 miles", "30 minutes")
        )

        assertEquals(18.0, offer.payout ?: -1.0, 0.001)
        assertEquals(6.0, offer.miles ?: -1.0, 0.001)
        assertEquals(30, offer.estimatedMinutes)
        assertEquals(3.0, offer.dollarsPerMile ?: -1.0, 0.001)
    }

    @Test
    fun plusSignDoesNotMeanMultipleOrders() {
        val offer = OfferMetricsParser.parse(
            listOf("\$12.50+", "5 mi", "20 min")
        )

        assertEquals(12.50, offer.payout ?: -1.0, 0.001)
        assertNull(offer.stopsCount)
        assertNull(offer.ordersCount)
    }

    @Test
    fun keepsOrdersAndStopsSeparate() {
        val offer = OfferMetricsParser.parse(
            listOf("\$24.00", "8 mi", "35 min", "2 pedidos", "3 paradas")
        )

        assertEquals(2, offer.ordersCount)
        assertEquals(3, offer.stopsCount)
    }

    @Test
    fun missingDistanceRemainsUnknown() {
        val offer = OfferMetricsParser.parse(
            listOf("\$15.00", "20 min")
        )

        assertNull(offer.miles)
        assertNull(offer.dollarsPerMile)
        assertFalse(offer.hasCompleteMetrics)
        assertTrue(offer.missingFields.contains("Millas"))
    }

    @Test
    fun ambiguousPayoutRemainsUnknown() {
        val offer = OfferMetricsParser.parse(
            listOf("\$12.50", "\$25.00", "5 mi", "20 min")
        )

        assertNull(offer.payout)
        assertFalse(offer.hasCompleteMetrics)
    }

    @Test
    fun excludesSeparateTipAndBasePay() {
        val offer = OfferMetricsParser.parse(
            listOf(
                "\$14.00 incl. propinas",
                "Propina \$10.00",
                "Pago base \$4.00",
                "7 mi",
                "25 min"
            )
        )

        assertEquals(14.00, offer.payout ?: -1.0, 0.001)
        assertEquals(2.00, offer.dollarsPerMile ?: -1.0, 0.001)
    }
}