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
import java.util.Locale

class DashPilotAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastProcessedOfferFingerprint: String? = null
    private var lastActionTimestampMs: Long = 0L
    private var pendingDeclineReason: String? = null
    private var waitingSecondDeclineTap: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        DashPilotStateHolder.initTts(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (!isDoorDashPackage(pkg)) return

        val uiState = DashPilotStateHolder.state.value
        if (!uiState.autoPilotEnabled || uiState.isPausedByKillSwitch) return

        val root = rootInActiveWindow ?: return
        val texts = collectScreenTexts(root)
        if (texts.isEmpty()) return

        // 1. Extraer dirección, notas y códigos de portón automáticamente (antes de ir a Direcciones)
        val deliveryIntel = DoorDashParser.extractDeliveryIntel(texts)
        if (deliveryIntel.gateCodes.isNotEmpty() || deliveryIntel.apartmentOrUnit != null) {
            DashPilotStateHolder.saveExtractedDeliveryIntel(deliveryIntel)
        }

        // 2. Si estamos en el segundo paso del doble rechazo, leer proyección de AR y confirmar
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
                    originalReason = pendingDeclineReason ?: "Rechazo de oferta"
                )
                if (arDecision.decision == DecisionAction.AUTO_DECLINE_DOUBLE_TAP) {
                    clickMatchingButton(
                        root = root,
                        keywords = listOf("confirm", "decline", "confirmar", "rechazar", "submit", "enviar")
                    ) { clicked ->
                        waitingSecondDeclineTap = false
                        pendingDeclineReason = null
                        if (clicked) {
                            DashPilotStateHolder.recordDeclined(
                                reason = arDecision.reason,
                                currentAr = arProjection.currentPercent,
                                projectedAr = arProjection.projectedAfterDeclinePercent
                            )
                            DashPilotStateHolder.speak("Rechazada")
                        }
                    }
                } else {
                    waitingSecondDeclineTap = false
                    pendingDeclineReason = null
                    DashPilotStateHolder.speak("Protección de aceptación activada")
                }
                return
            }
        }

        // 3. Evaluar oferta entrante
        val parsedOffer = DoorDashParser.parseOffer(texts) ?: return
        val now = System.currentTimeMillis()
        if (parsedOffer.fingerprint == lastProcessedOfferFingerprint && (now - lastActionTimestampMs) < 3500L) {
            return
        }

        val evaluation = FilterEngine.evaluateOffer(parsedOffer, uiState.activeProfile)
        lastProcessedOfferFingerprint = parsedOffer.fingerprint
        lastActionTimestampMs = now

        when (evaluation.decision) {
            DecisionAction.AUTO_ACCEPT -> {
                clickMatchingButton(
                    root = root,
                    keywords = listOf("accept", "aceptar")
                ) { clicked ->
                    if (clicked) {
                        DashPilotStateHolder.recordAccepted(evaluation.reason)
                        val payText = parsedOffer.totalPayout?.let { "$${"%.2f".format(it)}" } ?: ""
                        DashPilotStateHolder.speak("Aceptada $payText")
                    }
                }
            }

            DecisionAction.AUTO_DECLINE_DOUBLE_TAP -> {
                pendingDeclineReason = evaluation.reason
                clickMatchingButton(
                    root = root,
                    keywords = listOf("decline", "rechazar")
                ) { clicked ->
                    if (clicked) {
                        waitingSecondDeclineTap = true
                        mainHandler.postDelayed({
                            val currentRoot = rootInActiveWindow ?: return@postDelayed
                            if (waitingSecondDeclineTap) {
                                clickMatchingButton(
                                    root = currentRoot,
                                    keywords = listOf("confirm", "decline", "confirmar", "rechazar", "yes", "sí", "si")
                                ) { secondClicked ->
                                    waitingSecondDeclineTap = false
                                    pendingDeclineReason = null
                                    if (secondClicked) {
                                        DashPilotStateHolder.recordDeclined(
                                            reason = evaluation.reason,
                                            currentAr = DashPilotStateHolder.state.value.lastArCurrentPercent,
                                            projectedAr = DashPilotStateHolder.state.value.lastArProjectedPercent
                                        )
                                        DashPilotStateHolder.speak("Rechazada")
                                    }
                                }
                            }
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

    override fun onInterrupt() = Unit

    private fun isDoorDashPackage(pkg: String): Boolean {
        val lower = pkg.lowercase(Locale.US)
        return lower.contains("doordash")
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