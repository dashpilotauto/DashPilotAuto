package com.dashpilotauto.app.engine

/** State evidence; a requested click alone never proves a route started. */
object OperationalRecovery2124 {
    fun mayRepeatDirections(firstSignature: String, currentSignature: String,
                            attempts: Int, elapsed: Long): Boolean =
        attempts == 1 && elapsed in 900L..12000L &&
            firstSignature.isNotBlank() && currentSignature.isNotBlank() &&
            firstSignature != currentSignature

    fun customerArrival(stage: String, texts: List<String>, confirmedRoute: Boolean): Boolean {
        if (stage == "ARRIVED_DESTINATION") return true
        if (!confirmedRoute || stage != "DELIVERY_CONTEXT") return false
        val lines = texts.flatMap { it.lines() }.map(RouteLaunchProEngine::normalize)
        return lines.any { it == "entregar a" || it.startsWith("entregar a ") ||
            it == "deliver to" || it.startsWith("deliver to ") ||
            it.startsWith("entrega para ") } &&
            lines.any { it in setOf("continuar", "continue") } &&
            lines.any(RouteLaunchProEngine::isDirectionsLabel) &&
            lines.none { it in setOf("salir", "exit", "completar entrega", "complete delivery") }
    }

    fun blocksDirections(stage: String, texts: List<String>): Boolean =
        stage !in setOf("TO_STORE", "DELIVERY_CONTEXT") ||
            (stage == "DELIVERY_CONTEXT" && texts.flatMap { it.lines() }
                .map(RouteLaunchProEngine::normalize).any { it in setOf("continuar", "continue") })

    fun identityKey(e: OrderIdentityEvidence): String? =
        if (e.orderKey.isNullOrBlank() || e.recipientKey.isNullOrBlank()) null
        else e.orderKey + "|" + RouteLaunchProEngine.normalize(e.recipientKey)
}
