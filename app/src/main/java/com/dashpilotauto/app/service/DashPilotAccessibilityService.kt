package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer
import com.dashpilotauto.app.engine.RouteIntelligenceSuite

class DashPilotAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val scanRunnable = object : Runnable {
        override fun run() {
            try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
            handler.postDelayed(this, 700L) // Escáner forzado continuo
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(scanRunnable)
        Toast.makeText(this, "DashPilot: Escáner 700ms Activo", Toast.LENGTH_SHORT).show()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
    }

    override fun onInterrupt() {}

    private fun collectVisibleTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val out = ArrayList<String>(64)
        val q = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (q.isNotEmpty()) {
            val n = q.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
        }
        return out
    }

    private fun evaluateAndActOnSimulatorOrLiveScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        // Permite escanear DoorDash y la propia app (Simulador)
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        RouteIntelligenceSuite.dismissAnnoyingPopupIfPresent(root)

        val texts = collectVisibleTexts(root)
        if (texts.isEmpty()) return

        val confirmKeywords = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        if (texts.any { t -> confirmKeywords.any { it.equals(t, ignoreCase = true) } }) {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        val hasAccept = texts.any { it.contains("Aceptar", true) || it.contains("Accept", true) }
        val hasReject = texts.any { it.contains("Rechazar", true) || it.contains("Decline", true) }
        if (!hasAccept || !hasReject) return

        val joined = texts.joinToString(" | ")
        val payoutMatch = Regex("""\$(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*mi\b""", RegexOption.IGNORE_CASE).find(joined)
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

        val fingerprint = "$payout-$miles"
        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return
        
        val dpm = if (miles > 0.1) payout / miles else payout
        val shouldAccept = payout >= 7.0 && dpm >= 1.50 && miles <= 7.5
        
        Toast.makeText(this, "DashPilot evaluó: " + if(shouldAccept) "ACEPTAR" else "RECHAZAR", Toast.LENGTH_SHORT).show()

        val ok = if (shouldAccept) AutoAcceptRejectOptimizer.clickAcceptButton(root, this) 
                 else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
        
        if (!ok) AutoAcceptRejectOptimizer.resetOfferCycle()
    }
}
