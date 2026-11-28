package com.dashpilotauto.app

import com.dashpilotauto.app.engine.ArProjection
import com.dashpilotauto.app.engine.DecisionAction
import com.dashpilotauto.app.engine.FilterEngine
import com.dashpilotauto.app.engine.FilterProfile
import com.dashpilotauto.app.engine.GeoGateManager
import com.dashpilotauto.app.engine.IndependentFeatureToggles
import com.dashpilotauto.app.engine.OfferLeg
import com.dashpilotauto.app.engine.ParsedOffer
import com.dashpilotauto.app.engine.ScreenContextClassifier
import com.dashpilotauto.app.engine.ScreenContextType
import com.dashpilotauto.app.engine.StorePickupScreenDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashPilotEngineTest {

    @Test
    fun pickupScreenDetectsCustomerAndItems() {
        val texts = listOf(
            "Para llevar antes de 9:29 p.m.",
            "Llegaste a tiempo",
            "Orden para",
            "Anna M",
            "5 artículos",
            "1× Dole Lemonade",
            "Bebida",
            "Comenzar retiro"
        )
        val ctx = StorePickupScreenDetector.detect(texts)
        assertNotNull(ctx)
        assertEquals("Anna M", ctx?.customerName)
        val msg = StorePickupScreenDetector.buildEmotionalArrivalMessage("Hola {nombre}, bendiciones.", ctx!!.customerName)
        assertTrue(msg.contains("Anna M"))
        assertTrue(msg.contains("bendiciones"))
    }

    @Test
    fun screenContextClassifierSeparatesPickupFromOffer() {
        val pickupAnalysis = ScreenContextClassifier.analyze(
            listOf("Orden para", "Anna M", "5 artículos", "Bebida", "Comenzar retiro")
        )
        assertEquals(ScreenContextType.STORE_PICKUP, pickupAnalysis.contextType)
        assertTrue(pickupAnalysis.hasDrinkOrMissingItemsWarning)
    }

    @Test
    fun filterEngineRespectsDisabledMinPayoutAndArShield() {
        val offer = ParsedOffer(
            fingerprint = "test_1",
            totalPayout = 4.50,
            totalMiles = 2.0,
            estimatedMinutes = 10,
            isStacked = false,
            legs = listOf(OfferLeg("Subway", 4.50, 2.0, 10, false)),
            hasApartmentOrBuilding = false,
            rawTexts = listOf("$4.50", "2.0 mi", "10 min"),
            merchantName = "Subway",
            estimatedBasePay = 2.00
        )
        val profile = FilterProfile(id = "p1", name = "Test", minPayoutEnabled = false, minDollarsPerMile = 1.50)
        val res = FilterEngine.evaluateOffer(offer, profile, IndependentFeatureToggles())
        assertEquals(DecisionAction.AUTO_ACCEPT, res.decision)

        val proj = ArProjection(currentPercent = 30, projectedAfterDeclinePercent = 29, rawText = "30% -> 29%")
        val arRes = FilterEngine.evaluateDeclineArGate(
            projection = proj,
            profile = FilterProfile(id = "p2", name = "AR", arFloorPercent = 25, arTargetLevelPercent = 30),
            originalReason = "Baja ratio",
            toggles = IndependentFeatureToggles(arStreakShieldEnabled = true)
        )
        assertEquals(DecisionAction.HOLD_PROTECTED_AR, arRes.decision)
    }

    @Test
    fun geoGateRadiusDetectsNearbyGateWithin150m() {
        val d = GeoGateManager.distanceMeters(33.0198, -96.6989, 33.0205, -96.6989)
        assertTrue(d < 150.0)
    }
}
