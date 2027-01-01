package com.dashpilotauto.app.engine

/** UI evidence after an already requested action; never implies funds received. */
object RealDecisionHistoryPolicy {
    fun manualCaptureValid(active: Boolean, capturedAt: Long, now: Long): Boolean =
        active && now - capturedAt in 0L..5000L

    fun differentOffer(previous: String, observed: String?): Boolean =
        previous.isNotBlank() && !observed.isNullOrBlank() && previous != observed

    private fun safe(report: RealScreenProbe) =
        report.completeTree && !report.ambiguous && !report.imeVisible && report.chat.inputCount == 0
    fun acceptedScreen(report: RealScreenProbe, lines: List<String>, merchant: String): Boolean {
        if (!safe(report) || report.stage !in setOf("TO_STORE", "ARRIVED_STORE") ||
            RealRejectConfirmation.dialog(lines) || lines.any(RealButtonSemantics::isDecline)) return false
        val expected = RouteLaunchProEngine.normalize(merchant)
        val normalized = lines.flatMap { listOf(it) + it.lines() }.map(RouteLaunchProEngine::normalize)
        return if (expected.isNotBlank() && expected !in setOf("comercio doordash", "oferta doordash", "tienda"))
            normalized.any { it == expected || it.contains(expected) }
        else report.stage == "TO_STORE" && report.directions > 0
    }
    fun closedRejectScreen(report: RealScreenProbe, lines: List<String>): Boolean {
        if (!safe(report) || report.stage != "UNKNOWN" || report.chat.entryCount > 0 ||
            RealRejectConfirmation.dialog(lines) ||
            lines.any { RealButtonSemantics.isAccept(it) || RealButtonSemantics.isDecline(it) }) return false
        val idle = listOf("buscando ofertas", "buscando pedidos", "esperando ofertas", "esperando pedidos",
            "looking for offers", "looking for orders", "waiting for offers", "finding offers",
            "oferta rechazada", "pedido rechazado", "offer declined", "order declined",
            "estas en dash", "you are dashing", "finalizar dash", "end dash", "pausar dash", "pause dash",
            "buscando una oferta", "buscando ordenes", "looking for an offer", "searching for offers", "waiting for an offer")
        return lines.flatMap { listOf(it) + it.lines() }.map(RouteLaunchProEngine::normalize).any { line ->
            idle.any { cue -> line == cue || line.startsWith("$cue ") || line.startsWith("$cue.") }
        }
    }
}
