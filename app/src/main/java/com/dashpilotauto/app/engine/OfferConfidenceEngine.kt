package com.dashpilotauto.app.engine

enum class OfferReadingStatus {
    NOT_OFFER,
    INCOMPLETE_OR_AMBIGUOUS,
    CONFLICTING,
    COMPLETE_UNVERIFIED
}

data class OfferConfidenceResult(
    val context: ScreenContextType,
    val status: OfferReadingStatus,
    val metrics: OfferMetrics?,
    val parsedOffer: ParsedOffer?,
    val missingFields: List<String>,
    val warnings: List<String>
) {
    val recognizedFields: Int
        get() {
            val data = metrics ?: return 0

            return listOf(
                data.payout,
                data.miles,
                data.estimatedMinutes
            ).count { it != null }
        }

    // Porcentaje de campos disponibles, no probabilidad.
    val coveragePercent: Int
        get() = recognizedFields * 100 / 3

    val canEvaluateFinancialMetrics: Boolean
        get() = status == OfferReadingStatus.COMPLETE_UNVERIFIED
}

object OfferConfidenceEngine {

    fun analyze(texts: List<String>): OfferConfidenceResult {

        val screen = ScreenContextClassifier.analyze(texts)

        if (screen.contextType != ScreenContextType.INCOMING_OFFER) {
            return OfferConfidenceResult(
                context = screen.contextType,
                status = OfferReadingStatus.NOT_OFFER,
                metrics = null,
                parsedOffer = null,
                missingFields = emptyList(),
                warnings = listOf(
                    "La pantalla no está clasificada como oferta."
                )
            )
        }

        val metrics = screen.offerMetrics
            ?: OfferMetricsParser.parse(texts)

        val parsed = DoorDashParser.parseOffer(texts)

        val missing = metrics.missingFields

        val hasConflict = parsed != null && (
                parsed.totalPayout != metrics.payout ||
                        parsed.totalMiles != metrics.miles ||
                        parsed.estimatedMinutes != metrics.estimatedMinutes ||
                        parsed.reportedStopsCount != metrics.stopsCount ||
                        parsed.reportedOrdersCount != metrics.ordersCount
                )

        val status = when {

            hasConflict ->
                OfferReadingStatus.CONFLICTING

            metrics.hasCompleteMetrics && parsed == null ->
                OfferReadingStatus.CONFLICTING

            !metrics.hasCompleteMetrics ->
                OfferReadingStatus.INCOMPLETE_OR_AMBIGUOUS

            else ->
                OfferReadingStatus.COMPLETE_UNVERIFIED
        }

        val warnings = buildList {

            if (missing.isNotEmpty()) {
                add(
                    "Campos ausentes o ambiguos: " +
                            missing.joinToString(", ")
                )
            }

            if (status == OfferReadingStatus.CONFLICTING) {
                add("Inconsistencia entre los motores de lectura.")
            }

            if (metrics.stopsCount == null) {
                add("Número de paradas desconocido.")
            }

            if (metrics.ordersCount == null) {
                add("Número de pedidos desconocido.")
            }

            if (parsed?.merchantName.isNullOrBlank()) {
                add("Comercio no identificado.")
            }

            if (parsed?.addressLine.isNullOrBlank()) {
                add("Dirección no identificada.")
            }
        }

        return OfferConfidenceResult(
            context = screen.contextType,
            status = status,
            metrics = metrics,
            parsedOffer = parsed,
            missingFields = missing,
            warnings = warnings
        )
    }
}