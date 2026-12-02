package com.dashpilotauto.app.widget

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import com.dashpilotauto.app.data.DashPilotStateHolder

object WidgetEnhancementManager {
    enum class ShiftProfile(val label: String) {
        NORMAL("Normal"),
        RAIN("Lluvia"),
        RUSH("Hora Pico")
    }

    data class DailyGoalMetrics(
        val earned: Double,
        val goal: Double,
        val progressPercent: Int,
        val dollarsPerHour: Double,
        val dollarsPerMile: Double
    )

    fun computeDailyMetrics(
        earned: Double,
        goal: Double = 160.0,
        activeMinutes: Int = 60,
        totalMiles: Double = 1.0
    ): DailyGoalMetrics {
        val safeGoal = if (goal <= 0.0) 160.0 else goal
        val pct = ((earned / safeGoal) * 100.0).toInt().coerceIn(0, 100)
        val hours = (activeMinutes.coerceAtLeast(1)) / 60.0
        val safeMiles = if (totalMiles <= 0.1) 1.0 else totalMiles
        return DailyGoalMetrics(
            earned = earned,
            goal = safeGoal,
            progressPercent = pct,
            dollarsPerHour = earned / hours,
            dollarsPerMile = earned / safeMiles
        )
    }

    fun acceptanceRateAlertText(currentAr: Int, targetMinAr: Int = 70): String {
        val margin = currentAr - targetMinAr
        return when {
            margin < 0 -> "AR $currentAr% (Bajo meta $targetMinAr%)"
            margin <= 2 -> "AR $currentAr% (A $margin rechazos de bajar)"
            else -> "AR $currentAr% (Zona segura • Meta $targetMinAr%)"
        }
    }

    fun copyLatestGateCodeFromWidget(context: Context): String {
        return try {
            val gates = DashPilotStateHolder.getSavedGates(context)
            val first = gates.firstOrNull() ?: return ""
            val codeField = first::class.java.declaredFields.firstOrNull {
                it.name in listOf("code", "gateCode")
            }
            codeField?.isAccessible = true
            val code = codeField?.get(first)?.toString()?.trim().orEmpty()
            if (code.isNotEmpty()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("DashPilot Gate Code", code))
                Toast.makeText(context, "Portón copiado: $code", Toast.LENGTH_SHORT).show()
            }
            code
        } catch (_: Exception) {
            ""
        }
    }
}
