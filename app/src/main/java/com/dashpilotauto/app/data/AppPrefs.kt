package com.dashpilotauto.app.data
import com.dashpilotauto.app.theme.ThemePresetsPro
import com.dashpilotauto.app.theme.ProThemePreset

import com.dashpilotauto.app.engine.BubbleHudConfig
import com.dashpilotauto.app.engine.BubbleDisplayFreshness
import com.dashpilotauto.app.engine.TenMinuteTimerState
import com.dashpilotauto.app.engine.TenMinuteTimerStage
import com.dashpilotauto.app.engine.CompactMetricMode

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

data class BlacklistedStoreCard(
    val id: Long = System.currentTimeMillis(),
    val storeName: String = "",
    val reason: String = "",
    val enabled: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("storeName", storeName)
        put("reason", reason)
        put("enabled", enabled)
        put("createdAtMs", createdAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): BlacklistedStoreCard? {
            val name = obj.optString("storeName", "").trim()
            if (name.isBlank()) return null
            return BlacklistedStoreCard(
                id = obj.optLong("id", System.currentTimeMillis()),
                storeName = name,
                reason = obj.optString("reason", ""),
                enabled = obj.optBoolean("enabled", true),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
            )
        }
    }
}

data class CustomerOrderEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val storeName: String = "Tienda",
    val storeAddress: String = "",
    val payout: Double = 0.0,
    val miles: Double = 0.0,
    val minutes: Int = 0,
    val accessCode: String = ""
)

data class CustomerRecord(
    val id: Long = System.currentTimeMillis(),
    val name: String = "Cliente",
    val address: String = "",
    val dwellingType: String = "",
    val accessCode: String = "",
    val lastSeenMs: Long = System.currentTimeMillis(),
    val orders: List<CustomerOrderEntry> = emptyList()
)

data class DailyEarningsEntry(
    val id: Long = System.currentTimeMillis(),
    val dateMillis: Long = System.currentTimeMillis(),
    val dateLabel: String = "",
    val totalAmount: Double = 0.0,
    val ordersCount: Int = 0,
    val note: String = ""
)

data class DailyExpenseEntry(
    val id: Long = System.currentTimeMillis(),
    val dateMillis: Long = System.currentTimeMillis(),
    val dateLabel: String = "",
    val totalAmount: Double = 0.0,
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("dateMillis", dateMillis)
        put("dateLabel", dateLabel)
        put("totalAmount", totalAmount)
        put("note", note)
    }

    companion object {
        fun fromJson(obj: JSONObject): DailyExpenseEntry? {
            val idVal = obj.optLong("id", System.currentTimeMillis())
            val msVal = obj.optLong("dateMillis", System.currentTimeMillis())
            val labelVal = obj.optString("dateLabel", "")
            val amtVal = obj.optDouble("totalAmount", 0.0)
            val noteVal = obj.optString("note", "")
            if (labelVal.isBlank() && amtVal <= 0.0) return null
            return DailyExpenseEntry(
                id = idVal,
                dateMillis = msVal,
                dateLabel = labelVal,
                totalAmount = amtVal.coerceAtLeast(0.0),
                note = noteVal
            )
        }
    }
}

data class WeeklyEarningsEntry(
    val id: Long = System.currentTimeMillis(),
    val weekStartMillis: Long = System.currentTimeMillis(),
    val startMillis: Long = weekStartMillis,
    val endMillis: Long = weekStartMillis + 6 * 86_400_000L,
    val rangeLabel: String = "",
    val daysIncluded: Int = 7,
    val totalAmount: Double = 0.0,
    val ordersCount: Int = 0,
    val note: String = ""
)

data class PendingActionCountdown(
    val active: Boolean = false,
    val label: String = "",
    val deadlineMs: Long = 0L,
    val isAccept: Boolean = true,
    val isVoiceReading: Boolean = false,
    val deadlineElapsedMs: Long = 0L
) {
    // R3: la hora del sistema no altera el tiempo visual restante.
    fun remainingMs(nowElapsedMs: Long, nowWallMs: Long): Long {
        if (!active) return 0L
        return (if (deadlineElapsedMs > 0L) deadlineElapsedMs - nowElapsedMs
            else deadlineMs - nowWallMs).coerceAtLeast(0L)
    }
}

object AppPrefs {
    private const val PREFS_NAME = "dashpilot_prefs_v1"
    private const val MAX_TRACKED_ORDER_SESSIONS = 40
    const val BUBBLE_COLLAPSE_NEVER = -1
    const val BUBBLE_COLLAPSE_NO_EXPAND = -2
    private lateinit var prefs: SharedPreferences

    private val _bubbleEnabledFlow = MutableStateFlow(false)
    val bubbleEnabledFlow: StateFlow<Boolean> = _bubbleEnabledFlow.asStateFlow()
    private val _botPausedFlow = MutableStateFlow(false)
    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()
    private val _masterAppActiveFlow = MutableStateFlow(true)
    val masterAppActiveFlow: StateFlow<Boolean> = _masterAppActiveFlow.asStateFlow()
    private val _bubbleState = MutableStateFlow(BubbleLiveOfferState())
    val bubbleState: StateFlow<BubbleLiveOfferState> = _bubbleState.asStateFlow()
    private val _bubbleTouchPassthrough = MutableStateFlow(false)
    val bubbleTouchPassthrough: StateFlow<Boolean> = _bubbleTouchPassthrough.asStateFlow()
    private val _manualScanTrigger = MutableStateFlow(0L)
    val manualScanTrigger: StateFlow<Long> = _manualScanTrigger.asStateFlow()
    private val _pendingBubbleAction = MutableStateFlow<String?>(null)
    val pendingBubbleAction: StateFlow<String?> = _pendingBubbleAction.asStateFlow()
    private val _pendingBubbleMessage = MutableStateFlow<String?>(null)
    val pendingBubbleMessage: StateFlow<String?> = _pendingBubbleMessage.asStateFlow()
    private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()
    private val _simHistoryRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val simHistoryRecords: StateFlow<List<OrderHistoryRecord>> = _simHistoryRecords.asStateFlow()
    private val _dailyEarningsFlow = MutableStateFlow<List<DailyEarningsEntry>>(emptyList())
    val dailyEarningsFlow: StateFlow<List<DailyEarningsEntry>> = _dailyEarningsFlow.asStateFlow()
    private val _dailyExpensesFlow = MutableStateFlow<List<DailyExpenseEntry>>(emptyList())
    val dailyExpensesFlow: StateFlow<List<DailyExpenseEntry>> = _dailyExpensesFlow.asStateFlow()
    private val _weeklyEarningsFlow = MutableStateFlow<List<WeeklyEarningsEntry>>(emptyList())
    val weeklyEarningsFlow: StateFlow<List<WeeklyEarningsEntry>> = _weeklyEarningsFlow.asStateFlow()
    private val _savedBubbleSnapshots = MutableStateFlow<List<BubbleLiveOfferState>>(emptyList())
    val savedBubbleSnapshots: StateFlow<List<BubbleLiveOfferState>> = _savedBubbleSnapshots.asStateFlow()
    private val _themeStyleFlow = MutableStateFlow(AppThemeStyle.entries.first())
    val themeStyleFlow: StateFlow<AppThemeStyle> = _themeStyleFlow.asStateFlow()
    private val _themeSourceFlow = MutableStateFlow(ThemeSource.VIP_OR_BASE)
    val themeSourceFlow: StateFlow<ThemeSource> = _themeSourceFlow.asStateFlow()
    private val _proThemePresetFlow = MutableStateFlow(ProThemePreset.AMOLED)
    val proThemePresetFlow: StateFlow<ProThemePreset> = _proThemePresetFlow.asStateFlow()
    private val _microHudEnabledFlow = MutableStateFlow(false)
    val microHudEnabledFlow: StateFlow<Boolean> = _microHudEnabledFlow.asStateFlow()
    private val _bubbleEffectFlow = MutableStateFlow(BubbleExpandEffect.RIGHT_BANNER)
    val bubbleEffectFlow: StateFlow<BubbleExpandEffect> = _bubbleEffectFlow.asStateFlow()
    private val _messageTemplates = MutableStateFlow<List<QuickMessageTemplate>>(QuickMessageTemplate.defaults())
    val messageTemplates: StateFlow<List<QuickMessageTemplate>> = _messageTemplates.asStateFlow()
    private val _dynamicVarsEnabledFlow = MutableStateFlow(true)
    val dynamicVarsEnabledFlow: StateFlow<Boolean> = _dynamicVarsEnabledFlow.asStateFlow()
    private val _activeCustomerName = MutableStateFlow("")
    val activeCustomerName: StateFlow<String> = _activeCustomerName.asStateFlow()
    private val _activeStoreName = MutableStateFlow("")
    val activeStoreName: StateFlow<String> = _activeStoreName.asStateFlow()
    private val _enabledPackagesFlow = MutableStateFlow(setOf("com.doordash.driverapp", "com.dashersim.pro"))
    val enabledPackagesFlow: StateFlow<Set<String>> = _enabledPackagesFlow.asStateFlow()
    private val _lastDetectedPackageFlow = MutableStateFlow("")
    val lastDetectedPackageFlow: StateFlow<String> = _lastDetectedPackageFlow.asStateFlow()
    private val _blacklistFlow = MutableStateFlow<List<String>>(emptyList())
    val blacklistFlow: StateFlow<List<String>> = _blacklistFlow.asStateFlow()
    private val _blacklistedStoresFlow = MutableStateFlow<List<BlacklistedStoreCard>>(emptyList())
    val blacklistedStoresFlow: StateFlow<List<BlacklistedStoreCard>> = _blacklistedStoresFlow.asStateFlow()
    private val _autoRejectBlacklistedStoresFlow = MutableStateFlow(true)
    val autoRejectBlacklistedStoresFlow: StateFlow<Boolean> = _autoRejectBlacklistedStoresFlow.asStateFlow()
    private val _manualExpensesAndWearFlow = MutableStateFlow(0.0)
    val manualExpensesAndWearFlow: StateFlow<Double> = _manualExpensesAndWearFlow.asStateFlow()
    private val _netClearedOffsetFlow = MutableStateFlow(0.0)
    val netClearedOffsetFlow: StateFlow<Double> = _netClearedOffsetFlow.asStateFlow()
    private val _customersFlow = MutableStateFlow<List<CustomerRecord>>(emptyList())
    val customersFlow: StateFlow<List<CustomerRecord>> = _customersFlow.asStateFlow()
    private val _seenTabsFlow = MutableStateFlow<Set<String>>(emptySet())
    val seenTabsFlow: StateFlow<Set<String>> = _seenTabsFlow.asStateFlow()
    private val _tenMinuteTimerFlow =
        MutableStateFlow(TenMinuteTimerState())

    val tenMinuteTimerFlow:
        StateFlow<TenMinuteTimerState> =
            _tenMinuteTimerFlow.asStateFlow()

    private val _tenMinRingColorHex =
        MutableStateFlow(0xFFFBBF24L)
    val tenMinRingColorHex: StateFlow<Long> = _tenMinRingColorHex.asStateFlow()

    private val _autoReadVoiceFlow = MutableStateFlow(false)
    val autoReadVoiceFlow: StateFlow<Boolean> = _autoReadVoiceFlow.asStateFlow()

    private val _bubbleSilentAllFlow = MutableStateFlow(false)
    val bubbleSilentAllFlow: StateFlow<Boolean> = _bubbleSilentAllFlow.asStateFlow()

    private val _bubbleCompactIdleModeFlow = MutableStateFlow(false)
    val bubbleCompactIdleModeFlow: StateFlow<Boolean> = _bubbleCompactIdleModeFlow.asStateFlow()

    private val _bubbleCollapseOfferSecFlow = MutableStateFlow(15)
    val bubbleCollapseOfferSecFlow: StateFlow<Int> = _bubbleCollapseOfferSecFlow.asStateFlow()

    private val _bubbleCollapseIdleSecFlow = MutableStateFlow(10)
    val bubbleCollapseIdleSecFlow: StateFlow<Int> = _bubbleCollapseIdleSecFlow.asStateFlow()

