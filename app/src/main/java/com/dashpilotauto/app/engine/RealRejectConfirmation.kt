package com.dashpilotauto.app.engine

/** Identifies a confirmation dialog, not a standalone decline button. */
object RealRejectConfirmation {
    const val HOLD_MS = 30000L
    const val OPEN_MS = 12000L
    private fun norm(value: String) = DoorDashLabels.clean(value).trimStart('¿', '¡').trimEnd('?', '!', '.').trim()
    private val headings = setOf("rechazar oferta", "rechazar esta oferta", "rechazar la oferta", "confirmar rechazo",
        "decline offer", "decline this offer", "decline delivery", "confirm decline", "rechazar pedido", "decline order",
        "rechazar el pedido", "rechazar esta entrega", "decline this delivery")
    private val questions = setOf("confirmas que quieres rechazar", "estas seguro de que quieres rechazar",
        "estas seguro que quieres rechazar", "seguro que quieres rechazar", "quieres rechazar esta oferta",
        "deseas rechazar esta oferta", "are you sure you want to decline", "do you want to decline",
        "are you sure you want to reject", "estas seguro de rechazar", "seguro de rechazar",
        "quieres rechazar", "estas seguro de que deseas rechazar esta oferta", "seguro que deseas rechazar esta oferta",
        "deseas rechazar este pedido", "do you want to decline this offer", "are you sure you want to decline this delivery")
    fun isQuestion(value: String): Boolean {
        val n = norm(value)
        return questions.any { n == it || n.startsWith("$it ") }
    }
    fun isHeading(value: String) = norm(value) in headings
    fun isCancel(value: String) = norm(value) in setOf("cancelar", "cancel", "volver", "go back",
        "mantener oferta", "mantener la oferta", "conservar la oferta", "keep offer", "no rechazar", "don't decline", "conservar oferta", "keep this offer", "seguir con la oferta", "keep delivery", "no, volver", "no, regresar", "no, conservar oferta", "no, keep offer", "keep this delivery")
    fun isExplicitConfirm(value: String) = norm(value) in setOf("confirmar rechazo", "confirm decline",
        "rechazar de todos modos", "decline anyway", "si, rechazar", "yes, decline", "si rechazar", "yes decline",
        "rechazar oferta", "decline offer", "rechazar esta oferta", "decline this offer",
        "rechazar esta entrega", "decline this delivery", "rechazar de todas formas", "confirmar rechazo de oferta", "si, rechazar oferta", "yes, decline offer", "rechazar de todos modos, confirmar")
    fun isConfirm(value: String) = isExplicitConfirm(value) || RealButtonSemantics.isDecline(value)
    fun dialog(texts: List<String>): Boolean {
        val labels = texts.flatMap { listOf(it) + it.lines() }
        return labels.any(::isQuestion) || (labels.any(::isHeading) && labels.any(::isCancel))
    }
    fun active(start: Long, now: Long): Boolean = start >= 0L && now >= start && now - start < HOLD_MS
}
