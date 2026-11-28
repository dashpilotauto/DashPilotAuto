package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.DecisionAction
import com.dashpilotauto.app.engine.DoorDashParser
import com.dashpilotauto.app.engine.FilterEngine
import com.dashpilotauto.app.engine.ParsedOffer
import java.util.Locale

class DashPilotAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastProcessedOfferFingerprint: String? = null
    private var lastActionTimestampMs: Long = 0L
    private var pendingDeclineOffer: ParsedOffer? = null
    private var pendingDeclineReason: String? = null
    private var waitingSecondDeclineTap: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        DashPilotStateHolder.initContext(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (!isDoorDashPackage(pkg)) return

        DashPilotStateHolder.initContext(this)
        DashPilotStateHolder.applyAutoScheduleIfEnabled()
        val uiState = DashPilotStateHolder.state.value
        if (!uiState.autoPilotEnabled || uiState.isPausedByKillSwitch) return

        val root = rootInActiveWindow ?: return
        val texts = collectScreenTexts(root)
        if (texts.isEmpty()) return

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

        val parsedOffer = DoorDashParser.parseOffer(texts) ?: return
        val now = System.currentTimeMillis()
        if (parsedOffer.fingerprint == lastProcessedOfferFingerprint && (now - lastActionTimestampMs) < 3500L) {
            return
        }

        val blacklist = uiState.gateRecords.filter { it.isBlacklisted }.map { it.address }.toSet()
        val evaluation = FilterEngine.evaluateOffer(
            offer = parsedOffer,
            profile = uiState.activeProfile,
            toggles = uiState.toggles,
            blacklistedAddresses = blacklist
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

    private fun clickMatchingButton(
        root: AccessibilityNodeInfo,
        keywords: List<String>,
        onResult: (Boolean) -> Unit
    ) {
        val targetNode = findClickableNodeByKeywords(root, keywords)
        if (targetNode != null) {
            val rect = Rect()
            targetNode.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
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

        val matches = text.isNotEmpty() && keywords.any { kw -> text.contains(kw) }
        if (matches && node.isClickable) {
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
                if (parent.isClickable) return parent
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
}
