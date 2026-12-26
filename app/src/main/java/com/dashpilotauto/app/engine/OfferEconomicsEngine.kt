package com.dashpilotauto.app.engine

data class OfferEconomics(
    val grossPayout: Double?,
    val offerMiles: Double?,
    val offerMinutes: Int?,
    val grossDollarsPerMile: Double?,
    val grossDollarsPerHour: Double?,
    val minutesPerMile: Double?,
    val projectedMiles: Double?,
    val projectedMinutes: Int?,
    val projectedGrossDollarsPerMile: Double?,
    val projectedGrossDollarsPerHour: Double?,
    val estimatedOperatingCost: Double?,
    val estimatedNet: Double?,
    val netDollarsPerMile: Double?,
    val netDollarsPerHour: Double?
)

object OfferEconomicsEngine {

    fun calculate(
        payout: Double?,
        miles: Double?,
        minutes: Int?,
        additionalMiles: Double = 0.0,
        additionalMinutes: Int = 0,
        costPerMile: Double? = null
    ): OfferEconomics {

        val safePayout = payout?.takeIf {
            it.isFinite() && it >= 0.0
        }

        val safeMiles = miles?.takeIf {
            it.isFinite() && it > 0.0
        }

        val safeMinutes = minutes?.takeIf {
            it > 0
        }

        val safeCostPerMile = costPerMile?.takeIf {
            it.isFinite() && it >= 0.0
        }

        val projectedMiles =
            if (
                safeMiles != null &&
                additionalMiles.isFinite() &&
                additionalMiles >= 0.0
            ) {
                (safeMiles + additionalMiles)
                    .takeIf { it.isFinite() }
            } else {
                null
            }

        val projectedMinutes =
            if (safeMinutes != null && additionalMinutes >= 0) {
                (safeMinutes.toLong() + additionalMinutes.toLong())
                    .takeIf { it <= Int.MAX_VALUE.toLong() }
                    ?.toInt()
            } else {
                null
            }

        val operatingCost =
            if (
                projectedMiles != null &&
                safeCostPerMile != null
            ) {
                (projectedMiles * safeCostPerMile)
                    .takeIf { it.isFinite() }
            } else {
                null
            }

        val net =
            if (safePayout != null && operatingCost != null) {
                (safePayout - operatingCost)
                    .takeIf { it.isFinite() }
            } else {
                null
            }

        return OfferEconomics(

            grossPayout = safePayout,
            offerMiles = safeMiles,
            offerMinutes = safeMinutes,

            grossDollarsPerMile = divide(
                safePayout,
                safeMiles
            ),

            grossDollarsPerHour = divide(
                safePayout,
                safeMinutes?.toDouble(),
                60.0
            ),

            minutesPerMile = divide(
                safeMinutes?.toDouble(),
                safeMiles
            ),

            projectedMiles = projectedMiles,
            projectedMinutes = projectedMinutes,

            projectedGrossDollarsPerMile = divide(
                safePayout,
                projectedMiles
            ),

            projectedGrossDollarsPerHour = divide(
                safePayout,
                projectedMinutes?.toDouble(),
                60.0
            ),

            estimatedOperatingCost = operatingCost,
            estimatedNet = net,

            netDollarsPerMile = divide(
                net,
                projectedMiles
            ),

            netDollarsPerHour = divide(
                net,
                projectedMinutes?.toDouble(),
                60.0
            )
        )
    }

    private fun divide(
        numerator: Double?,
        denominator: Double?,
        multiplier: Double = 1.0
    ): Double? {

        if (numerator == null || denominator == null) {
            return null
        }

        if (
            !numerator.isFinite() ||
            !denominator.isFinite() ||
            denominator <= 0.0
        ) {
            return null
        }

        return (numerator / denominator * multiplier)
            .takeIf { it.isFinite() }
    }
}