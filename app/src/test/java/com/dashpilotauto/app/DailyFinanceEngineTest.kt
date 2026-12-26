package com.dashpilotauto.app

import com.dashpilotauto.app.engine.DailyCostMode
import com.dashpilotauto.app.engine.DailyFinanceEngine
import org.junit.Assert.*
import org.junit.Test

class DailyFinanceEngineTest {

    private fun evaluate(
        mode: DailyCostMode,
        gross: Double = 100.0,
        manual: Double? = 20.0,
        journal: Double? = 20.0,
        rate: Double? = 0.50,
        coverage: Int = 2,
        knownPayout: Int = 2
    ) = DailyFinanceEngine.calculate(
        acceptedPayout = gross,
        acceptedCount = 2,
        knownPayoutCount = knownPayout,
        miles = 50.0,
        mileageCoverageCount = coverage,
        mode = mode,
        manualExpenses = manual,
        journalExpenses = journal,
        costPerMile = rate
    )

    @Test
    fun manualDoesNotDoubleCount() {
        val result = evaluate(DailyCostMode.MANUAL)
        assertEquals(20.0, result.appliedCost!!, 0.001)
        assertEquals(80.0, result.estimatedNet!!, 0.001)
    }

    @Test
    fun journalDoesNotDoubleCount() {
        val result = evaluate(DailyCostMode.JOURNAL)
        assertEquals(80.0, result.estimatedNet!!, 0.001)
    }

    @Test
    fun distanceUsesOnlyMileageCost() {
        val result = evaluate(DailyCostMode.DISTANCE)
        assertEquals(25.0, result.appliedCost!!, 0.001)
        assertEquals(75.0, result.estimatedNet!!, 0.001)
    }

    @Test
    fun lossesAreNotHidden() {
        val result = evaluate(
            DailyCostMode.MANUAL,
            gross = 10.0
        )

        assertEquals(-10.0, result.estimatedNet!!, 0.001)
        assertEquals(-100.0, result.marginPercent!!, 0.001)
    }

    @Test
    fun missingMileageDoesNotInventCost() {
        assertNull(evaluate(
            DailyCostMode.DISTANCE,
            coverage = 1
        ).estimatedNet)
    }

    @Test
    fun unknownRateDoesNotInventCost() {
        assertNull(evaluate(
            DailyCostMode.DISTANCE,
            rate = null
        ).estimatedNet)
    }

    @Test
    fun unknownPaymentIsNotZero() {
        assertNull(evaluate(
            DailyCostMode.MANUAL,
            knownPayout = 1
        ).estimatedNet)
    }

    @Test
    fun unconfiguredModeHasNoNet() {
        assertNull(evaluate(
            DailyCostMode.UNCONFIGURED
        ).estimatedNet)
    }

    @Test
    fun invalidExpenseIsRejected() {
        assertNull(evaluate(
            DailyCostMode.MANUAL,
            manual = Double.NaN
        ).estimatedNet)
    }
}
