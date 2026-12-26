#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.2.0 (Temporizadores y Anti-Bloqueo)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}320", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.2.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Añadiendo Temporizador de Acción a las Preferencias..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt
package com.dashpilotauto.app.data
import android.content.Context

object AppPrefs {
    private const val PREFS = "dashpilot_prefs"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()
    
    fun isAutoRejectEnabled(c: Context) = prefs(c).getBoolean("auto_reject", false)
    fun setAutoRejectEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject", v).apply()
    
    fun isAutoNavEnabled(c: Context) = prefs(c).getBoolean("auto_nav", true)
    fun setAutoNavEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav", v).apply()

    fun getActionDelay(c: Context) = prefs(c).getInt("action_delay", 2)
    fun setActionDelay(c: Context, v: Int) = prefs(c).edit().putInt("action_delay", v).apply()

    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v).apply()
    
    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v).apply()
    
    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v).apply()
    
    fun getMaxTime(c: Context) = prefs(c).getInt("max_time", 30)
    fun setMaxTime(c: Context, v: Int) = prefs(c).edit().putInt("max_time", v).apply()
}
KTEOF

log_green "[3/4] Inyectando el Slider de Retraso de Tiempo en la Interfaz..."
python3 - <<'PYEOF'
import re
from pathlib import Path

file_path = Path("app/src/main/java/com/dashpilotauto/app/ui/NativeDasherSimulator.kt")
if file_path.exists():
    content = file_path.read_text(encoding="utf-8")
    
    # 1. Agregar variable de estado
    if "var actionDelay by remember" not in content:
        content = content.replace("var maxTime by remember { mutableStateOf(AppPrefs.getMaxTime(context).toFloat()) }",
                                  "var maxTime by remember { mutableStateOf(AppPrefs.getMaxTime(context).toFloat()) }\n    var actionDelay by remember { mutableStateOf(AppPrefs.getActionDelay(context).toFloat()) }")
    
    # 2. Agregar al LaunchedEffect
    if "AppPrefs.setActionDelay(" not in content:
        content = content.replace("LaunchedEffect(autoAccept, autoReject, autoNav, minPayout, minDpm, maxMiles, maxTime) {",
                                  "LaunchedEffect(autoAccept, autoReject, autoNav, minPayout, minDpm, maxMiles, maxTime, actionDelay) {")
        content = content.replace("AppPrefs.setMaxTime(context, maxTime.toInt())",
                                  "AppPrefs.setMaxTime(context, maxTime.toInt())\n        AppPrefs.setActionDelay(context, actionDelay.toInt())")
    
    # 3. Agregar el Slider visualmente después del Auto-Rechazar
    slider_code = """
                HorizontalDivider(color = Color.DarkGray)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { 
                    Text("Retraso de Acción (Simula tiempo humano)", color = Color.LightGray, fontSize = 12.sp)
                    Text("${actionDelay.toInt()} seg", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) 
                }
                Slider(value = actionDelay, onValueChange = { actionDelay = it }, valueRange = 0f..10f, steps = 9)
                HorizontalDivider(color = Color.DarkGray)
    """
    if "Retraso de Acción" not in content:
        content = content.replace("HorizontalDivider(color = Color.DarkGray)", slider_code, 1)

    file_path.write_text(content, encoding="utf-8")
PYEOF

log_green "[4/4] Instalando el Cerrojo Anti-Bloqueo y los Retrasos en el Servicio (El Cerebro)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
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
KTEOF

log_green "[5/5] Compilando APK v3.2.0 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "ADB no encontrado. Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "FLOW FIX v3.2.0: Added dynamic execution delays and strict threading lock (isActionLocked) to prevent UI freezing and allow End Dash." || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: TEMPORIZADORES Y ANTI-BLOQUEO (v3.2.0)"
log_green "=========================================================="
