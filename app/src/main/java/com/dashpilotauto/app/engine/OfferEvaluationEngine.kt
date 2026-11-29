package com.dashpilotauto.app.engine

import java.util.Locale

data class DoorDashOfferSnapshot(
    val merchantName: String,
    val isStacked: Boolean,
    val payoutDollars: Double,
    val distanceMiles: Double,
    val estimatedMinutes: Int,
    val expectedStoreWaitMinutes: Int = 4,
    val itemCount: Int = 1,
    val currentArPercent: Int = 50,
    val minArThreshold: Int = 20,
    val maxArThreshold: Int = 100,
    val returnToBaseMiles: Double = 0.0,
    val nearGateMeters: Double? = null,
    val blockedMerchants: Set<String> = emptySet(),
    val minDollarsPerMile: Double = 1.75,
    val minDollarsPerHour: Double = 22.0,
    val maxMiles: Double = 14.0,
    val maxTotalMinutes: Int = 45,
    val safeConfirmRequired: Boolean = false
)

enum class OfferDecision {
    AUTO_ACCEPT,
    AUTO_REJECT,
    NEEDS_CONFIRMATION,
    SKIPPED_BASIC_MODE
}

data class OfferEvaluationResult(
    val decision: OfferDecision,
    val dollarsPerMile: Double,
    val realDollarsPerHour: Double,
    val totalRealisticMinutes: Int,
    val hiddenTipLikely: Boolean,
    val reasonCode: String,
    val detailedReason: String
)

object OfferEvaluationEngine {
    fun evaluate(offer: DoorDashOfferSnapshot, proUnlocked: Boolean): OfferEvaluationResult {
        val safeMiles = offer.distanceMiles.coerceAtLeast(0.1)
        val totalMins = (offer.estimatedMinutes + offer.expectedStoreWaitMinutes).coerceAtLeast(1)
        val dpm = offer.payoutDollars / safeMiles
        val dph = (offer.payoutDollars / totalMins) * 60.0
        val hiddenTip = offer.payoutDollars >= 12.0 && dpm >= 2.20 && offer.itemCount >= 4

        if (!proUnlocked) {
            return OfferEvaluationResult(
                decision = OfferDecision.SKIPPED_BASIC_MODE,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "BASIC_MODE_LOCKED",
                detailedReason = "Modo básico activo: desbloquea la automatización completa con pago único (Cash App)."
            )
        }

        val merchantBlocked = offer.blockedMerchants.any {
            it.isNotBlank() && offer.merchantName.contains(it.trim(), ignoreCase = true)
        }
        if (merchantBlocked) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "MERCHANT_BLACKLIST",
                detailedReason = String.format(Locale.US, "Rechazada: comercio '%s' en lista negra.", offer.merchantName)
            )
        }

        if (offer.distanceMiles > offer.maxMiles) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "MAX_MILES_EXCEEDED",
                detailedReason = String.format(Locale.US, "Rechazada: %.1f mi supera límite de %.1f mi.", offer.distanceMiles, offer.maxMiles)
            )
        }

        if (totalMins > offer.maxTotalMinutes) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "TOTAL_TIME_EXCEEDED",
                detailedReason = "Rechazada: $totalMins min reales (incl. ${offer.expectedStoreWaitMinutes} min espera) exceden ${offer.maxTotalMinutes} min."
            )
        }

        if (offer.currentArPercent < offer.minArThreshold || offer.currentArPercent > offer.maxArThreshold) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "AR_OUT_OF_RANGE",
                detailedReason = "Rechazada: AR ${offer.currentArPercent}% fuera del rango ${offer.minArThreshold}%–${offer.maxArThreshold}%."
            )
        }

        val effectivePayoutWithReturn = (offer.payoutDollars - (offer.returnToBaseMiles * 0.35)).coerceAtLeast(0.0)
        val effectiveDpmWithReturn = effectivePayoutWithReturn / safeMiles

        if (effectiveDpmWithReturn < offer.minDollarsPerMile || dph < offer.minDollarsPerHour) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "LOW_MARGIN_DPM_DPH",
                detailedReason = String.format(
                    Locale.US,
                    "Rechazada: $%.2f/mi (efectivo $%.2f/mi) y $%.2f/h por debajo del mínimo ($%.2f/mi, $%.2f/h).",
                    dpm, effectiveDpmWithReturn, dph, offer.minDollarsPerMile, offer.minDollarsPerHour
                )
            )
        }

        if (offer.safeConfirmRequired) {
            return OfferEvaluationResult(
                decision = OfferDecision.NEEDS_CONFIRMATION,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "SAFE_MODE_CONFIRM",
                detailedReason = String.format(
                    Locale.US,
                    "Confirmación segura: $%.2f • %.1f mi • %d min ($%.2f/mi, $%.2f/h).",
                    offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph
                )
            )
        }

        val gateNote = offer.nearGateMeters?.let { String.format(Locale.US, " • Portón a %.0fm", it) } ?: ""
        val stackNote = if (offer.isStacked) " • Stack" else ""
        val tipNote = if (hiddenTip) " • Posible propina oculta" else ""

        return OfferEvaluationResult(
            decision = OfferDecision.AUTO_ACCEPT,
            dollarsPerMile = dpm,
            realDollarsPerHour = dph,
            totalRealisticMinutes = totalMins,
            hiddenTipLikely = hiddenTip,
            reasonCode = "PROFIT_CRITERIA_MET",
            detailedReason = String.format(
                Locale.US,
                "Aceptada: $%.2f en %.1f mi (%d min) = $%.2f/mi y $%.2f/h%s%s%s.",
                offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph, stackNote, gateNote, tipNote
            )
        )
    }
}
