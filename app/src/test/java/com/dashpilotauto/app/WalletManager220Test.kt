package com.dashpilotauto.app

import com.dashpilotauto.app.billing.WalletMath220
import com.dashpilotauto.app.billing.WalletPolicyInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletManager220Test {

    @Test
    fun formatsUsdCentsCleanly() {
        assertEquals("$0.00", WalletMath220.formatUsdCents(0))
        assertEquals("$25.00", WalletMath220.formatUsdCents(2500))
        assertEquals("-$4.99", WalletMath220.formatUsdCents(-499))
    }

    @Test
    fun vipDiscountCapsAt15PercentAndMinimum50Cents() {
        assertEquals(0, WalletMath220.vipDiscountPct(0))
        assertEquals(9, WalletMath220.vipDiscountPct(3))
        assertEquals(15, WalletMath220.vipDiscountPct(5))
        assertEquals(15, WalletMath220.vipDiscountPct(99))
        assertEquals(850, WalletMath220.effectiveUsdPriceCents(1000, 5))
        assertEquals(50, WalletMath220.effectiveUsdPriceCents(55, 5))
    }

    @Test
    fun computesTopupBonusAndPinValidation() {
        val pol = WalletPolicyInfo(topupBonusPct = 10, topupTokensPerUsd = 10)
        val (promo, tok) = WalletMath220.computeTopupPreview(2500, pol)
        assertEquals(250, promo)
        assertEquals(250, tok)
        assertEquals(0 to 0, WalletMath220.computeTopupPreview(100, pol))

        assertTrue(WalletMath220.isValidWalletPin("2580"))
        assertTrue(WalletMath220.isValidWalletPin("123456"))
        assertFalse(WalletMath220.isValidWalletPin("123"))
        assertFalse(WalletMath220.isValidWalletPin("12ab"))
    }
}
