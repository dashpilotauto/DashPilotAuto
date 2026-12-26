package com.dashpilotauto.app

import com.dashpilotauto.app.engine.PreferenceDecodeCache
import com.dashpilotauto.app.engine.VisualRefreshPolicy
import org.junit.Assert.*
import org.junit.Test

class PerformancePolicyTest {
    @Test fun collapsedWaitsOnlyForExpiry() {
        assertEquals(44000L, VisualRefreshPolicy.nextOfferRefresh(2000L, 1000L, 45, false)!!)
    }

    @Test fun expandedKeepsAgeFresh() {
        assertEquals(1000L, VisualRefreshPolicy.nextOfferRefresh(2000L, 1000L, 45, true)!!)
        assertEquals(1L, VisualRefreshPolicy.nextOfferRefresh(45999L, 1000L, 45, true)!!)
    }

    @Test fun invalidOrExpiredDoesNotSchedule() {
        assertNull(VisualRefreshPolicy.nextOfferRefresh(46000L, 1000L, 45, false))
        assertNull(VisualRefreshPolicy.nextOfferRefresh(999L, 1000L, 45, true))
        assertNull(VisualRefreshPolicy.nextOfferRefresh(1000L, 0L, 45, false))
        assertNull(VisualRefreshPolicy.remainingUntilExpiry(1000L, 500L, 0L))
    }

    @Test fun expiryRespectsOriginalTtlClamp() {
        assertEquals(10000L, VisualRefreshPolicy.nextOfferRefresh(1000L, 1000L, 1, false)!!)
        assertEquals(180000L, VisualRefreshPolicy.nextOfferRefresh(1000L, 1000L, 999, false)!!)
    }

    @Test fun cacheUsesSameDecodedObjectUntilStorageChanges() {
        val cache = PreferenceDecodeCache<List<String>>()
        var reads = 0
        fun load(raw: String?): List<String> = cache.read(raw) {
            reads++
            listOf(it ?: "default")
        }
        val old = load("saved")
        assertSame(old, load("saved"))
        assertEquals(1, reads)
        assertEquals(listOf("edited"), load("edited"))
        assertEquals(2, reads)
        assertEquals(listOf("default"), load(null))
        assertSame(load(null), load(null))
        assertEquals(3, reads)
        assertEquals(listOf("saved"), load("saved"))
        assertEquals(4, reads)
    }

    @Test fun failedDecodeCanRetry() {
        val cache = PreferenceDecodeCache<String>()
        try {
            cache.read("new") { throw IllegalArgumentException("invalid") }
            fail("expected exception")
        } catch (_: IllegalArgumentException) {}
        assertEquals("recovered", cache.read("new") { "recovered" })
    }
}
