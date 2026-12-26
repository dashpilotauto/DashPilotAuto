package com.dashpilotauto.app

import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.CommandCenterSummaryEngine
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class CommandCenterSummaryEngineTest {

    private val zone = ZoneId.of("UTC")

    private val now =
        Instant.parse(
            "2026-12-21T18:00:00Z"
        ).toEpochMilli()

    private fun record(
        timestamp: String,
        payout: Double,
        miles: Double,
        minutes: Int,
        accepted: Boolean = true
    ): OrderHistoryRecord {

        val time =
            Instant.parse(timestamp).toEpochMilli()

        return OrderHistoryRecord(
            id = time,
            timestampMs = time,
            merchant = "Comercio de prueba",
            address = "",
            payout = payout,
            miles = miles,
            minutes = minutes,
            accepted = accepted,
            reason = "Test"
        )
    }

    @Test
    fun onlyCurrentDayIsIncluded() {

        val records = listOf(

            record(
                "2026-12-20T12:00:00Z",
                30.0, 10.0, 30
            ),

            record(
                "2026-12-21T12:00:00Z",
                15.0, 5.0, 20
            ),

            record(
                "2026-12-21T20:00:00Z",
                25.0, 5.0, 20
            )
        )

        val result =
            CommandCenterSummaryEngine.calculate(
                records,
                now,
                zone
            )

        assertEquals(1, result.acceptedCount)

        assertEquals(
            15.0,
            result.acceptedPayout,
            0.001
        )
    }

    @Test
    fun rejectedOffersAreSeparate() {

        val records = listOf(

            record(
                "2026-12-21T12:00:00Z",
                15.0, 5.0, 20
            ),

            record(
                "2026-12-21T13:00:00Z",
                6.0, 8.0, 25,
                accepted = false
            )
        )

        val result =
            CommandCenterSummaryEngine.calculate(
                records,
                now,
                zone
            )

        assertEquals(1, result.acceptedCount)
        assertEquals(1, result.rejectedCount)

        assertEquals(
            15.0,
            result.acceptedPayout,
            0.001
        )

        assertEquals(
            6.0,
            result.rejectedPayout,
            0.001
        )
    }

    @Test
    fun incompleteMetricsDoNotInflateRate() {

        val records = listOf(

            record(
                "2026-12-21T12:00:00Z",
                15.0, 5.0, 30
            ),

            record(
                "2026-12-21T13:00:00Z",
                20.0, 0.0, 0
            )
        )

        val result =
            CommandCenterSummaryEngine.calculate(
                records,
                now,
                zone
            )

        assertEquals(
            35.0,
            result.acceptedPayout,
            0.001
        )

        assertEquals(
            3.0,
            result.dollarsPerMile!!,
            0.001
        )

        assertEquals(
            30.0,
            result.estimatedDollarsPerHour!!,
            0.001
        )

        assertEquals(
            1,
            result.mileageCoverageCount
        )
    }

    @Test
    fun emptyHistoryDoesNotInventRates() {

        val result =
            CommandCenterSummaryEngine.calculate(
                emptyList(),
                now,
                zone
            )

        assertEquals(0, result.acceptedCount)

        assertNull(result.dollarsPerMile)

        assertNull(
            result.estimatedDollarsPerHour
        )
    }

    @Test
    fun dailyGoalProgressIsCorrect() {

        val records = listOf(

            record(
                "2026-12-21T12:00:00Z",
                100.0, 20.0, 60
            )
        )

        val result =
            CommandCenterSummaryEngine.calculate(
                records,
                now,
                zone
            )

        assertEquals(
            0.5f,
            result.goalProgress(200.0),
            0.001f
        )

        assertEquals(
            100.0,
            result.remainingGoal(200.0)!!,
            0.001
        )
    }
}
