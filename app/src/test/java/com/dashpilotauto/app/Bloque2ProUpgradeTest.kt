package com.dashpilotauto.app

import com.dashpilotauto.app.bloque1.Bloque2BridgeRegistry
import com.dashpilotauto.app.bloque2.*
import org.junit.Assert.*
import org.junit.Test

class Bloque2ProUpgradeTest {

    @Test
    fun moduleG_proratedUpgradeHybridPaymentPauseAndCoupons() {
        val quote = MembershipCommerceProEngine.quoteProratedUpgrade(449, 720, 360.0, 1099)
        assertEquals(225, quote.creditCents)
        assertEquals(874, quote.finalPayableCents)

        val split = MembershipCommerceProEngine.computeHybridPayment(totalCents = 500, availableWalletCents = 200, availableTokens = 150)
        assertEquals(200, split.walletUsedCents)
        assertEquals(150, split.tokensUsed)
        assertEquals(150, split.stripeRemainderCents)

        val paused = MembershipCommerceProEngine.pauseLicense(LicensePauseState(), 3_600_000L).getOrThrow()
        assertTrue(paused.isPaused)
        assertEquals(1, paused.pausesUsedThisMonth)

        val autoPass = MembershipCommerceProEngine.selectAutoActivatePass(
            isShiftActive = true,
            licenseExpired = true,
            vaultPasses = listOf(StoredPassItem("p1", "24h", 24), StoredPassItem("p2", "12h", 12))
        )
        assertEquals("p2", autoPass?.id)

        val cpn = MembershipCommerceProEngine.evaluateCoupon(
            SmartCouponRule("FINDE20", CouponKind.PERCENT_OFF, 20, weekendOnly = true),
            subtotalCents = 500, isNewUser = false, isWeekend = true
        )
        assertTrue(cpn.valid)
        assertEquals(400, cpn.finalCents)
    }

    @Test
    fun moduleH_autoRewardsStreakMissionsAndBridgeActivation() {
        RewardsPerformanceEngine.resetForTests()
        assertTrue(Bloque2BridgeRegistry.current.isAvailable)

        val r1 = RewardsPerformanceEngine.evaluateOrderAccepted(
            AcceptedOrderRewardInput("ord-1", payout = 22.0, miles = 5.0, estimatedMinutes = 25, actualMinutes = 14),
            nowMs = 10_000L
        )
        assertFalse(r1.duplicateIgnored)
        assertTrue(r1.totalXp >= 80)
        assertTrue(r1.diamondsEarned >= 10)

        // Anti-duplicado por ID de orden
        val dup = RewardsPerformanceEngine.evaluateOrderAccepted(
            AcceptedOrderRewardInput("ord-1", payout = 22.0, miles = 5.0, estimatedMinutes = 25),
            nowMs = 11_000L
        )
        assertTrue(dup.duplicateIgnored)
        assertEquals(0, dup.totalXp)

        // Completar misión Big Ticket con segunda orden de $16
        RewardsPerformanceEngine.evaluateOrderAccepted(
            AcceptedOrderRewardInput("ord-2", payout = 16.0, miles = 4.0, estimatedMinutes = 14),
            nowMs = 12_000L
        )
        assertTrue(RewardsPerformanceEngine.claimMission("m_big"))
        assertFalse(RewardsPerformanceEngine.claimMission("m_big"))
    }

    @Test
    fun moduleI_communityReportsPrivateClanRadarAndPlatformHealth() {
        val reports = listOf(
            CommunityMapReport("1", CommunityAlertType.HEAVY_TRAFFIC, 32.9, -96.8, "I-75", 1000L, 5000L),
            CommunityMapReport("2", CommunityAlertType.HOT_ZONE, 32.9, -96.8, "Plano", 1000L, 2000L)
        )
        assertEquals(1, CommunitySocialProEngine.activeCommunityReports(reports, nowMs = 3000L).size)

        val radar = CommunitySocialProEngine.buildPrivateClanRadar(listOf(32.91 to -96.81, 32.92 to -96.82))
        assertEquals(1, radar.size)
        assertEquals(2, radar.first().activeMembers)

        assertEquals(PlatformServiceStatus.OUTAGE, CommunitySocialProEngine.classifyPlatformHealth(12))
        val share = CommunitySocialProEngine.buildShareableShiftSummaryText(150.0, 25.0, 10, "Oro")
        assertTrue(share.contains("$150.00"))
    }
}
