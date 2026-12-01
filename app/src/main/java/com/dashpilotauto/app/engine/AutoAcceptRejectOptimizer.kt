package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

object AutoAcceptRejectOptimizer {
    @Volatile
    private var lastActionTimestampMs: Long = 0L

    @Volatile
    private var lastHandledOfferFingerprint: String = ""

    @Volatile
    private var lastHandledTimestampMs: Long = 0L

    private const val MIN_TAP_INTERVAL_MS = 350L
    private const val DUPLICATE_OFFER_WINDOW_MS = 2200L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        return (nowMs - lastActionTimestampMs) >= MIN_TAP_INTERVAL_MS
    }

    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) {
        lastActionTimestampMs = nowMs
    }

    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < DUPLICATE_OFFER_WINDOW_MS) {
            return false
        }
        lastHandledOfferFingerprint = clean
        lastHandledTimestampMs = nowMs
        return true
    }

    fun resetOfferCycle() {
        lastHandledOfferFingerprint = ""
        lastHandledTimestampMs = 0L
    }

    fun findNodeByLabels(
        root: AccessibilityNodeInfo?,
        labels: List<String>
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        val normalizedTargets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (normalizedTargets.isEmpty()) return null

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()

            val matches = normalizedTargets.any { target ->
                textVal == target ||
                    descVal == target ||
                    (target.length >= 6 && (textVal.contains(target) || descVal.contains(target)))
            }

            if (matches) {
                return current
            }

            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun triggerNodeOrGesture(
        service: AccessibilityService?,
        node: AccessibilityNodeInfo?
    ): Boolean {
        if (node == null) return false

        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            if (clickableNode.isClickable && clickableNode.isEnabled) {
                if (clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    markActionDispatched()
                    return true
                }
                break
            }
            clickableNode = clickableNode.parent
            hops++
        }

        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            markActionDispatched()
            return true
        }

        if (service != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty && rect.width() > 4 && rect.height() > 4) {
                val x = rect.exactCenterX().coerceAtLeast(1f)
                val y = rect.exactCenterY().coerceAtLeast(1f)
                val path = Path().apply { moveTo(x, y) }
                val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
                val gesture = GestureDescription.Builder().addStroke(stroke).build()
                val dispatched = service.dispatchGesture(gesture, null, null)
                if (dispatched) {
                    markActionDispatched()
                    return true
                }
            }
        }
        return false
    }

    fun clickAcceptButton(
        root: AccessibilityNodeInfo?,
        service: AccessibilityService? = null
    ): Boolean {
        if (!canDispatchAction()) return false
        val target = findNodeByLabels(
            root = root,
            labels = listOf("Aceptar", "Accept")
        ) ?: return false
        val ok = triggerNodeOrGesture(service, target)
        if (ok) resetOfferCycle()
        return ok
    }

    fun clickRejectStepOneOrConfirm(
        root: AccessibilityNodeInfo?,
        service: AccessibilityService? = null
    ): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(
            root = root,
            labels = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        )
        if (confirmNode != null) {
            val ok = triggerNodeOrGesture(service, confirmNode)
            if (ok) resetOfferCycle()
            return ok
        }

        val rejectNode = findNodeByLabels(
            root = root,
            labels = listOf("Rechazar", "Decline")
        ) ?: return false
        return triggerNodeOrGesture(service, rejectNode)
    }
}
