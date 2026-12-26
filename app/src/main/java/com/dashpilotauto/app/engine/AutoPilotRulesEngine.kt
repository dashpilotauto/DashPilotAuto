package com.dashpilotauto.app.engine

import android.content.Context
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.MessageStage
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import java.util.Locale

enum class AutoPilotAction {
    ACCEPT,
    REJECT_STEP_1,
    REJECT_STEP_2,
    HOLD_FOR_VOICE,
    HOLD_DOUBLE_CHECK,
    IGNORE
}

data class OfferRuleInput(
    val merchant: String,
    val address: String,
    val customerName: String = "",
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val stops: Int = 1,
    val isAddOn: Boolean = false,
    val isConfirmRejectScreen: Boolean = false
)

data class OfferRuleDecision(
    val action: AutoPilotAction,
    val reasonCode: String,
    val detail: String,
    val dollarsPerMile: Double,
    val dollarsPerHour: Double,
    val perStopPayout: Double,
    val isBlacklistedStore: Boolean,
    val isSniperMatch: Boolean,
    val spokenSummaryEs: String
)

object AutoPilotRulesEngine {

    private const val PREFS_NAME = "dashpilot_autopilot_rules_v3247"
    private const val KEY_LAST_MSG_SIG = "last_stage_msg_sig"
    private const val KEY_LAST_MSG_TS = "last_stage_msg_ts"
    private const val KEY_LAST_READ_SIG = "last_read_offer_sig"
    private const val KEY_LAST_READ_TS = "last_read_offer_ts"

    fun isStoreBlacklisted(context: Context, merchant: String): Boolean {
        val clean = merchant.trim()
        if (clean.isBlank()) return false
        val inCards = AppPrefs.blacklistedStoresFlow.value.any { card ->
            card.enabled && (
                    clean.contains(card.storeName, ignoreCase = true) ||
                            card.storeName.contains(clean, ignoreCase = true)
                    )
        }
        return inCards || DashPilotAdvancedStore.isMerchantBlocked(context, clean)
    }

