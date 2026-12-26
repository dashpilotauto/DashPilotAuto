package com.dashpilotauto.app.engine

import java.util.Calendar
import java.util.Locale

object FilterEngine {

    fun isWithinSchedule(
        profile: FilterProfile,
        hourOfDay24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Boolean {
        val start = profile.scheduleStartHour.coerceIn(0, 23)
        val end = profile.scheduleEndHour.coerceIn(0, 23)
        return if (start <= end) {
            hourOfDay24 in start..end
        } else {
            hourOfDay24 >= start || hourOfDay24 <= end
        }
    }

    fun isEndOfShiftWindow(
        profile: FilterProfile,
        hourOfDay24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Boolean {
        val end = profile.shiftEndHour.coerceIn(0, 23)
        val prevHour = if (end == 0) 23 else end - 1
        return hourOfDay24 == end || hourOfDay24 == prevHour
    }

    fun shouldAutoEnableFarming(
        currentArPercent: Int?,
        profile: FilterProfile,
        toggles: IndependentFeatureToggles
    ): Boolean? {
        if (!toggles.autoArFarmingThresholdEnabled || currentArPercent == null) return null
        return when {
            currentArPercent < profile.arFarmingTriggerBelowPercent -> true
            currentArPercent >= profile.arFarmingStopAtPercent -> false
            else -> null
        }
    }

    fun evaluateOffer(
        offer: ParsedOffer,
        profile: FilterProfile,
        toggles: IndependentFeatureToggles = IndependentFeatureToggles(),
        blacklistedAddresses: Set<String> = emptySet(),
        historicalTipBoostByMerchant: Map<String, Double> = emptyMap(),
        currentHour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): EvaluationResult {
        val canAutoAccept = toggles.autoAcceptEnabled && profile.autoAcceptEnabled
        val canAutoDecline = toggles.autoDeclineEnabled && profile.autoDeclineEnabled

        val payout = offer.totalPayout
        val miles = offer.totalMiles
        val rawMinutes = offer.estimatedMinutes
        val merchantLower = offer.merchantName.trim().lowercase(Locale.US)
        val hayText = "${offer.merchantName} ${offer.addressLine} ${offer.rawTexts.joinToString(" ")}"
            .lowercase(Locale.US)

        val extraWaitMins = if (toggles.merchantWaitPenaltyEnabled) {
            val slowList = profile.slowMerchantsList.split(",").map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
            if (slowList.any { hayText.contains(it) }) profile.slowMerchantExtraMinutes else 0
        } else {
            0
        }

        val deadheadMiles =
            if (toggles.deadheadReturnEngineEnabled && miles != null) {
                miles * profile.deadheadPenaltyFactor
            } else {
                0.0
            }

        val economics = OfferEconomicsEngine.calculate(
            payout = payout,
            miles = miles,
            minutes = rawMinutes,
            additionalMiles = deadheadMiles,
            additionalMinutes = extraWaitMins,
            costPerMile = if (toggles.vehicleCostDeductionEnabled) {
                profile.vehicleCostPerMile
            } else {
                null
            }
        )

        val invalidFields = buildList {

            if (economics.grossPayout == null) {
                add("Pago")
            }

            if (economics.offerMiles == null) {
                add("Millas")
            }

            if (economics.offerMinutes == null) {
                add("Tiempo")
            }

            if (
                economics.offerMiles != null &&
                economics.projectedMiles == null
            ) {
                add("Distancia ajustada")
            }

            if (
                economics.offerMinutes != null &&
                economics.projectedMinutes == null
            ) {
                add("Tiempo ajustado")
            }

            if (
                toggles.vehicleCostDeductionEnabled &&
                economics.estimatedNet == null
            ) {
                add("Costo o beneficio estimado")
            }
        }

        if (invalidFields.isNotEmpty()) {
            return EvaluationResult(
                decision = DecisionAction.MANUAL_REVIEW,
                reason = "Información insuficiente o inválida: " +
                        invalidFields.joinToString(", "),
                offer = offer
            )
        }

        val effectiveMinutes = economics.projectedMinutes
        val totalEffectiveMiles = economics.projectedMiles

        val ratio = economics.projectedGrossDollarsPerMile
        val hourly = economics.projectedGrossDollarsPerHour

        val minPerMile =
            if (
                effectiveMinutes != null &&
                totalEffectiveMiles != null &&
                totalEffectiveMiles > 0.0
            ) {
                effectiveMinutes.toDouble() / totalEffectiveMiles
            } else {
                null
            }

        val hitBlacklist = blacklistedAddresses.firstOrNull { bad ->
            val cleanBad = bad.trim().lowercase(Locale.US)
            cleanBad.isNotEmpty() && (merchantLower.contains(cleanBad) || hayText.contains(cleanBad))
        }
        if (hitBlacklist != null) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Regla Lista Negra Tienda ($hitBlacklist)",
                offer = offer
            )
        }

        if (toggles.merchantZoneFilterEnabled && profile.blockedMerchantsOrZones.isNotBlank()) {
            val blockedTokens = profile.blockedMerchantsOrZones
                .split(",")
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() }
            val matchedBlocked = blockedTokens.firstOrNull { hayText.contains(it) }
            if (matchedBlocked != null) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Regla Zona/Comercio Bloqueado ($matchedBlocked)",
                    offer = offer
                )
            }
        }

        if (toggles.noTipShieldEnabled && payout != null) {
            val estimatedTip = (payout - offer.estimatedBasePay).coerceAtLeast(0.0)
            if (estimatedTip < profile.minEstimatedTipDollars) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Regla No-Tip Shield ($${"%.2f".format(estimatedTip)} < $${"%.2f".format(profile.minEstimatedTipDollars)})",
                    offer = offer
                )
            }
        }

        if (toggles.perStopAuditorEnabled && (offer.isStacked || offer.stopsCount >= 2) && payout != null) {
            val extraStops = (offer.stopsCount - 1).coerceAtLeast(1)
            val minExpectedForStops = profile.minPayoutDollars + (extraStops * profile.minDollarsPerExtraStop)
            if (payout < minExpectedForStops) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Regla Auditor Stack (${offer.stopsCount} paradas • $${"%.2f".format(payout)} < $${"%.2f".format(minExpectedForStops)})",
                    offer = offer
                )
            }
        }

        val isShopOrder = offer.isShopAndDeliver ||
                listOf("dashmart", "7-eleven", "walgreens", "cvs", "dollar general", "target", "tom thumb", "kroger", "artículos", "items")
                    .any { hayText.contains(it) }
        if (toggles.shopAndDeliverFilterEnabled && isShopOrder) {
            if (offer.shopItemsCount > profile.maxShopItems) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Regla Shop & Deliver (${offer.shopItemsCount} > ${profile.maxShopItems} ítems)",
                    offer = offer
                )
            }
        }

        if (toggles.endOfShiftStrictEnabled && isEndOfShiftWindow(profile, currentHour24)) {
            if (miles != null && miles > profile.endOfShiftMaxMiles) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Regla Cierre de Jornada (${"%.1f".format(miles)} > ${profile.endOfShiftMaxMiles} mi)",
                    offer = offer
                )
            }
        }

        val zoneKey = profile.safeHomeZoneKeyword.trim().lowercase(Locale.US)
        val goesToSafeHomeZone = zoneKey.isNotEmpty() && hayText.contains(zoneKey)

        if (toggles.safeHomeZoneEnabled && zoneKey.isNotEmpty() && !goesToSafeHomeZone) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Regla Zona Segura (${profile.safeHomeZoneKeyword})",
                offer = offer
            )
        }

        val bottleneckRuleActive = toggles.bottleneckDetectorEnabled && toggles.bottleneckMaxMinPerMileEnabled
        if (bottleneckRuleActive && minPerMile != null) {
            val corridors = profile.bottleneckCorridors
                .split(",")
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() }
            val hitsCorridor = corridors.any { hayText.contains(it) }
            val effectiveMaxMinPerMile = if (hitsCorridor) {
                profile.maxMinutesPerMile * 0.85
            } else {
                profile.maxMinutesPerMile
            }
            if (minPerMile > effectiveMaxMinPerMile) {
                return EvaluationResult(
                    decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                    reason = "Regla Cuello de Botella (${"%.1f".format(minPerMile)} > ${"%.1f".format(effectiveMaxMinPerMile)} min/mi)",
                    offer = offer
                )
            }
        }

        if (toggles.deadheadReturnEngineEnabled && ratio != null && ratio < profile.minNetDollarsPerMile) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Regla Millas Muertas ($${"%.2f".format(ratio)}/mi < $${"%.2f".format(profile.minNetDollarsPerMile)}/mi ajustado)",
                offer = offer
            )
        }

        var requiredPayout = 0.0
        if (profile.minPayoutEnabled) {
            requiredPayout = if ((offer.isStacked || offer.stopsCount >= 2) && profile.stackMinPayoutEnabled) {
                maxOf(profile.minPayoutDollars, profile.minDollarsForStackedOrders)
            } else {
                profile.minPayoutDollars
            }
        } else if ((offer.isStacked || offer.stopsCount >= 2) && profile.stackMinPayoutEnabled) {
            requiredPayout = profile.minDollarsForStackedOrders
        }
        if (offer.hasApartmentOrBuilding) requiredPayout += profile.apartmentExtraDollars
        if (isShopOrder && toggles.shopAndDeliverFilterEnabled) requiredPayout += profile.shopExtraDollars
        if (toggles.rainNightModeEnabled) requiredPayout += profile.rainNightExtraDollars

        if (profile.requireBoostOrPlatinum && offer.badgeLabel.isNullOrBlank()) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Regla Badge Platinum/Demanda",
                offer = offer
            )
        }

        if (profile.maxStopsEnabled && offer.stopsCount > profile.maxStops) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = "Regla Paradas Máx (${offer.stopsCount} > ${profile.maxStops})",
                offer = offer
            )
        }

        if (offer.hasApartmentOrBuilding && (profile.rejectApartmentOrders || toggles.rainNightModeEnabled)) {
            return EvaluationResult(
                decision = if (canAutoDecline) DecisionAction.AUTO_DECLINE_DOUBLE_TAP else DecisionAction.MANUAL_REVIEW,
                reason = if (toggles.rainNightModeEnabled) "Regla Lluvia/Noche (Apartamento)" else "Regla Filtro Apartamento",
                offer = offer
            )
        }


        // DASHPILOT_PHASE_2_5B
        val effectiveMinRatio =
            if (toggles.rainNightModeEnabled) {
                profile.minDollarsPerMile + 0.35
            } else {
                profile.minDollarsPerMile
            }

        val baseFailures = buildList {

            if (
                requiredPayout > 0.0 &&
                payout != null &&
                payout < requiredPayout
            ) {
                add("Pago mínimo: ${"%.2f".format(payout)} USD; requerido ${"%.2f".format(requiredPayout)} USD")
            }

            if (
                profile.milesRangeEnabled &&
                miles != null &&
                (miles < profile.minMiles || miles > profile.maxMiles)
            ) {
                add("Rango millas: ${"%.1f".format(miles)} mi; permitido ${profile.minMiles}-${profile.maxMiles} mi")
            }

            if (
                profile.minutesRangeEnabled &&
                effectiveMinutes != null &&
                (effectiveMinutes < profile.minMinutes ||
                    effectiveMinutes > profile.maxMinutes)
            ) {
                add("Rango minutos: $effectiveMinutes min; permitido ${profile.minMinutes}-${profile.maxMinutes} min")
            }

            if (
                profile.minDollarsPerMileEnabled &&
                ratio != null &&
                ratio < effectiveMinRatio
            ) {
                add("Pago por milla: ${"%.2f".format(ratio)} USD; mínimo ${"%.2f".format(effectiveMinRatio)} USD")
            }

            if (
                profile.minDollarsPerHourEnabled &&
                hourly != null &&
                hourly < profile.minDollarsPerHour
            ) {
                add("Pago por hora: ${"%.2f".format(hourly)} USD; mínimo ${"%.2f".format(profile.minDollarsPerHour)} USD")
            }
        }

        if (baseFailures.isNotEmpty()) {
            return EvaluationResult(
                decision = if (canAutoDecline) {
                    DecisionAction.AUTO_DECLINE_DOUBLE_TAP
                } else {
                    DecisionAction.MANUAL_REVIEW
                },
                reason = baseFailures.joinToString(" • "),
                offer = offer
            )
        }

        if (offer.isStacked && profile.rejectBadStackLegs && profile.minDollarsPerMileEnabled) {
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
                    reason = "Regla Tramo Débil en Stack",
                    offer = offer
                )
            }
        }

        // Reglas especiales: solo después de los filtros obligatorios.
        val isStrongHighValueOrder = toggles.highValueOrderRescueEnabled &&
                payout != null &&
                ratio != null &&
                payout >= profile.highValueRescueMinPayout &&
                ratio >= profile.highValueRescueMinDollarsPerMile &&
                (hourly != null && hourly >= profile.highValueRescueMinDollarsPerHour)

        if (isStrongHighValueOrder) {
            return if (canAutoAccept) {
                EvaluationResult(
                    decision = DecisionAction.AUTO_ACCEPT,
                    reason = "Rescate Orden Rentable ($${"%.2f".format(payout)} • $${"%.2f".format(ratio)}/mi)",
                    offer = offer
                )
            } else {
                EvaluationResult(
                    decision = DecisionAction.MANUAL_REVIEW,
                    reason = "Orden rentable detectada (auto-aceptar apagado)",
                    offer = offer
                )
            }
        }

        if (toggles.instantUnicornEnabled && payout != null && ratio != null) {
            if (payout >= profile.unicornMinPayout && ratio >= profile.unicornMinDollarsPerMile) {
                return if (canAutoAccept) {
                    EvaluationResult(
                        decision = DecisionAction.AUTO_ACCEPT,
                        reason = "Regla Unicornio Élite ($${"%.2f".format(payout)} • $${"%.2f".format(ratio)}/mi)",
                        offer = offer
                    )
                } else {
                    EvaluationResult(
                        decision = DecisionAction.MANUAL_REVIEW,
                        reason = "Unicornio detectado (auto-aceptar apagado)",
                        offer = offer
                    )
                }
            }
        }

        val merchantKey = offer.merchantName.trim().lowercase(Locale.US)
        val historicalBoost = historicalTipBoostByMerchant[merchantKey] ?: 0.0
        val effectivePayoutForHiddenTip = (payout ?: 0.0) + historicalBoost
        if (toggles.hiddenTipDetectorEnabled && payout != null && miles != null && miles <= 5.0) {
            val hiddenMerchants = profile.hiddenTipMerchants
                .split(",")
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() }
            val isHighTicketMerchant = hiddenMerchants.any { hayText.contains(it) } || historicalBoost >= 2.0
            if (isHighTicketMerchant && effectivePayoutForHiddenTip >= profile.hiddenTipMinPayout && (ratio ?: 0.0) >= 1.65) {
                return if (canAutoAccept) {
                    EvaluationResult(
                        decision = DecisionAction.AUTO_ACCEPT,
                        reason = "Regla Hidden Tip (${offer.merchantName} • $${"%.2f".format(payout)})",
                        offer = offer
                    )
                } else {
                    EvaluationResult(
                        decision = DecisionAction.MANUAL_REVIEW,
                        reason = "Potencial Hidden Tip detectado",
                        offer = offer
                    )
                }
            }
        }

        if (toggles.homeReturnRescueEnabled && goesToSafeHomeZone) {
            val minHomeRatio = profile.homeReturnMinDollarsPerMile
            if (ratio != null && ratio >= minHomeRatio && (payout ?: 0.0) >= (profile.minPayoutDollars * 0.75)) {
                return if (canAutoAccept) {
                    EvaluationResult(
                        decision = DecisionAction.AUTO_ACCEPT,
                        reason = "Regla Rescate Zona Segura (${profile.safeHomeZoneKeyword} • $${"%.2f".format(ratio)}/mi)",
                        offer = offer
                    )
                } else {
                    EvaluationResult(
                        decision = DecisionAction.MANUAL_REVIEW,
                        reason = "Cumple Rescate Zona Segura",
                        offer = offer
                    )
                }
            }
        }

        if (toggles.arFarmingModeEnabled && miles != null && miles <= 3.8 && (ratio ?: 0.0) >= 1.25) {
            return if (canAutoAccept) {
                EvaluationResult(
                    decision = DecisionAction.AUTO_ACCEPT,
                    reason = "Regla Farming AR (${"%.1f".format(miles)} mi)",
                    offer = offer
                )
            } else {
                EvaluationResult(
                    decision = DecisionAction.MANUAL_REVIEW,
                    reason = "Farming AR listo",
                    offer = offer
                )
            }
        }

        return if (canAutoAccept) {
            val ratioLabel = ratio?.let { "$${"%.2f".format(it)}/mi" } ?: "cumple filtros"
            val netNote = if (toggles.vehicleCostDeductionEnabled && payout != null && miles != null) {
                val netNote = economics.estimatedNet?.let {
                    " • Neto est. \$${"%.2f".format(it)}"
                }.orEmpty()
            } else {
                ""
            }
            EvaluationResult(
                decision = DecisionAction.AUTO_ACCEPT,
                reason = "Cumple perfil ($ratioLabel$netNote)",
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
        originalReason: String,
        toggles: IndependentFeatureToggles = IndependentFeatureToggles()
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

        if (toggles.arStreakShieldEnabled && projection.dropsOnDecline && projected != null && projected < profile.arTargetLevelPercent) {
            return EvaluationResult(
                decision = DecisionAction.HOLD_PROTECTED_AR,
                reason = "Escudo Racha AR: protege meta ${profile.arTargetLevelPercent}% (bajaría a $projected%)",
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
