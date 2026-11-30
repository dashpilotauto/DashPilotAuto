package com.dashfilter2.app.service

import com.dashpilotauto.app.engine.HumanizedGesturePolicy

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class FilterToggles(
    val autoAcceptEnabled: Boolean = false,
    val autoRejectEnabled: Boolean = false,
    val minPayPerMileEnabled: Boolean = true,
    val minPayoutEnabled: Boolean = true
)

data class FilterConfig(
    val minPayout: Double = 6.0,
    val minDollarsPerMile: Double = 1.5,
    val blacklistedStores: Set<String> = emptySet()
)

data class ParsedOffer(
    val rawTexts: List<String>,
    val storeName: String,
    val payout: Double?,
    val distanceMiles: Double?
)

sealed interface OfferDecision {
    data class Accept(val reason: String) : OfferDecision
    data class Reject(val reason: String) : OfferDecision
    data class Manual(val reason: String) : OfferDecision
}

data class DashPilotUiState(
    val isServiceEnabled: Boolean = true,
    val autoActionsEnabled: Boolean = false,
    val filterConfig: FilterConfig = FilterConfig(),
    val toggles: FilterToggles = FilterToggles(),
    val lastOffer: ParsedOffer? = null,
    val lastDecision: OfferDecision? = null
)

object DashPilotStateHolder {
    private val _uiState = MutableStateFlow(DashPilotUiState())
    val uiState: StateFlow<DashPilotUiState> = _uiState.asStateFlow()

    fun setToggles(toggles: FilterToggles) {
        _uiState.update { it.copy(toggles = toggles) }
    }

    fun setFilterConfig(config: FilterConfig) {
        _uiState.update { it.copy(filterConfig = config) }
    }

    fun setAutoActionsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoActionsEnabled = enabled) }
    }

    fun onOfferEvaluated(
        offer: ParsedOffer,
        decision: OfferDecision,
        primaryDecision: OfferDecision
    ) {
        Log.d(
            "DashPilotStateHolder",
            "Oferta=${offer.storeName} payout=${offer.payout} mi=${offer.distanceMiles} primary=$primaryDecision final=$decision"
        )
        _uiState.update {
            it.copy(
                lastOffer = offer,
                lastDecision = decision
            )
        }
    }
}

object OfferParser {
    private val payoutRegex = Regex("""\$\s*(\d+(?:\.\d{1,2})?)""")
    private val distanceRegex = Regex("""(\d+(?:\.\d{1,2})?)\s*(?:mi|miles?)\b""", RegexOption.IGNORE_CASE)

    fun parse(texts: List<String>): ParsedOffer? {
        if (texts.isEmpty()) return null
        val joined = texts.joinToString(" ")
        val payout = payoutRegex.find(joined)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val distance = distanceRegex.find(joined)?.groupValues?.getOrNull(1)?.toDoubleOrNull()

        val hasOfferSignal = payout != null || distance != null ||
            texts.any {
                val lower = it.lowercase(Locale.US)
                lower.contains("accept") || lower.contains("decline") || lower.contains("total")
            }
        if (!hasOfferSignal) return null

        val storeName = texts.firstOrNull { line ->
            val clean = line.trim()
            clean.length >= 2 &&
                !clean.startsWith("$") &&
                !clean.contains("mi", ignoreCase = true) &&
                !clean.equals("Accept", ignoreCase = true) &&
                !clean.equals("Decline", ignoreCase = true)
        } ?: "Unknown Store"

        return ParsedOffer(
            rawTexts = texts,
            storeName = storeName,
            payout = payout,
            distanceMiles = distance
        )
    }
}

object FilterEngine {
    fun evaluateOffer(
        offer: ParsedOffer,
        config: FilterConfig,
        toggles: FilterToggles
    ): OfferDecision {
        val storeLower = offer.storeName.lowercase(Locale.US)
        if (config.blacklistedStores.any { storeLower.contains(it.lowercase(Locale.US)) }) {
            return if (toggles.autoRejectEnabled) {
                OfferDecision.Reject("Tienda en lista negra")
            } else {
                OfferDecision.Manual("Tienda en lista negra")
            }
        }

        val payout = offer.payout
        val distance = offer.distanceMiles

        if (toggles.minPayoutEnabled && payout != null && payout < config.minPayout) {
            return if (toggles.autoRejectEnabled) {
                OfferDecision.Reject("Pago debajo del mínimo")
            } else {
                OfferDecision.Manual("Pago debajo del mínimo")
            }
        }

        if (toggles.minPayPerMileEnabled && payout != null && distance != null && distance > 0.0) {
            val ratePerMile = payout / distance
            if (ratePerMile < config.minDollarsPerMile) {
                return if (toggles.autoRejectEnabled) {
                    OfferDecision.Reject("Tarifa por milla baja")
                } else {
                    OfferDecision.Manual("Tarifa por milla baja")
                }
            }
        }

        return if (toggles.autoAcceptEnabled) {
            OfferDecision.Accept("Cumple filtros")
        } else {
            OfferDecision.Manual("Revisión manual")
        }
    }
}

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
        markUserInteractionIfManual(event)
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (pkg != null && pkg != TARGET_PACKAGE) return

        mainHandler.removeCallbacks(pendingEvaluationRunnable)
        mainHandler.postDelayed(pendingEvaluationRunnable, DEBOUNCE_MS)
    }

    private fun evaluarPantallaActual(rootNode: AccessibilityNodeInfo) {
        val currentUiState = DashPilotStateHolder.uiState.value
        if (!currentUiState.isServiceEnabled) return

        val textosVisibles = mutableListOf<String>()
        recolectarTextos(rootNode, textosVisibles)
        if (textosVisibles.isEmpty()) return

        val firmaActual = textosVisibles.joinToString(separator = "|")
        val ahora = System.currentTimeMillis()
        if (firmaActual == lastProcessedSignature && (ahora - lastProcessedAtMs) < 600L) return
        lastProcessedSignature = firmaActual
        lastProcessedAtMs = ahora

        val parsedOffer = OfferParser.parse(textosVisibles) ?: return

        // Llamada 1: evaluación principal pasando uiState.toggles
        val primaryDecision = FilterEngine.evaluateOffer(
            offer = parsedOffer,
            config = currentUiState.filterConfig,
            toggles = currentUiState.toggles
        )

        // Llamada 2: re-evaluación final pasando uiState.toggles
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
                val declineNode = findActionNode(rootNode, listOf("Decline", listOf("Rechazar oferta", "Rechazar").firstOrNull { it.isNotEmpty() } ?: "Rechazar", "Reject"))
                if (declineNode != null) {
                    try {
                        clickNodeOrCenter(declineNode)
                    } finally {
                        recycleSafely(declineNode)
                    }
                }
            }

            is OfferDecision.Manual -> Unit
        }
    }

    private fun recolectarTextos(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        val txt = node.text?.toString()?.trim()
        if (!txt.isNullOrEmpty()) out.add(txt)
        val desc = node.contentDescription?.toString()?.trim()
        if (!desc.isNullOrEmpty() && desc != txt) out.add(desc)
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
                    if (candidate !== chosen) recycleSafely(candidate)
                }
                return chosen
            }
        }
        return null
    }

    fun clickNodeOrCenter(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.isEmpty) return false
        return simulateTap(bounds.exactCenterX(), bounds.exactCenterY())
    }

    fun simulateTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 55L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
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

}
