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
            var firstItem: Any? = null
            for (m in DashPilotStateHolder::class.java.declaredMethods) {
                if (m.name.contains("gate", ignoreCase = true)) {
                    m.isAccessible = true
                    val res: Any? = when (m.parameterCount) {
                        0 -> m.invoke(DashPilotStateHolder)
                        1 -> if (m.parameterTypes[0] == Context::class.java) m.invoke(DashPilotStateHolder, context) else null
                        else -> null
                    }
                    if (res is Collection<*>) {
                        val iter = res.iterator()
                        if (iter.hasNext()) {
                            firstItem = iter.next()
                            break
                        }
                    }
                }
            }
            if (firstItem == null) {
                for (f in DashPilotStateHolder::class.java.declaredFields) {
                    if (f.name.contains("gate", ignoreCase = true)) {
                        f.isAccessible = true
                        val valObj: Any? = f.get(DashPilotStateHolder)
                        if (valObj is Collection<*>) {
                            val iter = valObj.iterator()
                            if (iter.hasNext()) {
                                firstItem = iter.next()
                                break
                            }
                        }
                    }
                }
            }
            val item = firstItem ?: return ""
            val codeField = item::class.java.declaredFields.firstOrNull {
                it.name in listOf("code", "gateCode")
            }
            codeField?.isAccessible = true
            val code = codeField?.get(item)?.toString()?.trim().orEmpty()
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
