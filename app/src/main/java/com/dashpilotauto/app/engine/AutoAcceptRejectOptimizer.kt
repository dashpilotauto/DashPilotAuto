package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

object AutoAcceptRejectOptimizer {
    @Volatile private var lastActionTimestampMs: Long = 0L
    @Volatile private var lastHandledOfferFingerprint: String = ""
    @Volatile private var lastHandledTimestampMs: Long = 0L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 400L
    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) { lastActionTimestampMs = nowMs }
    
    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 3000L) return false
        lastHandledOfferFingerprint = clean
        lastHandledTimestampMs = nowMs
        return true
    }

    fun resetOfferCycle() {
        lastHandledOfferFingerprint = ""
        lastHandledTimestampMs = 0L
    }

    fun findNodeByLabels(root: AccessibilityNodeInfo?, labels: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        val targets = labels.map { it.trim().lowercase() }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            
            if (targets.any { t -> textVal.contains(t) || descVal.contains(t) }) return current
            
            for (i in 0 until current.childCount) current.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    private fun dispatchMultiTapAtCenter(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        
        var targetNode: AccessibilityNodeInfo? = node
        var maxDepth = 0
        while (targetNode != null && (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) && maxDepth < 5) {
            targetNode = targetNode.parent
            targetNode?.getBoundsInScreen(rect)
            maxDepth++
        }
        
        if (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) return false
        
        val cx = rect.exactCenterX().coerceAtLeast(1f)
        val cy = rect.exactCenterY().coerceAtLeast(1f)
        
        // Multi-toque: Simulamos 3 toques rápidos muy cerca del centro para asegurar el acierto
        val builder = GestureDescription.Builder()
        
        val p1 = Path().apply { moveTo(cx, cy) }
        builder.addStroke(GestureDescription.StrokeDescription(p1, 0L, 40L))
        
        val p2 = Path().apply { moveTo(cx - 15f, cy) }
        builder.addStroke(GestureDescription.StrokeDescription(p2, 50L, 40L))
        
        val p3 = Path().apply { moveTo(cx + 15f, cy) }
        builder.addStroke(GestureDescription.StrokeDescription(p3, 100L, 40L))

        return service.dispatchGesture(builder.build(), null, null)
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        
        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            if (clickableNode.isClickable && clickableNode.isEnabled) {
                if (clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { markActionDispatched(); return true }
                break
            }
            clickableNode = clickableNode.parent
            hops++
        }
        
        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { markActionDispatched(); return true }
        
        if (dispatchMultiTapAtCenter(service, node)) { markActionDispatched(); return true }
        
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val ok = triggerNodeOrGesture(service, findNodeByLabels(root, listOf("aceptar", "accept")))
        if (ok) resetOfferCycle()
        return ok
    }

    fun clickRejectStepOneOrConfirm(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        
        val confirmNode = findNodeByLabels(root, listOf("rechazar oferta", "confirmar rechazo", "decline offer"))
        if (confirmNode != null) {
            val ok = triggerNodeOrGesture(service, confirmNode)
            if (ok) resetOfferCycle()
            return ok
        }
        
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("rechazar", "decline")))
    }
}
