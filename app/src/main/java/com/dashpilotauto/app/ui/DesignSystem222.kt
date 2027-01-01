package com.dashpilotauto.app.ui

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.WalletManager220
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.ThemeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class TitleFxStyle222(
    val id: String,
    val title: String,
    val subtitle: String,
    val storeItemKey: String = ""
) {
    SHIMMER_METALLIC("shimmer_metallic", "Shimmer Metálico", "Barrido brillante continuo sobre el título"),
    NEON_PULSE("neon_pulse", "Pulso Neón", "Respiración luminosa suave y constante"),
    AURORA_FLOW("aurora_flow", "Degradado Fluido", "Flujo continuo con los colores del tema"),
    HUD_SCANNER("hud_scanner", "Escáner HUD", "Haz de luz táctico estilo tablero"),
    BORDER_GLOW("border_glow", "Cápsula Luminosa", "Marco brillante pulsante alrededor del título"),
    SOLAR_SHIMMER_VIP("fx_shimmer_gold", "Shimmer Oro VIP ✨", "Brillo oro metálico exclusivo de la Tienda Wallet", "fx_shimmer_gold"),
    STATIC_CLEAN("static_clean", "Fijo Sin Animación", "Máximo ahorro de batería y cero movimiento");

    companion object {
        fun fromId(id: String?): TitleFxStyle222 =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SHIMMER_METALLIC
    }
}

enum class VipStoreTheme222(
    val storeItemKey: String,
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
    SOLAR_GOLD(
        storeItemKey = "theme_solar_gold",
        title = "Solar Gold VIP",
        subtitle = "Obsidiana profunda con acentos oro metálico y HUD brillante",
        background = Color(0xFF0A0805),
        cardSurface = Color(0xFF17120B),
        elevatedSurface = Color(0xFF261E11),
        borderColor = Color(0xFFFACC15),
        primaryAccent = Color(0xFFF59E0B),
        secondaryAccent = Color(0xFFFDE047),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A)
    ),
    CYBER_COBALT(
        storeItemKey = "theme_cyber_cobalt",
        title = "Cyber Cobalt VIP",
        subtitle = "Cabina nocturna en azul cobalto intenso y neón eléctrico",
        background = Color(0xFF030816),
        cardSurface = Color(0xFF0B1633),
        elevatedSurface = Color(0xFF142552),
        borderColor = Color(0xFF38BDF8),
        primaryAccent = Color(0xFF0EA5E9),
        secondaryAccent = Color(0xFF22D3EE),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFF7DD3FC)
    );

    companion object {
        fun fromStoreKey(key: String?): VipStoreTheme222? =
            entries.firstOrNull { it.storeItemKey.equals(key, ignoreCase = true) }
    }
}

data class ResolvedVisualPalette222(
    val background: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val borderColor: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val cardCornerDp: Int,
    val borderWidthDp: Float,
    val isLight: Boolean,
    val vipTheme: VipStoreTheme222? = null
)

data class VisualDesignPrefsState222(
    val titleFx: TitleFxStyle222 = TitleFxStyle222.SHIMMER_METALLIC,
    val reduceMotion: Boolean = false,
    val localVipThemeKey: String = ""
)

data class SemanticBadgeSpec222(
    val label: String,
    val icon: ImageVector,
    val color: Color
)

/** Tema que deben pintar todas las pantallas y la burbuja. */
@Composable
fun rememberActiveTheme(): AppThemeStyle {
    val base by AppPrefs.themeStyleFlow.collectAsState()
    val source by AppPrefs.themeSourceFlow.collectAsState()
    val preset by AppPrefs.proThemePresetFlow.collectAsState()
    val design by VisualDesignPrefs222.state.collectAsState()
    val wallet by WalletManager220.state.collectAsState()
    return AppThemeStyle.effective(base, source, preset, design.localVipThemeKey, wallet.account.equippedTheme)
}

