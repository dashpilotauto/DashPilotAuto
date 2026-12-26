package com.dashpilotauto.app

import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.DriverAnalyticsProEngine
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class DriverAnalyticsProEngineTest {

    private val now = Instant.parse(
        "2026-12-21T23:00:00Z"
    ).toEpochMilli()

    private val zone = ZoneId.of("America/Chicago")

    private fun record(
        id: Long,
        payment: Double = 12.0,
        miles: Double = 4.0,
        accepted: Boolean = true,
        merchant: String = "Panda Express",
        timestamp: Long = now - 1000L
    ) = OrderHistoryRecord(
        id = id,
        timestampMs = timestamp,
        merchant = merchant,
        address = "",
        payout = payment,
        miles = miles,
        minutes = 20,
        accepted = accepted,
        reason = ""
    )

    @Test
    fun calculatesAcceptedAndRejectedSeparately() {
        val result = DriverAnalyticsProEngine.calculate(
            listOf(
                record(1),
                record(2, payment = 8.0, accepted = false)
            ),
            now,
            zone
        )

        assertEquals(1, result.accepted)
        assertEquals(1, result.rejected)
        assertEquals(12.0, result.gross!!, 0.001)
        assertEquals(8.0, result.rejectedValue!!, 0.001)
        assertEquals(50.0, result.acceptanceRate!!, 0.001)
    }

    @Test
    fun excludesOldAndFutureRecords() {
        val result = DriverAnalyticsProEngine.calculate(
            listOf(
                record(1),
                record(2, timestamp = now - 8L * 86400000L),
                record(3, timestamp = now + 10000L)
            ),
            now,
            zone
        )

        assertEquals(7, result.days.size)
        assertEquals(1, result.accepted)
    }

    @Test
    fun calculatesWeightedStoreRate() {
        val result = DriverAnalyticsProEngine.calculate(
            listOf(
                record(1, payment = 10.0, miles = 2.0),
                record(
                    2,
                    payment = 10.0,
                    miles = 8.0,
                    merchant = " panda express "
                )
            ),
            now,
            zone
        )

        assertEquals(1, result.stores.size)
        assertEquals(
            2.0,
            result.stores.first().dollarsPerMile,
            0.001
        )
    }

    @Test
    fun incompletePaymentsRemainUnknown() {
        val result = DriverAnalyticsProEngine.calculate(
            listOf(record(1, payment = Double.NaN)),
            now,
            zone
        )

        assertNull(result.gross)
        assertNull(result.averagePayment)
        assertNull(result.dollarsPerMile)
    }

    @Test
    fun duplicatedIdsAreCountedOnce() {
        val result = DriverAnalyticsProEngine.calculate(
            listOf(record(1), record(1)),
            now,
            zone
        )

        assertEquals(1, result.accepted)
    }

    @Test
    fun emptyHistoryDoesNotInventActivity() {
        val result = DriverAnalyticsProEngine.calculate(
            emptyList(),
            now,
            zone
        )

        assertNull(result.acceptanceRate)
        assertNull(result.busiestSlot)
        assertTrue(result.stores.isEmpty())
    }

    @Test
    fun timeSlotUsesLocalTime() {
        val result = DriverAnalyticsProEngine.calculate(
            listOf(record(1, timestamp = now)),
            now,
            zone
        )

        assertEquals(
            "5 PM - 9 PM",
            result.busiestSlot?.label
        )
    }
}
