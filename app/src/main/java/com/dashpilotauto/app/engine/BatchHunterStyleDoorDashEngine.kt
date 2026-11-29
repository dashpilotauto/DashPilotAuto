package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class BatchHunterAdaptedConfig(
    val multiFilterMatchOr: Boolean = false,
    val eventCooldownMs: Long = 350L,
    val notifyWithoutAutoTap: Boolean = false,
    val minPayDollars: Double = 7.0,
    val maxDistanceMiles: Double = 8.0,
    val maxStopsOrCustomers: Int = 2,
    val zoneFilterText: String = "Cualquiera (DFW)"
)

object BatchHunterStyleDoorDashEngine {
    private const val PREFS_NAME = "dashpilot_bh_adapted_v057"
    private const val KEY_OR_MODE = "multi_filter_or"
    private const val KEY_COOLDOWN = "event_cooldown_ms"
    private const val KEY_NOTIFY_ONLY = "notify_without_auto_tap"
    private const val KEY_MIN_PAY = "min_pay_dollars"
    private const val KEY_MAX_MILES = "max_distance_miles"
    private const val KEY_MAX_STOPS = "max_stops_customers"
    private const val KEY_ZONE = "zone_filter_text"

    private var lastEventTimestampMs: Long = 0L

    private val _config = MutableStateFlow(BatchHunterAdaptedConfig())
    val config: StateFlow<BatchHunterAdaptedConfig> = _config

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _config.value = BatchHunterAdaptedConfig(
            multiFilterMatchOr = prefs.getBoolean(KEY_OR_MODE, false),
            eventCooldownMs = prefs.getLong(KEY_COOLDOWN, 350L).coerceIn(80L, 3000L),
            notifyWithoutAutoTap = prefs.getBoolean(KEY_NOTIFY_ONLY, false),
            minPayDollars = prefs.getFloat(KEY_MIN_PAY, 7.0f).toDouble(),
            maxDistanceMiles = prefs.getFloat(KEY_MAX_MILES, 8.0f).toDouble(),
            maxStopsOrCustomers = prefs.getInt(KEY_MAX_STOPS, 2).coerceIn(1, 6),
            zoneFilterText = prefs.getString(KEY_ZONE, "Cualquiera (DFW)") ?: "Cualquiera (DFW)"
        )
    }

    fun update(
        context: Context,
        multiFilterMatchOr: Boolean? = null,
        eventCooldownMs: Long? = null,
        notifyWithoutAutoTap: Boolean? = null,
        minPayDollars: Double? = null,
        maxDistanceMiles: Double? = null,
        maxStopsOrCustomers: Int? = null,
        zoneFilterText: String? = null
    ) {
        val cur = _config.value
        val next = cur.copy(
            multiFilterMatchOr = multiFilterMatchOr ?: cur.multiFilterMatchOr,
            eventCooldownMs = (eventCooldownMs ?: cur.eventCooldownMs).coerceIn(80L, 3000L),
            notifyWithoutAutoTap = notifyWithoutAutoTap ?: cur.notifyWithoutAutoTap,
            minPayDollars = (minPayDollars ?: cur.minPayDollars).coerceAtLeast(1.0),
            maxDistanceMiles = (maxDistanceMiles ?: cur.maxDistanceMiles).coerceAtLeast(0.5),
            maxStopsOrCustomers = (maxStopsOrCustomers ?: cur.maxStopsOrCustomers).coerceIn(1, 6),
            zoneFilterText = zoneFilterText ?: cur.zoneFilterText
        )
        _config.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_OR_MODE, next.multiFilterMatchOr)
            .putLong(KEY_COOLDOWN, next.eventCooldownMs)
            .putBoolean(KEY_NOTIFY_ONLY, next.notifyWithoutAutoTap)
            .putFloat(KEY_MIN_PAY, next.minPayDollars.toFloat())
            .putFloat(KEY_MAX_MILES, next.maxDistanceMiles.toFloat())
            .putInt(KEY_MAX_STOPS, next.maxStopsOrCustomers)
            .putString(KEY_ZONE, next.zoneFilterText)
            .apply()
    }

    fun canDispatchActionNow(): Boolean {
        val now = System.currentTimeMillis()
        val cooldown = _config.value.eventCooldownMs
        if ((now - lastEventTimestampMs) < cooldown) return false
        lastEventTimestampMs = now
        return true
    }

    fun evaluateDoorDashOffer(
        payout: Double,
        miles: Double,
        stops: Int,
        zoneName: String
    ): Boolean {
        val cfg = _config.value
        val payOk = payout >= cfg.minPayDollars
        val distOk = miles <= cfg.maxDistanceMiles
        val stopsOk = stops <= cfg.maxStopsOrCustomers
        val zoneOk = cfg.zoneFilterText.startsWith("Cualquiera") ||
            zoneName.contains(cfg.zoneFilterText, ignoreCase = true)

        val checks = listOf(payOk, distOk, stopsOk, zoneOk)
        return if (cfg.multiFilterMatchOr) checks.any { it } else checks.all { it }
    }
}
