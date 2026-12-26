package com.dashpilotauto.app.engine

data class OfferMetrics(
    val payout: Double?,
    val miles: Double?,
    val estimatedMinutes: Int?,
    val stopsCount: Int?,
    val ordersCount: Int?
) {
    private val economics = OfferEconomicsEngine.calculate(
        payout = payout,
        miles = miles,
        minutes = estimatedMinutes
    )

    val dollarsPerMile: Double?
        get() = economics.grossDollarsPerMile

    val dollarsPerHour: Double?
        get() = economics.grossDollarsPerHour

    val missingFields: List<String>
        get() = buildList {
            if (payout == null) add("Pago")
            if (miles == null) add("Millas")
            if (estimatedMinutes == null) add("Tiempo")
        }

    val hasCompleteMetrics: Boolean
        get() = missingFields.isEmpty()
}

object OfferMetricsParser {

    private val payoutRegex = Regex(
        """(?<![-\d])\$\s*(\d+(?:[.,]\d{1,2})?)(?![\d.,])"""
    )

    private val milesRegex = Regex(
        """(?<![-\d.,:])(\d+(?:[.,]\d+)?)\s*(?:millas?|miles?|mi)\b""",
        RegexOption.IGNORE_CASE
    )

    private val minutesRegex = Regex(
        """(?<![-\d.,:])(\d+)\s*(?:minutos?|minutes?|mins?|min)\b""",
        RegexOption.IGNORE_CASE
    )

    private val stopsRegex = Regex(
        """(?<![-\d.,])(\d+)\s*(?:paradas?|stops?)\b""",
        RegexOption.IGNORE_CASE
    )

    private val ordersRegex = Regex(
        """(?<![-\d.,])(\d+)\s*(?:pedidos?|orders?|órdenes|orden)\b""",
        RegexOption.IGNORE_CASE
    )

    private val excludedPayoutRegex = Regex(
        """^\s*(?:propinas?|tips?|pago base|base pay|bonos?|bonus|peak pay)\b|este dash|this dash|ganancias de hoy|today's earnings""",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawTexts: List<String>): OfferMetrics {

        val lines = rawTexts
            .map {
                it.replace('\u00A0', ' ')
                    .replace('\u202F', ' ')
                    .trim()
            }
            .filter { it.isNotBlank() }

        val payoutLines = lines.filterNot {
            excludedPayoutRegex.containsMatchIn(it)
        }

        return OfferMetrics(
            payout = extractDecimal(payoutLines, payoutRegex),
            miles = extractDecimal(lines, milesRegex),
            estimatedMinutes = extractInteger(lines, minutesRegex),
            stopsCount = extractInteger(lines, stopsRegex),
            ordersCount = extractInteger(lines, ordersRegex)
        )
    }

    private fun extractDecimal(
        texts: List<String>,
        regex: Regex
    ): Double? {
        return texts.asSequence()
            .flatMap { regex.findAll(it) }
            .mapNotNull { match ->
                match.groupValues[1]
                    .replace(',', '.')
                    .toDoubleOrNull()
                    ?.takeIf {
                        it.isFinite() && it > 0.0
                    }
            }
            .distinct()
            .toList()
            .singleOrNull()
    }

    private fun extractInteger(
        texts: List<String>,
        regex: Regex
    ): Int? {
        return texts.asSequence()
            .flatMap { regex.findAll(it) }
            .mapNotNull { match ->
                match.groupValues[1]
                    .toIntOrNull()
                    ?.takeIf { it > 0 }
            }
            .distinct()
            .toList()
            .singleOrNull()
    }
}