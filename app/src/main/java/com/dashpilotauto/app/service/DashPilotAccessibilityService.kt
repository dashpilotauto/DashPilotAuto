package com.dashpilotauto.app.service

import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer

import com.dashpilotauto.app.engine.HumanizedGesturePolicy

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.DecisionAction
import com.dashpilotauto.app.engine.DoorDashParser
import com.dashpilotauto.app.engine.FilterEngine
import com.dashpilotauto.app.engine.ParsedOffer
import com.dashpilotauto.app.engine.RoutesTrafficClient
import com.dashpilotauto.app.engine.ScreenContextClassifier
import com.dashpilotauto.app.engine.ScreenContextType
import com.dashpilotauto.app.engine.StorePickupScreenDetector
import java.util.Locale

class DashPilotAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastProcessedOfferFingerprint: String? = null
    private var lastActionTimestampMs: Long = 0L
    private var lastGestureDispatchMs: Long = 0L
    private var candidateOfferFingerprint: String? = null
    private var candidateOfferTimestampMs: Long = 0L
    private var pendingDeclineOffer: ParsedOffer? = null
    private var pendingDeclineReason: String? = null
    private var waitingSecondDeclineTap: Boolean = false

    private var lastNotifiedPickupKey: String? = null
    private var lastNotifiedPickupTimeMs: Long = 0L
    private var lastPickupCustomerName: String? = null
    private var lastOnTheWaySentKey: String? = null
    private var pendingChatMessage: String? = null
    private var pendingChatCustomerName: String? = null
    private var isSecondOnTheWayMessage: Boolean = false
    private var waitingChatComposer: Boolean = false

    private val forbiddenButtonKeywords = listOf(
        "artículos faltantes",
        "missing items",
        "ver detalles",
        "view details",
        "haz que esta entrega"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        DashPilotStateHolder.initContext(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}

        try {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null) {
                val hasConfirm = AutoAcceptRejectOptimizer.findNodeByLabels(
                    activeRoot,
                    listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
                ) != null
                if (hasConfirm) {
                    AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(activeRoot, this)
                }
            }
        } catch (_: Exception) {}

        markUserInteractionIfManual(event)
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (!isDoorDashPackage(pkg)) return

        DashPilotStateHolder.initContext(this)
        DashPilotStateHolder.applyAutoScheduleIfEnabled()
        syncDeviceStates()

        if (DashPilotStateHolder.isGestureSafetyPaused()) return

        if (event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            val notifText = event.text?.joinToString(" ").orEmpty()
            if (DashPilotNotificationListener.isNewDeliveryNotification(notifText)) {
                DashPilotStateHolder.onDoorDashNewDeliveryNotification(this, pkg, notifText)
            }
            return
        }

        val root = rootInActiveWindow ?: return
        val manualQuickText = DashPilotStateHolder.state.value.pendingManualQuickPasteText
        if (!manualQuickText.isNullOrBlank()) {
            val editTarget = findEditableNode(root)
            if (editTarget != null) {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, manualQuickText)
                }
                val ok = editTarget.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) ||
                    editTarget.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                if (ok) {
                    DashPilotStateHolder.consumePendingManualQuickPasteText()
                    DashPilotStateHolder.speak("Texto rápido pegado en el mensaje")
                    return
                }
            }
        }
        val uiState = DashPilotStateHolder.state.value
        val hasEditableFocused = hasFocusedEditableNode(root)
        DashPilotStateHolder.setManualTypingActive(hasEditableFocused && !waitingChatComposer)
        if (hasEditableFocused && !waitingChatComposer && uiState.toggles.smartCallKeyboardPauseEnabled) {
            return
        }

        val texts = collectScreenTexts(root)
        if (texts.isEmpty()) return

        val analysis = ScreenContextClassifier.analyze(texts)
        DashPilotStateHolder.updateScreenContext(analysis.contextType)

        if (waitingChatComposer && pendingChatMessage != null) {
            val filled = tryFillAndSendChatMessage(root, pendingChatMessage!!)
            if (!filled) {
                mainHandler.postDelayed({
                    val retryRoot = rootInActiveWindow ?: return@postDelayed
                    if (waitingChatComposer && pendingChatMessage != null) {
                        if (tryFillAndSendChatMessage(retryRoot, pendingChatMessage!!)) {
                            val sentName = pendingChatCustomerName ?: "cliente"
                            val sentMsg = pendingChatMessage!!
                            val wasSecond = isSecondOnTheWayMessage
                            waitingChatComposer = false
                            pendingChatMessage = null
                            pendingChatCustomerName = null
                            isSecondOnTheWayMessage = false
                            if (wasSecond) {
                                DashPilotStateHolder.recordOnTheWayMessageSent(sentName, sentMsg)
                            } else {
                                DashPilotStateHolder.recordStoreArrivalMessageSent(sentName, sentMsg)
                            }
                        }
                    }
                }, 450L)
            }
            if (filled) {
                val sentName = pendingChatCustomerName ?: "cliente"
                val sentMsg = pendingChatMessage!!
                val wasSecond = isSecondOnTheWayMessage
                waitingChatComposer = false
                pendingChatMessage = null
                pendingChatCustomerName = null
                isSecondOnTheWayMessage = false
                if (wasSecond) {
                    DashPilotStateHolder.recordOnTheWayMessageSent(sentName, sentMsg)
                } else {
                    DashPilotStateHolder.recordStoreArrivalMessageSent(sentName, sentMsg)
                }
                return
            }
        }

        val pickupCtx = StorePickupScreenDetector.detect(texts)
        if (pickupCtx != null && analysis.contextType == ScreenContextType.STORE_PICKUP) {
            lastPickupCustomerName = pickupCtx.customerName
            if (analysis.hasDrinkOrMissingItemsWarning) {
                DashPilotStateHolder.notifyPickupDrinkOrItemsCheck(pickupCtx.sessionKey, pickupCtx.itemsSummaryText)
            }
            if (uiState.toggles.autoStoreArrivalMessageEnabled) {
                val now = System.currentTimeMillis()
                val alreadySentRecently = pickupCtx.sessionKey == lastNotifiedPickupKey && (now - lastNotifiedPickupTimeMs) < 120_000L
                if (!alreadySentRecently) {
                    triggerChatFlow(
                        customerName = pickupCtx.customerName,
                        sessionKey = pickupCtx.sessionKey,
                        message = StorePickupScreenDetector.buildEmotionalArrivalMessage(
                            uiState.activeProfile.storeArrivalMessageTemplate,
                            pickupCtx.customerName
                        ),
                        isSecondMessage = false
                    )
                }
            }
            return
        }

        val lowerJoined = texts.joinToString(" ").lowercase(Locale.US)
        val startedDelivery = lowerJoined.contains("direcciones") ||
            lowerJoined.contains("directions") ||
            lowerJoined.contains("completar entrega") ||
            lowerJoined.contains("complete delivery")
        val custForRoute = lastPickupCustomerName
        if (startedDelivery && !custForRoute.isNullOrBlank() && uiState.toggles.autoOnTheWayMessageEnabled) {
            val routeKey = "route_${custForRoute.lowercase(Locale.US)}"
            if (lastOnTheWaySentKey != routeKey) {
                lastOnTheWaySentKey = routeKey
                val msg = StorePickupScreenDetector.buildEmotionalArrivalMessage(
                    uiState.activeProfile.onTheWayMessageTemplate,
                    custForRoute
                )
                triggerChatFlow(
                    customerName = custForRoute,
                    sessionKey = routeKey,
                    message = msg,
                    isSecondMessage = true
                )
            }
        }

        val deliveryIntel = DoorDashParser.extractDeliveryIntel(texts)
        if (deliveryIntel.gateCodes.isNotEmpty() || deliveryIntel.apartmentOrUnit != null) {
            DashPilotStateHolder.saveExtractedDeliveryIntel(deliveryIntel)
        }

        val arProjection = DoorDashParser.parseArProjection(texts)
        if (arProjection != null) {
            DashPilotStateHolder.recordArProjection(
                currentAr = arProjection.currentPercent,
                projectedAr = arProjection.projectedAfterDeclinePercent,
                reason = arProjection.rawText
            )
            if (waitingSecondDeclineTap) {
                val arDecision = FilterEngine.evaluateDeclineArGate(
                    projection = arProjection,
                    profile = uiState.activeProfile,
                    originalReason = pendingDeclineReason ?: "Rechazo de oferta",
                    toggles = uiState.toggles
                )
                if (arDecision.decision == DecisionAction.AUTO_DECLINE_DOUBLE_TAP) {
                    attemptConfirmDecline(
                        keywords = listOf("confirm", "decline", "confirmar", "rechazar", "submit", "enviar"),
                        retriesLeft = 2,
                        reason = arDecision.reason,
                        currentAr = arProjection.currentPercent,
                        projectedAr = arProjection.projectedAfterDeclinePercent,
                        offer = pendingDeclineOffer
                    )
                } else {
                    waitingSecondDeclineTap = false
                    pendingDeclineOffer = null
                    pendingDeclineReason = null
                    DashPilotStateHolder.speak("Protección de aceptación activada")
                }
                return
            }
        }

        if (uiState.toggles.strictOfferScreenRequired && analysis.contextType != ScreenContextType.INCOMING_OFFER && !analysis.hasOfferSignals) {
            return
        }

        val parsedOffer = DoorDashParser.parseOffer(texts) ?: return
        val now = System.currentTimeMillis()
        if (parsedOffer.fingerprint == lastProcessedOfferFingerprint && (now - lastActionTimestampMs) < 3500L) {
            return
        }

        val isUrgentFastTrack = uiState.toggles.urgencyFastTrackEnabled &&
            (parsedOffer.remainingSeconds ?: 99) <= uiState.activeProfile.urgencyRemainingSecondsThreshold

        if (uiState.toggles.doubleReadLockEnabled && !isUrgentFastTrack) {
            if (candidateOfferFingerprint != parsedOffer.fingerprint) {
                candidateOfferFingerprint = parsedOffer.fingerprint
                candidateOfferTimestampMs = now
                return
            }
            if ((now - candidateOfferTimestampMs) < uiState.activeProfile.doubleReadDelayMs) {
                return
            }
        }

        if (uiState.toggles.liveRoutesTrafficEnabled) {
            val traffic = RoutesTrafficClient.estimateTrafficDelay(
                apiKey = uiState.activeProfile.googleRoutesApiKey,
                originLat = parsedOffer.originLat,
                originLng = parsedOffer.originLng,
                destLat = parsedOffer.destLat,
                destLng = parsedOffer.destLng,
                fallbackMinutes = parsedOffer.estimatedMinutes,
                fallbackMiles = parsedOffer.totalMiles,
                maxMinutesPerMile = uiState.activeProfile.maxMinutesPerMile,
                corridorsCsv = uiState.activeProfile.bottleneckCorridors,
                contextText = "${parsedOffer.merchantName} ${parsedOffer.addressLine}"
            )
            if (traffic.hasSevereBottleneck) {
                lastProcessedOfferFingerprint = parsedOffer.fingerprint
                lastActionTimestampMs = now
                pendingDeclineOffer = parsedOffer
                pendingDeclineReason = traffic.summary
                clickMatchingButton(root = root, keywords = listOf("decline", "rechazar")) { clicked ->
                    if (clicked) {
                        waitingSecondDeclineTap = true
                        mainHandler.postDelayed({
                            if (!waitingSecondDeclineTap) return@postDelayed
                            attemptConfirmDecline(
                                keywords = listOf("confirm", "decline", "confirmar", "rechazar", "yes", "sí", "si"),
                                retriesLeft = 2,
                                reason = traffic.summary,
                                currentAr = uiState.lastArCurrentPercent,
                                projectedAr = uiState.lastArProjectedPercent,
                                offer = parsedOffer
                            )
                        }, 450L)
                    }
                }
                return
            }
        }

        val blacklist = uiState.gateRecords.filter { it.isBlacklisted }.map { it.address }.toSet()
        val evaluation = FilterEngine.evaluateOffer(
            offer = parsedOffer,
            profile = uiState.activeProfile,
            toggles = uiState.toggles,
            blacklistedAddresses = blacklist,
            historicalTipBoostByMerchant = uiState.historicalTipBoostByMerchant
        )
        lastProcessedOfferFingerprint = parsedOffer.fingerprint
        lastActionTimestampMs = now

        when (evaluation.decision) {
            DecisionAction.AUTO_ACCEPT -> {
                clickMatchingButton(
                    root = root,
                    keywords = listOf("accept", "aceptar")
                ) { clicked ->
                    if (clicked) {
                        DashPilotStateHolder.recordAccepted(evaluation.reason, parsedOffer)
                    }
                }
            }

            DecisionAction.AUTO_DECLINE_DOUBLE_TAP -> {
                pendingDeclineOffer = parsedOffer
                pendingDeclineReason = evaluation.reason
                clickMatchingButton(
                    root = root,
                    keywords = listOf("decline", "rechazar")
                ) { clicked ->
                    if (clicked) {
                        waitingSecondDeclineTap = true
                        mainHandler.postDelayed({
                            if (!waitingSecondDeclineTap) return@postDelayed
                            attemptConfirmDecline(
                                keywords = listOf("confirm", "decline", "confirmar", "rechazar", "yes", "sí", "si"),
                                retriesLeft = 2,
                                reason = evaluation.reason,
                                currentAr = DashPilotStateHolder.state.value.lastArCurrentPercent,
                                projectedAr = DashPilotStateHolder.state.value.lastArProjectedPercent,
                                offer = parsedOffer
                            )
                        }, 450L)
                    }
                }
            }

            DecisionAction.HOLD_PROTECTED_AR,
            DecisionAction.MANUAL_REVIEW -> {
                DashPilotStateHolder.speak("Revisión manual")
            }
        }
    }

    private fun syncDeviceStates() {
        val tm = getSystemService(TELEPHONY_SERVICE) as? TelephonyManager
        @Suppress("DEPRECATION")
        val inCall = runCatching {
            tm?.callState == TelephonyManager.CALL_STATE_OFFHOOK || tm?.callState == TelephonyManager.CALL_STATE_RINGING
        }.getOrDefault(false)
        DashPilotStateHolder.setPhoneCallActive(inCall)

        val splitActive = runCatching {
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
                windows.count { w -> w.type == AccessibilityWindowInfo.TYPE_APPLICATION } > 1
        }.getOrDefault(false)
        DashPilotStateHolder.setSplitScreenActive(splitActive)

        val lm = getSystemService(LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        if (loc != null) {
            DashPilotStateHolder.onDriverLocationChanged(loc.latitude, loc.longitude)
        }
    }

    private fun hasFocusedEditableNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isEditable && node.isFocused) return true
        for (i in 0 until node.childCount) {
            if (hasFocusedEditableNode(node.getChild(i))) return true
        }
        return false
    }

    private fun triggerChatFlow(
        customerName: String,
        sessionKey: String,
        message: String,
        isSecondMessage: Boolean
    ) {
        if (!isSecondMessage) {
            lastNotifiedPickupKey = sessionKey
            lastNotifiedPickupTimeMs = System.currentTimeMillis()
        }
        pendingChatMessage = message
        pendingChatCustomerName = customerName
        isSecondOnTheWayMessage = isSecondMessage
        waitingChatComposer = true

        val currentRoot = rootInActiveWindow ?: return
        clickMatchingButton(
            root = currentRoot,
            keywords = listOf("message", "mensaje", "chat", "text customer", "enviar mensaje")
        ) { clicked ->
            if (!clicked) {
                mainHandler.postDelayed({
                    val latestRoot = rootInActiveWindow ?: return@postDelayed
                    if (waitingChatComposer && pendingChatMessage != null) {
                        tryFillAndSendChatMessage(latestRoot, pendingChatMessage!!).let { sent ->
                            if (sent) {
                                val name = pendingChatCustomerName ?: customerName
                                val msg = pendingChatMessage!!
                                val wasSecond = isSecondOnTheWayMessage
                                waitingChatComposer = false
                                pendingChatMessage = null
                                pendingChatCustomerName = null
                                isSecondOnTheWayMessage = false
                                if (wasSecond) {
                                    DashPilotStateHolder.recordOnTheWayMessageSent(name, msg)
                                } else {
                                    DashPilotStateHolder.recordStoreArrivalMessageSent(name, msg)
                                }
                            }
                        }
                    }
                }, 600L)
            }
        }
    }

    private fun tryFillAndSendChatMessage(root: AccessibilityNodeInfo, message: String): Boolean {
        val editNode = findEditableNode(root) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, message)
        }
        val setOk = editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!setOk) return false

        val sendNode = findClickableNodeByKeywords(root, listOf("send", "enviar"))
        if (sendNode != null) {
            val rect = Rect()
            sendNode.getBoundsInScreen(rect)
            if (isSafeTapRect(rect)) {
                dispatchTapAt(rect.centerX().toFloat(), rect.centerY().toFloat()) {}
                return true
            }
        }
        return true
    }

    private fun findEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isEnabled) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditableNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun attemptConfirmDecline(
        keywords: List<String>,
        retriesLeft: Int,
        reason: String,
        currentAr: Int?,
        projectedAr: Int?,
        offer: ParsedOffer?
    ) {
        val currentRoot = rootInActiveWindow
        if (currentRoot != null) {
            clickMatchingButton(root = currentRoot, keywords = keywords) { secondClicked ->
                if (secondClicked) {
                    waitingSecondDeclineTap = false
                    pendingDeclineOffer = null
                    pendingDeclineReason = null
                    DashPilotStateHolder.recordDeclined(reason, currentAr, projectedAr, offer)
                } else if (retriesLeft > 0) {
                    mainHandler.postDelayed({
                        attemptConfirmDecline(keywords, retriesLeft - 1, reason, currentAr, projectedAr, offer)
                    }, 350L)
                } else {
                    waitingSecondDeclineTap = false
                    pendingDeclineOffer = null
                    pendingDeclineReason = null
                }
            }
        } else if (retriesLeft > 0) {
            mainHandler.postDelayed({
                attemptConfirmDecline(keywords, retriesLeft - 1, reason, currentAr, projectedAr, offer)
            }, 350L)
        } else {
            waitingSecondDeclineTap = false
            pendingDeclineOffer = null
            pendingDeclineReason = null
        }
    }

    override fun onInterrupt() = Unit

    private fun isDoorDashPackage(pkg: String): Boolean {
        return pkg.lowercase(Locale.US).contains("doordash")
    }

    private fun collectScreenTexts(root: AccessibilityNodeInfo): List<String> {
        val result = ArrayList<String>()
        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null) return
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { result.add(it) }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { result.add(it) }
            for (i in 0 until node.childCount) {
                traverse(node.getChild(i))
            }
        }
        traverse(root)
        return result
    }

    private fun isSafeTapRect(rect: Rect): Boolean {
        if (rect.isEmpty) return false
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val centerX = rect.centerX()
        val centerY = rect.centerY()
        if (centerX !in 0..screenW || centerY !in 0..screenH) return false

        val stateNow = DashPilotStateHolder.state.value
        if (stateNow.toggles.safeTapBoundsEnabled) {
            val topMinY = (screenH * (stateNow.activeProfile.topSafeBoundPercent / 100.0)).toInt()
            val bottomMaxY = (screenH * (1.0 - (stateNow.activeProfile.bottomSafeBoundPercent / 100.0))).toInt()
            if (centerY < topMinY || centerY > bottomMaxY) return false
        }

        if (stateNow.toggles.antiMisTapGuardEnabled) {
            if (rect.width() < 24 || rect.height() < 24) return false
        }
        return true
    }

    private fun clickMatchingButton(
        root: AccessibilityNodeInfo,
        keywords: List<String>,
        onResult: (Boolean) -> Unit
    ) {
        val now = System.currentTimeMillis()
        if (DashPilotStateHolder.state.value.toggles.antiMisTapGuardEnabled && (now - lastGestureDispatchMs) < 250L) {
            onResult(false)
            return
        }

        val targetNode = findClickableNodeByKeywords(root, keywords)
        if (targetNode != null && targetNode.isEnabled) {
            val rect = Rect()
            targetNode.getBoundsInScreen(rect)
            if (isSafeTapRect(rect)) {
                lastGestureDispatchMs = now
                dispatchTapAt(rect.centerX().toFloat(), rect.centerY().toFloat(), onResult)
                return
            }
        }
        onResult(false)
    }

    private fun findClickableNodeByKeywords(
        node: AccessibilityNodeInfo,
        keywords: List<String>
    ): AccessibilityNodeInfo? {
        val text = (node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty())
            .lowercase(Locale.US)
            .trim()

        val isForbidden = forbiddenButtonKeywords.any { text.contains(it) }
        val matches = !isForbidden && text.isNotEmpty() && keywords.any { kw -> text.contains(kw) }
        if (matches && node.isClickable && node.isEnabled) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findClickableNodeByKeywords(child, keywords)
            if (found != null) return found
        }

        if (matches) {
            var parent = node.parent
            while (parent != null) {
                if (parent.isClickable && parent.isEnabled) return parent
                parent = parent.parent
            }
        }
        return null
    }

    private fun dispatchTapAt(x: Float, y: Float, onResult: (Boolean) -> Unit) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 65L))
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    mainHandler.post { onResult(true) }
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    mainHandler.post { onResult(false) }
                }
            },
            null
        )
        if (!dispatched) {
            onResult(false)
        }
    }

    private var lastManualTouchMs: Long = 0L

    private fun markUserInteractionIfManual(event: android.view.accessibility.AccessibilityEvent?) {
        val t = event?.eventType ?: return
        if (t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED ||
            t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            lastManualTouchMs = System.currentTimeMillis()
        }
    }

    private fun isUserInteractingRecently(): Boolean {
        return (System.currentTimeMillis() - lastManualTouchMs) < 2500L
    }


    private fun collectVisibleTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val out = ArrayList<String>(64)
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(root)
        while (q.isNotEmpty()) {
            val n = q.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { q.add(it) }
            }
        }
        return out
    }

    private fun evaluateAndActOnSimulatorOrLiveScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        val texts = collectVisibleTexts(root)
        if (texts.isEmpty()) return
        val joined = texts.joinToString(" | ")

        if (texts.any { it.equals("Rechazar oferta", ignoreCase = true) || it.equals("Decline offer", ignoreCase = true) }) {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        val hasAccept = texts.any { it.equals("Aceptar", ignoreCase = true) || it.equals("Accept", ignoreCase = true) }
        val hasReject = texts.any { it.equals("Rechazar", ignoreCase = true) || it.equals("Decline", ignoreCase = true) }
        if (!hasAccept || !hasReject) return

        val payoutMatch = Regex("""\$(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*mi\b""", RegexOption.IGNORE_CASE).find(joined)
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val dpm = if (miles > 0.1) payout / miles else payout

        val shouldAccept = payout >= 7.0 && dpm >= 1.50 && miles <= 7.5
        if (shouldAccept) {
            AutoAcceptRejectOptimizer.clickAcceptButton(root, this)
        } else {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
        }
    }
}
