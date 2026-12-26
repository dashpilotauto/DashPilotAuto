package com.dashpilotauto.app.data

data class BubbleLiveOfferState(
    val hasOffer: Boolean = false,
    val phase: String = "ESPERA",
    val merchant: String = "Sin oferta activa",
    val address: String = "Sin dirección",
    val payout: Double = 0.0,
    val miles: Double = 0.0,
    val minutes: Int = 0,
    val verdict: String = "ESPERA",
    val statusSummary: String = "Esperando lectura de pantalla...",
    val expanded: Boolean = false,
    val capturedAtMs: Long = 0L,
    val readingConfidence: Int = 0,
    val realRejectUntilMs: Long = 0L
) {
    // D03_TTL_GUARD
    fun isStale(nowMs: Long = System.currentTimeMillis(), ttlMs: Long = 45_000L): Boolean {
        if (hasOffer && verdict == "RECHAZO_REAL_PENDIENTE" && phase == "ANTES_CAPA_2") {
            return capturedAtMs <= 0L || nowMs < capturedAtMs || realRejectUntilMs <= nowMs || realRejectUntilMs - nowMs > 30000L
        }
        return hasOffer && capturedAtMs > 0L && (nowMs - capturedAtMs) > ttlMs.coerceAtLeast(5_000L)
    }
}
