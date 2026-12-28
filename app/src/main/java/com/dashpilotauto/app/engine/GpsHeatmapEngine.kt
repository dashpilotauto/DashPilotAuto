package com.dashpilotauto.app.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.dashpilotauto.app.data.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer
import kotlin.math.abs
import kotlin.math.round

enum class HeatmapTimeFilter(val label: String) {
    ALL("Todo"),
    MORNING("Mañana"),
    LUNCH("Almuerzo"),
    DINNER("Cena"),
    NIGHT("Noche")
}

data class GpsHeatmapPoint(
    val id: String,
    val lat: Double,
    val lng: Double,
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val merchant: String,
    val platform: String,
    val timestampMs: Long,
    val isManual: Boolean = false
)

data class HeatmapZone(
    val cellKey: String,
    val label: String,
    val centerLat: Double,
    val centerLng: Double,
    val ordersCount: Int,
    val manualPins: Int,
    val totalPayout: Double,
    val totalMiles: Double,
    val totalMinutes: Int,
    val dollarsPerHour: Double,
    val dollarsPerMile: Double,
    val hasOrders: Boolean,
    val dominantSlot: String
)

object GpsHeatmapEngine {
    private const val PREFS_NAME = "dp_gps_heatmap_v1"
    private const val KEY_POINTS_JSON = "points_json"
    private const val MAX_POINTS = 500
    private const val FRESH_FIX_MAX_AGE_MS = 180_000L

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)

    @Volatile
    private var lastObservedOrderTs = 0L

    private val _points = MutableStateFlow<List<GpsHeatmapPoint>>(emptyList())
    val points: StateFlow<List<GpsHeatmapPoint>> = _points.asStateFlow()

    private val _lastLocation = MutableStateFlow<Pair<Double, Double>?>(null)
    val lastLocation: StateFlow<Pair<Double, Double>?> = _lastLocation.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (!initialized.compareAndSet(false, true)) {
            refreshLastLocation(appCtx)
            return
        }

        val loaded = loadPoints(appCtx)
        _points.value = loaded
        refreshLastLocation(appCtx)

        val existingMaxTs = AppPrefs.historyRecords.value
            .filter { it.accepted }
            .maxOfOrNull { it.timestampMs } ?: 0L
        lastObservedOrderTs = maxOf(existingMaxTs, System.currentTimeMillis() - 2_000L)

        scope.launch {
            AppPrefs.historyRecords.collect { records ->
                val freshAccepted = records
                    .filter { it.accepted && it.timestampMs > lastObservedOrderTs }
                    .sortedBy { it.timestampMs }
                if (freshAccepted.isNotEmpty()) {
                    lastObservedOrderTs = freshAccepted.last().timestampMs
                    val loc = readBestLastLocation(appCtx)
                    if (loc != null && isValidCoord(loc.latitude, loc.longitude)) {
                        _lastLocation.value = loc.latitude to loc.longitude
                        freshAccepted.forEach { rec ->
                            appendPoint(
                                context = appCtx,
                                point = GpsHeatmapPoint(
                                    id = UUID.randomUUID().toString(),
                                    lat = loc.latitude,
                                    lng = loc.longitude,
                                    payout = rec.payout.coerceAtLeast(0.0),
                                    miles = rec.miles.coerceAtLeast(0.0),
                                    minutes = rec.minutes.coerceAtLeast(0),
                                    merchant = rec.merchant.trim().ifBlank { "Zona delivery" }.take(42),
                                    platform = rec.platformApp.trim().ifBlank { "Delivery" }.take(20),
                                    timestampMs = rec.timestampMs,
                                    isManual = false
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun refreshLastLocation(context: Context): Pair<Double, Double>? {
        val loc = readBestLastLocation(context.applicationContext) ?: return _lastLocation.value
        if (!isValidCoord(loc.latitude, loc.longitude)) return _lastLocation.value
        val pair = loc.latitude to loc.longitude
        _lastLocation.value = pair
        return pair
    }

    @SuppressLint("MissingPermission")
    fun saveManualZone(
        context: Context,
        customLabel: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val appCtx = context.applicationContext
        if (!hasLocationPermission(appCtx)) {
            onResult(false, "Activa el permiso de ubicación en Ajustes para guardar zonas GPS.")
            return
        }

        val cached = readBestLastLocation(appCtx)
        val cachedAgeMs = cached?.let { System.currentTimeMillis() - it.time } ?: Long.MAX_VALUE
        if (cached != null && isValidCoord(cached.latitude, cached.longitude) && cachedAgeMs <= FRESH_FIX_MAX_AGE_MS) {
            persistManualPoint(appCtx, cached.latitude, cached.longitude, customLabel, onResult)
            return
        }

        val lm = runCatching { appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager }.getOrNull()
        val provider = lm?.let { pickActiveProvider(it) }
        if (lm != null && provider != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val handled = AtomicBoolean(false)
            runCatching {
                lm.getCurrentLocation(
                    provider,
                    null as CancellationSignal?,
                    ContextCompat.getMainExecutor(appCtx),
                    Consumer { fresh: Location? ->
                        if (!handled.compareAndSet(false, true)) return@Consumer
                        val chosen = when {
                            fresh != null && isValidCoord(fresh.latitude, fresh.longitude) -> fresh
                            cached != null && isValidCoord(cached.latitude, cached.longitude) -> cached
                            else -> null
                        }
                        if (chosen != null) {
                            persistManualPoint(appCtx, chosen.latitude, chosen.longitude, customLabel, onResult)
                        } else {
                            onResult(false, "Sin señal GPS todavía. Abre Maps un segundo o muévete a exterior.")
                        }
                    }
                )
            }.onFailure {
                if (handled.compareAndSet(false, true)) {
                    if (cached != null && isValidCoord(cached.latitude, cached.longitude)) {
                        persistManualPoint(appCtx, cached.latitude, cached.longitude, customLabel, onResult)
                    } else {
                        onResult(false, "No se pudo leer tu ubicación GPS.")
                    }
                }
            }
            return
        }

        if (cached != null && isValidCoord(cached.latitude, cached.longitude)) {
            persistManualPoint(appCtx, cached.latitude, cached.longitude, customLabel, onResult)
        } else {
            onResult(false, "No hay ubicación GPS reciente. Activa el GPS e intenta de nuevo.")
        }
    }

    private fun persistManualPoint(
        context: Context,
        lat: Double,
        lng: Double,
        customLabel: String,
        onResult: (Boolean, String) -> Unit
    ) {
        _lastLocation.value = lat to lng
        val nextNum = _points.value.count { it.isManual } + 1
        val label = customLabel.trim().ifBlank { "Zona Hot #$nextNum" }.take(40)
        appendPoint(
            context = context,
            point = GpsHeatmapPoint(
                id = UUID.randomUUID().toString(),
                lat = lat,
                lng = lng,
                payout = 0.0,
                miles = 0.0,
                minutes = 0,
                merchant = label,
                platform = "MANUAL",
                timestampMs = System.currentTimeMillis(),
                isManual = true
            )
        )
        onResult(true, "Zona guardada: $label")
    }

    fun removeZone(context: Context, cellKey: String) {
        synchronized(lock) {
            val updated = _points.value.filterNot { cellKeyFor(it.lat, it.lng) == cellKey }
            _points.value = updated
            savePoints(context.applicationContext, updated)
        }
    }

    fun clearAll(context: Context) {
        synchronized(lock) {
            _points.value = emptyList()
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_POINTS_JSON)
                .apply()
        }
    }

    fun aggregateZones(
        rawPoints: List<GpsHeatmapPoint>,
        filter: HeatmapTimeFilter
    ): List<HeatmapZone> {
        val filtered = if (filter == HeatmapTimeFilter.ALL) {
            rawPoints
        } else {
            rawPoints.filter { slotForTimestamp(it.timestampMs) == filter }
        }
        if (filtered.isEmpty()) return emptyList()

        return filtered
            .groupBy { cellKeyFor(it.lat, it.lng) }
            .map { (key, list) ->
                val orders = list.filterNot { it.isManual }
                val manuals = list.filter { it.isManual }
                val avgLat = list.sumOf { it.lat } / list.size
                val avgLng = list.sumOf { it.lng } / list.size
                val payout = orders.sumOf { it.payout }
                val miles = orders.sumOf { it.miles }
                val mins = orders.sumOf { it.minutes }
                val dph = if (mins > 0) payout / (mins / 60.0) else 0.0
                val dpm = if (miles > 0.0) payout / miles else 0.0
                val topLabel = manuals.lastOrNull()?.merchant?.takeIf { it.isNotBlank() }
                    ?: orders.groupingBy { it.merchant }
                        .eachCount()
                        .maxByOrNull { it.value }
                        ?.key
                        ?.takeIf { it.isNotBlank() }
                    ?: "Zona ${String.format(Locale.US, "%.2f, %.2f", avgLat, avgLng)}"
                val domSlot = list.groupingBy { slotForTimestamp(it.timestampMs).label }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: HeatmapTimeFilter.ALL.label

                HeatmapZone(
                    cellKey = key,
                    label = topLabel,
                    centerLat = avgLat,
                    centerLng = avgLng,
                    ordersCount = orders.size,
                    manualPins = manuals.size,
                    totalPayout = payout,
                    totalMiles = miles,
                    totalMinutes = mins,
                    dollarsPerHour = dph,
                    dollarsPerMile = dpm,
                    hasOrders = orders.isNotEmpty(),
                    dominantSlot = domSlot
                )
            }
            .sortedWith(
                compareByDescending<HeatmapZone> { it.hasOrders }
                    .thenByDescending { it.dollarsPerHour }
                    .thenByDescending { it.ordersCount + it.manualPins }
            )
    }

    private fun slotForTimestamp(ts: Long): HeatmapTimeFilter {
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..10 -> HeatmapTimeFilter.MORNING
            in 11..16 -> HeatmapTimeFilter.LUNCH
            in 17..21 -> HeatmapTimeFilter.DINNER
            else -> HeatmapTimeFilter.NIGHT
        }
    }

    private fun cellKeyFor(lat: Double, lng: Double): String {
        val cLat = round(lat * 100.0) / 100.0
        val cLng = round(lng * 100.0) / 100.0
        return String.format(Locale.US, "%.2f,%.2f", cLat, cLng)
    }

    private fun isValidCoord(lat: Double, lng: Double): Boolean {
        if (!lat.isFinite() || !lng.isFinite()) return false
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return false
        return abs(lat) >= 0.0001 || abs(lng) >= 0.0001
    }

    private fun pickActiveProvider(lm: LocationManager): String? {
        return listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).firstOrNull { p -> runCatching { lm.isProviderEnabled(p) }.getOrDefault(false) }
    }

    @SuppressLint("MissingPermission")
    private fun readBestLastLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .filter { isValidCoord(it.latitude, it.longitude) }
                .maxByOrNull { it.time }
        }.getOrNull()
    }

    private fun appendPoint(context: Context, point: GpsHeatmapPoint) {
        synchronized(lock) {
            val mutable = _points.value.toMutableList()
            mutable.add(point)
            while (mutable.size > MAX_POINTS) {
                val dropIdx = mutable.indexOfFirst { !it.isManual }.takeIf { it >= 0 } ?: 0
                mutable.removeAt(dropIdx)
            }
            _points.value = mutable
            savePoints(context, mutable)
        }
    }

    private fun loadPoints(context: Context): List<GpsHeatmapPoint> {
        return runCatching {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_POINTS_JSON, null) ?: return emptyList()
            val arr = JSONArray(raw)
            val list = ArrayList<GpsHeatmapPoint>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val lat = o.optDouble("lat", Double.NaN)
                val lng = o.optDouble("lng", Double.NaN)
                if (!isValidCoord(lat, lng)) continue
                list.add(
                    GpsHeatmapPoint(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        lat = lat,
                        lng = lng,
                        payout = o.optDouble("payout", 0.0).coerceAtLeast(0.0),
                        miles = o.optDouble("miles", 0.0).coerceAtLeast(0.0),
                        minutes = o.optInt("minutes", 0).coerceAtLeast(0),
                        merchant = o.optString("merchant", "Zona").take(42),
                        platform = o.optString("platform", "Delivery").take(20),
                        timestampMs = o.optLong("ts", 0L),
                        isManual = o.optBoolean("manual", false)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun savePoints(context: Context, points: List<GpsHeatmapPoint>) {
        runCatching {
            val arr = JSONArray()
            points.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("lat", p.lat)
                        .put("lng", p.lng)
                        .put("payout", p.payout)
                        .put("miles", p.miles)
                        .put("minutes", p.minutes)
                        .put("merchant", p.merchant)
                        .put("platform", p.platform)
                        .put("ts", p.timestampMs)
                        .put("manual", p.isManual)
                )
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_POINTS_JSON, arr.toString())
                .apply()
        }
    }
}
