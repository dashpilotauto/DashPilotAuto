package com.dashfilter2.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class DashPilotAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "DashPilotService"
        private const val TARGET_PACKAGE = "com.doordash.driverapp"
        private const val DEBOUNCE_MS = 120L

        var instance: DashPilotAccessibilityService? = null
            private set
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastProcessedSignature: String? = null
    private var lastProcessedAtMs: Long = 0L

    private val pendingEvaluationRunnable = Runnable {
        val root = rootInActiveWindow ?: return@Runnable
        try {
            evaluarPantallaActual(root)
        } finally {
            recycleSafely(root)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "DashPilotAccessibilityService conectado")

        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            packageNames = arrayOf(TARGET_PACKAGE)
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 80
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (pkg != null && pkg != TARGET_PACKAGE) return

        mainHandler.removeCallbacks(pendingEvaluationRunnable)
        mainHandler.postDelayed(pendingEvaluationRunnable, DEBOUNCE_MS)
    }

    private fun evaluarPantallaActual(rootNode: AccessibilityNodeInfo) {
        val currentUiState = DashPilotStateHolder.uiState.value
        if (!currentUiState.isServiceEnabled) {
            return
        }

        val textosVisibles = mutableListOf<String>()
        recolectarTextos(rootNode, textosVisibles)
        if (textosVisibles.isEmpty()) return

        val firmaActual = textosVisibles.joinToString(separator = "|")
        val ahora = System.currentTimeMillis()
        if (firmaActual == lastProcessedSignature && (ahora - lastProcessedAtMs) < 600L) {
            return
        }
        lastProcessedSignature = firmaActual
        lastProcessedAtMs = ahora

        val parsedOffer = OfferParser.parse(textosVisibles) ?: return

        // Llamada 1: evaluación inicial pasando uiState.toggles
        val primaryDecision = FilterEngine.evaluateOffer(
            offer = parsedOffer,
            config = currentUiState.filterConfig,
            toggles = currentUiState.toggles
        )

        // Llamada 2: re-evaluación final pasando uiState.toggles actualizado
        val latestUiState = DashPilotStateHolder.uiState.value
        val decision = FilterEngine.evaluateOffer(
            offer = parsedOffer,
            config = latestUiState.filterConfig,
            toggles = latestUiState.toggles
        )

        DashPilotStateHolder.onOfferEvaluated(
            offer = parsedOffer,
            decision = decision,
            primaryDecision = primaryDecision
        )

        if (!latestUiState.autoActionsEnabled) return

        when (decision) {
            is OfferDecision.Accept -> {
                val acceptNode = findActionNode(rootNode, listOf("Accept", "Aceptar"))
                if (acceptNode != null) {
                    try {
                        clickNodeOrCenter(acceptNode)
                    } finally {
                        recycleSafely(acceptNode)
                    }
                }
            }

            is OfferDecision.Reject -> {
                val declineNode = findActionNode(rootNode, listOf("Decline", "Rechazar", "Reject"))
                if (declineNode != null) {
                    try {
                        clickNodeOrCenter(declineNode)
                    } finally {
                        recycleSafely(declineNode)
                    }
                }
            }

            is OfferDecision.Manual -> {
                Log.d(TAG, "Oferta marcada para revisión manual: ${parsedOffer.storeName}")
            }
        }
    }

    private fun recolectarTextos(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        val txt = node.text?.toString()?.trim()
        if (!txt.isNullOrEmpty()) {
            out.add(txt)
        }
        val desc = node.contentDescription?.toString()?.trim()
        if (!desc.isNullOrEmpty() && desc != txt) {
            out.add(desc)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            if (child != null) {
                try {
                    recolectarTextos(child, out)
                } finally {
                    recycleSafely(child)
                }
            }
        }
    }

    private fun findActionNode(root: AccessibilityNodeInfo, labels: List<String>): AccessibilityNodeInfo? {
        for (label in labels) {
            val matches = root.findAccessibilityNodeInfosByText(label)
            if (!matches.isNullOrEmpty()) {
                val chosen = matches.firstOrNull { it.isClickable && it.isEnabled }
                    ?: matches.firstOrNull { it.isEnabled }
                    ?: matches.first()

                for (candidate in matches) {
                    if (candidate !== chosen) {
                        recycleSafely(candidate)
                    }
                }
                return chosen
            }
        }
        return null
    }

    fun clickNodeOrCenter(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.isEnabled) {
            if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.isEmpty) return false
        return simulateTap(bounds.exactCenterX(), bounds.exactCenterY())
    }

    fun simulateTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 55L)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun recycleSafely(node: AccessibilityNodeInfo?) {
        try {
            @Suppress("DEPRECATION")
            node?.recycle()
        } catch (_: Throwable) {
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "DashPilotAccessibilityService interrumpido")
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(pendingEvaluationRunnable)
        instance = null
        super.onDestroy()
        Log.d(TAG, "DashPilotAccessibilityService destruido")
    }
}
