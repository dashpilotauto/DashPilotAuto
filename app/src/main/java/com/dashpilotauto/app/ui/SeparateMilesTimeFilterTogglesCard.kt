package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import java.util.Locale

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
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        SeparateMilesTimeFilterState.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val milesEnabled by SeparateMilesTimeFilterState.milesFilterEnabled.collectAsState()
    val timeEnabled by SeparateMilesTimeFilterState.timeFilterEnabled.collectAsState()
    val stopsEnabled by SeparateMilesTimeFilterState.stopsFilterEnabled.collectAsState()
    val maxMiles by SeparateMilesTimeFilterState.maxMilesLimit.collectAsState()
    val maxMinutes by SeparateMilesTimeFilterState.maxMinutesLimit.collectAsState()
    val maxStops by SeparateMilesTimeFilterState.maxStopsLimit.collectAsState()

    // Integrado como bloque de parámetros individuales coherente con Parámetros de Rentabilidad y AR
    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Parámetros Individuales de Ruta (Millas, Tiempo y Paradas)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Parámetro 1: Distancia Máxima (mi)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.screenBackground.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Distancia Máx. (mi)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = milesEnabled,
                            onCheckedChange = { SeparateMilesTimeFilterState.setMilesFilterEnabled(context, it) }
                        )
                    }
                    Text(
                        text = if (milesEnabled) String.format(Locale.US, "Límite activo: %.1f millas", maxMiles) else "Desactivado (acepta cualquier distancia)",
                        fontSize = 12.sp,
                        color = if (milesEnabled) tokens.primaryAccent else tokens.bodyColor
                    )
                    if (milesEnabled) {
                        Slider(
                            value = maxMiles.toFloat(),
                            onValueChange = { SeparateMilesTimeFilterState.setMaxMilesLimit(context, it.toDouble()) },
                            valueRange = 1f..25f
                        )
                    }
                }
            }

            // Parámetro 2: Tiempo Máximo (min)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.screenBackground.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tiempo Máx. de Entrega (min)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = timeEnabled,
                            onCheckedChange = { SeparateMilesTimeFilterState.setTimeFilterEnabled(context, it) }
                        )
                    }
                    Text(
                        text = if (timeEnabled) "Límite activo: $maxMinutes minutos" else "Desactivado (acepta cualquier duración)",
                        fontSize = 12.sp,
                        color = if (timeEnabled) tokens.primaryAccent else tokens.bodyColor
                    )
                    if (timeEnabled) {
                        Slider(
                            value = maxMinutes.toFloat(),
                            onValueChange = { SeparateMilesTimeFilterState.setMaxMinutesLimit(context, it.toInt()) },
                            valueRange = 10f..90f
                        )
                    }
                }
            }

            // Parámetro 3: Paradas / Entregas Máximas (útil para stacks de 2 a 4 paradas)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.screenBackground.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Límite de Paradas / Stacks",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = stopsEnabled,
                            onCheckedChange = { SeparateMilesTimeFilterState.setStopsFilterEnabled(context, it) }
                        )
                    }
                    Text(
                        text = if (stopsEnabled) "Máximo permitido: $maxStops paradas" else "Desactivado (permite stacks y múltiples paradas)",
                        fontSize = 12.sp,
                        color = if (stopsEnabled) tokens.primaryAccent else tokens.bodyColor
                    )
                    if (stopsEnabled) {
                        Slider(
                            value = maxStops.toFloat(),
                            onValueChange = { SeparateMilesTimeFilterState.setMaxStopsLimit(context, it.toInt()) },
                            valueRange = 1f..6f
                        )
                    }
                }
            }
        }
    }
}
