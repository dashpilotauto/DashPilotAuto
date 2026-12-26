package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RouteTelemetryProEngineTest {

    @Test
    fun measuresContinuousStoreWait() {

        val engine = RouteTelemetryProEngine()

        engine.observe(
            "ARRIVED_STORE", false, 1000L
        )

        val result = engine.observe(
            "ARRIVED_STORE", false, 4000L
        )

        assertEquals(3000L, result.storeWaitMs)
    }

    @Test
    fun ignoresMissingObservationPeriod() {

        val engine = RouteTelemetryProEngine()

        engine.observe(
            "ARRIVED_STORE", false, 1000L
        )

        val result = engine.observe(
            "ARRIVED_STORE", false, 60000L
        )

        assertEquals(0L, result.storeWaitMs)
    }

    @Test
    fun separatesReceiptTimeFromStoreWait() {

        val engine = RouteTelemetryProEngine()

        engine.observe(
            "ARRIVED_STORE", false, 1000L
        )

        engine.observe(
            "RECEIPT_SCAN", false, 2000L
        )

        val result = engine.observe(
            "RECEIPT_SCAN", false, 5000L
        )

        assertEquals(0L, result.storeWaitMs)
        assertEquals(3000L, result.receiptMs)
    }

    @Test
    fun ignoresAmbiguousObservation() {

        val engine = RouteTelemetryProEngine()

        val result = engine.observe(
            "ARRIVED_STORE", true, 1000L
        )

        assertEquals(
            RouteObservedPhase.UNKNOWN,
            result.phase
        )
    }

    @Test
    fun calculatesGrossRate() {

        val result = requireNotNull(
            RouteEconomicsProCalculator.calculate(
                25.10, 7.1, 33.0
            )
        )

        assertEquals(
            3.5352,
            result.grossPerMile,
            0.001
        )
    }

    @Test
    fun calculatesReturnScenario() {

        val result = requireNotNull(
            RouteEconomicsProCalculator.calculate(
                25.10, 7.1, 33.0, 7.1, 33.0
            )
        )

        assertEquals(14.2, result.totalMiles, 0.001)
        assertEquals(66.0, result.totalMinutes, 0.001)
        assertEquals(22.818, result.grossPerHour, 0.001)
    }

    @Test
    fun rejectsInvalidDistance() {

        assertNull(
            RouteEconomicsProCalculator.calculate(
                25.10, 0.0, 33.0
            )
        )
    }

    @Test
    fun calculatesNetWithExplicitCost() {

        val result = requireNotNull(
            RouteEconomicsProCalculator.calculate(
                payout = 20.0,
                miles = 10.0,
                minutes = 30.0,
                costPerMile = 0.25
            )
        )

        assertEquals(
            17.50,
            result.estimatedNet ?: -1.0,
            0.001
        )
    }
}
