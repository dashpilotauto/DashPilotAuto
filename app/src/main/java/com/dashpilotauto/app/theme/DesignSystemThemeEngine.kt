package com.dashpilotauto.app.theme

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AppDesignSystem(val displayName: String, val subtitle: String) {
    IOS_27_LIQUID_GLASS(
        displayName = "iOS 27 • Liquid Glass",
        subtitle = "Transparencias, refracción luminosa, profundidad 3D y bordes especulares"
    ),
    ANDROID_MATERIAL_EXPRESSIVE(
        displayName = "Android • Material 3 Expressive",
        subtitle = "Paleta dinámica orgánica Material You, formas píldora y tipografía expresiva"
    ),
    SAMSUNG_ONE_UI_9(
        displayName = "Samsung • One UI 9.0",
        subtitle = "Cabecera ergonómica amplia, tarjetas modulares 26dp y bloques 2x2"
    )
}

data class ResolvedDesignTokens(
    val system: AppDesignSystem,
    val dark: Boolean,
    val screenBackground: Color,
    val headerBrush: Brush,
    val headerTextColor: Color,
    val cardBackground: Color,
    val cardBrush: Brush,
    val cardBorder: BorderStroke?,
    val cardShape: Shape,
    val buttonShape: Shape,
    val pillShape: Shape,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val acceptGreen: Color,
    val rejectRed: Color,
    val titleColor: Color,
    val bodyColor: Color,
    val fontFamily: FontFamily,
    val titleWeight: FontWeight,
    val cardElevation: Dp
)

object DesignSystemThemeEngine {
    private const val PREFS_NAME = "dashpilot_design_system_v047"
    private const val KEY_DESIGN = "selected_design_system"
    private const val KEY_GLASS_INTENSITY = "ios27_glass_intensity"

    private val _selectedSystem = MutableStateFlow(AppDesignSystem.SAMSUNG_ONE_UI_9)
    val selectedSystem: StateFlow<AppDesignSystem> = _selectedSystem

