package com.dashpilotauto.app.data

import android.content.Context
import com.dashpilotauto.app.engine.DecisionHistoryEntry
import com.dashpilotauto.app.engine.FilterProfile
import com.dashpilotauto.app.engine.GateRecord
import com.dashpilotauto.app.engine.IndependentFeatureToggles
import org.json.JSONArray
import org.json.JSONObject

object DashPilotStorage {

    private const val PREFS_NAME = "dashpilot_auto_v015_prefs"
    private const val KEY_PROFILES = "saved_profiles_json"
    private const val KEY_ACTIVE_INDEX = "active_profile_index"
    private const val KEY_GATES = "saved_gates_json"
    private const val KEY_TOGGLES = "saved_toggles_json"
    private const val KEY_HISTORY = "saved_history_json"

    fun saveToggles(context: Context, toggles: IndependentFeatureToggles) {
        val obj = JSONObject().apply {
            put("bubbleExpansionEnabled", toggles.bubbleExpansionEnabled)
            put("oneTapGateCopyEnabled", toggles.oneTapGateCopyEnabled)
            put("lastOfferSummaryEnabled", toggles.lastOfferSummaryEnabled)
            put("quickProfileSwitchEnabled", toggles.quickProfileSwitchEnabled)
            put("rightBadgeEnabled", toggles.rightBadgeEnabled)
            put("voiceAlertsEnabled", toggles.voiceAlertsEnabled)
            put("autoAcceptEnabled", toggles.autoAcceptEnabled)
            put("autoDeclineEnabled", toggles.autoDeclineEnabled)
            put("safeHomeZoneEnabled", toggles.safeHomeZoneEnabled)
            put("homeReturnRescueEnabled", toggles.homeReturnRescueEnabled)
            put("autoScheduleEnabled", toggles.autoScheduleEnabled)
            put("endOfShiftStrictEnabled", toggles.endOfShiftStrictEnabled)
            put("merchantZoneFilterEnabled", toggles.merchantZoneFilterEnabled)
            put("bottleneckDetectorEnabled", toggles.bottleneckDetectorEnabled)
            put("hiddenTipDetectorEnabled", toggles.hiddenTipDetectorEnabled)
            put("arStreakShieldEnabled", toggles.arStreakShieldEnabled)
            put("mazeComplexAlertEnabled", toggles.mazeComplexAlertEnabled)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TOGGLES, obj.toString())
            .apply()
    }

