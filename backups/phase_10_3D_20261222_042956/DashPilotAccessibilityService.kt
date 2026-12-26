package com.dashpilotauto.app.service

import com.dashpilotauto.app.engine.AutoMessageProStage as ProStage
import com.dashpilotauto.app.engine.MessageDispatchEvidence as ProEvidence
import com.dashpilotauto.app.engine.MessageDispatchGuard as ProGuard
import com.dashpilotauto.app.engine.DispatchTransactionKey as ProKey
import com.dashpilotauto.app.engine.DispatchTransactionStatus as ProStatus
import com.dashpilotauto.app.data.AutoMessageProSettings as ProSettings


import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path as AndroidPath
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.data.AccessCodeDetector
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DynamicMessageResolver
import com.dashpilotauto.app.data.MessageStage
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import com.dashpilotauto.app.voice.VoiceCommandEngine
import java.util.Locale

var lastIndicacionesClick = 0L

class DashPilotAccessibilityService : AccessibilityService() {

    private data class PendingOfferEval(
        val fingerprint: String,
        val merchant: String,
        val address: String,
        val isAptOrBuilding: Boolean,
        val payout: Double,
        val miles: Double,
        val minutes: Int,
        val shouldAccept: Boolean,
        val reason: String
    )

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var isActionLocked = false
    @Volatile private var pendingEval: PendingOfferEval? = null
    @Volatile private var awaitingStoreRouteAfterAccept = false
    @Volatile private var awaitingDeliveryRouteAfterPickup = false
    @Volatile private var lastConfirmedRejectMs: Long = 0L
    @Volatile private var lastStoreRouteClickMs: Long = 0L
    @Volatile private var lastPickupRouteClickMs: Long = 0L
    @Volatile private var lastManualScanSeen: Long = 0L
    @Volatile private var lastSeenPackage: String = ""
    @Volatile private var lastManualTouchSeenMs: Long = 0L

    @Volatile private var sentArriveStoreMsg = false
    @Volatile private var sentAfterConfirmMsg = false
    @Volatile private var sentBeforeDeliveryMsg = false
    @Volatile private var lastMessageDispatchMs: Long = 0L
    @Volatile private var currentOrderSessionKey: String = ""
    @Volatile private var sentStagesForOrder: MutableSet<String> = mutableSetOf()
    @Volatile private var lastSentStageName: String = "NINGUNA"
    @Volatile private var currentDeliveryStageName: String = "ESPERA"
    @Volatile private var storeArrivalStartedMs: Long = 0L
    @Volatile private var sentStoreWaitAlertForSession: Boolean = false
    @Volatile private var lastDoorDashForegroundMs: Long = 0L
    @Volatile private var lastSpecialAlertSignature: String = ""
    @Volatile private var autoClickedDirectionsForOrder: Boolean = false
    @Volatile private var lastDirectionsClickMs: Long = 0L
    @Volatile private var queuedStageToSend: MessageStage? = null
    @Volatile private var lastDetectedArPercent: Int? = null
    @Volatile private var lastDetectedArMs: Long = 0L

    // Control estricto de una sola lectura por oferta antes del autoclick
    @Volatile private var speechHoldUntilMs: Long = 0L
    @Volatile private var speechHoldOfferKey: String = ""
    @Volatile private var voiceReadStartedFingerprint: String = ""
    @Volatile private var voiceReadCompletedFingerprint: String = ""
    @Volatile private var pendingDecisionFingerprint: String = ""

    private fun isVoiceOrChatBusy(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val voiceListening = runCatching { VoiceCommandEngine.isListening.value }.getOrDefault(false)
        val recentChatDispatch = (nowElapsedMs - lastMessageDispatchMs) < 1200L
        return voiceListening || recentChatDispatch || DashPilotVoiceCopilot.isSpeaking
    }

    private fun estimateSpeechHoldMs(text: String): Long {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
        return (words * 320L + 900L).coerceIn(2200L, 6000L)
    }

    private fun scheduleVoiceFollowUpScan(delayMs: Long = 250L) {
        handler.removeCallbacks(scanRunnable)
        handler.postDelayed(scanRunnable, delayMs.coerceIn(100L, 1200L))
    }

    private fun shouldWaitForOfferVoiceRead(
        fingerprint: String,
        merchant: String,
        payout: Double,
        miles: Double,
        minutes: Int,
        dpm: Double
    ): Boolean {
        val voiceEnabled = AppPrefs.isAutoReadVoiceEnabled(applicationContext) &&
                !AppPrefs.bubbleSilentAllFlow.value
        if (!voiceEnabled) {
            speechHoldUntilMs = 0L
            speechHoldOfferKey = ""
            voiceReadStartedFingerprint = ""
            voiceReadCompletedFingerprint = ""
            return false
        }

        if (voiceReadCompletedFingerprint == fingerprint && !DashPilotVoiceCopilot.isSpeaking) {
            return false
        }

        val now = SystemClock.elapsedRealtime()

        if (voiceReadStartedFingerprint == fingerprint) {
            if (DashPilotVoiceCopilot.isSpeaking) {
                return true
            }
            if (now >= speechHoldUntilMs) {
                voiceReadCompletedFingerprint = fingerprint
                speechHoldUntilMs = 0L
                return false
            }
            return true
        }

        val storeLbl = merchant.ifBlank { AppPrefs.activeStoreName.value.ifBlank { "comercio" } }
        val speechText = if (dpm > 0.0) {
            String.format(
                Locale("es", "US"),
                "Oferta de %.2f dólares, %.1f millas, %d minutos, %.2f por milla en %s.",
                payout, miles, minutes, dpm, storeLbl
            )
        } else {
            String.format(
                Locale("es", "US"),
                "Oferta de %.2f dólares, %.1f millas, %d minutos en %s.",
                payout, miles, minutes, storeLbl
            )
        }

        val holdMs = estimateSpeechHoldMs(speechText)
        voiceReadStartedFingerprint = fingerprint
        speechHoldOfferKey = fingerprint
        speechHoldUntilMs = now + holdMs
        DashPilotVoiceCopilot.speak(applicationContext, speechText, force = true) {
            if (voiceReadStartedFingerprint == fingerprint) {
                voiceReadCompletedFingerprint = fingerprint
                speechHoldUntilMs = 0L
                scheduleVoiceFollowUpScan(120L)
            }
        }
        scheduleVoiceFollowUpScan(holdMs + 200L)
        return true
    }

    private fun resetVoiceReadState() {
        speechHoldUntilMs = 0L
        speechHoldOfferKey = ""
        voiceReadStartedFingerprint = ""
        voiceReadCompletedFingerprint = ""
        pendingDecisionFingerprint = ""
        DashPilotVoiceCopilot.stopSpeaking()
    }

    private val scanRunnable = object : Runnable {
        override fun run() {
            val manualTrigger = AppPrefs.manualScanTrigger.value
            if (manualTrigger != lastManualScanSeen) {
                lastManualScanSeen = manualTrigger
                AutoAcceptRejectOptimizer.resetOfferCycle()
                resetVoiceReadState()
            }
            val now = SystemClock.elapsedRealtime()
            if (!isActionLocked && !isVoiceOrChatBusy(now) && (now - lastManualTouchSeenMs) > 350L) {
                try {
                    evaluateScreen(rootInActiveWindow)
                } catch (_: Exception) {}
            }
            val nextInterval = DashPilotAdvancedStore.getRecommendedScanIntervalMs(applicationContext, 850L)
            handler.postDelayed(this, nextInterval)
        }
    }

    private fun bindVoiceControllerCallbacks() {
        VoiceCommandController.hasActiveOfferDetected = pendingEval != null
        VoiceCommandController.onAcceptOffer = {
            handler.post { executeSafeManualDecision(rootInActiveWindow, "ACCEPT") }
        }
        VoiceCommandController.onRejectOffer = {
            handler.post { executeSafeManualDecision(rootInActiveWindow, "REJECT") }
        }
        VoiceCommandController.onSendArrivalMessage = {
            handler.post {
                val rootNow = rootInActiveWindow
                val pkgNow = rootNow?.packageName?.toString().orEmpty()
                val msg = defaultMessageForStage(MessageStage.ARRIVE_STORE)
                if (rootNow != null && pkgNow.isNotBlank()) {
                    pasteAndSendInDoorDashChat(rootNow, msg, "VOICE_ARRIVAL")
                } else {
                    AppPrefs.queueBubbleManualMessage(AppPrefs.formatMessageForCurrentContext(applicationContext, msg))
                }
            }
        }
        VoiceCommandController.onPauseAutoclick = { handler.post { AppPrefs.setBotPaused(applicationContext, true) } }
        VoiceCommandController.onResumeAutoclick = { handler.post { AppPrefs.setBotPaused(applicationContext, false) } }
        VoiceCommandController.onScanScreen = {
            handler.post {
                AppPrefs.requestImmediateScan()
                evaluateScreen(rootInActiveWindow)
            }
        }
    }

    private fun clearVoiceControllerCallbacks() {
        VoiceCommandController.hasActiveOfferDetected = false
        VoiceCommandController.onAcceptOffer = null
        VoiceCommandController.onRejectOffer = null
        VoiceCommandController.onSendArrivalMessage = null
        VoiceCommandController.onPauseAutoclick = null
        VoiceCommandController.onResumeAutoclick = null
        VoiceCommandController.onScanScreen = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()

        lastSmartChatProbeMs = 0L
        lastSmartChatSignature = ""
        if (packageName == "com.dashpilotauto.app.lab") {
            android.util.Log.i("DashPilotChatPRO", "LAB_10_3_1 VERIFIED_STORE_WAIT_READY")
        }


        com.dashpilotauto.app.data
            .SmartChatProRuntime.clear()

        com.dashpilotauto.app.data
            .RouteTelemetryProRuntime.clear()



        android.util.Log.i(
            "DashPilotChatPRO",
            "SERVICE_CONNECTED"
        )
        AppPrefs.init(applicationContext)
        DashPilotVoiceCopilot.init(applicationContext)
        AppPrefs.setBubbleTouchPassthrough(false)
        bindVoiceControllerCallbacks()
        com.dashpilotauto.app.data
            .DashPilotHealthRuntime
            .setAccessibilityConnected(true)

        handler.post(scanRunnable)
    }

    override fun onUnbind(intent: Intent?): Boolean {

        com.dashpilotauto.app.data
            .DashPilotHealthRuntime
            .setAccessibilityConnected(false)

        handler.removeCallbacks(scanRunnable)
        handler.removeCallbacksAndMessages(null)
        AppPrefs.setBubbleTouchPassthrough(false)
        isActionLocked = false
        pendingEval = null
        awaitingStoreRouteAfterAccept = false
        resetVoiceReadState()
        clearVoiceControllerCallbacks()
        return super.onUnbind(intent)
    }

