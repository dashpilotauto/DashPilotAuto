package com.dashpilotauto.app.data

import com.dashpilotauto.app.BuildConfig

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import com.dashpilotauto.app.engine.AppThemeConfig
import com.dashpilotauto.app.engine.ArProjection
import com.dashpilotauto.app.engine.BubbleVerdictState
import com.dashpilotauto.app.engine.ChangelogVersionEntry
import com.dashpilotauto.app.engine.DecisionAction
import com.dashpilotauto.app.engine.DecisionHistoryEntry
import com.dashpilotauto.app.engine.ExtractedDeliveryIntel
import com.dashpilotauto.app.engine.FilterEngine
import com.dashpilotauto.app.engine.FilterProfile
import com.dashpilotauto.app.engine.GateRecord
import com.dashpilotauto.app.engine.GeoGateManager
import com.dashpilotauto.app.engine.IndependentFeatureToggles
import com.dashpilotauto.app.engine.MockOrderSimulator
import com.dashpilotauto.app.engine.ParsedOffer
import com.dashpilotauto.app.engine.ScreenContextType
import com.dashpilotauto.app.engine.SimulationScenario
import com.dashpilotauto.app.engine.SimulationStage
import com.dashpilotauto.app.engine.SimulationUiState
import com.dashpilotauto.app.engine.StorePickupScreenDetector
import com.dashpilotauto.app.service.DashPilotNotificationListener
import com.dashpilotauto.app.widget.DashPilotAcceptedWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class DashPilotUiState(
    val versionName: String = "v${BuildConfig.VERSION_NAME}",
    val versionCode: Int = BuildConfig.VERSION_CODE,
    val theme: AppThemeConfig = AppThemeConfig(),
    val autoPilotEnabled: Boolean = true,
    val simulationAutomationEnabled: Boolean = true,
    val bubbleQuickTextsExpanded: Boolean = false,
    val pendingManualQuickPasteText: String? = null,
    val openChangelogOnLaunch: Boolean = false,
    val changelogEntries: List<ChangelogVersionEntry> = emptyList(),
    val isPausedByKillSwitch: Boolean = false,
    val isPhoneCallActive: Boolean = false,
    val isManualTypingActive: Boolean = false,
    val isSplitScreenActive: Boolean = false,
    val bubbleVisible: Boolean = true,
    val bubbleExpanded: Boolean = false,
    val bubbleSizeDp: Int = 64,
    val dashEarningsDollars: Double = 15.20,
    val dailyAutoAcceptedCount: Int = 0,
    val dailyAutoAcceptedEarnings: Double = 0.0,
    val dailyDeclinedCount: Int = 0,
    val dailyDeclinedMissedPayout: Double = 0.0,
    val rightBadgeText: String? = null,
    val rightBadgeIsAccepted: Boolean? = null,
    val lastArCurrentPercent: Int? = 34,
    val lastArProjectedPercent: Int? = 33,
    val lastScreenContext: ScreenContextType = ScreenContextType.OTHER_SCREEN,
    val lastStatusText: String = "Listo para escuchar ofertas de DoorDash",
    val lastDecisionReason: String = "Sin decisiones aún",
    val lastOfferSummaryText: String = "Sin oferta reciente",
    val verdictState: BubbleVerdictState = BubbleVerdictState.IDLE_LISTENING,
    val toggles: IndependentFeatureToggles = IndependentFeatureToggles(),
    val activeProfileIndex: Int = 0,
    val profiles: List<FilterProfile> = defaultProfiles(),
    val gateRecords: List<GateRecord> = emptyList(),
    val decisionHistory: List<DecisionHistoryEntry> = emptyList(),
    val latestIntel: ExtractedDeliveryIntel? = null,
    val acceptedCount: Int = 0,
    val declinedCount: Int = 0,
    val exportedBackupJson: String = "",
    val exportedCsvReport: String = "",
    val simulation: SimulationUiState = SimulationUiState()
) {
    val activeProfile: FilterProfile
        get() = profiles.getOrElse(activeProfileIndex) { profiles.first() }

    val rolling100ArPercent: Int
        get() {
            val recent = decisionHistory.take(100)
            if (recent.isEmpty()) return lastArCurrentPercent ?: 34
            val acc = recent.count { it.actionLabel == "ACEPTADA" }
            return ((acc * 100.0) / recent.size).toInt()
        }

    val totalAcceptedMiles: Double
        get() = decisionHistory.filter { it.actionLabel == "ACEPTADA" }.sumOf { it.miles ?: 0.0 }

    val estimatedDailyNetProfit: Double
        get() {
            val cost = if (toggles.vehicleCostDeductionEnabled) {
                totalAcceptedMiles * activeProfile.vehicleCostPerMile
            } else {
                0.0
            }
            return (dailyAutoAcceptedEarnings - cost).coerceAtLeast(0.0)
        }

    val historicalTipBoostByMerchant: Map<String, Double>
        get() {
            return decisionHistory
                .filter { it.actionLabel == "ACEPTADA" && (it.payout ?: 0.0) >= 8.5 }
                .groupBy { it.merchantName.trim().lowercase(Locale.US) }
                .mapValues { (_, list) ->
                    val avg = list.mapNotNull { it.payout }.average()
                    ((avg - 6.0) * 0.25).coerceIn(0.0, 5.0)
                }
        }
}

