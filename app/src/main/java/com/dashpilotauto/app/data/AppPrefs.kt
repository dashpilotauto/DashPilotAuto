package com.dashpilotauto.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs


data class DailyEarningsEntry(
    val id: Long,
    val dateMillis: Long,
    val dateLabel: String,
    val totalAmount: Double,
    val ordersCount: Int = 0
)

data class WeeklyEarningsEntry(
    val id: Long,
    val rangeLabel: String,
    val startMillis: Long,
    val endMillis: Long,
    val totalAmount: Double,
    val daysIncluded: Int = 0
)

object AppPrefs {
    private val _tenMinRingColorHex = MutableStateFlow(0xFFFBBF24L)
    val tenMinRingColorHex: StateFlow<Long> = _tenMinRingColorHex.asStateFlow()
    var voiceLocaleTag by mutableStateOf("es-US")

    var deliveryEvidenceAutoStamp by mutableStateOf(true)

    var voiceCommandsEnabled by mutableStateOf(true)

    var deadTimeAlertEnabled by mutableStateOf(true)
    var deadTimeThresholdMinutes by mutableIntStateOf(15)

    var bubbleThemeIndex by mutableIntStateOf(0)
    var bubbleConfigVersion by mutableIntStateOf(0)
    var voiceCmdAcceptEnabled by mutableStateOf(true)
    var voiceCmdRejectEnabled by mutableStateOf(true)
    var voiceCmdArrivalEnabled by mutableStateOf(true)
    var voiceCmdPauseEnabled by mutableStateOf(true)
    var voiceCmdScanEnabled by mutableStateOf(true)
    var voiceTtsConfirmationEnabled by mutableStateOf(true)
    var voiceCmdReadOfferEnabled by mutableStateOf(true)
    var voiceCmdResumeEnabled by mutableStateOf(true)
    var deadTimeVoiceAlertEnabled by mutableStateOf(true)

    val tabsWithNewFeatures = mutableStateListOf("EVIDENCIA", "ZONA_FRIA", "DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")

    fun hasNewFeaturesForTab(tabName: String): Boolean = tabsWithNewFeatures.contains(tabName)

    fun markTabNewFeaturesSeen(tabName: String) {
        tabsWithNewFeatures.remove(tabName)
    }


    private const val PREFS = "dashpilot_prefs_v3190"

    private val _bubbleState = MutableStateFlow(BubbleLiveOfferState())
    val bubbleState: StateFlow<BubbleLiveOfferState> = _bubbleState.asStateFlow()

    private val _savedBubbleSnapshots = MutableStateFlow<List<BubbleLiveOfferState>>(emptyList())
    val savedBubbleSnapshots: StateFlow<List<BubbleLiveOfferState>> = _savedBubbleSnapshots.asStateFlow()

    private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()

    private val _dailyEarningsFlow = MutableStateFlow<List<DailyEarningsEntry>>(emptyList())
    val dailyEarningsFlow: StateFlow<List<DailyEarningsEntry>> = _dailyEarningsFlow.asStateFlow()

    private val _weeklyEarningsFlow = MutableStateFlow<List<WeeklyEarningsEntry>>(emptyList())
    val weeklyEarningsFlow: StateFlow<List<WeeklyEarningsEntry>> = _weeklyEarningsFlow.asStateFlow()

    private val _customerProfiles = MutableStateFlow<List<CustomerProfile>>(emptyList())
    val customerProfiles: StateFlow<List<CustomerProfile>> = _customerProfiles.asStateFlow()

    private val _selectedCustomerKey = MutableStateFlow<String?>(null)
    val selectedCustomerKey: StateFlow<String?> = _selectedCustomerKey.asStateFlow()

    private val _messageTemplates = MutableStateFlow<List<QuickMessageTemplate>>(emptyList())
    val messageTemplates: StateFlow<List<QuickMessageTemplate>> = _messageTemplates.asStateFlow()

    private val _pendingBubbleMessage = MutableStateFlow<String?>(null)
    val pendingBubbleMessage: StateFlow<String?> = _pendingBubbleMessage.asStateFlow()

    private val _manualBubbleAction = MutableStateFlow<String?>(null)
    val manualBubbleAction: StateFlow<String?> = _manualBubbleAction.asStateFlow()

    private val _activeCustomerName = MutableStateFlow("")
    val activeCustomerName: StateFlow<String> = _activeCustomerName.asStateFlow()

    private val _activeStoreName = MutableStateFlow("")
    val activeStoreName: StateFlow<String> = _activeStoreName.asStateFlow()

    private val _dynamicVarsEnabledFlow = MutableStateFlow(true)
    val dynamicVarsEnabledFlow: StateFlow<Boolean> = _dynamicVarsEnabledFlow.asStateFlow()

    private val _manualScanTrigger = MutableStateFlow(0L)
    val manualScanTrigger: StateFlow<Long> = _manualScanTrigger.asStateFlow()

    private val _lastDetectedPackage = MutableStateFlow("")
    val lastDetectedPackage: StateFlow<String> = _lastDetectedPackage.asStateFlow()

