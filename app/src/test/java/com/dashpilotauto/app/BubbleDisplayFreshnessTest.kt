package com.dashpilotauto.app

import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class BubbleDisplayFreshnessTest {

    private val offer = BubbleLiveOfferState(
        hasOffer = true,
        phase = "ANTES",
        payout = 14.50,
        miles = 4.0,
        minutes = 20,
        capturedAtMs = 100_000L
    )

    @Test
    fun verifiedRejectHoldPreservesMetricsOnlyUntilDeadline() {
        val waiting = offer.copy(phase = "ANTES_CAPA_2", verdict = "RECHAZO_REAL_PENDIENTE",
            realRejectUntilMs = 160_000L)
        assertFalse(BubbleDisplayFreshness.evaluate(waiting, 150_000L, 10).hideMetrics)
        assertFalse(waiting.isStale(150_000L, 10_000L))
        assertTrue(BubbleDisplayFreshness.evaluate(waiting, 160_000L, 180).hideMetrics)
        assertTrue(waiting.isStale(160_000L, 180_000L))
    }

    @Test
    fun recentOfferRemainsVisible() {

        val result = BubbleDisplayFreshness.evaluate(
            offer,
            nowMs = 110_000L
        )

        assertEquals(
            BubbleReadingStage.RECENT,
            result.stage
        )

        assertEquals(10L, result.ageSeconds!!)
        assertFalse(result.hideMetrics)
    }

    @Test
    fun offerBecomesStaleAtLimit() {

        val result = BubbleDisplayFreshness.evaluate(
            offer,
            nowMs = 145_000L,
            ttlSeconds = 45
        )

        assertEquals(
            BubbleReadingStage.STALE,
            result.stage
        )

        assertTrue(result.hideMetrics)
    }

    @Test
    fun missingTimestampRequiresReview() {

        val result = BubbleDisplayFreshness.evaluate(
            offer.copy(capturedAtMs = 0L),
            nowMs = 110_000L
        )

        assertEquals(
            BubbleReadingStage.UNTIMED,
            result.stage
        )

        assertTrue(result.hideMetrics)
    }

    @Test
    fun futureTimestampIsNotTrusted() {

        val result = BubbleDisplayFreshness.evaluate(
            offer,
            nowMs = 90_000L
        )

        assertEquals(
            BubbleReadingStage.UNTIMED,
            result.stage
        )
    }

    @Test
    fun processedOfferIsMarkedAsResult() {

        val result = BubbleDisplayFreshness.evaluate(
            offer.copy(phase = "DESPUES"),
            nowMs = 500_000L
        )

        assertEquals(
            BubbleReadingStage.RESULT,
            result.stage
        )

        assertFalse(result.hideMetrics)
    }

    @Test
    fun navigationIsNotTreatedAsPendingOffer() {

        val result = BubbleDisplayFreshness.evaluate(
            offer.copy(
                phase = "INDICACIONES_TIENDA"
            ),
            nowMs = 500_000L
        )

        assertEquals(
            BubbleReadingStage.ROUTE,
            result.stage
        )
    }

    @Test
    fun inactiveOfferIsIdle() {

        val result = BubbleDisplayFreshness.evaluate(
            offer.copy(hasOffer = false),
            nowMs = 500_000L
        )

        assertEquals(
            BubbleReadingStage.IDLE,
            result.stage
        )
    }
}