    // 0.0f = Ultra Clear, 1.0f = Fully Tinted (iOS 27)
    private val _liquidGlassTint = MutableStateFlow(0.45f)
    val liquidGlassTint: StateFlow<Float> = _liquidGlassTint

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DESIGN, AppDesignSystem.SAMSUNG_ONE_UI_9.name)
        _selectedSystem.value = runCatching {
            AppDesignSystem.valueOf(raw ?: AppDesignSystem.SAMSUNG_ONE_UI_9.name)
        }.getOrDefault(AppDesignSystem.SAMSUNG_ONE_UI_9)
        _liquidGlassTint.value = prefs.getFloat(KEY_GLASS_INTENSITY, 0.45f).coerceIn(0.10f, 0.95f)
    }

    fun selectSystem(context: Context, system: AppDesignSystem) {
        _selectedSystem.value = system
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DESIGN, system.name)
            .apply()
    }

    fun setLiquidGlassTint(context: Context, intensity: Float) {
        val clamped = intensity.coerceIn(0.10f, 0.95f)
        _liquidGlassTint.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_GLASS_INTENSITY, clamped)
            .apply()
    }

    @Composable
    fun rememberTokens(): ResolvedDesignTokens {
        val system by selectedSystem.collectAsState()
        val glassTint by liquidGlassTint.collectAsState()
        val dark = isSystemInDarkTheme()

        return when (system) {
            AppDesignSystem.IOS_27_LIQUID_GLASS -> {
                val baseAlpha = (0.38f + glassTint * 0.56f).coerceIn(0.35f, 0.96f)
                val c1 = if (dark) Color(0xFF2A3142).copy(alpha = baseAlpha) else Color.White.copy(alpha = baseAlpha)
                val c2 = if (dark) Color(0xFF171B26).copy(alpha = baseAlpha) else Color(0xFFEAF2FF).copy(alpha = baseAlpha)
                ResolvedDesignTokens(
                    system = system,
                    dark = dark,
                    screenBackground = if (dark) Color(0xFF0A0D14) else Color(0xFFE9F0FA),
                    headerBrush = Brush.linearGradient(
                        listOf(Color(0xFF0A84FF).copy(alpha = 0.88f), Color(0xFF5E5CE6).copy(alpha = 0.86f))
                    ),
                    headerTextColor = Color.White,
                    cardBackground = c1,
                    cardBrush = Brush.verticalGradient(listOf(c1, c2)),
                    cardBorder = BorderStroke(
                        1.2.dp,
                        if (dark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.85f)
                    ),
                    cardShape = RoundedCornerShape(999.dp),
                    buttonShape = RoundedCornerShape(999.dp),
                    pillShape = CircleShape,
                    primaryAccent = Color(0xFF0A84FF),
                    secondaryAccent = Color(0xFF5E5CE6),
                    acceptGreen = Color(0xFF30D158),
                    rejectRed = Color(0xFFFF453A),
                    titleColor = if (dark) Color.White else Color(0xFF0F172A),
                    bodyColor = if (dark) Color(0xFFCBD5E1) else Color(0xFF334155),
                    fontFamily = FontFamily.SansSerif,
                    titleWeight = FontWeight.SemiBold,
                    cardElevation = 10.dp
                )
            }

            AppDesignSystem.ANDROID_MATERIAL_EXPRESSIVE -> {
                val bg = if (dark) Color(0xFF111418) else Color(0xFFF3F6FC)
                val surf = if (dark) Color(0xFF1D222B) else Color(0xFFFFFFFF)
                ResolvedDesignTokens(
                    system = system,
                    dark = dark,
                    screenBackground = bg,
                    headerBrush = Brush.horizontalGradient(
                        listOf(Color(0xFF1A73E8), Color(0xFF00897B))
                    ),
                    headerTextColor = Color.White,
                    cardBackground = surf,
                    cardBrush = Brush.verticalGradient(listOf(surf, surf)),
                    cardBorder = BorderStroke(
                        1.dp,
                        if (dark) Color(0xFF334155) else Color(0xFFD0E1FD)
                    ),
                    cardShape = RoundedCornerShape(999.dp),
                    buttonShape = CircleShape,
                    pillShape = CircleShape,
                    primaryAccent = Color(0xFF1A73E8),
                    secondaryAccent = Color(0xFF00897B),
                    acceptGreen = Color(0xFF1E8E3E),
                    rejectRed = Color(0xFFD93025),
                    titleColor = if (dark) Color(0xFFE2E8F0) else Color(0xE61C1C1E),
                    bodyColor = if (dark) Color(0xFF94A3B8) else Color(0xFF475569),
                    fontFamily = FontFamily.SansSerif,
                    titleWeight = FontWeight.ExtraBold,
                    cardElevation = 3.dp
                )
            }

            AppDesignSystem.SAMSUNG_ONE_UI_9 -> {
                val bg = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
                val surf = if (dark) Color(0xFF17171A) else Color(0xFFFFFFFF)
                ResolvedDesignTokens(
                    system = system,
                    dark = dark,
                    screenBackground = bg,
                    headerBrush = Brush.horizontalGradient(
                        listOf(Color(0xFFC8102E), Color(0xFFE63946))
                    ),
                    headerTextColor = Color.White,
                    cardBackground = surf,
                    cardBrush = Brush.verticalGradient(listOf(surf, surf)),
                    cardBorder = BorderStroke(
                        0.8.dp,
                        if (dark) Color(0xFF2C2C32) else Color(0xFFE5E5EA)
                    ),
                    cardShape = RoundedCornerShape(999.dp),
                    buttonShape = RoundedCornerShape(999.dp),
                    pillShape = RoundedCornerShape(999.dp),
                    primaryAccent = Color(0xFF0381FE),
                    secondaryAccent = Color(0xFFC8102E),
                    acceptGreen = Color(0xFF28CD41),
                    rejectRed = Color(0xFFFF3B30),
                    titleColor = if (dark) Color.White else Color(0xFF000000),
                    bodyColor = if (dark) Color(0xFFA1A1AA) else Color(0xFF52525B),
                    fontFamily = FontFamily.Default,
                    titleWeight = FontWeight.Bold,
                    cardElevation = 2.dp
                )
            }
        }
    }
}
