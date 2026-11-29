package com.dashpilotauto.app.engine

enum class DecisionAction {
    AUTO_ACCEPT,
    AUTO_DECLINE_DOUBLE_TAP,
    HOLD_PROTECTED_AR,
    MANUAL_REVIEW
}

enum class BubbleVerdictState {
    IDLE_LISTENING,
    ACCEPTED_GREEN,
    DECLINED_RED,
    PAUSED_AMBER,
    GATE_ALERT
}

enum class ScreenContextType {
    INCOMING_OFFER,
    DECLINE_CONFIRMATION,
    STORE_PICKUP,
    CUSTOMER_CHAT,
    OTHER_SCREEN
}

enum class SimulationStage {
    IDLE,
    OFFER_RINGING,
    DECLINE_CONFIRM_MODAL,
    STORE_PICKUP_PREVIEW,
    RESULT_BANNER,
    WAITING_NEXT_10S
}

enum class SimulationScenario(val label: String) {
    MIXED_DFW("Mixto DFW Real"),
    TRASH_RAIN("Lluvia Ofertas Basura"),
    PLATINUM_STREAK("Racha Platinum"),
    HIDDEN_TIP_HUNTER("Caza Hidden Tip"),
    MULTI_STACK("Stacks Casa / Apt"),
    AR_SHIELD_TEST("Prueba Escudo AR")
}

enum class UiDesignStyle(val label: String) {
    ONE_UI_9("Samsung One UI 9"),
    IPHONE_IOS("iPhone iOS")
}

enum class AccentPalette(val label: String, val hexColor: Long) {
    DASH_RED("Rojo DashPilot", 0xFFD91B24),
    SAMSUNG_BLUE("Azul One UI", 0xFF1D4ED8),
    EMERALD_GREEN("Verde Esmeralda", 0xFF059669),
    TURBO_ORANGE("Naranja Turbo", 0xFFEA580C),
    PLATINUM_PURPLE("Morado Platinum", 0xFF7C3AED),
    UNICORN_GOLD("Dorado Élite", 0xFFCA8A04)
}

data class AppThemeConfig(
    val isLightMode: Boolean = true,
    val designStyle: UiDesignStyle = UiDesignStyle.ONE_UI_9,
    val widgetDesignStyle: UiDesignStyle = UiDesignStyle.ONE_UI_9,
    val widgetShowList: Boolean = true,
    val widgetCompactMode: Boolean = false,
    val widgetAutoRefreshEnabled: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.DASH_RED,
    val customButtonHex: Long = 0xFFD91B24,
    val customCardHex: Long = 0xFFFFFFFF
)

data class OfferLeg(
    val merchantName: String?,
    val payout: Double?,
    val distanceMiles: Double?,
    val estimatedMinutes: Int?,
    val isApartmentOrBuilding: Boolean
)

data class ParsedOffer(
    val fingerprint: String,
    val totalPayout: Double?,
    val totalMiles: Double?,
    val estimatedMinutes: Int?,
    val isStacked: Boolean,
    val legs: List<OfferLeg>,
    val hasApartmentOrBuilding: Boolean,
    val rawTexts: List<String>,
    val merchantName: String = "Comercio DoorDash",
    val addressLine: String = "Dallas, TX",
    val stopsCount: Int = 1,
    val badgeLabel: String? = null,
    val isShopAndDeliver: Boolean = false,
    val shopItemsCount: Int = 0,
    val estimatedBasePay: Double = 2.50,
    val remainingSeconds: Int? = null,
    val simulatedCurrentAr: Int? = null,
    val simulatedProjectedAr: Int? = null,
    val mapZoneTitle: String = "Plano / Richardson / Lakewood",
    val mapSurgeLabel: String? = "Zona activa • Alta demanda",
    val originLat: Double? = null,
    val originLng: Double? = null,
    val destLat: Double? = null,
    val destLng: Double? = null
) {
    val dollarsPerMile: Double?
        get() {
            val payout = totalPayout ?: return null
            val miles = totalMiles ?: return null
            if (miles <= 0.0) return null
            return payout / miles
        }

    val estimatedDollarsPerHour: Double?
        get() {
            val payout = totalPayout ?: return null
            val mins = estimatedMinutes ?: return null
            if (mins <= 0) return null
            return (payout / mins) * 60.0
        }

    val minutesPerMile: Double?
        get() {
            val mins = estimatedMinutes ?: return null
            val miles = totalMiles ?: return null
            if (miles <= 0.0) return null
            return mins.toDouble() / miles
        }
}

