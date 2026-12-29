package com.dashpilotauto.app.bloque2

import com.dashpilotauto.app.bloque1.Bloque2BridgeRegistry
import com.dashpilotauto.app.bloque1.Bloque2RewardsBridgeContract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.roundToInt

data class AcceptedOrderRewardInput(
    val orderId: String,
    val payout: Double,
    val miles: Double,
    val estimatedMinutes: Int,
    val actualMinutes: Int? = null
)

data class RewardPayoutEvent(
    val orderId: String,
    val baseXp: Int,
    val bonusXp: Int,
    val totalXp: Int,
    val diamondsEarned: Int,
    val bonusTokensEarned: Int,
    val streakCount: Int,
    val streakMultiplier: Double,
    val highlights: List<String>,
    val toastBannerText: String,
    val duplicateIgnored: Boolean = false
)

data class DynamicMission(
    val id: String,
    val title: String,
    val targetCount: Int,
    val currentCount: Int = 0,
    val rewardDiamonds: Int = 10,
    val rewardTokens: Int = 25,
    val claimed: Boolean = false
) {
    val completed: Boolean get() = currentCount >= targetCount
}

data class RewardsRuntimeState(
    val totalXp: Int = 0,
    val totalDiamonds: Int = 0,
    val totalBonusTokens: Int = 0,
    val goodOrderStreak: Int = 0,
    val lastPillBanner: String = "",
    val lastPillExpiresAtMs: Long = 0L,
    val missions: List<DynamicMission> = defaultMissions()
) {
    companion object {
        fun defaultMissions(): List<DynamicMission> = listOf(
            DynamicMission("m_dpm2", "Acepta 5 órdenes de $2.00+/mi", targetCount = 5, rewardDiamonds = 12, rewardTokens = 30),
            DynamicMission("m_fast", "Completa 2 entregas rápidas (<15 min)", targetCount = 2, rewardDiamonds = 10, rewardTokens = 20),
            DynamicMission("m_big", "Acepta 2 órdenes Big Ticket ($15+)", targetCount = 2, rewardDiamonds = 15, rewardTokens = 40)
        )
    }
}

object RewardsPerformanceEngine {
    private val processedOrderIds = linkedSetOf<String>()
    private val _state = MutableStateFlow(RewardsRuntimeState())
    val state: StateFlow<RewardsRuntimeState> = _state.asStateFlow()

    init {
        Bloque2BridgeRegistry.current = LiveBloque2RewardsBridge
    }

    fun resetForTests() {
        processedOrderIds.clear()
        _state.value = RewardsRuntimeState()
        Bloque2BridgeRegistry.current = LiveBloque2RewardsBridge
    }