private fun defaultProfiles(): List<FilterProfile> = listOf(
    FilterProfile(
        id = "peak_dfw",
        name = "Hora Pico DFW",
        minPayoutDollars = 7.50,
        minDollarsForStackedOrders = 12.00,
        minDollarsPerMile = 1.85,
        minDollarsPerHour = 20.0,
        minMiles = 0.8,
        maxMiles = 16.0,
        minMinutes = 1,
        maxMinutes = 45,
        maxStops = 4,
        maxMinutesPerMile = 6.5,
        apartmentExtraDollars = 2.00,
        arFloorPercent = 25,
        arTargetLevelPercent = 30,
        bubbleBadgeDurationSeconds = 4,
        safeHomeZoneKeyword = "Plano",
        homeReturnMinDollarsPerMile = 1.25,
        scheduleStartHour = 11,
        scheduleEndHour = 22,
        shiftEndHour = 22,
        endOfShiftMaxMiles = 5.0,
        hiddenTipMinPayout = 7.00,
        activeWindowLabel = "11:00–22:00"
    ),
    FilterProfile(
        id = "custom_open",
        name = "Rango Abierto 1–500",
        minPayoutDollars = 6.00,
        minDollarsForStackedOrders = 9.00,
        minDollarsPerMile = 1.50,
        minDollarsPerHour = 10.0,
        minMiles = 1.0,
        maxMiles = 500.0,
        minMinutes = 1,
        maxMinutes = 500,
        maxStops = 500,
        maxMinutesPerMile = 10.0,
        apartmentExtraDollars = 0.0,
        arFloorPercent = 10,
        arTargetLevelPercent = 20,
        bubbleBadgeDurationSeconds = 4,
        safeHomeZoneKeyword = "Dallas",
        homeReturnMinDollarsPerMile = 1.00,
        scheduleStartHour = 0,
        scheduleEndHour = 23,
        shiftEndHour = 23,
        endOfShiftMaxMiles = 10.0,
        hiddenTipMinPayout = 6.00,
        activeWindowLabel = "Personalizado"
    )
)

object DashPilotStateHolder {

    private val _state = MutableStateFlow(DashPilotUiState())
    val state: StateFlow<DashPilotUiState> = _state.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var initializedFromStorage = false
    private var simulationSequenceIndex = 0
    private var lastMazeSpokenAddress: String? = null
    private var lastAutoLaunchTimestampMs: Long = 0L
    private var lastDrinkReminderKey: String? = null
    private var lastGpsAlertGateId: String? = null
    private var lastConsecutiveMerchant: String? = null
    private var consecutiveDeclinesCount: Int = 0

    private val hideBadgeRunnable = Runnable {
        _state.update {
            it.copy(
                rightBadgeText = null,
                rightBadgeIsAccepted = null,
                verdictState = if (isGestureSafetyPaused()) {
                    BubbleVerdictState.PAUSED_AMBER
                } else {
                    BubbleVerdictState.IDLE_LISTENING
                }
            )
        }
    }

    private val stepRunnable = object : Runnable {
        override fun run() {
            stepSimulationAutomatically()
        }
    }

    private val countdownRunnable = object : Runnable {
        override fun run() {
            val sim = _state.value.simulation
            if (!sim.isRunningLoop || sim.stage != SimulationStage.WAITING_NEXT_10S) return
            if (sim.countdownSeconds > 1) {
                _state.update { it.copy(simulation = it.simulation.copy(countdownSeconds = sim.countdownSeconds - 1)) }
                handler.postDelayed(this, 1000L)
            } else {
                _state.update { it.copy(simulation = it.simulation.copy(countdownSeconds = 0)) }
                triggerNextSimulatedOffer()
            }
        }
    }