    private fun executeSafeManualDecision(root: AccessibilityNodeInfo?, action: String): Boolean {
        val activeRoot = root ?: rootInActiveWindow ?: return false
        val activePkg = activeRoot.packageName?.toString().orEmpty()
        if (activePkg.isBlank()) return false
        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, activePkg, packageName)) return false
        return when (action) {
            "ACCEPT" -> {
                isActionLocked = true
                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickAcceptButton(activeRoot, this@DashPilotAccessibilityService)
                }
                awaitingStoreRouteAfterAccept = true
                handler.postDelayed({ isActionLocked = false }, 550L)
                true
            }
            "REJECT" -> {
                isActionLocked = true
                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickRejectStepOne(activeRoot, this@DashPilotAccessibilityService)
                }
                handler.postDelayed({ isActionLocked = false }, 550L)
                true
            }
            else -> false
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            lastManualTouchSeenMs = SystemClock.elapsedRealtime()
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            lastManualTouchSeenMs = SystemClock.elapsedRealtime()
            val txt = event.source?.text?.toString()?.lowercase().orEmpty()
            val desc = event.source?.contentDescription?.toString()?.lowercase().orEmpty()
            val raw = event.text?.joinToString(" ")?.lowercase().orEmpty()
            val combinedClick = "$txt $desc $raw"
            if (combinedClick.contains("aceptar") || combinedClick.contains("accept")) {
                awaitingStoreRouteAfterAccept = true
                awaitingDeliveryRouteAfterPickup = false
                sentArriveStoreMsg = false
                sentAfterConfirmMsg = false
                sentBeforeDeliveryMsg = false
            }
            if (combinedClick.contains("confirmar recogida") ||
                combinedClick.contains("confirm pickup") ||
                combinedClick.contains("recoger pedido") ||
                combinedClick.contains("desliza para recoger")
            ) {
                awaitingDeliveryRouteAfterPickup = true
            }
        }

        val now = SystemClock.elapsedRealtime()
        if (!isActionLocked && !isVoiceOrChatBusy(now) && (now - lastManualTouchSeenMs) > 250L) {
            try {
                evaluateScreen(rootInActiveWindow)
            } catch (_: Exception) {}
        }
    }

    override fun onDestroy() {

        com.dashpilotauto.app.data
            .DashPilotHealthRuntime
            .setAccessibilityConnected(false)

        super.onDestroy()
    }

    override fun onInterrupt() {
        AppPrefs.setBubbleTouchPassthrough(false)
    }

    private fun runGestureWithoutBubbleCollision(action: () -> Boolean): Boolean {
        AppPrefs.setBubbleTouchPassthrough(true)
        val result = try { action() } catch (_: Exception) { false }
        handler.postDelayed({ AppPrefs.setBubbleTouchPassthrough(false) }, 300L)
        return result
    }

    private fun dismissPopupsIfEnabled(root: AccessibilityNodeInfo): Boolean {
        if (!AppPrefs.isDismissPopupsEnabled(applicationContext)) return false
        val labels = listOf("ahora no", "no gracias", "descartar", "not now")
        val node = AutoAcceptRejectOptimizer.findNodeByLabels(root, labels) ?: return false
        return runGestureWithoutBubbleCollision { AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node) }
    }

    private fun collectTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val list = ArrayList<String>(96)
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            try {
                node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
                node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            } catch (_: Exception) {}
        }
        return list
    }

    private fun extractAcceptanceRatePercent(texts: List<String>): Int? {
        val keywords = listOf(
            "aceptación", "aceptacion", "acceptance", "tasa de aceptación",
            "índice de aceptación", "indice de aceptacion", "ar"
        )
        val inlineRegex = Regex(
            """(?:tasa de aceptaci[oó]n|[ií]ndice de aceptaci[oó]n|acceptance rate|\bar\b)[^\d]{0,20}(\d{1,3})\s*%""",
            RegexOption.IGNORE_CASE
        )
        val pctRegex = Regex("""\b(\d{1,3})\s*%""")

        for (i in texts.indices) {
            val line = texts[i].trim()
            if (line.isBlank()) continue
            inlineRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { pct ->
                if (pct in 0..100) return pct
            }
            val low = line.lowercase(Locale.ROOT)
            if (keywords.any { kw -> if (kw == "ar") Regex("""\bar\b""").containsMatchIn(low) else low.contains(kw) }) {
                pctRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { pct ->
                    if (pct in 0..100) return pct
                }
                for (offset in 1..3) {
                    val neighbor = texts.getOrNull(i + offset)?.trim().orEmpty()
                    val pct = pctRegex.find(neighbor)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (pct != null && pct in 0..100) return pct
                }
            }
        }
        return null
    }

    private fun syncDetectedArPercent(texts: List<String>): Int? {
        val detected = extractAcceptanceRatePercent(texts)
        if (detected != null) {
            lastDetectedArPercent = detected
            lastDetectedArMs = SystemClock.elapsedRealtime()
            runCatching { DashPilotAdvancedStore.setCurrentArPercent(applicationContext, detected) }
            return detected
        }
        val now = SystemClock.elapsedRealtime()
        return if (lastDetectedArPercent != null && (now - lastDetectedArMs) < 120_000L) {
            lastDetectedArPercent
        } else {
            null
        }
    }

    private fun extractOfferPayout(texts: List<String>): Double? {
        val candidateLines = texts.filterNot { line ->
            line.contains("este dash", ignoreCase = true) ||
                    line.contains("ganancias garantizadas", ignoreCase = true) ||
                    line.contains("propina", ignoreCase = true)
        }
        for (line in candidateLines) {
            val value = Regex("\\$\\s*(\\d+(?:\\.\\d{1,2})?)").find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (value != null && value > 0.0 && value < 500.0) return value
        }
        return null
    }

    private fun extractStopsCount(joined: String): Int {
        val stopsMatch = Regex("(\\d+)\\s*(paradas|stops|pedidos|orders|entregas|pickups)", RegexOption.IGNORE_CASE).find(joined)
        val explicitStops = stopsMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (explicitStops != null && explicitStops >= 2) return explicitStops
        val plusMatches = Regex("\\+\\s*(\\d+)?\\s*(parada|stop|pedido|order|entrega)?", RegexOption.IGNORE_CASE).findAll(joined).count()
        val hasPlusToken = joined.contains(" + ") || joined.endsWith("+") || joined.contains("orden doble", true) || joined.contains("double order", true)
        return when {
            explicitStops != null -> explicitStops.coerceAtLeast(1)
            plusMatches >= 2 -> 3
            plusMatches == 1 || hasPlusToken -> 2
            else -> 1
        }
    }

    private fun isAptOrBuilding(joined: String): Boolean =
        listOf("apt", "suite", "edificio", "apartamento", "bldg", "unit").any { joined.contains(it, ignoreCase = true) }

    private fun extractMerchantAndAddress(texts: List<String>): Pair<String, String> {
        val ignoredExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "rechazar oferta",
            "confirmar rechazo", "decline offer", "pedido estándar", "incl. propinas",
            "punto de entrega al cliente", "¡nueva entrega!", "nueva entrega!",
            "buscando ofertas...", "buscando ofertas.", "buscando pedidos...", "volver",
            "ver detalles de la oferta", "pausar ofertas de esta tienda",
            "direcciones", "directions", "indicaciones", "continuar",
            "llamar", "mensaje", "déjalo en la puerta", "recoger desde", "entrega para",
            "inicio", "filtros", "mensajes", "historial", "usuarios", "burbuja", "temas", "simulador"
        )
        val filtered = texts.filter { t ->
            val low = t.lowercase()
            low !in ignoredExact &&
                    !low.matches(Regex("^\\+?\\$?\\s*\\d+(\\.\\d+)?$")) &&
                    !low.matches(Regex("^\\d+(\\.\\d+)?\\s*(mi|miles|millas)$", RegexOption.IGNORE_CASE)) &&
                    !low.matches(Regex("^\\d+\\s*(min|minutos|minutes)$", RegexOption.IGNORE_CASE)) &&
                    !low.matches(Regex("^0:\\d{2}$")) &&
                    !low.startsWith("antes de las") &&
                    !low.startsWith("para llevar antes") &&
                    !low.contains("recogida estimada", true) &&
                    !low.contains("paradas", true) &&
                    !low.contains("tasa de aceptación", true) &&
                    !low.contains("índice de aceptación", true) &&
                    !low.contains("¿confirmas", true) &&
                    !low.contains("reduce el índice", true) &&
                    !low.contains("pago elevado", true) &&
                    !low.contains("dashpilotauto", true) &&
                    !low.contains("abrir configuración", true) &&
                    !low.contains("lecturas guardadas", true) &&
                    !low.contains("ganancias garantizadas", true) &&
                    !low.contains("este dash", true)
        }
        val addressCandidate = filtered.firstOrNull { line ->
            Regex("\\b\\d{2,6}\\s+[A-Za-z0-9\\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        } ?: ""
        val merchantCandidate = filtered.firstOrNull { line ->
            line != addressCandidate &&
                    line.length in 2..48 &&
                    !line.startsWith("Apt", ignoreCase = true) &&
                    !line.startsWith("Nombre del edificio", ignoreCase = true) &&
                    !line.startsWith("DP", ignoreCase = true) &&
                    !line.startsWith("ANTES", ignoreCase = true) &&
                    !line.startsWith("DESPUES", ignoreCase = true)
        } ?: ""
        return merchantCandidate to addressCandidate
    }

    private fun extractCustomerInfoFromDelivery(texts: List<String>, fallbackAddress: String): Triple<String, String, String>? {
        val entregaIdx = texts.indexOfFirst { it.equals("entrega para", ignoreCase = true) || it.startsWith("entrega para", ignoreCase = true) }
        var customerName = ""
        if (entregaIdx >= 0) {
            val inline = texts[entregaIdx].replace(Regex("^(entrega para|entregar a|deliver to)[:\\s-]*", RegexOption.IGNORE_CASE), "").trim()
            if (inline.length >= 2 && !inline.equals("cliente", ignoreCase = true)) {
                customerName = inline
            } else {
                for (offset in 1..4) {
                    val candidate = texts.getOrNull(entregaIdx + offset)?.trim().orEmpty()
                    if (candidate.length in 2..42 &&
                        !candidate.equals("cliente", ignoreCase = true) &&
                        !candidate.equals("indicaciones", ignoreCase = true) &&
                        !candidate.equals("llamar", ignoreCase = true) &&
                        !candidate.equals("mensaje", ignoreCase = true) &&
                        !candidate.startsWith("$")
                    ) {
                        customerName = candidate
                        break
                    }
                }
            }
        }
        if (customerName.isBlank()) return null

        val addressLines = texts.filter { line ->
            Regex("\\b\\d{2,6}\\s+[A-Za-z0-9\\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        }
        val detailLines = texts.filter { line ->
            listOf("apt", "suite", "edificio", "apartamento", "bldg", "unit", "código", "codigo", "gate", "pin", "acceso", "#")
                .any { line.contains(it, ignoreCase = true) }
        }
        val baseAddr = (addressLines.firstOrNull() ?: fallbackAddress).ifBlank { "Dirección pendiente" }
        val extraDetail = detailLines.firstOrNull { !baseAddr.contains(it, ignoreCase = true) && it != customerName && it.length < 45 }
        val fullCustomerAddr = if (!extraDetail.isNullOrBlank()) "$baseAddr • $extraDetail" else baseAddr
        val dwellingHint = (detailLines + addressLines).joinToString(" | ")
        return Triple(customerName, fullCustomerAddr, dwellingHint)
    }

    private fun clickSendButtonIfPresent(rootNode: AccessibilityNodeInfo?): Boolean {
        if (rootNode == null) return false
        if (packageName == "com.dashpilotauto.app.lab") {
            return labClick(rootNode, "send_message")
        }
        val sendBtn = AutoAcceptRejectOptimizer.findNodeByLabels(
            rootNode,
            listOf("enviar", "send", "enviar mensaje", "send message", "enviar chat", "send chat")
        ) ?: return false
        return runGestureWithoutBubbleCollision { clickNodeOrCenterBounds(sendBtn) }
    }

    private fun writeTextToEditNode(editNode: AccessibilityNodeInfo, messageText: String): Boolean {
        return try {
            editNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, messageText)
            }
            editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (_: Exception) { false }
    }

    private fun pasteAndSendInDoorDashChat(root: AccessibilityNodeInfo, rawMessageText: String, stageTag: String) {
        // CHAT_PRO_REVIEW_MODE
        val targetPackage = root.packageName?.toString().orEmpty()

        if (
            packageName == "com.dashpilotauto.app.lab" &&
            targetPackage != "com.dashersim.pro"
        ) return

        if (
            targetPackage != "com.doordash.driverapp" &&
            targetPackage != "com.dashersim.pro"
        ) return

        val messageText = AppPrefs.formatMessageForCurrentContext(applicationContext, rawMessageText)
        if (messageText.isBlank()) return
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilot", messageText))
        } catch (_: Exception) {}

        // Real DoorDash: clipboard only until chat validation.
        if (targetPackage == "com.doordash.driverapp") {
            return
        }

        val currentRoot = rootInActiveWindow ?: return

        if (currentRoot.packageName?.toString() != targetPackage) {
            return
        }

        val editNode = findEditableChatField(currentRoot)
        if (editNode != null) {
            val setOk = writeTextToEditNode(editNode, messageText)
            if (setOk && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                handler.postDelayed({ clickSendButtonIfPresent(rootInActiveWindow) }, 450L)
            }
            return
        }

        val msgButton = if (packageName == "com.dashpilotauto.app.lab") {
            labNode(currentRoot, "chat_entry")
        } else AutoAcceptRejectOptimizer.findNodeByLabels(
            currentRoot,
            listOf("mensaje", "message", "chat", "enviar mensaje", "text", "sms")
        )
        if (msgButton != null) {
            val opened = if (packageName == "com.dashpilotauto.app.lab") {
                labClick(currentRoot, "chat_entry")
            } else runGestureWithoutBubbleCollision { clickNodeOrCenterBounds(msgButton) }
            if (!opened) return
            handler.postDelayed({
                val chatRoot = rootInActiveWindow ?: return@postDelayed
                val inputBox = findEditableChatField(chatRoot) ?: return@postDelayed
                val ok = writeTextToEditNode(inputBox, messageText)
                if (ok && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                    handler.postDelayed({ clickSendButtonIfPresent(rootInActiveWindow) }, 500L)
                }
            }, 900L)
        }
    }

    private fun findEditableChatField(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        if (packageName == "com.dashpilotauto.app.lab") {
            return labNode(root, "chat_input")?.takeIf { it.isEnabled && it.isEditable }
        }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            try {
                val cls = node.className?.toString().orEmpty()
                if (node.isEditable || cls.contains("EditText", ignoreCase = true)) return node
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun ensureOrderSession(merchantHint: String, customerHint: String) {
        if (currentOrderSessionKey.isBlank()) {
            val seedKey = listOf(merchantHint.trim().lowercase(), customerHint.trim().lowercase())
                .filter { it.isNotBlank() }.joinToString("|")
            currentOrderSessionKey = seedKey.ifBlank { "active_order_session" }
            val persisted = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
            sentStagesForOrder.clear()
            sentStagesForOrder.addAll(persisted)
            sentArriveStoreMsg = sentStagesForOrder.contains(MessageStage.ARRIVE_STORE.name)
            sentAfterConfirmMsg = sentStagesForOrder.contains(MessageStage.AFTER_CONFIRM_ORDER.name)
            sentBeforeDeliveryMsg = sentStagesForOrder.contains(MessageStage.BEFORE_DELIVERY.name)
        }
    }

    private fun resetOrderMessageStages() {
        com.dashpilotauto.app.engine.DeliveryStageRuntime.clear()
        currentOrderSessionKey = ""
        sentStagesForOrder.clear()
        lastSentStageName = "NINGUNA"
        currentDeliveryStageName = "ESPERA"
        sentArriveStoreMsg = false
        sentAfterConfirmMsg = false
        sentBeforeDeliveryMsg = false
        AppPrefs.clearSentStagesForOrder(applicationContext)
        storeArrivalStartedMs = 0L
        sentStoreWaitAlertForSession = false
        lastSpecialAlertSignature = ""
        autoClickedDirectionsForOrder = false
        queuedStageToSend = null
    }

    private fun isNoiseScreenToken(line: String): Boolean {
        val low = line.trim().lowercase()
        if (low.length < 2 || low.length > 55) return true
        val blockedExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "indicaciones", "directions",
            "direcciones", "mensaje", "message", "chat", "llamar", "call", "ayuda", "help",
            "recoger pedido", "confirmar recogida", "completar entrega", "finalizar entrega",
            "entrega para", "entregar a", "deliver to", "cliente", "customer", "tienda", "store",
            "dash", "dasher", "total", "subtotal", "propina", "tip"
        )
        if (low in blockedExact) return true
        if (Regex("^\\$?\\d+([.,]\\d+)?(\\s*(mi|min|mins|minutos|miles))?$").matches(low)) return true
        if (Regex("^\\d+\\s+(street|st|ave|avenue|blvd|rd|road|dr|drive|ln|lane|pkwy|parkway|way|ct|cir)\\b", RegexOption.IGNORE_CASE).matches(low)) return true
        return false
    }

    private fun extractCustomerNameSmart(texts: List<String>): String {
        val patterns = listOf(
            Regex("(?:cliente|customer|entrega para|entregar a|deliver to|pedido para|recoger pedido de)\\s*[:\\-]?\\s*([A-Za-zÁÉÍÓÚÜÑáéíóúüñ .'-]{1,34})", RegexOption.IGNORE_CASE)
        )
        for (i in texts.indices) {
            val rawLine = texts[i].trim()
            for (pat in patterns) {
                val candidate = pat.find(rawLine)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) return candidate.substringBefore("\n").trim()
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "entrega para" || lowLine == "entregar a" || lowLine == "deliver to" || lowLine == "cliente") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) return nextLine
            }
        }
        return ""
    }

    private fun extractStoreNameSmart(texts: List<String>, fallbackMerchant: String): String {
        val pickupPatterns = listOf(
            Regex("(?:recoger en|recoger desde|pickup at|pick up from|ir a|tienda)\\s*[:\\-]?\\s*([A-Za-z0-9ÁÉÍÓÚÜÑáéíóúüñ&'’.,\\- ]{2,45})", RegexOption.IGNORE_CASE)
        )
        for (i in texts.indices) {
            val rawLine = texts[i].trim()
            for (pat in pickupPatterns) {
                val candidate = pat.find(rawLine)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) return candidate.substringBefore("\n").trim()
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "recoger en" || lowLine == "recoger desde" || lowLine == "pickup at" || lowLine == "pick up from") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) return nextLine
            }
        }
        if (fallbackMerchant.isNotBlank() && !isNoiseScreenToken(fallbackMerchant)) return fallbackMerchant.trim()
        return texts.firstOrNull { line ->
            val trimmed = line.trim()
            !isNoiseScreenToken(trimmed) && !trimmed.contains(",") && trimmed.any { it.isLetter() }
        }?.trim().orEmpty()
    }

    private fun handleAdvancedRealTimeSignals(pkg: String, texts: List<String>) {
        val now = SystemClock.elapsedRealtime()
        if (pkg == "com.doordash.driverapp" || pkg == "com.dashersim.pro") lastDoorDashForegroundMs = now

        val addrHint = AppPrefs.bubbleState.value.address
        val flags = DashPilotAdvancedStore.analyzeScreenSpecialFlags(texts, addrHint)
        if (flags.detectedPin.isNotBlank()) {
            DashPilotAdvancedStore.saveGatePinForAddress(applicationContext, addrHint.ifBlank { "Entrega activa" }, flags.detectedPin)
        }
        val sig = "${flags.hasDrinksOrFragile}|${flags.isHighValueCatering}|${flags.requiresPinOrHandToMe}|${flags.requiresIdScan}|${flags.detectedPin}"
        if (sig != lastSpecialAlertSignature && (flags.hasDrinksOrFragile || flags.isHighValueCatering || flags.requiresPinOrHandToMe || flags.requiresIdScan)) {
            lastSpecialAlertSignature = sig
            val alerts = mutableListOf<String>()
            if (flags.requiresIdScan) alerts.add("Atención: requiere escanear identificación del cliente")
            if (flags.detectedPin.isNotBlank()) alerts.add("Código PIN detectado: ${flags.detectedPin}")
            else if (flags.requiresPinOrHandToMe) alerts.add("Entrega en mano o PIN requerido")
            if (flags.hasDrinksOrFragile) alerts.add("Pedido con bebidas o artículos frágiles")
            if (flags.isHighValueCatering) alerts.add("Pedido grande o catering de alto valor")
            if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext) && alerts.isNotEmpty()) {
                DashPilotVoiceCopilot.speak(applicationContext, alerts.joinToString(". "))
            }
        }

        if (currentDeliveryStageName == MessageStage.ARRIVE_STORE.name && DashPilotAdvancedStore.isStoreWaitTimerEnabled(applicationContext)) {
            if (storeArrivalStartedMs == 0L) storeArrivalStartedMs = now
            else if (!sentStoreWaitAlertForSession) {
                val waitLimitMs = DashPilotAdvancedStore.getStoreWaitMinutes(applicationContext) * 60_000L
                if (now - storeArrivalStartedMs >= waitLimitMs) {
                    sentStoreWaitAlertForSession = true
                    val cust = AppPrefs.activeCustomerName.value.ifBlank { "cliente" }
                    val store = AppPrefs.activeStoreName.value.ifBlank { "el restaurante" }
                    // Store wait alerts do not enter the manual
                    // message queue while chat is unverified.
                    if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                        DashPilotVoiceCopilot.speak(applicationContext, "Tiempo de espera cumplido en $store.")
                    }
                }
            }
        } else if (currentDeliveryStageName != MessageStage.ARRIVE_STORE.name) {
            storeArrivalStartedMs = 0L
        }

        if (DashPilotAdvancedStore.isAutoStopOnGoalEnabled(applicationContext) && AppPrefs.isMasterAppActive(applicationContext)) {
            val goal = AppPrefs.getDailyEarningsGoal(applicationContext)
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }
            val todaySum = AppPrefs.historyRecords.value.filter { it.accepted && it.timestampMs >= cal.timeInMillis }.sumOf { it.payout }
            if (todaySum >= goal) {
                AppPrefs.setMasterAppActive(applicationContext, false)
                if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                    DashPilotVoiceCopilot.speak(applicationContext, "Meta diaria alcanzada. Sistema apagado automáticamente.", force = true)
                }
            }
        }
    }

    private fun defaultMessageForStage(stage: MessageStage): String = when (stage) {
        MessageStage.ARRIVE_STORE -> "Hola {cliente}, ya llegué a {tienda} y estoy revisando tu pedido."
        MessageStage.AFTER_CONFIRM_ORDER -> "Hola {cliente}, ya recogí tu orden en {tienda} y voy en camino."
        MessageStage.BEFORE_DELIVERY -> "Hola {cliente}, estoy llegando a tu ubicación con tu pedido de {tienda}."
        else -> ""
    }


    // LAB 10.2: only synthetic deliveries, exact controls, no real-order bypass.
    private var labSession = 0L
    private var labStage = "UNKNOWN"
    private val labStoreWait = com.dashpilotauto.app.engine.LabStoreWaitClock()
    private var labCustomerNavigation = false
    private var labRoutePendingLeg = ""
    private var labRouteLastReason = ""
    private var labLastReason = "Esperando pantalla de prueba"
    private val labMessageAttempts = mutableSetOf<ProStage>()
    private val labRouteAttempts = mutableSetOf<String>()

    private fun labLog(reason: String) {
        if (labLastReason != reason) {
            labLastReason = reason
            android.util.Log.i("DashPilotChatPRO", "LAB: $reason")
        }
    }

    private fun labNodes(root: AccessibilityNodeInfo, visibleOnly: Boolean = true): List<AccessibilityNodeInfo>? {
        if (packageName != "com.dashpilotauto.app.lab" ||
            root.packageName?.toString() != "com.dashersim.pro") return null
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && nodes.size < 600) {
            val node = queue.removeFirst()
            nodes.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        if (queue.isNotEmpty()) return null
        return nodes.filter {
            it.packageName?.toString() == "com.dashersim.pro" && (!visibleOnly || it.isVisibleToUser)
        }
    }

    // Compose restored simulator: resolve semantic descriptions before visible text.
    // A clickable ancestor is accepted only within the same simulator window/package.
    private fun labCandidates(
        nodes: List<AccessibilityNodeInfo>,
        name: String
    ): List<AccessibilityNodeInfo> {
        val engine = com.dashpilotauto.app.engine.LabDeliveryRecognition
        val exactIds = nodes.filter { it.viewIdResourceName == engine.id(name) }
        val labels = engine.semanticLabels(name)
        fun normalize(value: CharSequence?) = engine.normalizeLabel(value?.toString().orEmpty())
        fun canonical(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (name == "chat_input") return node.takeIf { it.isEditable && it.isEnabled }
            if (!node.isVisibleToUser) return null
            var current = node
            repeat(4) {
                if (current.packageName?.toString() != engine.PACKAGE || !current.isVisibleToUser) return null
                if (current.isClickable) return current
                if (name == "send_message" && !current.isEnabled) return current
                val parent = current.parent ?: return null
                if (parent.windowId != node.windowId ||
                    (!parent.viewIdResourceName.isNullOrBlank() &&
                        parent.viewIdResourceName != current.viewIdResourceName)) return null
                current = parent
            }
            return null
        }
        fun candidates(raw: List<AccessibilityNodeInfo>): List<AccessibilityNodeInfo> =
            raw.mapNotNull { canonical(it) }.distinct()
        if (exactIds.isNotEmpty()) return candidates(exactIds)
        val descriptions = nodes.filter { normalize(it.contentDescription) in labels }
        val descTargets = candidates(descriptions)
        if (descTargets.isNotEmpty()) return descTargets
        val textTargets = candidates(nodes.filter { normalize(it.text) in labels })
        if (textTargets.isNotEmpty()) return textTargets
        // Compose may expose the label on a non-editable parent rather than on the field.
        if (name == "chat_input") {
            val send = labCandidates(nodes, "send_message").singleOrNull()
            val back = nodes.any { normalize(it.contentDescription) in engine.semanticLabels("chat_back") ||
                normalize(it.text) in engine.semanticLabels("chat_back") }
            if (send != null && back) return nodes.filter { it.isEditable && it.isEnabled }.distinct()
        }
        return emptyList()
    }

    private fun labRoleNodes(nodes: List<AccessibilityNodeInfo>, name: String): List<AccessibilityNodeInfo> {
        if (name == "chat_back" &&
            (labCandidates(nodes, "chat_input").size != 1 || labCandidates(nodes, "send_message").size != 1)) {
            return emptyList()
        }
        return labCandidates(nodes, name)
    }

    private fun labNode(root: AccessibilityNodeInfo, name: String): AccessibilityNodeInfo? =
        labNodes(root)?.let { labRoleNodes(it, name).singleOrNull() }

    private fun labDraftEmpty(node: AccessibilityNodeInfo): Boolean =
        node.text.isNullOrBlank() || node.isShowingHintText ||
            com.dashpilotauto.app.engine.LabDeliveryRecognition.isPlaceholder(node.text?.toString().orEmpty())

    private fun labChatRecognition(
        root: AccessibilityNodeInfo,
        stage: String,
        completeTree: Boolean
    ): com.dashpilotauto.app.engine.SmartChatRecognition {
        val nodes = labNodes(root)
        val entries = nodes?.let { labRoleNodes(it, "chat_entry") }.orEmpty().filter { it.isEnabled }
        val inputs = nodes?.let { labRoleNodes(it, "chat_input") }.orEmpty()
        val sends = nodes?.let { labRoleNodes(it, "send_message") }.orEmpty()
        val backs = nodes?.let { labRoleNodes(it, "chat_back") }.orEmpty()
        val state = when {
            stage in setOf("RECEIPT_SCAN", "DELIVERY_CHECKLIST", "PHOTO_PENDING", "FINALIZATION_PENDING") ->
                com.dashpilotauto.app.engine.SmartChatState.PROTECTED_SCREEN
            !completeTree || nodes == null || entries.size > 1 || inputs.size > 1 || sends.size > 1 || backs.size > 1 ->
                com.dashpilotauto.app.engine.SmartChatState.AMBIGUOUS
            inputs.size == 1 && sends.size == 1 && backs.size == 1 && entries.isEmpty() ->
                com.dashpilotauto.app.engine.SmartChatState.CHAT_CANDIDATE
            entries.size == 1 && inputs.isEmpty() && sends.isEmpty() ->
                com.dashpilotauto.app.engine.SmartChatState.ENTRY_CANDIDATE
            else -> com.dashpilotauto.app.engine.SmartChatState.UNKNOWN
        }
        return com.dashpilotauto.app.engine.SmartChatRecognition(
            state, entries.size, inputs.size, sends.size, sends.count { it.isEnabled }
        )
    }

    private fun labClick(root: AccessibilityNodeInfo, name: String): Boolean {
        var node = labNode(root, name) ?: return false
        if (!node.isEnabled) return false
        repeat(3) {
            if (node.packageName?.toString() != "com.dashersim.pro" ||
                !node.isEnabled || !node.isVisibleToUser) return false
            if (node.isClickable) return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            // Never climb into a different identified control.
            val parent = node.parent ?: return false
            if (!parent.viewIdResourceName.isNullOrBlank() &&
                parent.viewIdResourceName != node.viewIdResourceName) return false
            node = parent
        }
        return false
    }

    private fun labObservation(root: AccessibilityNodeInfo): com.dashpilotauto.app.engine.DeliveryStageObservation? {
        val nodes = labNodes(root) ?: return null
        val ids = nodes.mapNotNull { it.viewIdResourceName }.toSet()
        return com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(ids, collectTexts(root))
    }

    private fun labEnabled(): Boolean =
        packageName == "com.dashpilotauto.app.lab" &&
            AppPrefs.isPackageAllowedForOffers(applicationContext, "com.dashersim.pro", packageName) &&
            AppPrefs.isMasterAppActive(applicationContext) &&
            !AppPrefs.isBotPaused(applicationContext)

    private fun labMessageEnabled(stage: ProStage): Boolean =
        labEnabled() &&
            AppPrefs.isAutoMessagesMasterEnabled(applicationContext) &&
            AppPrefs.isMsgAutoPressSendEnabled(applicationContext) &&
            ProSettings.read(applicationContext, stage).enabled

    private fun labResetSession() {
        labSession++
        labMessageAttempts.clear()
        labRouteAttempts.clear()
        labStoreWait.reset()
        labCustomerNavigation = false
        labRoutePendingLeg = ""
        labRouteLastReason = ""
        sentStoreWaitAlertForSession = false
        storeArrivalStartedMs = 0L
    }

    private fun labStageCandidates(stage: String, now: Long): List<ProStage> = when (stage) {
        "ARRIVED_STORE", "WAITING_ORDER" -> listOf(ProStage.ARRIVAL) +
            if (labStoreWait.ready(now, ProSettings.waitMinutes(applicationContext) * 60_000L))
                listOf(ProStage.WAITING) else emptyList()
        "PICKED_UP", "DELIVERY_CONTEXT" -> listOf(ProStage.PICKUP) +
            if (labCustomerNavigation) listOf(ProStage.ROUTE) else emptyList()
        "EN_ROUTE" -> listOf(ProStage.ROUTE)
        "ACCESS_NOTICE" -> listOf(ProStage.ACCESS)
        "LOCATION_ISSUE" -> listOf(ProStage.LOCATION)
        else -> if (com.dashpilotauto.app.engine.LabDeliveryRecognition.isFinalMessageWindow(stage))
            listOf(ProStage.COMPLETED) else emptyList()
    }

    private fun labMessageBody(stage: ProStage): String? {
        val templateId = ProSettings.read(applicationContext, stage).templateId
        val body = if (templateId == null) {
            com.dashpilotauto.app.engine.LabDeliveryRecognition.defaultBody(stage)
        } else {
            val template = AppPrefs.messageTemplates.value.firstOrNull { it.id == templateId && it.enabled }
                ?: return null
            AppPrefs.formatMessageForCurrentContext(applicationContext, template.body)
        }
        return body.trim().takeIf { it.isNotBlank() && it.length <= 500 && '{' !in it && '}' !in it }
    }

    private fun labUnlock() {
        isActionLocked = false
        AppPrefs.setBubbleTouchPassthrough(false)
    }

    private data class LabChatEvidence(
        val field: AccessibilityNodeInfo?,
        val send: AccessibilityNodeInfo?,
        val back: AccessibilityNodeInfo?,
        val hiddenField: Boolean
    )

    // Reads a fresh, single editor from the original synthetic chat. The keyboard
    // can leave its accessibility node outside the visible viewport. Hidden nodes
    // may be read for draft evidence only; all click targets must remain visible.
    private fun labChatEvidence(root: AccessibilityNodeInfo): LabChatEvidence? {
        val visible = labNodes(root) ?: return null
        if (labCandidates(visible, "chat_entry").isNotEmpty()) return null
        val send = labCandidates(visible, "send_message").singleOrNull()
        val back = labCandidates(visible, "chat_back").singleOrNull()
        // A partially exposed chat is useful for keyboard recovery, not for sending.
        if (send == null && back == null) return null
        val all = labNodes(root, visibleOnly = false) ?: return null
        val editors = all.filter {
            it.isEnabled && it.windowId == root.windowId &&
                (it.isEditable || it.actionList.any { action ->
                    action.id == AccessibilityNodeInfo.ACTION_SET_TEXT
                })
        }.distinct()
        // Never choose an editor from an ambiguous tree.
        val visibleEditors = labCandidates(visible, "chat_input")
        val field = when {
            visibleEditors.size == 1 -> visibleEditors.single()
            visibleEditors.isEmpty() -> editors.singleOrNull()
            else -> null
        }
        return LabChatEvidence(field, send, back, field != null && !field.isVisibleToUser)
    }

    private fun labImeVisible(): Boolean = runCatching {
        windows.any { window ->
            if (window.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                false
            } else {
                val bounds = android.graphics.Rect()
                window.getBoundsInScreen(bounds)
                !bounds.isEmpty
            }
        }
    }.getOrDefault(false)

    // A verified synthetic chat can temporarily lose its editor/back node when
    // Compose recomposes behind the IME. Do not require those nodes to dismiss it.
    private fun labCanDismissIme(root: AccessibilityNodeInfo, expectedWindow: Int): Boolean {
        val nodes = labNodes(root) ?: return false
        return com.dashpilotauto.app.engine.LabDraftGate.canDismissIme(
            correctWindow = root.windowId == expectedWindow,
            imeVisible = labImeVisible(),
            uniqueSend = labCandidates(nodes, "send_message").size == 1,
            entryAbsent = labCandidates(nodes, "chat_entry").isEmpty()
        )
    }

    private fun labSetDraftWithoutFocus(field: AccessibilityNodeInfo, body: String): Boolean {
        if (packageName != "com.dashpilotauto.app.lab" ||
            field.packageName?.toString() != "com.dashersim.pro" ||
            !field.isVisibleToUser || !field.isEnabled || !field.isEditable ||
            !labDraftEmpty(field)) return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, body)
        }
        // Do not invoke ACTION_FOCUS: it can reopen the keyboard.
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun labClickVerifiedTarget(node: AccessibilityNodeInfo?, windowId: Int): Boolean {
        if (packageName != "com.dashpilotauto.app.lab" || node == null ||
            node.packageName?.toString() != "com.dashersim.pro" ||
            node.windowId != windowId || !node.isVisibleToUser || !node.isEnabled || !node.isClickable) return false
        val fresh = rootInActiveWindow ?: return false
        if (fresh.packageName?.toString() != "com.dashersim.pro" || fresh.windowId != windowId) return false
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun labDraftDiagnostic(evidence: LabChatEvidence?, expected: String): String {
        val field = evidence?.field
        return "editor=${field != null} hidden=${evidence?.hiddenField == true} " +
            "match=${field?.text?.toString() == expected} " +
            "send=${evidence?.send?.isEnabled == true} back=${evidence?.back != null} ime=${labImeVisible()} " +
            "draftLen=${field?.text?.length ?: -1} expectedLen=${expected.length}"
    }

    private fun labBodyCount(root: AccessibilityNodeInfo, body: String): Int {
        val nodes = labNodes(root) ?: return -1
        val input = labChatEvidence(root)?.field ?: return -1
        fun relatedToInput(node: AccessibilityNodeInfo): Boolean {
            if (node == input || node.isEditable) return true
            var parent = node.parent
            repeat(12) {
                val current = parent ?: return false
                if (current == input || current.isEditable) return true
                parent = current.parent
            }
            return false
        }
        return nodes.count { node ->
            !relatedToInput(node) &&
                (node.text?.toString()?.trim() == body ||
                    node.contentDescription?.toString()?.trim() == body)
        }
    }

    private fun labDispatch(stage: ProStage, expectedStage: String, body: String, root: AccessibilityNodeInfo) {
        val session = labSession
        val sourceWindow = root.windowId
        val rule = ProSettings.read(applicationContext, stage)
        val waitingMinutes = if (stage == ProStage.WAITING) ProSettings.waitMinutes(applicationContext) else null
        isActionLocked = true
        labLog("Retraso: ${stage.name} ${rule.delaySeconds}s")
        fun finish(reason: String) {
            labLog(reason)
            labUnlock()
        }
        fun valid(): Boolean =
            labSession == session && labMessageEnabled(stage) &&
                ProSettings.read(applicationContext, stage) == rule && labMessageBody(stage) == body &&
                (waitingMinutes == null || ProSettings.waitMinutes(applicationContext) == waitingMinutes)

        handler.postDelayed({
            try {
                val fresh = rootInActiveWindow
                if (!valid() || fresh == null || fresh.windowId != sourceWindow ||
                    labObservation(fresh)?.let { !it.ambiguous && it.stage.name == expectedStage } != true ||
                    labNode(fresh, "chat_entry") == null || labNode(fresh, "chat_input") != null) {
                    finish("Cancelado: pantalla o regla cambiada")
                    return@postDelayed
                }
                // A single attempt per stage and synthetic order, including failures.
                labMessageAttempts.add(stage)
                if (!labClick(fresh, "chat_entry")) {
                    finish("No se pudo abrir chat: ${stage.name}")
                    return@postDelayed
                }
                labLog("CHAT_OPEN_REQUEST ${stage.name}")
                var preWriteDismissRequested = false
                fun awaitChat(remaining: Int) {
                    try {
                        val chat = rootInActiveWindow
                        if (!valid() || chat == null || labNodes(chat) == null) {
                            finish("Cancelado: chat no activo")
                            return
                        }
                        if (chat.windowId != sourceWindow) {
                            finish("Cancelado: ventana de chat inesperada")
                            return
                        }
                        if (!preWriteDismissRequested && labCanDismissIme(chat, sourceWindow)) {
                            preWriteDismissRequested = true
                            val closed = performGlobalAction(GLOBAL_ACTION_BACK)
                            android.util.Log.i("DashPilotChatPRO", "LAB_IME_PREWRITE_REQUEST=$closed")
                            handler.postDelayed({ awaitChat(remaining - 1) }, 650L)
                            return
                        }
                        val input = labNode(chat, "chat_input")
                        val send = labNode(chat, "send_message")
                        val back = labNode(chat, "chat_back")
                        if (input == null || send == null || back == null) {
                            if (remaining > 0) handler.postDelayed({ awaitChat(remaining - 1) }, 300L)
                            else finish("Chat no confirmado: ${stage.name}")
                            return
                        }
                        if (!input.isEditable || !input.isEnabled ||
                            !labDraftEmpty(input)) {
                            finish("Borrador existente o campo no editable")
                            return
                        }
                        val chatWindow = chat.windowId
                        val baseline = labBodyCount(chat, body)
                        if (baseline < 0 || !labSetDraftWithoutFocus(input, body)) {
                            finish("No se pudo escribir borrador sin foco")
                            return
                        }
                        android.util.Log.i("DashPilotChatPRO", "LAB_DRAFT_SET_REQUEST ${stage.name}")
                        var imeDismissRequested = false
                        var rewriteRequested = false
                        var draftDiagnostic = ""
                        fun awaitSend(remainingSend: Int) {
                            try {
                                val current = rootInActiveWindow
                                if (!valid() || current == null || current.windowId != chatWindow ||
                                    labNodes(current) == null) {
                                    finish("Envio cancelado: chat cambio")
                                    return
                                }
                                val evidence = labChatEvidence(current)
                                val field = evidence?.field
                                val button = evidence?.send
                                val diagnostic = labDraftDiagnostic(evidence, body)
                                if (diagnostic != draftDiagnostic) {
                                    draftDiagnostic = diagnostic
                                    android.util.Log.i("DashPilotChatPRO", "LAB_DRAFT_STATE ${stage.name} $diagnostic")
                                }
                                // Close only a currently observed input-method window, once, in the
                                // synthetic chat. Then resolve all nodes again after recomposition.
                                if (!imeDismissRequested && labCanDismissIme(current, chatWindow)) {
                                    imeDismissRequested = true
                                    val closed = performGlobalAction(GLOBAL_ACTION_BACK)
                                    android.util.Log.i("DashPilotChatPRO", "LAB_IME_DISMISS_REQUEST=$closed")
                                    handler.postDelayed({ awaitSend(remainingSend - 1) }, 650L)
                                    return
                                }
                                val allowed = com.dashpilotauto.app.engine.LabDraftGate.canSend(
                                    editorPresent = field != null,
                                    observed = field?.text?.toString(),
                                    expected = body,
                                    sendEnabled = button != null && button.isEnabled && button.isVisibleToUser,
                                    backPresent = evidence?.back != null
                                )
                                if (!allowed) {
                                    // Compose may discard the initial set-text during the IME
                                    // transition. A single retry is safe only while the same
                                    // verified chat is open and its editor is visibly empty.
                                    if (!rewriteRequested && remainingSend in 1..15 &&
                                        !labImeVisible() && field != null && field.isVisibleToUser &&
                                        evidence != null && evidence.send?.isEnabled == true && evidence.back != null &&
                                        labDraftEmpty(field)) {
                                        rewriteRequested = true
                                        val rewritten = labSetDraftWithoutFocus(field, body)
                                        android.util.Log.i("DashPilotChatPRO", "LAB_DRAFT_REWRITE_REQUEST=$rewritten")
                                    }
                                    if (remainingSend > 0) handler.postDelayed({ awaitSend(remainingSend - 1) }, 300L)
                                    else finish("LAB_DRAFT_BLOCKED ${stage.name} $diagnostic")
                                    return
                                }
                                labLog("LAB_DRAFT_VERIFIED ${stage.name}")
                                if (!labClickVerifiedTarget(button, chatWindow)) {
                                    finish("SEND_REQUEST_FAILED ${stage.name}; sin reintento")
                                    return
                                }
                                labLog("SEND_REQUEST ${stage.name}")
                                fun verify(remainingVerify: Int) {
                                    try {
                                        val after = rootInActiveWindow
                                        if (after == null || after.windowId != chatWindow || labNodes(after) == null) {
                                            finish("SEND_UNCERTAIN ${stage.name}; sin reintento")
                                            return
                                        }
                                        val afterEvidence = labChatEvidence(after)
                                        val draft = afterEvidence?.field
                                        if (draft != null && labDraftEmpty(draft) &&
                                            labBodyCount(after, body) > baseline) {
                                            lastSentStageName = stage.name
                                            lastMessageDispatchMs = SystemClock.elapsedRealtime()
                                            val returned = if (valid()) labClickVerifiedTarget(afterEvidence?.back, chatWindow) else false
                                            labLog("LAB_MESSAGE_VISIBLE ${stage.name} backRequested=$returned")
                                            if (!returned) {
                                                labUnlock()
                                                return
                                            }
                                            // A requested back click does not itself prove the route screen returned.
                                            fun verifyReturn(remainingReturn: Int) {
                                                try {
                                                    val returnedRoot = rootInActiveWindow
                                                    val returnedStage = returnedRoot?.let { labObservation(it) }
                                                    if (returnedStage != null && returnedStage.stage.name == expectedStage && !returnedStage.ambiguous) {
                                                        finish("LAB_RETURN_CONFIRMED ${stage.name}")
                                                    } else if (remainingReturn > 0) {
                                                        handler.postDelayed({ verifyReturn(remainingReturn - 1) }, 250L)
                                                    } else finish("LAB_RETURN_UNCERTAIN ${stage.name}")
                                                } catch (_: Exception) { finish("LAB_RETURN_UNCERTAIN ${stage.name}") }
                                            }
                                            handler.postDelayed({ verifyReturn(12) }, 250L)
                                        } else if (remainingVerify > 0) {
                                            handler.postDelayed({ verify(remainingVerify - 1) }, 300L)
                                        } else finish("SEND_UNCERTAIN ${stage.name}; sin reintento")
                                    } catch (_: Exception) { finish("SEND_UNCERTAIN ${stage.name}") }
                                }
                                handler.postDelayed({ verify(12) }, 300L)
                            } catch (_: Exception) { finish("Error verificando envio") }
                        }
                        handler.postDelayed({ awaitSend(30) }, 500L)
                    } catch (_: Exception) { finish("Error abriendo chat") }
                }
                handler.postDelayed({ awaitChat(24) }, 750L)
            } catch (_: Exception) { finish("Error preparando mensaje") }
        }, rule.delaySeconds * 1000L)
    }

    private fun labRouteLog(reason: String) {
        if (labRouteLastReason != reason) {
            labRouteLastReason = reason
            android.util.Log.i("DashPilotRoutePRO", "LAB $reason")
        }
    }

    private fun labRoute(root: AccessibilityNodeInfo, stage: String, leg: com.dashpilotauto.app.engine.RouteLegPro): Boolean {
        if (!routeAutomationEnabledPro(leg)) {
            labRouteLog("leg=${leg.name} bloqueada: revisa interruptores de indicaciones")
            return false
        }
        if (leg.name in labRouteAttempts) return false
        val exact = labNode(root, "directions") != null
        val fallbackPlan = if (!exact) createRoutePlanPro(collectTexts(root)) else null
        if (!exact && (fallbackPlan?.leg != leg || findExactDirectionsNodePro(root, "com.dashersim.pro") == null)) {
            labRouteLog("leg=${leg.name} bloqueada: boton o destino sin verificar")
            return false
        }
        val session = labSession
        val window = root.windowId
        val delay = if (AppPrefs.isRouteDelayEnabled(applicationContext))
            AppPrefs.getRouteDelaySeconds(applicationContext).coerceIn(0, 15) * 1000L else 0L
        isActionLocked = true
        handler.postDelayed({
            try {
                val fresh = rootInActiveWindow
                if (labSession != session || !labEnabled() || !routeAutomationEnabledPro(leg) ||
                    fresh == null || fresh.windowId != window ||
                    labObservation(fresh)?.let { !it.ambiguous && it.stage.name == stage } != true) return@postDelayed
                val target = if (!exact) {
                    if (createRoutePlanPro(collectTexts(fresh)) != fallbackPlan) return@postDelayed
                    findExactDirectionsNodePro(fresh, "com.dashersim.pro") ?: return@postDelayed
                } else null
                labRouteAttempts.add(leg.name)
                val requested = if (exact) labClick(fresh, "directions")
                    else target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                if (requested) labRoutePendingLeg = leg.name
                com.dashpilotauto.app.data.RouteTelemetryProRuntime.recordRequest(leg.name, requested)
                android.util.Log.i("DashPilotRoutePRO", "LAB leg=${leg.name} actionRequested=$requested")
            } catch (_: Exception) {
                android.util.Log.w("DashPilotRoutePRO", "LAB route error")
            } finally { handler.postDelayed({ labUnlock() }, 600L) }
        }, delay)
        return true
    }

    // Returns true for every non-offer LAB screen, including unknown/protected states.
    private fun handleLabAutomation(root: AccessibilityNodeInfo, texts: List<String>): Boolean {
        val nodes = labNodes(root) ?: run {
            labStoreWait.reset()
            return true
        }
        val ids = nodes.mapNotNull { it.viewIdResourceName }.toSet()
        fun has(name: String): Boolean =
            com.dashpilotauto.app.engine.LabDeliveryRecognition.id(name) in ids ||
                (name in setOf("chat_entry", "chat_input", "send_message", "chat_back", "directions") &&
                    labRoleNodes(nodes, name).size == 1)
        val obs = com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(ids, texts)
        val stage = obs.stage.name
        val now = SystemClock.elapsedRealtime()
        val offer = texts.any { it.equals("aceptar", true) || it.equals("accept", true) } &&
            texts.any { it.equals("rechazar", true) || it.equals("decline", true) }
        val rejectConfirmation = texts.any {
            it.equals("rechazar oferta", true) || it.equals("confirmar rechazo", true) ||
                it.equals("decline offer", true) || it.contains("¿confirmas que quieres rechazar", true)
        }
        if (rejectConfirmation) { labStoreWait.reset(); return false }
        if (offer || has("launch_random") || has("launch_reference") ||
            com.dashpilotauto.app.engine.LabDeliveryRecognition.isIdle(texts)) {
            if (labStage != "IDLE") labResetSession()
            labStoreWait.reset()
            labStage = "IDLE"
            if (!offer) labLog("Sin orden activa; esperando nueva oferta LAB")
            return !offer
        }
        if (has("chat_input") || has("chat_back") || has("send_message")) {
            labStoreWait.reset()
            if (isActionLocked) return true
            if (labEnabled() && has("chat_input") && has("send_message") && has("chat_back")) {
                val manual = AppPrefs.consumePendingBubbleMessage()
                if (!manual.isNullOrBlank()) {
                    isActionLocked = true
                    lastMessageDispatchMs = SystemClock.elapsedRealtime()
                    pasteAndSendInDoorDashChat(root, manual, "MSG_MANUAL_LAB")
                    handler.postDelayed({ labUnlock() }, 2200L)
                }
            }
            return true
        }
        if (obs.ambiguous) { labStoreWait.reset(); labLog("Etapa ambigua"); return true }
        if (labStage != stage) {
            labStage = stage
            android.util.Log.i("DashPilotChatPRO", "LAB_STAGE $stage")
        }
        val verifiedWaiting =
            stage in setOf("ARRIVED_STORE", "WAITING_ORDER") &&
                has("chat_entry") && labMessageEnabled(ProStage.WAITING) &&
                ProStage.WAITING !in labMessageAttempts
        labStoreWait.observe(now, verifiedWaiting)

        if (stage == "NAVIGATION" && labRoutePendingLeg.isNotEmpty()) {
            if (labRoutePendingLeg == "TO_CUSTOMER") labCustomerNavigation = true
            android.util.Log.i("DashPilotRoutePRO", "LAB NAVIGATION_VISIBLE leg=$labRoutePendingLeg")
            labRoutePendingLeg = ""
        }
        if (!labEnabled() || isActionLocked) return true
        currentDeliveryStageName = when (stage) {
            "ARRIVED_STORE", "WAITING_ORDER" -> MessageStage.ARRIVE_STORE.name
            "PICKED_UP", "DELIVERY_CONTEXT" -> MessageStage.AFTER_CONFIRM_ORDER.name
            "ARRIVED_DESTINATION" -> MessageStage.BEFORE_DELIVERY.name
            else -> "ESPERA"
        }
        handleAdvancedRealTimeSignals("com.dashersim.pro", texts)
        if (!labEnabled()) return true
        if (stage in setOf("ARRIVED_STORE", "WAITING_ORDER", "DELIVERY_CONTEXT", "PICKED_UP")) {
            val customer = extractCustomerNameSmart(texts)
            val store = extractStoreNameSmart(texts, pendingEval?.merchant.orEmpty())
            AppPrefs.setDetectedCustomerAndStore(customer, store)
        }
        val manual = if (has("chat_entry") && stage !in setOf(
            "RECEIPT_SCAN", "DELIVERY_CHECKLIST", "PHOTO_PENDING", "FINALIZATION_PENDING"
        )) AppPrefs.consumePendingBubbleMessage() else null
        if (!manual.isNullOrBlank()) {
            isActionLocked = true
            lastMessageDispatchMs = now
            pasteAndSendInDoorDashChat(root, manual, "MSG_MANUAL_LAB")
            handler.postDelayed({ labUnlock() }, 2200L)
            return true
        }
        val eligible = labStageCandidates(stage, now)
        val candidate = eligible.firstOrNull {
            it !in labMessageAttempts && labMessageEnabled(it)
        }
        if (verifiedWaiting && candidate == null) {
            val remainingMs = labStoreWait.remainingMs(now,
                ProSettings.waitMinutes(applicationContext) * 60_000L)
            // Update diagnostics in 15-second increments, not on every event.
            val remainingSeconds = ((remainingMs + 14_999L) / 15_000L) * 15L
            labLog("LAB_WAIT restante=${remainingSeconds}s")
        }
        if (eligible.isNotEmpty() && candidate == null &&
            !AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) {
            labLog("Mensajes automaticos desactivados")
        } else if (eligible.isNotEmpty() && candidate == null &&
            !AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
            labLog("Autoenviar desactivado")
        }
        if (candidate != null && has("chat_entry")) {
            val body = labMessageBody(candidate)
            if (body != null) {
                labDispatch(candidate, stage, body, root)
                return true
            }
            labLog("Plantilla invalida: ${candidate.name}")
        } else if (candidate != null) {
            labLog("Sin chat disponible: ${candidate.name}")
        }
        when (stage) {
            "TO_STORE" -> labRoute(root, stage, com.dashpilotauto.app.engine.RouteLegPro.TO_STORE)
            "DELIVERY_CONTEXT" -> labRoute(root, stage, com.dashpilotauto.app.engine.RouteLegPro.TO_CUSTOMER)
        }
        return true
    }

    private val messageDispatchTransactionsPro =
        com.dashpilotauto.app.engine.MessageDispatchTransactionEngine()

    private val multiOrderSessionPro =
        com.dashpilotauto.app.engine.MultiOrderSessionEngine()

    // PRO_TELEMETRY_THROTTLE
    private var lastSmartChatProbeMs = 0L

    private var lastSmartChatSignature = ""

    private fun inspectSmartChatPro(
        root: AccessibilityNodeInfo,
        texts: List<String>
    ) {
        val expectedPackagePro = if (
            packageName == "com.dashpilotauto.app.lab"
        ) {
            "com.dashersim.pro"
        } else {
            "com.doordash.driverapp"
        }

        if (
            root.packageName?.toString() !=
            expectedPackagePro
        ) return

        val probeNow =
            SystemClock.elapsedRealtime()

        val probeGap =
            probeNow - lastSmartChatProbeMs

        if (
            lastSmartChatProbeMs > 0L &&
            probeGap in 0L..749L
        ) {
            return
        }

        lastSmartChatProbeMs = probeNow

        runCatching {
            val nodes = mutableListOf<
                com.dashpilotauto.app.engine.SmartChatControl
            >()

            val queue = java.util.ArrayDeque<
                AccessibilityNodeInfo
            >()

            queue.add(root)

            var scanned = 0

            while (
                queue.isNotEmpty() &&
                scanned < 600
            ) {
                val node = queue.removeFirst()
                scanned++

                if (
                    node.packageName?.toString() !=
                    expectedPackagePro
                ) continue

                nodes.add(
                    com.dashpilotauto.app.engine.SmartChatControl(
                        text = node.text?.toString().orEmpty(),
                        description =
                            node.contentDescription
                                ?.toString().orEmpty(),
                        resourceId =
                            node.viewIdResourceName.orEmpty(),
                        clickable =
                            node.isClickable ||
                            node.parent?.isClickable == true,
                        editable = node.isEditable ||
                            node.className
                                ?.toString()
                                ?.contains("EditText") == true,
                        enabled = node.isEnabled,
                        visible = node.isVisibleToUser
                    )
                )

                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }

            val isLabProbe = packageName == "com.dashpilotauto.app.lab"
            val observation = if (isLabProbe && queue.isEmpty()) {
                com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(
                    nodes.filter { it.visible }.map { it.resourceId }.toSet(), texts
                )
            } else com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(texts)

            val stage = observation.stage.name

            val identityEvidence =
                com.dashpilotauto.app.engine
                    .MultiOrderSessionEngine.extractEvidence(
                        texts = texts,
                        stage = if (observation.ambiguous) {
                            "UNKNOWN"
                        } else {
                            stage
                        }
                    )

            val orderSessionState =
                multiOrderSessionPro.observe(
                    evidence = identityEvidence,
                    stage = stage,
                    nowMs = SystemClock.elapsedRealtime()
                )


            val result = if (isLabProbe) {
                labChatRecognition(root, stage, queue.isEmpty())
            } else
                com.dashpilotauto.app.engine
                    .SmartChatRecognitionEngine.analyze(
                        controls = nodes,
                        stage = stage,
                        completeTree = queue.isEmpty()
                    )



            val proRules = ProSettings.readAll(applicationContext)
            val configuredCount = proRules.values.count { it.enabled }
            val masterOn = AppPrefs.isAutoMessagesMasterEnabled(applicationContext)

            val waitData = com.dashpilotauto.app.data
                .RouteTelemetryProRuntime.state.value.telemetry

            val waitReached =
                waitData.phase.name == "STORE_WAIT" &&
                waitData.currentPhaseMs >=
                    ProSettings.waitMinutes(applicationContext) * 60000L

            val candidate = if (isLabProbe) {
                if (observation.ambiguous) null
                else labStageCandidates(stage, probeNow).firstOrNull {
                    proRules[it]?.enabled == true && it !in labMessageAttempts
                }
            } else if (observation.ambiguous) null else when (stage) {
                "ARRIVED_STORE", "WAITING_ORDER" ->
                    if (
                        proRules[ProStage.WAITING]?.enabled == true &&
                        (waitReached || proRules[ProStage.ARRIVAL]?.enabled != true)
                    ) ProStage.WAITING else ProStage.ARRIVAL

                "PICKED_UP", "DELIVERY_CONTEXT" -> ProStage.PICKUP
                "EN_ROUTE" -> ProStage.ROUTE
                "ACCESS_NOTICE" -> ProStage.ACCESS
                "LOCATION_ISSUE" -> ProStage.LOCATION
                "DELIVERED" -> ProStage.COMPLETED
                else -> null
            }

            val rule = candidate?.let { proRules[it] }

            val template = rule?.templateId?.let { id ->
                AppPrefs.messageTemplates.value.firstOrNull {
                    it.id == id && it.enabled
                }
            }

            val key = if (
                candidate != null &&
                !identityEvidence.orderKey.isNullOrBlank() &&
                !identityEvidence.recipientKey.isNullOrBlank()
            ) {
                ProKey(
                    requireNotNull(identityEvidence.orderKey),
                    requireNotNull(identityEvidence.recipientKey),
                    candidate.name
                )
            } else null

            val previous = key?.let {
                messageDispatchTransactionsPro.status(it)
            }

            val check = candidate?.let {
                ProGuard.evaluate(
                    ProEvidence(
                        stage = it,
                        expectedOrderKey = identityEvidence.orderKey,
                        observedOrderKey = null,
                        expectedRecipientKey = identityEvidence.recipientKey,
                        observedRecipientKey = null,
                        stageVerified = false,
                        freshObservation = true,
                        chatVerified = false,
                        correctPackage = true,
                        ruleEnabled = masterOn && rule?.enabled == true,
                        delaySatisfied = false,
                        alreadyAttempted = previous != null &&
                            previous != ProStatus.CANCELLED,
                        draftEmpty = false,
                        incidentConfirmed = false,
                        message = template?.body.orEmpty()
                    )
                )
            }

            val reason = when {
                result.state.name == "PROTECTED_SCREEN" -> "Pantalla protegida"
                observation.ambiguous -> "Etapa ambigua"
                !masterOn -> "Mensajes desactivados"
                isLabProbe && configuredCount == 0 -> "Activa una regla de prueba LAB"
                isLabProbe && !AppPrefs.isMsgAutoPressSendEnabled(applicationContext) -> "Autoenviar desactivado"
                isLabProbe && candidate != null && result.state.name == "ENTRY_CANDIDATE" -> "Chat reconocido; etapa configurada"
                isLabProbe && candidate != null && result.state.name == "UNKNOWN" -> "Sin chat disponible para la etapa"
                isLabProbe -> labLastReason
                candidate == null -> "Sin etapa de mensaje"
                rule?.enabled != true -> "Etapa desactivada"
                template == null -> "Plantilla no configurada"
                candidate == ProStage.WAITING && !waitReached ->
                    "Espera observada insuficiente"
                orderSessionState.state.name == "CONFLICT" -> "Conflicto de identidad"
                result.state.name != "CHAT_CANDIDATE" -> "Chat no detectado"
                else -> check?.reason ?: "Pendiente de verificar"
            }

            com.dashpilotauto.app.data
                .SmartChatProRuntime.publish(
                    stage = stage,
                    chatState = result.state.name,
                    identityState = orderSessionState.state.name,
                    activeSessions = orderSessionState.activeSessions,
                    entryCount = result.entryCount,
                    inputCount = result.inputCount,
                    sendCount = result.sendCount,
                    enabledSendCount = result.enabledSendCount,
                    ambiguousStage = observation.ambiguous,
                    configuredStageCount = configuredCount,
                    candidateStage = candidate?.label.orEmpty(),
                    dispatchReason = reason,
                    dispatchDelaySeconds = rule?.delaySeconds ?: 0
                )

            com.dashpilotauto.app.data
                .RouteTelemetryProRuntime.observe(
                    stage = stage,
                    ambiguous = observation.ambiguous
                )

            val signature =
                "stage=$stage " +
                "state=${result.state} " +
                "entry=${result.entryCount} " +
                "input=${result.inputCount} " +
                "send=${result.sendCount} " +
                "enabledSend=${result.enabledSendCount} " +
                "identity=${orderSessionState.state} " +
                "sessions=${orderSessionState.activeSessions} " +
                "rules=$configuredCount reason=$reason"

            if (signature != lastSmartChatSignature) {

                lastSmartChatSignature = signature

                android.util.Log.i(
                    "DashPilotChatPRO",
                    signature
                )

                val safeIds = nodes
                    .filter {
                        it.visible &&
                        (it.clickable || it.editable)
                    }
                    .map { it.resourceId }
                    .filter {
                        it.matches(
                            Regex(
                                "[a-zA-Z0-9_.]+:id/[a-zA-Z0-9_]+"
                            )
                        )
                    }
                    .distinct()
                    .take(30)

                android.util.Log.i(
                    "DashPilotChatPRO",
                    "controlIds=" + safeIds.joinToString(",")
                )
            }
        }
    }

    private fun tryHandleDoorDashMessages(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isMsgCapablePkg = pkg == "com.doordash.driverapp" ||
                (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isMsgCapablePkg) return false

        val now = SystemClock.elapsedRealtime()
        val manualQueued = AppPrefs.consumePendingBubbleMessage()
        if (!manualQueued.isNullOrBlank()) {
            isActionLocked = true
            lastMessageDispatchMs = now
            pasteAndSendInDoorDashChat(root, manualQueued, "MSG_MANUAL")
            handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 1100L)
            return true
        }
        if (!AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) {
            currentDeliveryStageName = "ESPERA"
            queuedStageToSend = null
            return false
        }

        val detectedCust = extractCustomerNameSmart(texts)
        val detectedStore = extractStoreNameSmart(texts, pendingEval?.merchant.orEmpty())
        AppPrefs.setDetectedCustomerAndStore(detectedCust, detectedStore)
        ensureOrderSession(
            detectedStore.ifBlank { AppPrefs.activeStoreName.value.ifBlank { pendingEval?.merchant.orEmpty() } },
            detectedCust.ifBlank { AppPrefs.activeCustomerName.value }
        )


        val stageObservation = com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(texts)

        val detectedStage = if (stageObservation.ambiguous) {
            null
        } else {
            when (stageObservation.stage.name) {

                "ARRIVED_STORE",
                "WAITING_ORDER" ->
                    MessageStage.ARRIVE_STORE

                "PICKED_UP",
                "DELIVERY_CONTEXT" ->
                    MessageStage.AFTER_CONFIRM_ORDER

                "ARRIVED_DESTINATION" ->
                    MessageStage.BEFORE_DELIVERY

                else -> null
            }
        }

        currentDeliveryStageName =
            detectedStage?.name ?: "ESPERA"

        if (detectedStage == null) {
            queuedStageToSend = null
            return false
        }

        // Real orders: do not register unverified dispatches.
        if (pkg == "com.doordash.driverapp") {
            queuedStageToSend = null
            return false
        }

        val persistedStages = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
        if (sentStagesForOrder.contains(detectedStage.name) || persistedStages.contains(detectedStage.name)) {
            sentStagesForOrder.add(detectedStage.name)
            if (queuedStageToSend == detectedStage) queuedStageToSend = null
            return false
        }

        val stageEnabled = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.isMsgArriveStoreEnabled(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.isMsgAfterConfirmEnabled(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)
            else -> false
        }
        if (!stageEnabled) return false

        val tplBody = AppPrefs.getActiveTemplateForStage(applicationContext, detectedStage)?.body?.trim().orEmpty()
            .ifBlank { defaultMessageForStage(detectedStage) }
        if (tplBody.isBlank()) return false

        val hasChatUiNow = findEditableChatField(root) != null ||
                AutoAcceptRejectOptimizer.findNodeByLabels(root, listOf("mensaje", "message", "chat", "enviar mensaje", "sms")) != null
        if (!hasChatUiNow) {
            queuedStageToSend = detectedStage
            return false
        }
        if (now - lastMessageDispatchMs < 2500L) return false

        val delaySeconds = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.getMsgArriveStoreDelay(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.getMsgAfterConfirmDelay(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.getMsgBeforeDeliveryDelay(applicationContext)
            else -> 0
        }
        queuedStageToSend = null
        sentStagesForOrder.add(detectedStage.name)
        AppPrefs.markStageSentForOrder(applicationContext, currentOrderSessionKey, detectedStage.name)
        lastSentStageName = detectedStage.name
        isActionLocked = true
        lastMessageDispatchMs = now
        handler.postDelayed({
            pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tplBody, "STAGE_${detectedStage.name}")
            handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 1000L)
        }, delaySeconds * 1000L)
        return true
    }

    private fun clickNodeOrCenterBounds(node: AccessibilityNodeInfo): Boolean {
        if (AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node)) return true
        var current: AccessibilityNodeInfo? = node
        for (i in 0..3) {
            if (current == null) break
            if (current.isClickable) {
                try {
                    val nodeText = (current.text ?: current.contentDescription ?: "").toString().lowercase()
                    val allowed = if (nodeText.contains("indicaciones") || nodeText.contains("directions")) {
                        val now = System.currentTimeMillis()
                        if (now - lastIndicacionesClick > 20000L) { lastIndicacionesClick = now; true } else false
                    } else true
                    if (allowed && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                } catch (_: Exception) {}
            }
            current = current.parent
        }
        val rect = Rect()
        try { node.getBoundsInScreen(rect) } catch (_: Exception) { return false }
        if (rect.width() <= 0 || rect.height() <= 0) return false
        val path = AndroidPath().apply { moveTo(rect.centerX().toFloat(), rect.centerY().toFloat()) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, 70L)).build()
        return try { dispatchGesture(gesture, null, null); true } catch (_: Exception) { false }
    }


    private val routeAttemptedKeysPro =
        mutableSetOf<String>()

    private fun routeAutomationEnabledPro(
        leg: com.dashpilotauto.app.engine.RouteLegPro
    ): Boolean {

        if (
            !AppPrefs.isMasterAppActive(applicationContext) ||
            AppPrefs.isBotPaused(applicationContext) ||
            !DashPilotAdvancedStore.isAutoDirectionsEnabled(
                applicationContext
            )
        ) {
            return false
        }

        return when (leg) {

            com.dashpilotauto.app.engine.RouteLegPro
                .TO_STORE ->
                    AppPrefs.isStoreDirectionsAutoEnabled(
                        applicationContext
                    )

            com.dashpilotauto.app.engine.RouteLegPro
                .TO_CUSTOMER ->
                    AppPrefs.isPickupRouteAutoEnabled(
                        applicationContext
                    )
        }
    }

    private fun createRoutePlanPro(
        texts: List<String>
    ): com.dashpilotauto.app.engine.RouteLaunchPlan? {

        val observation = com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(texts)

        return com.dashpilotauto.app.engine
            .RouteLaunchProEngine.createPlan(
                stage = observation.stage.name,
                texts = texts,
                ambiguous = observation.ambiguous
            )
    }

    private fun findExactDirectionsNodePro(
        root: AccessibilityNodeInfo,
        expectedPackage: String
    ): AccessibilityNodeInfo? {

        val queue =
            java.util.ArrayDeque<AccessibilityNodeInfo>()

        val targets =
            mutableListOf<AccessibilityNodeInfo>()

        queue.add(root)

        var scanned = 0

        while (
            queue.isNotEmpty() &&
            scanned < 600
        ) {

            val node = queue.removeFirst()
            scanned++

            if (
                node.packageName?.toString() !=
                expectedPackage
            ) continue

            val exactMatch =
                com.dashpilotauto.app.engine
                    .RouteLaunchProEngine.isDirectionsLabel(
                        node.text?.toString().orEmpty()
                    ) ||
                com.dashpilotauto.app.engine
                    .RouteLaunchProEngine.isDirectionsLabel(
                        node.contentDescription
                            ?.toString().orEmpty()
                    )

            if (
                exactMatch &&
                node.isVisibleToUser &&
                node.isEnabled
            ) {

                var candidate: AccessibilityNodeInfo? = node

                for (i in 0..3) {

                    val current = candidate ?: break

                    if (
                        current.packageName?.toString() !=
                        expectedPackage
                    ) break

                    if (
                        current.isClickable &&
                        current.isEnabled &&
                        current.isVisibleToUser
                    ) {

                        if (
                            targets.none { it == current }
                        ) {
                            targets.add(current)
                        }

                        break
                    }

                    candidate = current.parent
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let {
                    queue.add(it)
                }
            }
        }

        if (queue.isNotEmpty()) return null

        return targets.singleOrNull()
    }

    private fun tryHandleInAppDoorDashIndications(
        root: AccessibilityNodeInfo,
        pkg: String,
        texts: List<String>
    ): Boolean {

        val allowedPackage =
            pkg == "com.doordash.driverapp" ||
                (
                    pkg == "com.dashersim.pro" &&
                    AppPrefs.isPackageAllowedForOffers(
                        applicationContext,
                        pkg,
                        packageName
                    )
                )

        if (!allowedPackage || isActionLocked) {
            return false
        }

        if (root.packageName?.toString() != pkg) {
            return false
        }

        val plan = createRoutePlanPro(texts)
            ?: return false

        if (!routeAutomationEnabledPro(plan.leg)) {
            return false
        }

        if (
            plan.destinationKey in routeAttemptedKeysPro ||
            routeAttemptedKeysPro.size >= 256
        ) {
            return false
        }

        if (
            findExactDirectionsNodePro(root, pkg) == null
        ) {
            return false
        }

        val routeDelayMs = if (
            AppPrefs.isRouteDelayEnabled(applicationContext)
        ) {
            AppPrefs.getRouteDelaySeconds(
                applicationContext
            ).coerceIn(0, 15) * 1000L
        } else {
            0L
        }

        isActionLocked = true

        handler.postDelayed({

            try {

                if (
                    !routeAutomationEnabledPro(plan.leg)
                ) {
                    return@postDelayed
                }

                val freshRoot =
                    rootInActiveWindow ?: return@postDelayed

                if (
                    freshRoot.packageName?.toString() != pkg
                ) {
                    return@postDelayed
                }

                if (
                    !AppPrefs.isPackageAllowedForOffers(
                        applicationContext,
                        pkg,
                        packageName
                    )
                ) {
                    return@postDelayed
                }

                val freshPlan = createRoutePlanPro(
                    collectTexts(freshRoot)
                ) ?: return@postDelayed

                if (freshPlan != plan) {
                    return@postDelayed
                }

                val target =
                    findExactDirectionsNodePro(
                        freshRoot,
                        pkg
                    ) ?: return@postDelayed

                if (
                    plan.destinationKey in
                        routeAttemptedKeysPro
                ) {
                    return@postDelayed
                }

                routeAttemptedKeysPro.add(
                    plan.destinationKey
                )

                val requested = target.performAction(
                    AccessibilityNodeInfo.ACTION_CLICK
                )

                com.dashpilotauto.app.data
                    .RouteTelemetryProRuntime.recordRequest(
                        leg = plan.leg.name,
                        accepted = requested
                    )


                android.util.Log.i(
                    "DashPilotRoutePRO",
                    "leg=${plan.leg} " +
                        "actionRequested=$requested"
                )

            } catch (error: Exception) {

                android.util.Log.w(
                    "DashPilotRoutePRO",
                    "routeError=" +
                        error.javaClass.simpleName
                )

            } finally {

                handler.postDelayed({

                    isActionLocked = false

                    AppPrefs.setBubbleTouchPassthrough(
                        false
                    )

                }, 550L)
            }

        }, routeDelayMs)

        return true
    }


    private fun clearIncompleteOfferPro(reason: String) {
        pendingEval = null
        VoiceCommandController.hasActiveOfferDetected = false
        AutoAcceptRejectOptimizer.resetOfferCycle()
        resetVoiceReadState()

        android.util.Log.i(
            "DashPilotOfferPRO",
            "WAITING_COMPLETE_OFFER: $reason"
        )
    }

    private fun validatePendingOfferPro(
        fingerprint: String
    ): Boolean {

        val pending = pendingEval ?: return false

        if (pending.fingerprint != fingerprint) return false

        if (
            !AppPrefs.isMasterAppActive(applicationContext) ||
            AppPrefs.isBotPaused(applicationContext)
        ) return false

        if (
            pending.shouldAccept &&
            !AppPrefs.isAutoAcceptEnabled(applicationContext)
        ) return false

        if (
            !pending.shouldAccept &&
            !AppPrefs.isAutoRejectStep1Enabled(applicationContext)
        ) return false

        val root = rootInActiveWindow ?: return false

        val pkg = root.packageName?.toString().orEmpty()

        if (!AppPrefs.isPackageAllowedForOffers(
                applicationContext, pkg, packageName
            )
        ) return false

        val texts = collectTexts(root)

        val hasAccept = texts.any {
            it.trim().equals("Aceptar", true) ||
            it.trim().equals("Accept", true)
        }

        val hasReject = texts.any {
            it.trim().equals("Rechazar", true) ||
            it.trim().equals("Decline", true)
        }

        if (!hasAccept || !hasReject) return false

        val payout = extractOfferPayout(texts)
            ?: return false

        val joined = texts.joinToString(" | ")

        val miles = Regex(
            "(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)",
            RegexOption.IGNORE_CASE
        ).find(joined)?.groupValues
            ?.getOrNull(1)?.toDoubleOrNull()
            ?: return false

        val minutes = Regex(
            "(\\d+)\\s*(min|minutos|minutes)",
            RegexOption.IGNORE_CASE
        ).find(joined)?.groupValues
            ?.getOrNull(1)?.toIntOrNull()
            ?: return false

        if (
            !payout.isFinite() ||
            !miles.isFinite() ||
            payout <= 0.0 ||
            miles <= 0.0 ||
            minutes <= 0
        ) return false

        val stops = extractStopsCount(joined)

        val (merchant, _) =
            extractMerchantAndAddress(texts)

        val currentFingerprint =
            "$merchant|$payout|$miles|$minutes|$stops"

        return currentFingerprint == fingerprint
    }

    private fun scheduleDecisionAfterVoice(
        fingerprint: String,
        delayMs: Long,
        block: () -> Unit
    ) {
        if (pendingDecisionFingerprint == fingerprint) return
        pendingDecisionFingerprint = fingerprint
        isActionLocked = true

        fun attempt() {
            if (DashPilotVoiceCopilot.isSpeaking) {
                handler.postDelayed({ attempt() }, 250L)
                return
            }
            if (
                pendingDecisionFingerprint != fingerprint ||
                !validatePendingOfferPro(fingerprint)
            ) {
                isActionLocked = false
                clearIncompleteOfferPro("Oferta cambiada o vencida")
                AppPrefs.setBubbleTouchPassthrough(false)
                return
            }

            pendingDecisionFingerprint = ""
            block()
        }

        if (delayMs <= 0L) {
            attempt()
        } else {
            handler.postDelayed({ attempt() }, delayMs)
        }
    }

    private fun evaluateScreen(root: AccessibilityNodeInfo?) {
        if (root == null) {
            if (packageName == "com.dashpilotauto.app.lab") labStoreWait.reset()
            return
        }
        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (packageName == "com.dashpilotauto.app.lab" && pkg != "com.dashersim.pro") {
            labStoreWait.reset()
        }
        if (pkg.isNotBlank() && pkg != lastSeenPackage) {
            lastSeenPackage = pkg
            AppPrefs.setLastDetectedPackage(pkg)
            AutoAcceptRejectOptimizer.resetOfferCycle()
            pendingEval = null
            resetVoiceReadState()
            VoiceCommandController.hasActiveOfferDetected = false
            AppPrefs.setBubbleTouchPassthrough(false)
        }
        // CHAT_PRO_EARLY_DIAGNOSTIC
        val smartChatTexts = if (
            pkg == (
                if (packageName == "com.dashpilotauto.app.lab") {
                    "com.dashersim.pro"
                } else {
                    "com.doordash.driverapp"
                }
            )
        ) {
            collectTexts(root).also {
                inspectSmartChatPro(root, it)
            }
        } else {
            null
        }

        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName)) {
            if (packageName == "com.dashpilotauto.app.lab") labStoreWait.reset()
            return
        }

        val manualCmd = AppPrefs.consumeManualBubbleAction()
        if (manualCmd == "ACCEPT" || manualCmd == "REJECT") {
            executeSafeManualDecision(root, manualCmd)
            return
        }

        val texts = smartChatTexts ?: collectTexts(root)
        if (packageName == "com.dashpilotauto.app.lab" && pkg == "com.dashersim.pro") {
            if (handleLabAutomation(root, texts)) return
        }
        if (texts.isEmpty()) return

        val syncedAr = syncDetectedArPercent(texts)
        val detectedStore = DynamicMessageResolver.sanitizeStoreName(pendingEval?.merchant)
        val detectedCustFromScreen = run {
            var found = ""
            for (i in texts.indices) {
                val line = texts[i].trim()
                if (listOf("entrega para", "entregar a", "deliver to").any { line.startsWith(it, ignoreCase = true) }) {
                    val inline = line.replace(Regex("^(entrega para|entregar a|deliver to)[:\\s-]*", RegexOption.IGNORE_CASE), "").trim()
                    val cleanInline = DynamicMessageResolver.sanitizeCustomerName(inline)
                    if (cleanInline.isNotEmpty()) { found = cleanInline; break }
                    for (offset in 1..4) {
                        val cleanCand = DynamicMessageResolver.sanitizeCustomerName(texts.getOrNull(i + offset).orEmpty())
                        if (cleanCand.isNotEmpty()) { found = cleanCand; break }
                    }
                    if (found.isNotEmpty()) break
                }
            }
            found
        }
        AppPrefs.updateActiveDeliveryContext(customerName = detectedCustFromScreen, storeName = detectedStore)

        val detectedCode = AccessCodeDetector.extractCode(texts, pendingEval?.address ?: "")
        val customerDelivery = extractCustomerInfoFromDelivery(texts, pendingEval?.address ?: "")
        if (customerDelivery != null) {
            val active = pendingEval
            AppPrefs.enrichAcceptedOrderCustomer(applicationContext, customerDelivery.first, customerDelivery.second)
            AppPrefs.upsertCustomerOrder(
                applicationContext, customerDelivery.first, customerDelivery.second, customerDelivery.third,
                detectedCode, active?.merchant ?: "Tienda", active?.address ?: "Dirección de tienda no detectada",
                active?.payout ?: 0.0, active?.miles ?: 0.0, active?.minutes ?: 0
            )
        }

        com.dashpilotauto.app.engine.DeliveryStageRuntime.observe(
            texts = texts,
            packageName = pkg,
            nowMs = SystemClock.elapsedRealtime()
        )

        val isSearchingOffers = texts.any { it.contains("buscando ofertas", true) || it.contains("buscando pedidos", true) }
        val isConfirmScreen = texts.any { t ->
            val low = t.lowercase()
            low == "rechazar oferta" || low == "confirmar rechazo" || low == "decline offer" || low.contains("¿confirmas que quieres rechazar", true)
        }
        val hasAccept = texts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = texts.any { it.contains("rechazar", true) || it.contains("decline", true) }

        if (isSearchingOffers && !hasAccept && !hasReject && !isConfirmScreen) {
            awaitingStoreRouteAfterAccept = false
            awaitingDeliveryRouteAfterPickup = false
            resetVoiceReadState()
            AppPrefs.clearActiveDeliveryContext()
            resetOrderMessageStages()
            AppPrefs.setBubbleTouchPassthrough(false)
            if (AppPrefs.isPauseWhenSearchingEnabled(applicationContext)) {
                AutoAcceptRejectOptimizer.resetOfferCycle()
                pendingEval = null
                VoiceCommandController.hasActiveOfferDetected = false
                AppPrefs.clearBubbleOffer()
                return
            }
        }

        if (!AppPrefs.isMasterAppActive(applicationContext) || AppPrefs.isBotPaused(applicationContext)) {
            AppPrefs.setBubbleTouchPassthrough(false)
            return
        }

        if (isConfirmScreen) {
            val active = pendingEval
            val arPrefix = syncedAr?.let { "AR $it% • " }.orEmpty()
            if (active != null && active.payout > 0.0) {
                AppPrefs.updateBubbleOffer(true, "ANTES_CAPA_2", active.merchant, active.address.ifBlank { "Dirección pendiente" }, active.payout, active.miles, active.minutes, "RECHAZAR", "${arPrefix}Antes de confirmar rechazo (Capa 2)")
            }
            if (AppPrefs.isAutoRejectStep2Enabled(applicationContext)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastConfirmedRejectMs > 2500L) {
                    isActionLocked = true
                    lastConfirmedRejectMs = now
                    val step2DelayMs = if (AppPrefs.isStep2DelayEnabled(applicationContext)) AppPrefs.getStep2Delay(applicationContext) * 1000L else 0L
                    handler.postDelayed({
                        val clicked = runGestureWithoutBubbleCollision {
                            AutoAcceptRejectOptimizer.clickRejectConfirmStepTwo(rootInActiveWindow ?: root, this@DashPilotAccessibilityService)
                        }
                        if (clicked) {
                            if (active != null && active.payout > 0.0 && active.merchant.isNotBlank()) {
                                AppPrefs.addHistoryRecord(
                                    applicationContext,
                                    OrderHistoryRecord(
                                        System.currentTimeMillis(),
                                        System.currentTimeMillis(),
                                        active.merchant,
                                        active.address.ifBlank { "Sin dirección" },
                                        active.payout,
                                        active.miles,
                                        active.minutes,
                                        false,
                                        if (arPrefix.isNotBlank()) "$arPrefix${active.reason}" else active.reason
                                    )
                                )
                                AppPrefs.updateBubbleOffer(true, "DESPUES_RECHAZO", active.merchant, active.address.ifBlank { "Sin dirección" }, active.payout, active.miles, active.minutes, "RECHAZADO", "${arPrefix}Rechazo confirmado (Capa 2)")
                            }
                            AutoAcceptRejectOptimizer.resetOfferCycle()
                            pendingEval = null
                            resetVoiceReadState()
                            VoiceCommandController.hasActiveOfferDetected = false
                        }
                        handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 650L)
                    }, step2DelayMs)
                }
            }
            return
        }

        if (!hasAccept || !hasReject) {
            handleAdvancedRealTimeSignals(pkg, texts)
            if (tryHandleDoorDashMessages(root, pkg, texts)) return
            if (tryHandleInAppDoorDashIndications(root, pkg, texts)) return
            dismissPopupsIfEnabled(root)
            return
        }

        val joined = texts.joinToString(" | ")
        val payout = extractOfferPayout(texts) ?: run {
            clearIncompleteOfferPro("Pago no detectado")
            return
        }
        val miles = Regex("(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val minutes = Regex("(\\d+)\\s*(min|minutos|minutes)", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        // PRO_COMPLETE_OFFER_GUARD
        if (
            !payout.isFinite() ||
            !miles.isFinite() ||
            payout <= 0.0 ||
            miles <= 0.0 ||
            minutes <= 0
        ) {
            clearIncompleteOfferPro("Metricas incompletas")
            return
        }

        val stops = extractStopsCount(joined)
        val aptFlag = isAptOrBuilding(joined)
        val (merchant, address) = extractMerchantAndAddress(texts)
        if (merchant.isBlank()) return

        val fingerprint = "$merchant|$payout|$miles|$minutes|$stops"
        val isWaitingVoiceSameOffer = voiceReadStartedFingerprint == fingerprint &&
                (voiceReadCompletedFingerprint != fingerprint || DashPilotVoiceCopilot.isSpeaking)
        if (!isWaitingVoiceSameOffer && !AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val dpm = payout / miles
        val minPerMile = if (minutes > 0) minutes.toDouble() / miles else 0.0
        val perStop = payout / stops.coerceAtLeast(1)
        val storeBlacklisted = AppPrefs.isStoreBlacklisted(applicationContext, merchant)
        val addressBlacklisted = AppPrefs.isAddressBlacklisted(applicationContext, "$merchant $address") &&
                AppPrefs.isAutoRejectBlacklistEnabled(applicationContext)
        val isBlacklisted = storeBlacklisted || addressBlacklisted

        val failures = ArrayList<String>()
        if (storeBlacklisted) failures.add("Tienda en Lista Negra ($merchant)")
        else if (addressBlacklisted) failures.add("Cliente/dirección en Lista Negra")
        if (AppPrefs.isMinPayoutFilterEnabled(applicationContext) && payout < AppPrefs.getMinPayout(applicationContext)) failures.add("Pago $${"%.2f".format(payout)} < min")
        if (AppPrefs.isMinDpmFilterEnabled(applicationContext) && dpm < AppPrefs.getMinDpm(applicationContext)) failures.add("$/mi ${"%.2f".format(dpm)} < min")
        if (AppPrefs.isMaxMilesFilterEnabled(applicationContext) && miles > AppPrefs.getMaxMiles(applicationContext)) failures.add("Millas ${"%.1f".format(miles)} > max")
        if (AppPrefs.isMaxTimeFilterEnabled(applicationContext) && minutes > 0 && minutes > AppPrefs.getMaxTime(applicationContext)) failures.add("Tiempo ${minutes}m > max")
        if (AppPrefs.isMaxMinPerMileEnabled(applicationContext) && minPerMile > 0.0 && minPerMile > AppPrefs.getMaxMinPerMile(applicationContext)) failures.add("Ritmo ${"%.1f".format(minPerMile)}m/mi > max")
        if (AppPrefs.isMinPerStopFilterEnabled(applicationContext) && stops > 1 && perStop < AppPrefs.getMinPerStop(applicationContext)) failures.add("Por parada $${"%.2f".format(perStop)} < min")
        if (AppPrefs.isStackSmartFilterEnabled(applicationContext) && stops >= AppPrefs.getStackMinStopsTrigger(applicationContext)) {
            val stackMinPerStop = AppPrefs.getStackMinPerStop(applicationContext).toDouble()
            if (perStop < stackMinPerStop) failures.add("Stack ($stops p): $${"%.2f".format(perStop)}/parada < min")
            val stackMaxMpm = AppPrefs.getStackMaxMpm(applicationContext).toDouble()
            val effectiveStackMpm = if (minutes > 0) (minutes * 0.90) / miles else 0.0
            if (effectiveStackMpm > 0.0 && effectiveStackMpm > stackMaxMpm) failures.add("Ritmo stack ${"%.1f".format(effectiveStackMpm)}m/mi > max")
        }

        val highRateOverride = !isBlacklisted && AppPrefs.isHighRateOverrideEnabled(applicationContext) &&
                dpm >= AppPrefs.getHighRateOverrideDpm(applicationContext).toDouble()
        val shouldAccept = failures.isEmpty() || highRateOverride
        val aptBadge = if (aptFlag && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
        val stackTag = if (stops >= 2) " • Stack ($stops p)" else ""
        val metricsTag = "$${"%.2f".format(dpm)}/mi • ${"%.1f".format(minPerMile)}m/mi$stackTag$aptBadge"
        val reasonText = when {
            failures.isEmpty() -> "Cumple filtros ($metricsTag)"
            highRateOverride -> "Rescate por $/mi ($metricsTag)"
            else -> "$metricsTag • ${failures.joinToString(" • ")}"
        }

        pendingEval = PendingOfferEval(fingerprint, merchant, address, aptFlag, payout, miles, minutes, shouldAccept, reasonText)
        VoiceCommandController.hasActiveOfferDetected = true

        val delaySecs = if (AppPrefs.isStep1DelayEnabled(applicationContext)) AppPrefs.getActionDelay(applicationContext) else 0
        val autoAcc = AppPrefs.isAutoAcceptEnabled(applicationContext)
        val autoRej1 = AppPrefs.isAutoRejectStep1Enabled(applicationContext)
        val arPrefix = syncedAr?.let { "AR $it% • " }.orEmpty()

        AppPrefs.updateBubbleOffer(
            true, "ANTES", merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes,
            if (shouldAccept) "ACEPTAR" else "RECHAZAR", "${arPrefix}Antes (${delaySecs}s): $reasonText"
        )

        if (shouldWaitForOfferVoiceRead(fingerprint, merchant, payout, miles, minutes, dpm)) {
            return
        }

        if (shouldAccept && autoAcc) {
            scheduleDecisionAfterVoice(fingerprint, delaySecs * 1000L) {

                val freshRootPro = rootInActiveWindow

                if (freshRootPro == null) {
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                    return@scheduleDecisionAfterVoice
                }

                val clicked = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickAcceptButton(freshRootPro, this@DashPilotAccessibilityService)
                }
                if (clicked) {
                    awaitingStoreRouteAfterAccept = true
                    sentArriveStoreMsg = false; sentAfterConfirmMsg = false; sentBeforeDeliveryMsg = false
                    val currentCust = AppPrefs.activeCustomerName.value.trim()
                    val bubbleAddrWithCust = if (currentCust.isNotBlank()) "Cliente: $currentCust • ${address.ifBlank { "Sin dirección" }}" else address.ifBlank { "Sin dirección" }
                    AppPrefs.addHistoryRecord(applicationContext, OrderHistoryRecord(System.currentTimeMillis(), System.currentTimeMillis(), merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes, true, reasonText, currentCust, address.ifBlank { "Sin dirección" }))
                    val newAccumulatedSum = AppPrefs.historyRecords.value.filter { it.accepted }.sumOf { it.payout } + payout
                    speakVerdictOnlyV3247(true, newAccumulatedSum)
                    AppPrefs.updateBubbleOffer(true, "DESPUES", merchant, bubbleAddrWithCust, payout, miles, minutes, "ACEPTADO", "${arPrefix}Aceptado • Acum: $${"%.2f".format(newAccumulatedSum)}")
                    AutoAcceptRejectOptimizer.resetOfferCycle()
                }
                handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 650L)
            }
        } else if (!shouldAccept && autoRej1) {
            scheduleDecisionAfterVoice(fingerprint, delaySecs * 1000L) {

                val freshRootPro = rootInActiveWindow

                if (freshRootPro == null) {
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                    return@scheduleDecisionAfterVoice
                }

                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickRejectStepOne(freshRootPro, this@DashPilotAccessibilityService)
                }
                speakVerdictOnlyV3247(false)
                AppPrefs.updateBubbleOffer(true, "DESPUES_CAPA_1", merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes, "RECHAZADO", "${arPrefix}Rechazado automáticamente • $reasonText")
                handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 450L)
            }
        } else {
            AppPrefs.updateBubbleOffer(true, "DESPUES", merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes, if (shouldAccept) "ACEPTAR (SIN AUTO)" else "RECHAZAR (SIN AUTO)", "${arPrefix}Evaluada: $reasonText")
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }

    private fun speakVerdictOnlyV3247(accepted: Boolean, accumulatedTotal: Double? = null) {
        if (!AppPrefs.isAutoReadVoiceEnabled(applicationContext) || AppPrefs.bubbleSilentAllFlow.value) return
        val totalToReport = accumulatedTotal ?: AppPrefs.historyRecords.value.filter { it.accepted }.sumOf { it.payout }
        val verdictMsg = if (accepted) {
            String.format(Locale("es", "US"), "Orden aceptada. Acumulado: %.2f dólares.", totalToReport)
        } else {
            "Orden rechazada."
        }
        DashPilotVoiceCopilot.speak(applicationContext, verdictMsg, force = true)
    }
}
