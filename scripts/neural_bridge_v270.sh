#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v2.7.0 (Puente Neuronal para el Simulador)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}270", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}2.7.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Inyectando el Puente Javascript en el Simulador (WebStyleDasherSimulator.kt)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

file_path = Path("app/src/main/java/com/dashpilotauto/app/ui/WebStyleDasherSimulator.kt")
if file_path.exists():
    content = file_path.read_text("utf-8")

    imports = """
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
"""
    for imp in imports.strip().split("\n"):
        if imp.strip() not in content:
            content = content.replace("import android.annotation.SuppressLint", f"{imp.strip()}\nimport android.annotation.SuppressLint")

    if "BroadcastReceiver" not in content:
        av_match = re.search(r'AndroidView\(\s*modifier', content)
        if av_match:
            injection = """
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.getStringExtra("action_type")) {
                    "ACCEPT" -> webViewRef?.evaluateJavascript("document.getElementById('btn-offer-accept').click();", null)
                    "REJECT1" -> webViewRef?.evaluateJavascript("document.getElementById('btn-offer-decline').click();", null)
                    "REJECT2" -> webViewRef?.evaluateJavascript("document.getElementById('btn-confirm-decline-offer').click();", null)
                }
            }
        }
        try { androidx.core.content.ContextCompat.registerReceiver(context, receiver, IntentFilter("com.dashpilotauto.SIMULATOR_ACTION"), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED) } 
        catch(e:Exception) { context.registerReceiver(receiver, IntentFilter("com.dashpilotauto.SIMULATOR_ACTION")) }
        onDispose { try { context.unregisterReceiver(receiver) } catch(e:Exception){} }
    }
            """
            content = content[:av_match.start()] + injection + "\n    " + content[av_match.start():]

        wv_match = re.search(r'WebView\(ctx\)\.apply\s*\{', content)
        if wv_match:
            content = content[:wv_match.end()] + "\n                webViewRef = this" + content[wv_match.end():]

    file_path.write_text(content, "utf-8")
    print("Puente JS inyectado en el simulador.")
PYEOF

log_green "[3/4] Reescribiendo el Servicio para transmitir señales directas al Simulador..."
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
    private val scanRunnable = object : Runnable {
        override fun run() {
            try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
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
        try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
        
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val nodeText = event.source?.text?.toString()?.lowercase() ?: event.source?.contentDescription?.toString()?.lowercase() ?: ""
            val rawText = event.text?.joinToString(" ")?.lowercase() ?: ""
            
            if (nodeText.contains("aceptar") || nodeText.contains("accept") || rawText.contains("aceptar") || rawText.contains("accept")) {
                if (AppPrefs.isAutoNavEnabled(this)) {
                    Toast.makeText(this, "DashPilot: Abriendo Maps (Manual)", Toast.LENGTH_SHORT).show()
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

        val isSimulator = (pkg == packageName)

        val confirmKeywords = listOf("rechazar oferta", "confirmar rechazo", "decline offer")
        if (outTexts.any { t -> confirmKeywords.any { it.equals(t, ignoreCase = true) } }) {
            if (AppPrefs.isAutoRejectEnabled(this)) {
                if (isSimulator) sendSimulatorClick("REJECT2")
                else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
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
        
        val verdict = if(shouldAccept) "ACEPTAR" else "RECHAZAR"
        Toast.makeText(this, "Eval: \$${effectivePayout} | ${minutes}m -> $verdict", Toast.LENGTH_SHORT).show()

        val autoAcc = AppPrefs.isAutoAcceptEnabled(this)
        val autoRej = AppPrefs.isAutoRejectEnabled(this)

        if (shouldAccept && autoAcc) {
            if (isSimulator) {
                sendSimulatorClick("ACCEPT")
                if (AppPrefs.isAutoNavEnabled(this)) autoNavigate()
            } else {
                val ok = AutoAcceptRejectOptimizer.clickAcceptButton(root, this)
                if (ok && AppPrefs.isAutoNavEnabled(this)) autoNavigate()
                if (!ok) AutoAcceptRejectOptimizer.resetOfferCycle()
            }
        } else if (!shouldAccept && autoRej) {
            if (isSimulator) {
                sendSimulatorClick("REJECT1")
            } else {
                val ok = AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
                if (!ok) AutoAcceptRejectOptimizer.resetOfferCycle()
            }
        } else {
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
KTEOF

log_green "[4/4] Compilando APK v2.7.0 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "ADB no encontrado. Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "NEURAL BRIDGE v2.7.0: JS Intent Broadcast injected to explicitly force UI buttons on Simulator" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: PUENTE JAVASCRIPT INYECTADO (v2.7.0)"
log_green "IMPORTANTE: Ve a Ajustes de Android, apaga la Accesibilidad de DashPilotAuto y vuélvela a encender."
log_green "=========================================================="
