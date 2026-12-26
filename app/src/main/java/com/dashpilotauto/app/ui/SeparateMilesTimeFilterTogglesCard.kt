package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object SeparateMilesTimeFilterState {
    private const val PREFS_NAME = "dashpilot_miles_time_toggles_v064"
    private const val KEY_MILES_ON = "miles_filter_enabled"
    private const val KEY_TIME_ON = "time_filter_enabled"
    private const val KEY_STOPS_ON = "stops_filter_enabled"
    private const val KEY_MAX_MILES = "max_miles_limit"
    private const val KEY_MAX_MINS = "max_minutes_limit"
    private const val KEY_MAX_STOPS = "max_stops_limit"

    private val _milesFilterEnabled = MutableStateFlow(true)
    val milesFilterEnabled: StateFlow<Boolean> = _milesFilterEnabled

    private val _timeFilterEnabled = MutableStateFlow(true)
    val timeFilterEnabled: StateFlow<Boolean> = _timeFilterEnabled

    private val _stopsFilterEnabled = MutableStateFlow(false)
    val stopsFilterEnabled: StateFlow<Boolean> = _stopsFilterEnabled

    private val _maxMilesLimit = MutableStateFlow(10.0)
    val maxMilesLimit: StateFlow<Double> = _maxMilesLimit

    private val _maxMinutesLimit = MutableStateFlow(45)
    val maxMinutesLimit: StateFlow<Int> = _maxMinutesLimit

    private val _maxStopsLimit = MutableStateFlow(4)
    val maxStopsLimit: StateFlow<Int> = _maxStopsLimit

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _milesFilterEnabled.value = prefs.getBoolean(KEY_MILES_ON, true)
        _timeFilterEnabled.value = prefs.getBoolean(KEY_TIME_ON, true)
        _stopsFilterEnabled.value = prefs.getBoolean(KEY_STOPS_ON, false)
        _maxMilesLimit.value = prefs.getFloat(KEY_MAX_MILES, 10.0f).toDouble().coerceIn(0.5, 50.0)
        _maxMinutesLimit.value = prefs.getInt(KEY_MAX_MINS, 45).coerceIn(5, 180)
        _maxStopsLimit.value = prefs.getInt(KEY_MAX_STOPS, 4).coerceIn(1, 8)
    }

    fun setMilesFilterEnabled(context: Context, enabled: Boolean) {
        _milesFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_MILES_ON, enabled).apply()
    }

    fun setTimeFilterEnabled(context: Context, enabled: Boolean) {
        _timeFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TIME_ON, enabled).apply()
    }

    fun setStopsFilterEnabled(context: Context, enabled: Boolean) {
        _stopsFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_STOPS_ON, enabled).apply()
    }

    fun setMaxMilesLimit(context: Context, miles: Double) {
        val clamped = miles.coerceIn(0.5, 50.0)
        _maxMilesLimit.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_MAX_MILES, clamped.toFloat()).apply()
    }

    fun setMaxMinutesLimit(context: Context, minutes: Int) {
        val clamped = minutes.coerceIn(5, 180)
        _maxMinutesLimit.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MAX_MINS, clamped).apply()
    }

    fun setMaxStopsLimit(context: Context, stops: Int) {
        val clamped = stops.coerceIn(1, 8)
        _maxStopsLimit.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MAX_STOPS, clamped).apply()
    }
}

@Composable
fun SeparateMilesTimeFilterTogglesCard() {
    // Eliminado visualmente para evitar que tape o estorbe la interacción con los demás parámetros
}
