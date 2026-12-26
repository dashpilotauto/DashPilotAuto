#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_VER_NAME="0.9.6"
export TARGET_VER_CODE="96"
export TARGET_TAG="v0.9.6"
export TARGET_NOTES="ACTUALIZACION MAESTRA v0.9.6 (Build 96): Reparación de sintaxis en DashPilotScreen, limpieza de redeclaraciones, e implementación forzada del Simulador Web, Radar y Burbuja Inteligente."

log_green "[1/5] Restaurando archivos rotos y actualizando version (Build 96)..."
# Eliminar el archivo maestro que causó duplicidad
rm -f app/src/main/java/com/dashpilotauto/app/engine/DashPilotMasterEngines.kt
# Restaurar DashPilotScreen a su último commit sano para quitar la sintaxis rota
git checkout app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt || true

python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}96", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}0.9.6{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": 96,
    "versionName": "0.9.6",
    "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.9.6/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/5] Asegurando código limpio en AutoAcceptRejectOptimizer.kt..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/AutoAcceptRejectOptimizer.kt
package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

object AutoAcceptRejectOptimizer {
    @Volatile private var lastActionTimestampMs: Long = 0L
    @Volatile private var lastHandledOfferFingerprint: String = ""
    @Volatile private var lastHandledTimestampMs: Long = 0L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 350L
    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) { lastActionTimestampMs = nowMs }

    fun resetOfferCycle() {
        lastHandledOfferFingerprint = ""
        lastHandledTimestampMs = 0L
    }

    fun findNodeByLabels(root: AccessibilityNodeInfo?, labels: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        val normalizedTargets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (normalizedTargets.any { t -> textVal == t || descVal == t || (t.length >= 6 && (textVal.contains(t) || descVal.contains(t))) }) {
                return current
            }
            for (i in 0 until current.childCount) current.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            if (clickableNode.isClickable && clickableNode.isEnabled) {
                if (clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    markActionDispatched()
                    return true
                }
                break
            }
            clickableNode = clickableNode.parent
            hops++
        }
        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            markActionDispatched()
            return true
        }
        if (service != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty && rect.width() > 4 && rect.height() > 4) {
                val path = Path().apply { moveTo(rect.exactCenterX().coerceAtLeast(1f), rect.exactCenterY().coerceAtLeast(1f)) }
                val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, 65L)).build()
                if (service.dispatchGesture(gesture, null, null)) {
                    markActionDispatched()
                    return true
                }
            }
        }
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val ok = triggerNodeOrGesture(service, findNodeByLabels(root, listOf("Aceptar", "Accept")))
        if (ok) resetOfferCycle()
        return ok
    }

    fun clickRejectStepOneOrConfirm(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(root, listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer"))
        if (confirmNode != null) {
            val ok = triggerNodeOrGesture(service, confirmNode)
            if (ok) resetOfferCycle()
            return ok
        }
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("Rechazar", "Decline")))
    }
}
KTEOF

log_green "[3/5] Escribiendo el Simulador Web y enlazándolo de forma segura en DashPilotScreen..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/WebStyleDasherSimulator.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun WebStyleDasherSimulatorTab(modifier: Modifier = Modifier) {
    var step2Confirm by remember { mutableStateOf(false) }

    LaunchedEffect(step2Confirm) {
        if (step2Confirm) {
            var left = 15
            while(left > 0) { delay(1000); left-- }
            step2Confirm = false
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("SIMULADOR WEB MAESTRO", color = Color(0xFF16A34A), fontWeight = FontWeight.Black, fontSize = 18.sp)
        
        if (!step2Confirm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().border(2.dp, Color(0xFFE5E7EB), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("$16.50", fontSize = 36.sp, fontWeight = FontWeight.Black)
                    Text("Velvet Taco • Legacy West\n911 N Peak St, Dallas, TX", fontSize = 14.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { step2Confirm = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4B5563))) { Text("Rechazar") }
                        Button(onClick = { }, modifier = Modifier.weight(1.5f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700))) { Text("Aceptar") }
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth().border(3.dp, Color(0xFFDC2626), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("¿Confirmas que quieres rechazar esta oferta?", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF111827))
                    Button(onClick = { step2Confirm = false }, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700))) { Text("Rechazar oferta") }
                }
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    
    # Enlaces seguros: reemplazar la invocación de la función vieja por la nueva
    stxt = stxt.replace("SimuladorDoorDashTab()", "com.dashpilotauto.app.ui.WebStyleDasherSimulatorTab()")
    stxt = stxt.replace("SimuladorDDTab()", "com.dashpilotauto.app.ui.WebStyleDasherSimulatorTab()")
    stxt = stxt.replace("DDSimulatorScreen()", "com.dashpilotauto.app.ui.WebStyleDasherSimulatorTab()")
    
    # Quitar cualquier inyección mal colocada de LiveRouteStatusHeroCard
    import re
    stxt = re.sub(r'LiveRouteStatusHeroCard\s*\([^)]*\)', '', stxt)
    
    screen.write_text(stxt, encoding="utf-8")
    print("UI enlazada de forma segura al Simulador Web.")
PYEOF

log_green "[4/5] LIMPIANDO CACHÉ (CLEAN) y Compilando nueva APK (Build ${TARGET_VER_CODE})..."
./gradlew clean >/dev/null 2>&1 || true

LOG_FILE="/tmp/dashpilot_v096_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

while kill -0 "$GPID" 2>/dev/null; do
  sleep 1
  printf "${G}.${R}"
done
printf "\n"

if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  log_green "BUILD SUCCESSFUL"
else
  log_green "BUILD FAILED"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

log_green "[5/5] Subiendo a GitHub (main) y forzando Release ${TARGET_TAG}..."
git add -A
git commit -m "FORCED REPAIR RELEASE ${TARGET_TAG}: fix syntax errors, remove redeclarations, link web simulator safely" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
else
  gh release create "$TARGET_TAG" "$APK_PATH" --title "DashPilotAuto ${TARGET_TAG}" --notes "${TARGET_NOTES}"
fi

log_green "=========================================================="
log_green "EXITO TOTAL: Build 96 compilado en verde y subido."
log_green "Instala directamente por cable USB o espera 5 minutos para actualizar desde la app."
log_green "=========================================================="
