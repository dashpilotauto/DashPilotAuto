package com.dashpilotauto.app.engine

/**
 * Reglas de filtrado élite:
 * - Auto-pausa tras N rechazos consecutivos.
 * - Regla de "Solo Stack Rentable" (evalúa pago promedio por orden y $/milla).
 * - Monitor de "Worry-Free Unassign" (detecta espera excesiva en restaurante).
 */
object SmartFilterRulesEngine {

    data class EliteRuleConfig(
        val autoPauseAfterRejects: Int = 5,
        val onlyProfitableStack: Boolean = true,
        val minPayPerStackOrder: Double = 6.50,
        val minDollarsPerMileStack: Double = 1.75,
        val worryFreeUnassignMinutes: Int = 10
    )

    data class RuleDecision(
        val allowAutoAction: Boolean,
        val shouldPauseEngine: Boolean = false,
        val reason: String = ""
    )

    private var consecutiveRejects: Int = 0
    private var arrivedRestaurantAtMs: Long = 0L

    fun onOrderAccepted() {
        consecutiveRejects = 0
    }

    fun onOrderRejected(config: EliteRuleConfig): RuleDecision {
        consecutiveRejects++
        return if (config.autoPauseAfterRejects > 0 && consecutiveRejects >= config.autoPauseAfterRejects) {
            RuleDecision(
                allowAutoAction = false,
                shouldPauseEngine = true,
                reason = "Auto-pausa activada tras $consecutiveRejects rechazos consecutivos"
            )
        } else {
            RuleDecision(allowAutoAction = true, reason = "Rechazo #$consecutiveRejects")
        }
    }

    fun resetRejectCounter() {
        consecutiveRejects = 0
    }

    fun getConsecutiveRejects(): Int = consecutiveRejects

    fun evaluateStackOffer(
        totalPay: Double,
        totalMiles: Double,
        orderCount: Int,
        config: EliteRuleConfig
    ): RuleDecision {
        if (orderCount <= 1 || !config.onlyProfitableStack) {
            return RuleDecision(allowAutoAction = true, reason = "Orden individual o regla stack desactivada")
        }
        val payPerOrder = totalPay / orderCount.coerceAtLeast(1)
        val dpm = if (totalMiles > 0.0) totalPay / totalMiles else totalPay
        return when {
            payPerOrder < config.minPayPerStackOrder -> RuleDecision(
                allowAutoAction = false,
                reason = "Stack no rentable: $${"%.2f".format(payPerOrder)}/orden (mín $${"%.2f".format(config.minPayPerStackOrder)})"
            )
            dpm < config.minDollarsPerMileStack -> RuleDecision(
                allowAutoAction = false,
                reason = "Stack bajo $/mi: $${"%.2f".format(dpm)}/mi (mín $${"%.2f".format(config.minDollarsPerMileStack)})"
            )
            else -> RuleDecision(
                allowAutoAction = true,
                reason = "Stack rentable aprobado ($orderCount órdenes, $${"%.2f".format(dpm)}/mi)"
            )
        }
    }

    fun markArrivedAtRestaurant(nowMs: Long = System.currentTimeMillis()) {
        if (arrivedRestaurantAtMs == 0L) arrivedRestaurantAtMs = nowMs
    }

    fun clearRestaurantWait() {
        arrivedRestaurantAtMs = 0L
    }

    fun isWorryFreeUnassignReady(
        config: EliteRuleConfig,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (arrivedRestaurantAtMs <= 0L) return false
        val elapsedMin = (nowMs - arrivedRestaurantAtMs) / 60_000L
        return elapsedMin >= config.worryFreeUnassignMinutes.coerceAtLeast(1)
    }

    fun getRestaurantWaitMinutes(nowMs: Long = System.currentTimeMillis()): Long {
        if (arrivedRestaurantAtMs <= 0L) return 0L
        return ((nowMs - arrivedRestaurantAtMs) / 60_000L).coerceAtLeast(0L)
    }
}
