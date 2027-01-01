package com.dashpilotauto.app.engine

/**
 * Orden explícita del conductor (burbuja o voz) sobre la oferta que estaba viendo.
 * Queda ligada a esas métricas: si la tarjeta cambia, la orden caduca sin tocar la nueva oferta.
 */
data class ManualOfferDecision(val action: String, val metrics: RealOfferReadOnly, val atMs: Long) {
    fun live(now: Long): Boolean = now - atMs in 0L..TTL_MS
    fun matches(current: RealOfferReadOnly, now: Long): Boolean = live(now) && current == metrics

    companion object {
        // Cubre la pausa por toque humano y las dos lecturas frescas obligatorias.
        const val TTL_MS = 8_000L

        /** [button] es el valor de la burbuja: ACCEPT o REJECT. Solo una oferta real a la vista es válida. */
        fun from(button: String, hasOffer: Boolean, phase: String, verdict: String,
                 payout: Double, miles: Double, minutes: Int, now: Long): ManualOfferDecision? {
            val action = when (button) { "ACCEPT" -> "ACCEPT"; "REJECT" -> "DECLINE"; else -> return null }
            if (!hasOffer || phase != "ANTES" || !verdict.startsWith("ANALISIS_REAL") ||
                payout <= 0.0 || miles <= 0.0 || minutes <= 0) return null
            return ManualOfferDecision(action, RealOfferReadOnly(payout, miles, minutes), now)
        }
    }
}

/** Una regla PRO sin plantilla no debe anular el mensaje clásico que el conductor ya activó. */
object AutoMessageBodyChoice {
    fun choose(ruleEnabled: Boolean, ruleTemplateId: Long?, ruleTemplateBody: String?,
               classicEnabled: Boolean, classicBody: String?): String? = when {
        !ruleEnabled && !classicEnabled -> null
        ruleTemplateId != null -> ruleTemplateBody
        classicEnabled -> classicBody
        else -> null
    }?.takeIf { it.isNotBlank() }
}