object VisualDesignPrefs222 {
    private const val PREFS = "dp_visual_design_222"
    private const val KEY_FX = "title_fx_id"
    private const val KEY_REDUCE = "reduce_motion"
    private const val KEY_VIP_THEME = "local_vip_theme_key"

    private val _state = MutableStateFlow(VisualDesignPrefsState222())
    val state: StateFlow<VisualDesignPrefsState222> = _state.asStateFlow()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = VisualDesignPrefsState222(
            titleFx = TitleFxStyle222.fromId(p.getString(KEY_FX, TitleFxStyle222.SHIMMER_METALLIC.id)),
            reduceMotion = p.getBoolean(KEY_REDUCE, false),
            localVipThemeKey = p.getString(KEY_VIP_THEME, "").orEmpty()
        )
    }

    fun setTitleFx(context: Context, fx: TitleFxStyle222) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_FX, fx.id).apply()
        _state.value = _state.value.copy(titleFx = fx)
    }

    fun setReduceMotion(context: Context, reduce: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_REDUCE, reduce).apply()
        _state.value = _state.value.copy(reduceMotion = reduce)
    }

    fun setLocalVipTheme(context: Context, storeKey: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_VIP_THEME, storeKey).apply()
        _state.value = _state.value.copy(localVipThemeKey = storeKey)
        AppPrefs.setThemeSource(context, ThemeSource.VIP_OR_BASE)
    }

    fun isBatterySaverActive(context: Context): Boolean = runCatching {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode == true
    }.getOrDefault(false)

    fun resolvePalette(
        base: AppThemeStyle,
        equippedStoreThemeKey: String = "",
        localVipThemeKey: String = ""
    ): ResolvedVisualPalette222 {
        val activeVipKey = localVipThemeKey.ifBlank { equippedStoreThemeKey }
        val vip = VipStoreTheme222.fromStoreKey(activeVipKey)
        return if (vip != null) {
            ResolvedVisualPalette222(
                background = vip.background,
                cardSurface = vip.cardSurface,
                elevatedSurface = vip.elevatedSurface,
                borderColor = vip.borderColor,
                primaryAccent = vip.primaryAccent,
                secondaryAccent = vip.secondaryAccent,
                textPrimary = vip.textPrimary,
                textSecondary = vip.textSecondary,
                cardCornerDp = 18,
                borderWidthDp = 1.5f,
                isLight = false,
                vipTheme = vip
            )
        } else {
            ResolvedVisualPalette222(
                background = base.background,
                cardSurface = base.cardSurface,
                elevatedSurface = base.elevatedSurface,
                borderColor = base.borderColor,
                primaryAccent = base.primaryAccent,
                secondaryAccent = base.secondaryAccent,
                textPrimary = base.textPrimary,
                textSecondary = base.textSecondary,
                cardCornerDp = base.cardCornerDp,
                borderWidthDp = base.borderWidthDp,
                isLight = base.isLight,
                vipTheme = null
            )
        }
    }

    fun resolveSemanticBadge(rawLabel: String?): SemanticBadgeSpec222? {
        val clean = rawLabel?.trim()?.uppercase(Locale.US).orEmpty()
        if (clean.isBlank()) return null
        return when {
            clean.contains("OBLIG") || clean.contains("FALTA") -> SemanticBadgeSpec222(clean, Icons.Rounded.Warning, Color(0xFFEF4444))
            clean.contains("LISTO") || clean.contains("OK") -> SemanticBadgeSpec222(clean, Icons.Rounded.CheckCircle, Color(0xFF22C55E))
            clean.contains("ESENCIAL") -> SemanticBadgeSpec222(clean, Icons.Rounded.Bolt, Color(0xFFF59E0B))
            clean.contains("RECOM") -> SemanticBadgeSpec222(clean, Icons.Rounded.Star, Color(0xFF38BDF8))
            clean.contains("NUEVO") || clean.contains("NEW") -> SemanticBadgeSpec222(clean, Icons.Rounded.AutoAwesome, Color(0xFF22C55E))
            clean.contains("PRO") || clean.contains("VIP") -> SemanticBadgeSpec222(clean, Icons.Rounded.VerifiedUser, Color(0xFFA855F7))
            clean.contains("COMPITE") -> SemanticBadgeSpec222(clean, Icons.Rounded.EmojiEvents, Color(0xFFFACC15))
            else -> SemanticBadgeSpec222(clean, Icons.Rounded.Shield, Color(0xFF38BDF8))
        }
    }
}

