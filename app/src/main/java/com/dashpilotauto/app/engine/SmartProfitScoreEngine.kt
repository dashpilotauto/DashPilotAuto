package com.dashpilotauto.app.engine

import kotlin.math.roundToInt

data class SmartProfitTargets(
    val name: String,
    val minimumPay: Double? = null,
    val minimumDpm: Double? = null,
    val minimumDph: Double? = null,
    val maximumMiles: Double? = null,
    val maximumMinutes: Int? = null,
    val minimumMiles: Double? = null,
    val minimumMinutes: Int? = null,
    val maximumMinutesPerMile: Double? = null,
    val minimumNet: Double? = null
)

data class SmartProfitRule(
    val label: String,
    val actual: Double?,
    val target: Double,
    val passed: Boolean?
)

data class SmartProfitReport(
    val score: Int?,
    val projectedMiles: Double?,
    val projectedMinutes: Int?,
    val dollarsPerMile: Double?,
    val dollarsPerHour: Double?,
    val operatingCost: Double?,
    val estimatedNet: Double?,
    val rules: List<SmartProfitRule>
) {
    val passed: Int
        get() = rules.count { it.passed == true }

    val failed: Int
        get() = rules.count { it.passed == false }

    val unknown: Int
        get() = rules.count { it.passed == null }

    val verdict: String
        get() = when {
            failed > 0 -> "No cumple todos los criterios"
            unknown > 0 || score == null ->
                "Información insuficiente"
            else -> "Cumple los criterios analizados"
        }
}

object SmartProfitScoreEngine {

    val presets = listOf(
        SmartProfitTargets(
            "Desayuno", 6.0, 1.75, 22.0, 6.0, 30
        ),
        SmartProfitTargets(
            "Equilibrado", 7.5, 2.0, 25.0, 8.0, 35
        ),
        SmartProfitTargets(
            "Cena PRO", 10.0, 2.25, 30.0, 10.0, 40
        ),
        SmartProfitTargets(
            "Distancia corta", 6.0, 2.5, 24.0, 4.0, 25
        ),
        SmartProfitTargets(
            "Lluvia", 9.0, 2.5, 30.0, 6.0, 30
        ),
        SmartProfitTargets(
            "Cierre", 7.0, 2.0, 24.0, 4.0, 25
        )
    )

    private fun nonNegative(value: Double?): Double? =
        value?.takeIf { it.isFinite() && it >= 0.0 }

    private fun positive(value: Double?): Double? =
        value?.takeIf { it.isFinite() && it > 0.0 }

    fun analyze(
        payout: Double?,
        miles: Double?,
        minutes: Int?,
        costPerMile: Double?,
        targets: SmartProfitTargets,
        extraMiles: Double = 0.0,
        extraMinutes: Int = 0
    ): SmartProfitReport {

        val pay = positive(payout)

        val distance = if (
            positive(miles) != null &&
            nonNegative(extraMiles) != null
        ) {
            positive(miles!! + extraMiles)
        } else null

        val time = if (
            minutes != null && minutes > 0 &&
            extraMinutes >= 0
        ) {
            (minutes.toLong() + extraMinutes)
                .takeIf { it <= Int.MAX_VALUE }
                ?.toInt()
        } else null

        val dpm = if (pay != null && distance != null) {
            nonNegative(pay / distance)
        } else null

        val dph = if (pay != null && time != null) {
            nonNegative(pay / time * 60.0)
        } else null

        val rate = nonNegative(costPerMile)

        val expense = if (rate != null && distance != null) {
            nonNegative(rate * distance)
        } else null

        val net = if (pay != null && expense != null) {
            (pay - expense).takeIf { it.isFinite() }
        } else null

        val minutesPerMile = if (
            time != null && distance != null
        ) {
            positive(time / distance)
        } else null

        val rules = mutableListOf<SmartProfitRule>()

        fun minimum(
            label: String,
            actual: Double?,
            threshold: Double?
        ) {
            if (threshold == null) return

            val valid = actual != null &&
                actual.isFinite() &&
                threshold.isFinite() &&
                threshold >= 0

            rules.add(
                SmartProfitRule(
                    label = label,
                    actual = actual,
                    target = threshold,
                    passed = if (valid) {
                        actual!! >= threshold
                    } else null
                )
            )
        }

        fun maximum(
            label: String,
            actual: Double?,
            threshold: Double?
        ) {
            if (threshold == null) return

            val valid = actual != null &&
                actual.isFinite() &&
                threshold.isFinite() &&
                threshold >= 0

            rules.add(
                SmartProfitRule(
                    label = label,
                    actual = actual,
                    target = threshold,
                    passed = if (valid) {
                        actual!! <= threshold
                    } else null
                )
            )
        }

        minimum("Pago mínimo", pay, targets.minimumPay)
        minimum("Pago por milla", dpm, targets.minimumDpm)
        minimum("Pago por hora", dph, targets.minimumDph)
        minimum("Millas mínimas", distance, targets.minimumMiles)

        minimum(
            "Minutos mínimos",
            time?.toDouble(),
            targets.minimumMinutes?.toDouble()
        )

        maximum(
            "Distancia máxima",
            distance,
            targets.maximumMiles
        )

        maximum(
            "Tiempo máximo",
            time?.toDouble(),
            targets.maximumMinutes?.toDouble()
        )

        maximum(
            "Minutos por milla",
            minutesPerMile,
            targets.maximumMinutesPerMile
        )

        minimum("Beneficio neto mínimo", net, targets.minimumNet)

        // Una configuración contradictoria no puede aprobar.
        if (
            targets.minimumMiles != null &&
            targets.maximumMiles != null &&
            targets.minimumMiles > targets.maximumMiles
        ) {
            rules.add(
                SmartProfitRule(
                    "Rango de millas contradictorio",
                    targets.minimumMiles,
                    targets.maximumMiles,
                    false
                )
            )
        }

        if (
            targets.minimumMinutes != null &&
            targets.maximumMinutes != null &&
            targets.minimumMinutes > targets.maximumMinutes
        ) {
            rules.add(
                SmartProfitRule(
                    "Rango de tiempo contradictorio",
                    targets.minimumMinutes.toDouble(),
                    targets.maximumMinutes.toDouble(),
                    false
                )
            )
        }

        val components = listOf(
            Triple(pay, targets.minimumPay, 25.0),
            Triple(dpm, targets.minimumDpm, 40.0),
            Triple(dph, targets.minimumDph, 35.0)
        ).filter { (_, threshold, _) ->
            threshold != null &&
                threshold.isFinite() &&
                threshold > 0.0
        }

        val complete = pay != null &&
            distance != null &&
            time != null &&
            dpm != null && dph != null &&
            rules.none { it.passed == null }

        val score = if (
            complete &&
            components.isNotEmpty()
        ) {

            val totalWeight = components.sumOf { it.third }

            val points = components.sumOf {
                (actual, threshold, weight) ->

                ((actual ?: 0.0) / threshold!!)
                    .coerceIn(0.0, 1.0) * weight
            }

            (points / totalWeight * 100.0)
                .roundToInt()
                .coerceIn(0, 100)

        } else null

        return SmartProfitReport(
            score = score,
            projectedMiles = distance,
            projectedMinutes = time,
            dollarsPerMile = dpm,
            dollarsPerHour = dph,
            operatingCost = expense,
            estimatedNet = net,
            rules = rules
        )
    }
}
