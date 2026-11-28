package com.dashpilotauto.app.data

import android.content.Context
import com.dashpilotauto.app.engine.FilterProfile
import com.dashpilotauto.app.engine.GateRecord
import org.json.JSONArray
import org.json.JSONObject

object DashPilotStorage {

    private const val PREFS_NAME = "dashpilot_auto_v011_prefs"
    private const val KEY_PROFILES = "saved_profiles_json"
    private const val KEY_ACTIVE_INDEX = "active_profile_index"
    private const val KEY_GATES = "saved_gates_json"

    fun saveProfiles(context: Context, profiles: List<FilterProfile>, activeIndex: Int) {
        val array = JSONArray()
        profiles.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("minPayoutDollars", p.minPayoutDollars)
                put("minDollarsPerMile", p.minDollarsPerMile)
                put("minMiles", p.minMiles)
                put("maxMiles", p.maxMiles)
                put("minMinutes", p.minMinutes)
                put("maxMinutes", p.maxMinutes)
                put("apartmentExtraDollars", p.apartmentExtraDollars)
                put("rejectApartmentOrders", p.rejectApartmentOrders)
                put("rejectBadStackLegs", p.rejectBadStackLegs)
                put("arFloorPercent", p.arFloorPercent)
                put("blockDeclineIfArDropsBelowFloor", p.blockDeclineIfArDropsBelowFloor)
                put("allowDeclineWhenArStaysSame", p.allowDeclineWhenArStaysSame)
                put("autoAcceptEnabled", p.autoAcceptEnabled)
                put("autoDeclineEnabled", p.autoDeclineEnabled)
                put("voiceAlertsEnabled", p.voiceAlertsEnabled)
                put("activeWindowLabel", p.activeWindowLabel)
            }
            array.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILES, array.toString())
            .putInt(KEY_ACTIVE_INDEX, activeIndex)
            .apply()
    }

    fun loadProfiles(context: Context, fallback: List<FilterProfile>): Pair<List<FilterProfile>, Int> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROFILES, null) ?: return Pair(fallback, 0)
        return runCatching {
            val array = JSONArray(raw)
            if (array.length() == 0) return@runCatching Pair(fallback, 0)
            val list = ArrayList<FilterProfile>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    FilterProfile(
                        id = obj.optString("id", "profile_$i"),
                        name = obj.optString("name", "Perfil ${i + 1}"),
                        minPayoutDollars = obj.optDouble("minPayoutDollars", 7.50),
                        minDollarsPerMile = obj.optDouble("minDollarsPerMile", 1.80),
                        minMiles = obj.optDouble("minMiles", 1.0),
                        maxMiles = obj.optDouble("maxMiles", 500.0),
                        minMinutes = obj.optInt("minMinutes", 1),
                        maxMinutes = obj.optInt("maxMinutes", 500),
                        apartmentExtraDollars = obj.optDouble("apartmentExtraDollars", 2.00),
                        rejectApartmentOrders = obj.optBoolean("rejectApartmentOrders", false),
                        rejectBadStackLegs = obj.optBoolean("rejectBadStackLegs", true),
                        arFloorPercent = obj.optInt("arFloorPercent", 25),
                        blockDeclineIfArDropsBelowFloor = obj.optBoolean("blockDeclineIfArDropsBelowFloor", true),
                        allowDeclineWhenArStaysSame = obj.optBoolean("allowDeclineWhenArStaysSame", true),
                        autoAcceptEnabled = obj.optBoolean("autoAcceptEnabled", true),
                        autoDeclineEnabled = obj.optBoolean("autoDeclineEnabled", true),
                        voiceAlertsEnabled = obj.optBoolean("voiceAlertsEnabled", true),
                        activeWindowLabel = obj.optString("activeWindowLabel", "Todo el día")
                    )
                )
            }
            val idx = prefs.getInt(KEY_ACTIVE_INDEX, 0).coerceIn(0, list.lastIndex)
            Pair(list, idx)
        }.getOrDefault(Pair(fallback, 0))
    }

    fun saveGateRecords(context: Context, records: List<GateRecord>) {
        val array = JSONArray()
        records.forEach { r ->
            val obj = JSONObject().apply {
                put("id", r.id)
                put("address", r.address)
                put("gateCode", r.gateCode)
                put("notes", r.notes)
                put("timestampMillis", r.timestampMillis)
            }
            array.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GATES, array.toString())
            .apply()
    }

    fun loadGateRecords(context: Context): List<GateRecord> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_GATES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val list = ArrayList<GateRecord>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    GateRecord(
                        id = obj.optString("id", "gate_$i"),
                        address = obj.optString("address", "Sin dirección"),
                        gateCode = obj.optString("gateCode", "N/A"),
                        notes = obj.optString("notes", ""),
                        timestampMillis = obj.optLong("timestampMillis", 0L)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}