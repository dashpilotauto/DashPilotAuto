package com.dashpilotauto.app.engine

import java.util.Locale

data class ScreenAnalysis(
    val contextType: ScreenContextType,
    val hasDrinkOrMissingItemsWarning: Boolean,
    val hasOfferSignals: Boolean
)

object ScreenContextClassifier {

    fun analyze(texts: List<String>): ScreenAnalysis {
        if (texts.isEmpty()) {
            return ScreenAnalysis(
                contextType = ScreenContextType.OTHER_SCREEN,
                hasDrinkOrMissingItemsWarning = false,
                hasOfferSignals = false
            )
        }

        val joined = texts.joinToString(" ").lowercase(Locale.US)

        val hasDrinkOrMissing = joined.contains("bebida") ||
                joined.contains("drink") ||
                joined.contains("artículos faltantes") ||
                joined.contains("missing items")

        val isDeclineModal = joined.contains("confirmas que quieres rechazar") ||
                joined.contains("confirm you want to decline") ||
                joined.contains("reduce el índice de aceptación") ||
                joined.contains("no reduce el índice de aceptación") ||
                joined.contains("rechazar oferta") ||
                joined.contains("confirmar rechazo")

        val isPickupScreen = joined.contains("orden para") ||
                joined.contains("order for") ||
                joined.contains("comenzar retiro") ||
                joined.contains("start pickup") ||
                joined.contains("confirmar recogida") ||
                joined.contains("llegaste a tiempo") ||
                Regex("""\b\d+\s*(art[íi]culos?|items?)\b""").containsMatchIn(joined)

        val isChatScreen = (joined.contains("escribe un mensaje") ||
                joined.contains("send a message") ||
                joined.contains("type a message") ||
                joined.contains("enviar mensaje")) &&
                !isPickupScreen

        val hasDistanceOrTime = Regex("""\b\d+(\.\d+)?\s*(mi|miles?)\b""").containsMatchIn(joined) &&
                Regex("""\b\d+\s*(min|mins?|minutes?)\b""").containsMatchIn(joined)
        val hasPayout = Regex("""\$\s*\d+(?:\.\d{1,2})?""").containsMatchIn(joined)
        val hasOfferSignals = hasPayout && hasDistanceOrTime && !isPickupScreen && !isChatScreen && !isDeclineModal

        val contextType = when {
            isDeclineModal -> ScreenContextType.DECLINE_CONFIRMATION
            hasOfferSignals -> ScreenContextType.INCOMING_OFFER
            isPickupScreen -> ScreenContextType.STORE_PICKUP
            isChatScreen -> ScreenContextType.CUSTOMER_CHAT
            else -> ScreenContextType.OTHER_SCREEN
        }

        return ScreenAnalysis(
            contextType = contextType,
            hasDrinkOrMissingItemsWarning = hasDrinkOrMissing,
            hasOfferSignals = hasOfferSignals
        )
    }
}