    fun loadToggles(context: Context): IndependentFeatureToggles {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TOGGLES, null) ?: return IndependentFeatureToggles()
        return runCatching {
            val obj = JSONObject(raw)
            IndependentFeatureToggles(
                bubbleExpansionEnabled = obj.optBoolean("bubbleExpansionEnabled", true),
                oneTapGateCopyEnabled = obj.optBoolean("oneTapGateCopyEnabled", true),
                lastOfferSummaryEnabled = obj.optBoolean("lastOfferSummaryEnabled", true),
                quickProfileSwitchEnabled = obj.optBoolean("quickProfileSwitchEnabled", true),
                rightBadgeEnabled = obj.optBoolean("rightBadgeEnabled", true),
                voiceAlertsEnabled = obj.optBoolean("voiceAlertsEnabled", true),
                autoAcceptEnabled = obj.optBoolean("autoAcceptEnabled", true),
                autoDeclineEnabled = obj.optBoolean("autoDeclineEnabled", true),
                safeHomeZoneEnabled = obj.optBoolean("safeHomeZoneEnabled", false),
                homeReturnRescueEnabled = obj.optBoolean("homeReturnRescueEnabled", true),
                autoScheduleEnabled = obj.optBoolean("autoScheduleEnabled", false),
                endOfShiftStrictEnabled = obj.optBoolean("endOfShiftStrictEnabled", false),
                merchantZoneFilterEnabled = obj.optBoolean("merchantZoneFilterEnabled", false),
                bottleneckDetectorEnabled = obj.optBoolean("bottleneckDetectorEnabled", true),
                hiddenTipDetectorEnabled = obj.optBoolean("hiddenTipDetectorEnabled", true),
                arStreakShieldEnabled = obj.optBoolean("arStreakShieldEnabled", true),
                mazeComplexAlertEnabled = obj.optBoolean("mazeComplexAlertEnabled", true)
            )
        }.getOrDefault(IndependentFeatureToggles())
    }

    fun saveProfiles(context: Context, profiles: List<FilterProfile>, activeIndex: Int) {
        val array = JSONArray()
        profiles.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("minPayoutDollars", p.minPayoutDollars)
                put("minDollarsPerMile", p.minDollarsPerMile)
                put("minDollarsPerHour", p.minDollarsPerHour)
                put("minMiles", p.minMiles)
                put("maxMiles", p.maxMiles)
                put("minMinutes", p.minMinutes)
                put("maxMinutes", p.maxMinutes)
                put("maxStops", p.maxStops)
                put("maxMinutesPerMile", p.maxMinutesPerMile)
                put("apartmentExtraDollars", p.apartmentExtraDollars)
                put("rejectApartmentOrders", p.rejectApartmentOrders)
                put("rejectBadStackLegs", p.rejectBadStackLegs)
                put("requireBoostOrPlatinum", p.requireBoostOrPlatinum)
                put("arFloorPercent", p.arFloorPercent)
                put("arTargetLevelPercent", p.arTargetLevelPercent)
                put("blockDeclineIfArDropsBelowFloor", p.blockDeclineIfArDropsBelowFloor)
                put("allowDeclineWhenArStaysSame", p.allowDeclineWhenArStaysSame)
                put("autoAcceptEnabled", p.autoAcceptEnabled)
                put("autoDeclineEnabled", p.autoDeclineEnabled)
                put("voiceAlertsEnabled", p.voiceAlertsEnabled)
                put("bubbleBadgeDurationSeconds", p.bubbleBadgeDurationSeconds)
                put("safeHomeZoneKeyword", p.safeHomeZoneKeyword)
                put("homeReturnMinDollarsPerMile", p.homeReturnMinDollarsPerMile)
                put("scheduleStartHour", p.scheduleStartHour)
                put("scheduleEndHour", p.scheduleEndHour)
                put("shiftEndHour", p.shiftEndHour)
                put("endOfShiftMaxMiles", p.endOfShiftMaxMiles)
                put("hiddenTipMinPayout", p.hiddenTipMinPayout)
                put("hiddenTipMerchants", p.hiddenTipMerchants)
                put("bottleneckCorridors", p.bottleneckCorridors)
                put("blockedMerchantsOrZones", p.blockedMerchantsOrZones)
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
                        minDollarsPerHour = obj.optDouble("minDollarsPerHour", 18.0),
                        minMiles = obj.optDouble("minMiles", 1.0),
                        maxMiles = obj.optDouble("maxMiles", 500.0),
                        minMinutes = obj.optInt("minMinutes", 1),
                        maxMinutes = obj.optInt("maxMinutes", 500),
                        maxStops = obj.optInt("maxStops", 500),
                        maxMinutesPerMile = obj.optDouble("maxMinutesPerMile", 6.5),
                        apartmentExtraDollars = obj.optDouble("apartmentExtraDollars", 2.00),
                        rejectApartmentOrders = obj.optBoolean("rejectApartmentOrders", false),
                        rejectBadStackLegs = obj.optBoolean("rejectBadStackLegs", true),
                        requireBoostOrPlatinum = obj.optBoolean("requireBoostOrPlatinum", false),
                        arFloorPercent = obj.optInt("arFloorPercent", 25),
                        arTargetLevelPercent = obj.optInt("arTargetLevelPercent", 30),
                        blockDeclineIfArDropsBelowFloor = obj.optBoolean("blockDeclineIfArDropsBelowFloor", true),
                        allowDeclineWhenArStaysSame = obj.optBoolean("allowDeclineWhenArStaysSame", true),
                        autoAcceptEnabled = obj.optBoolean("autoAcceptEnabled", true),
                        autoDeclineEnabled = obj.optBoolean("autoDeclineEnabled", true),
                        voiceAlertsEnabled = obj.optBoolean("voiceAlertsEnabled", true),
                        bubbleBadgeDurationSeconds = obj.optInt("bubbleBadgeDurationSeconds", 4),
                        safeHomeZoneKeyword = obj.optString("safeHomeZoneKeyword", "Plano"),
                        homeReturnMinDollarsPerMile = obj.optDouble("homeReturnMinDollarsPerMile", 1.15),
                        scheduleStartHour = obj.optInt("scheduleStartHour", 11),
                        scheduleEndHour = obj.optInt("scheduleEndHour", 22),
                        shiftEndHour = obj.optInt("shiftEndHour", 22),
                        endOfShiftMaxMiles = obj.optDouble("endOfShiftMaxMiles", 5.0),
                        hiddenTipMinPayout = obj.optDouble("hiddenTipMinPayout", 6.50),
                        hiddenTipMerchants = obj.optString(
                            "hiddenTipMerchants",
                            "Jet's Pizza,Zalat Pizza,Chipotle,Chili's,Outback,Cheesecake Factory"
                        ),
                        bottleneckCorridors = obj.optString(
                            "bottleneckCorridors",
                            "Central Expy,LBJ,Northwest Hwy,I-35E"
                        ),
                        blockedMerchantsOrZones = obj.optString("blockedMerchantsOrZones", ""),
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

    fun saveHistory(context: Context, entries: List<DecisionHistoryEntry>) {
        val array = JSONArray()
        entries.take(100).forEach { e ->
            val obj = JSONObject().apply {
                put("id", e.id)
                put("merchantName", e.merchantName)
                put("payout", e.payout ?: JSONObject.NULL)
                put("miles", e.miles ?: JSONObject.NULL)
                put("minutes", e.minutes ?: JSONObject.NULL)
                put("actionLabel", e.actionLabel)
                put("reason", e.reason)
                put("timestampMillis", e.timestampMillis)
            }
            array.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY, array.toString())
            .apply()
    }

    fun loadHistory(context: Context): List<DecisionHistoryEntry> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val list = ArrayList<DecisionHistoryEntry>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    DecisionHistoryEntry(
                        id = obj.optString("id", "hist_$i"),
                        merchantName = obj.optString("merchantName", "DoorDash"),
                        payout = if (obj.isNull("payout")) null else obj.optDouble("payout"),
                        miles = if (obj.isNull("miles")) null else obj.optDouble("miles"),
                        minutes = if (obj.isNull("minutes")) null else obj.optInt("minutes"),
                        actionLabel = obj.optString("actionLabel", "DECISIÓN"),
                        reason = obj.optString("reason", ""),
                        timestampMillis = obj.optLong("timestampMillis", 0L)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}
