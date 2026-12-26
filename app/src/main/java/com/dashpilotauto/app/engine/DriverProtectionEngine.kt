package com.dashpilotauto.app.engine

import android.content.Context
import com.dashpilotauto.app.service.EvidenceRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class MultiAppEarningEntry(
    val id: String,
    val platform: String,
    val amount: Double,
    val note: String,
    val timestampMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("platform", platform)
        put("amount", amount)
        put("note", note)
        put("timestampMs", timestampMs)
    }

    companion object {
        fun fromJson(o: JSONObject): MultiAppEarningEntry? {
            val id = o.optString("id", "").trim()
            val platform = o.optString("platform", "").trim()
            if (id.isBlank() || platform.isBlank()) return null
            return MultiAppEarningEntry(
                id = id,
                platform = platform,
                amount = o.optDouble("amount", 0.0).coerceAtLeast(0.0),
                note = o.optString("note", ""),
                timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
            )
        }
    }
}

data class MaintenanceItem(
    val id: String,
    val title: String,
    val intervalMiles: Double,
    val milesSinceService: Double,
    val estimatedCostUsd: Double
) {
    val remainingMiles: Double get() = (intervalMiles - milesSinceService).coerceAtLeast(0.0)
    val progress: Float get() = if (intervalMiles <= 0.0) 0f else (milesSinceService / intervalMiles).toFloat().coerceIn(0f, 1f)
    val isDueSoon: Boolean get() = remainingMiles <= 500.0

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("intervalMiles", intervalMiles)
        put("milesSinceService", milesSinceService)
        put("estimatedCostUsd", estimatedCostUsd)
    }

    companion object {
        fun fromJson(o: JSONObject): MaintenanceItem? {
            val id = o.optString("id", "").trim()
            val title = o.optString("title", "").trim()
            if (id.isBlank() || title.isBlank()) return null
            return MaintenanceItem(
                id = id,
                title = title,
                intervalMiles = o.optDouble("intervalMiles", 5000.0).coerceAtLeast(100.0),
                milesSinceService = o.optDouble("milesSinceService", 0.0).coerceAtLeast(0.0),
                estimatedCostUsd = o.optDouble("estimatedCostUsd", 70.0).coerceAtLeast(0.0)
            )
        }
    }
}

data class DriverProtectionState(
    val evidenceList: List<EvidenceRecord> = emptyList(),
    val maintenanceItems: List<MaintenanceItem> = emptyList(),
    val totalTrackedMiles: Double = 0.0,
    val todayMultiAppEntries: List<MultiAppEarningEntry> = emptyList()
) {
    val recommendedDailyReserveUsd: Double
        get() = maintenanceItems.sumOf { item ->
            val costPerMile = if (item.intervalMiles > 0.0) item.estimatedCostUsd / item.intervalMiles else 0.0
            costPerMile * 85.0 // Estimación conservadora de 85 mi/día
        }

    val totalOtherAppsToday: Double
        get() = todayMultiAppEntries.sumOf { it.amount }
}

object DriverProtectionEngine {
    private const val PREFS_NAME = "dashpilot_protection_v1"
    private val _state = MutableStateFlow(DriverProtectionState())
    val state: StateFlow<DriverProtectionState> = _state.asStateFlow()
    @Volatile private var initialized = false

    private fun dayStamp(): String {
        val cal = Calendar.getInstance()
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    private fun defaultMaintenance(): List<MaintenanceItem> = listOf(
        MaintenanceItem("oil", "Cambio de Aceite", 5000.0, 0.0, 75.0),
        MaintenanceItem("tires", "Rotación de Llantas", 7500.0, 0.0, 45.0),
        MaintenanceItem("brakes", "Revisión de Frenos", 30000.0, 0.0, 260.0)
    )

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = dayStamp()
        val savedDay = p.getString("multiapp_day", today) ?: today
        val isNewDay = savedDay != today

        val evRaw = p.getString("evidence_json", "[]") ?: "[]"
        val evList = runCatching {
            val arr = JSONArray(evRaw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val uri = o.optString("uri", "")
                if (uri.isBlank()) null else EvidenceRecord(
                    uriString = uri,
                    timestampText = o.optString("ts", ""),
                    gpsText = o.optString("gps", ""),
                    labelText = o.optString("lbl", "")
                )
            }
        }.getOrDefault(emptyList())

        val maintRaw = p.getString("maint_json", null)
        val maintList = if (maintRaw.isNullOrBlank()) defaultMaintenance() else runCatching {
            val arr = JSONArray(maintRaw)
            val parsed = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(MaintenanceItem::fromJson) }
            if (parsed.isEmpty()) defaultMaintenance() else parsed
        }.getOrDefault(defaultMaintenance())

