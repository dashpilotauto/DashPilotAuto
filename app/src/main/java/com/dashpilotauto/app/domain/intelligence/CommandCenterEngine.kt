package com.dashpilotauto.app.domain.intelligence

import kotlin.math.max
import kotlin.math.roundToInt

enum class UiDesignEngine(val displayName: String, val subtitle: String) {
    ONE_UI_9("Samsung One UI 9.0", "Ergonomía a una mano, squircles y paneles inferiores"),
    IOS_27("iOS 27 Spatial Glass", "Cristal translúcido, cápsula dinámica y bordes especulares"),
    ANDROID_EXPRESSIVE("Android Expressive", "Material de alto contraste y tarjetas tonales")
}

data class DailyFinancialTelemetry(
    val grossEarnings: Double = 0.0,
    val totalMiles: Double = 0.0,
    val activeMinutes: Int = 0,
    val acceptedCount: Int = 0,
    val rejectedCount: Int = 0,
    val dailyGoal: Double = 200.0,
    val fuelCostPerMile: Double = 0.14,
    val irsDeductionRate: Double = 0.70
) {
    val estimatedFuelExpense: Double get() = totalMiles * fuelCostPerMile
    val trueNetProfit: Double get() = max(0.0, grossEarnings - estimatedFuelExpense)
    val irsTaxDeductionSaved: Double get() = totalMiles * irsDeductionRate
    val realHourlyRate: Double get() = if (activeMinutes > 0) (trueNetProfit / (activeMinutes / 60.0)) else 0.0
    val dollarsPerMile: Double get() = if (totalMiles > 0.0) (grossEarnings / totalMiles) else 0.0
    val goalProgress: Float get() = if (dailyGoal > 0.0) (grossEarnings / dailyGoal).toFloat().coerceIn(0f, 1f) else 0f
}

data class GateCodeVaultItem(
    val id: String,
    val complexName: String,
    val code: String,
    val notes: String,
    val distanceMeters: Int
)

object CommandCenterEngine {
    fun evaluateSmartOffer(
        payout: Double,
        miles: Double,
        estimatedMinutes: Int,
        storeName: String,
        minDollarsPerMile: Double,
        minHourlyRate: Double,
        blacklistedStores: Set<String>,
        boomerangActive: Boolean,
        headsTowardBase: Boolean
    ): Pair<Boolean, String> {
        if (blacklistedStores.any { storeName.contains(it, ignoreCase = true) }) {
            return false to "Bloqueado: comercio en lista negra ($storeName)"
        }
        if (boomerangActive && !headsTowardBase) {
            return false to "Modo Boomerang activo: aleja de tu zona base"
        }
        val dpm = if (miles > 0.0) payout / miles else payout
        val effectiveHours = max(estimatedMinutes, 8) / 60.0
        val projectedHourly = payout / effectiveHours

        if (dpm < minDollarsPerMile) {
            return false to String.format("Bajo $/mi: $%.2f/mi (mínimo $%.2f)", dpm, minDollarsPerMile)
        }
        if (projectedHourly < minHourlyRate) {
            return false to String.format("Bajo $/hr real: $%.2f/hr (mínimo $%.2f)", projectedHourly, minHourlyRate)
        }
        return true to String.format("Aprobada: $%.2f/mi • $%.2f/hr proyectado", dpm, projectedHourly)
    }

    fun buildWhatsAppContactUrl(
        phoneDigits: String = "16826831558",
        senderName: String,
        category: String,
        messageBody: String,
        deviceId: String
    ): String {
        val rawText = buildString {
            append("Hola Josue (DashPilotAuto v0.4.0)\n")
            append("• Nombre: ${senderName.ifBlank { "Conductor" }}\n")
            append("• Motivo: $category\n")
            append("• ID Equipo: $deviceId\n")
            append("• Mensaje: $messageBody")
        }
        val encoded = java.net.URLEncoder.encode(rawText, "UTF-8")
        return "https://wa.me/$phoneDigits?text=$encoded"
    }

    fun formatPercent(progress: Float): Int = (progress * 100f).roundToInt()
}