@Composable
fun FixedAnimatedTitle222(
    text: String,
    palette: ResolvedVisualPalette222,
    fx: TitleFxStyle222,
    reduceMotion: Boolean = false,
    fontSize: TextUnit = 21.sp,
    modifier: Modifier = Modifier
) {
    val effectiveFx = if (reduceMotion) TitleFxStyle222.STATIC_CLEAN else fx
    val transition = rememberInfiniteTransition(label = "dp_fixed_title_fx")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 760f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "title_shift"
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "title_pulse"
    )

    when (effectiveFx) {
        TitleFxStyle222.STATIC_CLEAN -> {
            Text(
                text = text,
                color = palette.textPrimary,
                fontSize = fontSize,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier
            )
        }
        TitleFxStyle222.SHIMMER_METALLIC, TitleFxStyle222.SOLAR_SHIMMER_VIP -> {
            val colors = if (effectiveFx == TitleFxStyle222.SOLAR_SHIMMER_VIP) {
                listOf(Color(0xFFFDE047), Color(0xFFFFFFFF), Color(0xFFF59E0B), Color(0xFFFDE047))
            } else {
                listOf(palette.textPrimary, palette.secondaryAccent, palette.primaryAccent, palette.textPrimary)
            }
            val brush = Brush.linearGradient(
                colors = colors,
                start = Offset(shift - 260f, 0f),
                end = Offset(shift + 260f, 90f)
            )
            Text(
                text = text,
                style = TextStyle(
                    brush = brush,
                    fontSize = fontSize,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.3.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier
            )
        }
        TitleFxStyle222.NEON_PULSE -> {
            val scale = 1f + (pulse * 0.024f)
            val tint = androidx.compose.ui.graphics.lerp(palette.textPrimary, palette.secondaryAccent, pulse * 0.55f)
            Text(
                text = text,
                color = tint,
                fontSize = fontSize,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier.scale(scale)
            )
        }
        TitleFxStyle222.AURORA_FLOW -> {
            val brush = Brush.horizontalGradient(
                colors = listOf(palette.secondaryAccent, palette.primaryAccent, Color(0xFFA855F7), palette.secondaryAccent),
                startX = shift - 300f,
                endX = shift + 420f
            )
            Text(
                text = text,
                style = TextStyle(brush = brush, fontSize = fontSize, fontWeight = FontWeight.ExtraBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier
            )
        }
        TitleFxStyle222.HUD_SCANNER -> {
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = text,
                    color = palette.textPrimary,
                    fontSize = fontSize,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, palette.secondaryAccent, palette.primaryAccent, Color.Transparent),
                                startX = (shift % 420f) - 120f,
                                endX = (shift % 420f) + 180f
                            )
                        )
                )
            }
        }
        TitleFxStyle222.BORDER_GLOW -> {
            val alpha = 0.4f + pulse * 0.55f
            Surface(
                color = palette.elevatedSurface.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, palette.secondaryAccent.copy(alpha = alpha)),
                modifier = modifier
            ) {
                Text(
                    text = text,
                    color = palette.textPrimary,
                    fontSize = (fontSize.value - 2f).coerceAtLeast(15f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun SemanticBadgeChip222(spec: SemanticBadgeSpec222, modifier: Modifier = Modifier) {
    Surface(
        color = spec.color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, spec.color.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(spec.icon, contentDescription = null, tint = spec.color, modifier = Modifier.size(11.dp))
            Text(spec.label, color = spec.color, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

@Composable
fun DesignStudio222Panel(
    theme: AppThemeStyle,
    onOpenWallet: () -> Unit = {}
) {
    val context = LocalContext.current
    val designState by VisualDesignPrefs222.state.collectAsState()
    val walletUi by WalletManager220.state.collectAsState()
    val baseTheme by AppPrefs.themeStyleFlow.collectAsState()
    val palette = VisualDesignPrefs222.resolvePalette(theme, theme.vipStoreKey)

    Surface(
        color = palette.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, palette.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.secondaryAccent)
                    Text("Estudio Visual y Títulos Animados", color = palette.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
            }

            // Vista previa en vivo del efecto de título
            Surface(
                color = palette.elevatedSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.secondaryAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("VISTA PREVIA EN VIVO", color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    FixedAnimatedTitle222(
                        text = "DashPilotAuto PRO",
                        palette = palette,
                        fx = designState.titleFx,
                        reduceMotion = designState.reduceMotion,
                        fontSize = 20.sp
                    )
                }
            }

            // Selector de efectos fijos
            Text("Animación fija de encabezados", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            TitleFxStyle222.entries.forEach { fx ->
                val needsStore = fx.storeItemKey.isNotBlank()
                val unlocked = !needsStore || fx.storeItemKey in walletUi.ownedKeys || walletUi.account.equippedTitleFx == fx.storeItemKey
                val active = designState.titleFx == fx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) palette.primaryAccent.copy(alpha = 0.18f) else palette.elevatedSurface)
                        .border(if (active) 1.5.dp else 1.dp, if (active) palette.secondaryAccent else palette.borderColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable {
                            if (unlocked) VisualDesignPrefs222.setTitleFx(context, fx) else onOpenWallet()
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(fx.title, color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(fx.subtitle, color = palette.textSecondary, fontSize = 11.sp)
                    }
                    if (!unlocked) {
                        Text("Tienda →", color = Color(0xFFFACC15), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    } else if (active) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Activo", tint = palette.secondaryAccent, modifier = Modifier.size(20.dp))
                    } else {
                        Text("Usar", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Temas VIP de la Tienda Wallet
            Text("Temas VIP Exclusivos (Tienda Wallet)", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            VipStoreTheme222.entries.forEach { vip ->
                val owned = vip.storeItemKey in walletUi.ownedKeys || walletUi.account.equippedTheme == vip.storeItemKey
                val active = palette.vipTheme == vip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(vip.cardSurface)
                        .border(if (active) 2.dp else 1.dp, if (active) vip.borderColor else vip.borderColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable {
                            if (owned) {
                                if (active) AppPrefs.setThemeStyle(context, AppPrefs.themeStyleFlow.value)
                                else VisualDesignPrefs222.setLocalVipTheme(context, vip.storeItemKey)
                            } else {
                                onOpenWallet()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(vip.primaryAccent))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(vip.secondaryAccent))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(vip.title, color = vip.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            Text(vip.subtitle, color = vip.textSecondary, fontSize = 10.sp)
                        }
                    }
                    Text(
                        when {
                            active -> "Activo ✓"
                            owned -> "Aplicar"
                            else -> "Tienda →"
                        },
                        color = if (active) Color(0xFF22C55E) else vip.secondaryAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    )
                }
            }

            if (palette.vipTheme != null) {
                OutlinedButton(
                    onClick = { AppPrefs.setThemeStyle(context, AppPrefs.themeStyleFlow.value) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Volver a paleta estándar (${baseTheme.title})", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Ahorro de animaciones + Repetir Tutorial
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reducir animaciones", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Ideal para ahorrar batería o evitar calor extremo.", color = palette.textSecondary, fontSize = 11.sp)
                }
                Switch(
                    checked = designState.reduceMotion,
                    onCheckedChange = { VisualDesignPrefs222.setReduceMotion(context, it) }
                )
            }

            Button(
                onClick = { OnboardingUxManager222.requestOpenTutorial() },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.School, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Repetir Tutorial Interactivo", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }
        }
    }
}