        val multiList = if (isNewDay) emptyList() else runCatching {
            val arr = JSONArray(p.getString("multiapp_json", "[]") ?: "[]")
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(MultiAppEarningEntry::fromJson) }
        }.getOrDefault(emptyList())

        val loaded = DriverProtectionState(
            evidenceList = evList,
            maintenanceItems = maintList,
            totalTrackedMiles = p.getFloat("total_miles", 0f).toDouble().coerceAtLeast(0.0),
            todayMultiAppEntries = multiList
        )
        _state.value = loaded
        if (isNewDay) persist(context, loaded)
        initialized = true
    }

    private fun persist(context: Context, st: DriverProtectionState) {
        val evArr = JSONArray().apply {
            st.evidenceList.take(40).forEach { e ->
                put(JSONObject().apply {
                    put("uri", e.uriString)
                    put("ts", e.timestampText)
                    put("gps", e.gpsText)
                    put("lbl", e.labelText)
                })
            }
        }
        val maintArr = JSONArray().apply { st.maintenanceItems.forEach { put(it.toJson()) } }
        val multiArr = JSONArray().apply { st.todayMultiAppEntries.forEach { put(it.toJson()) } }

        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("multiapp_day", dayStamp())
            .putString("evidence_json", evArr.toString())
            .putString("maint_json", maintArr.toString())
            .putFloat("total_miles", st.totalTrackedMiles.toFloat())
            .putString("multiapp_json", multiArr.toString())
            .apply()
        _state.value = st
    }

    @Synchronized
    fun addEvidenceRecord(context: Context, record: EvidenceRecord) {
        init(context)
        val cur = _state.value
        val updated = (listOf(record) + cur.evidenceList).take(40)
        persist(context, cur.copy(evidenceList = updated))
    }

    @Synchronized
    fun deleteEvidenceRecord(context: Context, uriString: String) {
        init(context)
        val cur = _state.value
        persist(context, cur.copy(evidenceList = cur.evidenceList.filterNot { it.uriString == uriString }))
    }

    @Synchronized
    fun recordAcceptedMiles(context: Context, miles: Double) {
        if (!miles.isFinite() || miles <= 0.0) return
        init(context)
        val cur = _state.value
        val updatedMaint = cur.maintenanceItems.map { item ->
            item.copy(milesSinceService = item.milesSinceService + miles)
        }
        persist(
            context,
            cur.copy(
                maintenanceItems = updatedMaint,
                totalTrackedMiles = cur.totalTrackedMiles + miles
            )
        )
    }

    @Synchronized
    fun resetMaintenanceItem(context: Context, itemId: String) {
        init(context)
        val cur = _state.value
        val updated = cur.maintenanceItems.map {
            if (it.id == itemId) it.copy(milesSinceService = 0.0) else it
        }
        persist(context, cur.copy(maintenanceItems = updated))
    }

    @Synchronized
    fun addMultiAppEarning(context: Context, platform: String, amount: Double, note: String = "") {
        if (platform.isBlank() || amount <= 0.0) return
        init(context)
        val cur = _state.value
        val entry = MultiAppEarningEntry(
            id = "ma_${System.currentTimeMillis()}",
            platform = platform.trim(),
            amount = amount,
            note = note.trim(),
            timestampMs = System.currentTimeMillis()
        )
        persist(context, cur.copy(todayMultiAppEntries = listOf(entry) + cur.todayMultiAppEntries))
    }

    @Synchronized
    fun deleteMultiAppEarning(context: Context, id: String) {
        init(context)
        val cur = _state.value
        persist(context, cur.copy(todayMultiAppEntries = cur.todayMultiAppEntries.filterNot { it.id == id }))
    }
}
