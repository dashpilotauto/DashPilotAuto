package com.dashpilotauto.app.theme

import androidx.compose.ui.graphics.Color

enum class ProThemePreset(val id: String, val displayName: String) {
    AMOLED("amoled", "AMOLED Negro Puro"),
    CARBON("carbon", "Carbon Táctico"),
    DAYLIGHT("daylight", "Daylight Sol Directo"),
    GLASS("glass", "Glass Neón")
}

data class ProThemePalette(
    val preset: ProThemePreset,
    val background: Color,
    val surface: Color,
    val cardBorder: Color,
    val accent: Color,
    val positive: Color,
    val negative: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val isDark: Boolean
)

object ThemePresetsPro {

    fun getPalette(preset: ProThemePreset): ProThemePalette = when (preset) {
        ProThemePreset.AMOLED -> ProThemePalette(
            preset = preset,
            background = Color(0xFF000000),
            surface = Color(0xFF0A0A0E),
            cardBorder = Color(0xFF1F2937),
            accent = Color(0xFF00E5A3),
            positive = Color(0xFF10B981),
            negative = Color(0xFFEF4444),
            textPrimary = Color(0xFFF9FAFB),
            textSecondary = Color(0xFF9CA3AF),
            isDark = true
        )
        ProThemePreset.CARBON -> ProThemePalette(
            preset = preset,
            background = Color(0xFF111317),
            surface = Color(0xFF1B1F26),
            cardBorder = Color(0xFF333B48),
            accent = Color(0xFFFF8C00),
            positive = Color(0xFF22C55E),
            negative = Color(0xFFF43F5E),
            textPrimary = Color(0xFFF3F4F6),
            textSecondary = Color(0xFF9CA3AF),
            isDark = true
        )
        ProThemePreset.DAYLIGHT -> ProThemePalette(
            preset = preset,
            background = Color(0xFFF4F6F9),
            surface = Color(0xFFFFFFFF),
            cardBorder = Color(0xFFCBD5E1),
            accent = Color(0xFF0284C7),
            positive = Color(0xFF15803D),
            negative = Color(0xFFDC2626),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            isDark = false
        )
        ProThemePreset.GLASS -> ProThemePalette(
            preset = preset,
            background = Color(0xFF07111F),
            surface = Color(0xCC0F1E36),
            cardBorder = Color(0x6638BDF8),
            accent = Color(0xFF38BDF8),
            positive = Color(0xFF34D399),
            negative = Color(0xFFFB7185),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            isDark = true
        )
    }

    fun fromId(id: String?): ProThemePreset =
        ProThemePreset.values().firstOrNull { it.id.equals(id, ignoreCase = true) }
            ?: ProThemePreset.AMOLED

    fun allPalettes(): List<ProThemePalette> =
        ProThemePreset.values().map { getPalette(it) }
}
