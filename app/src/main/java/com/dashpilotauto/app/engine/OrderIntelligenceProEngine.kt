package com.dashpilotauto.app.engine

import android.content.Context
import com.dashpilotauto.app.data.OrderHistoryRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class StoreSpeedLevel(val label: String, val emoji: String, val colorHex: Long) {
    FAST("Rápida", "🟢", 0xFF22C55EL),
    NORMAL("Normal", "🟡", 0xFFF59E0BL),
    SLOW("Lenta", "🔴", 0xFFEF4444L);

    companion object {
        fun fromWaitMinutes(avgMin: Double): StoreSpeedLevel = when {
            avgMin <= 5.5 -> FAST
            avgMin <= 10.5 -> NORMAL
            else -> SLOW
        }
    }
}

data class StoreWaitProfile(
    val storeName: String,
    val avgWaitMinutes: Double,
    val samples: Int,
    val lastUpdatedMs: Long
) {
    val speedLevel: StoreSpeedLevel get() = StoreSpeedLevel.fromWaitMinutes(avgWaitMinutes)

    fun toJson(): JSONObject = JSONObject().apply {
        put("storeName", storeName)
        put("avgWaitMinutes", avgWaitMinutes)
        put("samples", samples)
        put("lastUpdatedMs", lastUpdatedMs)
    }

    companion object {
        fun fromJson(o: JSONObject): StoreWaitProfile? {
            val name = o.optString("storeName", "").trim()
            if (name.isBlank()) return null
            return StoreWaitProfile(
                storeName = name,
                avgWaitMinutes = o.optDouble("avgWaitMinutes", 6.0).coerceIn(1.0, 60.0),
                samples = o.optInt("samples", 1).coerceAtLeast(1),
                lastUpdatedMs = o.optLong("lastUpdatedMs", System.currentTimeMillis())
            )
        }
    }
}

data class HomeReturnConfig(
    val enabled: Boolean = false,
    val homeKeywordsCsv: String = "Plano, 75074, 75075, Richardson",
    val maxHomeMiles: Double = 8.0
)

data class OrderIntelligenceState(
    val storeProfiles: List<StoreWaitProfile> = emptyList(),
    val homeConfig: HomeReturnConfig = HomeReturnConfig()
)

data class BubbleOfferAssistSignals(
    val storeBadgeText: String? = null,
    val storeBadgeColorHex: Long = 0xFF38BDF8L,
    val homeReturnText: String? = null
)

data class ProfitSlotMetric(
    val label: String,
    val ordersCount: Int,
    val totalPayout: Double,
    val avgDpm: Double,
    val avgDph: Double
)

object OrderIntelligenceProEngine {
    private const val PREFS_NAME = "dashpilot_order_intel_v1"
    private val _state = MutableStateFlow(OrderIntelligenceState())
    val state: StateFlow<OrderIntelligenceState> = _state.asStateFlow()
    @Volatile private var initialized = false

