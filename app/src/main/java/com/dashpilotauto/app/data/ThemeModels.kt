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
        subtitle = "Oscuro limpio, azul eléctrico y tarjetas de alta legibilidad",
        background = Color(0xFF070B14),
        cardSurface = Color(0xFF111827),
        elevatedSurface = Color(0xFF1E293B),
        borderColor = Color(0xFF263349),
        primaryAccent = Color(0xFF2563EB),
        secondaryAccent = Color(0xFF22C55E),
        textPrimary = Color.White,
        textSecondary = Color(0xFF9CA3AF)
    ),
    COBALT_GLASS_HUD(
        title = "Cobalt Glass HUD",
        subtitle = "Azul marino profundo con bordes cobalto y estilo HUD",
        background = Color(0xFF050D1E),
        cardSurface = Color(0xFF0C1A36),
        elevatedSurface = Color(0xFF152A52),
        borderColor = Color(0xFF3B82F6),
        primaryAccent = Color(0xFF3B82F6),
        secondaryAccent = Color(0xFF38BDF8),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF93C5FD)
    ),
    CARBON_AMBER_PRO(
        title = "Carbon Amber Pro",
        subtitle = "Carbón mate con acentos ámbar dorado y esmeralda",
        background = Color(0xFF0A0A0C),
        cardSurface = Color(0xFF151519),
        elevatedSurface = Color(0xFF222127),
        borderColor = Color(0xFFD97706),
        primaryAccent = Color(0xFFF59E0B),
        secondaryAccent = Color(0xFF10B981),
        textPrimary = Color(0xFFFAFAFA),
        textSecondary = Color(0xFFD4D4D8)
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
