package com.dashpilotauto.app.engine

data class BasicFilterSnapshot(
    val minimumPayout: Double? = null,
    val minimumDpm: Double? = null,
    val maximumMiles: Double? = null,
    val maximumMinutes: Int? = null,
    val maximumMinutesPerMile: Double? = null
) {

    fun applyTo(base: FilterProfile): FilterProfile {
        return base.copy(
            id = "saved_basic_filters",
            name = "Filtros guardados",

            minPayoutEnabled = minimumPayout != null,
            minPayoutDollars = minimumPayout ?: 0.0,

            minDollarsPerMileEnabled = minimumDpm != null,
            minDollarsPerMile = minimumDpm ?: 0.0,

            minDollarsPerHourEnabled = false,

            milesRangeEnabled = maximumMiles != null,
            minMiles = 0.0,
            maxMiles = maximumMiles ?: base.maxMiles,

            minutesRangeEnabled = maximumMinutes != null,
            minMinutes = 1,
            maxMinutes = maximumMinutes ?: base.maxMinutes,

            maxMinutesPerMile =
                maximumMinutesPerMile ?: base.maxMinutesPerMile,

            bottleneckCorridors = "",

            stackMinPayoutEnabled = false,
            maxStopsEnabled = false,
            rejectBadStackLegs = false,
            rejectApartmentOrders = false,
            apartmentExtraDollars = 0.0
        )
    }

    fun applyTo(
        base: IndependentFeatureToggles
    ): IndependentFeatureToggles {
        return base.copy(
            bottleneckDetectorEnabled =
                maximumMinutesPerMile != null,

            bottleneckMaxMinPerMileEnabled =
                maximumMinutesPerMile != null,

            highValueOrderRescueEnabled = false,
            instantUnicornEnabled = false,
            hiddenTipDetectorEnabled = false,
            homeReturnRescueEnabled = false,
            safeHomeZoneEnabled = false,
            perStopAuditorEnabled = false,
            noTipShieldEnabled = false,
            rainNightModeEnabled = false,
            shopAndDeliverFilterEnabled = false
        )
    }
}
