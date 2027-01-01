package com.dashpilotauto.app.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.dashpilotauto.app.theme.ProThemePalette
import com.dashpilotauto.app.theme.ProThemePreset
import com.dashpilotauto.app.theme.ThemePresetsPro
import com.dashpilotauto.app.ui.VipStoreTheme222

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
    val switchStyle: String = "ONE_UI",
    /** Preajuste PRO o tema VIP del que procede; los temas derivados no salen en la lista de paletas base. */
    val proPreset: ProThemePreset? = null,
    val vipStoreKey: String = ""
) {
    OBSIDIAN_TELEMETRY(
        title = "Obsidian Telemetry",
        subtitle = "Obsidiana profundo, azul eléctrico y tarjetas pizarra",
        background = Color(0xFF050810),
        cardSurface = Color(0xFF0E1525),
        elevatedSurface = Color(0xFF18243A),
        borderColor = Color(0xFF334B72),
        primaryAccent = Color(0xFF3B82F6),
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
    ),
    PRO_AMOLED(
        title = "AMOLED Negro Puro",
        subtitle = "Tema PRO",
        pro = ThemePresetsPro.getPalette(ProThemePreset.AMOLED),
        elevatedSurface = Color(0xFF161A22),
        cardCornerDp = 14,
        borderWidthDp = 1.2f,
        switchStyle = "CYBER_TACTICAL"
    ),
    PRO_CARBON(
        title = "Carbon Táctico",
        subtitle = "Tema PRO",
        pro = ThemePresetsPro.getPalette(ProThemePreset.CARBON),
        elevatedSurface = Color(0xFF272D37),
        cardCornerDp = 14,
        borderWidthDp = 1.4f,
        switchStyle = "ONE_UI"
    ),
    PRO_DAYLIGHT(
        title = "Daylight Sol Directo",
        subtitle = "Tema PRO",
        pro = ThemePresetsPro.getPalette(ProThemePreset.DAYLIGHT),
        elevatedSurface = Color(0xFFE2E8F0),
        cardCornerDp = 18,
        borderWidthDp = 1.2f,
        switchStyle = "ONE_UI"
    ),
    PRO_GLASS(
        title = "Glass Neón",
        subtitle = "Tema PRO",
        pro = ThemePresetsPro.getPalette(ProThemePreset.GLASS),
        elevatedSurface = Color(0xFF1A3050),
        cardCornerDp = 22,
        borderWidthDp = 1.3f,
        switchStyle = "IOS_PLATINUM"
    ),
    VIP_SOLAR_GOLD(VipStoreTheme222.SOLAR_GOLD),
    VIP_CYBER_COBALT(VipStoreTheme222.CYBER_COBALT);

    constructor(title: String, subtitle: String, pro: ProThemePalette, elevatedSurface: Color,
                cardCornerDp: Int, borderWidthDp: Float, switchStyle: String) : this(
        title, subtitle, pro.background, pro.surface.copy(alpha = 1f), elevatedSurface, pro.cardBorder.copy(alpha = 1f),
        pro.accent, pro.positive, pro.textPrimary, pro.textSecondary, cardCornerDp, borderWidthDp, switchStyle,
        proPreset = pro.preset)

    constructor(vip: VipStoreTheme222) : this(
        vip.title, vip.subtitle, vip.background, vip.cardSurface, vip.elevatedSurface, vip.borderColor,
        vip.primaryAccent, vip.secondaryAccent, vip.textPrimary, vip.textSecondary, 18, 1.5f, "ONE_UI",
        vipStoreKey = vip.storeItemKey)

    val isBase: Boolean get() = proPreset == null && vipStoreKey.isEmpty()
    val isLight: Boolean get() = background.luminance() > 0.5f

    companion object {
        /** Único punto que decide el tema visible: manda la última elección del conductor. */
        fun effective(base: AppThemeStyle, source: ThemeSource, preset: ProThemePreset,
                      localVipKey: String, equippedVipKey: String): AppThemeStyle = when (source) {
            ThemeSource.BASE -> base
            ThemeSource.PRO -> entries.first { it.proPreset == preset }
            ThemeSource.VIP_OR_BASE -> VipStoreTheme222.fromStoreKey(localVipKey.ifBlank { equippedVipKey })
                ?.let { vip -> entries.firstOrNull { it.vipStoreKey == vip.storeItemKey } } ?: base
        }

        fun fromName(name: String?): AppThemeStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OBSIDIAN_TELEMETRY
    }
}

/** VIP_OR_BASE: tema VIP aplicado o equipado y, si no hay, la paleta base. */
enum class ThemeSource { VIP_OR_BASE, BASE, PRO }

enum class BubbleExpandEffect(val title: String, val description: String) {
    RIGHT_BANNER("Banner hacia la derecha", "Despliega lateralmente a la derecha como banner"),
    EXPAND_DOWN("Despliegue hacia abajo", "Abre el panel de lectura y mensajes hacia abajo"),
    COMPACT_PANEL("Panel compacto directo", "Muestra una tarjeta compacta junto a la burbuja");

    companion object {
        fun fromName(name: String?): BubbleExpandEffect =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: RIGHT_BANNER
    }
}
