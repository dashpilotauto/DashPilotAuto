package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class AutoclickPowerConfig(
    val autoResumeDashEnabled: Boolean = true,
    val addOnSniperEnabled: Boolean = true,
    val addOnMaxExtraMiles: Double = 2.5,
    val addOnMinDpm: Double = 2.25,
    val shopDeliverAuditEnabled: Boolean = true,
    val shopMaxItems: Int = 15,
    val shopExtraPayPerItem: Double = 0.40,
    val autoDeclineReasonEnabled: Boolean = true,
    val preferredDeclineReason: String = "La orden es muy pequeña",
    val worryFreeUnassignRadarEnabled: Boolean = true
)

object AutoclickPowerEngines {
    private const val PREFS_NAME = "dashpilot_autoclick_power_v1"

    private val _config = MutableStateFlow(AutoclickPowerConfig())
    val config: StateFlow<AutoclickPowerConfig> = _config.asStateFlow()

    private val _worryFreeAvailableFlow = MutableStateFlow(false)
    val worryFreeAvailableFlow: StateFlow<Boolean> = _worryFreeAvailableFlow.asStateFlow()

    @Volatile private var initialized = false
    @Volatile private var lastResumeClickMs = 0L
    @Volatile private var lastSurveyClickMs = 0L

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _config.value = AutoclickPowerConfig(
            autoResumeDashEnabled = p.getBoolean("auto_resume_dash", true),
            addOnSniperEnabled = p.getBoolean("addon_sniper_on", true),
            addOnMaxExtraMiles = p.getFloat("addon_max_miles", 2.5f).toDouble().coerceIn(0.5, 15.0),
            addOnMinDpm = p.getFloat("addon_min_dpm", 2.25f).toDouble().coerceIn(0.5, 10.0),
            shopDeliverAuditEnabled = p.getBoolean("shop_audit_on", true),
            shopMaxItems = p.getInt("shop_max_items", 15).coerceIn(1, 100),
            shopExtraPayPerItem = p.getFloat("shop_extra_per_item", 0.40f).toDouble().coerceIn(0.0, 5.0),
            autoDeclineReasonEnabled = p.getBoolean("auto_decline_reason", true),
            preferredDeclineReason = p.getString("preferred_decline_reason", "La orden es muy pequeña")
                ?: "La orden es muy pequeña",
            worryFreeUnassignRadarEnabled = p.getBoolean("worry_free_radar", true)
        )
        initialized = true
    }

    @Synchronized
    fun update(context: Context, transform: (AutoclickPowerConfig) -> AutoclickPowerConfig) {
        init(context)
        val next = transform(_config.value)
        _config.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("auto_resume_dash", next.autoResumeDashEnabled)
            .putBoolean("addon_sniper_on", next.addOnSniperEnabled)
            .putFloat("addon_max_miles", next.addOnMaxExtraMiles.toFloat())
            .putFloat("addon_min_dpm", next.addOnMinDpm.toFloat())
            .putBoolean("shop_audit_on", next.shopDeliverAuditEnabled)
            .putInt("shop_max_items", next.shopMaxItems)
            .putFloat("shop_extra_per_item", next.shopExtraPayPerItem.toFloat())
            .putBoolean("auto_decline_reason", next.autoDeclineReasonEnabled)
            .putString("preferred_decline_reason", next.preferredDeclineReason)
            .putBoolean("worry_free_radar", next.worryFreeUnassignRadarEnabled)
            .apply()
    }

    // 1. Motor Sniper de Add-Ons en Ruta
    fun isAddOnOffer(lines: List<String>): Boolean {
        val joined = lines.joinToString(" ").lowercase(Locale.US)
        val cues = listOf(
            "en tu ruta", "on your route", "add to your route", "agregar a tu ruta",
            "añadir a tu ruta", "additional", "pedido adicional", "orden adicional", "+ $"
        )
        return cues.any { joined.contains(it) } ||
            Regex("""\+\s*\$\s*\d""").containsMatchIn(joined)
    }

    fun shouldSniperAcceptAddOn(context: Context, payout: Double, miles: Double, lines: List<String>): Boolean {
        init(context)
        val cfg = _config.value
        if (!cfg.addOnSniperEnabled || payout <= 0.0 || miles <= 0.05) return false
        if (!isAddOnOffer(lines)) return false
        val dpm = payout / miles
        return miles <= cfg.addOnMaxExtraMiles && dpm >= cfg.addOnMinDpm
    }

    // 2. Auditor Real de Shop & Deliver
    fun extractShopItemCount(lines: List<String>): Int? {
        val joined = lines.joinToString(" ").lowercase(Locale.US)
        val isShop = listOf(
            "shop", "comprar", "compra y entrega", "red card", "tarjeta roja",
            "artículos", "articulos", "items", "walgreens", "cvs", "target",
            "dollar general", "kroger", "tom thumb", "aldi", "heb"
        ).any { joined.contains(it) }
        if (!isShop) return null
        val match = Regex("""(\d{1,3})\s*(?:art[íi]culos?|items?|productos?)""", RegexOption.IGNORE_CASE).find(joined)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }

    fun shouldRejectShopAndDeliver(context: Context, payout: Double, lines: List<String>): Boolean {
        init(context)
        val cfg = _config.value
        if (!cfg.shopDeliverAuditEnabled) return false
        val items = extractShopItemCount(lines) ?: return false
        if (items > cfg.shopMaxItems) return true
        val minRequiredForItems = 5.0 + (items * cfg.shopExtraPayPerItem)
        return payout < minRequiredForItems
    }

    // 3. Procesador en vivo: Anti-Pausa + Capa 3 Motivo + Radar Worry-Free Unassign
    fun processRealScreenAuxiliaries(
        service: AccessibilityService,
        root: AccessibilityNodeInfo,
        lines: List<String>,
        allowAutomation: Boolean
    ) {
        val ctx = service.applicationContext
        init(ctx)
        val cfg = _config.value
        val joined = lines.joinToString(" ").lowercase(Locale.US)
        val now = SystemClock.elapsedRealtime()

        // 3a. Radar Worry-Free Unassign
        if (cfg.worryFreeUnassignRadarEnabled) {
            val worryFreeHit = listOf(
                "worry-free unassign", "worry free unassign",
                "cancelar sin penalización", "cancelar sin penalizacion",
                "sin afectar tu tasa de finalización", "sin afectar tu tasa de finalizacion",
                "won't affect your completion rate", "no afectará tu índice"
            ).any { joined.contains(it) }
            _worryFreeAvailableFlow.value = worryFreeHit
        } else if (_worryFreeAvailableFlow.value) {
            _worryFreeAvailableFlow.value = false
        }

        if (!allowAutomation) return

        // 3b. Motor Anti-Pausa (Auto-Resume Dash)
        if (cfg.autoResumeDashEnabled && (now - lastResumeClickMs) >= 6000L) {
            val isPausedScreen = listOf(
                "pausamos tu dash", "tu dash está en pausa", "tu dash esta en pausa",
                "dash en pausa", "your dash is paused", "dash paused", "we paused your dash"
            ).any { joined.contains(it) }
            if (isPausedScreen) {
                val resumeBtn = AutoAcceptRejectOptimizer.findNodeByLabels(
                    root,
                    listOf("reanudar dash", "resume dash", "reanudar", "resume")
                )
                if (resumeBtn != null && AutoAcceptRejectOptimizer.triggerNodeOrGesture(service, resumeBtn)) {
                    lastResumeClickMs = now
                    return
                }
            }
        }

        // 3c. Auto-Motivo de Rechazo (Capa 3)
        if (cfg.autoDeclineReasonEnabled && (now - lastSurveyClickMs) >= 3500L) {
            val isSurvey = listOf(
                "¿por qué rechazaste", "por que rechazaste", "motivo del rechazo",
                "why did you decline", "reason for declining", "select a reason",
                "selecciona un motivo"
            ).any { joined.contains(it) }
            if (isSurvey) {
                val prefLabels = listOf(
                    cfg.preferredDeclineReason,
                    "la orden es muy pequeña", "order is too small",
                    "distancia muy larga", "distance is too far",
                    "no quiero ir a esta tienda", "i don't want to go to this store"
                ).filter { it.isNotBlank() }

                val reasonNode = AutoAcceptRejectOptimizer.findNodeByLabels(root, prefLabels)
                if (reasonNode != null) {
                    AutoAcceptRejectOptimizer.triggerNodeOrGesture(service, reasonNode)
                }
                val submitNode = AutoAcceptRejectOptimizer.findNodeByLabels(
                    root,
                    listOf("enviar", "submit", "confirmar", "confirm", "listo", "done")
                )
                if (submitNode != null && AutoAcceptRejectOptimizer.triggerNodeOrGesture(service, submitNode)) {
                    lastSurveyClickMs = now
                }
            }
        }
    }
}
