package com.dashpilotauto.app.engine

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

object AutoAcceptRejectOptimizer {
    @Volatile
    private var lastActionTimestampMs: Long = 0L

    @Volatile
    private var lastHandledOfferFingerprint: String = ""

    @Volatile
    private var lastHandledTimestampMs: Long = 0L

    private const val MIN_TAP_INTERVAL_MS = 320L
    private const val DUPLICATE_OFFER_WINDOW_MS = 2500L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        if (nowMs - lastActionTimestampMs < MIN_TAP_INTERVAL_MS) {
            return false
        }
        lastActionTimestampMs = nowMs
        return true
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

    fun findClickableNodeByLabels(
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
                var clickableNode: AccessibilityNodeInfo? = current
                var hops = 0
                while (clickableNode != null && hops < 5) {
                    if (clickableNode.isClickable && clickableNode.isEnabled) {
                        return clickableNode
                    }
                    clickableNode = clickableNode.parent
                    hops++
                }
                if (current.isEnabled) return current
            }

            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?): Boolean {
        if (!canDispatchAction()) return false
        val target = findClickableNodeByLabels(
            root = root,
            labels = listOf("Aceptar", "Accept")
        ) ?: return false
        val performed = target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (performed) {
            resetOfferCycle()
        }
        return performed
    }

    fun clickRejectStepOneOrConfirm(root: AccessibilityNodeInfo?): Boolean {
        if (!canDispatchAction()) return false
        // Primero intentar confirmar el segundo paso ("Rechazar oferta") si el diálogo ya está abierto
        val confirmNode = findClickableNodeByLabels(
            root = root,
            labels = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        )
        if (confirmNode != null) {
            val done = confirmNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (done) {
                resetOfferCycle()
            }
            return done
        }

        // Si no está en el paso de confirmación, pulsar "Rechazar"
        val rejectNode = findClickableNodeByLabels(
            root = root,
            labels = listOf("Rechazar", "Decline")
        ) ?: return false
        return rejectNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
}
