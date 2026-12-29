package com.dashpilotauto.app.bloque1

/**
 * Contrato de integración preparado para el Bloque 2 (Recompensas, XP, Membresías y Comunidad).
 * Permanece explícitamente no disponible hasta implementar y autorizar el Bloque 2.
 */
interface Bloque2RewardsBridgeContract {
    val isAvailable: Boolean
    val statusMessage: String
    fun previewOfferRewardHint(payout: Double, miles: Double, minutes: Int): String?
}

object UnavailableBloque2RewardsBridge : Bloque2RewardsBridgeContract {
    override val isAvailable: Boolean = false
    override val statusMessage: String = "Módulo de recompensas pendiente (Bloque 2)"
    override fun previewOfferRewardHint(payout: Double, miles: Double, minutes: Int): String? = null
}

enum class DataReliability(val label: String) {
    LOW("Confiabilidad baja (<5 obs.)"),
    MEDIUM("Confiabilidad media (5-19 obs.)"),
    HIGH("Confiabilidad alta (20+ obs.)");

    companion object {
        fun fromObservations(count: Int): DataReliability = when {
            count >= 20 -> HIGH
            count >= 5 -> MEDIUM
            else -> LOW
        }
    }
}


object Bloque2BridgeRegistry {
    @Volatile
    var current: Bloque2RewardsBridgeContract = UnavailableBloque2RewardsBridge
}
