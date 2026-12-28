package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class DriverReview211Test {
    @Test fun incompleteAndDuplicateOffersExcluded() {
        val a = ReviewOffer(1, "dd", "A", 10.0, 4.0, 20, true, null)
        val r = DriverReview211.review(listOf(a, a, a.copy(id = 2, miles = 0.0),
            a.copy(id = 3, payout = 3.0), a.copy(platform = "other", tip = 0.0)),
            ReviewThresholds(5.0, 1.5, 20.0, 10.0))!!
        assertEquals(4, r.count)
        assertEquals(1, r.missing)
        assertEquals(2, r.passing)
        assertEquals(20.0, r.passingPayout, 0.001)
        assertEquals(1, r.knownTips)
    }
    @Test fun invalidNumbersAndFuel() {
        assertNull(DriverReview211.review(emptyList(), ReviewThresholds(Double.NaN, 1.0, 1.0, 5.0)))
        assertNull(DriverReview211.fuel(10.0, 0.0, 3.0))
        assertEquals(3.0, DriverReview211.fuel(30.0, 30.0, 3.0)!!, 0.001)
        assertEquals(1205L, DriverReview211.units("12,05")!!)
        assertNull(DriverReview211.units("0"))
        assertNull(DriverReview211.units("1.001"))
        assertFalse(DriverReview211.date("2026-02-30"))
    }
    @Test fun ledgerDoesNotCountMilesAsMoney() {
        val row = LedgerRow("a", "2026-12-28", LedgerKind.INCOME, LedgerPlatform.DOORDASH, 2000)
        val rows = listOf(row, row.copy(id = "b", kind = LedgerKind.FUEL, units = 500),
            row.copy(id = "c", kind = LedgerKind.BUSINESS_MILES, units = 1200))
        val totals = DriverLedger211.totals(rows)
        assertEquals(1500L, totals.net)
        assertEquals(1200L, totals.miles)
        assertTrue(DriverLedger211.csv(rows).contains("BUSINESS_MILES,DOORDASH,mi,12.00"))
    }
}
