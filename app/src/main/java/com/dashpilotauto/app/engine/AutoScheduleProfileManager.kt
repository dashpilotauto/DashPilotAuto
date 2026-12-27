package com.dashpilotauto.app.engine

import android.content.Context
import com.dashpilotauto.app.data.AppPrefs
import java.util.Calendar

data class ScheduleProfileSlot(
    val id: String,
    val label: String,
    val startHour: Int,
    val endHour: Int,
    val minPay: Double,
    val minDpm: Double,
    val maxMiles: Double
)

object AutoScheduleProfileManager {
    private const val PREFS = "dashpilot_auto_schedule_profiles"
    private const val K_ENABLED = "enabled"
    private const val K_LAST_APPLIED_KEY = "last_applied_slot_day"

    private val defaultSlots = listOf(
        ScheduleProfileSlot("breakfast", "Desayuno (6am - 11am)", 6, 11, 6.50, 1.50, 6.0),
        ScheduleProfileSlot("lunch", "Almuerzo (11am - 3pm)", 11, 15, 7.50, 1.75, 6.5),
        ScheduleProfileSlot("dinner", "Cena Pico (5pm - 10pm)", 17, 22, 9.00, 2.00, 7.0),
        ScheduleProfileSlot("latenight", "Madrugada (10pm - 6am)", 22, 6, 8.00, 1.80, 5.5)
    )

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(K_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(K_ENABLED, enabled).apply()
        if (enabled) applyIfDue(context, force = true)
    }

    fun getSlots(context: Context): List<ScheduleProfileSlot> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return defaultSlots.map { def ->
            def.copy(
                minPay = p.getFloat("${def.id}_minPay", def.minPay.toFloat()).toDouble(),
                minDpm = p.getFloat("${def.id}_minDpm", def.minDpm.toFloat()).toDouble(),
                maxMiles = p.getFloat("${def.id}_maxMiles", def.maxMiles.toFloat()).toDouble()
            )
        }
    }

    fun saveSlot(context: Context, id: String, minPay: Double, minDpm: Double, maxMiles: Double) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("${id}_minPay", minPay.coerceAtLeast(1.0).toFloat())
            .putFloat("${id}_minDpm", minDpm.coerceAtLeast(0.5).toFloat())
            .putFloat("${id}_maxMiles", maxMiles.coerceAtLeast(1.0).toFloat())
            .apply()
    }

    fun currentSlot(context: Context, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): ScheduleProfileSlot? {
        return getSlots(context).firstOrNull { slot ->
            if (slot.startHour < slot.endHour) {
                hourOfDay in slot.startHour until slot.endHour
            } else {
                hourOfDay >= slot.startHour || hourOfDay < slot.endHour
            }
        }
    }

    fun applyIfDue(context: Context, force: Boolean = false): ScheduleProfileSlot? {
        if (!force && !isEnabled(context)) return null
        val cal = Calendar.getInstance()
        val slot = currentSlot(context, cal.get(Calendar.HOUR_OF_DAY)) ?: return null
        val dayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}-${slot.id}"
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!force && p.getString(K_LAST_APPLIED_KEY, "") == dayKey) return slot

        AppPrefs.applyShiftPresetFilters(context, slot.minPay, slot.minDpm, slot.maxMiles)
        p.edit().putString(K_LAST_APPLIED_KEY, dayKey).apply()
        return slot
    }
}
