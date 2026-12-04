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
    val expanded: Boolean = false
)
