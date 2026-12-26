package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class FilterPriorityTest {

    private fun offer(
        payout: Double = 30.0,
        miles: Double = 10.0,
        minutes: Int = 30
    ) = ParsedOffer(
        fingerprint = "priority_test",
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

    @Test
    fun highValueCannotOverrideMaximumDistance() {

        val result = FilterEngine.evaluateOffer(
            offer = offer(),
            profile = FilterProfile(
                id = "p1",
                name = "Test",
                maxMiles = 5.0
            ),
            toggles = IndependentFeatureToggles(
                highValueOrderRescueEnabled = true,
                instantUnicornEnabled = true
            )
        )

        assertEquals(
            DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
            result.decision
        )

        assertTrue(result.reason.contains("Rango millas"))
    }

    @Test
    fun reportsMultipleFailedFinancialRules() {

        val result = FilterEngine.evaluateOffer(
            offer = offer(
                payout = 5.50,
                miles = 5.0,
                minutes = 40
            ),

            profile = FilterProfile(
                id = "p2",
                name = "Test",
                maxMiles = 4.0,
                maxMinutes = 30
            )
        )

        assertTrue(result.reason.contains("Pago mínimo"))
        assertTrue(result.reason.contains("Rango millas"))
        assertTrue(result.reason.contains("Rango minutos"))
        assertTrue(result.reason.contains("Pago por milla"))
        assertTrue(result.reason.contains("Pago por hora"))
    }

    @Test
    fun highValueCannotOverrideBlockedMerchant() {

        val result = FilterEngine.evaluateOffer(
            offer = offer(),
            profile = FilterProfile(
                id = "p3",
                name = "Test",
                blockedMerchantsOrZones = "Test Store"
            ),
            toggles = IndependentFeatureToggles(
                merchantZoneFilterEnabled = true,
                highValueOrderRescueEnabled = true
            )
        )

        assertEquals(
            DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
            result.decision
        )
    }

    @Test
    fun homeReturnDoesNotOverrideRequiredZone() {

        val result = FilterEngine.evaluateOffer(
            offer = offer(),
            profile = FilterProfile(
                id = "p4",
                name = "Test",
                safeHomeZoneKeyword = "Plano"
            ),
            toggles = IndependentFeatureToggles(
                safeHomeZoneEnabled = true,
                homeReturnRescueEnabled = true
            )
        )

        assertEquals(
            DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
            result.decision
        )
    }

    @Test
    fun estimatedTipCannotOverrideMinimumPayment() {

        val result = FilterEngine.evaluateOffer(
            offer = offer(
                payout = 9.0,
                miles = 4.0,
                minutes = 20
            ),
            profile = FilterProfile(
                id = "p5",
                name = "Test",
                minPayoutDollars = 15.0
            ),
            toggles = IndependentFeatureToggles(
                hiddenTipDetectorEnabled = true
            ),
            historicalTipBoostByMerchant = mapOf(
                "test store" to 3.0
            )
        )

        assertEquals(
            DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
            result.decision
        )
    }

    @Test
    fun highValueOfferStillQualifiesWhenRulesPass() {

        val result = FilterEngine.evaluateOffer(
            offer = offer(),
            profile = FilterProfile(
                id = "p6",
                name = "Test"
            )
        )

        assertEquals(
            DecisionAction.AUTO_ACCEPT,
            result.decision
        )
    }
}