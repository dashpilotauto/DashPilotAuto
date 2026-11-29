package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CustomDoorDashFilterRule(
    val id: Long,
    val title: String,
    val conditionSummary: String,
    val minPay: Double,
    val maxMiles: Double,
    val enabled: Boolean = true
)

data class ExtendedDoorDashSettings(
    val deliveryOnlyEnabled: Boolean = true,
    val shopAndDeliverEnabled: Boolean = true,
    val tapDelayMs: Long = 70L,
    val scrollSpeedMs: Long = 180L,
    val eventLimitMs: Long = 80L,
    val soundAlertEnabled: Boolean = true,
    val notificationAlertEnabled: Boolean = true
)

object BatchHunterExtendedDoorDashModule {
    private const val PREFS_NAME = "dashpilot_bh_extended_v058"

    private val _settings = MutableStateFlow(ExtendedDoorDashSettings())
    val settings: StateFlow<ExtendedDoorDashSettings> = _settings

    private val _customFilters = MutableStateFlow(
        listOf(
            CustomDoorDashFilterRule(
                id = 1L,
                title = "Default",
                conditionSummary = "Cualquier condición rentable",
                minPay = 6.0,
                maxMiles = 8.0,
                enabled = true
            )
        )
    )
    val customFilters: StateFlow<List<CustomDoorDashFilterRule>> = _customFilters

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _settings.value = ExtendedDoorDashSettings(
            deliveryOnlyEnabled = prefs.getBoolean("delivery_only", true),
            shopAndDeliverEnabled = prefs.getBoolean("shop_deliver", true),
            tapDelayMs = prefs.getLong("tap_delay_ms", 70L).coerceIn(0L, 2000L),
            scrollSpeedMs = prefs.getLong("scroll_speed_ms", 180L).coerceIn(40L, 2000L),
            eventLimitMs = prefs.getLong("event_limit_ms", 80L).coerceIn(20L, 2000L),
            soundAlertEnabled = prefs.getBoolean("sound_alert", true),
            notificationAlertEnabled = prefs.getBoolean("notif_alert", true)
        )
    }

    fun updateSettings(
        context: Context,
        deliveryOnlyEnabled: Boolean? = null,
        shopAndDeliverEnabled: Boolean? = null,
        tapDelayMs: Long? = null,
        scrollSpeedMs: Long? = null,
        eventLimitMs: Long? = null,
        soundAlertEnabled: Boolean? = null,
        notificationAlertEnabled: Boolean? = null
    ) {
        val cur = _settings.value
        val next = cur.copy(
            deliveryOnlyEnabled = deliveryOnlyEnabled ?: cur.deliveryOnlyEnabled,
            shopAndDeliverEnabled = shopAndDeliverEnabled ?: cur.shopAndDeliverEnabled,
            tapDelayMs = (tapDelayMs ?: cur.tapDelayMs).coerceIn(0L, 2000L),
            scrollSpeedMs = (scrollSpeedMs ?: cur.scrollSpeedMs).coerceIn(40L, 2000L),
            eventLimitMs = (eventLimitMs ?: cur.eventLimitMs).coerceIn(20L, 2000L),
            soundAlertEnabled = soundAlertEnabled ?: cur.soundAlertEnabled,
            notificationAlertEnabled = notificationAlertEnabled ?: cur.notificationAlertEnabled
        )
        _settings.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("delivery_only", next.deliveryOnlyEnabled)
            .putBoolean("shop_deliver", next.shopAndDeliverEnabled)
            .putLong("tap_delay_ms", next.tapDelayMs)
            .putLong("scroll_speed_ms", next.scrollSpeedMs)
            .putLong("event_limit_ms", next.eventLimitMs)
            .putBoolean("sound_alert", next.soundAlertEnabled)
            .putBoolean("notif_alert", next.notificationAlertEnabled)
            .apply()
    }

    fun addCustomFilter(title: String, conditionSummary: String, minPay: Double, maxMiles: Double) {
        val nextId = (_customFilters.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val rule = CustomDoorDashFilterRule(
            id = nextId,
            title = title.ifBlank { "Regla #$nextId" },
            conditionSummary = conditionSummary.ifBlank { "Mín $${minPay} • Máx ${maxMiles} mi" },
            minPay = minPay,
            maxMiles = maxMiles,
            enabled = true
        )
        _customFilters.value = _customFilters.value + rule
    }

    fun toggleCustomFilter(id: Long, enabled: Boolean) {
        _customFilters.value = _customFilters.value.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
    }

    fun removeCustomFilter(id: Long) {
        if (_customFilters.value.size <= 1) return
        _customFilters.value = _customFilters.value.filterNot { it.id == id }
    }
}
