package com.dashpilotauto.app.data

import android.content.Context
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.engine.AccentPalette
import com.dashpilotauto.app.engine.AppThemeConfig
import com.dashpilotauto.app.engine.ChangelogVersionEntry
import com.dashpilotauto.app.engine.DecisionHistoryEntry
import com.dashpilotauto.app.engine.FilterProfile
import com.dashpilotauto.app.engine.GateRecord
import com.dashpilotauto.app.engine.IndependentFeatureToggles
import com.dashpilotauto.app.engine.UiDesignStyle
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DashPilotStorage {

    private const val PREFS_NAME = "dashpilot_auto_v031_prefs"
    private const val KEY_PROFILES = "saved_profiles_json"
    private const val KEY_ACTIVE_INDEX = "active_profile_index"
    private const val KEY_GATES = "saved_gates_json"
    private const val KEY_TOGGLES = "saved_toggles_json"
    private const val KEY_HISTORY = "saved_history_json"
    private const val KEY_THEME = "saved_theme_json"
    const val SCHEMA_VERSION = 2
    // D01_SCHEMA_MIGRATION
    fun runSchemaMigrationIfNeeded(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt("dashpilot_schema_version", 1) >= SCHEMA_VERSION) return SCHEMA_VERSION
        if (!prefs.contains("dashpilot_schema_v1_backup_json")) {
            prefs.edit().putString("dashpilot_schema_v1_backup_json", exportAllConfigJson(context)).apply()
        }
        val legacy = context.getSharedPreferences("dashpilot_prefs_v1", Context.MODE_PRIVATE)
        val ed = prefs.edit()
        if (!prefs.contains(KEY_HISTORY) && legacy.contains("history_json")) {
            legacy.getString("history_json", null)?.let { ed.putString(KEY_HISTORY, it) }
        }
        ed.putInt("dashpilot_schema_version", SCHEMA_VERSION).apply()
        return SCHEMA_VERSION
    }

    private const val DEFAULT_ARRIVAL_MSG =
        "Hola {nombre}, bendiciones. Ya llegué a la tienda y estoy aquí mismo esperando con mucho cuidado y dedicación que me entreguen tu orden. En cuanto me la den te avisaré enseguida para que estés pendiente. De verdad te agradezco muchísimo si al finalizar la entrega me regalas una buena calificación, me ayuda de corazón en mi trabajo. ¡Con mucho gusto te atiendo!"

    private const val DEFAULT_ON_THE_WAY_MSG =
        "Hola {nombre}, bendiciones. Ya retiré tu orden de la tienda y voy en camino hacia tu ubicación. ¡Cualquier detalle estoy pendiente!"

    private const val DEFAULT_DELAY_MSG =
        "Hola {nombre}, bendiciones. Sigo aquí en la tienda cuidando que preparen tu orden completa y en buen estado; te aviso en cuanto salga."

    private const val DEFAULT_DELIVERED_MSG =
        "Hola {nombre}, bendiciones. Tu orden ya quedó entregada con mucho cuidado. Si me apoyas con una buena calificación te lo agradeceré de corazón."

    fun saveTheme(context: Context, theme: AppThemeConfig) {
        val obj = JSONObject().apply {
            put("isLightMode", theme.isLightMode)
            put("designStyle", theme.designStyle.name)
            put("widgetDesignStyle", theme.widgetDesignStyle.name)
            put("widgetShowList", theme.widgetShowList)
            put("widgetCompactMode", theme.widgetCompactMode)
            put("widgetAutoRefreshEnabled", theme.widgetAutoRefreshEnabled)
            put("accentPalette", theme.accentPalette.name)
            put("customButtonHex", theme.customButtonHex)
            put("customCardHex", theme.customCardHex)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, obj.toString())
            .apply()
    }

    fun loadTheme(context: Context): AppThemeConfig {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME, null) ?: return AppThemeConfig()
        return runCatching {
            val obj = JSONObject(raw)
            val style = runCatching {
                UiDesignStyle.valueOf(obj.optString("designStyle", UiDesignStyle.ONE_UI_9.name))
            }.getOrDefault(UiDesignStyle.ONE_UI_9)
            val palette = runCatching {
                AccentPalette.valueOf(obj.optString("accentPalette", AccentPalette.DASH_RED.name))
            }.getOrDefault(AccentPalette.DASH_RED)
            val wStyle = runCatching {
                UiDesignStyle.valueOf(obj.optString("widgetDesignStyle", style.name))
            }.getOrDefault(style)
            AppThemeConfig(
                isLightMode = obj.optBoolean("isLightMode", true),
                designStyle = style,
                widgetDesignStyle = wStyle,
                widgetShowList = obj.optBoolean("widgetShowList", true),
                widgetCompactMode = obj.optBoolean("widgetCompactMode", false),
                widgetAutoRefreshEnabled = obj.optBoolean("widgetAutoRefreshEnabled", true),
                accentPalette = palette,
                customButtonHex = obj.optLong("customButtonHex", palette.hexColor),
                customCardHex = obj.optLong("customCardHex", if (obj.optBoolean("isLightMode", true)) 0xFFFFFFFF else 0xFF1E293B)
            )
        }.getOrDefault(AppThemeConfig())
    }

    fun saveToggles(context: Context, toggles: IndependentFeatureToggles) {
        val obj = JSONObject().apply {
            put("autoOpenDoorDashOnNotificationEnabled", toggles.autoOpenDoorDashOnNotificationEnabled)
            put("autoStoreArrivalMessageEnabled", toggles.autoStoreArrivalMessageEnabled)
            put("autoOnTheWayMessageEnabled", toggles.autoOnTheWayMessageEnabled)
            put("autoStoreDelayMessageEnabled", toggles.autoStoreDelayMessageEnabled)
            put("autoDeliveredBlessingsMessageEnabled", toggles.autoDeliveredBlessingsMessageEnabled)
            put("pickupDrinkReminderEnabled", toggles.pickupDrinkReminderEnabled)
            put("strictOfferScreenRequired", toggles.strictOfferScreenRequired)
            put("antiMisTapGuardEnabled", toggles.antiMisTapGuardEnabled)
            put("doubleReadLockEnabled", toggles.doubleReadLockEnabled)
            put("safeTapBoundsEnabled", toggles.safeTapBoundsEnabled)
            put("urgencyFastTrackEnabled", toggles.urgencyFastTrackEnabled)
            put("smartCallKeyboardPauseEnabled", toggles.smartCallKeyboardPauseEnabled)
            put("pauseOnSplitScreenEnabled", toggles.pauseOnSplitScreenEnabled)
            put("deadheadReturnEngineEnabled", toggles.deadheadReturnEngineEnabled)
            put("merchantWaitPenaltyEnabled", toggles.merchantWaitPenaltyEnabled)
            put("perStopAuditorEnabled", toggles.perStopAuditorEnabled)
            put("vehicleCostDeductionEnabled", toggles.vehicleCostDeductionEnabled)
            put("liveRoutesTrafficEnabled", toggles.liveRoutesTrafficEnabled)
            put("gpsGateRadiusAlertEnabled", toggles.gpsGateRadiusAlertEnabled)
            put("autoGateCaptureEnabled", toggles.autoGateCaptureEnabled)
            put("autoPauseStoreOnConsecutiveDeclinesEnabled", toggles.autoPauseStoreOnConsecutiveDeclinesEnabled)
            put("autoArFarmingThresholdEnabled", toggles.autoArFarmingThresholdEnabled)
            put("bubbleExpansionEnabled", toggles.bubbleExpansionEnabled)
            put("bubbleQuickTextsButtonEnabled", toggles.bubbleQuickTextsButtonEnabled)
            put("bubbleHudTelemetryEnabled", toggles.bubbleHudTelemetryEnabled)
            put("oneTapGateCopyEnabled", toggles.oneTapGateCopyEnabled)
            put("quickTemplatesEnabled", toggles.quickTemplatesEnabled)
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
            put("bottleneckMaxMinPerMileEnabled", toggles.bottleneckMaxMinPerMileEnabled)
            put("highValueOrderRescueEnabled", toggles.highValueOrderRescueEnabled)
            put("dropoffProximityAlertEnabled", toggles.dropoffProximityAlertEnabled)
            put("bubbleCompactPanelEnabled", toggles.bubbleCompactPanelEnabled)
            put("hiddenTipDetectorEnabled", toggles.hiddenTipDetectorEnabled)
            put("arStreakShieldEnabled", toggles.arStreakShieldEnabled)
            put("mazeComplexAlertEnabled", toggles.mazeComplexAlertEnabled)
            put("noTipShieldEnabled", toggles.noTipShieldEnabled)
            put("shopAndDeliverFilterEnabled", toggles.shopAndDeliverFilterEnabled)
            put("rainNightModeEnabled", toggles.rainNightModeEnabled)
            put("instantUnicornEnabled", toggles.instantUnicornEnabled)
            put("arFarmingModeEnabled", toggles.arFarmingModeEnabled)
            put("dashIntelligenceSyncEnabled", toggles.dashIntelligenceSyncEnabled)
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
                autoOpenDoorDashOnNotificationEnabled = obj.optBoolean("autoOpenDoorDashOnNotificationEnabled", true),
                autoStoreArrivalMessageEnabled = obj.optBoolean("autoStoreArrivalMessageEnabled", true),
                autoOnTheWayMessageEnabled = obj.optBoolean("autoOnTheWayMessageEnabled", true),
                autoStoreDelayMessageEnabled = obj.optBoolean("autoStoreDelayMessageEnabled", false),
                autoDeliveredBlessingsMessageEnabled = obj.optBoolean("autoDeliveredBlessingsMessageEnabled", false),
                pickupDrinkReminderEnabled = obj.optBoolean("pickupDrinkReminderEnabled", true),
                strictOfferScreenRequired = obj.optBoolean("strictOfferScreenRequired", true),
                antiMisTapGuardEnabled = obj.optBoolean("antiMisTapGuardEnabled", true),
                doubleReadLockEnabled = obj.optBoolean("doubleReadLockEnabled", true),
                safeTapBoundsEnabled = obj.optBoolean("safeTapBoundsEnabled", true),
                urgencyFastTrackEnabled = obj.optBoolean("urgencyFastTrackEnabled", true),
                smartCallKeyboardPauseEnabled = obj.optBoolean("smartCallKeyboardPauseEnabled", true),
                pauseOnSplitScreenEnabled = obj.optBoolean("pauseOnSplitScreenEnabled", true),
                deadheadReturnEngineEnabled = obj.optBoolean("deadheadReturnEngineEnabled", false),
                merchantWaitPenaltyEnabled = obj.optBoolean("merchantWaitPenaltyEnabled", false),
                perStopAuditorEnabled = obj.optBoolean("perStopAuditorEnabled", true),
                vehicleCostDeductionEnabled = obj.optBoolean("vehicleCostDeductionEnabled", true),
                liveRoutesTrafficEnabled = obj.optBoolean("liveRoutesTrafficEnabled", false),
                gpsGateRadiusAlertEnabled = obj.optBoolean("gpsGateRadiusAlertEnabled", true),
                autoGateCaptureEnabled = obj.optBoolean("autoGateCaptureEnabled", true),
                autoPauseStoreOnConsecutiveDeclinesEnabled = obj.optBoolean("autoPauseStoreOnConsecutiveDeclinesEnabled", true),
                autoArFarmingThresholdEnabled = obj.optBoolean("autoArFarmingThresholdEnabled", true),
                bubbleExpansionEnabled = obj.optBoolean("bubbleExpansionEnabled", true),
                bubbleQuickTextsButtonEnabled = obj.optBoolean("bubbleQuickTextsButtonEnabled", true),
                bubbleHudTelemetryEnabled = obj.optBoolean("bubbleHudTelemetryEnabled", true),
                oneTapGateCopyEnabled = obj.optBoolean("oneTapGateCopyEnabled", true),
                quickTemplatesEnabled = obj.optBoolean("quickTemplatesEnabled", true),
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
                bottleneckMaxMinPerMileEnabled = obj.optBoolean("bottleneckMaxMinPerMileEnabled", false),
                highValueOrderRescueEnabled = obj.optBoolean("highValueOrderRescueEnabled", true),
                hiddenTipDetectorEnabled = obj.optBoolean("hiddenTipDetectorEnabled", true),
                arStreakShieldEnabled = obj.optBoolean("arStreakShieldEnabled", true),
                mazeComplexAlertEnabled = obj.optBoolean("mazeComplexAlertEnabled", true),
                noTipShieldEnabled = obj.optBoolean("noTipShieldEnabled", true),
                shopAndDeliverFilterEnabled = obj.optBoolean("shopAndDeliverFilterEnabled", true),
                rainNightModeEnabled = obj.optBoolean("rainNightModeEnabled", false),
                instantUnicornEnabled = obj.optBoolean("instantUnicornEnabled", true),
                arFarmingModeEnabled = obj.optBoolean("arFarmingModeEnabled", false),
                dashIntelligenceSyncEnabled = obj.optBoolean("dashIntelligenceSyncEnabled", true)
            )
        }.getOrDefault(IndependentFeatureToggles())
    }

    fun saveProfiles(context: Context, profiles: List<FilterProfile>, activeIndex: Int) {
        val array = JSONArray()
        profiles.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("minPayoutEnabled", p.minPayoutEnabled)
                put("minPayoutDollars", p.minPayoutDollars)
                put("stackMinPayoutEnabled", p.stackMinPayoutEnabled)
                put("minDollarsForStackedOrders", p.minDollarsForStackedOrders)
                put("minDollarsPerExtraStop", p.minDollarsPerExtraStop)
                put("maxExtraMilesPerStop", p.maxExtraMilesPerStop)
                put("minDollarsPerMileEnabled", p.minDollarsPerMileEnabled)
                put("minDollarsPerMile", p.minDollarsPerMile)
                put("minDollarsPerHourEnabled", p.minDollarsPerHourEnabled)
                put("minDollarsPerHour", p.minDollarsPerHour)
                put("milesRangeEnabled", p.milesRangeEnabled)
                put("minMiles", p.minMiles)
                put("maxMiles", p.maxMiles)
                put("minutesRangeEnabled", p.minutesRangeEnabled)
                put("minMinutes", p.minMinutes)
                put("maxMinutes", p.maxMinutes)
                put("maxStopsEnabled", p.maxStopsEnabled)
                put("maxStops", p.maxStops)
                put("maxMinutesPerMile", p.maxMinutesPerMile)
                put("highValueRescueMinDollarsPerMile", p.highValueRescueMinDollarsPerMile)
                put("highValueRescueMinDollarsPerHour", p.highValueRescueMinDollarsPerHour)
                put("highValueRescueMinPayout", p.highValueRescueMinPayout)
                put("deadheadPenaltyFactor", p.deadheadPenaltyFactor)
                put("minNetDollarsPerMile", p.minNetDollarsPerMile)
                put("slowMerchantsList", p.slowMerchantsList)
                put("slowMerchantExtraMinutes", p.slowMerchantExtraMinutes)
                put("storeDelayMinutesThreshold", p.storeDelayMinutesThreshold)
                put("vehicleCostPerMile", p.vehicleCostPerMile)
                put("doubleReadDelayMs", p.doubleReadDelayMs)
                put("topSafeBoundPercent", p.topSafeBoundPercent)
                put("bottomSafeBoundPercent", p.bottomSafeBoundPercent)
                put("urgencyRemainingSecondsThreshold", p.urgencyRemainingSecondsThreshold)
                put("apartmentExtraDollars", p.apartmentExtraDollars)
                put("rejectApartmentOrders", p.rejectApartmentOrders)
                put("rejectBadStackLegs", p.rejectBadStackLegs)
                put("requireBoostOrPlatinum", p.requireBoostOrPlatinum)
                put("arFloorPercent", p.arFloorPercent)
                put("arTargetLevelPercent", p.arTargetLevelPercent)
                put("arFarmingTriggerBelowPercent", p.arFarmingTriggerBelowPercent)
                put("arFarmingStopAtPercent", p.arFarmingStopAtPercent)
                put("consecutiveDeclinesToPauseStore", p.consecutiveDeclinesToPauseStore)
                put("gateRadiusMeters", p.gateRadiusMeters)
                put("googleRoutesApiKey", p.googleRoutesApiKey)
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
                put("minEstimatedTipDollars", p.minEstimatedTipDollars)
                put("maxShopItems", p.maxShopItems)
                put("shopExtraDollars", p.shopExtraDollars)
                put("rainNightExtraDollars", p.rainNightExtraDollars)
                put("unicornMinPayout", p.unicornMinPayout)
                put("unicornMinDollarsPerMile", p.unicornMinDollarsPerMile)
                put("storeArrivalMessageTemplate", p.storeArrivalMessageTemplate)
                put("onTheWayMessageTemplate", p.onTheWayMessageTemplate)
                put("delayWaitMessageTemplate", p.delayWaitMessageTemplate)
                put("deliveredBlessingsMessageTemplate", p.deliveredBlessingsMessageTemplate)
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
                        minPayoutEnabled = obj.optBoolean("minPayoutEnabled", true),
                        minPayoutDollars = obj.optDouble("minPayoutDollars", 7.50),
                        stackMinPayoutEnabled = obj.optBoolean("stackMinPayoutEnabled", true),
                        minDollarsForStackedOrders = obj.optDouble("minDollarsForStackedOrders", 12.00),
                        minDollarsPerExtraStop = obj.optDouble("minDollarsPerExtraStop", 4.00),
                        maxExtraMilesPerStop = obj.optDouble("maxExtraMilesPerStop", 3.5),
                        minDollarsPerMileEnabled = obj.optBoolean("minDollarsPerMileEnabled", true),
                        minDollarsPerMile = obj.optDouble("minDollarsPerMile", 1.85),
                        minDollarsPerHourEnabled = obj.optBoolean("minDollarsPerHourEnabled", true),
                        minDollarsPerHour = obj.optDouble("minDollarsPerHour", 20.0),
                        milesRangeEnabled = obj.optBoolean("milesRangeEnabled", true),
                        minMiles = obj.optDouble("minMiles", 0.8),
                        maxMiles = obj.optDouble("maxMiles", 16.0),
                        minutesRangeEnabled = obj.optBoolean("minutesRangeEnabled", true),
                        minMinutes = obj.optInt("minMinutes", 1),
                        maxMinutes = obj.optInt("maxMinutes", 45),
                        maxStopsEnabled = obj.optBoolean("maxStopsEnabled", true),
                        maxStops = obj.optInt("maxStops", 4),
                        maxMinutesPerMile = obj.optDouble("maxMinutesPerMile", 6.5),
                        highValueRescueMinDollarsPerMile = obj.optDouble("highValueRescueMinDollarsPerMile", 2.50),
                        highValueRescueMinDollarsPerHour = obj.optDouble("highValueRescueMinDollarsPerHour", 24.0),
                        highValueRescueMinPayout = obj.optDouble("highValueRescueMinPayout", 12.00),
                        deadheadPenaltyFactor = obj.optDouble("deadheadPenaltyFactor", 0.45),
                        minNetDollarsPerMile = obj.optDouble("minNetDollarsPerMile", 1.40),
                        slowMerchantsList = obj.optString("slowMerchantsList", "Wingstop,Pecan Lodge,Cane Rosso"),
                        slowMerchantExtraMinutes = obj.optInt("slowMerchantExtraMinutes", 6),
                        storeDelayMinutesThreshold = obj.optInt("storeDelayMinutesThreshold", 7),
                        vehicleCostPerMile = obj.optDouble("vehicleCostPerMile", 0.22),
                        doubleReadDelayMs = obj.optLong("doubleReadDelayMs", 220L),
                        topSafeBoundPercent = obj.optInt("topSafeBoundPercent", 6),
                        bottomSafeBoundPercent = obj.optInt("bottomSafeBoundPercent", 6),
                        urgencyRemainingSecondsThreshold = obj.optInt("urgencyRemainingSecondsThreshold", 8),
                        apartmentExtraDollars = obj.optDouble("apartmentExtraDollars", 2.00),
                        rejectApartmentOrders = obj.optBoolean("rejectApartmentOrders", false),
                        rejectBadStackLegs = obj.optBoolean("rejectBadStackLegs", true),
                        requireBoostOrPlatinum = obj.optBoolean("requireBoostOrPlatinum", false),
                        arFloorPercent = obj.optInt("arFloorPercent", 25),
                        arTargetLevelPercent = obj.optInt("arTargetLevelPercent", 30),
                        arFarmingTriggerBelowPercent = obj.optInt("arFarmingTriggerBelowPercent", 22),
                        arFarmingStopAtPercent = obj.optInt("arFarmingStopAtPercent", 32),
                        consecutiveDeclinesToPauseStore = obj.optInt("consecutiveDeclinesToPauseStore", 3),
                        gateRadiusMeters = obj.optDouble("gateRadiusMeters", 150.0),
                        googleRoutesApiKey = obj.optString("googleRoutesApiKey", ""),
                        blockDeclineIfArDropsBelowFloor = obj.optBoolean("blockDeclineIfArDropsBelowFloor", true),
                        allowDeclineWhenArStaysSame = obj.optBoolean("allowDeclineWhenArStaysSame", true),
                        autoAcceptEnabled = obj.optBoolean("autoAcceptEnabled", true),
                        autoDeclineEnabled = obj.optBoolean("autoDeclineEnabled", true),
                        voiceAlertsEnabled = obj.optBoolean("voiceAlertsEnabled", true),
                        bubbleBadgeDurationSeconds = obj.optInt("bubbleBadgeDurationSeconds", 4),
                        safeHomeZoneKeyword = obj.optString("safeHomeZoneKeyword", "Plano"),
                        homeReturnMinDollarsPerMile = obj.optDouble("homeReturnMinDollarsPerMile", 1.25),
                        scheduleStartHour = obj.optInt("scheduleStartHour", 11),
                        scheduleEndHour = obj.optInt("scheduleEndHour", 22),
                        shiftEndHour = obj.optInt("shiftEndHour", 22),
                        endOfShiftMaxMiles = obj.optDouble("endOfShiftMaxMiles", 5.0),
                        hiddenTipMinPayout = obj.optDouble("hiddenTipMinPayout", 7.00),
                        hiddenTipMerchants = obj.optString("hiddenTipMerchants", "Zalat Pizza,Pecan Lodge,Velvet Taco,Cane Rosso,Loro Asian Smokehouse,Flower Child"),
                        bottleneckCorridors = obj.optString("bottleneckCorridors", "Central Expy,LBJ,Northwest Hwy,Irving Blvd,I-35E"),
                        blockedMerchantsOrZones = obj.optString("blockedMerchantsOrZones", ""),
                        minEstimatedTipDollars = obj.optDouble("minEstimatedTipDollars", 2.50),
                        maxShopItems = obj.optInt("maxShopItems", 12),
                        shopExtraDollars = obj.optDouble("shopExtraDollars", 3.00),
                        rainNightExtraDollars = obj.optDouble("rainNightExtraDollars", 2.50),
                        unicornMinPayout = obj.optDouble("unicornMinPayout", 20.00),
                        unicornMinDollarsPerMile = obj.optDouble("unicornMinDollarsPerMile", 2.75),
                        storeArrivalMessageTemplate = obj.optString("storeArrivalMessageTemplate", DEFAULT_ARRIVAL_MSG),
                        onTheWayMessageTemplate = obj.optString("onTheWayMessageTemplate", DEFAULT_ON_THE_WAY_MSG),
                        delayWaitMessageTemplate = obj.optString("delayWaitMessageTemplate", DEFAULT_DELAY_MSG),
                        deliveredBlessingsMessageTemplate = obj.optString("deliveredBlessingsMessageTemplate", DEFAULT_DELIVERED_MSG),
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
                put("latitude", r.latitude ?: JSONObject.NULL)
                put("longitude", r.longitude ?: JSONObject.NULL)
                put("isBlacklisted", r.isBlacklisted)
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
                        latitude = if (obj.isNull("latitude")) null else obj.optDouble("latitude"),
                        longitude = if (obj.isNull("longitude")) null else obj.optDouble("longitude"),
                        isBlacklisted = obj.optBoolean("isBlacklisted", false),
                        timestampMillis = obj.optLong("timestampMillis", 0L)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    fun saveHistory(context: Context, entries: List<DecisionHistoryEntry>) {
        val array = JSONArray()
        entries.take(250).forEach { e ->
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

    fun exportAllConfigJson(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return JSONObject().apply {
            put("version", "0.3.1")
            put("theme", prefs.getString(KEY_THEME, "{}"))
            put("toggles", prefs.getString(KEY_TOGGLES, "{}"))
            put("profiles", prefs.getString(KEY_PROFILES, "[]"))
            put("gates", prefs.getString(KEY_GATES, "[]"))
        }.toString(2)
    }

    fun importAllConfigJson(context: Context, jsonText: String): Boolean {
        return runCatching {
            val root = JSONObject(jsonText)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            if (root.has("theme")) prefs.putString(KEY_THEME, root.optString("theme"))
            if (root.has("toggles")) prefs.putString(KEY_TOGGLES, root.optString("toggles"))
            if (root.has("profiles")) prefs.putString(KEY_PROFILES, root.optString("profiles"))
            if (root.has("gates")) prefs.putString(KEY_GATES, root.optString("gates"))
            prefs.apply()
            true
        }.getOrDefault(false)
    }

    fun buildCsvReport(entries: List<DecisionHistoryEntry>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("hora,comercio,accion,pago_usd,millas,minutos,motivo")
        entries.forEach { e ->
            val h = fmt.format(Date(e.timestampMillis))
            val m = e.merchantName.replace(",", " ")
            val r = e.reason.replace(",", " ")
            sb.appendLine("$h,$m,${e.actionLabel},${e.payout ?: 0.0},${e.miles ?: 0.0},${e.minutes ?: 0},$r")
        }
        return sb.toString()
    }

    private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"

    fun shouldOpenChangelogOnLaunch(context: Context, currentVersionCode: Int): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, -1)
        return lastSeen != currentVersionCode
    }

    fun markChangelogSeen(context: Context, currentVersionCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LAST_SEEN_VERSION_CODE, currentVersionCode)
            .apply()
    }

    fun defaultChangelogEntries(): List<ChangelogVersionEntry> = listOf(
        ChangelogVersionEntry(
            versionName = "v${BuildConfig.VERSION_NAME}",
            versionCode = BuildConfig.VERSION_CODE,
            title = "Novedades v0.4.1 (Build 42) y ChangeLog Actualizado",
            highlights = listOf(
                "Abre automáticamente la pestaña ChangeLog al instalar o actualizar a una nueva versión.",
                "Muestra arriba los cambios de la versión actual y debajo el historial completo de versiones anteriores.",
                "Mantiene coherencia visual profesional en One UI 9 e iPhone con margen superior seguro."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.3.0",
            versionCode = 21,
            title = "Widgets Redimensionables y Textos Rápidos con Autocompletado en Chat",
            highlights = listOf(
                "3 widgets redimensionables (Ganancias y Aceptadas, Radar de Portones y Jornada y AR) con temas iPhone y One UI 9.",
                "Submenú desplegable de Textos Rápidos en la burbuja para copiar y pegar automáticamente en el chat.",
                "Mayor estabilidad en la sincronización de estados y acciones rápidas."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.9",
            versionCode = 20,
            title = "Refinamiento de Controles, Burbuja y Simulación Centrada en Mapa",
            highlights = listOf(
                "Mejora visual de interruptores y casillas de filtros con acentos temáticos.",
                "Flujo de simulación centrado en el mapa esperando orden, mostrando la oferta y volviendo al mapa."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.8",
            versionCode = 19,
            title = "Controles Directos en Widgets y Modo Compacto de Burbuja",
            highlights = listOf(
                "Botones directos en el widget para Pausa, Lluvia, Portón y Refrescar.",
                "Modo compacto opcional en el panel expandido de la burbuja."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.7",
            versionCode = 18,
            title = "Control de Automatización en Simulación y Widgets Temáticos",
            highlights = listOf(
                "Interruptor dedicado para activar o desactivar la automatización dentro de la simulación.",
                "Widgets iniciales de escritorio con total aceptado y listado de órdenes."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.6",
            versionCode = 17,
            title = "Reconocimiento Resiliente, Portones y Reintentos de Chat",
            highlights = listOf(
                "Lectura tolerante a nodos fragmentados en pantalla y captura/copia reforzada de portones y edificios.",
                "Reintento escalonado para envío de mensajes a clientes con saludo de bendiciones."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.5",
            versionCode = 16,
            title = "Switch de Cuello de Botella y Rescate de Órdenes Rentables",
            highlights = listOf(
                "Switch individual para activar o desactivar la regla de Máx min/mi.",
                "Rescate automático de órdenes de alto pago, buen $/mi y $/h para no perder pedidos rentables."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v${BuildConfig.VERSION_NAME}",
            versionCode = BuildConfig.VERSION_CODE,
            title = "Autocorrector de Parámetros, Catálogo DFW y Ayuda (?)",
            highlights = listOf(
                "Botón autocorrector para restablecer valores sugeridos según rentabilidad.",
                "Simulador con comercios de Dallas/DFW, órdenes simples y stacks de casas y apartamentos.",
                "Nombres formales de parámetros y botones de ayuda (?) explicando función y finalidad."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.3",
            versionCode = 14,
            title = "Doble Lectura, Márgenes Seguros, Millas Muertas y Espera en Tienda",
            highlights = listOf(
                "Bloqueo de doble lectura, márgenes seguros de pantalla y disparo rápido por urgencia.",
                "Penalización por millas muertas, espera en comercios lentos, auditoría de stacks y costo por milla."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.2",
            versionCode = 13,
            title = "Pestaña Textos Rápidos, Margen Superior y Logo Restaurado",
            highlights = listOf(
                "Pestaña individual de Textos Rápidos con textos configurables y botón en burbuja extendida.",
                "Margen superior seguro (statusBarsPadding) y restauración del logo ic_dashpilot_logo."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.2.1",
            versionCode = 12,
            title = "Tráfico en Vivo, Radio GPS 150m y Pruebas Unitarias",
            highlights = listOf(
                "Integración con Google Routes API, alerta GPS de 150m para portones y segundo mensaje en ruta.",
                "Importación/exportación JSON, reporte CSV y pruebas unitarias."
            )
        ),
        ChangelogVersionEntry(
            versionName = "v0.1.0 – v0.2.0",
            versionCode = 11,
            title = "Base del Piloto Automático, Doble Rechazo, AR y Recogida en Tienda",
            highlights = listOf(
                "Motor de auto-aceptar y doble rechazo con protección de Acceptance Rate (AR) y Farming AR.",
                "Burbuja flotante con indicadores de estado, detector de recogida en tienda y sincronización con DashIntelligence."
            )
        )
    )
}