    fun initContext(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx

        if (!initializedFromStorage) {
            reloadFromStorage(ctx)
            initializedFromStorage = true
        }

        if (tts == null) {
            tts = TextToSpeech(ctx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.getDefault()
                    ttsReady = true
                }
            }
        }
    }

    private fun reloadFromStorage(ctx: Context) {
        val loadedTheme = DashPilotStorage.loadTheme(ctx)
        val loadedToggles = DashPilotStorage.loadToggles(ctx)
        val (loadedProfiles, loadedIdx) = DashPilotStorage.loadProfiles(ctx, defaultProfiles())
        val loadedGates = DashPilotStorage.loadGateRecords(ctx)
        val loadedHistory = DashPilotStorage.loadHistory(ctx)
        val todayKey = todayDateKey()
        val todayEntries = loadedHistory.filter { todayDateKey(it.timestampMillis) == todayKey }
        val todayAccepted = todayEntries.filter { it.actionLabel == "ACEPTADA" }
        val todayDeclined = todayEntries.filter { it.actionLabel == "RECHAZADA" }

        _state.update {
            it.copy(
                theme = loadedTheme,
                toggles = loadedToggles,
                profiles = loadedProfiles,
                activeProfileIndex = loadedIdx,
                gateRecords = loadedGates,
                decisionHistory = loadedHistory,
                dailyAutoAcceptedCount = todayAccepted.size,
                dailyAutoAcceptedEarnings = todayAccepted.sumOf { e -> e.payout ?: 0.0 },
                dailyDeclinedCount = todayDeclined.size,
                dailyDeclinedMissedPayout = todayDeclined.sumOf { e -> e.payout ?: 0.0 },
                openChangelogOnLaunch = DashPilotStorage.shouldOpenChangelogOnLaunch(ctx, it.versionCode),
                changelogEntries = DashPilotStorage.defaultChangelogEntries()
            )
        }
    }

    fun dismissLaunchChangelog() {
        val ctx = appContext
        val verCode = _state.value.versionCode
        ctx?.let { DashPilotStorage.markChangelogSeen(it, verCode) }
        _state.update { it.copy(openChangelogOnLaunch = false) }
    }

    fun isGestureSafetyPaused(): Boolean {
        val st = _state.value
        if (!st.autoPilotEnabled || st.isPausedByKillSwitch) return true
        if (st.toggles.smartCallKeyboardPauseEnabled && (st.isPhoneCallActive || st.isManualTypingActive)) return true
        if (st.toggles.pauseOnSplitScreenEnabled && st.isSplitScreenActive) return true
        return false
    }

    fun setPhoneCallActive(active: Boolean) {
        _state.update {
            it.copy(
                isPhoneCallActive = active,
                lastStatusText = if (active) "Pausado por llamada activa" else "Llamada finalizada • Activo"
            )
        }
    }

    fun setManualTypingActive(active: Boolean) {
        _state.update { it.copy(isManualTypingActive = active) }
    }

    fun setSplitScreenActive(active: Boolean) {
        _state.update { it.copy(isSplitScreenActive = active) }
    }

    fun onDriverLocationChanged(lat: Double, lng: Double) {
        val st = _state.value
        if (!st.toggles.gpsGateRadiusAlertEnabled) return
        val match = GeoGateManager.findNearestWithinRadius(lat, lng, st.gateRecords, st.activeProfile.gateRadiusMeters)
        if (match != null && lastGpsAlertGateId != match.record.id) {
            lastGpsAlertGateId = match.record.id
            appContext?.let { copyGateCodeToClipboard(it, match.record.gateCode) }
            _state.update {
                it.copy(
                    verdictState = BubbleVerdictState.GATE_ALERT,
                    lastStatusText = "A ${match.distanceMeters.toInt()}m de portón: ${match.record.gateCode}",
                    lastDecisionReason = "Complejo cercano (${match.record.address})"
                )
            }
            speak("Portón cercano a ${match.distanceMeters.toInt()} metros, código ${match.record.gateCode} copiado")
        }
    }

    private fun todayDateKey(millis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
    }

    fun resetDailyCounters() {
        _state.update {
            it.copy(
                dailyAutoAcceptedCount = 0,
                dailyAutoAcceptedEarnings = 0.0,
                dailyDeclinedCount = 0,
                dailyDeclinedMissedPayout = 0.0,
                lastStatusText = "Contadores diarios reiniciados"
            )
        }
    }

    fun updateScreenContext(contextType: ScreenContextType, detail: String? = null) {
        _state.update { current ->
            current.copy(
                lastScreenContext = contextType,
                lastStatusText = detail ?: when (contextType) {
                    ScreenContextType.INCOMING_OFFER -> "Analizando oferta entrante"
                    ScreenContextType.DECLINE_CONFIRMATION -> "Pantalla de confirmación de rechazo"
                    ScreenContextType.STORE_PICKUP -> "Recogida en tienda detectada"
                    ScreenContextType.CUSTOMER_CHAT -> "Chat con cliente activo"
                    ScreenContextType.OTHER_SCREEN -> current.lastStatusText
                }
            )
        }
    }

    fun notifyPickupDrinkOrItemsCheck(sessionKey: String, itemsSummary: String?) {
        val current = _state.value
        if (!current.toggles.pickupDrinkReminderEnabled) return
        if (lastDrinkReminderKey == sessionKey) return
        lastDrinkReminderKey = sessionKey
        val extra = itemsSummary?.let { " ($it)" }.orEmpty()
        _state.update {
            it.copy(lastDecisionReason = "Revisa bebidas y artículos faltantes$extra antes de retirar")
        }
        speak("Revisa bien las bebidas y artículos de la orden antes de retirarte")
    }

    fun onDoorDashNewDeliveryNotification(context: Context, detectedPkg: String, notificationText: String) {
        val current = _state.value
        if (isGestureSafetyPaused()) return
        if (!current.toggles.autoOpenDoorDashOnNotificationEnabled) return

        val now = System.currentTimeMillis()
        if ((now - lastAutoLaunchTimestampMs) < 4000L) return
        lastAutoLaunchTimestampMs = now

        _state.update {
            it.copy(
                lastStatusText = "Notificación Nueva Entrega → Abriendo DoorDash",
                lastDecisionReason = notificationText.take(80)
            )
        }
        speak("Nueva entrega, abriendo DoorDash")
        DashPilotNotificationListener.launchDoorDashApp(context, detectedPkg)
    }

    fun updateTheme(updated: AppThemeConfig) {
        _state.update { current ->
            appContext?.let { DashPilotStorage.saveTheme(it, updated) }
            current.copy(theme = updated)
        }
    }

    fun generateBackupJson() {
        val ctx = appContext ?: return
        val json = DashPilotStorage.exportAllConfigJson(ctx)
        _state.update { it.copy(exportedBackupJson = json, lastStatusText = "Respaldo JSON generado") }
    }

    fun importBackupJson(jsonText: String): Boolean {
        val ctx = appContext ?: return false
        val ok = DashPilotStorage.importAllConfigJson(ctx, jsonText)
        if (ok) {
            reloadFromStorage(ctx)
            _state.update { it.copy(lastStatusText = "Respaldo JSON importado y aplicado") }
        }
        return ok
    }

    fun generateCsvReport() {
        val csv = DashPilotStorage.buildCsvReport(_state.value.decisionHistory)
        _state.update { it.copy(exportedCsvReport = csv, lastStatusText = "Reporte CSV generado") }
    }

    fun applyAutoScheduleIfEnabled() {
        val current = _state.value
        if (!current.toggles.autoScheduleEnabled || current.profiles.size < 2) return
        val matchedIndex = current.profiles.indexOfFirst { FilterEngine.isWithinSchedule(it) }
        if (matchedIndex >= 0 && matchedIndex != current.activeProfileIndex) {
            selectProfile(matchedIndex)
        }
    }

    fun updateToggles(updated: IndependentFeatureToggles) {
        _state.update { current ->
            appContext?.let { DashPilotStorage.saveToggles(it, updated) }
            current.copy(
                toggles = updated,
                bubbleExpanded = if (!updated.bubbleExpansionEnabled) false else current.bubbleExpanded
            )
        }
    }

    fun toggleBubbleExpanded(forceState: Boolean? = null) {
        _state.update { current ->
            if (!current.toggles.bubbleExpansionEnabled) {
                return@update current.copy(bubbleExpanded = false)
            }
            val next = forceState ?: !current.bubbleExpanded
            current.copy(bubbleExpanded = next)
        }
    }

    fun speak(message: String) {
        val current = _state.value
        if (!current.toggles.voiceAlertsEnabled || !current.activeProfile.voiceAlertsEnabled || !ttsReady) return
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    private fun triggerRightBadge(label: String, accepted: Boolean) {
        if (!_state.value.toggles.rightBadgeEnabled) {
            _state.update { it.copy(rightBadgeText = null, rightBadgeIsAccepted = null) }
            return
        }
        val seconds = _state.value.activeProfile.bubbleBadgeDurationSeconds.coerceAtLeast(1)
        _state.update {
            it.copy(
                rightBadgeText = label,
                rightBadgeIsAccepted = accepted
            )
        }
        handler.removeCallbacks(hideBadgeRunnable)
        handler.postDelayed(hideBadgeRunnable, seconds * 1000L)
    }

    private fun syncWithDashIntelligence(entry: DecisionHistoryEntry) {
        val ctx = appContext ?: return
        if (!_state.value.toggles.dashIntelligenceSyncEnabled) return
        runCatching {
            val intent = Intent("com.dashintelligence.app.SYNC_DECISION").apply {
                setPackage("com.dashintelligence.app")
                putExtra("merchant", entry.merchantName)
                putExtra("payout", entry.payout ?: 0.0)
                putExtra("miles", entry.miles ?: 0.0)
                putExtra("minutes", entry.minutes ?: 0)
                putExtra("action", entry.actionLabel)
                putExtra("reason", entry.reason)
                putExtra("timestamp", entry.timestampMillis)
            }
            ctx.sendBroadcast(intent)
        }
    }

    private fun appendHistory(
        merchant: String,
        payout: Double?,
        miles: Double?,
        minutes: Int?,
        actionLabel: String,
        reason: String
    ) {
        val entry = DecisionHistoryEntry(
            id = UUID.randomUUID().toString(),
            merchantName = merchant,
            payout = payout,
            miles = miles,
            minutes = minutes,
            actionLabel = actionLabel,
            reason = reason,
            timestampMillis = System.currentTimeMillis()
        )
        _state.update { current ->
            val updated = (listOf(entry) + current.decisionHistory).take(250)
            appContext?.let { DashPilotStorage.saveHistory(it, updated) }
            current.copy(decisionHistory = updated)
        }
        syncWithDashIntelligence(entry)
    }

    fun clearHistory() {
        _state.update { current ->
            appContext?.let { DashPilotStorage.saveHistory(it, emptyList()) }
            current.copy(decisionHistory = emptyList())
        }
    }

    fun toggleSimulationControlsExpanded() {
        _state.update {
            it.copy(simulation = it.simulation.copy(controlsExpanded = !it.simulation.controlsExpanded))
        }
    }

    fun setSimulationScenario(scenario: SimulationScenario) {
        _state.update { it.copy(simulation = it.simulation.copy(scenario = scenario)) }
    }

    fun setSimulationWaitSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(1, 500)
        _state.update { it.copy(simulation = it.simulation.copy(waitBetweenOrdersSeconds = clamped)) }
    }

    fun toggleSimulationPauseStoreSwitch(checked: Boolean) {
        _state.update { it.copy(simulation = it.simulation.copy(pauseStoreSwitchChecked = checked)) }
    }

    fun simulateStorePickupScreen(customerName: String = "Anna M") {
        handler.removeCallbacks(stepRunnable)
        handler.removeCallbacks(countdownRunnable)
        val template = _state.value.activeProfile.storeArrivalMessageTemplate
        val previewMsg = StorePickupScreenDetector.buildEmotionalArrivalMessage(template, customerName)
        _state.update { current ->
            current.copy(
                lastScreenContext = ScreenContextType.STORE_PICKUP,
                simulation = current.simulation.copy(
                    isRunningLoop = false,
                    stage = SimulationStage.STORE_PICKUP_PREVIEW,
                    pickupCustomerName = customerName,
                    pickupDueTimeText = "Para llevar antes de 9:29 p.m.",
                    pickupItemsCountText = "5 artículos",
                    pickupHasVipTipNote = true,
                    resultTitle = "Chat listo para $customerName",
                    resultDetail = previewMsg,
                    countdownSeconds = 0
                )
            )
        }
    }

    fun sendSimulatedPickupChatMessage() {
        val sim = _state.value.simulation
        val msg = StorePickupScreenDetector.buildEmotionalArrivalMessage(
            _state.value.activeProfile.storeArrivalMessageTemplate,
            sim.pickupCustomerName
        )
        recordStoreArrivalMessageSent(sim.pickupCustomerName, msg)
        _state.update {
            it.copy(
                simulation = it.simulation.copy(
                    stage = SimulationStage.RESULT_BANNER,
                    resultIsAccepted = true,
                    resultTitle = "Mensaje enviado a ${sim.pickupCustomerName}",
                    resultDetail = msg
                )
            )
        }
    }

    fun startSimulationLoop() {
        handler.removeCallbacks(stepRunnable)
        handler.removeCallbacks(countdownRunnable)
        _state.update { it.copy(simulation = it.simulation.copy(isRunningLoop = true)) }
        triggerNextSimulatedOffer()
    }

    fun stopSimulationLoop() {
        handler.removeCallbacks(stepRunnable)
        handler.removeCallbacks(countdownRunnable)
        _state.update {
            it.copy(
                simulation = it.simulation.copy(
                    isRunningLoop = false,
                    stage = SimulationStage.IDLE,
                    countdownSeconds = 0
                )
            )
        }
    }

    fun triggerNextSimulatedOffer() {
        applyAutoScheduleIfEnabled()
        handler.removeCallbacks(stepRunnable)
        handler.removeCallbacks(countdownRunnable)
        val simNow = _state.value.simulation
        val offer = MockOrderSimulator.generateNextOffer(simulationSequenceIndex++, simNow.scenario)

        _state.update { current ->
            current.copy(
                lastScreenContext = ScreenContextType.INCOMING_OFFER,
                simulation = current.simulation.copy(
                    isRunningLoop = simNow.isRunningLoop,
                    stage = SimulationStage.OFFER_RINGING,
                    currentOffer = offer,
                    declineProjectionText = "",
                    pauseStoreSwitchChecked = false,
                    resultTitle = "",
                    resultDetail = "",
                    countdownSeconds = 0,
                    offerTimerSeconds = offer.remainingSeconds ?: 45,
                    simulatedOrdersCount = current.simulation.simulatedOrdersCount + 1
                )
            )
        }

        handler.postDelayed(stepRunnable, 1300L)
    }

    private fun blacklistedSet(): Set<String> {
        return _state.value.gateRecords.filter { it.isBlacklisted }.map { it.address }.toSet()
    }

    private fun stepSimulationAutomatically() {
        val current = _state.value
        val sim = current.simulation
        val offer = sim.currentOffer ?: return

        when (sim.stage) {
            SimulationStage.OFFER_RINGING -> {
                if (!current.simulationAutomationEnabled) {
                    showResultAndScheduleNext(
                        accepted = false,
                        title = "Automatización de Simulación Desactivada",
                        detail = "Activa 'Auto Simulación' para que auto-acepte o auto-rechace esta orden"
                    )
                    return
                }
                if (isGestureSafetyPaused()) {
                    showResultAndScheduleNext(
                        accepted = false,
                        title = "En pausa / Seguridad activa",
                        detail = "Piloto pausado o llamada/teclado/pantalla dividida activa"
                    )
                    return
                }

                val eval = FilterEngine.evaluateOffer(
                    offer = offer,
                    profile = current.activeProfile,
                    toggles = current.toggles,
                    blacklistedAddresses = blacklistedSet(),
                    historicalTipBoostByMerchant = current.historicalTipBoostByMerchant
                )
                if (eval.decision == DecisionAction.AUTO_ACCEPT) {
                    recordAccepted(eval.reason, offer)
                    val payStr = offer.totalPayout?.let { "$${"%.2f".format(it)}" } ?: ""
                    showResultAndScheduleNext(
                        accepted = true,
                        title = "Orden Auto-Aceptada",
                        detail = "${offer.merchantName} • $payStr • ${"%.1f".format(offer.totalMiles ?: 0.0)} mi • ${offer.estimatedMinutes ?: 0} min (${eval.reason})"
                    )
                } else {
                    val currAr = offer.simulatedCurrentAr ?: 34
                    val projAr = offer.simulatedProjectedAr ?: currAr
                    val projText = if (currAr == projAr) {
                        "No reduce el índice de aceptación\n$currAr%"
                    } else {
                        "Reduce el índice de aceptación\n$currAr% → $projAr%"
                    }
                    val shouldAutoPauseStore = current.toggles.autoPauseStoreOnConsecutiveDeclinesEnabled &&
                        lastConsecutiveMerchant.equals(offer.merchantName, ignoreCase = true) &&
                        consecutiveDeclinesCount >= (current.activeProfile.consecutiveDeclinesToPauseStore - 1).coerceAtLeast(1)

                    _state.update {
                        it.copy(
                            lastArCurrentPercent = currAr,
                            lastArProjectedPercent = projAr,
                            lastScreenContext = ScreenContextType.DECLINE_CONFIRMATION,
                            simulation = it.simulation.copy(
                                stage = SimulationStage.DECLINE_CONFIRM_MODAL,
                                declineProjectionText = projText,
                                pauseStoreSwitchChecked = shouldAutoPauseStore,
                                offerTimerSeconds = 35
                            )
                        )
                    }
                    handler.postDelayed(stepRunnable, 1200L)
                }
            }

            SimulationStage.DECLINE_CONFIRM_MODAL -> {
                confirmSimulatedDecline()
            }

            else -> Unit
        }
    }

    fun confirmSimulatedDecline() {
        handler.removeCallbacks(stepRunnable)
        val current = _state.value
        val offer = current.simulation.currentOffer ?: return
        val currAr = offer.simulatedCurrentAr ?: 34
        val projAr = offer.simulatedProjectedAr ?: currAr
        val projection = ArProjection(
            currentPercent = currAr,
            projectedAfterDeclinePercent = projAr,
            rawText = current.simulation.declineProjectionText
        )
        val evalOffer = FilterEngine.evaluateOffer(
            offer = offer,
            profile = current.activeProfile,
            toggles = current.toggles,
            blacklistedAddresses = blacklistedSet(),
            historicalTipBoostByMerchant = current.historicalTipBoostByMerchant
        )
        val arGate = FilterEngine.evaluateDeclineArGate(
            projection = projection,
            profile = current.activeProfile,
            originalReason = evalOffer.reason,
            toggles = current.toggles
        )

        if (arGate.decision == DecisionAction.AUTO_DECLINE_DOUBLE_TAP) {
            recordDeclined(arGate.reason, currAr, projAr, offer)
            showResultAndScheduleNext(
                accepted = false,
                title = "Doble Rechazo Completado",
                detail = "${offer.merchantName} • ${arGate.reason}"
            )
        } else {
            recordArProjection(currAr, projAr, arGate.reason)
            appendHistory(
                merchant = offer.merchantName,
                payout = offer.totalPayout,
                miles = offer.totalMiles,
                minutes = offer.estimatedMinutes,
                actionLabel = "PROTEGIDA AR",
                reason = arGate.reason
            )
            speak("Protección de aceptación activada")
            showResultAndScheduleNext(
                accepted = false,
                title = "Rechazo Frenado por Protección AR",
                detail = arGate.reason
            )
        }
    }

    private fun showResultAndScheduleNext(accepted: Boolean, title: String, detail: String) {
        val sim = _state.value.simulation
        val waitSec = sim.waitBetweenOrdersSeconds.coerceAtLeast(1)
        _state.update {
            it.copy(
                simulation = it.simulation.copy(
                    stage = if (sim.isRunningLoop) SimulationStage.WAITING_NEXT_10S else SimulationStage.RESULT_BANNER,
                    resultIsAccepted = accepted,
                    resultTitle = title,
                    resultDetail = detail,
                    countdownSeconds = if (sim.isRunningLoop) waitSec else 0
                )
            )
        }
        if (sim.isRunningLoop) {
            handler.removeCallbacks(countdownRunnable)
            handler.postDelayed(countdownRunnable, 1000L)
        }
    }

    fun setAutoPilotEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                autoPilotEnabled = enabled,
                isPausedByKillSwitch = !enabled,
                verdictState = if (enabled) BubbleVerdictState.IDLE_LISTENING else BubbleVerdictState.PAUSED_AMBER,
                lastStatusText = if (enabled) "Piloto automático activo" else "Piloto automático detenido"
            )
        }
    }

    fun toggleKillSwitchPause() {
        _state.update { current ->
            val nextPaused = !current.isPausedByKillSwitch
            current.copy(
                isPausedByKillSwitch = nextPaused,
                verdictState = if (nextPaused) BubbleVerdictState.PAUSED_AMBER else BubbleVerdictState.IDLE_LISTENING,
                lastStatusText = if (nextPaused) "Pausado desde burbuja" else "Reanudado desde burbuja"
            )
        }
        refreshWidgetsNow()
    }

    fun toggleRainNightMode() {
        val next = !_state.value.toggles.rainNightModeEnabled
        updateToggles(_state.value.toggles.copy(rainNightModeEnabled = next))
        speak(if (next) "Modo lluvia y noche activado" else "Modo lluvia y noche desactivado")
    }

    fun setBubbleVisible(visible: Boolean) {
        _state.update { it.copy(bubbleVisible = visible) }
    }

    fun setBubbleSizeDp(size: Int) {
        val clamped = size.coerceIn(44, 110)
        _state.update { it.copy(bubbleSizeDp = clamped) }
    }

    fun selectProfile(index: Int) {
        _state.update { current ->
            if (index !in current.profiles.indices) return@update current
            appContext?.let { DashPilotStorage.saveProfiles(it, current.profiles, index) }
            current.copy(
                activeProfileIndex = index,
                lastStatusText = "Perfil activo: ${current.profiles[index].name}"
            )
        }
    }

    fun updateActiveProfile(updated: FilterProfile) {
        _state.update { current ->
            val list = current.profiles.toMutableList()
            if (current.activeProfileIndex in list.indices) {
                list[current.activeProfileIndex] = updated
            }
            appContext?.let { DashPilotStorage.saveProfiles(it, list, current.activeProfileIndex) }
            current.copy(profiles = list)
        }
    }

    fun autocorrectActiveProfile() {
        val corrected = _state.value.activeProfile.autocorrectedToRecommended()
        updateActiveProfile(corrected)
        _state.update { it.copy(lastStatusText = "Parámetros autocorregidos a valores sugeridos") }
        speak("Parámetros ajustados automáticamente según la lógica recomendada")
    }

    fun recordAccepted(reason: String, offer: ParsedOffer? = null) {
        consecutiveDeclinesCount = 0
        lastConsecutiveMerchant = null
        val payoutVal = offer?.totalPayout ?: 0.0
        val priceText = offer?.totalPayout?.let { "$${"%.2f".format(it)}" } ?: "sin dato"
        val milesText = offer?.totalMiles?.let { "${"%.1f".format(it)} millas" } ?: "sin millas"
        val minsText = offer?.estimatedMinutes?.let { "$it minutos" } ?: "sin tiempo"
        val summary = "${offer?.merchantName ?: "Oferta"} • $priceText • ${offer?.totalMiles?.let { "${"%.1f".format(it)} mi" } ?: "--"} • ${offer?.estimatedMinutes ?: 0} min"

        _state.update { current ->
            val nextCount = current.acceptedCount + 1
            val updatedAr = ((current.lastArCurrentPercent ?: 34) + 1).coerceAtMost(100)
            val farmToggle = FilterEngine.shouldAutoEnableFarming(updatedAr, current.activeProfile, current.toggles)
            val nextToggles = if (farmToggle != null) current.toggles.copy(arFarmingModeEnabled = farmToggle) else current.toggles

            current.copy(
                acceptedCount = nextCount,
                dailyAutoAcceptedCount = current.dailyAutoAcceptedCount + 1,
                dailyAutoAcceptedEarnings = current.dailyAutoAcceptedEarnings + payoutVal,
                dashEarningsDollars = current.dashEarningsDollars + payoutVal,
                lastArCurrentPercent = updatedAr,
                toggles = nextToggles,
                verdictState = BubbleVerdictState.ACCEPTED_GREEN,
                lastStatusText = "Aceptada",
                lastDecisionReason = reason,
                lastOfferSummaryText = if (current.toggles.lastOfferSummaryEnabled) summary else "Resumen desactivado"
            )
        }
        appendHistory(
            merchant = offer?.merchantName ?: "DoorDash",
            payout = offer?.totalPayout,
            miles = offer?.totalMiles,
            minutes = offer?.estimatedMinutes,
            actionLabel = "ACEPTADA",
            reason = reason
        )
        triggerRightBadge("Aceptada", accepted = true)
        speak("Aceptada, precio $priceText, $milesText, $minsText")
        refreshWidgetsNow()
    }

    fun recordDeclined(reason: String, currentAr: Int?, projectedAr: Int?, offer: ParsedOffer? = null) {
        val mName = offer?.merchantName ?: "DoorDash"
        if (lastConsecutiveMerchant.equals(mName, ignoreCase = true)) {
            consecutiveDeclinesCount += 1
        } else {
            lastConsecutiveMerchant = mName
            consecutiveDeclinesCount = 1
        }

        val payoutVal = offer?.totalPayout ?: 0.0
        val priceText = offer?.totalPayout?.let { "$${"%.2f".format(it)}" } ?: "precio"
        val milesText = offer?.totalMiles?.let { "${"%.1f".format(it)} millas" } ?: "millas"
        val summary = "$mName • $priceText • ${offer?.totalMiles?.let { "${"%.1f".format(it)} mi" } ?: "--"} • ${offer?.estimatedMinutes ?: 0} min"

        _state.update { current ->
            val nextDeclined = current.declinedCount + 1
            val resolvedCurrAr = projectedAr ?: currentAr ?: current.lastArCurrentPercent ?: 34
            val farmToggle = FilterEngine.shouldAutoEnableFarming(resolvedCurrAr, current.activeProfile, current.toggles)
            val nextToggles = if (farmToggle != null) current.toggles.copy(arFarmingModeEnabled = farmToggle) else current.toggles

            current.copy(
                declinedCount = nextDeclined,
                dailyDeclinedCount = current.dailyDeclinedCount + 1,
                dailyDeclinedMissedPayout = current.dailyDeclinedMissedPayout + payoutVal,
                lastArCurrentPercent = resolvedCurrAr,
                lastArProjectedPercent = projectedAr ?: current.lastArProjectedPercent,
                toggles = nextToggles,
                verdictState = BubbleVerdictState.DECLINED_RED,
                lastStatusText = "Rechazada",
                lastDecisionReason = reason,
                lastOfferSummaryText = if (current.toggles.lastOfferSummaryEnabled) summary else "Resumen desactivado"
            )
        }
        appendHistory(
            merchant = mName,
            payout = offer?.totalPayout,
            miles = offer?.totalMiles,
            minutes = offer?.estimatedMinutes,
            actionLabel = "RECHAZADA",
            reason = reason
        )
        triggerRightBadge("Rechazada", accepted = false)
        speak("Rechazada por precio y millas ($priceText, $milesText)")
    }

    fun recordArProjection(currentAr: Int?, projectedAr: Int?, reason: String) {
        _state.update { current ->
            current.copy(
                lastArCurrentPercent = currentAr ?: current.lastArCurrentPercent,
                lastArProjectedPercent = projectedAr ?: current.lastArProjectedPercent,
                verdictState = BubbleVerdictState.PAUSED_AMBER,
                lastStatusText = "AR LEÍDO DE DOORDASH",
                lastDecisionReason = reason
            )
        }
    }

    fun recordStoreArrivalMessageSent(customerName: String, message: String) {
        _state.update { current ->
            val summary = "Chat enviado a $customerName (Llegada a tienda)"
            current.copy(
                verdictState = BubbleVerdictState.ACCEPTED_GREEN,
                lastStatusText = "Mensaje enviado a $customerName",
                lastDecisionReason = "Llegué a tienda • Solicitud de calificación enviada",
                lastOfferSummaryText = if (current.toggles.lastOfferSummaryEnabled) summary else current.lastOfferSummaryText
            )
        }
        appendHistory(
            merchant = "Chat Cliente: $customerName",
            payout = null,
            miles = null,
            minutes = null,
            actionLabel = "CHAT ENVIADO",
            reason = message.take(90)
        )
        triggerRightBadge("Chat Enviado", accepted = true)
        speak("Mensaje enviado a $customerName avisando que llegaste a la tienda")
    }

    fun recordOnTheWayMessageSent(customerName: String, message: String) {
        _state.update { current ->
            current.copy(
                verdictState = BubbleVerdictState.ACCEPTED_GREEN,
                lastStatusText = "En camino avisado a $customerName",
                lastDecisionReason = "Segundo mensaje en ruta enviado"
            )
        }
        appendHistory(
            merchant = "En Camino: $customerName",
            payout = null,
            miles = null,
            minutes = null,
            actionLabel = "EN CAMINO",
            reason = message.take(90)
        )
        speak("Mensaje en camino enviado a $customerName")
    }

    fun saveExtractedDeliveryIntel(intel: ExtractedDeliveryIntel) {
        if (!_state.value.toggles.autoGateCaptureEnabled) return
        if (intel.fullAddress.isNullOrBlank() && intel.gateCodes.isEmpty() && intel.deliveryNotes.isNullOrBlank()) {
            return
        }
        val addressLabel = intel.fullAddress ?: "Dirección en nota"
        val primaryCode = intel.gateCodes.firstOrNull() ?: "Sin código"
        val notesLabel = intel.deliveryNotes ?: ""

        _state.update { current ->
            val existingIndex = current.gateRecords.indexOfFirst {
                it.address.equals(addressLabel, ignoreCase = true)
            }
            val updatedList = current.gateRecords.toMutableList()
            if (existingIndex >= 0) {
                val prev = updatedList[existingIndex]
                val mergedCode = if (primaryCode != "Sin código") primaryCode else prev.gateCode
                updatedList[existingIndex] = prev.copy(
                    gateCode = mergedCode,
                    notes = notesLabel.ifBlank { prev.notes },
                    timestampMillis = System.currentTimeMillis()
                )
            } else if (intel.gateCodes.isNotEmpty() || intel.apartmentOrUnit != null) {
                updatedList.add(
                    0,
                    GateRecord(
                        id = UUID.randomUUID().toString(),
                        address = addressLabel,
                        gateCode = primaryCode,
                        notes = notesLabel,
                        timestampMillis = System.currentTimeMillis()
                    )
                )
            }

            appContext?.let { ctx ->
                DashPilotStorage.saveGateRecords(ctx, updatedList)
                if (primaryCode != "Sin código" && primaryCode != "N/A" && current.toggles.oneTapGateCopyEnabled) {
                    copyGateCodeToClipboard(ctx, primaryCode)
                }
            }

            if (current.toggles.mazeComplexAlertEnabled && intel.isApartmentOrMazeBuilding && lastMazeSpokenAddress != addressLabel) {
                lastMazeSpokenAddress = addressLabel
                val codeInfo = if (primaryCode != "Sin código") "código $primaryCode" else "revisa notas"
                speak("Complejo o edificio detectado, $codeInfo")
            }

            current.copy(
                latestIntel = intel,
                gateRecords = updatedList,
                verdictState = if (intel.gateCodes.isNotEmpty()) BubbleVerdictState.GATE_ALERT else current.verdictState,
                lastStatusText = if (intel.gateCodes.isNotEmpty()) "Portón guardado: $primaryCode" else "Dirección extraída"
            )
        }
    }

    fun addManualGateRecord(
        address: String,
        code: String,
        notes: String,
        lat: Double? = null,
        lng: Double? = null,
        isBlacklisted: Boolean = false
    ) {
        if (address.isBlank() && code.isBlank()) return
        _state.update { current ->
            val newRecord = GateRecord(
                id = UUID.randomUUID().toString(),
                address = address.trim().ifBlank { "Sin dirección" },
                gateCode = code.trim().ifBlank { "N/A" },
                notes = notes.trim(),
                latitude = lat,
                longitude = lng,
                isBlacklisted = isBlacklisted,
                timestampMillis = System.currentTimeMillis()
            )
            val updated = listOf(newRecord) + current.gateRecords
            appContext?.let { DashPilotStorage.saveGateRecords(it, updated) }
            current.copy(gateRecords = updated)
        }
    }

    fun toggleGateBlacklist(id: String) {
        _state.update { current ->
            val updated = current.gateRecords.map {
                if (it.id == id) it.copy(isBlacklisted = !it.isBlacklisted) else it
            }
            appContext?.let { DashPilotStorage.saveGateRecords(it, updated) }
            current.copy(gateRecords = updated)
        }
    }

    fun copyTextToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        _state.update {
            it.copy(lastStatusText = "Copiado: $text")
        }
    }

    fun copyGateCodeToClipboard(context: Context, code: String) {
        if (!_state.value.toggles.oneTapGateCopyEnabled) return
        copyTextToClipboard(context, "DashPilotGateCode", code)
    }

    fun toggleBubbleQuickTextsExpanded() {
        _state.update { it.copy(bubbleQuickTextsExpanded = !it.bubbleQuickTextsExpanded) }
    }

    fun triggerManualQuickTextCopyAndAutoPaste(context: Context, rawTemplate: String) {
        val name = _state.value.simulation.pickupCustomerName.ifBlank { "cliente" }
        val resolved = StorePickupScreenDetector.buildEmotionalArrivalMessage(rawTemplate, name)
        copyTextToClipboard(context, "DashPilotQuickText", resolved)
        _state.update {
            it.copy(
                pendingManualQuickPasteText = resolved,
                bubbleQuickTextsExpanded = false,
                lastStatusText = "Texto copiado y listo para pegar en chat"
            )
        }
        speak("Texto rápido copiado")
    }

    fun consumePendingManualQuickPasteText(): String? {
        val text = _state.value.pendingManualQuickPasteText ?: return null
        _state.update { it.copy(pendingManualQuickPasteText = null) }
        return text
    }

    fun setSimulationAutomationEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                simulationAutomationEnabled = enabled,
                lastStatusText = if (enabled) "Automatización de simulación ACTIVADA" else "Automatización de simulación DESACTIVADA"
            )
        }
        refreshWidgetsNow()
    }

    fun refreshWidgetsNow() {
        val ctx = appContext ?: return
        if (_state.value.theme.widgetAutoRefreshEnabled) {
            DashPilotAcceptedWidgetProvider.triggerGlobalUpdate(ctx)
        }
    }
}

