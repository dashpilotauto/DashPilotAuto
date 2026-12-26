package com.dashpilotauto.app.engine

import com.dashpilotauto.app.data.BubbleLiveOfferState

/**
 * Telemetria de solo lectura para la interfaz flotante.
 * La cobertura de datos no representa certeza de lectura.
 */
data class BubbleOfferTelemetry(
    val payout: Double?,
    val miles: Double?,
    val minutes: Int?,
    val dollarsPerMile: Double?,
    val dollarsPerHour: Double?,
    val minutesPerMile: Double?
) {

    val availableFields: Int
        get() =
            (if (payout != null) 1 else 0) +
            (if (miles != null) 1 else 0) +
            (if (minutes != null) 1 else 0)

    val hasCompleteMetrics: Boolean
        get() = availableFields == 3

    companion object {

        fun from(state: BubbleLiveOfferState): BubbleOfferTelemetry {

            val payout = state.payout.takeIf {
                state.hasOffer && it.isFinite() && it > 0.0
            }

            val miles = state.miles.takeIf {
                state.hasOffer && it.isFinite() && it > 0.0
            }

            val minutes = state.minutes.takeIf {
                state.hasOffer && it > 0
            }

            val economics = OfferEconomicsEngine.calculate(
                payout = payout,
                miles = miles,
                minutes = minutes
            )

            return BubbleOfferTelemetry(
                payout = payout,
                miles = miles,
                minutes = minutes,
                dollarsPerMile = economics.grossDollarsPerMile,
                dollarsPerHour = economics.grossDollarsPerHour,
                minutesPerMile = economics.minutesPerMile
            )
        }
    }
}
