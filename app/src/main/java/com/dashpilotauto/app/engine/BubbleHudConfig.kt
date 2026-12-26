package com.dashpilotauto.app.engine

import java.util.Locale

enum class CompactMetricMode(
    val label: String
) {
    DISTANCE_TIME("Distancia y tiempo"),
    DOLLARS_PER_MILE("Pago por milla"),
    DOLLARS_PER_HOUR("Pago por hora"),
    DISTANCE_ONLY("Solo distancia"),
    PRICE_ONLY("Solo precio")
}

data class BubbleHudConfig(
    val compactMode: CompactMetricMode =
        CompactMetricMode.DISTANCE_TIME,

    val showDistance: Boolean = true,
    val showHourly: Boolean = true,
    val showOperatingCost: Boolean = false,
    val showEstimatedNet: Boolean = false,
    val costPerMile: Double? = null
) {

    fun compactText(
        telemetry: BubbleOfferTelemetry,
        showTime: Boolean = true
    ): String {

        return when (compactMode) {

            CompactMetricMode.DISTANCE_TIME -> {

                val values = buildList {

                    telemetry.miles?.let {
                        add(
                            String.format(
                                Locale.US,
                                "%.1fmi",
                                it
                            )
                        )
                    }

                    if (showTime) {
                        telemetry.minutes?.let {
                            add("${it}m")
                        }
                    }
                }

                values.joinToString("·")
                    .ifBlank { "Sin datos" }
            }

            CompactMetricMode.DOLLARS_PER_MILE ->
                telemetry.dollarsPerMile?.let {
                    String.format(
                        Locale.US,
                        "$%.2f/mi",
                        it
                    )
                } ?: "Sin datos"

            CompactMetricMode.DOLLARS_PER_HOUR ->
                telemetry.dollarsPerHour?.let {
                    String.format(
                        Locale.US,
                        "$%.2f/h",
                        it
                    )
                } ?: "Sin datos"

            CompactMetricMode.DISTANCE_ONLY ->
                telemetry.miles?.let {
                    String.format(
                        Locale.US,
                        "%.1fmi",
                        it
                    )
                } ?: "Sin datos"

            CompactMetricMode.PRICE_ONLY -> ""
        }
    }

    fun economics(
        telemetry: BubbleOfferTelemetry
    ): OfferEconomics {

        return OfferEconomicsEngine.calculate(
            payout = telemetry.payout,
            miles = telemetry.miles,
            minutes = telemetry.minutes,
            costPerMile = costPerMile?.takeIf {
                it.isFinite() && it >= 0.0
            }
        )
    }

    companion object {

        fun parseCost(text: String): Double? {

            return text.trim()
                .replace(",", ".")
                .toDoubleOrNull()
                ?.takeIf {
                    it.isFinite() && it >= 0.0
                }
        }
    }
}