    private val _bubbleQuickControlsExpandedFlow = MutableStateFlow(true)
    val bubbleQuickControlsExpandedFlow: StateFlow<Boolean> = _bubbleQuickControlsExpandedFlow.asStateFlow()
    private val _bubbleButtonScaleFlow = MutableStateFlow(1.0f)
    val bubbleButtonScaleFlow: StateFlow<Float> = _bubbleButtonScaleFlow.asStateFlow()
    private val _bubbleCardScaleFlow = MutableStateFlow(1.0f)
    val bubbleCardScaleFlow: StateFlow<Float> = _bubbleCardScaleFlow.asStateFlow()
    private val _bubbleFontScaleFlow = MutableStateFlow(1.0f)
    val bubbleFontScaleFlow: StateFlow<Float> = _bubbleFontScaleFlow.asStateFlow()
    private val _bubbleExpandedWidthDpFlow = MutableStateFlow(320)
    val bubbleExpandedWidthDpFlow: StateFlow<Int> = _bubbleExpandedWidthDpFlow.asStateFlow()
    private val _bubbleAnimStyleFlow = MutableStateFlow(0)
    val bubbleAnimStyleFlow: StateFlow<Int> = _bubbleAnimStyleFlow.asStateFlow()
    private val _bubbleFontStyleFlow = MutableStateFlow(0)
    val bubbleFontStyleFlow: StateFlow<Int> = _bubbleFontStyleFlow.asStateFlow()
    private val _bubbleShimmerEnabledFlow = MutableStateFlow(true)
    val bubbleShimmerEnabledFlow: StateFlow<Boolean> = _bubbleShimmerEnabledFlow.asStateFlow()
    private val _bubbleIdleOpacityFlow = MutableStateFlow(1.0f)
    val bubbleIdleOpacityFlow: StateFlow<Float> = _bubbleIdleOpacityFlow.asStateFlow()

    fun getBubbleIdleOpacity(context: Context): Float {
        init(context)
        return prefs.getFloat("bubble_idle_opacity", 1.0f).coerceIn(0.30f, 1.0f)
    }

    fun setBubbleIdleOpacity(context: Context, opacity: Float) {
        init(context)
        val safe = opacity.coerceIn(0.30f, 1.0f)
        prefs.edit().putFloat("bubble_idle_opacity", safe).apply()
        _bubbleIdleOpacityFlow.value = safe
        notifyBubbleConfigChanged()
    }

    fun getBubbleFontStyle(context: Context): Int {
        init(context)
        return prefs.getInt("bubble_font_style", 0).coerceIn(0, 3)
    }

    fun setBubbleFontStyle(context: Context, style: Int) {
        init(context)
        val safe = style.coerceIn(0, 3)
        prefs.edit().putInt("bubble_font_style", safe).apply()
        _bubbleFontStyleFlow.value = safe
        notifyBubbleConfigChanged()
    }

