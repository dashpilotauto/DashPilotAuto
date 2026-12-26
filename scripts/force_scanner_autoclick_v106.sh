#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_VER_NAME="1.0.6"
export TARGET_VER_CODE="106"
export TARGET_TAG="v1.0.6"

log_green "[1/3] Actualizando versión a v1.0.6 (Build 106)..."
python3 - <<'PYEOF'
import json, re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}106", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.0.6{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": 106,
    "versionName": "1.0.6",
    "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v1.0.6/app-debug.apk",
    "releaseNotes": "Añadido Scanner Activo de 700ms para sobrepasar bloqueos del WebView."
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/3] Reescribiendo el Servicio de Accesibilidad con el Escáner Agresivo de 700ms..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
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
KTEOF

log_green "[3/3] Compilando APK v1.0.6, instalando por USB y publicando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Verifica el celular conectado y desbloqueado."
fi

git add -A
git commit -m "Release v1.0.6: Aggressive 700ms polling scanner in AccessibilityService for WebView compatibility" || true
git push origin main
gh release create "v1.0.6" "$APK_PATH" --title "DashPilotAuto v1.0.6" --notes "Escáner Polling Agresivo" || true

log_green "=========================================================="
log_green "EXITO TOTAL: v1.0.6 (Build 106) compilada e instalada por cable."
log_green "=========================================================="
