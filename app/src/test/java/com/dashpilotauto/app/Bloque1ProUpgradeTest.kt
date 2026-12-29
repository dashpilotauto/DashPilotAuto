package com.dashpilotauto.app

import com.dashpilotauto.app.bloque1.*
import org.junit.Assert.*
import org.junit.Test

class Bloque1ProUpgradeTest {

    @Test
    fun moduleA_heatmapBackToHomeAndRoutePreview() {
        val obs = listOf(
            GeoObservation(32.95, -96.82, "DoorDash", 18.0, 4.0, 20, waitMinutes = 3, netProfit = 15.0),
            GeoObservation(32.951, -96.821, "DoorDash", 22.0, 5.0, 25, waitMinutes = 4, netProfit = 18.0)
        )
        val zones = MapsGeoIntelligenceProEngine.buildHeatmapZones(obs)
        assertEquals(1, zones.size)
        assertEquals(ZoneHeatTier.HOT, zones.first().tier)
        assertEquals(DataReliability.LOW, zones.first().reliability)

        val home = BackToHomeConfig(enabled = true, homeLat = 33.02, homeLng = -96.70, radiusMiles = 5.0)
        val eval = MapsGeoIntelligenceProEngine.evaluateBackToHome(home, 32.80, -96.80, 32.99, -96.72)
        assertTrue(eval.movesCloserToHome)
        assertTrue(eval.withinTargetRadius)

        val preview = MapsGeoIntelligenceProEngine.evaluateRoutePreview(15.0, shownMiles = 4.0, apiMiles = 5.0, apiMinutes = 15)
        assertEquals(DistanceSource.CONFIRMED_API, preview.distanceSource)
        assertEquals(1.0, preview.milesDiscrepancy, 0.01)
        assertTrue(preview.projectedNetProfit > 10.0)
    }

    @Test
    fun moduleB_autoclickAnimationSuspensionAndNightMode() {
        AdaptiveVisualEnginePro.suspendAnimationsForAutoclick(windowMs = 500L, nowMs = 1000L)
        assertFalse(AdaptiveVisualEnginePro.shouldRenderAnimations(nowMs = 1200L))
        assertTrue(AdaptiveVisualEnginePro.shouldRenderAnimations(nowMs = 1600L))
        assertFalse(AdaptiveVisualEnginePro.shouldRenderAnimations(nowMs = 2000L, batterySaverOn = true))
        assertTrue(AdaptiveVisualEnginePro.isAdaptiveNightActive(hourOfDay = 22))
        assertFalse(AdaptiveVisualEnginePro.isAdaptiveNightActive(hourOfDay = 13))
    }

    @Test
    fun moduleC_voiceCommandsDeduplicationAndBriefing() {
        VoiceHandsFreeProEngine.resetDeduplication()
        assertEquals(HandsFreeCommand.ACCEPT, VoiceHandsFreeProEngine.parseCommand("Aceptar", nowMs = 1000L))
        assertNull(VoiceHandsFreeProEngine.parseCommand("Aceptar", nowMs = 1500L))
        assertEquals(HandsFreeCommand.HOW_AM_I_DOING, VoiceHandsFreeProEngine.parseCommand("¿Cómo voy?", nowMs = 3000L))

        val summary = VoiceHandsFreeProEngine.buildSpokenShiftSummary(
            ShiftSpokenSnapshot(120.0, 95.0, 30.0, 2.4, 50.0, 10, 200.0)
        )
        assertTrue(summary.contains("120.00"))
        assertTrue(VoiceHandsFreeProEngine.shouldSpeakContextualAlert("drinks_1", nowMs = 1000L))
        assertFalse(VoiceHandsFreeProEngine.shouldSpeakContextualAlert("drinks_1", nowMs = 5000L))
    }

    @Test
    fun moduleD_mileageDedupReceiptOcrNetFinanceAndMaintenance() {
        val trips = listOf(
            MileageTripRecord("1", "DoorDash", 10.0, TripClass.BUSINESS, 1000L, 2000L),
            MileageTripRecord("2", "Uber Eats", 10.0, TripClass.BUSINESS, 1500L, 2500L)
        )
        assertEquals(15.0, DriverFinanceVehicleProEngine.deduplicateBusinessMiles(trips), 0.05)

        val receipt = DriverFinanceVehicleProEngine.parseReceiptOcrText("SHELL STATION\n01/15/2026\nTAX $2.10\nTOTAL $34.50")
        assertEquals("SHELL STATION", receipt.merchant)
        assertEquals(34.50, receipt.amount, 0.01)

        val fin = DriverFinanceVehicleProEngine.calculateNetFinance(
            NetFinanceInput(grossEarnings = 200.0, businessMiles = 80.0, activeHours = 6.0, ordersCount = 15)
        )
        assertTrue(fin.netProfitRealEstimated > 100.0)
        assertEquals(56.0, fin.standardMileageDeduction, 0.01)

        val alerts = DriverFinanceVehicleProEngine.maintenanceAlerts(
            VehicleProfile("v1", "Corolla", 34.0, currentOdometerMiles = 15200.0, lastOilChangeOdometer = 10000.0)
        )
        assertTrue(alerts.any { it.contains("aceite", ignoreCase = true) })
    }

    @Test
    fun modulesEandF_scamShieldMultiAppPlannerAndProfiles() {
        val risk = SecurityAndMultiAppProEngine.assessOrderRiskSignals(
            shownMiles = 3.0, calculatedMiles = 5.5, stopsCount = 2, payout = 7.0, hourOfDay = 1, priorTipReductionsForCustomer = 1
        )
        assertEquals(RiskLevel.ELEVATED, risk.level)
        assertTrue(risk.factualSignals.size >= 3)

        val obs = listOf(
            GeoObservation(32.9, -96.8, "DoorDash", 30.0, 10.0, 60, netProfit = 24.0),
            GeoObservation(32.9, -96.8, "Spark Driver", 45.0, 12.0, 60, netProfit = 38.0)
        )
        val cmp = SecurityAndMultiAppProEngine.comparePlatforms(obs)
        assertEquals("Spark Driver", cmp.first().platform)

        val resolved = SecurityAndMultiAppProEngine.resolveSmartFilterProfiles(
            listOf(
                SmartFilterProfileRule("p1", "Base", priority = 1, minDollarsPerMile = 1.5),
                SmartFilterProfileRule("p2", "Peak", priority = 10, platform = "DoorDash", minDollarsPerMile = 2.2)
            ),
            activePlatform = "DoorDash"
        )
        assertEquals(2.2, resolved.minDollarsPerMile!!, 0.01)
        assertFalse(UnavailableBloque2RewardsBridge.isAvailable)
    }
}
