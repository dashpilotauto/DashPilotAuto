package com.dashpilotauto.app.engine

import java.util.Calendar
import java.util.Locale

object FilterEngine {

    fun isWithinSchedule(profile: FilterProfile, hourOfDay24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        val start = profile.scheduleStartHour.coerceIn(0, 23)
        val end = profile.scheduleEndHour.coerceIn(0, 23)
        return if (start <= end) {
            hourOfDay24 in start..end
        } else {
            hourOfDay24 >= start || hourOfDay24 <= end
        }
    }

    fun evaluateOffer(
        offer: ParsedOffer,
        profile: FilterProfile,
        toggles: IndependentFeatureToggles = IndependentFeatureToggles()
    ): EvaluationResult {
        val canAutoAccept = toggles.autoAcceptEnabled && profile.autoAcceptEnabled
        val canAutoDecline = toggles.autoDeclineEnabled && profile.autoDeclineEnabled

        val payout = offer.totalPayout
        val miles = offer.totalMiles
        val minutes = offer.estimatedMinutes
        val ratio = offer.dollarsPerMile
        val hourly = offer.estimatedDollarsPerHour

        val requiredPayout = if (offer.hasApartmentOrBuilding) {
            profile.minPayoutDollars + profile.apartmentExtraDollars
        } else {
            profile.minPayoutDollars
        }

        if (toggles.merchantZoneFilterEnabled && profile.blockedMerchantsOrZones.isNotBlank()) {
            val blockedTokens = profile.blockedMerchantsOrZones
                .split(",")
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() }
            val hayText = "${offer.merchantName} ${offer.addressLine} ${offer.rawTexts.joinToString(" ")}".lowercase(Locale.US)
            val matchedBlocked = blockedTokens.firstOrNull { hayText.contains(it) }
            if (matchedBlocked != null) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Bloqueado por zona/comercio ($matchedBlocked)",
                    offer = offer
                )
            }
        }

        if (toggles.safeHomeZoneEnabled && profile.safeHomeZoneKeyword.isNotBlank()) {
            val zoneKey = profile.safeHomeZoneKeyword.trim().lowercase(Locale.US)
            val destinationText = "${offer.addressLine} ${offer.rawTexts.joinToString(" ")}".lowercase(Locale.US)
            if (!destinationText.contains(zoneKey)) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Fuera de Zona Segura / Regreso a casa (${profile.safeHomeZoneKeyword})",
                    offer = offer
                )
            }
        }

        if (profile.requireBoostOrPlatinum && offer.badgeLabel.isNullOrBlank()) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Requiere badge Platinum o alta demanda",
                offer = offer
            )
        }

        if (offer.stopsCount > profile.maxStops) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Paradas (${offer.stopsCount}) superan máx (${profile.maxStops})",
                offer = offer
            )
        }

        if (offer.hasApartmentOrBuilding && profile.rejectApartmentOrders) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Apartamento/edificio bloqueado por filtro",
                offer = offer
            )
        }

        if (payout != null && payout < requiredPayout) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Pago $${"%.2f".format(payout)} menor a $${"%.2f".format(requiredPayout)}",
                offer = offer
            )
        }

        if (miles != null && (miles < profile.minMiles || miles > profile.maxMiles)) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Distancia ${"%.1f".format(miles)} mi fuera de ${profile.minMiles}–${profile.maxMiles} mi",
                offer = offer
            )
        }

        if (minutes != null && (minutes < profile.minMinutes || minutes > profile.maxMinutes)) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Tiempo $minutes min fuera de ${profile.minMinutes}–${profile.maxMinutes} min",
                offer = offer
            )
        }

        if (ratio != null && ratio < profile.minDollarsPerMile) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "$${"%.2f".format(ratio)}/mi menor a $${"%.2f".format(profile.minDollarsPerMile)}/mi",
                offer = offer
            )
        }

        if (hourly != null && hourly < profile.minDollarsPerHour) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "$${"%.0f".format(hourly)}/h estimado menor a $${"%.0f".format(profile.minDollarsPerHour)}/h",
                offer = offer
            )
        }

        if (offer.isStacked && profile.rejectBadStackLegs) {
            val badLeg = offer.legs.firstOrNull { leg ->
                val legPay = leg.payout
                val legMiles = leg.distanceMiles
                if (legPay != null && legMiles != null && legMiles > 0.0) {
                    (legPay / legMiles) < profile.minDollarsPerMile
                } else {
                    false
                }
            }
            if (badLeg != null) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Tramo débil en stack detectado",
                    offer = offer
                )
            }
        }

        return if (canAutoAccept) {
            val ratioLabel = ratio?.let { "$${"%.2f".format(it)}/mi" } ?: "cumple filtros"
            EvaluationResult(
                decision = DecisionAction.AUTO_ACCEPT,
                reason = "Cumple perfil ($ratioLabel)",
                offer = offer
            )
        } else {
            EvaluationResult(
                decision = DecisionAction.MANUAL_REVIEW,
                reason = "Auto-aceptar desactivado",
                offer = offer
            )
        }
    }

    fun evaluateDeclineArGate(
        projection: ArProjection?,
        profile: FilterProfile,
        originalReason: String
    ): EvaluationResult {
        if (projection == null) {
            return EvaluationResult(
                decision = DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
                reason = "$originalReason • Sin lectura AR en pantalla",
                offer = null
            )
        }

        if (projection.staysSameOnDecline && profile.allowDeclineWhenArStaysSame) {
            val curr = projection.currentPercent ?: 0
            return EvaluationResult(
                decision = DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
                reason = "$originalReason • No reduce índice ($curr%)",
                offer = null
            )
        }

        val projected = projection.projectedAfterDeclinePercent
        if (profile.blockDeclineIfArDropsBelowFloor && projected != null && projected < profile.arFloorPercent) {
            return EvaluationResult(
                decision = DecisionAction.HOLD_PROTECTED_AR,
                reason = "Protección AR: bajaría a $projected% (< ${profile.arFloorPercent}%)",
                offer = null
            )
        }

        return EvaluationResult(
            decision = DecisionAction.AUTO_DECLINE_DOUBLE_TAP,
            reason = "$originalReason • AR ${projection.currentPercent ?: "?"}% -> ${projected ?: "?"}%",
            offer = null
        )
    }
}