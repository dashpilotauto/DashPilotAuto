package com.dashpilotauto.app.engine
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.ConcurrentHashMap

object RouteIntelligenceSuite {
    enum class StoreSpeedProfile { BULLET, BALANCED, TRAP }

    fun getStoreSpeedProfile(storeName: String): StoreSpeedProfile {
        val low = storeName.lowercase()
        // Simulando BD de tiendas:
        if (low.contains("wingstop") || low.contains("popeyes") || low.contains("ihop")) return StoreSpeedProfile.TRAP
        if (low.contains("chick-fil-a") || low.contains("mcdonald")) return StoreSpeedProfile.BULLET
        return StoreSpeedProfile.BALANCED
    }

    fun dismissAnnoyingPopupIfPresent(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val dismissLabels = setOf("ahora no", "no gracias", "descartar", "cerrar", "dismiss", "close", "not now")
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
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
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return false
    }
}