    fun evaluate(context: Context, offer: OfferRuleInput): OfferRuleDecision {
        val safeMiles = offer.miles.coerceAtLeast(0.1)
        val safeMins = offer.minutes.coerceAtLeast(1)
        val safeStops = offer.stops.coerceAtLeast(1)
        val dpm = offer.payout / safeMiles
        val dph = (offer.payout / safeMins.toDouble()) * 60.0
        val perStop = offer.payout / safeStops.toDouble()

        val blacklisted = AppPrefs.autoRejectBlacklistedStoresFlow.value &&
                isStoreBlacklisted(context, offer.merchant)

        val spoken = buildOrderSpeechEs(
            merchant = offer.merchant,
            payout = offer.payout,
            miles = offer.miles,
            minutes = offer.minutes,
            stops = safeStops,
            dpm = dpm,
            blacklisted = blacklisted
        )

        if (!AppPrefs.masterAppActiveFlow.value || AppPrefs.botPausedFlow.value) {
            return OfferRuleDecision(
                action = AutoPilotAction.IGNORE,
                reasonCode = "PAUSED",
                detail = "Sistema maestro apagado o piloto en pausa.",
                dollarsPerMile = dpm,
                dollarsPerHour = dph,
                perStopPayout = perStop,
                isBlacklistedStore = blacklisted,
                isSniperMatch = false,
                spokenSummaryEs = spoken
            )
        }

        val onlyRejectMode = DashPilotAdvancedStore.isOnlyAutoRejectMode(context)
        val autoAcceptOn = AppPrefs.isAutoAcceptEnabled(context) && !onlyRejectMode
        val autoReject1On = AppPrefs.isAutoRejectStep1Enabled(context)
        val autoReject2On = AppPrefs.isAutoRejectStep2Enabled(context)

        if (offer.isConfirmRejectScreen) {
            return if (autoReject2On) {
                OfferRuleDecision(
                    action = AutoPilotAction.REJECT_STEP_2,
                    reasonCode = "CONFIRM_REJECT",
                    detail = "Confirmación automática de rechazo (Capa 2).",
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = blacklisted,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            } else {
                OfferRuleDecision(
                    action = AutoPilotAction.IGNORE,
                    reasonCode = "STEP2_OFF",
                    detail = "Capa 2 desactivada; espera confirmación manual.",
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = blacklisted,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            }
        }

        if (blacklisted) {
            return if (autoReject1On) {
                OfferRuleDecision(
                    action = AutoPilotAction.REJECT_STEP_1,
                    reasonCode = "STORE_BLACKLIST",
                    detail = "Comercio en lista negra: ${offer.merchant}.",
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = true,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            } else {
                OfferRuleDecision(
                    action = AutoPilotAction.HOLD_FOR_VOICE,
                    reasonCode = "BLACKLIST_HOLD",
                    detail = "Comercio en lista negra; Capa 1 apagada.",
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = true,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            }
        }

        if (DashPilotAdvancedStore.isDynamicArFloorEnabled(context)) {
            val currentAr = DashPilotAdvancedStore.getCurrentArPercent(context)
            val floorAr = DashPilotAdvancedStore.getCriticalArThreshold(context)
            if (currentAr <= floorAr && !autoAcceptOn) {
                return OfferRuleDecision(
                    action = AutoPilotAction.HOLD_FOR_VOICE,
                    reasonCode = "AR_SHIELD",
                    detail = "AR en $currentAr% (límite $floorAr%): bloqueo de auto-rechazo.",
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = false,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            }
        }

        val sniperEnabled = DashPilotAdvancedStore.isFastSniperEnabled(context)
        val sniperMinPay = DashPilotAdvancedStore.getFastSniperMinPayout(context).toDouble()
        val sniperMinDpm = DashPilotAdvancedStore.getFastSniperMinDpm(context).toDouble()
        val isSniper = sniperEnabled && (offer.payout >= sniperMinPay || dpm >= sniperMinDpm)
        if (isSniper && autoAcceptOn) {
            return OfferRuleDecision(
                action = AutoPilotAction.ACCEPT,
                reasonCode = "SNIPER_HIT",
                detail = String.format(Locale.US, "Sniper: $%.2f • $%.2f/mi", offer.payout, dpm),
                dollarsPerMile = dpm,
                dollarsPerHour = dph,
                perStopPayout = perStop,
                isBlacklistedStore = false,
                isSniperMatch = true,
                spokenSummaryEs = spoken
            )
        }

        if (offer.isAddOn && DashPilotAdvancedStore.isMidRouteAddOnEnabled(context)) {
            val maxExtraMiles = DashPilotAdvancedStore.getAddOnMaxExtraMiles(context).toDouble()
            if (autoAcceptOn && offer.miles <= maxExtraMiles && dpm >= AppPrefs.getMinDpm(context).toDouble()) {
                return OfferRuleDecision(
                    action = AutoPilotAction.ACCEPT,
                    reasonCode = "ADDON_OK",
                    detail = String.format(Locale.US, "Add-on válido (+%.1f mi, $%.2f/mi)", offer.miles, dpm),
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = false,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            }
        }

        val failures = mutableListOf<String>()
        if (AppPrefs.isMinPayoutFilterEnabled(context) && offer.payout < AppPrefs.getMinPayout(context)) {
            failures += "pago<${String.format(Locale.US, "%.2f", AppPrefs.getMinPayout(context))}"
        }
        if (AppPrefs.isMinDpmFilterEnabled(context) && dpm < AppPrefs.getMinDpm(context)) {
            val overrideOk = AppPrefs.isHighRateOverrideEnabled(context) &&
                    dpm >= AppPrefs.getHighRateOverrideDpm(context)
            if (!overrideOk) failures += "$/mi<${String.format(Locale.US, "%.2f", AppPrefs.getMinDpm(context))}"
        }
        if (AppPrefs.isMaxMilesFilterEnabled(context) && offer.miles > AppPrefs.getMaxMiles(context)) {
            failures += "mi>${String.format(Locale.US, "%.1f", AppPrefs.getMaxMiles(context))}"
        }
        if (AppPrefs.isMaxTimeFilterEnabled(context) && offer.minutes > AppPrefs.getMaxTime(context)) {
            failures += "min>${AppPrefs.getMaxTime(context)}"
        }
        val mpm = offer.minutes.toDouble() / safeMiles
        if (AppPrefs.isMaxMinPerMileEnabled(context) && mpm > AppPrefs.getMaxMinPerMile(context)) {
            failures += "min/mi>${String.format(Locale.US, "%.1f", AppPrefs.getMaxMinPerMile(context))}"
        }
        if (safeStops >= 2 && AppPrefs.isMinPerStopFilterEnabled(context) && perStop < AppPrefs.getMinPerStop(context)) {
            failures += "$/parada<${String.format(Locale.US, "%.2f", AppPrefs.getMinPerStop(context))}"
        }

        if (failures.isEmpty()) {
            return if (autoAcceptOn) {
                OfferRuleDecision(
                    action = AutoPilotAction.ACCEPT,
                    reasonCode = "FILTERS_PASS",
                    detail = String.format(Locale.US, "Cumple filtros ($%.2f/mi • $%.0f/h)", dpm, dph),
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = false,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            } else {
                OfferRuleDecision(
                    action = AutoPilotAction.HOLD_FOR_VOICE,
                    reasonCode = "ACCEPT_OFF",
                    detail = "Cumple filtros; auto-aceptar desactivado.",
                    dollarsPerMile = dpm,
                    dollarsPerHour = dph,
                    perStopPayout = perStop,
                    isBlacklistedStore = false,
                    isSniperMatch = false,
                    spokenSummaryEs = spoken
                )
            }
        }

        if (!autoReject1On) {
            return OfferRuleDecision(
                action = AutoPilotAction.HOLD_FOR_VOICE,
                reasonCode = "REJECT_OFF",
                detail = "No cumple (${failures.joinToString(", ")}); auto-rechazo apagado.",
                dollarsPerMile = dpm,
                dollarsPerHour = dph,
                perStopPayout = perStop,
                isBlacklistedStore = false,
                isSniperMatch = false,
                spokenSummaryEs = spoken
            )
        }

        if (DashPilotAdvancedStore.isDoubleCheckDelayEnabled(context)) {
            return OfferRuleDecision(
                action = AutoPilotAction.HOLD_DOUBLE_CHECK,
                reasonCode = "DOUBLE_CHECK",
                detail = "Esperando ${DashPilotAdvancedStore.getDoubleCheckDelaySec(context)}s antes de rechazar.",
                dollarsPerMile = dpm,
                dollarsPerHour = dph,
                perStopPayout = perStop,
                isBlacklistedStore = false,
                isSniperMatch = false,
                spokenSummaryEs = spoken
            )
        }

        return OfferRuleDecision(
            action = AutoPilotAction.REJECT_STEP_1,
            reasonCode = "FILTERS_FAIL",
            detail = "Rechazo: ${failures.joinToString(", ")}.",
            dollarsPerMile = dpm,
            dollarsPerHour = dph,
            perStopPayout = perStop,
            isBlacklistedStore = false,
            isSniperMatch = false,
            spokenSummaryEs = spoken
        )
    }

    fun prepareStageAutoMessage(context: Context, stage: MessageStage, orderKey: String): String? {
        if (!AppPrefs.isAutoMessagesMasterEnabled(context)) return null
        val enabledForStage = when (stage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.isMsgArriveStoreEnabled(context)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.isMsgAfterConfirmEnabled(context)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.isMsgBeforeDeliveryEnabled(context)
            MessageStage.QUICK_ONLY -> false
        }
        if (!enabledForStage) return null

        val template = AppPrefs.messageTemplates.value.firstOrNull { it.enabled && it.stage == stage }
            ?: return null

        val sig = "${stage.name}|$orderKey"
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSig = prefs.getString(KEY_LAST_MSG_SIG, "")
        val lastTs = prefs.getLong(KEY_LAST_MSG_TS, 0L)
        val now = System.currentTimeMillis()
        if (sig == lastSig && (now - lastTs) < 45_000L) return null

        prefs.edit()
            .putString(KEY_LAST_MSG_SIG, sig)
            .putLong(KEY_LAST_MSG_TS, now)
            .apply()

        val formatted = AppPrefs.formatMessageForCurrentContext(context, template.body)
        AppPrefs.queueBubbleManualMessage(formatted)
        return formatted
    }

    fun readOfferAloudIfEnabled(context: Context, decision: OfferRuleDecision, force: Boolean = false) {
        if (AppPrefs.bubbleSilentAllFlow.value) return
        if (!force && !AppPrefs.isAutoReadVoiceEnabled(context)) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastSig = prefs.getString(KEY_LAST_READ_SIG, "")
        val lastTs = prefs.getLong(KEY_LAST_READ_TS, 0L)
        if (!force && decision.spokenSummaryEs == lastSig && (now - lastTs) < 8_000L) return

        prefs.edit()
            .putString(KEY_LAST_READ_SIG, decision.spokenSummaryEs)
            .putLong(KEY_LAST_READ_TS, now)
            .apply()

        DashPilotVoiceCopilot.speak(context, decision.spokenSummaryEs, force = force)
    }

    private fun buildOrderSpeechEs(
        merchant: String,
        payout: Double,
        miles: Double,
        minutes: Int,
        stops: Int,
        dpm: Double,
        blacklisted: Boolean
    ): String {
        val store = merchant.ifBlank { "comercio" }
        val prefix = if (blacklisted) "Alerta, tienda en lista negra. " else ""
        val stopsPart = if (stops >= 2) "$stops paradas, " else ""
        return String.format(
            Locale("es", "US"),
            "%sOrden de %s por %.2f dólares, %s%.1f millas, %d minutos, %.2f por milla.",
            prefix,
            store,
            payout,
            stopsPart,
            miles,
            minutes,
            dpm
        )
    }
}
