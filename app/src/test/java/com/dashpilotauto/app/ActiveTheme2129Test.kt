package com.dashpilotauto.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.ThemeSource
import com.dashpilotauto.app.theme.ProThemePreset
import com.dashpilotauto.app.ui.VipStoreTheme222
import com.dashpilotauto.app.ui.VisualDesignPrefs222
import org.junit.Assert.*
import org.junit.Test

class ActiveTheme2129Test {
    private val base = AppThemeStyle.IOS_PLATINUM_LIGHT
    private fun active(source: ThemeSource, preset: ProThemePreset = ProThemePreset.AMOLED, local: String = "", equipped: String = "") =
        AppThemeStyle.effective(base, source, preset, local, equipped)

    @Test fun everyProPresetChangesTheWholePalette() = ProThemePreset.entries.forEach {
        val t = active(ThemeSource.PRO, it, equipped = "theme_solar_gold")
        assertEquals(it, t.proPreset)
        assertEquals(it == ProThemePreset.DAYLIGHT, t.isLight)
        assertEquals(t.background, VisualDesignPrefs222.resolvePalette(t, t.vipStoreKey).background)
    }
    @Test fun vipThemeReachesPagesAndShell() = VipStoreTheme222.entries.forEach {
        val t = active(ThemeSource.VIP_OR_BASE, equipped = it.storeItemKey)
        assertEquals(it.cardSurface, t.cardSurface)
        assertEquals(it, VisualDesignPrefs222.resolvePalette(t, t.vipStoreKey).vipTheme)
    }
    @Test fun choosingABasePaletteLeavesAnEquippedVipTheme() =
        assertEquals(base, active(ThemeSource.BASE, local = "theme_cyber_cobalt", equipped = "theme_solar_gold"))
    @Test fun noVipKeepsBase() = assertEquals(base, active(ThemeSource.VIP_OR_BASE, equipped = "desconocido"))

    private fun ratio(a: Color, b: Color): Float {
        val x = a.compositeOver(b).luminance(); val y = b.luminance()
        return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
    }
    @Test fun textIsReadableInEveryTheme() = AppThemeStyle.entries.forEach { t ->
        listOf(t.background, t.cardSurface, t.elevatedSurface).forEach { surface ->
            assertTrue("${t.name} primary ${ratio(t.textPrimary, surface)}", ratio(t.textPrimary, surface) >= 4.5f)
            assertTrue("${t.name} secondary ${ratio(t.textSecondary, surface)}", ratio(t.textSecondary, surface) >= 4.5f)
        }
    }
}