    fun isBubbleShimmerEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_shimmer_enabled", true)
    }

    fun setBubbleShimmerEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_shimmer_enabled", enabled).apply()
        _bubbleShimmerEnabledFlow.value = enabled
        notifyBubbleConfigChanged()
    }

    fun getBubbleAnimStyle(context: Context): Int {
        init(context)
        return prefs.getInt("bubble_anim_style", 0).coerceIn(0, 3)
    }

    fun setBubbleAnimStyle(context: Context, style: Int) {
        init(context)
        val safe = style.coerceIn(0, 3)
        prefs.edit().putInt("bubble_anim_style", safe).apply()
        _bubbleAnimStyleFlow.value = safe
        notifyBubbleConfigChanged()
    }

    private val _bubbleAcceptSoundEnabledFlow = MutableStateFlow(true)
    val bubbleAcceptSoundEnabledFlow: StateFlow<Boolean> = _bubbleAcceptSoundEnabledFlow.asStateFlow()
    private val _bubbleRejectSoundEnabledFlow = MutableStateFlow(true)
    val bubbleRejectSoundEnabledFlow: StateFlow<Boolean> = _bubbleRejectSoundEnabledFlow.asStateFlow()
    private val _bubbleAcceptSoundStyleFlow = MutableStateFlow(0)
    val bubbleAcceptSoundStyleFlow: StateFlow<Int> = _bubbleAcceptSoundStyleFlow.asStateFlow()
    private val _bubbleRejectSoundStyleFlow = MutableStateFlow(0)
    val bubbleRejectSoundStyleFlow: StateFlow<Int> = _bubbleRejectSoundStyleFlow.asStateFlow()
    private val _bubbleTenMinAlarmEnabledFlow = MutableStateFlow(true)
    val bubbleTenMinAlarmEnabledFlow: StateFlow<Boolean> = _bubbleTenMinAlarmEnabledFlow.asStateFlow()
    private val _bubbleTenMinLoopForeverFlow = MutableStateFlow(true)
    val bubbleTenMinLoopForeverFlow: StateFlow<Boolean> = _bubbleTenMinLoopForeverFlow.asStateFlow()
    private val _bubbleTenMinRepeatIntervalSecFlow = MutableStateFlow(4)
    val bubbleTenMinRepeatIntervalSecFlow: StateFlow<Int> = _bubbleTenMinRepeatIntervalSecFlow.asStateFlow()

    private val _autoAcceptDelaySecFlow = MutableStateFlow(0)
    val autoAcceptDelaySecFlow: StateFlow<Int> = _autoAcceptDelaySecFlow.asStateFlow()
    private val _offerStabilityMsFlow = MutableStateFlow(350L)
    val offerStabilityMsFlow: StateFlow<Long> = _offerStabilityMsFlow.asStateFlow()
    private val _autoAcceptCancelOnTouchFlow = MutableStateFlow(true)
    val autoAcceptCancelOnTouchFlow: StateFlow<Boolean> = _autoAcceptCancelOnTouchFlow.asStateFlow()
    private val _pendingAutoAcceptSecFlow = MutableStateFlow(0)
    val pendingAutoAcceptSecFlow: StateFlow<Int> = _pendingAutoAcceptSecFlow.asStateFlow()
    private val _cancelAutoAcceptSignal = MutableStateFlow(0L)
    val cancelAutoAcceptSignal: StateFlow<Long> = _cancelAutoAcceptSignal.asStateFlow()
    private val _pendingActionCountdownFlow = MutableStateFlow(PendingActionCountdown())
    val pendingActionCountdownFlow: StateFlow<PendingActionCountdown> = _pendingActionCountdownFlow.asStateFlow()

    fun startPendingActionCountdown(
        label: String,
        durationMs: Long,
        isAccept: Boolean,
        isVoiceReading: Boolean
    ) {
        if (durationMs <= 0L) {
            clearPendingActionCountdown()
            return
        }
        _pendingActionCountdownFlow.value = PendingActionCountdown(
            active = true,
            label = label,
            deadlineMs = System.currentTimeMillis() + durationMs,
            isAccept = isAccept,
            isVoiceReading = isVoiceReading,
            deadlineElapsedMs = android.os.SystemClock.elapsedRealtime() + durationMs
        )
    }

    fun clearPendingActionCountdown() {
        if (_pendingActionCountdownFlow.value.active) {
            _pendingActionCountdownFlow.value = PendingActionCountdown()
        }
    }

    var bubbleConfigVersion by mutableIntStateOf(0)
    var bubbleThemeIndex by mutableIntStateOf(0)
    var customAccentColorHex by mutableStateOf(0xFF00E5FF)

    var voiceCommandsEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_commands_enabled", false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_commands_enabled", value).apply() }
    var voiceLocaleTag: String
        get() = if (::prefs.isInitialized) prefs.getString("voice_locale_tag", "es-US") ?: "es-US" else "es-US"
        set(value) { if (::prefs.isInitialized) prefs.edit().putString("voice_locale_tag", value).apply() }
    var voiceCmdAcceptEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_cmd_accept", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_cmd_accept", value).apply() }
    var voiceCmdRejectEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_cmd_reject", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_cmd_reject", value).apply() }
    var voiceCmdArrivalEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_cmd_arrival", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_cmd_arrival", value).apply() }
    var voiceCmdPauseEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_cmd_pause", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_cmd_pause", value).apply() }
    var voiceCmdScanEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_cmd_scan", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_cmd_scan", value).apply() }
    var voiceTtsConfirmationEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_tts_confirm", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_tts_confirm", value).apply() }
    var voiceCmdReadOfferEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_cmd_read_offer", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_cmd_read_offer", value).apply() }
    var voiceCmdResumeEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("voice_cmd_resume", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("voice_cmd_resume", value).apply() }

    private var sentStagesOrderId: String = ""
    private val sentStagesSet = mutableSetOf<String>()
    private val orderStagesMap = LinkedHashMap<String, MutableSet<String>>()

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    // BUBBLE_TIMING_PRO_1: same presets in preferences and both UI surfaces.
    fun bubbleCollapsePresets(includeNoExpand: Boolean = true): List<Int> {
        val normal = listOf(3, 5, 8, 10, 15, 20, 25, 30, 35, 40, 45, 50, 60, 90, 120, BUBBLE_COLLAPSE_NEVER)
        return if (includeNoExpand) normal + BUBBLE_COLLAPSE_NO_EXPAND else normal
    }

    private fun sanitizeCollapseSec(sec: Int): Int =
        if (sec in bubbleCollapsePresets()) sec else 15

    fun init(context: Context) {
        if (!::prefs.isInitialized) prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // D01_D02_D03_PATCH
        runCatching { DashPilotStorage.runSchemaMigrationIfNeeded(context.applicationContext) }
        _bubbleEnabledFlow.value = prefs.getBoolean("bubble_enabled", false)
        _botPausedFlow.value = prefs.getBoolean("bot_paused", false)
        _masterAppActiveFlow.value = prefs.getBoolean("master_app_active", true)
        _historyRecords.value = loadHistoryFromPrefs()
        _simHistoryRecords.value = simHistoryDecodeCache.read(prefs.getString("main_sim_history_json_v1", null), ::decodeOrderHistory)
        _dailyEarningsFlow.value = loadDailyEarningsFromPrefs()
        _dailyExpensesFlow.value = loadDailyExpensesFromPrefs()
        _weeklyEarningsFlow.value = loadWeeklyEarningsFromPrefs()
        _savedBubbleSnapshots.value = loadSnapshotsFromPrefs()
        _offerTtlSecFlow.value = prefs.getInt(
            "offer_ttl_sec",
            45
        ).coerceIn(10, 180)

        _themeStyleFlow.value = loadThemeFromPrefs()
        _themeSourceFlow.value = ThemeSource.entries.firstOrNull { it.name == prefs.getString("theme_source", null) } ?: ThemeSource.VIP_OR_BASE
        _proThemePresetFlow.value = ThemePresetsPro.fromId(prefs.getString("pro_theme_preset", "amoled"))
        if (!prefs.getBoolean("micro_hud_unified_2124", false)) {
            val legacy = context.applicationContext.getSharedPreferences("dashpilot_prefs", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("micro_hud_enabled", prefs.getBoolean("micro_hud_enabled", false) &&
                legacy.getBoolean("show_micro_hud_pill", false))
                .putBoolean("micro_hud_unified_2124", true).apply()
        }
        _microHudEnabledFlow.value = prefs.getBoolean("micro_hud_enabled", false)
        bubbleThemeIndex =
            prefs.getInt("bubble_theme_index", 0).coerceIn(0, 5)
        _bubbleAnimStyleFlow.value = prefs.getInt("bubble_anim_style", 0).coerceIn(0, 3)
        _bubbleFontStyleFlow.value = prefs.getInt("bubble_font_style", 0).coerceIn(0, 3)
        _bubbleShimmerEnabledFlow.value = prefs.getBoolean("bubble_shimmer_enabled", true)
        _bubbleIdleOpacityFlow.value = prefs.getFloat("bubble_idle_opacity", 1.0f).coerceIn(0.30f, 1.0f)
        com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.init(context)
        com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.init(context)
        com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.init(context)
        com.dashpilotauto.app.engine.GpsHeatmapEngine.init(context)
        _bubbleEffectFlow.value = loadBubbleEffectFromPrefs()
        _messageTemplates.value = loadTemplatesFromPrefs()
        _dynamicVarsEnabledFlow.value = prefs.getBoolean("msg_dynamic_vars_on", true)
        _enabledPackagesFlow.value = loadEnabledPackagesFromPrefs()
        _lastDetectedPackageFlow.value = prefs.getString("last_detected_pkg", "") ?: ""
        _blacklistFlow.value = loadBlacklistFromPrefs()
        _blacklistedStoresFlow.value = loadBlacklistedStoresFromPrefs()
        _autoRejectBlacklistedStoresFlow.value = prefs.getBoolean("auto_reject_blacklisted_stores", true)
        _manualExpensesAndWearFlow.value = prefs.getFloat("manual_expenses_and_wear", 0.0f).toDouble()
        val storedClearedDay = prefs.getLong("net_cleared_day_ms", 0L)
        val todayMs = dayStartMs(System.currentTimeMillis())
        _netClearedOffsetFlow.value = if (storedClearedDay == todayMs) {
            prefs.getFloat("net_cleared_offset", 0.0f).toDouble().coerceAtLeast(0.0)
        } else {
            0.0
        }
        _customersFlow.value = loadCustomersFromPrefs()
        _customerProfiles.value = loadCustomerProfilesFromPrefs()
        _seenTabsFlow.value = prefs.getString("seen_tabs_csv", "")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        val timerStage = TenMinuteTimerStage.entries
            .firstOrNull {
                it.name == prefs.getString(
                    "pro_timer_stage",
                    "IDLE"
                )
            } ?: TenMinuteTimerStage.IDLE

        _tenMinuteTimerFlow.value =
            TenMinuteTimerState(
                stage = timerStage,
                deadlineMs = prefs.getLong(
                    "pro_timer_deadline_ms",
                    0L
                ),
                pausedRemainingMs = prefs.getLong(
                    "pro_timer_paused_ms",
                    (com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds * 1000L)
                ).coerceIn(0L, (com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds * 1000L))
            )

        _tenMinRingColorHex.value =
            prefs.getLong(
                "ten_min_ring_color_hex",
                0xFFFBBF24L
            )
        _autoReadVoiceFlow.value = prefs.getBoolean("bubble_auto_read_voice", false)
        _bubbleSilentAllFlow.value = prefs.getBoolean("bubble_silent_all", false)
        _bubbleCompactIdleModeFlow.value = prefs.getBoolean("bubble_compact_idle_mode", false)
        _bubbleCollapseOfferSecFlow.value = sanitizeCollapseSec(prefs.getInt("bubble_collapse_offer_sec", 15))
        _bubbleCollapseIdleSecFlow.value = sanitizeCollapseSec(prefs.getInt("bubble_collapse_idle_sec", 10))
        _bubbleQuickControlsExpandedFlow.value = prefs.getBoolean("bubble_quick_controls_expanded", true)
        _bubbleButtonScaleFlow.value = prefs.getFloat("bubble_button_scale", 1.0f).coerceIn(0.80f, 1.35f)
        _bubbleCardScaleFlow.value = prefs.getFloat("bubble_card_scale", 1.0f).coerceIn(0.80f, 1.35f)
        _bubbleFontScaleFlow.value = prefs.getFloat("bubble_font_scale", 1.0f).coerceIn(0.80f, 1.35f)
        _bubbleExpandedWidthDpFlow.value = prefs.getInt("bubble_expanded_width_dp", 320).coerceIn(280, 380)
        _bubbleAcceptSoundEnabledFlow.value = prefs.getBoolean("bubble_accept_sound_on", true)
        _bubbleRejectSoundEnabledFlow.value = prefs.getBoolean("bubble_reject_sound_on", true)
        _bubbleAcceptSoundStyleFlow.value = prefs.getInt("bubble_accept_sound_style", 0).coerceIn(0, 2)
        _bubbleRejectSoundStyleFlow.value = prefs.getInt("bubble_reject_sound_style", 0).coerceIn(0, 2)
        _bubbleTenMinAlarmEnabledFlow.value = prefs.getBoolean("bubble_ten_min_alarm_on", true)
        _bubbleTenMinLoopForeverFlow.value = prefs.getBoolean("bubble_ten_min_loop_forever", true)
        _bubbleTenMinRepeatIntervalSecFlow.value = prefs.getInt("bubble_ten_min_repeat_sec", 4).coerceIn(2, 15)
        _autoAcceptDelaySecFlow.value = prefs.getInt("auto_accept_delay_sec", 0).coerceIn(0, 15)
        _offerStabilityMsFlow.value = prefs.getLong("offer_stability_ms", 350L).coerceIn(0L, 2000L)
        _autoAcceptCancelOnTouchFlow.value = prefs.getBoolean("auto_accept_cancel_on_touch", true)
        com.dashpilotauto.app.engine.DriverGamificationEngine.init(context)
        com.dashpilotauto.app.engine.ShiftMotivationEngine.init(context)
        com.dashpilotauto.app.engine.OrderIntelligenceProEngine.init(context)
        com.dashpilotauto.app.engine.DriverProtectionEngine.init(context)
        com.dashpilotauto.app.engine.AutoclickPowerEngines.init(context)
    }

    fun getNetClearedOffset(context: Context): Double {
        init(context)
        val todayMs = dayStartMs(System.currentTimeMillis())
        if (prefs.getLong("net_cleared_day_ms", 0L) != todayMs) return 0.0
        return prefs.getFloat("net_cleared_offset", 0.0f).toDouble().coerceAtLeast(0.0)
    }

    fun setNetClearedOffset(context: Context, offset: Double) {
        init(context)
        val todayMs = dayStartMs(System.currentTimeMillis())
        val safe = round2(offset.coerceIn(0.0, 50000.0))
        prefs.edit()
            .putFloat("net_cleared_offset", safe.toFloat())
            .putLong("net_cleared_day_ms", todayMs)
            .apply()
        _netClearedOffsetFlow.value = safe
    }

    fun clearNetClearedOffset(context: Context) {
        setNetClearedOffset(context, 0.0)
    }

    fun isAutoAcceptDelayEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("auto_accept_delay_on", false)
    }

    fun setAutoAcceptDelayEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("auto_accept_delay_on", enabled).apply()
    }

    fun getAutoAcceptDelaySec(context: Context): Int {
        init(context)
        return prefs.getInt("auto_accept_delay_sec", 0).coerceIn(0, 15)
    }

    fun setAutoAcceptDelaySec(context: Context, seconds: Int) {
        init(context)
        val safe = seconds.coerceIn(0, 15)
        prefs.edit().putInt("auto_accept_delay_sec", safe).apply()
        _autoAcceptDelaySecFlow.value = safe
    }

    fun getOfferStabilityMs(context: Context): Long {
        init(context)
        return prefs.getLong("offer_stability_ms", 350L).coerceIn(0L, 2000L)
    }

    fun setOfferStabilityMs(context: Context, ms: Long) {
        init(context)
        val safe = ms.coerceIn(0L, 2000L)
        prefs.edit().putLong("offer_stability_ms", safe).apply()
        _offerStabilityMsFlow.value = safe
    }

    fun isAutoAcceptCancelOnTouchEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("auto_accept_cancel_on_touch", true)
    }

    fun setAutoAcceptCancelOnTouchEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("auto_accept_cancel_on_touch", enabled).apply()
        _autoAcceptCancelOnTouchFlow.value = enabled
    }

    fun setPendingAutoAcceptCountdown(seconds: Int) {
        _pendingAutoAcceptSecFlow.value = seconds.coerceAtLeast(0)
    }

    fun requestCancelPendingAutoAccept() {
        _pendingAutoAcceptSecFlow.value = 0
        clearPendingActionCountdown()
        _cancelAutoAcceptSignal.value = System.nanoTime()
    }

    fun isBubbleSilentAll(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_silent_all", false)
    }

    fun setBubbleSilentAll(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_silent_all", enabled).apply()
        _bubbleSilentAllFlow.value = enabled
    }

    fun isBubbleCompactIdleMode(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_compact_idle_mode", false)
    }

    fun setBubbleCompactIdleMode(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_compact_idle_mode", enabled).apply()
        _bubbleCompactIdleModeFlow.value = enabled
    }

    fun getBubbleCollapseOfferSec(context: Context): Int {
        init(context)
        return sanitizeCollapseSec(prefs.getInt("bubble_collapse_offer_sec", 15))
    }

    fun setBubbleCollapseOfferSec(context: Context, seconds: Int) {
        init(context)
        val safe = sanitizeCollapseSec(seconds)
        prefs.edit()
            .putInt("bubble_collapse_offer_sec", safe)
            .putBoolean("bubble_auto_expand_on_offer", safe != BUBBLE_COLLAPSE_NO_EXPAND)
            .apply()
        _bubbleCollapseOfferSecFlow.value = safe
    }

    fun isBubbleAutoExpandOnOfferEnabled(context: Context): Boolean {
        init(context)
        val offerSec = getBubbleCollapseOfferSec(context)
        if (offerSec == BUBBLE_COLLAPSE_NO_EXPAND) return false
        return prefs.getBoolean("bubble_auto_expand_on_offer", true)
    }

    fun setBubbleAutoExpandOnOfferEnabled(context: Context, enabled: Boolean) {
        init(context)
        val currentOfferSec = getBubbleCollapseOfferSec(context)
        val nextOfferSec = if (!enabled) {
            BUBBLE_COLLAPSE_NO_EXPAND
        } else if (currentOfferSec == BUBBLE_COLLAPSE_NO_EXPAND) {
            15
        } else {
            currentOfferSec
        }
        prefs.edit()
            .putBoolean("bubble_auto_expand_on_offer", enabled)
            .putInt("bubble_collapse_offer_sec", nextOfferSec)
            .apply()
        _bubbleCollapseOfferSecFlow.value = nextOfferSec
    }

    fun getBubbleCollapseIdleSec(context: Context): Int {
        init(context)
        return sanitizeCollapseSec(prefs.getInt("bubble_collapse_idle_sec", 10))
    }

    fun setBubbleCollapseIdleSec(context: Context, seconds: Int) {
        init(context)
        val safe = sanitizeCollapseSec(seconds)
        prefs.edit().putInt("bubble_collapse_idle_sec", safe).apply()
        _bubbleCollapseIdleSecFlow.value = safe
        // BUBBLE_IDLE_NO_EXPAND_V1: selecting the preset collapses idle only.
        if (safe == BUBBLE_COLLAPSE_NO_EXPAND &&
            (!_bubbleState.value.hasOffer || _bubbleState.value.payout <= 0.0)) {
            setBubbleExpanded(false)
        }
    }

    fun isBubbleAcceptSoundEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_accept_sound_on", true)
    }

    fun setBubbleAcceptSoundEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_accept_sound_on", enabled).apply()
        _bubbleAcceptSoundEnabledFlow.value = enabled
    }

    fun isBubbleRejectSoundEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_reject_sound_on", true)
    }

    fun setBubbleRejectSoundEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_reject_sound_on", enabled).apply()
        _bubbleRejectSoundEnabledFlow.value = enabled
    }

    fun getBubbleAcceptSoundStyle(context: Context): Int {
        init(context)
        return prefs.getInt("bubble_accept_sound_style", 0).coerceIn(0, 2)
    }

    fun setBubbleAcceptSoundStyle(context: Context, style: Int) {
        init(context)
        val safe = style.coerceIn(0, 2)
        prefs.edit().putInt("bubble_accept_sound_style", safe).apply()
        _bubbleAcceptSoundStyleFlow.value = safe
    }

    fun getBubbleRejectSoundStyle(context: Context): Int {
        init(context)
        return prefs.getInt("bubble_reject_sound_style", 0).coerceIn(0, 2)
    }

    fun setBubbleRejectSoundStyle(context: Context, style: Int) {
        init(context)
        val safe = style.coerceIn(0, 2)
        prefs.edit().putInt("bubble_reject_sound_style", safe).apply()
        _bubbleRejectSoundStyleFlow.value = safe
    }

    fun isBubbleTenMinAlarmEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_ten_min_alarm_on", true)
    }

    fun setBubbleTenMinAlarmEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_ten_min_alarm_on", enabled).apply()
        _bubbleTenMinAlarmEnabledFlow.value = enabled
    }

    fun isBubbleTenMinLoopForever(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_ten_min_loop_forever", true)
    }

    fun setBubbleTenMinLoopForever(context: Context, loopForever: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_ten_min_loop_forever", loopForever).apply()
        _bubbleTenMinLoopForeverFlow.value = loopForever
    }

    fun getBubbleTenMinRepeatIntervalSec(context: Context): Int {
        init(context)
        return prefs.getInt("bubble_ten_min_repeat_sec", 4).coerceIn(2, 15)
    }

    fun setBubbleTenMinRepeatIntervalSec(context: Context, seconds: Int) {
        init(context)
        val safe = seconds.coerceIn(2, 15)
        prefs.edit().putInt("bubble_ten_min_repeat_sec", safe).apply()
        _bubbleTenMinRepeatIntervalSecFlow.value = safe
    }

    fun isBubbleQuickControlsExpanded(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_quick_controls_expanded", true)
    }

    fun setBubbleQuickControlsExpanded(context: Context, expanded: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_quick_controls_expanded", expanded).apply()
        _bubbleQuickControlsExpandedFlow.value = expanded
    }

    fun getBubbleButtonScale(context: Context): Float {
        init(context)
        return prefs.getFloat("bubble_button_scale", 1.0f).coerceIn(0.80f, 1.35f)
    }

    fun setBubbleButtonScale(context: Context, scale: Float) {
        init(context)
        val safe = scale.coerceIn(0.80f, 1.35f)
        prefs.edit().putFloat("bubble_button_scale", safe).apply()
        _bubbleButtonScaleFlow.value = safe
    }

    fun getBubbleCardScale(context: Context): Float {
        init(context)
        return prefs.getFloat("bubble_card_scale", 1.0f).coerceIn(0.80f, 1.35f)
    }

    fun setBubbleCardScale(context: Context, scale: Float) {
        init(context)
        val safe = scale.coerceIn(0.80f, 1.35f)
        prefs.edit().putFloat("bubble_card_scale", safe).apply()
        _bubbleCardScaleFlow.value = safe
    }

    fun getBubbleFontScale(context: Context): Float {
        init(context)
        return prefs.getFloat("bubble_font_scale", 1.0f).coerceIn(0.80f, 1.35f)
    }

    fun setBubbleFontScale(context: Context, scale: Float) {
        init(context)
        val safe = scale.coerceIn(0.80f, 1.35f)
        prefs.edit().putFloat("bubble_font_scale", safe).apply()
        _bubbleFontScaleFlow.value = safe
    }

    fun getBubbleExpandedWidthDp(context: Context): Int {
        init(context)
        return prefs.getInt("bubble_expanded_width_dp", 320).coerceIn(280, 380)
    }

    fun setBubbleExpandedWidthDp(context: Context, widthDp: Int) {
        init(context)
        val safe = widthDp.coerceIn(280, 380)
        prefs.edit().putInt("bubble_expanded_width_dp", safe).apply()
        _bubbleExpandedWidthDpFlow.value = safe
    }

    private fun dayStartMs(ms: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun defaultDateLabelForMs(ms: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        val days = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
        val months = listOf(
            "enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
        )
        val dName = days.getOrElse(cal.get(Calendar.DAY_OF_WEEK) - 1) { "día" }
        val dayNum = "%02d".format(Locale.US, cal.get(Calendar.DAY_OF_MONTH))
        val mName = months.getOrElse(cal.get(Calendar.MONTH)) { "mes" }
        val yearNum = cal.get(Calendar.YEAR)
        return "$dName, $dayNum, $mName, $yearNum"
    }

    fun getManualExpensesAndWear(context: Context): Double {
        init(context)
        return prefs.getFloat("manual_expenses_and_wear", 0.0f).toDouble()
    }

    fun setManualExpensesAndWear(context: Context, value: Double) {
        init(context)
        val safeVal = round2(value.coerceIn(0.0, 50000.0))
        prefs.edit()
            .putFloat("manual_expenses_and_wear", safeVal.toFloat())
            .putLong("expenses_active_day_ms", dayStartMs(System.currentTimeMillis()))
            .apply()
        _manualExpensesAndWearFlow.value = safeVal
    }

    fun addManualExpensesAndWear(context: Context, deltaValue: Double) {
        init(context)
        val current = getManualExpensesAndWear(context)
        setManualExpensesAndWear(context, (current + deltaValue).coerceAtLeast(0.0))
    }

    fun addDailyExpenseGas15(context: Context) {
        init(context)
        addManualExpensesAndWear(context, 15.0)
        val todayMs = dayStartMs(System.currentTimeMillis())
        val currentTotal = getManualExpensesAndWear(context)
        addOrUpdateDailyExpense(
            context,
            DailyExpenseEntry(
                id = todayMs,
                dateMillis = todayMs,
                dateLabel = defaultDateLabelForMs(todayMs),
                totalAmount = currentTotal,
                note = "Gasolina +$15 desde burbuja"
            )
        )
    }

    fun clearManualExpensesAndWear(context: Context) {
        setManualExpensesAndWear(context, 0.0)
    }

    private fun persistDailyExpenses(updated: List<DailyExpenseEntry>) {
        _dailyExpensesFlow.value = updated
        if (!::prefs.isInitialized) return
        val arr = JSONArray()
        updated.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("daily_expenses_json", arr.toString()).apply()
    }

    private val dailyExpensesDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<DailyExpenseEntry>>()
    private fun loadDailyExpensesFromPrefs(): List<DailyExpenseEntry> {
        if (!::prefs.isInitialized) return emptyList()
        return dailyExpensesDecodeCache.read(prefs.getString("daily_expenses_json", null)) { raw ->
            if (raw == null) emptyList() else runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { DailyExpenseEntry.fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }
    }

    fun addOrUpdateDailyExpense(context: Context, entry: DailyExpenseEntry) {
        init(context)
        val targetDay = dayStartMs(entry.dateMillis)
        val cleanLabel = entry.dateLabel.trim().ifBlank { defaultDateLabelForMs(targetDay) }
        val normalized = entry.copy(
            dateMillis = targetDay,
            dateLabel = cleanLabel,
            totalAmount = round2(entry.totalAmount.coerceAtLeast(0.0))
        )
        val existingIdx = _dailyExpensesFlow.value.indexOfFirst {
            it.id == normalized.id || dayStartMs(it.dateMillis) == targetDay
        }
        val updated = if (existingIdx >= 0) {
            _dailyExpensesFlow.value.mapIndexed { idx, item ->
                if (idx == existingIdx) normalized.copy(id = item.id) else item
            }
        } else {
            listOf(normalized) + _dailyExpensesFlow.value
        }.sortedByDescending { dayStartMs(it.dateMillis) }.take(120)
        persistDailyExpenses(updated)
    }

    fun deleteDailyExpense(context: Context, id: Long) {
        init(context)
        persistDailyExpenses(_dailyExpensesFlow.value.filterNot { it.id == id })
    }

    fun rolloverDailyExpensesIfNewDay(context: Context) {
        init(context)
        val todayMs = dayStartMs(System.currentTimeMillis())
        val storedDayMs = prefs.getLong("expenses_active_day_ms", todayMs)
        val currentExpenses = _manualExpensesAndWearFlow.value

        if (storedDayMs < todayMs) {
            if (currentExpenses > 0.0) {
                val alreadySavedForDay = _dailyExpensesFlow.value.any { dayStartMs(it.dateMillis) == storedDayMs }
                if (!alreadySavedForDay) {
                    val autoEntry = DailyExpenseEntry(
                        id = storedDayMs,
                        dateMillis = storedDayMs,
                        dateLabel = defaultDateLabelForMs(storedDayMs),
                        totalAmount = currentExpenses,
                        note = "Guardado automático al iniciar nuevo día"
                    )
                    val updated = (listOf(autoEntry) + _dailyExpensesFlow.value)
                        .sortedByDescending { dayStartMs(it.dateMillis) }
                        .take(120)
                    persistDailyExpenses(updated)
                }
            }
            prefs.edit()
                .putFloat("manual_expenses_and_wear", 0.0f)
                .putLong("expenses_active_day_ms", todayMs)
                .putFloat("net_cleared_offset", 0.0f)
                .putLong("net_cleared_day_ms", todayMs)
                .apply()
            _manualExpensesAndWearFlow.value = 0.0
            _netClearedOffsetFlow.value = 0.0
        } else if (!prefs.contains("expenses_active_day_ms")) {
            prefs.edit().putLong("expenses_active_day_ms", todayMs).apply()
        }
    }

    fun clearNetProfitAccumulated(context: Context) {
        init(context)
        val remaining = _historyRecords.value.filterNot { it.accepted }
        persistHistory(remaining)
        _dailyEarningsFlow.value = emptyList()
        _weeklyEarningsFlow.value = emptyList()
        prefs.edit()
            .remove("daily_earnings_json")
            .remove("weekly_earnings_json")
            .putFloat("net_cleared_offset", 0.0f)
            .putLong("net_cleared_day_ms", dayStartMs(System.currentTimeMillis()))
            .apply()
        _netClearedOffsetFlow.value = 0.0
    }

    fun isAutoRejectBlacklistedStoresEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("auto_reject_blacklisted_stores", true)
    }

    fun setAutoRejectBlacklistedStoresEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("auto_reject_blacklisted_stores", enabled).apply()
        _autoRejectBlacklistedStoresFlow.value = enabled
    }

    private fun persistBlacklistedStores(list: List<BlacklistedStoreCard>) {
        _blacklistedStoresFlow.value = list
        if (!::prefs.isInitialized) return
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("blacklisted_store_cards_json", arr.toString()).apply()
    }

    private val blacklistedStoresDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<BlacklistedStoreCard>>()
    private fun loadBlacklistedStoresFromPrefs(): List<BlacklistedStoreCard> {
        if (!::prefs.isInitialized) return emptyList()
        return blacklistedStoresDecodeCache.read(prefs.getString("blacklisted_store_cards_json", null)) { raw ->
            if (raw == null) emptyList() else runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { BlacklistedStoreCard.fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }
    }

    fun addBlacklistedStore(context: Context, storeName: String, reason: String = "Agregada desde lista negra") {
        val clean = storeName.trim()
        if (clean.isBlank()) return
        init(context)
        val existingIdx = _blacklistedStoresFlow.value.indexOfFirst {
            it.storeName.equals(clean, ignoreCase = true)
        }
        val updated = if (existingIdx >= 0) {
            _blacklistedStoresFlow.value.mapIndexed { idx, card ->
                if (idx == existingIdx) {
                    card.copy(
                        enabled = true,
                        reason = if (reason.isNotBlank()) reason.trim() else card.reason
                    )
                } else card
            }
        } else {
            listOf(
                BlacklistedStoreCard(
                    id = System.currentTimeMillis(),
                    storeName = clean,
                    reason = reason.trim(),
                    enabled = true,
                    createdAtMs = System.currentTimeMillis()
                )
            ) + _blacklistedStoresFlow.value
        }
        persistBlacklistedStores(updated)
    }

    fun updateBlacklistedStore(context: Context, id: Long, newStoreName: String, newReason: String, enabled: Boolean) {
        val clean = newStoreName.trim()
        if (clean.isBlank()) return
        init(context)
        val updated = _blacklistedStoresFlow.value.map { card ->
            if (card.id == id) {
                card.copy(storeName = clean, reason = newReason.trim(), enabled = enabled)
            } else card
        }
        persistBlacklistedStores(updated)
    }

    fun toggleBlacklistedStoreEnabled(context: Context, id: Long) {
        init(context)
        val updated = _blacklistedStoresFlow.value.map { card ->
            if (card.id == id) card.copy(enabled = !card.enabled) else card
        }
        persistBlacklistedStores(updated)
    }

    fun deleteBlacklistedStore(context: Context, id: Long) {
        init(context)
        persistBlacklistedStores(_blacklistedStoresFlow.value.filterNot { it.id == id })
    }

    fun isStoreBlacklisted(context: Context, candidateStoreText: String): Boolean {
        if (candidateStoreText.isBlank()) return false
        init(context)
        if (!_autoRejectBlacklistedStoresFlow.value) return false
        val low = candidateStoreText.lowercase(Locale.getDefault())
        return _blacklistedStoresFlow.value.any { card ->
            card.enabled && card.storeName.isNotBlank() && low.contains(card.storeName.lowercase(Locale.getDefault()))
        }
    }

    fun isAutoReadVoiceEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_auto_read_voice", false)
    }

    fun setAutoReadVoiceEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_auto_read_voice", enabled).apply()
        _autoReadVoiceFlow.value = enabled
    }

    fun getAcceptedTotalPayout(records: List<OrderHistoryRecord> = _historyRecords.value): Double = records.asSequence().filter { it.accepted && it.payout.isFinite() && it.payout > 0.0 }.sumOf { it.payout }
    fun formatAcceptedTotalPayout(records: List<OrderHistoryRecord> = _historyRecords.value): String = String.format(Locale("es", "US"), "%.2f", getAcceptedTotalPayout(records))
    fun saveTenMinuteTimer(
        context: Context,
        timer: TenMinuteTimerState
    ) {

        if (!::prefs.isInitialized) init(context)

        prefs.edit()
            .putString(
                "pro_timer_stage",
                timer.stage.name
            )
            .putLong(
                "pro_timer_deadline_ms",
                timer.deadlineMs
            )
            .putLong(
                "pro_timer_paused_ms",
                timer.pausedRemainingMs
                    .coerceIn(0L, (com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds * 1000L))
            )
            .apply()

        _tenMinuteTimerFlow.value = timer
    }

    fun toggleTenMinuteTimer(
        context: Context
    ) {

        if (!::prefs.isInitialized) init(context)

        val next = _tenMinuteTimerFlow.value.tap(
            System.currentTimeMillis()
        )

        saveTenMinuteTimer(context, next)
    }

    fun resetTenMinuteTimer(
        context: Context
    ) {

        saveTenMinuteTimer(
            context,
            TenMinuteTimerState()
        )
    }

    fun setTenMinRingColorHex(context: Context, hex: Long) { _tenMinRingColorHex.value = hex; context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putLong("ten_min_ring_color_hex", hex).apply() }
    fun notifyBubbleConfigChanged() { bubbleConfigVersion++ }

    fun saveBubbleThemeIndex(context: Context, index: Int) {
        if (!::prefs.isInitialized) init(context)

        val safeIndex = index.coerceIn(0, 5)

        prefs.edit()
            .putInt("bubble_theme_index", safeIndex)
            .apply()

        bubbleThemeIndex = safeIndex
        notifyBubbleConfigChanged()
    }
    fun hasNewFeaturesForTab(tabName: String): Boolean = tabName in setOf("INICIO", "FILTROS_AR", "MENSAJES", "BURBUJA", "TEMAS", "HISTORIAL", "USUARIOS", "PAQUETES", "TIENDA") && tabName !in _seenTabsFlow.value
    fun markTabNewFeaturesSeen(tabName: String) {
        if (tabName in _seenTabsFlow.value) return
        val updated = _seenTabsFlow.value + tabName
        _seenTabsFlow.value = updated
        if (::prefs.isInitialized) prefs.edit().putString("seen_tabs_csv", updated.joinToString(",")).apply()
    }
    fun markStageSentForOrder(context: Context, orderId: String, stageName: String) {
        if (orderId.isBlank() || stageName.isBlank()) return
        synchronized(orderStagesMap) {
            val set = orderStagesMap.getOrPut(orderId) { mutableSetOf() }
            set.add(stageName)
            while (orderStagesMap.size > MAX_TRACKED_ORDER_SESSIONS) {
                val oldestKey = orderStagesMap.keys.firstOrNull() ?: break
                orderStagesMap.remove(oldestKey)
            }
            sentStagesOrderId = orderId
            sentStagesSet.clear()
            sentStagesSet.addAll(set)
        }
    }
    fun hasStageBeenSentForOrder(orderId: String, stageName: String): Boolean {
        if (orderId.isBlank() || stageName.isBlank()) return false
        synchronized(orderStagesMap) {
            return orderStagesMap[orderId]?.contains(stageName) == true
        }
    }
    fun getSentStagesForOrder(context: Context, orderId: String): Set<String> {
        if (orderId.isBlank()) return emptySet()
        synchronized(orderStagesMap) {
            return orderStagesMap[orderId]?.toSet() ?: emptySet()
        }
    }
    fun clearSentStagesForOrder(context: Context) {
        synchronized(orderStagesMap) {
            sentStagesOrderId = ""
            sentStagesSet.clear()
        }
    }
    fun setDetectedCustomerAndStore(customer: String, store: String) {
        val c = DynamicMessageResolver.sanitizeCustomerName(customer)
        val s = DynamicMessageResolver.sanitizeStoreName(store)
        if (c.isNotBlank()) _activeCustomerName.value = c
        if (s.isNotBlank()) _activeStoreName.value = s
    }
    fun updateActiveDeliveryContext(customerName: String?, storeName: String?) {
        val cleanCust = DynamicMessageResolver.sanitizeCustomerName(customerName)
        val cleanStore = DynamicMessageResolver.sanitizeStoreName(storeName)
        if (cleanCust.isNotBlank()) _activeCustomerName.value = cleanCust
        if (cleanStore.isNotBlank()) _activeStoreName.value = cleanStore
    }
    fun clearActiveDeliveryContext() { _activeCustomerName.value = ""; _activeStoreName.value = "" }
    fun getBubbleSavedY(context: Context): Int { init(context); return prefs.getInt("bubble_saved_y", 260).coerceIn(32, 2600) }
    fun setBubbleSavedY(context: Context, y: Int) { init(context); prefs.edit().putInt("bubble_saved_y", y.coerceIn(32, 2600)).apply() }
    fun isBubbleAnchoredRight(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_anchored_right", false) }
    fun setBubbleAnchoredRight(context: Context, right: Boolean) { init(context); prefs.edit().putBoolean("bubble_anchored_right", right).apply() }
    fun isBubbleEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_enabled", false) }
    fun setBubbleEnabled(context: Context, enabled: Boolean) { init(context); prefs.edit().putBoolean("bubble_enabled", enabled).apply(); _bubbleEnabledFlow.value = enabled }
    fun isBotPaused(context: Context): Boolean { init(context); return prefs.getBoolean("bot_paused", false) }
    fun setBotPaused(context: Context, paused: Boolean) { init(context); prefs.edit().putBoolean("bot_paused", paused).apply(); _botPausedFlow.value = paused }
    fun isMasterAppActive(context: Context): Boolean { init(context); return prefs.getBoolean("master_app_active", true) }
    fun setMasterAppActive(context: Context, active: Boolean) { init(context); prefs.edit().putBoolean("master_app_active", active).apply(); _masterAppActiveFlow.value = active }
    fun setBubbleTouchPassthrough(passthrough: Boolean) { _bubbleTouchPassthrough.value = passthrough }
    fun requestImmediateScan() { _manualScanTrigger.value = System.nanoTime() }
    fun queueManualBubbleAction(action: String) {
        val shown = _bubbleState.value
        pendingManualOffer = com.dashpilotauto.app.engine.ManualOfferDecision.from(action, shown.hasOffer, shown.phase,
            shown.verdict, shown.payout, shown.miles, shown.minutes, android.os.SystemClock.elapsedRealtime())
        // Una orden para DoorDash real nunca queda en la cola del simulador.
        _pendingBubbleAction.value = if (pendingManualOffer == null) action else null
    }
    @Volatile private var pendingManualOffer: com.dashpilotauto.app.engine.ManualOfferDecision? = null
    fun consumeManualOffer(): com.dashpilotauto.app.engine.ManualOfferDecision? { val c = pendingManualOffer; pendingManualOffer = null; return c }
    /** Motivo por el que una orden manual no puede ejecutarse en DoorDash real; null si puede o si es el simulador. */
    fun manualOfferBlock(context: Context): String? {
        if (!_bubbleState.value.verdict.startsWith("ANALISIS_REAL")) return null
        return when {
            !isMasterAppActive(context) -> "Activa el motor principal"
            isBotPaused(context) -> "Autoclick en pausa: reanúdalo primero"
            !RealOperationSettings.state.value.offersAllowed -> "Activa las ofertas reales en Inicio"
            else -> null
        }
    }
    fun consumeManualBubbleAction(): String? { val c = _pendingBubbleAction.value; if (c != null) _pendingBubbleAction.value = null; return c }
    fun queueBubbleManualMessage(text: String) { if (text.isNotBlank()) _pendingBubbleMessage.value = text.trim() }
    fun consumePendingBubbleMessage(): String? { val c = _pendingBubbleMessage.value; if (c != null) _pendingBubbleMessage.value = null; return c }
    fun setBubbleExpanded(expanded: Boolean) { _bubbleState.value = _bubbleState.value.copy(expanded = expanded) }
    fun updateBubbleOffer(hasOffer: Boolean, phase: String, merchant: String, address: String, payout: Double, miles: Double, minutes: Int, verdict: String, statusSummary: String, autoExpand: Boolean? = null) {
        val contextualAutoExpand = if (autoExpand == true &&
            (!hasOffer || payout <= 0.0) &&
            _bubbleCollapseIdleSecFlow.value == BUBBLE_COLLAPSE_NO_EXPAND
        ) null else autoExpand

        val previous = _bubbleState.value

        val samePendingReading =
            previous.hasOffer &&
                hasOffer &&
                BubbleDisplayFreshness.isPendingPhase(
                    previous.phase
                ) &&
                BubbleDisplayFreshness.isPendingPhase(
                    phase
                ) &&
                previous.merchant == merchant &&
                previous.payout == payout &&
                previous.miles == miles &&
                previous.minutes == minutes &&
                previous.capturedAtMs > 0L

        val timestamp = when {
            !hasOffer -> 0L

            samePendingReading ->
                previous.capturedAtMs

            else ->
                System.currentTimeMillis()
        }

        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = hasOffer,
            phase = phase,
            merchant = merchant,
            address = address,
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = verdict,
            statusSummary = statusSummary,
            expanded = if (contextualAutoExpand == true && _bubbleCollapseOfferSecFlow.value == BUBBLE_COLLAPSE_NO_EXPAND) previous.expanded else (contextualAutoExpand ?: previous.expanded),
            capturedAtMs = timestamp,
            readingConfidence = 0
        )
    }
    fun updateRealRejectBubbleStatus(status: String, untilMs: Long) {
        val previous = _bubbleState.value
        if (!previous.hasOffer || previous.capturedAtMs <= 0L) return
        val deadline = if (previous.verdict == "RECHAZO_REAL_PENDIENTE" &&
            kotlin.math.abs(previous.realRejectUntilMs - untilMs) < 250L)
            previous.realRejectUntilMs else untilMs
        _bubbleState.value = previous.copy(
            phase = "ANTES_CAPA_2",
            verdict = "RECHAZO_REAL_PENDIENTE",
            statusSummary = status,
            realRejectUntilMs = deadline
        )
    }

    fun clearBubbleOffer() {
        _bubbleState.value = _bubbleState.value.copy(
            hasOffer = false,
            phase = "",
            merchant = "",
            address = "",
            payout = 0.0,
            miles = 0.0,
            minutes = 0,
            verdict = "",
            statusSummary = "Buscando ofertas...",
            capturedAtMs = 0L,
            readingConfidence = 0,
            realRejectUntilMs = 0L
        )
    }
    private val _offerTtlSecFlow = MutableStateFlow(45)
    val offerTtlSecFlow: StateFlow<Int> = _offerTtlSecFlow.asStateFlow()
    fun getOfferTtlSec(context: Context): Int { init(context); return prefs.getInt("offer_ttl_sec", 45).coerceIn(10, 180) }
    fun setOfferTtlSec(context: Context, seconds: Int) { init(context); val safe = seconds.coerceIn(10, 180); prefs.edit().putInt("offer_ttl_sec", safe).apply(); _offerTtlSecFlow.value = safe }
    fun isCurrentOfferStale(nowMs: Long = System.currentTimeMillis()): Boolean = _bubbleState.value.isStale(nowMs, _offerTtlSecFlow.value.coerceIn(10, 180) * 1000L)
    fun computeUnifiedNetProfit(records: List<OrderHistoryRecord> = _historyRecords.value, costPerMile: Double = 0.22, includeSavedDailyExpenses: Boolean = false): Double {
        val acc = records.filter { it.accepted }
        val gross = acc.sumOf { it.payout } - acc.sumOf { it.miles } * costPerMile.coerceAtLeast(0.0)
        val exp = _manualExpensesAndWearFlow.value.coerceAtLeast(0.0) + (if (includeSavedDailyExpenses) _dailyExpensesFlow.value.sumOf { it.totalAmount } else 0.0)
        return round2((gross - exp - _netClearedOffsetFlow.value.coerceAtLeast(0.0)).coerceAtLeast(0.0))
    }
    fun saveCurrentBubbleSnapshot(context: Context) {
        val cur = _bubbleState.value
        if (!cur.hasOffer || cur.payout <= 0.0) return
        init(context)
        val updated = (listOf(cur.copy(expanded = false)) + _savedBubbleSnapshots.value).take(25)
        _savedBubbleSnapshots.value = updated
        val arr = JSONArray()
        updated.forEach { s -> arr.put(JSONObject().apply { put("hasOffer", s.hasOffer); put("phase", s.phase); put("merchant", s.merchant); put("address", s.address); put("payout", s.payout); put("miles", s.miles); put("minutes", s.minutes); put("verdict", s.verdict); put("statusSummary", s.statusSummary) }) }
        prefs.edit().putString("saved_snapshots_json", arr.toString()).apply()
    }
    fun clearSavedBubbleSnapshots(context: Context) { init(context); _savedBubbleSnapshots.value = emptyList(); prefs.edit().remove("saved_snapshots_json").apply() }
    private val snapshotsDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<BubbleLiveOfferState>>()
    private fun loadSnapshotsFromPrefs(): List<BubbleLiveOfferState> {
        if (!::prefs.isInitialized) return emptyList()
        return snapshotsDecodeCache.read(prefs.getString("saved_snapshots_json", null)) { raw ->
            if (raw == null) emptyList() else try { val arr = JSONArray(raw); (0 until arr.length()).mapNotNull { i -> val o = arr.optJSONObject(i) ?: return@mapNotNull null; BubbleLiveOfferState(o.optBoolean("hasOffer", true), o.optString("phase", ""), o.optString("merchant", ""), o.optString("address", ""), o.optDouble("payout", 0.0), o.optDouble("miles", 0.0), o.optInt("minutes", 0), o.optString("verdict", ""), o.optString("statusSummary", ""), false) } } catch (_: Exception) { emptyList() }
        }
    }
    private fun encodeOrderHistory(records: List<OrderHistoryRecord>): String =
        JSONArray().apply { records.forEach { put(it.toJson()) } }.toString()

    private fun decodeOrderHistory(raw: String?): List<OrderHistoryRecord> {
        if (raw == null) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { runCatching { OrderHistoryRecord.fromJson(it) }.getOrNull() }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun persistHistory(updated: List<OrderHistoryRecord>) {
        if (!::prefs.isInitialized) return
        prefs.edit().putString("history_json", encodeOrderHistory(updated)).apply()
        _historyRecords.value = updated
    }
    @Synchronized
    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) {
        init(context)
        val alreadyRecorded = _historyRecords.value.any { it.id == record.id }
        persistHistory((listOf(record) + _historyRecords.value.filterNot { it.id == record.id }).take(2000))
        if (record.accepted && !alreadyRecorded) {
            com.dashpilotauto.app.engine.DriverGamificationEngine.recordAcceptedOrder(context, record.payout, record.miles, record.minutes)
            com.dashpilotauto.app.engine.ShiftMotivationEngine.recordAcceptedOrder(context, record.payout, record.miles)
            com.dashpilotauto.app.engine.DriverProtectionEngine.recordAcceptedMiles(context, record.miles)
            com.dashpilotauto.app.engine.WidgetRealDataBridge.requestAllWidgetsRefresh(context)
        }
    }

    // Only completed observations reach this method, never a bare click request.
    @Synchronized
    fun addObservedDecision(context: Context, record: OrderHistoryRecord, simulator: Boolean = false): Boolean {
        init(context)
        val flow = if (simulator) _simHistoryRecords else _historyRecords
        val key = if (simulator) "main_sim_history_json_v1" else "history_json"
        if (flow.value.any { it.id == record.id }) return true
        val updated = (listOf(record) + flow.value).take(2000)
        if (!prefs.edit().putString(key, encodeOrderHistory(updated)).commit()) return false
        flow.value = updated
        if (!simulator && record.accepted) {
            com.dashpilotauto.app.engine.DriverGamificationEngine.recordAcceptedOrder(context, record.payout, record.miles, record.minutes)
            com.dashpilotauto.app.engine.ShiftMotivationEngine.recordAcceptedOrder(context, record.payout, record.miles)
            com.dashpilotauto.app.engine.DriverProtectionEngine.recordAcceptedMiles(context, record.miles)
            com.dashpilotauto.app.engine.WidgetRealDataBridge.requestAllWidgetsRefresh(context)
        }
        return true
    }

    @Synchronized
    fun updateHistoryRecord(context: Context, updatedRecord: OrderHistoryRecord) { init(context); persistHistory(_historyRecords.value.map { if (it.id == updatedRecord.id) updatedRecord else it }) }
    @Synchronized
    fun deleteHistoryRecord(context: Context, id: Long) { init(context); persistHistory(_historyRecords.value.filterNot { it.id == id }) }
    @Synchronized
    fun clearHistoryRecords(context: Context) { init(context); persistHistory(emptyList()) }
    fun clearHistory(context: Context) = clearHistoryRecords(context)
    private val simHistoryDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<OrderHistoryRecord>>()
    private val historyDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<OrderHistoryRecord>>()
    private fun loadHistoryFromPrefs(): List<OrderHistoryRecord> {
        if (!::prefs.isInitialized) return emptyList()
        return historyDecodeCache.read(prefs.getString("history_json", null), ::decodeOrderHistory)
    }
    private fun persistDailyEarnings(updated: List<DailyEarningsEntry>) {
        _dailyEarningsFlow.value = updated
        if (!::prefs.isInitialized) return
        val arr = JSONArray()
        updated.forEach { e -> arr.put(JSONObject().apply { put("id", e.id); put("dateMillis", e.dateMillis); put("dateLabel", e.dateLabel); put("totalAmount", e.totalAmount); put("note", e.note) }) }
        prefs.edit().putString("daily_earnings_json", arr.toString()).apply()
    }
    fun addDailyEarnings(context: Context, entry: DailyEarningsEntry) { init(context); persistDailyEarnings((listOf(entry) + _dailyEarningsFlow.value).take(90)) }
    fun updateDailyEarnings(context: Context, entry: DailyEarningsEntry) { init(context); persistDailyEarnings(_dailyEarningsFlow.value.map { if (it.id == entry.id) entry else it }) }
    fun deleteDailyEarnings(context: Context, id: Long) { init(context); persistDailyEarnings(_dailyEarningsFlow.value.filterNot { it.id == id }) }
    private val dailyEarningsDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<DailyEarningsEntry>>()
    private fun loadDailyEarningsFromPrefs(): List<DailyEarningsEntry> {
        if (!::prefs.isInitialized) return emptyList()
        return dailyEarningsDecodeCache.read(prefs.getString("daily_earnings_json", null)) { raw ->
            if (raw == null) emptyList() else try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    DailyEarningsEntry(
                        id = o.optLong("id", System.currentTimeMillis() + i),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        dateLabel = o.optString("dateLabel", ""),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        ordersCount = o.optInt("ordersCount", 0),
                        note = o.optString("note", "")
                    )
                }
            } catch (_: Exception) { emptyList() }
        }
    }
    private fun persistWeeklyEarnings(updated: List<WeeklyEarningsEntry>) {
        _weeklyEarningsFlow.value = updated
        if (!::prefs.isInitialized) return
        val arr = JSONArray()
        updated.forEach { e -> arr.put(JSONObject().apply { put("id", e.id); put("weekStartMillis", e.weekStartMillis); put("rangeLabel", e.rangeLabel); put("daysIncluded", e.daysIncluded); put("totalAmount", e.totalAmount); put("note", e.note) }) }
        prefs.edit().putString("weekly_earnings_json", arr.toString()).apply()
    }
    fun addWeeklyEarnings(context: Context, entry: WeeklyEarningsEntry) { init(context); persistWeeklyEarnings((listOf(entry) + _weeklyEarningsFlow.value).take(52)) }
    fun updateWeeklyEarnings(context: Context, entry: WeeklyEarningsEntry) { init(context); persistWeeklyEarnings(_weeklyEarningsFlow.value.map { if (it.id == entry.id) entry else it }) }
    fun deleteWeeklyEarnings(context: Context, id: Long) { init(context); persistWeeklyEarnings(_weeklyEarningsFlow.value.filterNot { it.id == id }) }
    private val weeklyEarningsDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<WeeklyEarningsEntry>>()
    private fun loadWeeklyEarningsFromPrefs(): List<WeeklyEarningsEntry> {
        if (!::prefs.isInitialized) return emptyList()
        return weeklyEarningsDecodeCache.read(prefs.getString("weekly_earnings_json", null)) { raw ->
            if (raw == null) emptyList() else try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val startMs = o.optLong("startMillis", o.optLong("weekStartMillis", System.currentTimeMillis()))
                    WeeklyEarningsEntry(
                        id = o.optLong("id", System.currentTimeMillis() + i),
                        weekStartMillis = startMs,
                        startMillis = startMs,
                        endMillis = o.optLong("endMillis", startMs + 6 * 86_400_000L),
                        rangeLabel = o.optString("rangeLabel", ""),
                        daysIncluded = o.optInt("daysIncluded", 7),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        ordersCount = o.optInt("ordersCount", 0),
                        note = o.optString("note", "")
                    )
                }
            } catch (_: Exception) { emptyList() }
        }
    }
    fun getWeeklyEarningsGoal(context: Context): Double { init(context); return prefs.getFloat("weekly_earnings_goal", 900.0f).toDouble() }
    fun setWeeklyEarningsGoal(context: Context, goal: Double) { init(context); prefs.edit().putFloat("weekly_earnings_goal", goal.toFloat().coerceIn(50f, 10000f)).apply() }
    fun enrichAcceptedOrderCustomer(context: Context, customerName: String, customerAddress: String) {
        if (customerName.isBlank()) return
        init(context)
        val current = _historyRecords.value
        val idx = current.indexOfFirst { it.accepted && it.customerName.isBlank() }
        if (idx >= 0) {
            val mutable = current.toMutableList()
            mutable[idx] = mutable[idx].copy(customerName = customerName.trim(), customerAddress = customerAddress.trim().ifBlank { mutable[idx].customerAddress })
            persistHistory(mutable)
        }
    }
    fun upsertCustomerOrder(context: Context, customerName: String, customerAddress: String, dwellingHintText: String, detectedAccessCode: String, storeName: String, storeAddress: String, payout: Double, miles: Double, minutes: Int) {
        if (customerName.isBlank()) return
        init(context)
        val cleanName = customerName.trim()
        val cleanAddr = customerAddress.trim()
        val existing: List<CustomerRecord> = _customersFlow.value
        val existingMatch: CustomerRecord? = existing.firstOrNull { rec: CustomerRecord -> rec.name.equals(cleanName, ignoreCase = true) || (cleanAddr.isNotBlank() && rec.address.equals(cleanAddr, ignoreCase = true)) }
        val orderEntry = CustomerOrderEntry(System.currentTimeMillis(), storeName.ifBlank { "Tienda" }, storeAddress, payout, miles, minutes, detectedAccessCode)
        val updatedCustomer: CustomerRecord = if (existingMatch != null) existingMatch.copy(name = cleanName, address = cleanAddr.ifBlank { existingMatch.address }, dwellingType = dwellingHintText.ifBlank { existingMatch.dwellingType }, accessCode = detectedAccessCode.ifBlank { existingMatch.accessCode }, lastSeenMs = System.currentTimeMillis(), orders = (listOf(orderEntry) + existingMatch.orders).take(25)) else CustomerRecord(System.currentTimeMillis(), cleanName, cleanAddr, dwellingHintText, detectedAccessCode, System.currentTimeMillis(), listOf(orderEntry))
        val updatedList: List<CustomerRecord> = (listOf(updatedCustomer) + existing.filterNot { rec: CustomerRecord -> rec.id == updatedCustomer.id }).take(100)
        _customersFlow.value = updatedList
        val arr = JSONArray()
        updatedList.forEach { c: CustomerRecord ->
            val ordersArr = JSONArray()
            c.orders.forEach { ord: CustomerOrderEntry -> ordersArr.put(JSONObject().apply { put("timestampMs", ord.timestampMs); put("storeName", ord.storeName); put("storeAddress", ord.storeAddress); put("payout", ord.payout); put("miles", ord.miles); put("minutes", ord.minutes); put("accessCode", ord.accessCode) }) }
            arr.put(JSONObject().apply { put("id", c.id); put("name", c.name); put("address", c.address); put("dwellingType", c.dwellingType); put("accessCode", c.accessCode); put("lastSeenMs", c.lastSeenMs); put("orders", ordersArr) })
        }
        prefs.edit().putString("customers_json", arr.toString()).apply()
    }
    private val customersDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<CustomerRecord>>()
    private fun loadCustomersFromPrefs(): List<CustomerRecord> {
        if (!::prefs.isInitialized) return emptyList()
        return customersDecodeCache.read(prefs.getString("customers_json", null)) { raw ->
            if (raw == null) emptyList() else try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val ordersArr = o.optJSONArray("orders") ?: JSONArray()
                    val orders = (0 until ordersArr.length()).mapNotNull { j -> val u = ordersArr.optJSONObject(j) ?: return@mapNotNull null; CustomerOrderEntry(u.optLong("timestampMs", 0L), u.optString("storeName", "Tienda"), u.optString("storeAddress", ""), u.optDouble("payout", 0.0), u.optDouble("miles", 0.0), u.optInt("minutes", 0), u.optString("accessCode", "")) }
                    CustomerRecord(o.optLong("id", System.currentTimeMillis() + i), o.optString("name", "Cliente"), o.optString("address", ""), o.optString("dwellingType", ""), o.optString("accessCode", ""), o.optLong("lastSeenMs", 0L), orders)
                }
            } catch (_: Exception) { emptyList() }
        }
    }
    private val customerProfilesDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<CustomerProfile>>()
    private fun loadCustomerProfilesFromPrefs(): List<CustomerProfile> {
        if (!::prefs.isInitialized) return emptyList()
        return customerProfilesDecodeCache.read(prefs.getString("customer_profiles_v2_json", null)) { raw ->
            if (raw == null) emptyList() else runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { CustomerProfile.fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }
    }
    fun setThemeStyle(context: Context, style: AppThemeStyle) { init(context); if (!style.isBase) return; prefs.edit().putString("theme_name", style.name).apply(); _themeStyleFlow.value = style; setThemeSource(context, ThemeSource.BASE) }
    fun setThemeSource(context: Context, source: ThemeSource) { init(context); prefs.edit().putString("theme_source", source.name).apply(); _themeSourceFlow.value = source }
    fun setProThemePreset(context: Context, preset: ProThemePreset) { init(context); prefs.edit().putString("pro_theme_preset", preset.id).apply(); _proThemePresetFlow.value = preset; setThemeSource(context, ThemeSource.PRO) }
    fun setMicroHudEnabled(context: Context, enabled: Boolean) { init(context); prefs.edit().putBoolean("micro_hud_enabled", enabled).apply(); _microHudEnabledFlow.value = enabled }
    private fun loadThemeFromPrefs(): AppThemeStyle = if (!::prefs.isInitialized) AppThemeStyle.entries.first() else AppThemeStyle.entries.firstOrNull { it.isBase && it.name == prefs.getString("theme_name", AppThemeStyle.entries.first().name) } ?: AppThemeStyle.entries.first()
    fun setBubbleExpandEffect(context: Context, effect: BubbleExpandEffect) { init(context); prefs.edit().putString("bubble_effect", effect.name).apply(); _bubbleEffectFlow.value = effect }
    private fun loadBubbleEffectFromPrefs(): BubbleExpandEffect = if (!::prefs.isInitialized) BubbleExpandEffect.RIGHT_BANNER else BubbleExpandEffect.entries.firstOrNull { it.name == prefs.getString("bubble_effect", BubbleExpandEffect.RIGHT_BANNER.name) } ?: BubbleExpandEffect.RIGHT_BANNER

    fun realBasicFilterSnapshot(context: Context): com.dashpilotauto.app.engine.BasicFilterSnapshot {
        if (!::prefs.isInitialized) init(context)
        return com.dashpilotauto.app.engine.BasicFilterSnapshot(
            minimumPayout = if (prefs.getBoolean("min_payout_on", true)) prefs.getFloat("min_payout", 6f).toDouble() else null,
            minimumDpm = if (prefs.getBoolean("min_dpm_on", true)) prefs.getFloat("min_dpm", 1.5f).toDouble() else null,
            maximumMiles = if (prefs.getBoolean("max_miles_on", false)) prefs.getFloat("max_miles", 12f).toDouble() else null,
            maximumMinutes = if (prefs.getBoolean("max_time_on", false)) prefs.getInt("max_time", 45) else null,
            maximumMinutesPerMile = if (prefs.getBoolean("max_mpm_on", false)) prefs.getFloat("max_mpm", 5f).toDouble() else null
        )
    }

    fun isMinPayoutFilterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("min_payout_on", true) }
    fun setMinPayoutFilterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("min_payout_on", v).apply() }
    fun getMinPayout(context: Context): Float { init(context); return prefs.getFloat("min_payout", 6.0f) }
    fun setMinPayout(context: Context, v: Float) { init(context); prefs.edit().putFloat("min_payout", v.coerceIn(0f, 200f)).apply() }
    fun isMinDpmFilterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("min_dpm_on", true) }
    fun setMinDpmFilterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("min_dpm_on", v).apply() }
    fun getMinDpm(context: Context): Float { init(context); return prefs.getFloat("min_dpm", 1.5f) }
    fun setMinDpm(context: Context, v: Float) { init(context); prefs.edit().putFloat("min_dpm", v.coerceIn(0f, 50f)).apply() }
    fun isMaxMilesFilterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("max_miles_on", false) }
    fun setMaxMilesFilterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("max_miles_on", v).apply() }
    fun getMaxMiles(context: Context): Float { init(context); return prefs.getFloat("max_miles", 12.0f) }
    fun setMaxMiles(context: Context, v: Float) { init(context); prefs.edit().putFloat("max_miles", v.coerceIn(0.5f, 100f)).apply() }
    fun isMaxTimeFilterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("max_time_on", false) }
    fun setMaxTimeFilterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("max_time_on", v).apply() }
    fun getMaxTime(context: Context): Int { init(context); return prefs.getInt("max_time", 45) }
    fun setMaxTime(context: Context, v: Int) { init(context); prefs.edit().putInt("max_time", v.coerceIn(5, 240)).apply() }
    fun isMaxMinPerMileEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("max_mpm_on", false) }
    fun setMaxMinPerMileEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("max_mpm_on", v).apply() }
    fun getMaxMinPerMile(context: Context): Float { init(context); return prefs.getFloat("max_mpm", 5.0f) }
    fun setMaxMinPerMile(context: Context, v: Float) { init(context); prefs.edit().putFloat("max_mpm", v.coerceIn(0.5f, 60f)).apply() }
    fun isMinPerStopFilterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("min_per_stop_on", false) }
    fun setMinPerStopFilterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("min_per_stop_on", v).apply() }
    fun getMinPerStop(context: Context): Float { init(context); return prefs.getFloat("min_per_stop", 5.0f) }
    fun setMinPerStop(context: Context, v: Float) { init(context); prefs.edit().putFloat("min_per_stop", v.coerceIn(0f, 100f)).apply() }
    fun isHighRateOverrideEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("high_rate_override_on", true) }
    fun setHighRateOverrideEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("high_rate_override_on", v).apply() }
    fun getHighRateOverrideDpm(context: Context): Float { init(context); return prefs.getFloat("high_rate_override_dpm", 2.5f) }
    fun setHighRateOverrideDpm(context: Context, v: Float) { init(context); prefs.edit().putFloat("high_rate_override_dpm", v.coerceIn(0.5f, 50f)).apply() }
    fun isMinArFilterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("min_ar_on", false) }
    fun setMinArFilterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("min_ar_on", v).apply() }
    fun getMinAr(context: Context): Int { init(context); return prefs.getInt("min_ar", 70) }
    fun setMinAr(context: Context, v: Int) { init(context); prefs.edit().putInt("min_ar", v.coerceIn(0, 100)).apply() }
    fun isStep1DelayEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("step_1_delay_on", true) }
    fun setStep1DelayEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("step_1_delay_on", v).apply() }
    fun getActionDelay(context: Context): Int { init(context); return prefs.getInt("action_delay", 1) }
    fun setActionDelay(context: Context, v: Int) { init(context); prefs.edit().putInt("action_delay", v.coerceIn(0, 15)).apply() }
    fun isStep2DelayEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("step_2_delay_on", true) }
    fun setStep2DelayEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("step_2_delay_on", v).apply() }
    fun getStep2Delay(context: Context): Int { init(context); return prefs.getInt("step_2_delay", 1) }
    fun setStep2Delay(context: Context, v: Int) { init(context); prefs.edit().putInt("step_2_delay", v.coerceIn(0, 15)).apply() }
    fun isAutoAcceptEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("auto_accept", true) }
    fun setAutoAcceptEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("auto_accept", v).apply() }
    fun isAutoRejectStep1Enabled(context: Context): Boolean { init(context); return prefs.getBoolean("auto_reject_1", true) }
    fun setAutoRejectStep1Enabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("auto_reject_1", v).apply() }
    fun isAutoRejectStep2Enabled(context: Context): Boolean { init(context); return prefs.getBoolean("auto_reject_2", true) }
    fun setAutoRejectStep2Enabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("auto_reject_2", v).apply() }
    fun isDismissPopupsEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("dismiss_popups", true) }
    fun setDismissPopupsEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("dismiss_popups", v).apply() }
    fun isStoreDirectionsAutoEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("store_directions_auto", true) }
    fun setStoreDirectionsAutoEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("store_directions_auto", v).apply() }
    fun isPickupRouteAutoEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("pickup_route_auto", true) }
    fun setPickupRouteAutoEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("pickup_route_auto", v).apply() }
    fun isRouteDelayEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("route_delay_on", false) }
    fun setRouteDelayEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("route_delay_on", v).apply() }
    fun getRouteDelaySeconds(context: Context): Int { init(context); return prefs.getInt("route_delay_sec", 1) }
    fun setRouteDelaySeconds(context: Context, v: Int) { init(context); prefs.edit().putInt("route_delay_sec", v.coerceIn(0, 15)).apply() }
    fun isAptFlagEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("apt_flag_on", true) }
    fun setAptFlagEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("apt_flag_on", v).apply() }
    fun isPauseWhenSearchingEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("pause_when_searching_on", true) }
    fun setPauseWhenSearchingEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("pause_when_searching_on", v).apply() }
    fun isStackSmartFilterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("stack_smart_filter_on", true) }
    fun setStackSmartFilterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("stack_smart_filter_on", v).apply() }
    fun getStackMinPerStop(context: Context): Float { init(context); return prefs.getFloat("stack_min_per_stop", 5.5f) }
    fun setStackMinPerStop(context: Context, v: Float) { init(context); prefs.edit().putFloat("stack_min_per_stop", v.coerceIn(0f, 100f)).apply() }
    fun getStackMinStopsTrigger(context: Context): Int { init(context); return prefs.getInt("stack_min_stops_trigger", 2) }
    fun setStackMinStopsTrigger(context: Context, v: Int) { init(context); prefs.edit().putInt("stack_min_stops_trigger", v.coerceIn(2, 10)).apply() }
    fun getStackMaxMpm(context: Context): Float { init(context); return prefs.getFloat("stack_max_mpm", 4.2f) }
    fun setStackMaxMpm(context: Context, v: Float) { init(context); prefs.edit().putFloat("stack_max_mpm", v.coerceIn(0.5f, 60f)).apply() }

    fun isAutoMessagesMasterEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("msg_master_on", false) }
    fun setAutoMessagesMasterEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("msg_master_on", v).apply() }
    fun isDynamicVarsEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("msg_dynamic_vars_on", true) }
    fun setDynamicVarsEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("msg_dynamic_vars_on", v).apply(); _dynamicVarsEnabledFlow.value = v }
    fun formatMessageForCurrentContext(context: Context, rawText: String): String { init(context); return DynamicMessageResolver.resolve(rawText, _dynamicVarsEnabledFlow.value, _activeCustomerName.value, _activeStoreName.value) }
    fun isMsgAutoPressSendEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("msg_auto_press_send", true) }
    fun setMsgAutoPressSendEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("msg_auto_press_send", v).apply() }
    fun isMsgArriveStoreEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("msg_arrive_store_on", false) }
    fun setMsgArriveStoreEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("msg_arrive_store_on", v).apply() }
    fun getMsgArriveStoreDelay(context: Context): Int { init(context); return prefs.getInt("msg_arrive_store_delay", 2) }
    fun setMsgArriveStoreDelay(context: Context, v: Int) { init(context); prefs.edit().putInt("msg_arrive_store_delay", v.coerceIn(0, 15)).apply() }
    fun isMsgAfterConfirmEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("msg_after_confirm_on", false) }
    fun setMsgAfterConfirmEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("msg_after_confirm_on", v).apply() }
    fun getMsgAfterConfirmDelay(context: Context): Int { init(context); return prefs.getInt("msg_after_confirm_delay", 2) }
    fun setMsgAfterConfirmDelay(context: Context, v: Int) { init(context); prefs.edit().putInt("msg_after_confirm_delay", v.coerceIn(0, 15)).apply() }
    fun isMsgBeforeDeliveryEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("msg_before_delivery_on", false) }
    fun setMsgBeforeDeliveryEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("msg_before_delivery_on", v).apply() }
    fun getMsgBeforeDeliveryDelay(context: Context): Int { init(context); return prefs.getInt("msg_before_delivery_delay", 2) }
    fun setMsgBeforeDeliveryDelay(context: Context, v: Int) { init(context); prefs.edit().putInt("msg_before_delivery_delay", v.coerceIn(0, 15)).apply() }
    fun getActiveTemplateForStage(context: Context, stage: MessageStage): QuickMessageTemplate? { init(context); return _messageTemplates.value.firstOrNull { it.enabled && it.stage == stage } }
    fun upsertMessageTemplate(context: Context, template: QuickMessageTemplate) {
        init(context)
        val existing = _messageTemplates.value.toMutableList()
        val idx = existing.indexOfFirst { it.id == template.id }
        if (idx >= 0) existing[idx] = template else existing.add(0, template)
        saveTemplatesList(existing)
    }
    fun deleteMessageTemplate(context: Context, templateId: Long) { init(context); saveTemplatesList(_messageTemplates.value.filterNot { it.id == templateId }) }
    fun restoreDefaultMessages(context: Context) { init(context); saveTemplatesList(QuickMessageTemplate.defaults()) }
    private fun saveTemplatesList(list: List<QuickMessageTemplate>) {
        _messageTemplates.value = list
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("msg_templates_json", arr.toString()).apply()
    }
    private val templatesDecodeCache = com.dashpilotauto.app.engine.PreferenceDecodeCache<List<QuickMessageTemplate>>()
    private fun loadTemplatesFromPrefs(): List<QuickMessageTemplate> {
        if (!::prefs.isInitialized) return QuickMessageTemplate.defaults()
        return templatesDecodeCache.read(prefs.getString("msg_templates_json", null)) { raw ->
            if (raw == null) QuickMessageTemplate.defaults() else try { val arr = JSONArray(raw); val p = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { QuickMessageTemplate.fromJson(it) } }; if (p.isEmpty()) QuickMessageTemplate.defaults() else p } catch (_: Exception) { QuickMessageTemplate.defaults() }
        }
    }

    fun isBubblePrivacyModeEnabled(
        context: Context
    ): Boolean {

        if (!::prefs.isInitialized) init(context)

        return prefs.getBoolean(
            "pro_bubble_privacy_mode",
            false
        )
    }

    fun setBubblePrivacyMode(
        context: Context,
        enabled: Boolean
    ) {

        if (!::prefs.isInitialized) init(context)

        prefs.edit()
            .putBoolean(
                "pro_bubble_privacy_mode",
                enabled
            )
            .apply()

        notifyBubbleConfigChanged()
    }

    fun getBubbleHudConfig(
        context: Context
    ): BubbleHudConfig {

        if (!::prefs.isInitialized) init(context)

        val modeName = prefs.getString(
            "pro_hud_compact_mode",
            CompactMetricMode.DISTANCE_TIME.name
        )

        val mode = CompactMetricMode.entries
            .firstOrNull { it.name == modeName }
            ?: CompactMetricMode.DISTANCE_TIME

        return BubbleHudConfig(

            compactMode = mode,

            showDistance = prefs.getBoolean(
                "pro_hud_show_distance",
                true
            ),

            showHourly = prefs.getBoolean(
                "pro_hud_show_hourly",
                true
            ),

            showOperatingCost = prefs.getBoolean(
                "pro_hud_show_cost",
                false
            ),

            showEstimatedNet = prefs.getBoolean(
                "pro_hud_show_net",
                false
            ),

            costPerMile = prefs.getString(
                "pro_hud_cost_per_mile",
                null
            )?.let {
                BubbleHudConfig.parseCost(it)
            }
        )
    }

    fun saveBubbleHudConfig(
        context: Context,
        config: BubbleHudConfig
    ) {

        if (!::prefs.isInitialized) init(context)

        val editor = prefs.edit()
            .putString(
                "pro_hud_compact_mode",
                config.compactMode.name
            )
            .putBoolean(
                "pro_hud_show_distance",
                config.showDistance
            )
            .putBoolean(
                "pro_hud_show_hourly",
                config.showHourly
            )
            .putBoolean(
                "pro_hud_show_cost",
                config.showOperatingCost
            )
            .putBoolean(
                "pro_hud_show_net",
                config.showEstimatedNet
            )

        val validCost = config.costPerMile?.takeIf {
            it.isFinite() && it >= 0.0
        }

        if (validCost == null) {
            editor.remove("pro_hud_cost_per_mile")
        } else {
            editor.putString(
                "pro_hud_cost_per_mile",
                validCost.toString()
            )
        }

        editor.apply()

        notifyBubbleConfigChanged()
    }

    fun isBubbleShowTimeEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_show_time", true) }
    fun setBubbleShowTimeEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_show_time", v).apply() }
    fun isBubbleShowDpmEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_show_dpm", true) }
    fun setBubbleShowDpmEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_show_dpm", v).apply() }
    fun isBubbleShowMpmEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_show_mpm", true) }
    fun setBubbleShowMpmEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_show_mpm", v).apply() }
    fun isBubbleShowCustomerEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_show_customer", true) }
    fun setBubbleShowCustomerEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_show_customer", v).apply() }
    fun isBubbleCmdQuickMsgEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_quick_msg", true) }
    fun setBubbleCmdQuickMsgEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_quick_msg", v).apply() }
    fun isBubbleCmdAcceptEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_accept", true) }
    fun setBubbleCmdAcceptEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_accept", v).apply() }
    fun isBubbleCmdRejectEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_reject", true) }
    fun setBubbleCmdRejectEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_reject", v).apply() }
    fun isBubbleCmdSaveSnapEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_save_snap", true) }
    fun setBubbleCmdSaveSnapEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_save_snap", v).apply() }
    fun isBubbleCmdScanNowEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_scan_now", true) }
    fun setBubbleCmdScanNowEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_scan_now", v).apply() }
    fun isBubbleMiniBarEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_mini_bar", true) }
    fun setBubbleMiniBarEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_mini_bar", v).apply() }
    fun isBubbleCloseBtnEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_close_btn", true) }
    fun setBubbleCloseBtnEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_close_btn", v).apply() }
    fun isBubbleCmdPause5mEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_pause_5m", true) }
    fun setBubbleCmdPause5mEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_pause_5m", v).apply() }
    fun isBubbleCmdGas15Enabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_gas_15", true) }
    fun setBubbleCmdGas15Enabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_gas_15", v).apply() }
    fun isBubbleCmdVoiceEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_voice", true) }
    fun setBubbleCmdVoiceEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_voice", v).apply() }
    fun isBubbleCmdColdZoneEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_cold_zone", true) }
    fun setBubbleCmdColdZoneEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_cold_zone", v).apply() }
    fun isBubbleCmdCopyAllEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_copy_all", true) }
    fun setBubbleCmdCopyAllEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_copy_all", v).apply() }
    fun isBubbleCmdOpenAppEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("bubble_cmd_open_app", true) }
    fun setBubbleCmdOpenAppEnabled(context: Context, v: Boolean) { init(context); prefs.edit().putBoolean("bubble_cmd_open_app", v).apply() }

    fun isPackageAllowedForOffers(context: Context, packageName: String?, ownPackageName: String): Boolean {

        // LAB_PACKAGE_ISOLATION
        if (
            context.applicationContext.packageName ==
                "com.dashpilotauto.app.lab" &&
            packageName != "com.dashersim.pro"
        ) return false

        if (packageName.isNullOrBlank() || packageName == ownPackageName) return false
        init(context)
        return _enabledPackagesFlow.value.contains(packageName)
    }
    fun setPackageEnabled(context: Context, packageName: String, enabled: Boolean) {
        if (packageName.isBlank()) return
        init(context)
        val updated = _enabledPackagesFlow.value.toMutableSet()
        if (enabled) updated.add(packageName) else updated.remove(packageName)
        _enabledPackagesFlow.value = updated
        prefs.edit().putString("enabled_packages", updated.joinToString(",")).apply()
    }
    fun setLastDetectedPackage(packageName: String) {
        if (packageName.isBlank()) return
        _lastDetectedPackageFlow.value = packageName
        if (::prefs.isInitialized) prefs.edit().putString("last_detected_pkg", packageName).apply()
    }
    private fun loadEnabledPackagesFromPrefs(): Set<String> {
        if (!::prefs.isInitialized) return setOf("com.doordash.driverapp", "com.dashersim.pro")
        val raw = prefs.getString("enabled_packages", null) ?: return setOf("com.doordash.driverapp", "com.dashersim.pro")
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun isAutoRejectBlacklistEnabled(context: Context): Boolean { init(context); return prefs.getBoolean("auto_reject_blacklist", true) }
    fun setAutoRejectBlacklistEnabled(context: Context, enabled: Boolean) { init(context); prefs.edit().putBoolean("auto_reject_blacklist", enabled).apply() }
    fun addBlacklistEntry(context: Context, entry: String) {
        val clean = entry.trim()
        if (clean.isBlank()) return
        init(context)
        val updated = (_blacklistFlow.value.filterNot { it.equals(clean, ignoreCase = true) } + clean).distinct()
        _blacklistFlow.value = updated
        prefs.edit().putString("blacklist_entries", updated.joinToString("||")).apply()
    }
    fun removeBlacklistEntry(context: Context, entry: String) {
        init(context)
        val updated = _blacklistFlow.value.filterNot { it.equals(entry, ignoreCase = true) }
        _blacklistFlow.value = updated
        prefs.edit().putString("blacklist_entries", updated.joinToString("||")).apply()
    }
    fun isAddressBlacklisted(context: Context, candidateText: String): Boolean {
        if (candidateText.isBlank()) return false
        init(context)
        val low = candidateText.lowercase(Locale.getDefault())
        return _blacklistFlow.value.any { entry -> entry.isNotBlank() && low.contains(entry.lowercase(Locale.getDefault())) }
    }
    private fun loadBlacklistFromPrefs(): List<String> {
        if (!::prefs.isInitialized) return emptyList()
        val raw = prefs.getString("blacklist_entries", "") ?: ""
        return raw.split("||").map { it.trim() }.filter { it.isNotEmpty() }
    }

    // PRO: método financiero independiente.
    fun getDailyCostMode(context: Context):
        com.dashpilotauto.app.engine.DailyCostMode {
        if (!::prefs.isInitialized) init(context)
        val raw = prefs.getString(
            "pro_daily_cost_mode", "UNCONFIGURED"
        )
        return runCatching {
            com.dashpilotauto.app.engine.DailyCostMode.valueOf(
                raw ?: "UNCONFIGURED"
            )
        }.getOrDefault(
            com.dashpilotauto.app.engine.DailyCostMode.UNCONFIGURED
        )
    }

    fun setDailyCostMode(
        context: Context,
        mode: com.dashpilotauto.app.engine.DailyCostMode
    ) {
        if (!::prefs.isInitialized) init(context)
        prefs.edit()
            .putString("pro_daily_cost_mode", mode.name)
            .apply()
    }

    fun isManualExpenseForDay(
        context: Context,
        nowMs: Long
    ): Boolean {
        if (!::prefs.isInitialized) init(context)

        return prefs.getLong(
            "expenses_active_day_ms", -1L
        ) == dayStartMs(nowMs)
    }

    fun getDailyEarningsGoal(context: Context): Double { init(context); return prefs.getFloat("daily_earnings_goal", 150.0f).toDouble() }
    fun setDailyEarningsGoal(context: Context, goal: Double) { init(context); prefs.edit().putFloat("daily_earnings_goal", goal.toFloat().coerceIn(10f, 2000f)).apply() }

    var deadTimeVoiceAlertEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("dead_time_voice_alert", true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean("dead_time_voice_alert", value).apply() }

    val lastDetectedPackage: StateFlow<String> get() = _lastDetectedPackageFlow

    fun isExternalPackagesEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("external_packages_enabled", true)
    }
    fun setExternalPackagesEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("external_packages_enabled", enabled).apply()
    }
    fun isDasherSimProEnabled(context: Context): Boolean {
        init(context)
        return _enabledPackagesFlow.value.contains("com.dashersim.pro")
    }
    fun setDasherSimProEnabled(context: Context, enabled: Boolean) {
        setPackageEnabled(context, "com.dashersim.pro", enabled)
    }
    fun getExtraPackages(context: Context): String {
        init(context)
        return (_enabledPackagesFlow.value - setOf("com.doordash.driverapp", "com.dashersim.pro")).joinToString(", ")
    }
    fun setExtraPackages(context: Context, packagesCsv: String) {
        init(context)
        val base = _enabledPackagesFlow.value.intersect(setOf("com.doordash.driverapp", "com.dashersim.pro"))
        val extras = packagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val updated = base + extras
        _enabledPackagesFlow.value = updated
        prefs.edit().putString("enabled_packages", updated.joinToString(",")).apply()
    }

    private val _customerProfiles = MutableStateFlow<List<CustomerProfile>>(emptyList())
    val customerProfiles: StateFlow<List<CustomerProfile>> = _customerProfiles.asStateFlow()

    private val _selectedCustomerKey = MutableStateFlow<String?>(null)
    val selectedCustomerKey: StateFlow<String?> = _selectedCustomerKey.asStateFlow()

    private fun persistCustomerProfiles(list: List<CustomerProfile>) {
        _customerProfiles.value = list
        if (!::prefs.isInitialized) return
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("customer_profiles_v2_json", arr.toString()).apply()
    }

    fun selectCustomer(context: Context, key: String?) {
        init(context)
        _selectedCustomerKey.value = key
    }

    fun clearCustomers(context: Context) {
        init(context)
        _customersFlow.value = emptyList()
        _customerProfiles.value = emptyList()
        _selectedCustomerKey.value = null
        prefs.edit().remove("customers_json").remove("customer_profiles_v2_json").apply()
    }

    fun updateCustomerDetails(
        context: Context,
        originalKey: String,
        newName: String,
        newAddress: String,
        newDwellingType: DwellingType,
        newAccessCode: String,
        newNote: String,
        blacklisted: Boolean
    ) {
        init(context)
        val cleanName = newName.trim().ifBlank { "Cliente" }
        val newKey = cleanName.lowercase(Locale.getDefault())
        val updated = _customerProfiles.value.map { item ->
            if (item.customerKey == originalKey) {
                item.copy(
                    customerKey = newKey,
                    customerName = cleanName,
                    customerAddress = newAddress.trim(),
                    dwellingType = newDwellingType,
                    accessCode = newAccessCode.trim(),
                    note = newNote.trim(),
                    blacklisted = blacklisted,
                    lastUpdatedMs = System.currentTimeMillis()
                )
            } else item
        }
        if (blacklisted && newAddress.isNotBlank()) {
            addBlacklistEntry(context, newAddress.trim())
        }
        persistCustomerProfiles(updated)
        if (_selectedCustomerKey.value == originalKey) {
            _selectedCustomerKey.value = newKey
        }
    }

    fun toggleCustomerBlacklist(context: Context, customerKey: String) {
        init(context)
        val updated = _customerProfiles.value.map { item ->
            if (item.customerKey == customerKey) {
                val next = !item.blacklisted
                if (next && item.customerAddress.isNotBlank()) {
                    addBlacklistEntry(context, item.customerAddress)
                }
                item.copy(blacklisted = next, lastUpdatedMs = System.currentTimeMillis())
            } else item
        }
        persistCustomerProfiles(updated)
    }

    fun deleteCustomer(context: Context, customerKey: String) {
        init(context)
        persistCustomerProfiles(_customerProfiles.value.filterNot { it.customerKey == customerKey })
        if (_selectedCustomerKey.value == customerKey) {
            _selectedCustomerKey.value = null
        }
    }

    fun applyShiftPresetFilters(context: Context, minPay: Double, minDpm: Double, maxMiles: Double) {
        init(context)
        setMinPayout(context, minPay.toFloat())
        setMinDpm(context, minDpm.toFloat())
        setMaxMiles(context, maxMiles.toFloat())
        notifyBubbleConfigChanged()
    }
}
