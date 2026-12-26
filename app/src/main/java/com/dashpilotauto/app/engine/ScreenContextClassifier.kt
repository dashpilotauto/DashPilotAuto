package com.dashpilotauto.app.engine

import java.util.Locale

data class ScreenAnalysis(
    val contextType: ScreenContextType,
    val hasDrinkOrMissingItemsWarning: Boolean,
    val hasOfferSignals: Boolean,
    val offerMetrics: OfferMetrics? = null
)

object ScreenContextClassifier {

    private val offerHeadings = setOf(
        "nueva oferta",
        "nueva entrega",
        "nuevo pedido",
        "new offer",
        "new delivery",
        "new order"
    )

    private val acceptLabels = setOf(
        "aceptar",
        "aceptar oferta",
        "accept",
        "accept offer"
    )

    private val declineLabels = setOf(
        "rechazar",
        "rechazar oferta",
        "decline",
        "decline offer"
    )

    fun analyze(texts: List<String>): ScreenAnalysis {

        val normalized = texts.map {
            it.trim()
                .lowercase(Locale.US)
                .trim('!', '¡', '?', '¿', ' ')
        }.filter { it.isNotBlank() }

        val joined = normalized.joinToString(" ")

        val hasDrinkOrMissing = listOf(
            "bebida",
            "drink",
            "artículos faltantes",
            "missing items"
        ).any { joined.contains(it) }

        val isDeclineModal = listOf(
            "confirmas que quieres rechazar",
            "confirm you want to decline",
            "are you sure you want to decline",
            "confirmar rechazo",
            "reduce el índice de aceptación",
            "decline anyway"
        ).any { joined.contains(it) }

        val isPickupScreen = listOf(
            "orden para",
            "order for",
            "comenzar retiro",
            "start pickup",
            "confirmar recogida",
            "confirmar retiro",
            "confirm pickup",
            "llegaste a tiempo"
        ).any { joined.contains(it) }

        val isChatScreen = listOf(
            "escribe un mensaje",
            "type a message",
            "send a message",
            "enviar mensaje"
        ).any { joined.contains(it) }

        val hasOfferHeading = normalized.any {
            it in offerHeadings
        }

        val hasAcceptLabel = normalized.any {
            it in acceptLabels
        }

        val hasDeclineLabel = normalized.any {
            it in declineLabels
        }

        val metrics = OfferMetricsParser.parse(texts)

        val hasAnyMetric =
            metrics.payout != null ||
                    metrics.miles != null ||
                    metrics.estimatedMinutes != null

        val hasOfferContext =
            hasOfferHeading ||
                    (hasAcceptLabel && hasDeclineLabel && hasAnyMetric)

        val context = when {
            isDeclineModal ->
                ScreenContextType.DECLINE_CONFIRMATION

            isPickupScreen ->
                ScreenContextType.STORE_PICKUP

            isChatScreen ->
                ScreenContextType.CUSTOMER_CHAT

            hasOfferContext ->
                ScreenContextType.INCOMING_OFFER

            else ->
                ScreenContextType.OTHER_SCREEN
        }

        val isOffer = context == ScreenContextType.INCOMING_OFFER

        return ScreenAnalysis(
            contextType = context,
            hasDrinkOrMissingItemsWarning = hasDrinkOrMissing,
            hasOfferSignals = isOffer && hasAnyMetric,
            offerMetrics = if (isOffer) metrics else null
        )
    }
}