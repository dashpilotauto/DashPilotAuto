package com.dashpilotauto.app.engine

import com.dashpilotauto.app.ui.SeparateMilesTimeFilterState

import java.util.Locale

data class DoorDashOfferSnapshot(
    val merchantName: String,
    val isStacked: Boolean,
    val payoutDollars: Double,
    val distanceMiles: Double,
    val estimatedMinutes: Int,
    val expectedStoreWaitMinutes: Int = 4,
    val itemCount: Int = 1,
    val estimatedTipDollars: Double? = null,
    val currentArPercent: Int = 50,
    val minArThreshold: Int = 20,
    val maxArThreshold: Int = 100,
    val returnToBaseMiles: Double = 0.0,
    val nearGateMeters: Double? = null,
    val blockedMerchants: Set<String> = emptySet(),
    val whitelistedMerchants: Set<String> = emptySet(),
    val minDollarsPerMile: Double = 1.75,
    val minDollarsPerHour: Double = 22.0,
    val maxMiles: Double = 14.0,
    val maxTotalMinutes: Int = 45,
    val safeConfirmRequired: Boolean = false,
    val antiMisTapCooldownMs: Long = 750L,
    val lastTapTimestampMs: Long = 0L,
    val nowTimestampMs: Long = System.currentTimeMillis()
)

enum class OfferDecision {
    AUTO_ACCEPT,
    AUTO_REJECT,
    NEEDS_CONFIRMATION,
    SKIPPED_BASIC_MODE,
    BLOCKED_ANTI_MISTAP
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
    fun parseOfferFromScreenTexts(rawLines: List<String>): DoorDashOfferSnapshot {
        val joined = rawLines.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*([0-9]+(?:\.[0-9]{1,2})?)""").find(joined)
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0

        val milesMatch = Regex("""([0-9]+(?:\.[0-9]{1,2})?)\s*(?:mi|miles|millas)\b""", RegexOption.IGNORE_CASE).find(joined)
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

        val minsMatch = Regex("""([0-9]{1,3})\s*(?:min|mins|minutos)\b""", RegexOption.IGNORE_CASE).find(joined)
        val mins = minsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 15

        val itemsMatch = Regex("""([0-9]{1,3})\s*(?:items?|art[ií]culos?)\b""", RegexOption.IGNORE_CASE).find(joined)
        val items = itemsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1

        val isStacked = joined.contains("stack", ignoreCase = true) ||
            joined.contains("2 orders", ignoreCase = true) ||
            joined.contains("2 pedidos", ignoreCase = true) ||
            joined.contains("batch", ignoreCase = true)

        val merchant = rawLines.firstOrNull { line ->
            val clean = line.trim()
            clean.length >= 2 &&
                !clean.startsWith("$") &&
                !clean.contains("accept", ignoreCase = true) &&
                !clean.contains("decline", ignoreCase = true) &&
                !clean.contains("rechazar", ignoreCase = true) &&
                !clean.contains("aceptar", ignoreCase = true)
        }?.trim() ?: "Comercio DoorDash"

        return DoorDashOfferSnapshot(
            merchantName = merchant,
            isStacked = isStacked,
            payoutDollars = payout,
            distanceMiles = miles.coerceAtLeast(0.1),
            estimatedMinutes = mins.coerceAtLeast(1),
            itemCount = items.coerceAtLeast(1)
        )
    }

    fun evaluate(offer: DoorDashOfferSnapshot, proUnlocked: Boolean): OfferEvaluationResult {
        val safeMiles = offer.distanceMiles.coerceAtLeast(0.1)
        val totalMins = (offer.estimatedMinutes + offer.expectedStoreWaitMinutes).coerceAtLeast(1)
        val dpm = offer.payoutDollars / safeMiles
        val dph = (offer.payoutDollars / totalMins) * 60.0
        val hiddenTip = offer.payoutDollars >= 12.0 && dpm >= 2.20 && offer.itemCount >= 4

        if (offer.lastTapTimestampMs > 0L && (offer.nowTimestampMs - offer.lastTapTimestampMs) < offer.antiMisTapCooldownMs) {
            return OfferEvaluationResult(
                decision = OfferDecision.BLOCKED_ANTI_MISTAP,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "ANTI_MISTAP_ACTIVE",
                detailedReason = "Escudo anti-toque activo: espera breve entre acciones de pantalla."
            )
        }

        if (offer.payoutDollars <= 0.0 || offer.distanceMiles <= 0.0) {
            return OfferEvaluationResult(
                decision = OfferDecision.NEEDS_CONFIRMATION,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "INCOMPLETE_OCR_FIELDS",
                detailedReason = "Lectura incompleta en pantalla: se requiere revision o confirmacion segura."
            )
        }

        if (!proUnlocked) {
            return OfferEvaluationResult(
                decision = OfferDecision.SKIPPED_BASIC_MODE,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "BASIC_MODE_LOCKED",
                detailedReason = "Modo basico activo: activa la licencia de pago unico (Cash App) para automatizacion completa."
            )
        }

        val isWhitelisted = offer.whitelistedMerchants.any {
            it.isNotBlank() && offer.merchantName.contains(it.trim(), ignoreCase = true)
        }

        val isBlacklisted = !isWhitelisted && offer.blockedMerchants.any {
            it.isNotBlank() && offer.merchantName.contains(it.trim(), ignoreCase = true)
        }
        if (isBlacklisted) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "MERCHANT_BLACKLIST",
                detailedReason = String.format(Locale.US, "Rechazada: '%s' esta en lista negra.", offer.merchantName)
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
                detailedReason = String.format(Locale.US, "Rechazada: %.1f mi supera el maximo de %.1f mi.", offer.distanceMiles, offer.maxMiles)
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
                detailedReason = "Rechazada: $totalMins min reales (incl. ${offer.expectedStoreWaitMinutes} min espera) superan ${offer.maxTotalMinutes} min."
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
                detailedReason = "Rechazada: AR ${offer.currentArPercent}% fuera del rango ${offer.minArThreshold}%-${offer.maxArThreshold}%."
            )
        }

        val effectivePayout = (offer.payoutDollars - (offer.returnToBaseMiles * 0.35)).coerceAtLeast(0.0)
        val effectiveDpm = effectivePayout / safeMiles

        if (!isWhitelisted && (effectiveDpm < offer.minDollarsPerMile || dph < offer.minDollarsPerHour)) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "LOW_MARGIN_DPM_DPH",
                detailedReason = String.format(
                    Locale.US,
                    "Rechazada: $%.2f/mi (neto retorno $%.2f/mi) y $%.2f/h bajo minimos ($%.2f/mi, $%.2f/h).",
                    dpm, effectiveDpm, dph, offer.minDollarsPerMile, offer.minDollarsPerHour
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
                    "Confirmacion segura: $%.2f • %.1f mi • %d min ($%.2f/mi, $%.2f/h).",
                    offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph
                )
            )
        }

        val stackTag = if (offer.isStacked) " • Stack" else ""
        val gateTag = offer.nearGateMeters?.let { String.format(Locale.US, " • Porton %.0fm", it) } ?: ""
        val tipTag = if (hiddenTip) " • Propina oculta probable" else ""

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
                offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph, stackTag, gateTag, tipTag
            )
        )
    }
}