    private fun defaultStoreProfiles(): List<StoreWaitProfile> = listOf(
        StoreWaitProfile("Chick-fil-A", 3.5, 4, System.currentTimeMillis()),
        StoreWaitProfile("McDonald's", 5.0, 4, System.currentTimeMillis()),
        StoreWaitProfile("Chipotle", 7.5, 3, System.currentTimeMillis()),
        StoreWaitProfile("Wingstop", 14.0, 5, System.currentTimeMillis()),
        StoreWaitProfile("Popeyes", 13.5, 4, System.currentTimeMillis())
    )

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = p.getString("store_profiles_json", null)
        val stores = if (raw.isNullOrBlank()) {
            defaultStoreProfiles()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                val parsed = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(StoreWaitProfile::fromJson) }
                if (parsed.isEmpty()) defaultStoreProfiles() else parsed
            }.getOrDefault(defaultStoreProfiles())
        }
        val home = HomeReturnConfig(
            enabled = p.getBoolean("home_enabled", false),
            homeKeywordsCsv = p.getString("home_keywords", "Plano, 75074, 75075, Richardson") ?: "Plano, 75074, 75075, Richardson",
            maxHomeMiles = p.getFloat("home_max_miles", 8.0f).toDouble().coerceIn(1.0, 30.0)
        )
        _state.value = OrderIntelligenceState(storeProfiles = stores, homeConfig = home)
        initialized = true
    }

    private fun persist(context: Context, st: OrderIntelligenceState) {
        val arr = JSONArray().apply { st.storeProfiles.forEach { put(it.toJson()) } }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("store_profiles_json", arr.toString())
            .putBoolean("home_enabled", st.homeConfig.enabled)
            .putString("home_keywords", st.homeConfig.homeKeywordsCsv)
            .putFloat("home_max_miles", st.homeConfig.maxHomeMiles.toFloat())
            .apply()
        _state.value = st
    }

    @Synchronized
    fun recordStoreWait(context: Context, storeName: String, waitMinutes: Double) {
        init(context)
        val clean = storeName.trim()
        if (clean.isBlank()) return
        val safeWait = waitMinutes.coerceIn(1.0, 60.0)
        val cur = _state.value
        val existing = cur.storeProfiles.firstOrNull { it.storeName.equals(clean, ignoreCase = true) }
        val updatedList = if (existing != null) {
            val newSamples = existing.samples + 1
            val newAvg = ((existing.avgWaitMinutes * existing.samples) + safeWait) / newSamples.toDouble()
            cur.storeProfiles.map {
                if (it.storeName.equals(clean, ignoreCase = true)) {
                    it.copy(avgWaitMinutes = newAvg, samples = newSamples, lastUpdatedMs = System.currentTimeMillis())
                } else it
            }
        } else {
            listOf(StoreWaitProfile(clean, safeWait, 1, System.currentTimeMillis())) + cur.storeProfiles
        }.sortedByDescending { it.lastUpdatedMs }
        persist(context, cur.copy(storeProfiles = updatedList))
    }

    @Synchronized
    fun deleteStoreProfile(context: Context, storeName: String) {
        init(context)
        val cur = _state.value
        persist(context, cur.copy(storeProfiles = cur.storeProfiles.filterNot { it.storeName.equals(storeName, ignoreCase = true) }))
    }

    @Synchronized
    fun updateHomeConfig(context: Context, enabled: Boolean, keywordsCsv: String, maxMiles: Double) {
        init(context)
        val cur = _state.value
        persist(
            context,
            cur.copy(
                homeConfig = HomeReturnConfig(
                    enabled = enabled,
                    homeKeywordsCsv = keywordsCsv.trim(),
                    maxHomeMiles = maxMiles.coerceIn(1.0, 30.0)
                )
            )
        )
    }

    fun evaluateOfferSignals(merchant: String, address: String, miles: Double): BubbleOfferAssistSignals {
        val cur = _state.value
        val mLow = merchant.trim().lowercase(Locale.US)
        val matchedStore = if (mLow.isNotBlank() && mLow != "oferta doordash") {
            cur.storeProfiles.firstOrNull { p ->
                val pLow = p.storeName.lowercase(Locale.US)
                mLow.contains(pLow) || pLow.contains(mLow)
            }
        } else null

        val storeText = matchedStore?.let {
            val lvl = it.speedLevel
            "${lvl.emoji} ${it.storeName}: ${lvl.label} (~${String.format(Locale.US, "%.0f", it.avgWaitMinutes)} min)"
        }
        val storeColor = matchedStore?.speedLevel?.colorHex ?: 0xFF38BDF8L

        val homeCfg = cur.homeConfig
        val hay = "$merchant $address".lowercase(Locale.US)
        val homeHit = if (homeCfg.enabled && hay.isNotBlank() && (miles <= 0.0 || miles <= homeCfg.maxHomeMiles)) {
            homeCfg.homeKeywordsCsv
                .split(",")
                .map { it.trim() }
                .filter { it.length >= 2 }
                .firstOrNull { kw -> hay.contains(kw.lowercase(Locale.US)) }
        } else null

        val homeText = homeHit?.let { "🏠 Rumbo a casa: coincide con $it" }
        return BubbleOfferAssistSignals(storeText, storeColor, homeText)
    }

    fun computeBestTimeSlots(records: List<OrderHistoryRecord>): List<ProfitSlotMetric> {
        val accepted = records.filter { it.accepted && it.payout > 0.0 }
        if (accepted.isEmpty()) return emptyList()
        val slots = listOf(
            Triple(6, 11, "Mañana (6AM - 11AM)"),
            Triple(11, 14, "Almuerzo (11AM - 2PM)"),
            Triple(14, 17, "Tarde (2PM - 5PM)"),
            Triple(17, 21, "Cena Pico (5PM - 9PM)"),
            Triple(21, 24, "Noche (9PM - 12AM)"),
            Triple(0, 6, "Madrugada (12AM - 6AM)")
        )
        return slots.mapNotNull { (startH, endH, label) ->
            val group = accepted.filter {
                val h = Calendar.getInstance().apply { timeInMillis = it.timestampMs }.get(Calendar.HOUR_OF_DAY)
                h in startH until endH
            }
            if (group.isEmpty()) return@mapNotNull null
            val pay = group.sumOf { it.payout }
            val mi = group.sumOf { it.miles }.coerceAtLeast(0.1)
            val mins = group.sumOf { it.minutes }.coerceAtLeast(1)
            ProfitSlotMetric(label, group.size, pay, pay / mi, (pay / mins.toDouble()) * 60.0)
        }.sortedByDescending { it.avgDpm }
    }

    fun computeBestDays(records: List<OrderHistoryRecord>): List<ProfitSlotMetric> {
        val accepted = records.filter { it.accepted && it.payout > 0.0 }
        if (accepted.isEmpty()) return emptyList()
        val dayNames = listOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
        return accepted.groupBy {
            Calendar.getInstance().apply { timeInMillis = it.timestampMs }.get(Calendar.DAY_OF_WEEK)
        }.map { (dow, group) ->
            val pay = group.sumOf { it.payout }
            val mi = group.sumOf { it.miles }.coerceAtLeast(0.1)
            val mins = group.sumOf { it.minutes }.coerceAtLeast(1)
            val label = dayNames.getOrElse(dow - 1) { "Día" }
            ProfitSlotMetric(label, group.size, pay, pay / mi, (pay / mins.toDouble()) * 60.0)
        }.sortedByDescending { it.totalPayout }
    }

    fun computeBestStores(records: List<OrderHistoryRecord>): List<ProfitSlotMetric> {
        val accepted = records.filter { it.accepted && it.payout > 0.0 && it.merchant.isNotBlank() }
        if (accepted.isEmpty()) return emptyList()
        return accepted.groupBy { it.merchant.trim() }
            .map { (store, group) ->
                val pay = group.sumOf { it.payout }
                val mi = group.sumOf { it.miles }.coerceAtLeast(0.1)
                val mins = group.sumOf { it.minutes }.coerceAtLeast(1)
                ProfitSlotMetric(store, group.size, pay, pay / mi, (pay / mins.toDouble()) * 60.0)
            }
            .sortedByDescending { it.avgDpm }
            .take(8)
    }
}
