package com.dashpilotauto.app

import com.dashpilotauto.app.engine.DecisionAction
import com.dashpilotauto.app.engine.FilterEngine
import com.dashpilotauto.app.engine.FilterProfile
import com.dashpilotauto.app.engine.IndependentFeatureToggles
import com.dashpilotauto.app.engine.ParsedOffer
import org.junit.Assert.*
import org.junit.Test

class FilterEngineCoreTest {

    private fun sampleOffer(
        payout: Double? = 12.0,
        miles: Double? = 5.0,
        minutes: Int? = 20
    ): ParsedOffer {

        return ParsedOffer(
            fingerprint = "test_core_offer",
            totalPayout = payout,
            totalMiles = miles,
            estimatedMinutes = minutes,
            isStacked = false,
            legs = emptyList(),
            hasApartmentOrBuilding = false,
            rawTexts = emptyList(),
            merchantName = "Test Store",
            addressLine = "",
            stopsCount = 1
        )
    }

    @Test
    fun missingTimeRequiresManualReview() {

        val result = FilterEngine.evaluateOffer(
            offer = sampleOffer(
                payout = 30.0,
                miles = 5.0,
                minutes = null
            ),
            profile = FilterProfile(
                id = "test_1",
                name = "Test"
            )
        )

        assertEquals(
            DecisionAction.MANUAL_REVIEW,
            result.decision
        )
    }

    @Test
    fun missingDistanceRequiresManualReview() {

        val result = FilterEngine.evaluateOffer(
            offer = sampleOffer(miles = null),
            profile = FilterProfile(
                id = "test_2",
                name = "Test"
            )
        )

        assertEquals(
            DecisionAction.MANUAL_REVIEW,
            result.decision
        )
    }

    @Test
    fun validOfferMeetsBasicFilters() {

        val result = FilterEngine.evaluateOffer(
            offer = sampleOffer(),
            profile = FilterProfile(
                id = "test_3",
                name = "Test"
            ),
            toggles = IndependentFeatureToggles(
                deadheadReturnEngineEnabled = false
            )
        )

        assertEquals(
            DecisionAction.AUTO_ACCEPT,
            result.decision
        )
    }

    @Test
    fun additionalMilesAffectProfitability() {

        val result = FilterEngine.evaluateOffer(
            offer = sampleOffer(),

            profile = FilterProfile(
                id = "test_4",
                name = "Test",
                minDollarsPerMile = 1.85,
                deadheadPenaltyFactor = 0.50
            ),

            toggles = IndependentFeatureToggles(
                deadheadReturnEngineEnabled = true
            )
        )

        assertEquals(
            DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
            result.decision
        )
    }

    @Test
    fun additionalWaitingTimeAffectsHourlyProfitability() {

        val result = FilterEngine.evaluateOffer(
            offer = sampleOffer(),

            profile = FilterProfile(
                id = "test_5",
                name = "Test",
                minDollarsPerHour = 30.0,
                slowMerchantsList = "Test Store",
                slowMerchantExtraMinutes = 10
            ),

            toggles = IndependentFeatureToggles(
                merchantWaitPenaltyEnabled = true
            )
        )

        assertEquals(
            DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
            result.decision
        )
    }
}