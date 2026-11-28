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

enum class SimulationStage {
    IDLE,
    OFFER_RINGING,
    DECLINE_CONFIRM_MODAL,
    RESULT_BANNER,
    WAITING_NEXT_10S
}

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
    val simulatedCurrentAr: Int? = null,
    val simulatedProjectedAr: Int? = null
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
    val bubbleExpansionEnabled: Boolean = true,
    val oneTapGateCopyEnabled: Boolean = true,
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
    val hiddenTipDetectorEnabled: Boolean = true,
    val arStreakShieldEnabled: Boolean = true,
    val mazeComplexAlertEnabled: Boolean = true
)

data class FilterProfile(
    val id: String,
    val name: String,
    val minPayoutDollars: Double = 7.50,
    val minDollarsPerMile: Double = 1.80,
    val minDollarsPerHour: Double = 18.0,
    val minMiles: Double = 1.0,
    val maxMiles: Double = 500.0,
    val minMinutes: Int = 1,
    val maxMinutes: Int = 500,
    val maxStops: Int = 500,
    val maxMinutesPerMile: Double = 6.5,
    val apartmentExtraDollars: Double = 2.00,
    val rejectApartmentOrders: Boolean = false,
    val rejectBadStackLegs: Boolean = true,
    val requireBoostOrPlatinum: Boolean = false,
    val arFloorPercent: Int = 25,
    val arTargetLevelPercent: Int = 30,
    val blockDeclineIfArDropsBelowFloor: Boolean = true,
    val allowDeclineWhenArStaysSame: Boolean = true,
    val autoAcceptEnabled: Boolean = true,
    val autoDeclineEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val bubbleBadgeDurationSeconds: Int = 4,
    val safeHomeZoneKeyword: String = "Plano",
    val homeReturnMinDollarsPerMile: Double = 1.15,
    val scheduleStartHour: Int = 11,
    val scheduleEndHour: Int = 22,
    val shiftEndHour: Int = 22,
    val endOfShiftMaxMiles: Double = 5.0,
    val hiddenTipMinPayout: Double = 6.50,
    val hiddenTipMerchants: String = "Jet's Pizza,Zalat Pizza,Chipotle,Chili's,Outback,Cheesecake Factory",
    val bottleneckCorridors: String = "Central Expy,LBJ,Northwest Hwy,I-35E",
    val blockedMerchantsOrZones: String = "",
    val activeWindowLabel: String = "Todo el día"
)

data class GateRecord(
    val id: String,
    val address: String,
    val gateCode: String,
    val notes: String,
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
    val stage: SimulationStage = SimulationStage.IDLE,
    val currentOffer: ParsedOffer? = null,
    val declineProjectionText: String = "",
    val resultTitle: String = "",
    val resultDetail: String = "",
    val resultIsAccepted: Boolean = false,
    val countdownSeconds: Int = 0,
    val simulatedOrdersCount: Int = 0
)
