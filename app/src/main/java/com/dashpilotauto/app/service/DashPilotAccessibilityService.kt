package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer
import com.dashpilotauto.app.engine.RouteIntelligenceSuite
import com.dashpilotauto.app.data.AppPrefs

class DashPilotAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val scanRunnable = object : Runnable {
        override fun run() {
            try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
            handler.postDelayed(this, 700L) // 1. Ojo: Escáner maestro
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(scanRunnable)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        return super.onUnbind(intent)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
    }
    override fun onInterrupt() {}

    private fun autoNavigate() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=restaurante"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch(e: Exception){}
    }

    private fun evaluateAndActOnSimulatorOrLiveScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        // RAMA 4: Cierre de Popups Autohumano
        if (RouteIntelligenceSuite.dismissAnnoyingPopupIfPresent(root)) return

        val outTexts = ArrayList<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { outTexts.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { outTexts.add(it) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        if (outTexts.isEmpty()) return

        // 2 Pasos
        val confirmKeywords = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        if (outTexts.any { t -> confirmKeywords.any { it.equals(t, ignoreCase = true) } }) {
            if (AppPrefs.isAutoClickEnabled(this)) AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        val hasAccept = outTexts.any { it.contains("Aceptar", true) || it.contains("Accept", true) }
        val hasReject = outTexts.any { it.contains("Rechazar", true) || it.contains("Decline", true) }
        if (!hasAccept || !hasReject) return

        val joined = outTexts.joinToString(" | ")
        val payoutMatch = Regex("""\$(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*mi\b""", RegexOption.IGNORE_CASE).find(joined)
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

        if (!AutoAcceptRejectOptimizer.shouldProcessOffer("$payout-$miles")) return
        
        // RAMA 1: Leer variables dinámicas de la UI
        val minPayout = AppPrefs.getMinPayout(this).toDouble()
        val minDpm = AppPrefs.getMinDpm(this).toDouble()
        val maxMiles = AppPrefs.getMaxMiles(this).toDouble()

        // RAMA 3: Escudo Anti-Trampas (Tienda Trampa = -$3.00)
        // Heurística simple: tomamos un texto largo antes del dinero como nombre de tienda
        val storeName = joined
        val storeProfile = RouteIntelligenceSuite.getStoreSpeedProfile(storeName)
        var effectivePayout = payout
        var penaltyMsg = ""
        if (storeProfile == RouteIntelligenceSuite.StoreSpeedProfile.TRAP) {
            effectivePayout -= 3.0
            penaltyMsg = " (Trampa: -$3.00)"
        }
        
        val dpm = if (miles > 0.1) effectivePayout / miles else effectivePayout
        val shouldAccept = effectivePayout >= minPayout && dpm >= minDpm && miles <= maxMiles
        
        Toast.makeText(this, "Evaluado: \$${effectivePayout}$penaltyMsg -> ${if(shouldAccept) "ACEPTAR" else "RECHAZAR"}", Toast.LENGTH_LONG).show()

        // RAMA 1 (Control Total): Solo actúa si el AutoClick está encendido
        if (AppPrefs.isAutoClickEnabled(this)) {
            val ok = if (shouldAccept) AutoAcceptRejectOptimizer.clickAcceptButton(root, this) 
                     else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            
            if (ok && shouldAccept) {
                // RAMA 2: Auto-Navegación si aceptó correctamente
                autoNavigate()
            } else if (!ok) {
                AutoAcceptRejectOptimizer.resetOfferCycle()
            }
        } else {
            AutoAcceptRejectOptimizer.resetOfferCycle() // Purga huella si solo estamos observando
        }
    }
}
