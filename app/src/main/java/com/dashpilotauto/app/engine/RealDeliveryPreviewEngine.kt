package com.dashpilotauto.app.engine

import java.util.UUID
import java.security.MessageDigest

// Never returns customer text, order IDs, destination keys or message bodies.
data class RealDeliveryPreview(
    val stage: String,
    val identity: String,
    val sessions: Int,
    val candidate: AutoMessageProStage?,
    val ruleEnabled: Boolean,
    val templateReady: Boolean,
    val delayReady: Boolean,
    val waitingReady: Boolean,
    val routeLeg: String,
    val routeReady: Boolean,
    val reason: String
)

// No access to Android actions. A preview is never an authorization to send.
class RealDeliveryPreviewEngine {
    private val sessions = MultiOrderSessionEngine()
    private val salt = UUID.randomUUID().toString()
    private var lastOrder: String? = null
    private var lastRecipient: String? = null
    private var lastCandidate: AutoMessageProStage? = null
    private var lastSeen = -1L
    private var candidateSince = -1L
    private var waitSince = -1L
    private var waitOrder: String? = null
    private var waitRecipient: String? = null
    private var lastStoreSeen = -1L
    private data class StoreVisit(val first: Long, val last: Long)
    private val storeVisits = linkedMapOf<String, StoreVisit>()

