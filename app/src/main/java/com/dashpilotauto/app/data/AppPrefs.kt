package com.dashpilotauto.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

object AppPrefs {
    private const val PREFS = "dashpilot_prefs_v330"

    private val _bubbleState = MutableStateFlow(BubbleLiveOfferState())
    val bubbleState: StateFlow<BubbleLiveOfferState> = _bubbleState.asStateFlow()

    private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()

    fun init(context: Context) {
        loadHistory(context)
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()

    fun isAutoRejectEnabled(c: Context) = prefs(c).getBoolean("auto_reject", false)
    fun setAutoRejectEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject", v).apply()

    fun isAutoNavEnabled(c: Context) = prefs(c).getBoolean("auto_nav", false)
    fun setAutoNavEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav", v).apply()

    fun getActionDelay(c: Context) = prefs(c).getInt("action_delay", 2).coerceIn(0, 10)
    fun setActionDelay(c: Context, v: Int) = prefs(c).edit().putInt("action_delay", v.coerceIn(0, 10)).apply()

    fun getStep2Delay(c: Context) = prefs(c).getInt("step2_delay", 1).coerceIn(0, 5)
    fun setStep2Delay(c: Context, v: Int) = prefs(c).edit().putInt("step2_delay", v.coerceIn(0, 5)).apply()

    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v.coerceAtLeast(0f)).apply()

    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v.coerceAtLeast(0f)).apply()

    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v.coerceAtLeast(0.1f)).apply()

    fun getMaxTime(c: Context) = prefs(c).getInt("max_time", 30)
    fun setMaxTime(c: Context, v: Int) = prefs(c).edit().putInt("max_time", v.coerceAtLeast(1)).apply()

    fun getMinAr(c: Context) = prefs(c).getInt("min_ar", 0)
    fun setMinAr(c: Context, v: Int) = prefs(c).edit().putInt("min_ar", v.coerceIn(0, 100)).apply()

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
        val prevExpanded = _bubbleState.value.expanded
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = hasOffer,
            phase = phase,
            merchant = merchant.ifBlank { "Tienda" },
            address = address.ifBlank { "Dirección pendiente" },
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = verdict,
            statusSummary = statusSummary,
            expanded = if (hasOffer && autoExpand) true else prevExpanded
        )
    }

    fun setBubbleExpanded(expanded: Boolean) {
        _bubbleState.value = _bubbleState.value.copy(expanded = expanded)
    }

    fun clearBubbleOffer() {
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = false,
            phase = "ESPERA",
            merchant = "Sin oferta activa",
            address = "Esperando próxima orden",
            payout = 0.0,
            miles = 0.0,
            minutes = 0,
            verdict = "LISTO",
            statusSummary = "Sin oferta en pantalla",
            expanded = _bubbleState.value.expanded
        )
    }

    fun loadHistory(context: Context): List<OrderHistoryRecord> {
        val raw = prefs(context).getString("history_json", "[]") ?: "[]"
        val list = ArrayList<OrderHistoryRecord>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                OrderHistoryRecord.fromJson(obj)?.let { list.add(it) }
            }
        } catch (_: Exception) {}
        _historyRecords.value = list
        return list
    }

    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) {
        val current = loadHistory(context).toMutableList()
        current.add(0, record)
        val trimmed = current.take(150)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("history_json", arr.toString()).apply()
        _historyRecords.value = trimmed
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().putString("history_json", "[]").apply()
        _historyRecords.value = emptyList()
    }
}
