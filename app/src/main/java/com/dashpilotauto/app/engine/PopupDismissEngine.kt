package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Motor de auto-cierre de pop-ups molestos (encuestas, promociones,
 * avisos de pausa o banners que bloquean la vista de ofertas).
 */
object PopupDismissEngine {

    private val dismissLabels = listOf(
        "not now",
        "no thanks",
        "dismiss",
        "got it",
        "continue dashing",
        "resume dash",
        "ahora no",
        "no gracias",
        "entendido",
        "cerrar",
        "omitir",
        "reanudar"
    )

    private var lastDismissAtMs = 0L

    fun tryDismissKnownPopup(
        service: AccessibilityService,
        root: AccessibilityNodeInfo?,
        cooldownMs: Long = 2_500L
    ): Boolean {
        if (root == null) return false
        val now = System.currentTimeMillis()
        if (now - lastDismissAtMs < cooldownMs) return false

        val target = findDismissNode(root) ?: return false
        lastDismissAtMs = now
        return HumanTouchEngine.tapNodeHuman(service, target)
    }

    private fun findDismissNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = (node.text?.toString() ?: "").trim().lowercase()
        val desc = (node.contentDescription?.toString() ?: "").trim().lowercase()
        val matches = dismissLabels.any { label ->
            text == label || desc == label || text.contains(label)
        }
        if (matches && (node.isClickable || node.parent?.isClickable == true)) {
            return if (node.isClickable) node else node.parent
        }
        for (i in 0 until node.childCount) {
            val found = findDismissNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }
}
