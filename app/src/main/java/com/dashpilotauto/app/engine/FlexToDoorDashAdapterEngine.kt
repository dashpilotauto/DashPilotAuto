package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class BubbleVisibilityMode(val label: String) {
    SHOW("Mostrar"),
    ALWAYS_SHOW("Siempre Visible"),
    HIDE("Ocultar")
}

data class DoorDashSubFilterTier(
    val priority: Int,
    val title: String,
    val zoneHint: String,
    val minPay: Double,
    val minDollarsPerMile: Double,
    val minDollarsPerHour: Double,
    val maxMiles: Double,
    val enabled: Boolean = true
)

data class DoorDashActivityLogEntry(
    val id: Long,
    val timestampLabel: String,
    val merchantAndZone: String,
    val payoutDollars: Double,
    val distanceMiles: Double,
    val durationMinutes: Int,
    val outcomeLabel: String
)

object FlexToDoorDashAdapterEngine {
    private const val PREFS_NAME = "dashpilot_flex_dd_adapter_v056"
    private const val KEY_USE_SUBFILTERS = "use_subfilters_mode"
    private const val KEY_IMMEDIATE_ACCEPT = "immediate_accept_enabled"
    private const val KEY_VISIBILITY_MODE = "bubble_visibility_mode"

    private val _useSubFilters = MutableStateFlow(true)
    val useSubFilters: StateFlow<Boolean> = _useSubFilters

    private val _immediateAcceptEnabled = MutableStateFlow(false)
    val immediateAcceptEnabled: StateFlow<Boolean> = _immediateAcceptEnabled

    private val _visibilityMode = MutableStateFlow(BubbleVisibilityMode.SHOW)
    val visibilityMode: StateFlow<BubbleVisibilityMode> = _visibilityMode

    private val _subFilterTiers = MutableStateFlow(
        listOf(
            DoorDashSubFilterTier(1, "Prioridad 1 • Alta Rentabilidad", "Plano / Dallas", 10.0, 2.20, 26.0, 7.5, true),
            DoorDashSubFilterTier(2, "Prioridad 2 • Ritmo Rápido", "Richardson / Garland", 6.5, 1.80, 22.0, 5.0, true),
            DoorDashSubFilterTier(3, "Prioridad 3 • Respaldo", "DFW General", 5.0, 1.50, 18.0, 10.0, true)
        )
    )
    val subFilterTiers: StateFlow<List<DoorDashSubFilterTier>> = _subFilterTiers

    private val _activityLogs = MutableStateFlow<List<DoorDashActivityLogEntry>>(emptyList())
    val activityLogs: StateFlow<List<DoorDashActivityLogEntry>> = _activityLogs

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _useSubFilters.value = prefs.getBoolean(KEY_USE_SUBFILTERS, true)
        _immediateAcceptEnabled.value = prefs.getBoolean(KEY_IMMEDIATE_ACCEPT, false)
        val visRaw = prefs.getString(KEY_VISIBILITY_MODE, BubbleVisibilityMode.SHOW.name)
        _visibilityMode.value = runCatching {
            BubbleVisibilityMode.valueOf(visRaw ?: BubbleVisibilityMode.SHOW.name)
        }.getOrDefault(BubbleVisibilityMode.SHOW)
    }

    fun setUseSubFilters(context: Context, enabled: Boolean) {
        _useSubFilters.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_USE_SUBFILTERS, enabled).apply()
    }

    fun setImmediateAcceptEnabled(context: Context, enabled: Boolean) {
        _immediateAcceptEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_IMMEDIATE_ACCEPT, enabled).apply()
    }

    fun setVisibilityMode(context: Context, mode: BubbleVisibilityMode) {
        _visibilityMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_VISIBILITY_MODE, mode.name).apply()
    }

    fun matchPriorityTier(payout: Double, miles: Double, minutes: Int): DoorDashSubFilterTier? {
        if (!_useSubFilters.value) return null
        val safeMiles = miles.coerceAtLeast(0.1)
        val safeMins = minutes.coerceAtLeast(1)
        val dpm = payout / safeMiles
        val dph = (payout / safeMins) * 60.0
        return _subFilterTiers.value
            .filter { it.enabled }
            .sortedBy { it.priority }
            .firstOrNull { tier ->
                payout >= tier.minPay &&
                    dpm >= tier.minDollarsPerMile &&
                    dph >= tier.minDollarsPerHour &&
                    miles <= tier.maxMiles
            }
    }

    fun logOfferActivity(
        timestampLabel: String,
        merchantAndZone: String,
        payoutDollars: Double,
        distanceMiles: Double,
        durationMinutes: Int,
        outcomeLabel: String
    ) {
        val entry = DoorDashActivityLogEntry(
            id = System.currentTimeMillis(),
            timestampLabel = timestampLabel,
            merchantAndZone = merchantAndZone,
            payoutDollars = payoutDollars,
            distanceMiles = distanceMiles,
            durationMinutes = durationMinutes,
            outcomeLabel = outcomeLabel
        )
        _activityLogs.value = (listOf(entry) + _activityLogs.value).take(50)
    }

    fun clearLogs() {
        _activityLogs.value = emptyList()
    }
}
