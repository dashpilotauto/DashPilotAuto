package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class ParsedOfferMetrics(
    val payoutDollars: Double,
    val distanceMiles: Double,
    val estimatedMinutes: Int,
    val dollarsPerMile: Double,
    val dollarsPerHour: Double,
    val isHighValueZoneDfw: Boolean,
    val isApartmentLikely: Boolean,
    val isStackedOffer: Boolean
)

object OfferLifecycleAndOptimizationEngine {
    private const val PREFS_NAME = "dashpilot_lifecycle_opt_v054"
    private const val KEY_AUTO_DISAPPEAR = "auto_disappear_enabled"
    private const val KEY_DISAPPEAR_SEC = "auto_disappear_seconds"
    private const val KEY_VOICE_ISOLATED_ENABLED = "voice_commands_isolated_enabled"

    private val _autoDisappearEnabled = MutableStateFlow(true)
    val autoDisappearEnabled: StateFlow<Boolean> = _autoDisappearEnabled

    // Tiempo ajustable (en segundos) en que desaparece la orden simulada sin acción (40s por defecto)
    private val _disappearAfterSeconds = MutableStateFlow(40)
    val disappearAfterSeconds: StateFlow<Int> = _disappearAfterSeconds

    private val _voiceIsolatedEnabled = MutableStateFlow(false)
    val voiceIsolatedEnabled: StateFlow<Boolean> = _voiceIsolatedEnabled

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _autoDisappearEnabled.value = prefs.getBoolean(KEY_AUTO_DISAPPEAR, true)
        _disappearAfterSeconds.value = prefs.getInt(KEY_DISAPPEAR_SEC, 40).coerceIn(5, 120)
        _voiceIsolatedEnabled.value = prefs.getBoolean(KEY_VOICE_ISOLATED_ENABLED, false)
    }

    fun setAutoDisappearEnabled(context: Context, enabled: Boolean) {
        _autoDisappearEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_DISAPPEAR, enabled)
            .apply()
    }

    fun setDisappearAfterSeconds(context: Context, seconds: Int) {
        val clamped = seconds.coerceIn(5, 120)
        _disappearAfterSeconds.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DISAPPEAR_SEC, clamped)
            .apply()
    }

    fun setVoiceIsolatedEnabled(context: Context, enabled: Boolean) {
        _voiceIsolatedEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VOICE_ISOLATED_ENABLED, enabled)
            .apply()
    }

    fun analyzeOfferText(
        rawText: String,
        fallbackPayout: Double = 0.0,
        fallbackMiles: Double = 0.0,
        fallbackMinutes: Int = 15,
        extraBufferMinutes: Int = 2
    ): ParsedOfferMetrics {
        val clean = rawText.replace(",", ".")
        val payoutMatch = Regex("""\$\s*([0-9]+(?:\.[0-9]{1,2})?)""").find(clean)
        val payout = payoutMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: fallbackPayout

        val milesMatch = Regex("""([0-9]+(?:\.[0-9]{1,2})?)\s*(?:mi|miles?|millas?)""", RegexOption.IGNORE_CASE).find(clean)
        val miles = (milesMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: fallbackMiles).coerceAtLeast(0.1)

        val minMatch = Regex("""([0-9]{1,3})\s*(?:min|mins?|minutos?)""", RegexOption.IGNORE_CASE).find(clean)
        val mins = (minMatch?.groupValues?.get(1)?.toIntOrNull() ?: fallbackMinutes).coerceAtLeast(1)

        val totalMins = (mins + extraBufferMinutes.coerceAtLeast(0)).coerceAtLeast(1)
        val dpm = payout / miles
        val dph = (payout / totalMins) * 60.0

        val lower = rawText.lowercase(Locale.US)
        val dfwZones = listOf("plano", "dallas", "garland", "carrollton", "richardson", "mckinney", "balch springs", "uptown", "knox", "lake highlands")
        val highZone = dfwZones.any { lower.contains(it) }
        val aptLikely = listOf("apt", "apt.", "unit", "bldg", "building", "#", "piso", "apartamento").any { lower.contains(it) }
        val stacked = listOf("2 orders", "stacked", "batch", "dos entregas", "múltiple").any { lower.contains(it) }

        return ParsedOfferMetrics(
            payoutDollars = payout,
            distanceMiles = miles,
            estimatedMinutes = mins,
            dollarsPerMile = dpm,
            dollarsPerHour = dph,
            isHighValueZoneDfw = highZone,
            isApartmentLikely = aptLikely,
            isStackedOffer = stacked
        )
    }
}
