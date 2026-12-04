package com.dashpilotauto.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

object AppPrefs {
    private const val PREFS = "dashpilot_prefs_v3110"

    private val _bubbleState = MutableStateFlow(BubbleLiveOfferState())
    val bubbleState: StateFlow<BubbleLiveOfferState> = _bubbleState.asStateFlow()

    private val _savedBubbleSnapshots = MutableStateFlow<List<BubbleLiveOfferState>>(emptyList())
    val savedBubbleSnapshots: StateFlow<List<BubbleLiveOfferState>> = _savedBubbleSnapshots.asStateFlow()

    private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()

    private val _manualScanTrigger = MutableStateFlow(0L)
    val manualScanTrigger: StateFlow<Long> = _manualScanTrigger.asStateFlow()

    private val _bubbleTouchPassthrough = MutableStateFlow(false)
    val bubbleTouchPassthrough: StateFlow<Boolean> = _bubbleTouchPassthrough.asStateFlow()

    private val _bubbleEnabledFlow = MutableStateFlow(false)
    val bubbleEnabledFlow: StateFlow<Boolean> = _bubbleEnabledFlow.asStateFlow()

    private val _botPausedFlow = MutableStateFlow(false)
    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()

    @Volatile private var lastAutoExpandedOfferKey: String = ""
    @Volatile private var manualCollapseOverride: Boolean = false

    fun init(context: Context) {
        _bubbleEnabledFlow.value = isBubbleEnabled(context)
        _botPausedFlow.value = isBotPaused(context)
        loadHistory(context)
        loadSavedBubbleSnapshots(context)
    }

    fun requestImmediateScan() {
        manualCollapseOverride = false
        lastAutoExpandedOfferKey = ""
        _manualScanTrigger.value = System.currentTimeMillis()
    }

    fun setBubbleTouchPassthrough(passthrough: Boolean) {
        _bubbleTouchPassthrough.value = passthrough
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isBotPaused(c: Context) = prefs(c).getBoolean("bot_paused", false)
    fun setBotPaused(c: Context, paused: Boolean) {
        prefs(c).edit().putBoolean("bot_paused", paused).apply()
        _botPausedFlow.value = paused
    }

    fun isPauseWhenSearchingEnabled(c: Context) = prefs(c).getBoolean("pause_when_searching", true)
    fun setPauseWhenSearchingEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pause_when_searching", v).apply()

    fun isBubbleEnabled(c: Context) = prefs(c).getBoolean("bubble_enabled", false)
    fun setBubbleEnabled(c: Context, v: Boolean) {
        prefs(c).edit().putBoolean("bubble_enabled", v).apply()
        _bubbleEnabledFlow.value = v
    }

    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()

    fun isAutoRejectStep1Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step1", false)
    fun setAutoRejectStep1Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step1", v).apply()

    fun isAutoRejectStep2Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step2", false)
    fun setAutoRejectStep2Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step2", v).apply()

    fun isAutoRejectEnabled(c: Context) = isAutoRejectStep1Enabled(c) || isAutoRejectStep2Enabled(c)

    // Botón "Indicaciones" dentro de DoorDash (sin abrir Google Maps externo)
    fun isStoreDirectionsAutoEnabled(c: Context) = prefs(c).getBoolean("dd_store_indications_on", true)
    fun setStoreDirectionsAutoEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_store_indications_on", v).apply()

    fun isPickupRouteAutoEnabled(c: Context) = prefs(c).getBoolean("dd_pickup_indications_on", true)
    fun setPickupRouteAutoEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_pickup_indications_on", v).apply()

    fun isRouteDelayEnabled(c: Context) = prefs(c).getBoolean("dd_route_delay_on", true)
    fun setRouteDelayEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_route_delay_on", v).apply()

    fun getRouteDelaySeconds(c: Context) = prefs(c).getInt("dd_route_delay_sec", 1).coerceIn(0, 8)
    fun setRouteDelaySeconds(c: Context, v: Int) = prefs(c).edit().putInt("dd_route_delay_sec", v.coerceIn(0, 8)).apply()

    fun isAptFlagEnabled(c: Context) = prefs(c).getBoolean("dd_apt_flag_on", true)
    fun setAptFlagEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_apt_flag_on", v).apply()

    fun isDismissPopupsEnabled(c: Context) = prefs(c).getBoolean("dismiss_popups", false)
    fun setDismissPopupsEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dismiss_popups", v).apply()

    fun isMinPayoutFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_payout_on", true)
    fun setMinPayoutFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_payout_on", v).apply()
    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v.coerceAtLeast(0f)).apply()