    private fun opaque(value: String?): String? {
        if (value.isNullOrBlank()) return null
        return MessageDigest.getInstance("SHA-256")
            .digest((salt + "|" + value).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    fun interrupt() {
        lastOrder = null
        lastRecipient = null
        lastCandidate = null
        lastSeen = -1L
        candidateSince = -1L
        waitSince = -1L
        waitOrder = null
        waitRecipient = null
        lastStoreSeen = -1L
        storeVisits.clear()
    }

    fun observe(
        probe: RealScreenProbe,
        controls: List<SmartChatControl>,
        rules: Map<AutoMessageProStage, AutoMessageStageRule>,
        templateBodies: Map<AutoMessageProStage, String>,
        masterEnabled: Boolean,
        autoSendEnabled: Boolean,
        storeRouteEnabled: Boolean,
        customerRouteEnabled: Boolean,
        waitMinutes: Int,
        nowMs: Long,
        verifiedEvidence: OrderIdentityEvidence? = null,
        customerRouteConfirmed: Boolean = false
    ): RealDeliveryPreview {
        val protected = probe.stage in setOf(
            "OFFER", "RECEIPT_SCAN", "DELIVERY_CHECKLIST", "PHOTO_PENDING",
            "FINALIZATION_PENDING", "DELIVERED"
        )
        val chatOpen = probe.chat.inputCount > 0 || probe.chat.sendCount > 0
        val safeScreen = probe.completeTree && !probe.ambiguous &&
            !chatOpen && !probe.imeVisible && !protected &&
            probe.chat.state != SmartChatState.AMBIGUOUS
        val texts = controls.filter { it.visible && !it.editable }
            .flatMap { listOf(it.text, it.description) }
        val identityStage = when (probe.stage) {
            "WAITING_ORDER" -> "ARRIVED_STORE"
            "ARRIVED_DESTINATION", "EN_ROUTE", "ACCESS_NOTICE", "LOCATION_ISSUE" -> "DELIVERY_CONTEXT"
            else -> probe.stage
        }
        val receiptIdentityOnly = probe.stage == "RECEIPT_SCAN" && probe.completeTree &&
            !probe.ambiguous && !chatOpen && !probe.imeVisible
        val raw = if (safeScreen || receiptIdentityOnly) (verifiedEvidence ?: MultiOrderSessionEngine.extractEvidence(texts, identityStage))
            else OrderIdentityEvidence(null, null)
        val order = opaque(raw.orderKey)
        val recipient = opaque(raw.recipientKey)
        val session = sessions.observe(OrderIdentityEvidence(order, recipient), probe.stage, nowMs)
        val identified = session.state == OrderIdentityState.IDENTIFIED
        val continuous = identified && lastOrder == order && lastRecipient == recipient &&
            lastSeen >= 0L && nowMs >= lastSeen && nowMs - lastSeen <= 5000L
        if (!continuous && !chatOpen) {
            candidateSince = -1L
            lastCandidate = null
        }
        val atStore = safeScreen && identified &&
            probe.stage in setOf("ARRIVED_STORE", "WAITING_ORDER")
        val visit = if (identified) "$order|$recipient" else null
        storeVisits.entries.removeAll { nowMs - it.value.last !in 0L..30000L }
        if (atStore && visit != null) {
            waitSince = storeVisits[visit]?.first ?: nowMs
            storeVisits[visit] = StoreVisit(waitSince, nowMs)
            if (storeVisits.size > 128) storeVisits.remove(storeVisits.keys.first())
        } else {
            if (visit != null && probe.stage in setOf("DELIVERY_CONTEXT", "PICKED_UP", "EN_ROUTE",
                    "ARRIVED_DESTINATION", "DELIVERED")) storeVisits.remove(visit)
            waitSince = -1L
        }
        val waitingReady = atStore && waitSince >= 0L &&
            nowMs - waitSince >= waitMinutes.coerceIn(5, 30) * 60000L

        val candidate = if (!safeScreen) null else when (probe.stage) {
            "ARRIVED_STORE", "WAITING_ORDER" ->
                if (waitingReady && rules[AutoMessageProStage.WAITING]?.enabled == true)
                    AutoMessageProStage.WAITING else AutoMessageProStage.ARRIVAL
            "PICKED_UP" -> AutoMessageProStage.PICKUP
            "DELIVERY_CONTEXT" -> {
                if (OperationalRecovery2124.customerArrival(probe.stage, texts, customerRouteConfirmed))
                    AutoMessageProStage.COMPLETED else AutoMessageProStage.PICKUP
            }
            "EN_ROUTE" -> AutoMessageProStage.ROUTE
            "ACCESS_NOTICE" -> AutoMessageProStage.ACCESS
            "LOCATION_ISSUE" -> AutoMessageProStage.LOCATION
            // Candidate only. Arrival is not proof that the order was left.
            "ARRIVED_DESTINATION" -> AutoMessageProStage.COMPLETED
            else -> null
        }
        if (candidate != lastCandidate || candidateSince < 0L) candidateSince = nowMs
        val rule = candidate?.let { rules[it] }
        val body = candidate?.let { templateBodies[it] ?: if (rule?.templateId == null) LabDeliveryRecognition.defaultBody(it) else "" }.orEmpty()
        val templateReady = body.isNotBlank() && body.length <= 500 &&
            '{' !in body && '}' !in body
        val delayReady = identified && candidate != null && rule != null &&
            nowMs - candidateSince >= rule.delaySeconds.coerceIn(0, 15) * 1000L
        if (!chatOpen) {
            lastOrder = if (identified) order else null
            lastRecipient = if (identified) recipient else null
            lastCandidate = candidate
        }
        lastSeen = nowMs

        val plan = if (safeScreen && !OperationalRecovery2124.blocksDirections(probe.stage, texts)) RouteLaunchProEngine.createRealDoorDashPlan(probe.stage, texts) else null
        val routeLeg = plan?.leg?.name ?: when (probe.stage) {
            "TO_STORE" -> "TO_STORE"
            "DELIVERY_CONTEXT" -> "TO_CUSTOMER"
            else -> ""
        }
        val routeReady = plan != null && probe.directions in 1..2 &&
            (if (plan.leg == RouteLegPro.TO_STORE) storeRouteEnabled else customerRouteEnabled)

        // In observation mode the conversation is never verified. Do not reserve
        // or attempt transactions, even when the order identity is available.
        val guard = candidate?.let {
            MessageDispatchGuard.evaluate(MessageDispatchEvidence(
                stage = it, expectedOrderKey = order, observedOrderKey = null,
                expectedRecipientKey = recipient, observedRecipientKey = null,
                stageVerified = false, freshObservation = probe.completeTree,
                chatVerified = false, correctPackage = true,
                ruleEnabled = masterEnabled && autoSendEnabled && rule?.enabled == true,
                delaySatisfied = delayReady, alreadyAttempted = false,
                draftEmpty = false, incidentConfirmed = false, message = body
            ))
        }
        val reason = when {
            !probe.completeTree || probe.ambiguous -> "Lectura ambigua o incompleta"
            protected -> "Pantalla sin envio permitido"
            chatOpen || probe.imeVisible -> "Chat o teclado observado; identidad de conversacion pendiente"
            candidate == null -> "Sin etapa de mensaje"
            !masterEnabled -> "Mensajes desactivados"
            !autoSendEnabled -> "Autoenviar desactivado"
            rule?.enabled != true -> "Regla desactivada"
            session.state == OrderIdentityState.CONFLICT -> "Conflicto de destinatario"
            !identified -> "Falta identidad explicita de pedido y destinatario"
            !templateReady -> "Plantilla no seleccionada o variables pendientes"
            !delayReady -> "Retraso pendiente"
            candidate == AutoMessageProStage.ACCESS || candidate == AutoMessageProStage.LOCATION ->
                "Incidencia necesita confirmacion"
            candidate == AutoMessageProStage.COMPLETED -> "Llegada no confirma entrega; requiere verificacion"
            probe.chat.state != SmartChatState.ENTRY_CANDIDATE -> "Icono de chat no verificado"
            else -> guard?.reason ?: "Conversacion sin verificar"
        }
        return RealDeliveryPreview(probe.stage, session.state.name, session.activeSessions,
            candidate, rule?.enabled == true, templateReady, delayReady, waitingReady,
            routeLeg, routeReady, "SOLO OBSERVACION: " + reason)
    }
}
