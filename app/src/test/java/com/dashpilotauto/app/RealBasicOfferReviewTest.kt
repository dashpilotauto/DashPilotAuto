package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealBasicOfferReviewTest {
    private val offer = RealOfferReadOnly(12.0, 6.0, 30)
    @Test fun incompleteInputDoesNotPass() {
        assertEquals(RealBasicReviewState.INCOMPLETE,
            RealBasicOfferReviewEngine.review(null, BasicFilterSnapshot()).state)
        assertEquals(RealBasicReviewState.INCOMPLETE,
            RealBasicOfferReviewEngine.review(offer.copy(miles = 0.0), BasicFilterSnapshot()).state)
        assertEquals(RealBasicReviewState.INCOMPLETE,
            RealBasicOfferReviewEngine.review(offer.copy(payout = Double.NaN), BasicFilterSnapshot()).state)
    }
    @Test fun equalLimitsPassAllFive() {
        val review = RealBasicOfferReviewEngine.review(offer, BasicFilterSnapshot(12.0, 2.0, 6.0, 30, 5.0))
        assertEquals(RealBasicReviewState.WITHIN_BASIC, review.state)
        assertEquals(5, review.checked)
        assertTrue(review.failed.isEmpty())
    }
    @Test fun eachBasicFailureIsReported() {
        val review = RealBasicOfferReviewEngine.review(offer, BasicFilterSnapshot(13.0, 2.5, 5.0, 29, 4.5))
        assertEquals(RealBasicReviewState.OUTSIDE_BASIC, review.state)
        assertEquals(5, review.failed.size)
    }
    @Test fun noFiltersIsNotApproval() {
        assertEquals(RealBasicReviewState.NO_FILTERS,
            RealBasicOfferReviewEngine.review(offer, BasicFilterSnapshot()).state)
    }
    @Test fun malformedFilterDoesNotPass() {
        assertEquals(RealBasicReviewState.INCOMPLETE,
            RealBasicOfferReviewEngine.review(offer, BasicFilterSnapshot(minimumPayout = Double.NaN)).state)
    }
    @Test fun captureOfferWithCountdown() {
        val controls = listOf(SmartChatControl(text = "Aceptar 0:40", clickable = true),
            SmartChatControl(text = "Rechazar", clickable = true))
        assertEquals("OFFER", RealScreenProbeEngine.inspect(controls, true, false).stage)
        assertEquals("UNKNOWN", RealScreenProbeEngine.inspect(controls, false, false).stage)
    }
    @Test fun countdownTextAloneIsNotAnOfferButton() {
        val controls = listOf(SmartChatControl(text = "Aceptar 0:40", clickable = false),
            SmartChatControl(text = "Rechazar", clickable = true))
        assertNotEquals("OFFER", RealScreenProbeEngine.inspect(controls, true, false).stage)
    }
}