    fun isMinDpmFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_dpm_on", true)
    fun setMinDpmFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_dpm_on", v).apply()
    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v.coerceAtLeast(0f)).apply()

    fun isMaxMilesFilterEnabled(c: Context) = prefs(c).getBoolean("filter_max_miles_on", true)
    fun setMaxMilesFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_max_miles_on", v).apply()
    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v.coerceAtLeast(0.1f)).apply()

    fun isMaxTimeFilterEnabled(c: Context) = prefs(c).getBoolean("filter_max_time_on", true)
    fun setMaxTimeFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_max_time_on", v).apply()
    fun getMaxTime(c: Context) = prefs(c).getInt("max_time", 30)
    fun setMaxTime(c: Context, v: Int) = prefs(c).edit().putInt("max_time", v.coerceAtLeast(1)).apply()

    fun isMaxMinPerMileEnabled(c: Context) = prefs(c).getBoolean("filter_max_mpm_on", true)
    fun setMaxMinPerMileEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_max_mpm_on", v).apply()
    fun getMaxMinPerMile(c: Context) = prefs(c).getFloat("max_mpm", 6.5f)
    fun setMaxMinPerMile(c: Context, v: Float) = prefs(c).edit().putFloat("max_mpm", v.coerceAtLeast(0.5f)).apply()

    fun isMinPerStopFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_per_stop_on", false)
    fun setMinPerStopFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_per_stop_on", v).apply()
    fun getMinPerStop(c: Context) = prefs(c).getFloat("min_per_stop", 6.0f)
    fun setMinPerStop(c: Context, v: Float) = prefs(c).edit().putFloat("min_per_stop", v.coerceAtLeast(0f)).apply()

    fun isHighRateOverrideEnabled(c: Context) = prefs(c).getBoolean("override_high_rate_on", true)
    fun setHighRateOverrideEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("override_high_rate_on", v).apply()
    fun getHighRateOverrideDpm(c: Context) = prefs(c).getFloat("override_high_rate_dpm", 2.5f)
    fun setHighRateOverrideDpm(c: Context, v: Float) = prefs(c).edit().putFloat("override_high_rate_dpm", v.coerceAtLeast(0.1f)).apply()

    fun isMinArFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_ar_on", false)
    fun setMinArFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_ar_on", v).apply()
    fun getMinAr(c: Context) = prefs(c).getInt("min_ar", 0)
    fun setMinAr(c: Context, v: Int) = prefs(c).edit().putInt("min_ar", v.coerceIn(0, 100)).apply()

    fun isStep1DelayEnabled(c: Context) = prefs(c).getBoolean("delay_step1_on", true)
    fun setStep1DelayEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("delay_step1_on", v).apply()
    fun getActionDelay(c: Context) = prefs(c).getInt("action_delay", 2).coerceIn(0, 15)
    fun setActionDelay(c: Context, v: Int) = prefs(c).edit().putInt("action_delay", v.coerceIn(0, 15)).apply()

    fun isStep2DelayEnabled(c: Context) = prefs(c).getBoolean("delay_step2_on", true)
    fun setStep2DelayEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("delay_step2_on", v).apply()
    fun getStep2Delay(c: Context) = prefs(c).getInt("step2_delay", 1).coerceIn(0, 10)
    fun setStep2Delay(c: Context, v: Int) = prefs(c).edit().putInt("step2_delay", v.coerceIn(0, 10)).apply()

    fun updateBubbleOffer(
        hasOffer: Boolean,
        phase: String,
        merchant: String,
        address: String,
        payout: Double,
        miles: Double,
        minutes: Int,
        verdict: String,
        statusSummary: String,
        autoExpand: Boolean = true
    ) {
        val cleanMerchant = merchant.ifBlank { "Tienda" }
        val offerKey = "$cleanMerchant|$payout|$miles|$minutes"
        val isNewOffer = hasOffer && offerKey != lastAutoExpandedOfferKey
        if (isNewOffer) {
            lastAutoExpandedOfferKey = offerKey
            manualCollapseOverride = false
        }
        val nextExpanded = when {
            !hasOffer -> false
            manualCollapseOverride -> false
            isNewOffer && autoExpand -> true
            else -> _bubbleState.value.expanded
        }
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = hasOffer,
            phase = phase,
            merchant = cleanMerchant,
            address = address.ifBlank { "Dirección pendiente" },
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = verdict,
            statusSummary = statusSummary,
            expanded = nextExpanded
        )
    }

    fun setBubbleExpanded(expanded: Boolean) {
        manualCollapseOverride = !expanded
        _bubbleState.value = _bubbleState.value.copy(expanded = expanded)
    }

    fun clearBubbleOffer() {
        lastAutoExpandedOfferKey = ""
        manualCollapseOverride = true
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = false,
            phase = "LIBRE",
            merchant = "Buscando ofertas",
            address = "Pantalla libre para Finalizar Dash",
            payout = 0.0,
            miles = 0.0,
            minutes = 0,
            verdict = "LISTO",
            statusSummary = "Sin oferta activa • Toques libres",
            expanded = false
        )
    }

    fun saveCurrentBubbleSnapshot(context: Context) {
        val current = _bubbleState.value
        if (!current.hasOffer || current.payout <= 0.0) return
        val updated = listOf(current.copy(expanded = false)) + _savedBubbleSnapshots.value
        val trimmed = updated.take(40)
        val arr = JSONArray()
        trimmed.forEach { snap ->
            arr.put(
                JSONObject().apply {
                    put("hasOffer", snap.hasOffer)
                    put("phase", snap.phase)
                    put("merchant", snap.merchant)
                    put("address", snap.address)
                    put("payout", snap.payout)
                    put("miles", snap.miles)
                    put("minutes", snap.minutes)
                    put("verdict", snap.verdict)
                    put("statusSummary", snap.statusSummary)
                }
            )
        }
        prefs(context).edit().putString("saved_bubble_snapshots", arr.toString()).apply()
        _savedBubbleSnapshots.value = trimmed
    }

    fun loadSavedBubbleSnapshots(context: Context): List<BubbleLiveOfferState> {
        val raw = prefs(context).getString("saved_bubble_snapshots", "[]") ?: "[]"
        val out = ArrayList<BubbleLiveOfferState>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    BubbleLiveOfferState(
                        hasOffer = obj.optBoolean("hasOffer", true),
                        phase = obj.optString("phase", "GUARDADA"),
                        merchant = obj.optString("merchant", "Tienda"),
                        address = obj.optString("address", "Dirección"),
                        payout = obj.optDouble("payout", 0.0),
                        miles = obj.optDouble("miles", 0.0),
                        minutes = obj.optInt("minutes", 0),
                        verdict = obj.optString("verdict", "GUARDADA"),
                        statusSummary = obj.optString("statusSummary", ""),
                        expanded = false
                    )
                )
            }
        } catch (_: Exception) {}
        _savedBubbleSnapshots.value = out
        return out
    }

    fun clearSavedBubbleSnapshots(context: Context) {
        prefs(context).edit().putString("saved_bubble_snapshots", "[]").apply()
        _savedBubbleSnapshots.value = emptyList()
    }

    private fun isJunkMerchant(name: String): Boolean {
        val low = name.trim().lowercase()
        if (low.length < 2 || low.length > 50) return true
        val junkTokens = listOf(
            "dashpilotauto", "abrir configuración", "abrir configuracion",
            "lecturas guardadas", "historial del automatizador", "ganancias garantizadas",
            "alcohol, edad 21+", "activa • despliega", "burbuja flotante",
            "motor activo según filtros", "dirección no detectada", "direccion no detectada",
            "antes de confirmar", "después:", "despues:"
        )
        if (junkTokens.any { low.contains(it) }) return true
        if (low.matches(Regex("""^\+?\$?\s*\d+(\.\d+)?$"""))) return true
        return false
    }

    fun loadHistory(context: Context): List<OrderHistoryRecord> {
        val raw = prefs(context).getString("history_json", "[]") ?: "[]"
        val list = ArrayList<OrderHistoryRecord>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                OrderHistoryRecord.fromJson(obj)?.let { rec ->
                    if (!isJunkMerchant(rec.merchant) && rec.payout > 0.0) {
                        list.add(rec)
                    }
                }
            }
        } catch (_: Exception) {}
        _historyRecords.value = list
        return list
    }

    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) {
        if (isJunkMerchant(record.merchant) || record.payout <= 0.0) return
        val current = loadHistory(context)
        // Evita duplicados exactos de la misma orden dentro de 45 segundos
        val isDuplicate = current.any { existing ->
            existing.merchant.equals(record.merchant, ignoreCase = true) &&
                abs(existing.payout - record.payout) < 0.01 &&
                abs(existing.miles - record.miles) < 0.15 &&
                existing.accepted == record.accepted &&
                abs(record.timestampMs - existing.timestampMs) < 45_000L
        }
        if (isDuplicate) return

        val updated = (listOf(record) + current).take(200)
        val arr = JSONArray()
        updated.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("history_json", arr.toString()).apply()
        _historyRecords.value = updated
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().putString("history_json", "[]").apply()
        _historyRecords.value = emptyList()
    }
}
