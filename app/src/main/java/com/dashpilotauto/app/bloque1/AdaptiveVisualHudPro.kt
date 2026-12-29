package com.dashpilotauto.app.bloque1

import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

enum class BubbleStructurePro(val id: String, val title: String, val subtitle: String) {
    CLASSIC_CIRCULAR_PRO("classic_circular_pro", "HUD Circular Clásico Mejorado", "Anillo 10 min con gradiente y doble aro de veredicto"),
    TACTICAL_PILL_HORIZONTAL("tactical_pill", "Píldora Táctica Horizontal", "Pago, $/mi y tiempo en una línea sin tapar controles"),
    HEXAGONAL_RACING_SHIELD("hex_racing", "Escudo Hexagonal Racing", "Diseño deportivo con veredicto y contador de racha"),
    MINI_ORBIT_COMPACT("mini_orbit", "Mini-Órbita Ultra Compacta", "Tamaño mínimo que se expande al entrar oferta nueva");

    companion object {
        fun fromId(id: String?): BubbleStructurePro =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CLASSIC_CIRCULAR_PRO
    }
}

enum class ExpandedPanelDensity(val id: String, val label: String) {
    COMPACT("compact", "Compacto"),
    COMPLETE("complete", "Completo (con ganancia neta)")
}

data class VisualHudProState(
    val structure: BubbleStructurePro = BubbleStructurePro.CLASSIC_CIRCULAR_PRO,
    val density: ExpandedPanelDensity = ExpandedPanelDensity.COMPLETE,
    val showNetProfitMetric: Boolean = true,
    val showDollarsPerMile: Boolean = true,
    val showMinutesPerMile: Boolean = true,
    val showRewardsSlot: Boolean = false,
    val orbitGlowEnabled: Boolean = true,
    val sonarRingEnabled: Boolean = true,
    val metallicShimmerEnabled: Boolean = true,
    val hudScannerEnabled: Boolean = false,
    val glassmorphismEnabled: Boolean = true,
    val liveGradientsEnabled: Boolean = true,
    val transparencyAlpha: Float = 0.92f,
    val positionLocked: Boolean = false,
    val autoNightModeEnabled: Boolean = true,
    val nightStartHour: Int = 19,
    val nightEndHour: Int = 6,
    val autoclickSuspendedUntilMs: Long = 0L
)

object AdaptiveVisualEnginePro {
    private const val PREFS = "dp_visual_hud_pro_b1"
    private val _state = MutableStateFlow(VisualHudProState())
    val state: StateFlow<VisualHudProState> = _state.asStateFlow()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = VisualHudProState(
            structure = BubbleStructurePro.fromId(p.getString("structure", null)),
            density = if (p.getString("density", "complete") == "compact") ExpandedPanelDensity.COMPACT else ExpandedPanelDensity.COMPLETE,
            showNetProfitMetric = p.getBoolean("show_net", true),
            showDollarsPerMile = p.getBoolean("show_dpm", true),
            showMinutesPerMile = p.getBoolean("show_mpm", true),
            orbitGlowEnabled = p.getBoolean("fx_orbit", true),
            sonarRingEnabled = p.getBoolean("fx_sonar", true),
            metallicShimmerEnabled = p.getBoolean("fx_shimmer", true),
            hudScannerEnabled = p.getBoolean("fx_scanner", false),
            glassmorphismEnabled = p.getBoolean("fx_glass", true),
            liveGradientsEnabled = p.getBoolean("fx_grad", true),
            transparencyAlpha = p.getFloat("alpha", 0.92f).coerceIn(0.45f, 1f),
            positionLocked = p.getBoolean("pos_locked", false),
            autoNightModeEnabled = p.getBoolean("auto_night", true),
            nightStartHour = p.getInt("night_start", 19),
            nightEndHour = p.getInt("night_end", 6)
        )
    }

    fun update(context: Context, transform: (VisualHudProState) -> VisualHudProState) {
        val next = transform(_state.value)
        _state.value = next
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("structure", next.structure.id)
            .putString("density", next.density.id)
            .putBoolean("show_net", next.showNetProfitMetric)
            .putBoolean("show_dpm", next.showDollarsPerMile)
            .putBoolean("show_mpm", next.showMinutesPerMile)
            .putBoolean("fx_orbit", next.orbitGlowEnabled)
            .putBoolean("fx_sonar", next.sonarRingEnabled)
            .putBoolean("fx_shimmer", next.metallicShimmerEnabled)
            .putBoolean("fx_scanner", next.hudScannerEnabled)
            .putBoolean("fx_glass", next.glassmorphismEnabled)
            .putBoolean("fx_grad", next.liveGradientsEnabled)
            .putFloat("alpha", next.transparencyAlpha)
            .putBoolean("pos_locked", next.positionLocked)
            .putBoolean("auto_night", next.autoNightModeEnabled)
            .putInt("night_start", next.nightStartHour)
            .putInt("night_end", next.nightEndHour)
            .apply()
    }

    /**
     * Suspende las animaciones visuales únicamente durante la ventana exacta de un gesto automatizado
     * para garantizar cero interferencia táctil ni lag en el motor de autoclick existente.
     */
    fun suspendAnimationsForAutoclick(windowMs: Long = 450L, nowMs: Long = System.currentTimeMillis()) {
        _state.value = _state.value.copy(autoclickSuspendedUntilMs = nowMs + windowMs.coerceIn(100L, 2000L))
    }

    fun shouldRenderAnimations(
        nowMs: Long = System.currentTimeMillis(),
        batterySaverOn: Boolean = false,
        thermalThrottled: Boolean = false
    ): Boolean {
        if (batterySaverOn || thermalThrottled) return false
        return nowMs >= _state.value.autoclickSuspendedUntilMs
    }

    fun isDeviceThrottled(context: Context): Boolean = runCatching {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        if (pm.isPowerSaveMode) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        } else false
    }.getOrDefault(false)

    fun isAdaptiveNightActive(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        val s = _state.value
        if (!s.autoNightModeEnabled) return false
        return if (s.nightStartHour > s.nightEndHour) {
            hourOfDay >= s.nightStartHour || hourOfDay < s.nightEndHour
        } else {
            hourOfDay in s.nightStartHour until s.nightEndHour
        }
    }
}
