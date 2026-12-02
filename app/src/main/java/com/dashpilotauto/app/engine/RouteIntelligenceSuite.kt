package com.dashpilotauto.app.engine

import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.ConcurrentHashMap

object RouteIntelligenceSuite {
    enum class StoreSpeedProfile(val label: String, val extraWaitMinutes: Int) {
        BULLET("Tienda Bala", 0), BALANCED("Ritmo Normal", 3), TRAP("Tienda Trampa", 12)
    }

    private val storeWaitLog = ConcurrentHashMap<String, MutableList<Int>>()

    fun getStoreSpeedProfile(storeName: String): StoreSpeedProfile {
        val key = storeName.trim().lowercase()
        val bucket = storeWaitLog[key] ?: return StoreSpeedProfile.BALANCED
        val avg = synchronized(bucket) { if (bucket.isEmpty()) return StoreSpeedProfile.BALANCED; bucket.average() }
        return when { avg <= 4.0 -> StoreSpeedProfile.BULLET; avg >= 11.0 -> StoreSpeedProfile.TRAP; else -> StoreSpeedProfile.BALANCED }
    }

    fun dismissAnnoyingPopupIfPresent(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val dismissLabels = setOf("ahora no", "no gracias", "descartar", "cerrar", "dismiss", "close", "not now")
        val q = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (q.isNotEmpty()) {
            val node = q.removeFirst()
            val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (txt in dismissLabels || desc in dismissLabels) {
                var target: AccessibilityNodeInfo? = node
                var hops = 0
                while (target != null && hops < 5) {
                    if (target.isClickable && target.isEnabled && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                    target = target.parent
                    hops++
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { q.add(it) }
        }
        return false
    }
}
