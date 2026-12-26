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
    val textSecondary: Color,
    val cardCornerDp: Int = 18,
    val borderWidthDp: Float = 1.4f,
    val switchStyle: String = "ONE_UI"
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
        textSecondary = Color(0xFFFDE68A),
        cardCornerDp = 16,
        borderWidthDp = 1.6f,
        switchStyle = "ONE_UI"
    ),
    NEON_CYBER_TACTICAL(
        title = "Neon Cyber Tactical",
        subtitle = "Esquinas tácticas rectas, borde neón cian e interruptores cuadrados",
        background = Color(0xFF05070D),
        cardSurface = Color(0xFF0B1020),
        elevatedSurface = Color(0xFF131C33),
        borderColor = Color(0xFF00FFCC),
        primaryAccent = Color(0xFF00E5FF),
        secondaryAccent = Color(0xFF00FFCC),
        textPrimary = Color(0xFFE0F2FE),
        textSecondary = Color(0xFF67E8F9),
        cardCornerDp = 10,
        borderWidthDp = 2.0f,
        switchStyle = "CYBER_TACTICAL"
    ),
    IOS_PLATINUM_LIGHT(
        title = "iOS Platinum Light",
        subtitle = "Modo claro minimalista, curvas amplias e interruptores estilo iOS",
        background = Color(0xFFF1F5F9),
        cardSurface = Color(0xFFFFFFFF),
        elevatedSurface = Color(0xFFE2E8F0),
        borderColor = Color(0xFFCBD5E1),
        primaryAccent = Color(0xFF007AFF),
        secondaryAccent = Color(0xFF34C759),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        cardCornerDp = 24,
        borderWidthDp = 1.0f,
        switchStyle = "IOS_PLATINUM"
    ),
    STEALTH_OLED_PURE(
        title = "Stealth OLED Puro",
        subtitle = "Negro real #000000 para AMOLED, máximo ahorro y bordes neón",
        background = Color(0xFF000000),
        cardSurface = Color(0xFF07090E),
        elevatedSurface = Color(0xFF101520),
        borderColor = Color(0xFF00E5FF),
        primaryAccent = Color(0xFF00E5FF),
        secondaryAccent = Color(0xFF22C55E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF94A3B8),
        cardCornerDp = 16,
        borderWidthDp = 1.5f,
        switchStyle = "CYBER_TACTICAL"
    ),
    LIQUID_GLASS_PRO(
        title = "Liquid Glass Pro",
        subtitle = "Cristal espacial translúcido, azul zafiro y curvas suaves",
        background = Color(0xFF080D1A),
        cardSurface = Color(0xFF131D36),
        elevatedSurface = Color(0xFF1C2B4D),
        borderColor = Color(0xFF60A5FA),
        primaryAccent = Color(0xFF3B82F6),
        secondaryAccent = Color(0xFFA78BFA),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFBFDBFE),
        cardCornerDp = 24,
        borderWidthDp = 1.3f,
        switchStyle = "IOS_PLATINUM"
    ),
    HYPER_RACING_HUD(
        title = "Hyper Racing HUD",
        subtitle = "Tablero deportivo de alto contraste en rojo turbo y oro ámbar",
        background = Color(0xFF0A0506),
        cardSurface = Color(0xFF170B0E),
        elevatedSurface = Color(0xFF261217),
        borderColor = Color(0xFFEF4444),
        primaryAccent = Color(0xFFDC2626),
        secondaryAccent = Color(0xFFFACC15),
        textPrimary = Color(0xFFFFF5F5),
        textSecondary = Color(0xFFFCA5A5),
        cardCornerDp = 12,
        borderWidthDp = 1.8f,
        switchStyle = "CYBER_TACTICAL"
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