data class ArProjection(
    val currentPercent: Int?,
    val projectedAfterDeclinePercent: Int?,
    val rawText: String
) {
    val deltaPercent: Int?
        get() {
            val curr = currentPercent ?: return null
            val proj = projectedAfterDeclinePercent ?: return null
            return proj - curr
        }

    val staysSameOnDecline: Boolean
        get() = deltaPercent == 0

    val dropsOnDecline: Boolean
        get() = (deltaPercent ?: 0) < 0
}

data class ExtractedDeliveryIntel(
    val fullAddress: String?,
    val apartmentOrUnit: String?,
    val gateCodes: List<String>,
    val deliveryNotes: String?,
    val isApartmentOrMazeBuilding: Boolean
)

data class IndependentFeatureToggles(
    val autoOpenDoorDashOnNotificationEnabled: Boolean = true,
    val autoStoreArrivalMessageEnabled: Boolean = true,
    val autoOnTheWayMessageEnabled: Boolean = true,
    val autoStoreDelayMessageEnabled: Boolean = false,
    val autoDeliveredBlessingsMessageEnabled: Boolean = false,
    val pickupDrinkReminderEnabled: Boolean = true,
    val strictOfferScreenRequired: Boolean = true,
    val antiMisTapGuardEnabled: Boolean = true,
    val doubleReadLockEnabled: Boolean = true,
    val safeTapBoundsEnabled: Boolean = true,
    val urgencyFastTrackEnabled: Boolean = true,
    val smartCallKeyboardPauseEnabled: Boolean = true,
    val pauseOnSplitScreenEnabled: Boolean = true,
    val deadheadReturnEngineEnabled: Boolean = false,
    val merchantWaitPenaltyEnabled: Boolean = false,
    val perStopAuditorEnabled: Boolean = true,
    val vehicleCostDeductionEnabled: Boolean = true,
    val dropoffProximityAlertEnabled: Boolean = true,
    val liveRoutesTrafficEnabled: Boolean = false,
    val gpsGateRadiusAlertEnabled: Boolean = true,
    val autoGateCaptureEnabled: Boolean = true,
    val autoPauseStoreOnConsecutiveDeclinesEnabled: Boolean = true,
    val autoArFarmingThresholdEnabled: Boolean = true,
    val bubbleExpansionEnabled: Boolean = true,
    val bubbleQuickTextsButtonEnabled: Boolean = true,
    val bubbleHudTelemetryEnabled: Boolean = true,
    val bubbleCompactPanelEnabled: Boolean = false,
    val oneTapGateCopyEnabled: Boolean = true,
    val quickTemplatesEnabled: Boolean = true,
    val lastOfferSummaryEnabled: Boolean = true,
    val quickProfileSwitchEnabled: Boolean = true,
    val rightBadgeEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val autoAcceptEnabled: Boolean = true,
    val autoDeclineEnabled: Boolean = true,
    val safeHomeZoneEnabled: Boolean = false,
    val homeReturnRescueEnabled: Boolean = true,
    val autoScheduleEnabled: Boolean = false,
    val endOfShiftStrictEnabled: Boolean = false,
    val merchantZoneFilterEnabled: Boolean = false,
    val bottleneckDetectorEnabled: Boolean = true,
    val bottleneckMaxMinPerMileEnabled: Boolean = false,
    val highValueOrderRescueEnabled: Boolean = true,
    val hiddenTipDetectorEnabled: Boolean = true,
    val arStreakShieldEnabled: Boolean = true,
    val mazeComplexAlertEnabled: Boolean = true,
    val noTipShieldEnabled: Boolean = true,
    val shopAndDeliverFilterEnabled: Boolean = true,
    val rainNightModeEnabled: Boolean = false,
    val instantUnicornEnabled: Boolean = true,
    val arFarmingModeEnabled: Boolean = false,
    val dashIntelligenceSyncEnabled: Boolean = true
)

