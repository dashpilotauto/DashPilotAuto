package com.dashpilotauto.app.engine

/** Exact identifiers belonging to the independent test app, never to DoorDash. */
object LabDeliveryRecognition {
    const val PACKAGE = "com.dashersim.pro"
    const val LAB = "com.dashpilotauto.app.lab"

    fun id(name: String) = "$PACKAGE:id/$name"

    fun normalizeLabel(value: String): String =
        RouteLaunchProEngine.normalize(value).trimEnd('.', '!', '?')

    // Labels from the original Compose simulator, not guessed coordinates.
    fun semanticLabels(role: String): Set<String> = when (role) {
        "chat_entry" -> setOf("chat con el cliente", "mensaje al cliente", "message customer")
        "chat_input" -> setOf("escribir mensaje al cliente", "escribe un mensaje al cliente", "type a message")
        "send_message" -> setOf("enviar", "send", "enviar mensaje", "send message")
        "hide_keyboard" -> setOf("ocultar teclado lab")
        "chat_back" -> setOf("volver", "back")
        "directions" -> setOf("indicaciones", "directions")
        else -> emptySet()
    }

    fun isIdle(texts: List<String>): Boolean {
        val labels = texts.flatMap { it.lines() }.map(::normalizeLabel).toSet()
        return "lanzar orden ahora" in labels &&
            labels.any { it in setOf("buscando ofertas", "dash en pausa") }
    }

    fun isPlaceholder(value: String): Boolean =
        normalizeLabel(value) == "escribe un mensaje al cliente"

    fun stage(ids: Set<String>, texts: List<String>): DeliveryStageObservation {
        fun has(name: String) = id(name) in ids
        val fallback = DeliveryStageDetectionEngine.detect(texts)
        val normalized = texts.flatMap { it.lines() }.map(::normalizeLabel).toSet()
        fun exact(vararg labels: String) = labels.any { it in normalized }
        fun prefix(label: String) = normalized.any { it == label || it.startsWith("$label ") }
        val chatInput = exact("escribir mensaje al cliente", "escribe un mensaje al cliente", "type a message")
        val chatSend = exact("enviar", "send", "enviar mensaje", "send message")
        val chatEntry = has("chat_entry") || exact("chat con el cliente", "mensaje al cliente", "message customer")
        val routeButton = has("directions") || exact("indicaciones", "directions")
        val storeRoute = routeButton && prefix("recoger desde") && exact("llegue a la tienda")
        val deliveryRoute = routeButton && (prefix("entrega para") || prefix("entregar a")) &&
            exact("llegue al destinatario", "continuar")
        val waitScreen = prefix("orden para") && exact("comenzar retiro") && chatEntry
        val navigation = has("exit_navigation") || (
            exact("salir", "exit") && !routeButton &&
                normalized.any { Regex("""^\d+\s+min(?:utos)?$""").matches(it) } &&
                normalized.any {
                    Regex("""\b\d+(?:[.,]\d+)?\s*(?:mi|millas)\b""").containsMatchIn(it) ||
                        it == "mph" || it == "km/h"
                }
        )
        val arrivedCustomer = !routeButton && prefix("entrega para") &&
            exact("confirmar") && chatEntry && exact("dejalo en la puerta")
        val access = normalized.any { it in setOf("se requiere codigo de acceso", "codigo de acceso requerido", "access code required", "gate code required") }
        val location = normalized.any { it in setOf("problema de ubicacion reportado", "location issue reported") }
        val stage = when {
            exact("gestionar pedidos lab", "escenario lab de llegada") ->
                return DeliveryStageObservation(DeliveryObservedStage.UNKNOWN, false, true, emptySet())
            has("chat_input") || has("chat_back") || has("send_message") || (chatInput && chatSend) ->
                DeliveryObservedStage.UNKNOWN
            has("receipt_camera") || has("back_receipt") || has("receipt_success") || has("no_receipt") ||
                exact("tomar foto del recibo", "captura el recibo con los detalles de la orden", "confirmar para llevar") ->
                DeliveryObservedStage.RECEIPT_SCAN
            has("real_camera") || has("take_photo") || has("cancel_photo") ->
                DeliveryObservedStage.PHOTO_PENDING
            has("complete_delivery") || has("retake_photo") || exact("completar entrega") ->
                DeliveryObservedStage.FINALIZATION_PENDING
            has("verify_order") -> DeliveryObservedStage.DELIVERY_CHECKLIST
            has("finish_summary") -> DeliveryObservedStage.DELIVERED
            has("launch_random") || has("launch_reference") || isIdle(texts) ->
                DeliveryObservedStage.UNKNOWN
            arrivedCustomer && access && location ->
                return DeliveryStageObservation(DeliveryObservedStage.UNKNOWN, true, true, emptySet())
            arrivedCustomer && access -> DeliveryObservedStage.ACCESS_NOTICE
            arrivedCustomer && location -> DeliveryObservedStage.LOCATION_ISSUE
            (has("arrived_store") && has("continue_delivery")) || (storeRoute && deliveryRoute) ->
                return DeliveryStageObservation(DeliveryObservedStage.UNKNOWN, false, true, emptySet())
            (has("directions") && has("continue_delivery")) || deliveryRoute ||
                (has("directions") && (prefix("entregar a") || prefix("entrega para")) && !prefix("recoger desde")) -> DeliveryObservedStage.DELIVERY_CONTEXT
            (has("directions") && has("arrived_store")) || storeRoute ||
                (has("directions") && prefix("recoger desde") && !prefix("entregar a") && !prefix("entrega para")) -> DeliveryObservedStage.TO_STORE
            arrivedCustomer -> DeliveryObservedStage.ARRIVED_DESTINATION
            navigation -> DeliveryObservedStage.NAVIGATION
            waitScreen || (has("chat_entry") && (has("scan_receipt") || has("confirm_pickup") || has("store_problem"))) ->
                if (fallback.stage == DeliveryObservedStage.WAITING_ORDER) fallback.stage
                else DeliveryObservedStage.ARRIVED_STORE
            else -> {
                // An incident outside verified arrival is never an automatic send trigger.
                if (fallback.stage == DeliveryObservedStage.ACCESS_NOTICE ||
                    fallback.stage == DeliveryObservedStage.LOCATION_ISSUE)
                    return DeliveryStageObservation(DeliveryObservedStage.UNKNOWN, chatEntry, true, emptySet())
                return fallback
            }
        }
        return DeliveryStageObservation(stage, chatEntry, false, setOf(stage))
    }

