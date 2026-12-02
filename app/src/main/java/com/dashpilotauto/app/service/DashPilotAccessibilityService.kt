package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer

class DashPilotAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val scanRunnable = object : Runnable {
        override fun run() {
            try {
                evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow)
            } catch (_: Exception) {}
            // Escanea la pantalla visible cada 700ms forzosamente
            handler.postDelayed(this, 700L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(scanRunnable)
        Toast.makeText(this, "DashPilot: Escáner Activo", Toast.LENGTH_SHORT).show()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow)
        } catch (_: Exception) {}
    }

    override fun onInterrupt() {}

    private fun collectVisibleTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val out = ArrayList<String>(64)
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(root)
        while (q.isNotEmpty()) {
            val n = q.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { q.add(it) }
            }
        }
        return out
    }

    private fun evaluateAndActOnSimulatorOrLiveScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        // Permite escanear la propia app (Simulador) y DoorDash
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        val texts = collectVisibleTexts(root)
        if (texts.isEmpty()) return

        // Paso 2: Si detecta la confirmación de rechazo, ejecuta Inmediato
        val confirmKeywords = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        if (texts.any { t -> confirmKeywords.any { it.equals(t, ignoreCase = true) } }) {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        // Paso 1: Confirmar que es la tarjeta de oferta principal
        val hasAccept = texts.any { it.equals("Aceptar", ignoreCase = true) || it.equals("Accept", ignoreCase = true) || it.contains("Aceptar", true) }
        val hasReject = texts.any { it.equals("Rechazar", ignoreCase = true) || it.equals("Decline", ignoreCase = true) || it.contains("Rechazar", true) }
        if (!hasAccept || !hasReject) return

        val joined = texts.joinToString(" | ")
        val payoutMatch = Regex("""\$(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*mi\b""", RegexOption.IGNORE_CASE).find(joined)

        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

        val fingerprint = "$payout-$miles"
        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val dpm = if (miles > 0.1) payout / miles else payout
        
        // Filtros duros fijos para la prueba:
        // Si el pago es >= $7.00 Y es >= $1.50/mi Y millas son <= 7.5
        val shouldAccept = payout >= 7.0 && dpm >= 1.50 && miles <= 7.5

        val actionStr = if (shouldAccept) "ACEPTAR" else "RECHAZAR"
        
        // Alerta visual en pantalla para demostrar que el bot está vivo
        Toast.makeText(this, "DashPilot evaluó: $$payout -> $actionStr", Toast.LENGTH_SHORT).show()

        val ok = if (shouldAccept) {
            AutoAcceptRejectOptimizer.clickAcceptButton(root, this)
        } else {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
        }

        // Si falló el clic, reseteamos para que vuelva a intentar en 700ms
        if (!ok) {
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
