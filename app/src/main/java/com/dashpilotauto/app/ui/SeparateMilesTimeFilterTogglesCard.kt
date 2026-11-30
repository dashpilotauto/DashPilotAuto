package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object SeparateMilesTimeFilterState {
    private const val PREFS_NAME = "dashpilot_miles_time_toggles_v063"
    private const val KEY_MILES_ON = "miles_filter_enabled"
    private const val KEY_TIME_ON = "time_filter_enabled"
    private const val KEY_MAX_MILES = "max_miles_limit"
    private const val KEY_MAX_MINS = "max_minutes_limit"

    private val _milesFilterEnabled = MutableStateFlow(true)
    val milesFilterEnabled: StateFlow<Boolean> = _milesFilterEnabled

    private val _timeFilterEnabled = MutableStateFlow(true)
    val timeFilterEnabled: StateFlow<Boolean> = _timeFilterEnabled

    private val _maxMilesLimit = MutableStateFlow(10.0)
    val maxMilesLimit: StateFlow<Double> = _maxMilesLimit

    private val _maxMinutesLimit = MutableStateFlow(45)
    val maxMinutesLimit: StateFlow<Int> = _maxMinutesLimit

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _milesFilterEnabled.value = prefs.getBoolean(KEY_MILES_ON, true)
        _timeFilterEnabled.value = prefs.getBoolean(KEY_TIME_ON, true)
        _maxMilesLimit.value = prefs.getFloat(KEY_MAX_MILES, 10.0f).toDouble().coerceIn(0.5, 50.0)
        _maxMinutesLimit.value = prefs.getInt(KEY_MAX_MINS, 45).coerceIn(5, 180)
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
}

@Composable
fun SeparateMilesTimeFilterTogglesCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        SeparateMilesTimeFilterState.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val milesEnabled by SeparateMilesTimeFilterState.milesFilterEnabled.collectAsState()
    val timeEnabled by SeparateMilesTimeFilterState.timeFilterEnabled.collectAsState()
    val maxMiles by SeparateMilesTimeFilterState.maxMilesLimit.collectAsState()
    val maxMinutes by SeparateMilesTimeFilterState.maxMinutesLimit.collectAsState()

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Interruptores Independientes • Millas y Tiempo",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )
            Text(
                text = "Decide por separado si deseas aplicar el límite de millas y/o el límite de tiempo en las ofertas.",
                fontSize = 12.sp,
                color = tokens.bodyColor
            )

            // Interruptor independiente para Millas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (milesEnabled) "Filtro de Millas: ACTIVO (Máx. ${"%.1f".format(maxMiles)} mi)" else "Filtro de Millas: APAGADO",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = milesEnabled,
                    onCheckedChange = { SeparateMilesTimeFilterState.setMilesFilterEnabled(context, it) }
                )
            }
            if (milesEnabled) {
                Slider(
                    value = maxMiles.toFloat(),
                    onValueChange = { SeparateMilesTimeFilterState.setMaxMilesLimit(context, it.toDouble()) },
                    valueRange = 1f..25f
                )
            }

            // Interruptor independiente para Tiempo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (timeEnabled) "Filtro de Tiempo: ACTIVO (Máx. ${maxMinutes} min)" else "Filtro de Tiempo: APAGADO",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = timeEnabled,
                    onCheckedChange = { SeparateMilesTimeFilterState.setTimeFilterEnabled(context, it) }
                )
            }
            if (timeEnabled) {
                Slider(
                    value = maxMinutes.toFloat(),
                    onValueChange = { SeparateMilesTimeFilterState.setMaxMinutesLimit(context, it.toInt()) },
                    valueRange = 10f..90f
                )
            }
        }
    }
}