    fun chat(controls: List<SmartChatControl>, stage: String, completeTree: Boolean): SmartChatRecognition {
        val visible = controls.filter { it.visible }
        val entries = visible.filter { it.resourceId == id("chat_entry") && it.clickable && it.enabled }
        val inputs = visible.filter { it.resourceId == id("chat_input") && it.editable && it.enabled }
        val send = visible.filter { it.resourceId == id("send_message") && (it.clickable || !it.enabled) }
        val state = when {
            stage in setOf("RECEIPT_SCAN", "DELIVERY_CHECKLIST", "PHOTO_PENDING", "FINALIZATION_PENDING") ->
                SmartChatState.PROTECTED_SCREEN
            !completeTree || inputs.size > 1 || entries.size > 1 || send.size > 1 ->
                SmartChatState.AMBIGUOUS
            inputs.size == 1 && send.size == 1 && entries.isEmpty() -> SmartChatState.CHAT_CANDIDATE
            entries.size == 1 && inputs.isEmpty() && send.isEmpty() -> SmartChatState.ENTRY_CANDIDATE
            else -> SmartChatState.UNKNOWN
        }
        return SmartChatRecognition(state, entries.size, inputs.size, send.size, send.count { it.enabled })
    }

    // The last chat window is before final confirmation. Arrival is not inferred from navigation exit alone.
    fun isFinalMessageWindow(stage: String): Boolean =
        stage == DeliveryObservedStage.ARRIVED_DESTINATION.name

    fun defaultBody(stage: AutoMessageProStage): String = when (stage) {
        AutoMessageProStage.ARRIVAL -> "Hola, ya llegue al restaurante."
        AutoMessageProStage.WAITING -> "Sigo esperando tu pedido. Gracias por tu paciencia."
        AutoMessageProStage.PICKUP -> "Ya recogi tu pedido. Gracias."
        AutoMessageProStage.ROUTE -> "Estoy en camino hacia tu ubicacion."
        AutoMessageProStage.ACCESS -> "Podrias confirmar las instrucciones de acceso, por favor?"
        AutoMessageProStage.LOCATION -> "Podrias confirmar la ubicacion de entrega, por favor?"
        AutoMessageProStage.COMPLETED -> "Hola, ya llegue a tu ubicacion. Gracias por tu pedido."
    }
}