    fun evaluateOrderAccepted(input: AcceptedOrderRewardInput, nowMs: Long = System.currentTimeMillis()): RewardPayoutEvent {
        val key = input.orderId.trim()
        if (key.isBlank() || !processedOrderIds.add(key)) {
            return RewardPayoutEvent(
                orderId = key, baseXp = 0, bonusXp = 0, totalXp = 0,
                diamondsEarned = 0, bonusTokensEarned = 0,
                streakCount = _state.value.goodOrderStreak, streakMultiplier = 1.0,
                highlights = emptyList(), toastBannerText = "", duplicateIgnored = true
            )
        }

        val miles = input.miles.coerceAtLeast(0.1)
        val mins = (input.actualMinutes ?: input.estimatedMinutes).coerceAtLeast(1)
        val dpm = input.payout / miles
        val dph = input.payout / (mins / 60.0)

        val baseXp = 10
        var bonusXp = 0
        var diamonds = 1
        var bonusTokens = 0
        val highlights = mutableListOf<String>()

        // 28. Bono por monto alto (Big Ticket)
        when {
            input.payout >= 30.0 -> { bonusXp += 50; diamonds += 15; highlights.add("Big Ticket $30+") }
            input.payout >= 20.0 -> { bonusXp += 35; diamonds += 8; highlights.add("Big Ticket $20+") }
            input.payout >= 12.0 -> { bonusXp += 15; diamonds += 3; highlights.add("Monto alto $12+") }
        }

        // 29. Bono por rentabilidad de distancia ($/mi y cortas <2.5mi)
        when {
            dpm >= 3.0 -> { bonusXp += 40; diamonds += 5; highlights.add("Bono $3/mi+") }
            dpm >= 2.0 -> { bonusXp += 20; diamonds += 2; highlights.add("Bono $2/mi+") }
        }
        if (miles <= 2.5 && input.payout >= 7.0) {
            bonusXp += 10
            highlights.add("Corta rentable")
        }

        // 30. Bono por velocidad y tiempo ($/hr >= 28 o entrega rápida)
        if (dph >= 28.0) {
            bonusXp += 20
            diamonds += 3
            highlights.add("Ritmo $28+/hr")
        }
        if (input.actualMinutes != null && input.actualMinutes < input.estimatedMinutes) {
            bonusXp += 12
            highlights.add("Entrega rápida")
        }

        // 31. Rachas de órdenes buenas (Combo Streak)
        val isGoodOrder = dpm >= 1.75 || input.payout >= 12.0 || dph >= 25.0
        val nextStreak = if (isGoodOrder) _state.value.goodOrderStreak + 1 else 0
        val mult = when {
            nextStreak >= 10 -> 2.0
            nextStreak >= 5 -> 1.5
            nextStreak >= 3 -> 1.25
            else -> 1.0
        }
        if (nextStreak in listOf(3, 5, 10)) {
            bonusTokens += nextStreak * 5
            highlights.add("Racha x$nextStreak")
        }

        val totalXp = ((baseXp + bonusXp) * mult).roundToInt()

        // 32. Actualizar misiones dinámicas
        val updatedMissions = _state.value.missions.map { m ->
            if (m.completed) m else when (m.id) {
                "m_dpm2" -> if (dpm >= 2.0) m.copy(currentCount = m.currentCount + 1) else m
                "m_fast" -> if (mins <= 15) m.copy(currentCount = m.currentCount + 1) else m
                "m_big" -> if (input.payout >= 15.0) m.copy(currentCount = m.currentCount + 1) else m
                else -> m
            }
        }

        // 33. Píldora discreta de 2 segundos (sin interceptar toques)
        val tag = highlights.firstOrNull()?.let { " · $it" } ?: ""
        val banner = "+$totalXp XP · +$diamonds 💎$tag"

        _state.value = _state.value.copy(
            totalXp = _state.value.totalXp + totalXp,
            totalDiamonds = _state.value.totalDiamonds + diamonds,
            totalBonusTokens = _state.value.totalBonusTokens + bonusTokens,
            goodOrderStreak = nextStreak,
            lastPillBanner = banner,
            lastPillExpiresAtMs = nowMs + 2200L,
            missions = updatedMissions
        )

        return RewardPayoutEvent(
            orderId = key,
            baseXp = baseXp,
            bonusXp = bonusXp,
            totalXp = totalXp,
            diamondsEarned = diamonds,
            bonusTokensEarned = bonusTokens,
            streakCount = nextStreak,
            streakMultiplier = mult,
            highlights = highlights,
            toastBannerText = banner
        )
    }

    fun claimMission(missionId: String): Boolean {
        val cur = _state.value
        val target = cur.missions.firstOrNull { it.id == missionId } ?: return false
        if (!target.completed || target.claimed) return false
        _state.value = cur.copy(
            totalDiamonds = cur.totalDiamonds + target.rewardDiamonds,
            totalBonusTokens = cur.totalBonusTokens + target.rewardTokens,
            missions = cur.missions.map { if (it.id == missionId) it.copy(claimed = true) else it }
        )
        return true
    }
}

object LiveBloque2RewardsBridge : Bloque2RewardsBridgeContract {
    override val isAvailable: Boolean = true
    override val statusMessage: String = "Motor de XP, Diamantes y Rachas activo (Bloque 2 ✓)"

    override fun previewOfferRewardHint(payout: Double, miles: Double, minutes: Int): String {
        val dpm = payout / miles.coerceAtLeast(0.1)
        val estXp = 10 + (if (payout >= 12.0) 15 else 0) + (if (dpm >= 2.0) 20 else 0)
        val estDia = 1 + (if (payout >= 12.0) 3 else 0) + (if (dpm >= 2.0) 2 else 0)
        return String.format(Locale.US, "+%d XP · +%d 💎 est.", estXp, estDia)
    }
}
