package com.dashpilotauto.app.data

import androidx.compose.ui.graphics.Color

enum class AppThemeStyle(
    val title: String,
    val subtitle: String,
    val background: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val borderColor: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color
) {
    OBSIDIAN_TELEMETRY(
        title = "Obsidian Telemetry",
        subtitle = "Obsidiana profundo, azul eléctrico y tarjetas pizarra",
        background = Color(0xFF060911),
        cardSurface = Color(0xFF101726),
        elevatedSurface = Color(0xFF1B263B),
        borderColor = Color(0xFF2D3E5E),
        primaryAccent = Color(0xFF2563EB),
        secondaryAccent = Color(0xFF22C55E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9CA3AF)
    ),
    COBALT_GLASS_HUD(
        title = "Cobalt Glass HUD",
        subtitle = "Azul cobalto intenso, bordes neón cian y paneles cristal",
        background = Color(0xFF030B1C),
        cardSurface = Color(0xFF0A1D42),
        elevatedSurface = Color(0xFF12306B),
        borderColor = Color(0xFF38BDF8),
        primaryAccent = Color(0xFF0284C7),
        secondaryAccent = Color(0xFF38BDF8),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFF7DD3FC)
    ),
    CARBON_AMBER_PRO(
        title = "Carbon Amber Pro",
        subtitle = "Carbón mate, oro ámbar y detalles verde esmeralda",
        background = Color(0xFF0C0A08),
        cardSurface = Color(0xFF1A1612),
        elevatedSurface = Color(0xFF29221B),
        borderColor = Color(0xFFF59E0B),
        primaryAccent = Color(0xFFD97706),
        secondaryAccent = Color(0xFF10B981),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A)
    );

    companion object {
        fun fromName(name: String?): AppThemeStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OBSIDIAN_TELEMETRY
    }
}

enum class BubbleExpandEffect(val title: String, val description: String) {
    RIGHT_BANNER("Banner hacia la derecha", "Despliega lateralmente a la derecha como banner"),
    EXPAND_DOWN("Despliegue hacia abajo", "Abre el panel de lectura y mensajes hacia abajo"),
    COMPACT_PANEL("Panel compacto directo", "Muestra una tarjeta compacta junto a la burbuja");

    companion object {
        fun fromName(name: String?): BubbleExpandEffect =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: RIGHT_BANNER
    }
}
