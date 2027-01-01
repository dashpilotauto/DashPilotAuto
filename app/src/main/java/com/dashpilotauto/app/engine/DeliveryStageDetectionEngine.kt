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
    ARRIVED_DESTINATION("Llegada al destino"),
    TO_STORE("Trayecto hacia restaurante"),
    NAVIGATION("Navegacion activa"),
    RECEIPT_SCAN("Verificacion de recibo"),
    DELIVERY_CONTEXT("Contexto de entrega al cliente"),
    DELIVERY_CHECKLIST("Verificacion de entrega"),
    PHOTO_PENDING("Proceso de fotografia"),
    FINALIZATION_PENDING("Finalizacion pendiente")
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
            "you've arrived at the customer", "you have arrived at the customer",
            "you have arrived at your destination", "has llegado al destino", "llegaste a la ubicacion del cliente"
        )
    )

    fun detect(texts: List<String>, realVariants: Boolean = false): DeliveryStageObservation {

        val normalized = (if (realVariants) texts.flatMap { it.lines().map { line -> DoorDashLabels.clean(line) } + it } else texts).map(::normalize).toSet()

        val chat = normalized.any {
            it in setOf(
                "chat", "mensaje", "message",
                "enviar mensaje", "send message",
                "message customer", "mensaje al cliente",
                "type a message", "escribir mensaje"
            )
        }

        val offerScreen = if (realVariants) {
            texts.any(RealButtonSemantics::isAccept) && texts.any(RealButtonSemantics::isDecline)
        } else {
            normalized.any { it in setOf("accept", "aceptar") } &&
                normalized.any { it in setOf("decline", "rechazar") }
        }

        if (offerScreen) {
            return DeliveryStageObservation(
                DeliveryObservedStage.UNKNOWN,
                false,
                false,
                emptySet()
            )
        }

        // PRO: patrones observados en capturas de DoorDash.

        fun exact(value: String): Boolean =
            normalize(value) in normalized

        fun prefix(value: String): Boolean {
            val name = normalize(value)
            return normalized.any {
                it == name || it.startsWith(name + " ") || (realVariants && it.startsWith(name + ":"))
            }
        }

        val pickupHeader =
            prefix("recoger desde") ||
            prefix("pick up from") || (realVariants && (prefix("pickup from") || prefix("recoger en")))

        val arrivalButton =
            exact("llegue a la tienda") ||
            exact("arrived at store") || (realVariants && (exact("i arrived at the store") || exact("llegue al restaurante")))

        val directions = normalized.any { RouteLaunchProEngine.isDirectionsLabel(it) }

        val pickupOrderHeader =
            prefix("orden para") ||
            prefix("order for") || (realVariants && prefix("pedido para"))

        val receiptButton =
            exact("escanear recibo") ||
            exact("scan receipt") || (realVariants && (exact("escanear el recibo") || exact("comenzar retiro") || exact("start pickup") || exact("iniciar retiro") || exact("comenzar recogida") || exact("begin pickup") || exact("confirmar recogida") || exact("confirm pickup") || exact("confirmar orden") || exact("confirm order") || exact("confirmar pedido") || exact("confirmar retiro")))

        val deliveryHeader =
            prefix("entregar a") ||
            prefix("deliver to") || (realVariants && (prefix("entrega para") || prefix("entrega a")))

        val continueButton =
            exact("continuar") ||
            exact("continue")

        val verifyDelivery =
            exact("verificar que sea la orden correcta") ||
            exact("verify correct order")

        val photoInstruction =
            exact("toma una foto de la ubicacion de entrega") ||
            exact("take a photo of the delivery location")

        val completeButton =
            exact("completar entrega") ||
            exact("complete delivery")

        val cameraTitle =
            exact("tomar foto") ||
            exact("take photo")

        val scanReceiptScreen =
            exact("escanear el nombre del cliente") ||
            exact("scan customer name")

        val confirmedArrival =
            exact("llegaste a tiempo") ||
            exact("you arrived on time") || (realVariants && (prefix("llegaste a tiempo") || prefix("you arrived on time")))

        val navigationScreen =
            (
                exact("llegando pronto") ||
                exact("arriving soon") || (realVariants && (
                    prefix("llegando a") || prefix("arriving at") ||
                    normalized.any { it == "mph" || it == "km/h" || it.endsWith(" mph") || it.endsWith(" km/h") } ||
                    prefix("hacia")
                ))
            ) &&
            (
                exact("salir") ||
                exact("exit")
            )

        if (realVariants && directions && pickupHeader && deliveryHeader) {
            return DeliveryStageObservation(DeliveryObservedStage.UNKNOWN, chat, true,
                setOf(DeliveryObservedStage.TO_STORE, DeliveryObservedStage.DELIVERY_CONTEXT))
        }
        val realScreenStage = when {

            scanReceiptScreen ->
                DeliveryObservedStage.RECEIPT_SCAN

            verifyDelivery && completeButton ->
                DeliveryObservedStage.FINALIZATION_PENDING

            verifyDelivery && photoInstruction ->
                DeliveryObservedStage.DELIVERY_CHECKLIST

            pickupHeader && (arrivalButton || (realVariants && directions)) && (directions || realVariants) ->
                DeliveryObservedStage.TO_STORE

            pickupOrderHeader &&
                (receiptButton || (realVariants && confirmedArrival)) && (confirmedArrival || (realVariants && chat)) ->
                DeliveryObservedStage.ARRIVED_STORE

            realVariants && navigationScreen ->
                DeliveryObservedStage.NAVIGATION

            realVariants && deliveryHeader && continueButton && !navigationScreen &&
                normalized.any { it in labels.getValue(DeliveryObservedStage.ARRIVED_DESTINATION) } ->
                DeliveryObservedStage.ARRIVED_DESTINATION

            deliveryHeader && (continueButton || (realVariants && directions)) && (directions || (realVariants && chat)) ->
                DeliveryObservedStage.DELIVERY_CONTEXT

            navigationScreen ->
                DeliveryObservedStage.NAVIGATION

            cameraTitle ->
                DeliveryObservedStage.PHOTO_PENDING

            else -> null
        }

        if (realScreenStage != null) {

            val conflictingCompletion = normalized.any {
                it in setOf(
                    "delivery completed",
                    "entrega completada",
                    "order delivered",
                    "pedido entregado"
                )
            }

            if (conflictingCompletion) {
                return DeliveryStageObservation(
                    stage = DeliveryObservedStage.UNKNOWN,
                    chatHint = chat,
                    ambiguous = true,
                    candidates = setOf(
                        realScreenStage,
                        DeliveryObservedStage.DELIVERED
                    )
                )
            }

            return DeliveryStageObservation(
                stage = realScreenStage,
                chatHint = chat,
                ambiguous = false,
                candidates = setOf(realScreenStage)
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
