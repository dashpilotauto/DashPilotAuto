package com.dashpilotauto.app.engine

import java.text.Normalizer
import java.util.Locale

enum class DeliveryObservedStage(val label: String) {
    UNKNOWN("Sin etapa confirmada"),
    ARRIVED_STORE("Llegada al restaurante"),
    WAITING_ORDER("Esperando pedido"),
    PICKED_UP("Pedido recogido"),
    EN_ROUTE("En camino"),
    ACCESS_NOTICE("Posible necesidad de acceso"),
    LOCATION_ISSUE("Posible problema de ubicacion"),
    DELIVERED("Entrega completada"),
    ARRIVED_DESTINATION("Llegada al destino")
}

data class DeliveryStageObservation(
    val stage: DeliveryObservedStage,
    val chatHint: Boolean,
    val ambiguous: Boolean,
    val candidates: Set<DeliveryObservedStage>
)

object DeliveryStageDetectionEngine {

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.', '!', '?')

    private val labels = mapOf(
        DeliveryObservedStage.ARRIVED_STORE to setOf(
            "llegaste a la tienda",
            "ya llegaste al restaurante",
            "you've arrived at the store",
            "you have arrived at the restaurant"
        ),
        DeliveryObservedStage.WAITING_ORDER to setOf(
            "pedido en preparacion",
            "esperando el pedido",
            "order is being prepared",
            "waiting for order"
        ),
        DeliveryObservedStage.PICKED_UP to setOf(
            "recogida confirmada",
            "pedido recogido",
            "pickup confirmed",
            "order picked up"
        ),
        DeliveryObservedStage.EN_ROUTE to setOf(
            "en camino al cliente",
            "en camino al destino",
            "on the way to customer",
            "heading to customer"
        ),
        DeliveryObservedStage.ACCESS_NOTICE to setOf(
            "se requiere codigo de acceso",
            "codigo de acceso requerido",
            "access code required",
            "gate code required"
        ),
        DeliveryObservedStage.LOCATION_ISSUE to setOf(
            "problema de ubicacion reportado",
            "location issue reported"
        ),
        DeliveryObservedStage.DELIVERED to setOf(
            "entrega completada",
            "pedido entregado",
            "delivery completed",
            "order delivered"
        ),
        DeliveryObservedStage.ARRIVED_DESTINATION to setOf(
            "llegaste al destino",
            "has llegado al cliente",
            "you've arrived at the customer"
        )
    )

    fun detect(texts: List<String>): DeliveryStageObservation {

        val normalized = texts.map(::normalize).toSet()

        val chat = normalized.any {
            it in setOf(
                "chat", "mensaje", "message",
                "enviar mensaje", "send message",
                "message customer", "mensaje al cliente",
                "type a message", "escribir mensaje"
            )
        }

        val offerScreen =
            normalized.any { it in setOf("accept", "aceptar") } &&
            normalized.any { it in setOf("decline", "rechazar") }

        if (offerScreen) {
            return DeliveryStageObservation(
                DeliveryObservedStage.UNKNOWN,
                false,
                false,
                emptySet()
            )
        }

        val matched = labels.filter { (_, markers) ->
            normalized.any { it in markers }
        }.keys.toMutableSet()

        if (
            DeliveryObservedStage.ARRIVED_STORE in matched &&
            DeliveryObservedStage.WAITING_ORDER in matched
        ) {
            matched.remove(DeliveryObservedStage.ARRIVED_STORE)
        }

        return DeliveryStageObservation(
            stage = if (matched.size == 1) {
                matched.first()
            } else {
                DeliveryObservedStage.UNKNOWN
            },
            chatHint = chat,
            ambiguous = matched.size > 1,
            candidates = matched.toSet()
        )
    }
}