    private val _bubbleTouchPassthrough = MutableStateFlow(false)
    val bubbleTouchPassthrough: StateFlow<Boolean> = _bubbleTouchPassthrough.asStateFlow()

    private val _bubbleEnabledFlow = MutableStateFlow(false)
    val bubbleEnabledFlow: StateFlow<Boolean> = _bubbleEnabledFlow.asStateFlow()

    private val _botPausedFlow = MutableStateFlow(false)
    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()

    private val _masterAppActiveFlow = MutableStateFlow(true)
    val masterAppActiveFlow: StateFlow<Boolean> = _masterAppActiveFlow.asStateFlow()

    private val _themeStyleFlow = MutableStateFlow(AppThemeStyle.OBSIDIAN_TELEMETRY)
    val themeStyleFlow: StateFlow<AppThemeStyle> = _themeStyleFlow.asStateFlow()

    private val _bubbleEffectFlow = MutableStateFlow(BubbleExpandEffect.RIGHT_BANNER)
    val bubbleEffectFlow: StateFlow<BubbleExpandEffect> = _bubbleEffectFlow.asStateFlow()

    @Volatile private var lastAutoExpandedOfferKey: String = ""
    @Volatile private var manualCollapseOverride: Boolean = false

    fun init(context: Context) {
        _bubbleEnabledFlow.value = isBubbleEnabled(context)
        _botPausedFlow.value = isBotPaused(context)
        _themeStyleFlow.value = getThemeStyle(context)
        _bubbleEffectFlow.value = getBubbleExpandEffect(context)
        _dynamicVarsEnabledFlow.value = isDynamicVarsEnabled(context)
        _selectedCustomerKey.value = prefs(context).getString("selected_customer_key", null)
        loadHistory(context)
        loadSavedBubbleSnapshots(context)
        loadCustomers(context)
        loadMessages(context)
    }

    fun requestImmediateScan() {
        manualCollapseOverride = false
        lastAutoExpandedOfferKey = ""
        _manualScanTrigger.value = System.currentTimeMillis()
    }

    fun queueBubbleManualMessage(text: String) {
        if (text.isNotBlank()) {
            _pendingBubbleMessage.value = text.trim()
        }
    }

    fun consumePendingBubbleMessage(): String? {
        val msg = _pendingBubbleMessage.value
        _pendingBubbleMessage.value = null
        return msg
    }

    fun setBubbleTouchPassthrough(passthrough: Boolean) {
        _bubbleTouchPassthrough.value = passthrough
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)


    fun getThemeStyle(c: Context): AppThemeStyle =
        AppThemeStyle.fromName(prefs(c).getString("app_theme_style", AppThemeStyle.OBSIDIAN_TELEMETRY.name))

    fun setThemeStyle(c: Context, style: AppThemeStyle) {
        prefs(c).edit().putString("app_theme_style", style.name).apply()
        _themeStyleFlow.value = style
    }

    fun getBubbleExpandEffect(c: Context): BubbleExpandEffect =
        BubbleExpandEffect.fromName(prefs(c).getString("bubble_expand_effect", BubbleExpandEffect.RIGHT_BANNER.name))

    fun setBubbleExpandEffect(c: Context, effect: BubbleExpandEffect) {
        prefs(c).edit().putString("bubble_expand_effect", effect.name).apply()
        _bubbleEffectFlow.value = effect
    }


    fun dispatchManualBubbleAction(action: String) {
        _manualBubbleAction.value = action
    }

    private var _pendingManualBubbleCmd: String? = null

    fun recordManualBubbleDecision(context: Context, accepted: Boolean, reason: String) {
        val st = _bubbleState.value
        val cust = activeCustomerName.value.trim()
        val store = st.merchant.ifBlank { activeStoreName.value.ifBlank { "Orden manual" } }
        addHistoryRecord(
            context,
            OrderHistoryRecord(
                id = System.currentTimeMillis(),
                timestampMs = System.currentTimeMillis(),
                merchant = store,
                address = st.address.ifBlank { "Sin dirección" },
                payout = st.payout,
                miles = st.miles,
                minutes = st.minutes,
                accepted = accepted,
                reason = reason,
                customerName = cust,
                customerAddress = st.address.ifBlank { "" }
            )
        )
    }

    fun triggerBubbleCommand(context: Context, action: String): Boolean {
        val allowed = when (action) {
            "ACCEPT" -> isBubbleCmdAcceptEnabled(context)
            "REJECT" -> isBubbleCmdRejectEnabled(context)
            "SCAN" -> isBubbleCmdScanNowEnabled(context)
            else -> true
        }
        if (!allowed) return false
        _pendingManualBubbleCmd = action
        requestImmediateScan()
        return true
    }

    fun consumeManualBubbleAction(): String? {
        val act = _manualBubbleAction.value
        _manualBubbleAction.value = null
        return act
    }

    fun isBubbleShowTimeEnabled(c: Context) = prefs(c).getBoolean("bub_show_time", true)
    fun setBubbleShowTimeEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_time", v).apply()

