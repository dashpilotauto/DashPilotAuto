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
    // EL CERROJO MAESTRO: Evita el bucle y la pantalla congelada
    @Volatile private var isActionLocked = false
    @Volatile private var lastPopupDismissTime = 0L

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (!isActionLocked) {
                try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
            }
            handler.postDelayed(this, 700L)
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
        if (!isActionLocked) {
            try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
        }
        
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val nodeText = event.source?.text?.toString()?.lowercase() ?: event.source?.contentDescription?.toString()?.lowercase() ?: ""
            if (nodeText.contains("aceptar") || nodeText.contains("accept")) {
                if (AppPrefs.isAutoNavEnabled(this)) {
                    autoNavigate()
                }
            }
        }
    }
    
    override fun onInterrupt() {}

    private fun autoNavigate() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=restaurante"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch(e: Exception){}
    }

    private fun sendSimulatorClick(actionType: String) {
        val intent = Intent("com.dashpilotauto.SIMULATOR_ACTION")
        intent.putExtra("action_type", actionType)
        sendBroadcast(intent)
    }

    private fun evaluateAndActOnSimulatorOrLiveScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        // Anti-Spam Popups: Solo intenta cerrar un popup 1 vez cada 5 segundos para no trabar el Finalizar Dash
        if (System.currentTimeMillis() - lastPopupDismissTime > 5000L) {
            if (RouteIntelligenceSuite.dismissAnnoyingPopupIfPresent(root)) {
                lastPopupDismissTime = System.currentTimeMillis()
                return
            }
        }

        val outTexts = ArrayList<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { outTexts.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { outTexts.add(it) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        if (outTexts.isEmpty()) return

        val isSimulator = (pkg == packageName)

        // ============================================
        // CAPA 2: CONFIRMAR RECHAZO (Rápido y Seguro)
        // ============================================
        val confirmKeywords = listOf("rechazar oferta", "confirmar rechazo", "decline offer")
        if (outTexts.any { t -> confirmKeywords.any { it.equals(t, ignoreCase = true) } }) {
            if (AppPrefs.isAutoRejectEnabled(this)) {
                isActionLocked = true // Trancamos el escáner
                
                // Retraso fijo y seguro de 1 segundo para la Capa 2
                handler.postDelayed({
                    if (isSimulator) sendSimulatorClick("REJECT2")
                    else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this@DashPilotAccessibilityService)
                    
                    // Liberar cerrojo después de presionar
                    handler.postDelayed({ isActionLocked = false }, 1000L)
                }, 1000L)
            }
            return
        }

        val hasAccept = outTexts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = outTexts.any { it.contains("rechazar", true) || it.contains("decline", true) }
        if (!hasAccept || !hasReject) return

        val joined = outTexts.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(joined)
        val timeMatch = Regex("""(\d+)\s*(min|minutos|minutes)""", RegexOption.IGNORE_CASE).find(joined)
        
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val minutes = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        // Evitar procesar la misma orden dos veces seguidas
        if (!AutoAcceptRejectOptimizer.shouldProcessOffer("$payout-$miles")) return
        
        val minPayout = AppPrefs.getMinPayout(this).toDouble()
        val minDpm = AppPrefs.getMinDpm(this).toDouble()
        val maxMiles = AppPrefs.getMaxMiles(this).toDouble()
        val maxTime = AppPrefs.getMaxTime(this)

        val storeName = joined
        val storeProfile = RouteIntelligenceSuite.getStoreSpeedProfile(storeName)
        var effectivePayout = payout
        if (storeProfile == RouteIntelligenceSuite.StoreSpeedProfile.TRAP) effectivePayout -= 3.0
        
        val dpm = if (miles > 0.1) effectivePayout / miles else effectivePayout
        val shouldAccept = effectivePayout >= minPayout && dpm >= minDpm && miles <= maxMiles && minutes <= maxTime
        
        val autoAcc = AppPrefs.isAutoAcceptEnabled(this)
        val autoRej = AppPrefs.isAutoRejectEnabled(this)
        
        // Si no va a hacer nada, limpiamos memoria y no bloqueamos
        if ((shouldAccept && !autoAcc) || (!shouldAccept && !autoRej)) {
            Toast.makeText(this, "Manual Eval: \$${effectivePayout} -> ${if(shouldAccept) "ACEPTAR" else "RECHAZAR"}", Toast.LENGTH_SHORT).show()
            AutoAcceptRejectOptimizer.resetOfferCycle()
            return
        }

        // ============================================
        // CAPA 1: ACEPTAR O RECHAZAR (Con Retraso Dinámico)
        // ============================================
        val delaySecs = AppPrefs.getActionDelay(this)
        isActionLocked = true // Cerramos el escáner para que no congele el teléfono

        Toast.makeText(this, "Bot \$${effectivePayout} -> ${if(shouldAccept) "ACEPTAR" else "RECHAZAR"} (Espera ${delaySecs}s)", Toast.LENGTH_LONG).show()

        handler.postDelayed({
            if (shouldAccept) {
                if (isSimulator) {
                    sendSimulatorClick("ACCEPT")
                    if (AppPrefs.isAutoNavEnabled(this@DashPilotAccessibilityService)) autoNavigate()
                } else {
                    val ok = AutoAcceptRejectOptimizer.clickAcceptButton(root, this@DashPilotAccessibilityService)
                    if (ok && AppPrefs.isAutoNavEnabled(this@DashPilotAccessibilityService)) autoNavigate()
                }
            } else {
                if (isSimulator) sendSimulatorClick("REJECT1")
                else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this@DashPilotAccessibilityService)
            }
            
            // Liberamos el teléfono 1.5 segundos después de inyectar el toque
            handler.postDelayed({ isActionLocked = false }, 1500L)
            
        }, delaySecs * 1000L)
    }
}