data class FilterProfile(
    val id: String,
    val name: String,
    val minPayoutEnabled: Boolean = true,
    val minPayoutDollars: Double = 7.50,
    val stackMinPayoutEnabled: Boolean = true,
    val minDollarsForStackedOrders: Double = 12.00,
    val minDollarsPerExtraStop: Double = 4.00,
    val maxExtraMilesPerStop: Double = 3.5,
    val minDollarsPerMileEnabled: Boolean = true,
    val minDollarsPerMile: Double = 1.85,
    val minDollarsPerHourEnabled: Boolean = true,
    val minDollarsPerHour: Double = 20.0,
    val milesRangeEnabled: Boolean = true,
    val minMiles: Double = 0.8,
    val maxMiles: Double = 16.0,
    val minutesRangeEnabled: Boolean = true,
    val minMinutes: Int = 1,
    val maxMinutes: Int = 45,
    val maxStopsEnabled: Boolean = true,
    val maxStops: Int = 4,
    val maxMinutesPerMile: Double = 6.5,
    val highValueRescueMinDollarsPerMile: Double = 2.50,
    val highValueRescueMinDollarsPerHour: Double = 24.0,
    val highValueRescueMinPayout: Double = 12.00,
    val deadheadPenaltyFactor: Double = 0.45,
    val minNetDollarsPerMile: Double = 1.40,
    val slowMerchantsList: String = "Wingstop,Pecan Lodge,Cane Rosso",
    val slowMerchantExtraMinutes: Int = 6,
    val storeDelayMinutesThreshold: Int = 7,
    val vehicleCostPerMile: Double = 0.22,
    val doubleReadDelayMs: Long = 220L,
    val topSafeBoundPercent: Int = 6,
    val bottomSafeBoundPercent: Int = 6,
    val urgencyRemainingSecondsThreshold: Int = 8,
    val apartmentExtraDollars: Double = 2.00,
    val rejectApartmentOrders: Boolean = false,
    val rejectBadStackLegs: Boolean = true,
    val requireBoostOrPlatinum: Boolean = false,
    val arFloorPercent: Int = 25,
    val arTargetLevelPercent: Int = 30,
    val arFarmingTriggerBelowPercent: Int = 22,
    val arFarmingStopAtPercent: Int = 32,
    val consecutiveDeclinesToPauseStore: Int = 3,
    val gateRadiusMeters: Double = 150.0,
    val googleRoutesApiKey: String = "",
    val blockDeclineIfArDropsBelowFloor: Boolean = true,
    val allowDeclineWhenArStaysSame: Boolean = true,
    val autoAcceptEnabled: Boolean = true,
    val autoDeclineEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val bubbleBadgeDurationSeconds: Int = 4,
    val safeHomeZoneKeyword: String = "Plano",
    val homeReturnMinDollarsPerMile: Double = 1.25,
    val scheduleStartHour: Int = 11,
    val scheduleEndHour: Int = 22,
    val shiftEndHour: Int = 22,
    val endOfShiftMaxMiles: Double = 5.0,
    val hiddenTipMinPayout: Double = 7.00,
    val hiddenTipMerchants: String = "Zalat Pizza,Pecan Lodge,Velvet Taco,Cane Rosso,Loro Asian Smokehouse,Flower Child",
    val bottleneckCorridors: String = "Central Expy,LBJ,Northwest Hwy,Irving Blvd,I-35E",
    val blockedMerchantsOrZones: String = "",
    val minEstimatedTipDollars: Double = 2.50,
    val maxShopItems: Int = 12,
    val shopExtraDollars: Double = 3.00,
    val rainNightExtraDollars: Double = 2.50,
    val unicornMinPayout: Double = 20.00,
    val unicornMinDollarsPerMile: Double = 2.75,
    val storeArrivalMessageTemplate: String = "Hola {nombre}, bendiciones. Ya llegué a la tienda y estoy aquí mismo esperando con mucho cuidado y dedicación que me entreguen tu orden. En cuanto me la den te avisaré enseguida para que estés pendiente. De verdad te agradezco muchísimo si al finalizar la entrega me regalas una buena calificación, me ayuda de corazón en mi trabajo. ¡Con mucho gusto te atiendo!",
    val onTheWayMessageTemplate: String = "Hola {nombre}, bendiciones. Ya retiré tu orden de la tienda y voy en camino hacia tu ubicación. ¡Cualquier detalle estoy pendiente!",
    val delayWaitMessageTemplate: String = "Hola {nombre}, bendiciones. Sigo aquí en la tienda cuidando que preparen tu orden completa y en buen estado; te aviso en cuanto salga.",
    val deliveredBlessingsMessageTemplate: String = "Hola {nombre}, bendiciones. Tu orden ya quedó entregada con mucho cuidado. Si me apoyas con una buena calificación te lo agradeceré de corazón.",
    val activeWindowLabel: String = "Todo el día"
) {
    fun autocorrectedToRecommended(): FilterProfile {
        val cleanFloor = arFloorPercent.coerceIn(10, 75)
        val cleanTarget = maxOf(arTargetLevelPercent.coerceIn(15, 85), cleanFloor + 5)
        return copy(
            minPayoutEnabled = true,
            minPayoutDollars = if (minPayoutDollars in 4.0..25.0) minPayoutDollars else 7.50,
            stackMinPayoutEnabled = true,
            minDollarsForStackedOrders = if (minDollarsForStackedOrders in 7.0..40.0) minDollarsForStackedOrders else 12.00,
            minDollarsPerMileEnabled = true,
            minDollarsPerMile = if (minDollarsPerMile in 1.10..5.00) minDollarsPerMile else 1.85,
            minDollarsPerHourEnabled = true,
            minDollarsPerHour = if (minDollarsPerHour in 12.0..60.0) minDollarsPerHour else 20.0,
            milesRangeEnabled = true,
            minMiles = if (minMiles in 0.1..5.0) minMiles else 0.8,
            maxMiles = if (maxMiles in 3.0..500.0) maxMiles else 16.0,
            minutesRangeEnabled = true,
            minMinutes = if (minMinutes in 1..20) minMinutes else 1,
            maxMinutes = if (maxMinutes in 10..500) maxMinutes else 45,
            maxStopsEnabled = true,
            maxStops = if (maxStops in 1..500) maxStops else 4,
            apartmentExtraDollars = if (apartmentExtraDollars in 0.0..10.0) apartmentExtraDollars else 2.00,
            arFloorPercent = cleanFloor,
            arTargetLevelPercent = cleanTarget,
            blockDeclineIfArDropsBelowFloor = true,
            allowDeclineWhenArStaysSame = true,
            autoAcceptEnabled = true,
            autoDeclineEnabled = true
        )
    }
}

