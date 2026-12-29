package com.dashpilotauto.app

import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.ui.OnboardingUxManager222
import com.dashpilotauto.app.ui.PermissionsSnapshot222
import com.dashpilotauto.app.ui.TitleFxStyle222
import com.dashpilotauto.app.ui.VipStoreTheme222
import com.dashpilotauto.app.ui.VisualDesignPrefs222
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class DesignOnboarding222Test {

    @Test
    fun normalizesOnboardingConfigAndVersionRetrigger() {
        val parsed = OnboardingUxManager222.normalizeConfig(
            enabled = true,
            tourVersion = 3,
            welcomeTitleEs = "Hola Driver",
            welcomeTitleEn = "Hello Driver",
            rawBadges = mapOf("wallet" to "TOP", "PERMISSIONS" to "OBLIGATORIO")
        )
        assertTrue(parsed.enabled)
        assertEquals(3, parsed.tourVersion)
        assertEquals("Hola Driver", parsed.welcomeTitleEs)
        assertEquals("TOP", parsed.tabBadges["WALLET"])
        assertEquals(5, parsed.steps.size)
        assertTrue(OnboardingUxManager222.shouldAutoShow(2, parsed))
        assertFalse(OnboardingUxManager222.shouldAutoShow(3, parsed))
        assertFalse(OnboardingUxManager222.shouldAutoShow(0, parsed.copy(enabled = false)))
    }

    @Test
    fun resolvesVipStoreThemePaletteAndTitleEffects() {
        val std = VisualDesignPrefs222.resolvePalette(AppThemeStyle.OBSIDIAN_TELEMETRY)
        assertNull(std.vipTheme)

        val vip = VisualDesignPrefs222.resolvePalette(AppThemeStyle.OBSIDIAN_TELEMETRY, equippedStoreThemeKey = "theme_solar_gold")
        assertEquals(VipStoreTheme222.SOLAR_GOLD, vip.vipTheme)
        assertFalse(vip.isLight)

        assertEquals(TitleFxStyle222.SOLAR_SHIMMER_VIP, TitleFxStyle222.fromId("fx_shimmer_gold"))
        assertEquals(TitleFxStyle222.SHIMMER_METALLIC, TitleFxStyle222.fromId("unknown_id"))
    }

    @Test
    fun resolvesRequiredPermissionBadgesAndLocales() {
        val missing = PermissionsSnapshot222(overlayOk = true, accessibilityOk = false, batteryOk = true)
        assertFalse(missing.allOk)
        assertEquals(1, missing.missingCount)
        assertEquals("OBLIGATORIO", OnboardingUxManager222.badgeForPage("PERMISSIONS", missing))

        val ready = PermissionsSnapshot222(overlayOk = true, accessibilityOk = true, batteryOk = true)
        assertTrue(ready.allOk)
        assertEquals("LISTO", OnboardingUxManager222.badgeForPage("PERMISSIONS", ready))

        assertNotNull(VisualDesignPrefs222.resolveSemanticBadge("OBLIGATORIO"))
        assertNotNull(VisualDesignPrefs222.resolveSemanticBadge("ESENCIAL"))
        assertTrue(OnboardingUxManager222.isEnglish(Locale.US))
        assertFalse(OnboardingUxManager222.isEnglish(Locale("es", "MX")))
    }
}
