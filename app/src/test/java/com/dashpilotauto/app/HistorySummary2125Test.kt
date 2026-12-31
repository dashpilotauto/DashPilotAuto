package com.dashpilotauto.app

import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.CommandCenterSummaryEngine
import com.dashpilotauto.app.engine.HistoryPeriod
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class HistorySummary2125Test {
    private val zone = ZoneId.of("America/Chicago")
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12) =
        ZonedDateTime.of(year, month, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()
    private fun order(id: Long, time: Long, amount: Double, accepted: Boolean = true) =
        OrderHistoryRecord(id, time, "Tienda", "", amount, 2.0, 10, accepted, "")
    @Test fun todayExcludesYesterdayAndFuture() {
        val now = at(2026, 12, 31)
        val records = listOf(order(1, at(2026,12,30), 50.0), order(2, at(2026,12,31,8), 8.5),
            order(3, at(2026,12,31,9), 6.5, false), order(4, at(2026,12,31,13), 90.0))
        val s = CommandCenterSummaryEngine.calculate(records, now, zone)
        assertEquals(1, s.acceptedCount); assertEquals(1, s.rejectedCount)
        assertEquals(8.5, s.acceptedPayout, 0.001); assertEquals(6.5, s.rejectedPayout, 0.001)
    }
    @Test fun mondayStartsWeekEvenOnSunday() {
        val sunday = at(2026, 12, 27)
        val records = listOf(order(1, at(2026,12,20), 99.0), order(2, at(2026,12,21), 5.0),
            order(3, at(2026,12,27,8), 7.0), order(4, at(2026,12,28), 20.0))
        val s = CommandCenterSummaryEngine.calculate(records, sunday, zone, HistoryPeriod.WEEK)
        assertEquals(2,s.acceptedCount); assertEquals(12.0,s.acceptedPayout,0.001)
    }
    @Test fun localMidnightAndDst() {
        val records = listOf(order(1,at(2026,3,7,23),10.0),order(2,at(2026,3,8,0),15.0))
        assertEquals(15.0,CommandCenterSummaryEngine.calculate(records,at(2026,3,8),zone).acceptedPayout,0.001)
        assertEquals(0,CommandCenterSummaryEngine.calculate(records,at(2026,3,9,0),zone).acceptedCount)
    }
    @Test fun invalidAmountsDoNotPoisonTotals() {
        val now = at(2026,12,31)
        val records = listOf(order(1, now, Double.NaN), order(2,now,-5.0),order(3,now,12.5))
        val s = CommandCenterSummaryEngine.calculate(records, now, zone)
        assertEquals(3,s.acceptedCount); assertEquals(1,s.acceptedKnownPayoutCount)
        assertEquals(12.5,s.acceptedPayout,0.001); assertEquals(12.5,CommandCenterSummaryEngine.sumPayout(records),0.001)
    }
}
