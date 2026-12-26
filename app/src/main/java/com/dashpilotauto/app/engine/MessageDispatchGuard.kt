package com.dashpilotauto.app.engine

enum class AutoMessageProStage(val label: String) {
    ARRIVAL("Llegada al restaurante"),
    WAITING("Demora en restaurante"),
    PICKUP("Pedido recogido"),
    ROUTE("En camino"),
    ACCESS("Codigo de acceso"),
    LOCATION("Problema de ubicacion"),
    COMPLETED("Entrega completada")
}

data class AutoMessageStageRule(
    val enabled: Boolean = false,
    val delaySeconds: Int = 2,
    val templateId: Long? = null
)

data class MessageDispatchEvidence(
    val stage: AutoMessageProStage,
    val expectedOrderKey: String?,
    val observedOrderKey: String?,
    val expectedRecipientKey: String?,
    val observedRecipientKey: String?,
    val stageVerified: Boolean,
    val freshObservation: Boolean,
    val chatVerified: Boolean,
    val correctPackage: Boolean,
    val ruleEnabled: Boolean,
    val delaySatisfied: Boolean,
    val alreadyAttempted: Boolean,
    val draftEmpty: Boolean,
    val incidentConfirmed: Boolean,
    val message: String
)

data class MessageDispatchCheck(
    val allowed: Boolean,
    val reason: String
)

object MessageDispatchGuard {

    fun evaluate(
        evidence: MessageDispatchEvidence
    ): MessageDispatchCheck {

        val reason = when {

            !evidence.ruleEnabled ->
                "Etapa desactivada"

            !evidence.correctPackage ->
                "Aplicacion incorrecta"

            evidence.expectedOrderKey.isNullOrBlank() ||
                evidence.observedOrderKey.isNullOrBlank() ->
                "Identidad de orden insuficiente"

            evidence.expectedOrderKey !=
                evidence.observedOrderKey ->
                "La orden ha cambiado"

            evidence.expectedRecipientKey.isNullOrBlank() ||
                evidence.observedRecipientKey.isNullOrBlank() ->
                "Destinatario no verificado"

            evidence.expectedRecipientKey !=
                evidence.observedRecipientKey ->
                "El destinatario no coincide"

            !evidence.stageVerified ->
                "Etapa no verificada"

            !evidence.freshObservation ->
                "Observacion vencida"

            !evidence.chatVerified ->
                "Chat no verificado"

            evidence.alreadyAttempted ->
                "Intento anterior registrado"

            !evidence.delaySatisfied ->
                "Retraso todavia pendiente"

            !evidence.draftEmpty ->
                "Existe otro mensaje en el borrador"

            (
                evidence.stage == AutoMessageProStage.ACCESS ||
                evidence.stage == AutoMessageProStage.LOCATION
            ) && !evidence.incidentConfirmed ->
                "La incidencia necesita confirmacion"

            evidence.message.isBlank() ->
                "Mensaje vacio"

            evidence.message.length > 500 ->
                "Mensaje demasiado largo"

            '{' in evidence.message ||
                '}' in evidence.message ->
                "Variables sin resolver"

            else -> null
        }

        return MessageDispatchCheck(
            allowed = reason == null,
            reason = reason ?: "Validaciones superadas"
        )
    }
}
