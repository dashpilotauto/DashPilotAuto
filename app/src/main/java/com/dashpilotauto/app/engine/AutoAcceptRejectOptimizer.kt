package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.service.BubbleExclusionZone

object AutoAcceptRejectOptimizer {
    private fun emitTapEffect(service: android.accessibilityservice.AccessibilityService?, node: android.view.accessibility.AccessibilityNodeInfo, action: com.dashpilotauto.app.service.TapActionType, label: String) {
        val ctx = service?.applicationContext ?: return
        val r = android.graphics.Rect()
        runCatching { node.getBoundsInScreen(r) }
        if (!r.isEmpty) {
            com.dashpilotauto.app.service.AutoclickVisualAndRouteGuard.showTapIndicator(
                ctx, r.exactCenterX(), r.exactCenterY(), action, label
            )
        }
    }

    @Volatile private var lastActionTimestampMs: Long = 0L
    @Volatile private var lastHandledOfferFingerprint: String = ""
    @Volatile private var lastHandledTimestampMs: Long = 0L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        (nowMs - lastActionTimestampMs) >= 350L

    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) {
        lastActionTimestampMs = nowMs
    }

    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 3500L) return false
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
        val targets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val visible = try { current.isVisibleToUser } catch (_: Exception) { true }
            if (!visible) continue
            val textVal = try { current.text?.toString()?.trim()?.lowercase().orEmpty() } catch (_: Exception) { "" }
            val descVal = try { current.contentDescription?.toString()?.trim()?.lowercase().orEmpty() } catch (_: Exception) { "" }
            val matches = targets.any { t ->
                textVal == t || descVal == t ||
                        textVal.startsWith("$t ") || descVal.startsWith("$t ") ||
                        (t.length >= 10 && (textVal.contains(t) || descVal.contains(t)))
            }
            if (matches) {
                val r = Rect()
                try { current.getBoundsInScreen(r) } catch (_: Exception) {}
                if (r.isEmpty || !BubbleExclusionZone.contains(r.exactCenterX(), r.exactCenterY())) {
                    return current
                }
            }
            val count = try { current.childCount } catch (_: Exception) { 0 }
            for (i in 0 until count) {
                try { current.getChild(i)?.let { queue.add(it) } } catch (_: Exception) {}
            }
        }
        return null
    }

    private fun dispatchTapAtLargestRect(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        var bestRect = Rect()
        var targetNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (targetNode != null && hops < 7) {
            val r = Rect()
            try { targetNode.getBoundsInScreen(r) } catch (_: Exception) {}
            if (!r.isEmpty && r.width() > 4 && r.height() > 4 && (r.width() * r.height()) > (bestRect.width() * bestRect.height())) {
                bestRect = r
            }
            targetNode = try { targetNode.parent } catch (_: Exception) { null }
            hops++
        }
        if (bestRect.isEmpty || bestRect.width() <= 4 || bestRect.height() <= 4) return false

        val cx = bestRect.exactCenterX().coerceAtLeast(1f)
        val cy = bestRect.exactCenterY().coerceAtLeast(1f)
        if (BubbleExclusionZone.contains(cx, cy)) return false

        val path = Path().apply { moveTo(cx, cy) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 120L))
            .build()
        return try {
            service.dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false

        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            val canClick = try { clickableNode.isClickable && clickableNode.isEnabled && clickableNode.isVisibleToUser } catch (_: Exception) { false }
            if (canClick) {
                runCatching { emitTapEffect(service, clickableNode, com.dashpilotauto.app.service.TapActionType.GENERIC, "AUTOCLICK") }
                val ok = try { clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (_: Exception) { false }
                if (ok) {
                    markActionDispatched()
                    return true
                }
                break
            }
            clickableNode = try { clickableNode.parent } catch (_: Exception) { null }
            hops++
        }

        val nodeEnabled = try { node.isEnabled && node.isVisibleToUser } catch (_: Exception) { false }
        if (nodeEnabled) {
            runCatching { emitTapEffect(service, node, com.dashpilotauto.app.service.TapActionType.GENERIC, "AUTOCLICK") }
            val ok = try { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (_: Exception) { false }
            if (ok) {
                markActionDispatched()
                return true
            }
        }

        if (dispatchTapAtLargestRect(service, node)) {
            markActionDispatched()
            return true
        }
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("aceptar", "accept")))
    }

    fun clickRejectStepOne(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("rechazar", "decline")))
    }

    fun clickRejectConfirmStepTwo(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(
            root,
            listOf("rechazar oferta", "confirmar rechazo", "decline offer", "confirm decline")
        ) ?: return false
        return triggerNodeOrGesture(service, confirmNode)
    }
}