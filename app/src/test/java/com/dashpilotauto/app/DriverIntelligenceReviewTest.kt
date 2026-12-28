package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class DriverIntelligenceReviewTest {
    @Test fun supportedPackagesAreExplicit() {
        assertEquals(DeliveryPlatform.UBER, DeliveryPlatform.fromPackage("com.ubercab.driver"))
        assertNull(DeliveryPlatform.fromPackage("com.ubercab.driver.fake"))
    }
    @Test fun duplicateAndAmbiguousAmounts() {
        val p = DeliveryPlatform.UBER
        assertTrue(MultiPlatformOfferReview.inspect(p, listOf("Accept", "$12.50", "4 mi", "20 min", "$12.50")).complete)
        assertFalse(MultiPlatformOfferReview.inspect(p, listOf("Accept", "$12.50", "$20", "4 mi", "20 min")).complete)
        assertFalse(MultiPlatformOfferReview.inspect(p, listOf("Accepted", "$12.50", "4 mi", "20 min")).complete)
    }
    @Test fun flexHoursButMissingDistance() {
        val r = MultiPlatformOfferReview.inspect(DeliveryPlatform.FLEX, listOf("Reserve", "$60", "2.5 hours"))
        assertEquals(150, r.metrics.estimatedMinutes)
        assertFalse(r.complete)
    }
    @Test fun shopCategories() {
        val r = MultiPlatformOfferReview.inspect(DeliveryPlatform.INSTACART,
            listOf("Accept batch", "$30", "5 mi", "40 min", "30 items", "case of water"))
        assertEquals("heavy", r.difficulty)
        assertEquals(1.0, r.payoutPerItem!!, 0.001)
    }
    @Test fun marginalOffer() {
        val m = MarginalOfferReview.assess(20.0, 5.0, 30, 5.0, 1.0, 15)!!
        assertEquals(40.0, m.originalPerHour, 0.001)
        assertEquals(20.0, m.incrementalPerHour, 0.001)
        assertTrue(m.combinedPerHour < m.originalPerHour)
        assertNull(MarginalOfferReview.assess(20.0, 5.0, 30, 5.0, -1.0, 15))
    }
    @Test fun returnsAndTolls() {
        val r = JourneyReviewEngine.assess(20.0, 5.0, 20, 5.0, 10, 2.0)!!
        assertEquals(4.0, r.grossPerMile!!, 0.001)
        assertEquals(1.8, r.adjustedPerMile!!, 0.001)
        assertEquals(36.0, r.adjustedPerHour!!, 0.001)
        assertNull(JourneyReviewEngine.assess(20.0, 5.0, 20, -1.0, 10, 2.0))
        assertNull(JourneyReviewEngine.assess(20.0, 5.0, 20, Double.NaN, 10, 2.0))
        assertEquals(-5.0, JourneyReviewEngine.assess(5.0, 2.0, 10, 0.0, 0, 10.0)!!.netAfterTolls!!, 0.001)
    }
}