    fun isBubbleShowDpmEnabled(c: Context) = prefs(c).getBoolean("bub_show_dpm", true)
    fun setBubbleShowDpmEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_dpm", v).apply()

    fun isBubbleShowMpmEnabled(c: Context) = prefs(c).getBoolean("bub_show_mpm", true)
    fun setBubbleShowMpmEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_mpm", v).apply()

    fun isBubbleShowCustomerEnabled(c: Context) = prefs(c).getBoolean("bub_show_customer", true)
    fun setBubbleShowCustomerEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_customer", v).apply()

    fun isBubbleCmdQuickMsgEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_quick_msg", true)
    fun setBubbleCmdQuickMsgEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_quick_msg", v).apply()

    fun isBubbleCmdAcceptEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_accept", true)
    fun setBubbleCmdAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_accept", v).apply()

    fun isBubbleCmdRejectEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_reject", true)
    fun setBubbleCmdRejectEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_reject", v).apply()

    fun isBubbleCmdSaveSnapEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_save_snap", true)
    fun setBubbleCmdSaveSnapEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_save_snap", v).apply()

    fun isBubbleCmdScanNowEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_scan_now", true)
    fun setBubbleCmdScanNowEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_scan_now", v).apply(); bubbleConfigVersion++ }

    fun isBubbleMiniBarEnabled(c: Context) = prefs(c).getBoolean("bub_mini_bar", true)
    fun setBubbleMiniBarEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_mini_bar", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCloseBtnEnabled(c: Context) = prefs(c).getBoolean("bub_close_btn", true)
    fun setBubbleCloseBtnEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_close_btn", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdPause5mEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_pause5m", true)
    fun setBubbleCmdPause5mEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_pause5m", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdGas15Enabled(c: Context) = prefs(c).getBoolean("bub_cmd_gas15", true)
    fun setBubbleCmdGas15Enabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_gas15", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdVoiceEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_voice", true)
    fun setBubbleCmdVoiceEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_voice", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdColdZoneEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_cold_zone", true)
    fun setBubbleCmdColdZoneEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_cold_zone", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdCopyAllEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_copy_all", true)
    fun setBubbleCmdCopyAllEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_copy_all", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdOpenAppEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_open_app", true)
    fun setBubbleCmdOpenAppEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_open_app", v).apply(); bubbleConfigVersion++ }

    fun notifyBubbleConfigChanged() { bubbleConfigVersion++ }


    fun isExternalPackagesEnabled(c: Context) = prefs(c).getBoolean("pkg_external_enabled", true)
    fun setExternalPackagesEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pkg_external_enabled", v).apply()

    fun isDasherSimProEnabled(c: Context) = prefs(c).getBoolean("pkg_dasher_sim_pro_enabled", true)
    fun setDasherSimProEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pkg_dasher_sim_pro_enabled", v).apply()

    fun getExtraPackages(c: Context): String = prefs(c).getString("pkg_extra_list", "") ?: ""
    fun setExtraPackages(c: Context, raw: String) = prefs(c).edit().putString("pkg_extra_list", raw.trim()).apply()

    fun setLastDetectedPackage(pkg: String) {
        if (pkg.isNotBlank() && _lastDetectedPackage.value != pkg) {
            _lastDetectedPackage.value = pkg
        }
    }

    fun isPackageAllowedForOffers(c: Context, targetPkg: String, ownPkg: String): Boolean {
        if (targetPkg.isBlank()) return false
        if (targetPkg == ownPkg || targetPkg == "com.doordash.driverapp") return true
        if (!isExternalPackagesEnabled(c)) return false
        if (targetPkg == "com.dashersim.pro") return isDasherSimProEnabled(c)
        val extraSet = getExtraPackages(c)
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        return targetPkg.lowercase() in extraSet
    }

    // Interruptores maestros (solo en Inicio)


    fun isStackSmartFilterEnabled(c: Context): Boolean = prefs(c).getBoolean("stack_smart_filter_v3207", true)
    fun setStackSmartFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("stack_smart_filter_v3207", v).apply()

    fun getStackMinPerStop(c: Context): Float = prefs(c).getFloat("stack_min_per_stop_v3207", 5.5f)
    fun setStackMinPerStop(c: Context, v: Float) = prefs(c).edit().putFloat("stack_min_per_stop_v3207", v.coerceAtLeast(0f)).apply()

    fun getStackMinStopsTrigger(c: Context): Int = prefs(c).getInt("stack_min_stops_v3207", 2)
    fun setStackMinStopsTrigger(c: Context, v: Int) = prefs(c).edit().putInt("stack_min_stops_v3207", v.coerceAtLeast(2)).apply()

    fun getStackMaxMpm(c: Context): Float = prefs(c).getFloat("stack_max_mpm_v3207", 5.8f)
    fun setStackMaxMpm(c: Context, v: Float) = prefs(c).edit().putFloat("stack_max_mpm_v3207", v.coerceAtLeast(0.5f)).apply()

    fun getDailyEarningsGoal(c: Context): Double = prefs(c).getString("daily_goal_v3207", "150.00")?.toDoubleOrNull() ?: 150.0
    fun setDailyEarningsGoal(c: Context, v: Double) = prefs(c).edit().putString("daily_goal_v3207", v.coerceAtLeast(1.0).toString()).apply()

    fun getWeeklyEarningsGoal(c: Context): Double = prefs(c).getString("weekly_goal_v3207", "900.00")?.toDoubleOrNull() ?: 900.0
    fun setWeeklyEarningsGoal(c: Context, v: Double) = prefs(c).edit().putString("weekly_goal_v3207", v.coerceAtLeast(1.0).toString()).apply()


    fun getSentStagesForOrder(c: Context, orderKey: String): Set<String> {
        if (orderKey.isBlank()) return emptySet()
        val savedKey = prefs(c).getString("msg_stage_order_key_v32013", "") ?: ""
        if (savedKey != orderKey) return emptySet()
        val raw = prefs(c).getString("msg_stage_sent_csv_v32013", "") ?: ""
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun markStageSentForOrder(c: Context, orderKey: String, stageName: String) {
        if (orderKey.isBlank() || stageName.isBlank()) return
        val existing = getSentStagesForOrder(c, orderKey).toMutableSet()
        existing.add(stageName)
        prefs(c).edit()
            .putString("msg_stage_order_key_v32013", orderKey)
            .putString("msg_stage_sent_csv_v32013", existing.joinToString(","))
            .apply()
    }

    fun clearSentStagesForOrder(c: Context) {
        prefs(c).edit()
            .remove("msg_stage_order_key_v32013")
            .remove("msg_stage_sent_csv_v32013")
            .apply()
    }


    fun ensureDefaultStageTemplates(context: Context) {
        val current = _messageTemplates.value
        val hasStore = current.any { it.stage == MessageStage.ARRIVE_STORE && it.body.isNotBlank() }
        val hasAfter = current.any { it.stage == MessageStage.AFTER_CONFIRM_ORDER && it.body.isNotBlank() }
        val hasBefore = current.any { it.stage == MessageStage.BEFORE_DELIVERY && it.body.isNotBlank() }
        if (hasStore && hasAfter && hasBefore) return

        val base = current.toMutableList()
        val now = System.currentTimeMillis()
        if (!hasStore) {
            base.add(
                QuickMessageTemplate(
                    id = now + 1L,
                    title = "Llegada a {tienda}",
                    body = "Hola {cliente}, ya llegué a {tienda} para recoger tu pedido.",
                    stage = MessageStage.ARRIVE_STORE,
                    enabled = true
                )
            )
        }
        if (!hasAfter) {
            base.add(
                QuickMessageTemplate(
                    id = now + 2L,
                    title = "Pedido recogido en {tienda}",
                    body = "Hola {cliente}, ya recogí tu orden en {tienda} y voy en camino.",
                    stage = MessageStage.AFTER_CONFIRM_ORDER,
                    enabled = true
                )
            )
        }
        if (!hasBefore) {
            base.add(
                QuickMessageTemplate(
                    id = now + 3L,
                    title = "Llegando con tu pedido",
                    body = "Hola {cliente}, estoy cerca con tu pedido de {tienda}. ¿Alguna indicación extra para la entrega?",
                    stage = MessageStage.BEFORE_DELIVERY,
                    enabled = true
                )
            )
        }
        _messageTemplates.value = base
        try {
            val arr = org.json.JSONArray()
            base.forEach { t ->
                val o = org.json.JSONObject()
                o.put("id", t.id)
                o.put("title", t.title)
                o.put("body", t.body)
                o.put("stage", t.stage.name)
                o.put("enabled", t.enabled)
                arr.put(o)
            }
            prefs(context).edit().putString("message_templates_json_v32015", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun setDetectedCustomerAndStore(customerName: String, storeName: String) {
        val cClean = customerName.trim()
        val sClean = storeName.trim()
        if (cClean.isNotBlank()) {
            _activeCustomerName.value = cClean
        }
        if (sClean.isNotBlank()) {
            _activeStoreName.value = sClean
        }
        val curBubble = _bubbleState.value
        if (curBubble.hasOffer && cClean.isNotBlank()) {
            _bubbleState.value = curBubble.copy(
                merchant = if (sClean.isNotBlank()) sClean else curBubble.merchant,
                address = if (curBubble.address.contains("Cliente:")) curBubble.address else "Cliente: $cClean • ${curBubble.address}"
            )
        }
    }

    fun isMasterAppActive(c: Context): Boolean = prefs(c).getBoolean("master_app_active_v3204", true)

    fun setMasterAppActive(c: Context, active: Boolean) {
        prefs(c).edit().putBoolean("master_app_active_v3204", active).apply()
        _masterAppActiveFlow.value = active
        _botPausedFlow.value = !active
    }

    fun isBotPaused(c: Context) = prefs(c).getBoolean("bot_paused", false)
    fun setBotPaused(c: Context, paused: Boolean) {
        prefs(c).edit().putBoolean("bot_paused", paused).apply()
        _botPausedFlow.value = paused
    }

    fun isBubbleEnabled(c: Context) = prefs(c).getBoolean("bubble_enabled", false)
    fun setBubbleEnabled(c: Context, v: Boolean) {
        prefs(c).edit().putBoolean("bubble_enabled", v).apply()
        _bubbleEnabledFlow.value = v
    }

    // Acciones y tiempos de oferta (pestaña Filtros)
    fun isPauseWhenSearchingEnabled(c: Context) = prefs(c).getBoolean("pause_when_searching", true)
    fun setPauseWhenSearchingEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pause_when_searching", v).apply()

    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()

    fun isAutoRejectStep1Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step1", false)
    fun setAutoRejectStep1Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step1", v).apply()

    fun isAutoRejectStep2Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step2", false)
    fun setAutoRejectStep2Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step2", v).apply()

    fun isAutoRejectBlacklistEnabled(c: Context) = prefs(c).getBoolean("auto_reject_blacklist_on", false)
    fun setAutoRejectBlacklistEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_blacklist_on", v).apply()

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

    // Configuración de Mensajes Automáticos (pestaña Mensajes + Burbuja)
    
    fun isDynamicVarsEnabled(c: Context) = prefs(c).getBoolean("msg_dynamic_vars_on", true)
    fun setDynamicVarsEnabled(c: Context, v: Boolean) {
        prefs(c).edit().putBoolean("msg_dynamic_vars_on", v).apply()
        _dynamicVarsEnabledFlow.value = v
    }

    fun updateActiveDeliveryContext(customerName: String?, storeName: String?) {
        val cleanCust = DynamicMessageResolver.sanitizeCustomerName(customerName)
        if (cleanCust.isNotEmpty()) {
            _activeCustomerName.value = cleanCust
        }
        val cleanStore = DynamicMessageResolver.sanitizeStoreName(storeName)
        if (cleanStore.isNotEmpty()) {
            _activeStoreName.value = cleanStore
        }
    }

    fun clearActiveDeliveryContext() {
        _activeCustomerName.value = ""
        _activeStoreName.value = ""
    }

    fun formatMessageForCurrentContext(context: Context, rawBody: String): String {
        return DynamicMessageResolver.resolve(
            templateBody = rawBody,
            dynamicVarsEnabled = isDynamicVarsEnabled(context),
            rawCustomerName = _activeCustomerName.value,
            rawStoreName = _activeStoreName.value
        )
    }

    fun isAutoMessagesMasterEnabled(c: Context) = prefs(c).getBoolean("msg_auto_master_on", false)
    fun setAutoMessagesMasterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("msg_auto_master_on", v).apply()

    fun isMsgArriveStoreEnabled(c: Context) = prefs(c).getBoolean("msg_arrive_store_on", true)
    fun setMsgArriveStoreEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("msg_arrive_store_on", v).apply()
    fun getMsgArriveStoreDelay(c: Context) = prefs(c).getInt("msg_arrive_store_delay", 2).coerceIn(0, 15)
    fun setMsgArriveStoreDelay(c: Context, v: Int) = prefs(c).edit().putInt("msg_arrive_store_delay", v.coerceIn(0, 15)).apply()

    fun isMsgAfterConfirmEnabled(c: Context) = prefs(c).getBoolean("msg_after_confirm_on", true)
    fun setMsgAfterConfirmEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("msg_after_confirm_on", v).apply()
    fun getMsgAfterConfirmDelay(c: Context) = prefs(c).getInt("msg_after_confirm_delay", 2).coerceIn(0, 15)
    fun setMsgAfterConfirmDelay(c: Context, v: Int) = prefs(c).edit().putInt("msg_after_confirm_delay", v.coerceIn(0, 15)).apply()

    fun isMsgBeforeDeliveryEnabled(c: Context) = prefs(c).getBoolean("msg_before_delivery_on", true)
    fun setMsgBeforeDeliveryEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("msg_before_delivery_on", v).apply()
    fun getMsgBeforeDeliveryDelay(c: Context) = prefs(c).getInt("msg_before_delivery_delay", 2).coerceIn(0, 15)
    fun setMsgBeforeDeliveryDelay(c: Context, v: Int) = prefs(c).edit().putInt("msg_before_delivery_delay", v.coerceIn(0, 15)).apply()

    fun isMsgAutoPressSendEnabled(c: Context) = prefs(c).getBoolean("msg_auto_press_send_on", true)
    fun setMsgAutoPressSendEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("msg_auto_press_send_on", v).apply()

    fun loadMessages(context: Context): List<QuickMessageTemplate> {
        val raw = prefs(context).getString("quick_messages_json", null)
        if (raw == null) {
            val defs = QuickMessageTemplate.defaults()
            persistMessages(context, defs)
            return defs
        }
        val list = ArrayList<QuickMessageTemplate>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                QuickMessageTemplate.fromJson(obj)?.let { list.add(it) }
            }
        } catch (_: Exception) {}
        _messageTemplates.value = list
        return list
    }

    private fun persistMessages(context: Context, list: List<QuickMessageTemplate>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("quick_messages_json", arr.toString()).apply()
        _messageTemplates.value = list
    }

    fun upsertMessageTemplate(context: Context, template: QuickMessageTemplate) {
        val current = loadMessages(context).toMutableList()
        val idx = current.indexOfFirst { it.id == template.id }
        if (idx >= 0) {
            current[idx] = template
        } else {
            current.add(0, template)
        }
        persistMessages(context, current)
    }

    fun deleteMessageTemplate(context: Context, id: Long) {
        val updated = loadMessages(context).filterNot { it.id == id }
        persistMessages(context, updated)
    }

    fun restoreDefaultMessages(context: Context) {
        persistMessages(context, QuickMessageTemplate.defaults())
    }

    fun getActiveTemplateForStage(context: Context, stage: MessageStage): QuickMessageTemplate? {
        return loadMessages(context).firstOrNull { it.stage == stage && it.enabled && it.body.isNotBlank() }
    }

    // Estado de burbuja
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
            !hasOffer -> _bubbleState.value.expanded && phase.startsWith("MSG")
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
        if (low.length < 2 || low.length > 52) return true
        val junkTokens = listOf(
            "dashpilotauto", "abrir configuración", "abrir configuracion",
            "lecturas guardadas", "historial del automatizador", "ganancias garantizadas",
            "alcohol, edad 21+", "activa • despliega", "burbuja flotante",
            "motor activo según filtros", "dirección no detectada", "direccion no detectada",
            "antes de confirmar", "después:", "despues:", "usuarios guardados",
            "filtros y ar", "simulador", "mensajes"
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



    private fun loadDailyWeeklyFromPrefs(context: Context) {
        try {
            val dRaw = prefs(context).getString("daily_earnings_json_v3202", "[]") ?: "[]"
            val dArr = org.json.JSONArray(dRaw)
            val dList = ArrayList<DailyEarningsEntry>(dArr.length())
            for (i in 0 until dArr.length()) {
                val o = dArr.getJSONObject(i)
                dList.add(
                    DailyEarningsEntry(
                        id = o.optLong("id", System.currentTimeMillis() + i),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        dateLabel = o.optString("dateLabel", ""),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        ordersCount = o.optInt("ordersCount", 0)
                    )
                )
            }
            _dailyEarningsFlow.value = dList
        } catch (_: Exception) {}

        try {
            val wRaw = prefs(context).getString("weekly_earnings_json_v3202", "[]") ?: "[]"
            val wArr = org.json.JSONArray(wRaw)
            val wList = ArrayList<WeeklyEarningsEntry>(wArr.length())
            for (i in 0 until wArr.length()) {
                val o = wArr.getJSONObject(i)
                wList.add(
                    WeeklyEarningsEntry(
                        id = o.optLong("id", System.currentTimeMillis() + i),
                        rangeLabel = o.optString("rangeLabel", ""),
                        startMillis = o.optLong("startMillis", System.currentTimeMillis()),
                        endMillis = o.optLong("endMillis", System.currentTimeMillis()),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        daysIncluded = o.optInt("daysIncluded", 0)
                    )
                )
            }
            _weeklyEarningsFlow.value = wList
        } catch (_: Exception) {}
    }

    private fun saveDailyList(context: Context, list: List<DailyEarningsEntry>) {
        _dailyEarningsFlow.value = list
        try {
            val arr = org.json.JSONArray()
            list.forEach { e ->
                val o = org.json.JSONObject()
                o.put("id", e.id)
                o.put("dateMillis", e.dateMillis)
                o.put("dateLabel", e.dateLabel)
                o.put("totalAmount", e.totalAmount)
                o.put("ordersCount", e.ordersCount)
                arr.put(o)
            }
            prefs(context).edit().putString("daily_earnings_json_v3202", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun saveWeeklyList(context: Context, list: List<WeeklyEarningsEntry>) {
        _weeklyEarningsFlow.value = list
        try {
            val arr = org.json.JSONArray()
            list.forEach { e ->
                val o = org.json.JSONObject()
                o.put("id", e.id)
                o.put("rangeLabel", e.rangeLabel)
                o.put("startMillis", e.startMillis)
                o.put("endMillis", e.endMillis)
                o.put("totalAmount", e.totalAmount)
                o.put("daysIncluded", e.daysIncluded)
                arr.put(o)
            }
            prefs(context).edit().putString("weekly_earnings_json_v3202", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun addDailyEarnings(context: Context, entry: DailyEarningsEntry) {
        if (_dailyEarningsFlow.value.isEmpty()) loadDailyWeeklyFromPrefs(context)
        ensureDefaultStageTemplates(context)
        _masterAppActiveFlow.value = isMasterAppActive(context)
        val next = listOf(entry) + _dailyEarningsFlow.value.filterNot { it.id == entry.id }
        saveDailyList(context, next)
    }

    fun updateDailyEarnings(context: Context, updated: DailyEarningsEntry) {
        val next = _dailyEarningsFlow.value.map { if (it.id == updated.id) updated else it }
        saveDailyList(context, next)
    }

    fun deleteDailyEarnings(context: Context, id: Long) {
        val next = _dailyEarningsFlow.value.filterNot { it.id == id }
        saveDailyList(context, next)
    }

    fun addWeeklyEarnings(context: Context, entry: WeeklyEarningsEntry) {
        if (_weeklyEarningsFlow.value.isEmpty()) loadDailyWeeklyFromPrefs(context)
        ensureDefaultStageTemplates(context)
        _masterAppActiveFlow.value = isMasterAppActive(context)
        val next = listOf(entry) + _weeklyEarningsFlow.value.filterNot { it.id == entry.id }
        saveWeeklyList(context, next)
    }

    fun updateWeeklyEarnings(context: Context, updated: WeeklyEarningsEntry) {
        val next = _weeklyEarningsFlow.value.map { if (it.id == updated.id) updated else it }
        saveWeeklyList(context, next)
    }

    fun deleteWeeklyEarnings(context: Context, id: Long) {
        val next = _weeklyEarningsFlow.value.filterNot { it.id == id }
        saveWeeklyList(context, next)
    }

    fun updateHistoryRecord(context: Context, updated: OrderHistoryRecord) {
        val next = _historyRecords.value.map { if (it.id == updated.id) updated else it }
        saveHistoryListInternal(context, next)
    }

    fun deleteHistoryRecord(context: Context, recordId: Long) {
        val next = _historyRecords.value.filterNot { it.id == recordId }
        saveHistoryListInternal(context, next)
    }

    fun enrichAcceptedOrderCustomer(context: Context, customerName: String, customerAddress: String) {
        val cleanName = customerName.trim()
        val cleanAddr = customerAddress.trim()
        if (cleanName.isBlank() && cleanAddr.isBlank()) return
        val current = _historyRecords.value
        val idx = current.indexOfFirst { it.accepted }
        if (idx >= 0) {
            val item = current[idx]
            val mergedCust = if (cleanName.isNotBlank()) cleanName else item.customerName
            val mergedAddr = if (cleanAddr.isNotBlank() && cleanAddr != "Dirección pendiente") cleanAddr else item.customerAddress
            if (mergedCust != item.customerName || mergedAddr != item.customerAddress) {
                val updated = item.copy(customerName = mergedCust, customerAddress = mergedAddr)
                val next = current.toMutableList().apply { set(idx, updated) }
                saveHistoryListInternal(context, next)
            }
        }
        val bState = _bubbleState.value
        if (bState.hasOffer && cleanName.isNotBlank()) {
            _bubbleState.value = bState.copy(
                address = if (cleanAddr.isNotBlank()) "Cliente: $cleanName • $cleanAddr" else "Cliente: $cleanName"
            )
        }
    }


    private fun saveHistoryListInternal(context: Context, list: List<OrderHistoryRecord>) {
        _historyRecords.value = list
        try {
            val arr = org.json.JSONArray()
            list.take(250).forEach { item ->
                val obj = org.json.JSONObject()
                obj.put("id", item.id)
                obj.put("timestampMs", item.timestampMs)
                obj.put("merchant", item.merchant)
                obj.put("address", item.address)
                obj.put("payout", item.payout)
                obj.put("miles", item.miles)
                obj.put("minutes", item.minutes)
                obj.put("accepted", item.accepted)
                obj.put("reason", item.reason)
                obj.put("customerName", item.customerName)
                obj.put("customerAddress", item.customerAddress)
                arr.put(obj)
            }
            prefs(context).edit().putString("history_records_json_v3198", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().putString("history_json", "[]").apply()
        _historyRecords.value = emptyList()
    }

    // Gestión de Usuarios
    private fun normalizeCustomerKey(name: String): String =
        name.trim().lowercase(Locale.getDefault()).replace(Regex("""\s+"""), " ")

    fun loadCustomers(context: Context): List<CustomerProfile> {
        val raw = prefs(context).getString("customers_json", "[]") ?: "[]"
        val list = ArrayList<CustomerProfile>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                CustomerProfile.fromJson(obj)?.let { list.add(it) }
            }
        } catch (_: Exception) {}
        _customerProfiles.value = list
        return list
    }

    private fun persistCustomers(context: Context, list: List<CustomerProfile>) {
        val arr = JSONArray()
        list.take(300).forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("customers_json", arr.toString()).apply()
        _customerProfiles.value = list.take(300)
    }

    fun selectCustomer(context: Context, customerKey: String?) {
        _selectedCustomerKey.value = customerKey
        prefs(context).edit().putString("selected_customer_key", customerKey).apply()
    }

    fun isAddressBlacklisted(context: Context, addressOrName: String): Boolean {
        val q = addressOrName.trim().lowercase(Locale.getDefault())
        if (q.isBlank()) return false
        return _customerProfiles.value.any { c ->
            c.blacklisted && (
                (c.customerName.isNotBlank() && q.contains(c.customerName.lowercase(Locale.getDefault()))) ||
                    (c.customerAddress.isNotBlank() && c.customerAddress != "Dirección pendiente" &&
                        q.contains(c.customerAddress.lowercase(Locale.getDefault()).take(18)))
                )
        }
    }

    fun upsertCustomerOrder(
        context: Context,
        customerName: String,
        customerAddress: String,
        dwellingHintText: String,
        detectedAccessCode: String,
        storeName: String,
        storeAddress: String,
        payout: Double,
        miles: Double,
        minutes: Int
    ) {
        val cleanName = customerName.trim()
        if (cleanName.length < 2 || isJunkMerchant(cleanName)) return
        val key = normalizeCustomerKey(cleanName)
        val combinedHint = "$customerAddress $dwellingHintText"
        val detectedType = DwellingType.detect(combinedHint)
        val cleanCustomerAddr = customerAddress.trim().ifBlank { "Dirección pendiente" }
        val cleanStore = storeName.trim().ifBlank { "Tienda" }
        val cleanStoreAddr = storeAddress.trim().ifBlank { "Dirección de tienda no detectada" }
        val cleanCode = detectedAccessCode.trim()

        val current = loadCustomers(context).toMutableList()
        val idx = current.indexOfFirst { it.customerKey == key }
        val now = System.currentTimeMillis()

        val newOrder = CustomerStoreOrder(
            orderId = now,
            timestampMs = now,
            storeName = cleanStore,
            storeAddress = cleanStoreAddr,
            payout = payout.coerceAtLeast(0.0),
            miles = miles.coerceAtLeast(0.0),
            minutes = minutes.coerceAtLeast(0)
        )

        if (idx >= 0) {
            val existing = current[idx]
            val isDup = existing.orders.any { ord ->
                ord.storeName.equals(cleanStore, ignoreCase = true) &&
                    abs(ord.payout - newOrder.payout) < 0.01 &&
                    abs(now - ord.timestampMs) < 90_000L
            }
            val updatedOrders = if (isDup || newOrder.payout <= 0.0) {
                existing.orders
            } else {
                listOf(newOrder) + existing.orders
            }
            val mergedAddr = if (cleanCustomerAddr != "Dirección pendiente") cleanCustomerAddr else existing.customerAddress
            val mergedType = if (detectedType != DwellingType.CASA) detectedType else existing.dwellingType
            val mergedCode = if (cleanCode.isNotBlank()) cleanCode else existing.accessCode
            val updatedProfile = existing.copy(
                customerAddress = mergedAddr,
                dwellingType = mergedType,
                accessCode = mergedCode,
                lastUpdatedMs = now,
                orders = updatedOrders
            )
            current.removeAt(idx)
            current.add(0, updatedProfile)
        } else {
            val initialOrders = if (newOrder.payout > 0.0) listOf(newOrder) else emptyList()
            current.add(
                0,
                CustomerProfile(
                    customerKey = key,
                    customerName = cleanName,
                    customerAddress = cleanCustomerAddr,
                    dwellingType = detectedType,
                    accessCode = cleanCode,
                    lastUpdatedMs = now,
                    orders = initialOrders
                )
            )
        }
        if (_selectedCustomerKey.value == null) {
            selectCustomer(context, key)
        }
        persistCustomers(context, current)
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
        val cleanName = newName.trim().ifBlank { return }
        val newKey = normalizeCustomerKey(cleanName)
        val current = loadCustomers(context).toMutableList()
        val idx = current.indexOfFirst { it.customerKey == originalKey }
        if (idx < 0) return
        val existing = current[idx]
        current[idx] = existing.copy(
            customerKey = newKey,
            customerName = cleanName,
            customerAddress = newAddress.trim().ifBlank { "Dirección pendiente" },
            dwellingType = newDwellingType,
            accessCode = newAccessCode.trim(),
            note = newNote.trim(),
            blacklisted = blacklisted,
            lastUpdatedMs = System.currentTimeMillis()
        )
        if (_selectedCustomerKey.value == originalKey) {
            selectCustomer(context, newKey)
        }
        persistCustomers(context, current)
    }

    fun toggleCustomerBlacklist(context: Context, customerKey: String) {
        val current = loadCustomers(context).toMutableList()
        val idx = current.indexOfFirst { it.customerKey == customerKey }
        if (idx < 0) return
        val existing = current[idx]
        current[idx] = existing.copy(
            blacklisted = !existing.blacklisted,
            lastUpdatedMs = System.currentTimeMillis()
        )
        persistCustomers(context, current)
    }

    fun deleteCustomer(context: Context, customerKey: String) {
        val updated = loadCustomers(context).filterNot { it.customerKey == customerKey }
        if (_selectedCustomerKey.value == customerKey) {
            selectCustomer(context, updated.firstOrNull()?.customerKey)
        }
        persistCustomers(context, updated)
    }

    fun clearCustomers(context: Context) {
        selectCustomer(context, null)
        prefs(context).edit().putString("customers_json", "[]").apply()
        _customerProfiles.value = emptyList()
    }

    fun getTenMinRingColorHex(c: Context): Long =
        prefs(c).getLong("bubble_10m_ring_color_v32341", 0xFFFBBF24L)

    fun setTenMinRingColorHex(c: Context, colorHex: Long) {
        _tenMinRingColorHex.value = colorHex
        prefs(c).edit().putLong("bubble_10m_ring_color_v32341", colorHex).apply()
        runCatching { notifyBubbleConfigChanged() }
    }
}
