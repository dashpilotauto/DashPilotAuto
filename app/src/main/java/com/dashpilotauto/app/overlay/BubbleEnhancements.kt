package com.dashpilotauto.app.overlay

object BubbleEnhancements {
    var offerSummary: String = "Sin oferta activa"
    var decisionReason: String = "Listo para evaluar"
    
    fun updateLiveOfferDiagnosis(amount: Double, miles: Double, mins: Int, stops: Int, accepted: Boolean, reason: String) {
        offerSummary = "$${amount} • ${miles}mi • ${mins}m"
        decisionReason = reason
    }
}
