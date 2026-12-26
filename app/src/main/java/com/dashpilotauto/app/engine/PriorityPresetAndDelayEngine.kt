package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.random.Random

data class PriorityOfferRule(
    val id: String,
    val priorityRank: Int,
    val name: String,
    val minPayDollars: Double,
    val minDollarsPerMile: Double,
    val maxMiles: Double,
    val enabled: Boolean = true
)

data class AutomationTuningConfig(
    val activePresetName: String = "Pico DFW Rentable",
    val acceptDelayMs: Long = 350L,
    val travelTimeAdjustMinutes: Int = 3,
    val stopAfterCatchEnabled: Boolean = false,
    val pausedAfterCatch: Boolean = false,
    val priorityRules: List<PriorityOfferRule> = listOf(
        PriorityOfferRule("p1_high_value", 1, "Prioridad 1 • Alto $/mi y pago sólido", 9.0, 2.20, 8.0, true),
        PriorityOfferRule("p2_fast_run", 2, "Prioridad 2 • Entrega rápida corta", 6.5, 1.80, 4.5, true),
        PriorityOfferRule("p3_steady", 3, "Prioridad 3 • Base rentable", 5.5, 1.50, 10.0, true)
    )
)

object PriorityPresetAndDelayEngine {
    private const val PREFS_NAME = "dashpilot_flex_adapted_v048"
    private const val KEY_PRESET = "active_preset_name"
    private const val KEY_DELAY_MS = "accept_delay_ms"
    private const val KEY_TRAVEL_ADJ = "travel_time_adj_min"
    private const val KEY_STOP_AFTER_CATCH = "stop_after_catch"
    private const val KEY_PAUSED_AFTER_CATCH = "paused_after_catch"

    private val _config = MutableStateFlow(AutomationTuningConfig())
    val config: StateFlow<AutomationTuningConfig> = _config

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val preset = prefs.getString(KEY_PRESET, "Pico DFW Rentable") ?: "Pico DFW Rentable"
        val delayMs = prefs.getLong(KEY_DELAY_MS, 350L).coerceIn(0L, 4000L)
        val travelAdj = prefs.getInt(KEY_TRAVEL_ADJ, 3).coerceIn(0, 25)
        val stopAfter = prefs.getBoolean(KEY_STOP_AFTER_CATCH, false)
        val paused = prefs.getBoolean(KEY_PAUSED_AFTER_CATCH, false)

        _config.value = applyPresetValues(preset, delayMs, travelAdj, stopAfter, paused)
    }

    fun applyPreset(context: Context, presetName: String) {
        val cur = _config.value
        val updated = applyPresetValues(
            presetName = presetName,
            delayMs = cur.acceptDelayMs,
            travelAdj = cur.travelTimeAdjustMinutes,
            stopAfter = cur.stopAfterCatchEnabled,
            paused = cur.pausedAfterCatch
        )
        _config.value = updated
        persist(context)
    }

    fun updateTuning(
        context: Context,
        acceptDelayMs: Long? = null,
        travelTimeAdjustMinutes: Int? = null,
        stopAfterCatchEnabled: Boolean? = null
    ) {
        val cur = _config.value
        _config.value = cur.copy(
            acceptDelayMs = (acceptDelayMs ?: cur.acceptDelayMs).coerceIn(0L, 4000L),
            travelTimeAdjustMinutes = (travelTimeAdjustMinutes ?: cur.travelTimeAdjustMinutes).coerceIn(0, 25),
            stopAfterCatchEnabled = stopAfterCatchEnabled ?: cur.stopAfterCatchEnabled
        )
        persist(context)
    }

    fun onOfferCaught(context: Context) {
        val cur = _config.value
        if (cur.stopAfterCatchEnabled) {
            _config.value = cur.copy(pausedAfterCatch = true)
            persist(context)
        }
    }

    fun clearCatchPause(context: Context) {
        _config.value = _config.value.copy(pausedAfterCatch = false)
        persist(context)
    }

    fun computeHumanizedAcceptWaitMs(): Long {
        val base = _config.value.acceptDelayMs
        val jitter = Random.nextLong(-75L, 125L)
        return (base + jitter).coerceAtLeast(0L)
    }

    fun matchesPrioritySubFilter(payoutDollars: Double, distanceMiles: Double): PriorityOfferRule? {
        val safeMiles = distanceMiles.coerceAtLeast(0.1)
        val dpm = payoutDollars / safeMiles
        return _config.value.priorityRules
            .filter { it.enabled }
            .sortedBy { it.priorityRank }
            .firstOrNull { rule ->
                payoutDollars >= rule.minPayDollars &&
                    dpm >= rule.minDollarsPerMile &&
                    distanceMiles <= rule.maxMiles
            }
    }

    private fun applyPresetValues(
        presetName: String,
        delayMs: Long,
        travelAdj: Int,
        stopAfter: Boolean,
        paused: Boolean
    ): AutomationTuningConfig {
        return when (presetName) {
            "Rush Rápido" -> AutomationTuningConfig(
                activePresetName = presetName,
                acceptDelayMs = 200L,
                travelTimeAdjustMinutes = 2,
                stopAfterCatchEnabled = stopAfter,
                pausedAfterCatch = paused,
                priorityRules = listOf(
                    PriorityOfferRule("p1_rush", 1, "Prioridad 1 • Alta velocidad", 7.0, 2.00, 5.0, true),
                    PriorityOfferRule("p2_rush", 2, "Prioridad 2 • Corta distancia", 5.5, 1.75, 3.5, true)
                )
            )
            "Lluvia / Alta Demanda" -> AutomationTuningConfig(
                activePresetName = presetName,
                acceptDelayMs = 300L,
                travelTimeAdjustMinutes = 5,
                stopAfterCatchEnabled = stopAfter,
                pausedAfterCatch = paused,
                priorityRules = listOf(
                    PriorityOfferRule("p1_rain", 1, "Prioridad 1 • Pago alto clima", 10.5, 2.40, 9.0, true),
                    PriorityOfferRule("p2_rain", 2, "Prioridad 2 • Margen reforzado", 8.0, 2.00, 6.0, true)
                )
            )
            else -> AutomationTuningConfig(
                activePresetName = "Pico DFW Rentable",
                acceptDelayMs = delayMs,
                travelTimeAdjustMinutes = travelAdj,
                stopAfterCatchEnabled = stopAfter,
                pausedAfterCatch = paused
            )
        }
    }

    private fun persist(context: Context) {
        val cur = _config.value
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRESET, cur.activePresetName)
            .putLong(KEY_DELAY_MS, cur.acceptDelayMs)
            .putInt(KEY_TRAVEL_ADJ, cur.travelTimeAdjustMinutes)
            .putBoolean(KEY_STOP_AFTER_CATCH, cur.stopAfterCatchEnabled)
            .putBoolean(KEY_PAUSED_AFTER_CATCH, cur.pausedAfterCatch)
            .apply()
    }
}
