package com.dashpilotauto.app

import com.dashpilotauto.app.engine.OfferEconomicsEngine
import com.dashpilotauto.app.engine.OfferMetricsParser
import com.dashpilotauto.app.engine.DoorDashParser
import org.junit.Assert.*
import org.junit.Test

class OfferEconomicsEngineTest {

    @Test
    fun calculatesGrossProfitability() {
        val result = OfferEconomicsEngine.calculate(
            payout = 12.50,
            miles = 5.0,
            minutes = 20
        )

        assertEquals(
            2.50,
            result.grossDollarsPerMile ?: -1.0,
            0.001
        )

        assertEquals(
            37.50,
            result.grossDollarsPerHour ?: -1.0,
            0.001
        )

        assertEquals(
            4.0,
            result.minutesPerMile ?: -1.0,
            0.001
        )
    }

    @Test
    fun calculatesProjectedNet() {
        val result = OfferEconomicsEngine.calculate(
            payout = 18.50,
            miles = 7.2,
            minutes = 25,
            additionalMiles = 2.8,
            additionalMinutes = 5,
            costPerMile = 0.30
        )

        assertEquals(10.0, result.projectedMiles ?: -1.0, 0.001)
        assertEquals(30, result.projectedMinutes)

        assertEquals(
            3.0,
            result.estimatedOperatingCost ?: -1.0,
            0.001
        )

        assertEquals(
            15.50,
            result.estimatedNet ?: -1.0,
            0.001
        )

        assertEquals(
            1.55,
            result.netDollarsPerMile ?: -1.0,
            0.001
        )

        assertEquals(
            31.00,
            result.netDollarsPerHour ?: -1.0,
            0.001
        )
    }

    @Test
    fun unknownCostDoesNotBecomeZero() {
        val result = OfferEconomicsEngine.calculate(
            payout = 15.0,
            miles = 5.0,
            minutes = 20
        )

        assertNull(result.estimatedOperatingCost)
        assertNull(result.estimatedNet)
        assertNull(result.netDollarsPerMile)
        assertNull(result.netDollarsPerHour)
    }

    @Test
    fun preservesNegativeNet() {
        val result = OfferEconomicsEngine.calculate(
            payout = 3.0,
            miles = 10.0,
            minutes = 20,
            costPerMile = 0.50
        )

        assertEquals(
            -2.0,
            result.estimatedNet ?: 0.0,
            0.001
        )
    }

    @Test
    fun rejectsInvalidMetrics() {
        val result = OfferEconomicsEngine.calculate(
            payout = Double.NaN,
            miles = 0.0,
            minutes = -10
        )

        assertNull(result.grossPayout)
        assertNull(result.grossDollarsPerMile)
        assertNull(result.grossDollarsPerHour)
        assertNull(result.minutesPerMile)
    }

    @Test
    fun bothModelsUseTheSameCalculations() {
        val texts = listOf(
            "Nueva oferta",
            "\$18.00",
            "6 mi",
            "30 min"
        )

        val metrics = OfferMetricsParser.parse(texts)

        val offer = requireNotNull(
            DoorDashParser.parseOffer(texts)
        )

        assertEquals(
            metrics.dollarsPerMile ?: -1.0,
            offer.dollarsPerMile ?: -2.0,
            0.001
        )

        assertEquals(
            metrics.dollarsPerHour ?: -1.0,
            offer.estimatedDollarsPerHour ?: -2.0,
            0.001
        )
    }
}