data class GateRecord(
    val id: String,
    val address: String,
    val gateCode: String,
    val notes: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isBlacklisted: Boolean = false,
    val timestampMillis: Long
)

data class DecisionHistoryEntry(
    val id: String,
    val merchantName: String,
    val payout: Double?,
    val miles: Double?,
    val minutes: Int?,
    val actionLabel: String,
    val reason: String,
    val timestampMillis: Long
)

data class EvaluationResult(
    val decision: DecisionAction,
    val reason: String,
    val offer: ParsedOffer?
)

data class SimulationUiState(
    val isRunningLoop: Boolean = false,
    val controlsExpanded: Boolean = true,
    val scenario: SimulationScenario = SimulationScenario.MIXED_DFW,
    val waitBetweenOrdersSeconds: Int = 10,
    val stage: SimulationStage = SimulationStage.IDLE,
    val currentOffer: ParsedOffer? = null,
    val pickupCustomerName: String = "Anna M",
    val pickupDueTimeText: String = "Para llevar antes de 9:29 p.m.",
    val pickupItemsCountText: String = "5 artículos",
    val pickupHasVipTipNote: Boolean = true,
    val declineProjectionText: String = "",
    val pauseStoreSwitchChecked: Boolean = false,
    val resultTitle: String = "",
    val resultDetail: String = "",
    val resultIsAccepted: Boolean = false,
    val countdownSeconds: Int = 0,
    val offerTimerSeconds: Int = 45,
    val simulatedOrdersCount: Int = 0
)

data class ChangelogVersionEntry(
    val versionName: String,
    val versionCode: Int,
    val title: String,
    val highlights: List<String>
)
