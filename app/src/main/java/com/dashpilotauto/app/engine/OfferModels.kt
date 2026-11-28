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
    val rawTexts: List<String>
) {
    val dollarsPerMile: Double?
        get() {
            val payout = totalPayout ?: return null
            val miles = totalMiles ?: return null
            if (miles <= 0.0) return null
            return payout / miles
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

data class FilterProfile(
    val id: String,
    val name: String,
    val minPayoutDollars: Double = 7.50,
    val minDollarsPerMile: Double = 1.80,
    val minMiles: Double = 1.0,
    val maxMiles: Double = 500.0,
    val minMinutes: Int = 1,
    val maxMinutes: Int = 500,
    val apartmentExtraDollars: Double = 2.00,
    val rejectApartmentOrders: Boolean = false,
    val rejectBadStackLegs: Boolean = true,
    val arFloorPercent: Int = 25,
    val blockDeclineIfArDropsBelowFloor: Boolean = true,
    val allowDeclineWhenArStaysSame: Boolean = true,
    val autoAcceptEnabled: Boolean = true,
    val autoDeclineEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val activeWindowLabel: String = "Todo el día"
)

data class GateRecord(
    val id: String,
    val address: String,
    val gateCode: String,
    val notes: String,
    val timestampMillis: Long
)

data class EvaluationResult(
    val decision: DecisionAction,
    val reason: String,
    val offer: ParsedOffer?
)