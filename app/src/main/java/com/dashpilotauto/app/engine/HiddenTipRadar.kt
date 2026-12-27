package com.dashpilotauto.app.engine

/**
 * Radar de propina oculta: analiza monto mostrado, millas y cantidad de ítems
 * para estimar probabilidad de propina oculta.
 */
object HiddenTipRadar {

    data class HiddenTipResult(
        val isLikelyHiddenTip: Boolean,
        val confidenceScore: Int, // 0..100
        val reason: String
    )

    fun analyze(
        shownPay: Double,
        miles: Double,
        itemCount: Int = 1,
        isCateringOrLarge: Boolean = false
    ): HiddenTipResult {
        var score = 0
        val reasons = mutableListOf<String>()

        val dpm = if (miles > 0.0) shownPay / miles else shownPay
        if (shownPay >= 6.25 && dpm >= 1.75) {
            score += 35
            reasons.add("Umbral base >= $6.25 y $/mi alto")
        }
        if (shownPay >= 8.50 && miles <= 5.0) {
            score += 20
            reasons.add("Pago fuerte en distancia corta")
        }
        if (itemCount >= 5) {
            score += 25
            reasons.add("$itemCount ítems")
        }
        if (isCateringOrLarge) {
            score += 30
            reasons.add("Orden grande/catering")
        }

        val finalScore = score.coerceIn(0, 100)
        return HiddenTipResult(
            isLikelyHiddenTip = finalScore >= 60,
            confidenceScore = finalScore,
            reason = if (reasons.isEmpty()) "Sin señal de propina oculta" else reasons.joinToString(" · ")
        )
    }
}