enum class DashPhase {
    F1_OFFER,
    F2_ROUTE_TO_STORE,
    F3_ARRIVE_STORE,
    F4_PICKUP_CHAT_COUNTDOWN,
    F5_CONFIRM_PICKUP,
    F6_ROUTE_TO_CUSTOMER,
    F7_DELIVER_CUSTOMER
}

data class PhaseCommandState(
    val phase: DashPhase = DashPhase.F1_OFFER,
    val customerName: String = "Sin detectar",
    val storeName: String = "",
    val directionsBlockedInCurrentWindow: Boolean = false,
    val lastWindowSignature: String = "",
    val stage1AutoMessageSent: Boolean = false,
    val countdownProgress: Float = 0f
)

private fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "ingresa", "la orden incluye",
        "bebida", "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso",
        "buscando ofertas", "alcohol, edad 21+"
    )

    fun isValidCandidate(s: String): Boolean {
        val t = s.trim().replace(Regex("\\s+"), " ")
        if (t.length < 2 || t.length > 40) return false
        val low = t.lowercase()
        if (
            low in blocked ||
            low.startsWith("cliente plano") ||
            low.startsWith("cliente no detectado") ||
            low.endsWith(" artículos") ||
            low.endsWith(" artículo")
        ) return false
        if (t.contains("$") || t.any { it.isDigit() }) return false
        return t.any { it.isLetter() }
    }

    val combined = listOfNotNull(rawName, fallbackText).joinToString("\n")
    val patterns = listOf(
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[\r\n]+\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:cliente|customer)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})""")
    )

    for (rx in patterns) {
        val m = rx.find(combined)
        if (m != null) {
            val found = m.groupValues[1].trim()
            if (isValidCandidate(found)) return found
        }
    }

    val direct = rawName?.trim().orEmpty()
    if (isValidCandidate(direct)) return direct

    return "Sin detectar"
}

private fun detectDoorDashPhase(screenText: String): DashPhase {
    val low = screenText.lowercase()
    return when {
        low.contains("completar entrega") || low.contains("llegué al destinatario") || low.contains("entregar a ") -> DashPhase.F7_DELIVER_CUSTOMER
        low.contains("confirmar para llevar") || low.contains("confirmar retiro") || low.contains("verificar artículos") -> DashPhase.F5_CONFIRM_PICKUP
        low.contains("orden para") || low.contains("order for") || low.contains("comenzar retiro") -> DashPhase.F4_PICKUP_CHAT_COUNTDOWN
        low.contains("llegué a la tienda") || low.contains("arrived at store") -> DashPhase.F3_ARRIVE_STORE
        low.contains("indicaciones") || low.contains("directions") || low.contains("comenzar ruta") -> DashPhase.F2_ROUTE_TO_STORE
        else -> DashPhase.F1_OFFER
    }
}

private fun isChatIconOrLabel(descOrText: String): Boolean {
    val low = descOrText.lowercase().trim()
    return low.contains("chat") ||
        low.contains("mensaje") ||
        low.contains("message") ||
        low.contains("text") ||
        low.contains("burbuja")
}

private fun shouldBlockDirectionsAfterExit(
    currentWindowSig: String,
    lastWindowSig: String,
    exitedDirectionsInWindow: Boolean
): Boolean {
    return exitedDirectionsInWindow && currentWindowSig.isNotBlank() && currentWindowSig == lastWindowSig
}

