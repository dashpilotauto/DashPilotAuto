package com.dashpilotauto.app.service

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
import com.dashpilotauto.app.data.DashPilotStateHolder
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

    private fun isVoiceOrChatBusy(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val voiceListening = runCatching { VoiceCommandEngine.isListening.value }.getOrDefault(false)
        val recentChatDispatch = (nowElapsedMs - lastMessageDispatchMs) < 1200L
        return voiceListening || recentChatDispatch
    }

    private val scanRunnable = object : Runnable {
        override fun run() {
            val manualTrigger = AppPrefs.manualScanTrigger.value
            if (manualTrigger != lastManualScanSeen) {
                lastManualScanSeen = manualTrigger
                AutoAcceptRejectOptimizer.resetOfferCycle()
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
            handler.post {
                executeSafeManualDecision(rootInActiveWindow, "ACCEPT")
            }
        }
        VoiceCommandController.onRejectOffer = {
            handler.post {
                executeSafeManualDecision(rootInActiveWindow, "REJECT")
            }
        }
        VoiceCommandController.onSendArrivalMessage = {
            handler.post {
                val rootNow = rootInActiveWindow
                val pkgNow = rootNow?.packageName?.toString().orEmpty()
                val msg = defaultMessageForStage(MessageStage.ARRIVE_STORE)
                if (rootNow != null && pkgNow.isNotBlank()) {
                    pasteAndSendInDoorDashChat(rootNow, msg, "VOICE_ARRIVAL")
                } else {
                    AppPrefs.queueBubbleManualMessage(
                        AppPrefs.formatMessageForCurrentContext(applicationContext, msg)
                    )
                }
            }
        }
        VoiceCommandController.onPauseAutoclick = {
            handler.post {
                AppPrefs.setBotPaused(applicationContext, true)
            }
        }
        VoiceCommandController.onResumeAutoclick = {
            handler.post {
                AppPrefs.setBotPaused(applicationContext, false)
            }
        }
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
        AppPrefs.init(applicationContext)
        DashPilotVoiceCopilot.init(applicationContext)
        AppPrefs.setBubbleTouchPassthrough(false)
        bindVoiceControllerCallbacks()
        handler.post(scanRunnable)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        handler.removeCallbacksAndMessages(null)
        AppPrefs.setBubbleTouchPassthrough(false)
        isActionLocked = false
        pendingEval = null
        awaitingStoreRouteAfterAccept = false
        clearVoiceControllerCallbacks()
        return super.onUnbind(intent)
    }

    private fun executeSafeManualDecision(
        root: AccessibilityNodeInfo?,
        action: String
    ): Boolean {
        val activeRoot = root ?: rootInActiveWindow ?: return false
        val activePkg = activeRoot.packageName?.toString().orEmpty()
        if (activePkg.isBlank()) return false
        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, activePkg, packageName)) {
            return false
        }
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

    override fun onInterrupt() {
        AppPrefs.setBubbleTouchPassthrough(false)
    }

    private fun runGestureWithoutBubbleCollision(action: () -> Boolean): Boolean {
        AppPrefs.setBubbleTouchPassthrough(true)
        val result = try {
            action()
        } catch (_: Exception) {
            false
        }
        handler.postDelayed({
            AppPrefs.setBubbleTouchPassthrough(false)
        }, 300L)
        return result
    }

    private fun dismissPopupsIfEnabled(root: AccessibilityNodeInfo): Boolean {
        if (!AppPrefs.isDismissPopupsEnabled(applicationContext)) return false
        val labels = listOf("ahora no", "no gracias", "descartar", "not now")
        val node = AutoAcceptRejectOptimizer.findNodeByLabels(root, labels) ?: return false
        return runGestureWithoutBubbleCollision {
            AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node)
        }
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
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            } catch (_: Exception) {}
        }
        return list
    }

    private fun extractOfferPayout(texts: List<String>): Double? {
        val candidateLines = texts.filterNot { line ->
            line.contains("este dash", ignoreCase = true) ||
                    line.contains("ganancias garantizadas", ignoreCase = true) ||
                    line.contains("propina", ignoreCase = true)
        }
        for (line in candidateLines) {
            val m = Regex("\\$\\s*(\\d+(?:\\.\\d{1,2})?)").find(line)
            val value = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (value != null && value > 0.0 && value < 500.0) {
                return value
            }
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

    private fun isAptOrBuilding(joined: String): Boolean {
        return joined.contains("apt", ignoreCase = true) ||
                joined.contains("suite", ignoreCase = true) ||
                joined.contains("edificio", ignoreCase = true) ||
                joined.contains("apartamento", ignoreCase = true) ||
                joined.contains("bldg", ignoreCase = true) ||
                joined.contains("unit", ignoreCase = true)
    }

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
            line.contains("apt", ignoreCase = true) ||
                    line.contains("suite", ignoreCase = true) ||
                    line.contains("edificio", ignoreCase = true) ||
                    line.contains("apartamento", ignoreCase = true) ||
                    line.contains("bldg", ignoreCase = true) ||
                    line.contains("unit", ignoreCase = true) ||
                    line.contains("código", ignoreCase = true) ||
                    line.contains("codigo", ignoreCase = true) ||
                    line.contains("gate", ignoreCase = true) ||
                    line.contains("pin", ignoreCase = true) ||
                    line.contains("acceso", ignoreCase = true) ||
                    line.contains("#")
        }
        val baseAddr = (addressLines.firstOrNull() ?: fallbackAddress).ifBlank { "Dirección pendiente" }
        val extraDetail = detailLines.firstOrNull { !baseAddr.contains(it, ignoreCase = true) && it != customerName && it.length < 45 }
        val fullCustomerAddr = if (!extraDetail.isNullOrBlank()) "$baseAddr • $extraDetail" else baseAddr
        val dwellingHint = (detailLines + addressLines).joinToString(" | ")
        return Triple(customerName, fullCustomerAddr, dwellingHint)
    }

    private fun clickSendButtonIfPresent(rootNode: AccessibilityNodeInfo?): Boolean {
        if (rootNode == null) return false
        val sendBtn = AutoAcceptRejectOptimizer.findNodeByLabels(
            rootNode,
            listOf("enviar", "send", "enviar mensaje", "send message", "enviar chat", "send chat")
        ) ?: return false
        return runGestureWithoutBubbleCollision {
            clickNodeOrCenterBounds(sendBtn)
        }
    }

    private fun writeTextToEditNode(editNode: AccessibilityNodeInfo, messageText: String): Boolean {
        return try {
            editNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, messageText)
            }
            editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (_: Exception) {
            false
        }
    }

    private fun pasteAndSendInDoorDashChat(root: AccessibilityNodeInfo, rawMessageText: String, stageTag: String) {
        val messageText = AppPrefs.formatMessageForCurrentContext(applicationContext, rawMessageText)
        if (messageText.isBlank()) return
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilot", messageText))
        } catch (_: Exception) {}

        val currentRoot = rootInActiveWindow ?: root
        val editNode = findEditableChatField(currentRoot)
        if (editNode != null) {
            val setOk = writeTextToEditNode(editNode, messageText)
            if (setOk && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                handler.postDelayed({
                    clickSendButtonIfPresent(rootInActiveWindow ?: currentRoot)
                }, 450L)
            }
            return
        }

        val msgButton = AutoAcceptRejectOptimizer.findNodeByLabels(
            currentRoot,
            listOf("mensaje", "message", "chat", "enviar mensaje", "text", "sms")
        )
        if (msgButton != null) {
            runGestureWithoutBubbleCollision {
                clickNodeOrCenterBounds(msgButton)
            }
            handler.postDelayed({
                val chatRoot = rootInActiveWindow ?: return@postDelayed
                val inputBox = findEditableChatField(chatRoot) ?: return@postDelayed
                val ok = writeTextToEditNode(inputBox, messageText)
                if (ok && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                    handler.postDelayed({
                        clickSendButtonIfPresent(rootInActiveWindow ?: chatRoot)
                    }, 500L)
                }
            }, 900L)
        }
    }

    private fun findEditableChatField(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            try {
                val cls = node.className?.toString().orEmpty()
                if (node.isEditable || cls.contains("EditText", ignoreCase = true)) {
                    return node
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun ensureOrderSession(merchantHint: String, customerHint: String) {
        if (currentOrderSessionKey.isBlank()) {
            val cleanM = merchantHint.trim().lowercase()
            val cleanC = customerHint.trim().lowercase()
            val seedKey = listOf(cleanM, cleanC).filter { it.isNotBlank() }.joinToString("|")
            currentOrderSessionKey = if (seedKey.isNotBlank()) seedKey else "active_order_session"
            val persisted = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
            sentStagesForOrder.clear()
            sentStagesForOrder.addAll(persisted)
            sentArriveStoreMsg = sentStagesForOrder.contains(MessageStage.ARRIVE_STORE.name)
            sentAfterConfirmMsg = sentStagesForOrder.contains(MessageStage.AFTER_CONFIRM_ORDER.name)
            sentBeforeDeliveryMsg = sentStagesForOrder.contains(MessageStage.BEFORE_DELIVERY.name)
        }
    }

    private fun resetOrderMessageStages() {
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
            Regex("(?:cliente|customer|entrega para|entregar a|deliver to|pedido para|recoger pedido de)\\s*[:\\-]?\\s*([A-Za-zÁÉÍÓÚÜÑáéíóúüñ][A-Za-zÁÉÍÓÚÜÑáéíóúüñ .'-]{1,34})", RegexOption.IGNORE_CASE)
        )
        for (i in texts.indices) {
            val rawLine = texts[i].trim()
            for (pat in patterns) {
                val match = pat.find(rawLine)
                val candidate = match?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) {
                    return candidate.substringBefore("\n").trim()
                }
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "entrega para" || lowLine == "entregar a" || lowLine == "deliver to" || lowLine == "cliente") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) {
                    return nextLine
                }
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
                val match = pat.find(rawLine)
                val candidate = match?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) {
                    return candidate.substringBefore("\n").trim()
                }
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "recoger en" || lowLine == "recoger desde" || lowLine == "pickup at" || lowLine == "pick up from") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) {
                    return nextLine
                }
            }
        }
        if (fallbackMerchant.isNotBlank() && !isNoiseScreenToken(fallbackMerchant)) {
            return fallbackMerchant.trim()
        }
        for (line in texts) {
            val trimmed = line.trim()
            if (!isNoiseScreenToken(trimmed) && !trimmed.contains(",") && trimmed.any { it.isLetter() }) {
                return trimmed
            }
        }
        return ""
    }

    private fun handleAdvancedRealTimeSignals(pkg: String, texts: List<String>) {
        val now = SystemClock.elapsedRealtime()
        if (pkg == "com.doordash.driverapp" || pkg == "com.dashersim.pro") {
            lastDoorDashForegroundMs = now
        }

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
            if (storeArrivalStartedMs == 0L) {
                storeArrivalStartedMs = now
            } else if (!sentStoreWaitAlertForSession) {
                val waitLimitMs = DashPilotAdvancedStore.getStoreWaitMinutes(applicationContext) * 60_000L
                if (now - storeArrivalStartedMs >= waitLimitMs) {
                    sentStoreWaitAlertForSession = true
                    val cust = AppPrefs.activeCustomerName.value.ifBlank { "cliente" }
                    val store = AppPrefs.activeStoreName.value.ifBlank { "el restaurante" }
                    val waitMsg = "Hola $cust, sigo esperando en $store porque tienen algo de demora con tu pedido. Te aviso en cuanto salga."
                    AppPrefs.queueBubbleManualMessage(waitMsg)
                    if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                        DashPilotVoiceCopilot.speak(applicationContext, "Tiempo de espera cumplido en $store. Mensaje de demora preparado.")
                    }
                }
            }
        } else if (currentDeliveryStageName != MessageStage.ARRIVE_STORE.name) {
            storeArrivalStartedMs = 0L
        }

        if (DashPilotAdvancedStore.isAutoStopOnGoalEnabled(applicationContext) && AppPrefs.isMasterAppActive(applicationContext)) {
            val goal = AppPrefs.getDailyEarningsGoal(applicationContext)
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val todayStart = cal.timeInMillis
            val todaySum = AppPrefs.historyRecords.value
                .filter { it.accepted && it.timestampMs >= todayStart }
                .sumOf { it.payout }
            if (todaySum >= goal) {
                AppPrefs.setMasterAppActive(applicationContext, false)
                if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                    DashPilotVoiceCopilot.speak(applicationContext, "Meta diaria alcanzada. Sistema apagado automáticamente.", force = true)
                }
            }
        }
    }

    private fun tryAutoClickDirectionsButton(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isTargetPkg = pkg == "com.doordash.driverapp" ||
                (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isTargetPkg) return false
        if (!DashPilotAdvancedStore.isAutoDirectionsEnabled(applicationContext)) return false
        if (autoClickedDirectionsForOrder) return false

        val now = SystemClock.elapsedRealtime()
        if (now - lastDirectionsClickMs < 2500L) return false

        val isOfferCard = texts.any { it.equals("Aceptar", true) || it.equals("Accept", true) }
        val routeAlreadyStarted = texts.any {
            it.contains("ruta iniciada", true) || it.contains("route started", true) || it.contains("en ruta", true)
        }
        if (isOfferCard || routeAlreadyStarted) return false

        val hasDirectionsBtn = texts.any {
            it.equals("Indicaciones", true) || it.equals("Directions", true) || it.equals("Navegar", true)
        }
        if (!hasDirectionsBtn) return false

        val dirNode = AutoAcceptRejectOptimizer.findNodeByLabels(
            root,
            listOf("indicaciones", "directions", "navegar", "navigate")
        ) ?: return false

        autoClickedDirectionsForOrder = true
        lastDirectionsClickMs = now
        isActionLocked = true
        val clicked = runGestureWithoutBubbleCollision {
            clickNodeOrCenterBounds(dirNode)
        }
        handler.postDelayed({
            isActionLocked = false
            AppPrefs.setBubbleTouchPassthrough(false)
        }, 950L)
        return clicked
    }

    private fun defaultMessageForStage(stage: MessageStage): String {
        return when (stage) {
            MessageStage.ARRIVE_STORE -> "Hola {cliente}, ya llegué a {tienda} y estoy revisando tu pedido."
            MessageStage.AFTER_CONFIRM_ORDER -> "Hola {cliente}, ya recogí tu orden en {tienda} y voy en camino."
            MessageStage.BEFORE_DELIVERY -> "Hola {cliente}, estoy llegando a tu ubicación con tu pedido de {tienda}."
            else -> ""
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
            handler.postDelayed({
                isActionLocked = false
                AppPrefs.setBubbleTouchPassthrough(false)
            }, 1100L)
            return true
        }

        if (!AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) return false

        val detectedCust = extractCustomerNameSmart(texts)
        val detectedStore = extractStoreNameSmart(texts, pendingEval?.merchant.orEmpty())
        AppPrefs.setDetectedCustomerAndStore(detectedCust, detectedStore)
        val activeStore = detectedStore.ifBlank { AppPrefs.activeStoreName.value.ifBlank { pendingEval?.merchant.orEmpty() } }
        val activeCust = detectedCust.ifBlank { AppPrefs.activeCustomerName.value }
        ensureOrderSession(activeStore, activeCust)

        val hasStoreCue = texts.any {
            it.contains("llegué a la tienda", true) ||
                    it.contains("llegaste a la tienda", true) ||
                    it.contains("recoger pedido", true) ||
                    it.contains("recoger antes de", true) ||
                    it.contains("confirmar recogida", true) ||
                    it.contains("arrived at store", true) ||
                    it.contains("confirm pickup", true)
        }
        val hasCustomerDeliveryCue = texts.any {
            it.contains("entrega para", true) ||
                    it.contains("entregar a", true) ||
                    it.contains("deliver to", true) ||
                    it.contains("en camino al cliente", true)
        }
        val hasBeforeDropoffCue = texts.any {
            it.contains("completar entrega", true) ||
                    it.contains("finalizar entrega", true) ||
                    it.contains("tomar foto", true) ||
                    it.contains("complete delivery", true)
        }

        val detectedStage = when {
            hasBeforeDropoffCue -> MessageStage.BEFORE_DELIVERY
            hasCustomerDeliveryCue -> MessageStage.AFTER_CONFIRM_ORDER
            hasStoreCue -> MessageStage.ARRIVE_STORE
            else -> queuedStageToSend
        } ?: return false

        currentDeliveryStageName = detectedStage.name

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
        val isEarlyStage = detectedStage.ordinal <= 2
        if (!stageEnabled && !isEarlyStage) return false

        val tplBody = AppPrefs.getActiveTemplateForStage(applicationContext, detectedStage)?.body
            ?.trim()
            .orEmpty()
            .ifBlank { defaultMessageForStage(detectedStage) }
        if (tplBody.isBlank()) return false

        val hasChatUiNow = findEditableChatField(root) != null ||
                AutoAcceptRejectOptimizer.findNodeByLabels(
                    root,
                    listOf("mensaje", "message", "chat", "enviar mensaje", "sms")
                ) != null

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
        when (detectedStage) {
            MessageStage.ARRIVE_STORE -> sentArriveStoreMsg = true
            MessageStage.AFTER_CONFIRM_ORDER -> sentAfterConfirmMsg = true
            MessageStage.BEFORE_DELIVERY -> sentBeforeDeliveryMsg = true
            else -> Unit
        }

        isActionLocked = true
        lastMessageDispatchMs = now
        handler.postDelayed({
            pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tplBody, "STAGE_${detectedStage.name}")
            handler.postDelayed({
                isActionLocked = false
                AppPrefs.setBubbleTouchPassthrough(false)
            }, 1000L)
        }, delaySeconds * 1000L)

        return true
    }

    private fun clickNodeOrCenterBounds(node: AccessibilityNodeInfo): Boolean {
        if (AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node)) {
            return true
        }
        var current: AccessibilityNodeInfo? = node
        for (i in 0..3) {
            if (current == null) break
            if (current.isClickable) {
                try {
                    val nodeText = (current.text ?: current.contentDescription ?: "").toString().lowercase()
                    val allowed = if (nodeText.contains("indicaciones") || nodeText.contains("directions")) {
                        val now = System.currentTimeMillis()
                        if (now - lastIndicacionesClick > 20000L) {
                            lastIndicacionesClick = now
                            true
                        } else {
                            false
                        }
                    } else {
                        true
                    }
                    if (allowed && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                } catch (_: Exception) {}
            }
            current = current.parent
        }
        val rect = Rect()
        try {
            node.getBoundsInScreen(rect)
        } catch (_: Exception) {
            return false
        }
        if (rect.width() <= 0 || rect.height() <= 0) return false
        val cx = rect.centerX().toFloat()
        val cy = rect.centerY().toFloat()
        val path = AndroidPath().apply { moveTo(cx, cy) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 70L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return try {
            dispatchGesture(gesture, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun tryHandleInAppDoorDashIndications(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isRouteCapablePkg = pkg == "com.doordash.driverapp" ||
                (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isRouteCapablePkg) return false

        val now = SystemClock.elapsedRealtime()
        VoiceCommandController.hasActiveOfferDetected = pendingEval != null
        val active = pendingEval

        val isOfferCard = texts.any {
            it.equals("aceptar", true) || it.equals("accept", true) ||
                    it.contains("aceptar orden", true) || it.contains("accept offer", true)
        } && texts.any {
            it.equals("rechazar", true) || it.equals("decline", true) ||
                    it.contains("rechazar orden", true) || it.contains("decline offer", true)
        }
        if (isOfferCard) return false

        val isConfirmRejectScreen = texts.any { t ->
            val low = t.lowercase()
            low == "rechazar oferta" || low == "confirmar rechazo" ||
                    low == "decline offer" || low.contains("¿confirmas que quieres rechazar", true)
        }
        if (isConfirmRejectScreen) return false

        val indicationsNode = AutoAcceptRejectOptimizer.findNodeByLabels(
            root,
            listOf(
                "indicaciones", "directions", "direcciones",
                "empezar la ruta", "start route", "ir a la tienda", "navegar a la tienda", "ruta a entrega", "navigate", "navegar", "start navigation", "ruta"
            )
        ) ?: return false

        val isDeliveringToCustomer = texts.any {
            it.contains("entrega para", ignoreCase = true) ||
                    it.contains("entregar a", ignoreCase = true) ||
                    it.contains("deliver to", ignoreCase = true) ||
                    it.contains("déjalo en la puerta", ignoreCase = true) ||
                    it.contains("apt./suite", ignoreCase = true) ||
                    it.contains("apt./ suite", ignoreCase = true) ||
                    it.contains("completar entrega", ignoreCase = true) ||
                    it.contains("finalizar entrega", ignoreCase = true)
        }

        if (isDeliveringToCustomer) {
            awaitingDeliveryRouteAfterPickup = true
            awaitingStoreRouteAfterAccept = false
        }

        val routeDelayMs = if (AppPrefs.isRouteDelayEnabled(applicationContext)) {
            AppPrefs.getRouteDelaySeconds(applicationContext) * 1000L
        } else {
            0L
        }

        val shouldGoToStore = !isDeliveringToCustomer &&
                AppPrefs.isStoreDirectionsAutoEnabled(applicationContext) &&
                (awaitingStoreRouteAfterAccept || active?.shouldAccept == true) &&
                (now - lastStoreRouteClickMs) > 2200L

        if (shouldGoToStore) {
            isActionLocked = true
            lastStoreRouteClickMs = now
            handler.postDelayed({
                val targetRoot = rootInActiveWindow ?: root
                val btn = AutoAcceptRejectOptimizer.findNodeByLabels(
                    targetRoot,
                    listOf("indicaciones", "directions", "direcciones", "empezar la ruta", "start route", "ir a la tienda", "navegar a la tienda", "ruta a entrega", "navigate", "navegar", "start navigation", "ruta")
                ) ?: indicationsNode
                val ok = runGestureWithoutBubbleCollision {
                    clickNodeOrCenterBounds(btn)
                }
                if (ok) {
                    awaitingStoreRouteAfterAccept = false
                    if (active != null && active.payout > 0.0) {
                        AppPrefs.updateBubbleOffer(
                            hasOffer = true,
                            phase = "INDICACIONES_TIENDA",
                            merchant = active.merchant,
                            address = active.address.ifBlank { "Ruta a tienda" },
                            payout = active.payout,
                            miles = active.miles,
                            minutes = active.minutes,
                            verdict = "INDICACIONES TIENDA",
                            statusSummary = "Indicaciones activadas hacia la tienda",
                            autoExpand = false
                        )
                    }
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 550L)
            }, routeDelayMs)
            return true
        }

        val shouldDeliverToCustomer = (isDeliveringToCustomer || awaitingDeliveryRouteAfterPickup) &&
                AppPrefs.isPickupRouteAutoEnabled(applicationContext) &&
                (now - lastPickupRouteClickMs) > 2200L

        if (shouldDeliverToCustomer) {
            isActionLocked = true
            lastPickupRouteClickMs = now
            handler.postDelayed({
                val targetRoot = rootInActiveWindow ?: root
                val btn = AutoAcceptRejectOptimizer.findNodeByLabels(
                    targetRoot,
                    listOf("indicaciones", "directions", "direcciones", "navigate", "navegar", "ruta")
                ) ?: indicationsNode
                val ok = runGestureWithoutBubbleCollision {
                    clickNodeOrCenterBounds(btn)
                }
                if (ok) {
                    awaitingDeliveryRouteAfterPickup = false
                    if (active != null && active.payout > 0.0) {
                        val aptTag = if (active.isAptOrBuilding && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
                        AppPrefs.updateBubbleOffer(
                            hasOffer = true,
                            phase = "INDICACIONES_ENTREGA",
                            merchant = active.merchant,
                            address = active.address.ifBlank { "Ruta al cliente" },
                            payout = active.payout,
                            miles = active.miles,
                            minutes = active.minutes,
                            verdict = "LLEVANDO ORDEN",
                            statusSummary = "Indicaciones activas para llevar la orden$aptTag",
                            autoExpand = false
                        )
                    }
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 550L)
            }, routeDelayMs)
            return true
        }

        return false
    }

    private fun evaluateScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (pkg.isNotBlank() && pkg != lastSeenPackage) {
            lastSeenPackage = pkg
            AppPrefs.setLastDetectedPackage(pkg)
            AutoAcceptRejectOptimizer.resetOfferCycle()
            pendingEval = null
            VoiceCommandController.hasActiveOfferDetected = false
            AppPrefs.setBubbleTouchPassthrough(false)
        }
        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName)) return

        val manualCmd = AppPrefs.consumeManualBubbleAction()
        if (manualCmd != null) {
            when (manualCmd) {
                "ACCEPT", "REJECT" -> {
                    executeSafeManualDecision(root, manualCmd)
                    return
                }
            }
        }

        val texts = collectTexts(root)
        if (texts.isEmpty()) return

        val detectedStore = DynamicMessageResolver.sanitizeStoreName(pendingEval?.merchant)
        val detectedCustFromScreen = run {
            var found = ""
            for (i in texts.indices) {
                val line = texts[i].trim()
                if (line.equals("entrega para", ignoreCase = true) ||
                    line.startsWith("entrega para", ignoreCase = true) ||
                    line.startsWith("entregar a", ignoreCase = true) ||
                    line.startsWith("deliver to", ignoreCase = true)
                ) {
                    val inline = line.replace(Regex("^(entrega para|entregar a|deliver to)[:\\s-]*", RegexOption.IGNORE_CASE), "").trim()
                    val cleanInline = DynamicMessageResolver.sanitizeCustomerName(inline)
                    if (cleanInline.isNotEmpty()) {
                        found = cleanInline
                        break
                    }
                    for (offset in 1..4) {
                        val cand = texts.getOrNull(i + offset).orEmpty()
                        val cleanCand = DynamicMessageResolver.sanitizeCustomerName(cand)
                        if (cleanCand.isNotEmpty()) {
                            found = cleanCand
                            break
                        }
                    }
                    if (found.isNotEmpty()) break
                }
            }
            found
        }
        AppPrefs.updateActiveDeliveryContext(
            customerName = detectedCustFromScreen,
            storeName = detectedStore
        )

        val detectedCode = AccessCodeDetector.extractCode(texts, pendingEval?.address ?: "")
        val customerDelivery = extractCustomerInfoFromDelivery(texts, pendingEval?.address ?: "")
        if (customerDelivery != null) {
            val active = pendingEval
            AppPrefs.enrichAcceptedOrderCustomer(
                context = applicationContext,
                customerName = customerDelivery.first,
                customerAddress = customerDelivery.second
            )
            AppPrefs.upsertCustomerOrder(
                context = applicationContext,
                customerName = customerDelivery.first,
                customerAddress = customerDelivery.second,
                dwellingHintText = customerDelivery.third,
                detectedAccessCode = detectedCode,
                storeName = active?.merchant ?: "Tienda",
                storeAddress = active?.address ?: "Dirección de tienda no detectada",
                payout = active?.payout ?: 0.0,
                miles = active?.miles ?: 0.0,
                minutes = active?.minutes ?: 0
            )
        }

        val isSearchingOffers = texts.any {
            it.contains("buscando ofertas", ignoreCase = true) ||
                    it.contains("buscando pedidos", ignoreCase = true)
        }

        val isConfirmScreen = texts.any { t ->
            val low = t.lowercase()
            low == "rechazar oferta" || low == "confirmar rechazo" ||
                    low == "decline offer" || low.contains("¿confirmas que quieres rechazar", true)
        }

        val hasAccept = texts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = texts.any { it.contains("rechazar", true) || it.contains("decline", true) }

        if (isSearchingOffers && !hasAccept && !hasReject && !isConfirmScreen) {
            awaitingStoreRouteAfterAccept = false
            awaitingDeliveryRouteAfterPickup = false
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
            if (active != null && active.payout > 0.0) {
                AppPrefs.updateBubbleOffer(
                    hasOffer = true,
                    phase = "ANTES_CAPA_2",
                    merchant = active.merchant,
                    address = active.address.ifBlank { "Dirección pendiente" },
                    payout = active.payout,
                    miles = active.miles,
                    minutes = active.minutes,
                    verdict = "RECHAZAR",
                    statusSummary = "Antes de confirmar rechazo (Capa 2)"
                )
            }
            if (AppPrefs.isAutoRejectStep2Enabled(applicationContext)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastConfirmedRejectMs > 2500L) {
                    isActionLocked = true
                    lastConfirmedRejectMs = now
                    val step2DelayMs = if (AppPrefs.isStep2DelayEnabled(applicationContext)) {
                        AppPrefs.getStep2Delay(applicationContext) * 1000L
                    } else {
                        0L
                    }
                    handler.postDelayed({
                        val clicked = runGestureWithoutBubbleCollision {
                            AutoAcceptRejectOptimizer.clickRejectConfirmStepTwo(
                                rootInActiveWindow ?: root,
                                this@DashPilotAccessibilityService
                            )
                        }
                        if (clicked) {
                            if (active != null && active.payout > 0.0 && active.merchant.isNotBlank()) {
                                AppPrefs.addHistoryRecord(
                                    applicationContext,
                                    OrderHistoryRecord(
                                        id = System.currentTimeMillis(),
                                        timestampMs = System.currentTimeMillis(),
                                        merchant = active.merchant,
                                        address = active.address.ifBlank { "Sin dirección" },
                                        payout = active.payout,
                                        miles = active.miles,
                                        minutes = active.minutes,
                                        accepted = false,
                                        reason = active.reason
                                    )
                                )
                                AppPrefs.updateBubbleOffer(
                                    hasOffer = true,
                                    phase = "DESPUES_RECHAZO",
                                    merchant = active.merchant,
                                    address = active.address.ifBlank { "Sin dirección" },
                                    payout = active.payout,
                                    miles = active.miles,
                                    minutes = active.minutes,
                                    verdict = "RECHAZADO",
                                    statusSummary = "Rechazo confirmado (Capa 2)"
                                )
                            }
                            AutoAcceptRejectOptimizer.resetOfferCycle()
                            pendingEval = null
                            VoiceCommandController.hasActiveOfferDetected = false
                        }
                        handler.postDelayed({
                            isActionLocked = false
                            AppPrefs.setBubbleTouchPassthrough(false)
                        }, 650L)
                    }, step2DelayMs)
                }
            }
            return
        }

        if (!hasAccept || !hasReject) {
            handleAdvancedRealTimeSignals(pkg, texts)
            if (!isActionLocked && tryAutoClickDirectionsButton(root, pkg, texts)) {
                handler.postDelayed({ isActionLocked = false }, 750L)
                return
            }
            if (tryHandleDoorDashMessages(root, pkg, texts)) return
            if (tryHandleInAppDoorDashIndications(root, pkg, texts)) return
            dismissPopupsIfEnabled(root)
            return
        }

        val joined = texts.joinToString(" | ")
        val payout = extractOfferPayout(texts) ?: return
        val milesMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)", RegexOption.IGNORE_CASE).find(joined)
        val timeMatch = Regex("(\\d+)\\s*(min|minutos|minutes)", RegexOption.IGNORE_CASE).find(joined)

        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val minutes = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        if (payout <= 0.0 || miles <= 0.0) return

        val stops = extractStopsCount(joined)
        val aptFlag = isAptOrBuilding(joined)
        val (merchant, address) = extractMerchantAndAddress(texts)
        if (merchant.isBlank()) return

        val fingerprint = "$merchant|$payout|$miles|$minutes|$stops"
        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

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
        if (AppPrefs.isMinPayoutFilterEnabled(applicationContext)) {
            val minP = AppPrefs.getMinPayout(applicationContext).toDouble()
            if (payout < minP) failures.add("Pago $${"%.2f".format(payout)} < $${"%.2f".format(minP)}")
        }
        if (AppPrefs.isMinDpmFilterEnabled(applicationContext)) {
            val minD = AppPrefs.getMinDpm(applicationContext).toDouble()
            if (dpm < minD) failures.add("$/mi ${"%.2f".format(dpm)} < ${"%.2f".format(minD)}")
        }
        if (AppPrefs.isMaxMilesFilterEnabled(applicationContext)) {
            val maxMi = AppPrefs.getMaxMiles(applicationContext).toDouble()
            if (miles > maxMi) failures.add("Millas ${"%.1f".format(miles)} > ${"%.1f".format(maxMi)}")
        }
        if (AppPrefs.isMaxTimeFilterEnabled(applicationContext) && minutes > 0) {
            val maxMin = AppPrefs.getMaxTime(applicationContext)
            if (minutes > maxMin) failures.add("Tiempo ${minutes}m > ${maxMin}m")
        }
        if (AppPrefs.isMaxMinPerMileEnabled(applicationContext) && minPerMile > 0.0) {
            val maxMpm = AppPrefs.getMaxMinPerMile(applicationContext).toDouble()
            if (minPerMile > maxMpm) failures.add("Ritmo ${"%.1f".format(minPerMile)}m/mi > ${"%.1f".format(maxMpm)}")
        }
        if (AppPrefs.isMinPerStopFilterEnabled(applicationContext) && stops > 1) {
            val minStop = AppPrefs.getMinPerStop(applicationContext).toDouble()
            if (perStop < minStop) failures.add("Por parada $${"%.2f".format(perStop)} < $${"%.2f".format(minStop)}")
        }
        if (AppPrefs.isStackSmartFilterEnabled(applicationContext)) {
            val minStopsTrigger = AppPrefs.getStackMinStopsTrigger(applicationContext)
            if (stops >= minStopsTrigger) {
                val stackMinPerStop = AppPrefs.getStackMinPerStop(applicationContext).toDouble()
                if (perStop < stackMinPerStop) {
                    failures.add("Stack ($stops p): $${"%.2f".format(perStop)}/parada < $${"%.2f".format(stackMinPerStop)}")
                }
                val stackMaxMpm = AppPrefs.getStackMaxMpm(applicationContext).toDouble()
                val effectiveStackMpm = if (minutes > 0) (minutes * 0.90) / miles else 0.0
                if (effectiveStackMpm > 0.0 && effectiveStackMpm > stackMaxMpm) {
                    failures.add("Ritmo stack ${"%.1f".format(effectiveStackMpm)}m/mi > ${"%.1f".format(stackMaxMpm)}m/mi")
                }
            }
        }

        val highRateOverride = !isBlacklisted &&
                AppPrefs.isHighRateOverrideEnabled(applicationContext) &&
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

        val currentEval = PendingOfferEval(
            fingerprint = fingerprint,
            merchant = merchant,
            address = address,
            isAptOrBuilding = aptFlag,
            payout = payout,
            miles = miles,
            minutes = minutes,
            shouldAccept = shouldAccept,
            reason = reasonText
        )
        pendingEval = currentEval
        VoiceCommandController.hasActiveOfferDetected = true

        val delaySecs = if (AppPrefs.isStep1DelayEnabled(applicationContext)) {
            AppPrefs.getActionDelay(applicationContext)
        } else {
            0
        }
        val autoAcc = AppPrefs.isAutoAcceptEnabled(applicationContext)
        val autoRej1 = AppPrefs.isAutoRejectStep1Enabled(applicationContext)

        AppPrefs.updateBubbleOffer(
            hasOffer = true,
            phase = "ANTES",
            merchant = merchant,
            address = address.ifBlank { "Sin dirección" },
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = if (shouldAccept) "ACEPTAR" else "RECHAZAR",
            statusSummary = "Antes (${delaySecs}s): $reasonText"
        )

        if (shouldAccept && autoAcc) {
            isActionLocked = true
            handler.postDelayed({
                val clicked = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickAcceptButton(
                        rootInActiveWindow ?: root,
                        this@DashPilotAccessibilityService
                    )
                }
                if (clicked) {
                    awaitingStoreRouteAfterAccept = true
                    sentArriveStoreMsg = false
                    sentAfterConfirmMsg = false
                    sentBeforeDeliveryMsg = false
                    val currentCust = AppPrefs.activeCustomerName.value.trim()
                    val bubbleAddrWithCust = if (currentCust.isNotBlank()) {
                        "Cliente: $currentCust • ${address.ifBlank { "Sin dirección" }}"
                    } else {
                        address.ifBlank { "Sin dirección" }
                    }
                    AppPrefs.addHistoryRecord(
                        applicationContext,
                        OrderHistoryRecord(
                            id = System.currentTimeMillis(),
                            timestampMs = System.currentTimeMillis(),
                            merchant = merchant,
                            address = address.ifBlank { "Sin dirección" },
                            payout = payout,
                            miles = miles,
                            minutes = minutes,
                            accepted = true,
                            reason = reasonText,
                            customerName = currentCust,
                            customerAddress = address.ifBlank { "Sin dirección" }
                        )
                    )
                    val previousAcceptedSum = AppPrefs.historyRecords.value
                        .filter { it.accepted }
                        .sumOf { it.payout }
                    val newAccumulatedSum = previousAcceptedSum + payout
                    speakOfferAndVerdictV32341(
                        payout = payout,
                        miles = miles,
                        minutes = minutes,
                        accepted = true,
                        accumulatedTotal = newAccumulatedSum
                    )
                    AppPrefs.updateBubbleOffer(
                        hasOffer = true,
                        phase = "DESPUES",
                        merchant = merchant,
                        address = bubbleAddrWithCust,
                        payout = payout,
                        miles = miles,
                        minutes = minutes,
                        verdict = "ACEPTADO",
                        statusSummary = if (currentCust.isNotBlank()) {
                            "Aceptado • Cliente: $currentCust • Acum: $${"%.2f".format(newAccumulatedSum)}"
                        } else {
                            "Aceptado • Acumulado: $${"%.2f".format(newAccumulatedSum)}"
                        }
                    )
                    AutoAcceptRejectOptimizer.resetOfferCycle()
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 650L)
            }, delaySecs * 1000L)
        } else if (!shouldAccept && autoRej1) {
            isActionLocked = true
            handler.postDelayed({
                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickRejectStepOne(
                        rootInActiveWindow ?: root,
                        this@DashPilotAccessibilityService
                    )
                }
                speakOfferAndVerdictV32341(
                    payout = payout,
                    miles = miles,
                    minutes = minutes,
                    accepted = false
                )
                AppPrefs.updateBubbleOffer(
                    hasOffer = true,
                    phase = "DESPUES_CAPA_1",
                    merchant = merchant,
                    address = address.ifBlank { "Sin dirección" },
                    payout = payout,
                    miles = miles,
                    minutes = minutes,
                    verdict = "RECHAZADO",
                    statusSummary = "Rechazado automáticamente • $reasonText"
                )
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 450L)
            }, delaySecs * 1000L)
        } else {
            AppPrefs.updateBubbleOffer(
                hasOffer = true,
                phase = "DESPUES",
                merchant = merchant,
                address = address.ifBlank { "Sin dirección" },
                payout = payout,
                miles = miles,
                minutes = minutes,
                verdict = if (shouldAccept) "ACEPTAR (SIN AUTO)" else "RECHAZAR (SIN AUTO)",
                statusSummary = "Evaluada: $reasonText"
            )
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }

    private var lastSpokenOfferKeyV32341: String = ""
    private var lastSpokenOfferTimeV32341: Long = 0L

    private fun speakOfferAndVerdictV32341(
        payout: Double,
        miles: Double,
        minutes: Int,
        accepted: Boolean,
        accumulatedTotal: Double? = null
    ) {
        if (!AppPrefs.isAutoReadVoiceEnabled(applicationContext)) {
            DashPilotStateHolder.stopSpeaking()
            return
        }
        val totalToReport = accumulatedTotal ?: AppPrefs.historyRecords.value
            .filter { it.accepted }
            .sumOf { it.payout }
        val key = String.format(
            Locale.US,
            "%.2f_%.1f_%d_%s_%.2f",
            payout,
            miles,
            minutes,
            accepted,
            totalToReport
        )
        val now = System.currentTimeMillis()
        if (key == lastSpokenOfferKeyV32341 && (now - lastSpokenOfferTimeV32341) < 3500L) return
        lastSpokenOfferKeyV32341 = key
        lastSpokenOfferTimeV32341 = now

        val offerMsg = String.format(
            Locale("es", "US"),
            "Orden de %.2f dólares, %.1f millas, %d minutos.",
            payout,
            miles,
            minutes
        )
        val verdictMsg = if (accepted) {
            String.format(
                Locale("es", "US"),
                "Orden aceptada. Dinero acumulado: %.2f dólares.",
                totalToReport
            )
        } else {
            "Orden rechazada."
        }
        DashPilotVoiceCopilot.speak(applicationContext, "$offerMsg $verdictMsg", force = true)
    }
}
