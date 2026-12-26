package com.dashpilotauto.app

import com.dashpilotauto.app.engine.SmartProfitScoreEngine
import com.dashpilotauto.app.engine.SmartProfitTargets
import org.junit.Assert.*
import org.junit.Test

class SmartProfitScoreEngineTest {

    private val targets = SmartProfitTargets(
        name = "Test",
        minimumPay = 7.5,
        minimumDpm = 2.0,
        minimumDph = 25.0,
        maximumMiles = 8.0,
        maximumMinutes = 35
    )

    @Test
    fun profitableOfferMeetsTargets() {
        val result = SmartProfitScoreEngine.analyze(
            12.0, 4.0, 20, 0.35, targets
        )

        assertEquals(100, result.score!!)
        assertEquals(0, result.failed)
        assertEquals(10.60, result.estimatedNet!!, 0.001)
    }

    @Test
    fun extraMilesReduceProfit() {
        val result = SmartProfitScoreEngine.analyze(
            12.0, 4.0, 20, 0.35, targets,
            extraMiles = 5.0
        )

        assertEquals(9.0, result.projectedMiles!!, 0.001)
        assertEquals(8.85, result.estimatedNet!!, 0.001)
        assertTrue(result.failed > 0)
    }

    @Test
    fun extraWaitReducesHourlyValue() {
        val result = SmartProfitScoreEngine.analyze(
            12.0, 4.0, 20, 0.35, targets,
            extraMinutes = 20
        )

        assertEquals(18.0, result.dollarsPerHour!!, 0.001)
        assertTrue(result.failed > 0)
    }

    @Test
    fun unknownDistanceIsNotInvented() {
        val result = SmartProfitScoreEngine.analyze(
            12.0, null, 20, 0.35, targets
        )

        assertNull(result.score)
        assertNull(result.estimatedNet)
        assertTrue(result.unknown > 0)
    }

    @Test
    fun unknownCostBlocksNetCriterion() {
        val result = SmartProfitScoreEngine.analyze(
            12.0, 4.0, 20, null,
            targets.copy(minimumNet = 8.0)
        )

        assertNull(result.estimatedNet)
        assertNull(result.score)
        assertTrue(result.unknown > 0)
    }

    @Test
    fun highScoreCannotOverrideDistanceFailure() {
        val result = SmartProfitScoreEngine.analyze(
            30.0, 10.0, 20, 0.35, targets
        )

        assertEquals(100, result.score!!)
        assertTrue(result.failed > 0)
        assertEquals(
            "No cumple todos los criterios",
            result.verdict
        )
    }

    @Test
    fun negativeNetIsPreserved() {
        val result = SmartProfitScoreEngine.analyze(
            4.0, 10.0, 30, 0.5, targets
        )

        assertEquals(-1.0, result.estimatedNet!!, 0.001)
    }

    @Test
    fun invalidNumbersDoNotProduceScore() {
        val result = SmartProfitScoreEngine.analyze(
            Double.NaN, 4.0, 20, 0.35, targets
        )

        assertNull(result.score)
        assertNull(result.estimatedNet)
    }

    @Test
    fun conflictingRangesAreDetected() {
        val result = SmartProfitScoreEngine.analyze(
            12.0, 4.0, 20, 0.35,
            targets.copy(
                minimumMiles = 10.0,
                maximumMiles = 5.0
            )
        )

        assertTrue(result.rules.any {
            it.label == "Rango de millas contradictorio" &&
                it.passed == false
        })
    }
}
