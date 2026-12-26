#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v2.8.1 (Toque Físico Prolongado)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}281", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}2.8.1{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Reescribiendo AutoAcceptRejectOptimizer.kt con Toque Humano de 120ms..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/AutoAcceptRejectOptimizer.kt
package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

object AutoAcceptRejectOptimizer {
    @Volatile private var lastActionTimestampMs: Long = 0L
    @Volatile private var lastHandledOfferFingerprint: String = ""
    @Volatile private var lastHandledTimestampMs: Long = 0L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 500L
    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) { lastActionTimestampMs = nowMs }
    
    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 2500L) return false
        lastHandledOfferFingerprint = clean
        lastHandledTimestampMs = nowMs
        return true
    }

    fun resetOfferCycle() {
        lastHandledOfferFingerprint = ""
        lastHandledTimestampMs = 0L
    }

    fun findNodeByLabels(root: AccessibilityNodeInfo?, labels: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        val targets = labels.map { it.trim().lowercase() }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (targets.any { t -> textVal.contains(t) || descVal.contains(t) }) return current
            for (i in 0 until current.childCount) current.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    private fun dispatchMultiTapAtLargestRect(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        
        var bestRect = Rect()
        var targetNode: AccessibilityNodeInfo? = node
        var maxDepth = 0
        
        // Buscar el contenedor con el área más grande para evitar pulsar en coordenadas 0,0
        while (targetNode != null && maxDepth < 8) {
            val r = Rect()
            targetNode.getBoundsInScreen(r)
            if (r.width() * r.height() > bestRect.width() * bestRect.height()) {
                bestRect = r
            }
            targetNode = targetNode.parent
            maxDepth++
        }
        
        if (bestRect.isEmpty || bestRect.width() <= 2 || bestRect.height() <= 2) {
            Handler(Looper.getMainLooper()).post { Toast.makeText(service, "Fallo: Coordenadas del botón son 0,0", Toast.LENGTH_SHORT).show() }
            return false
        }
        
        val cx = bestRect.exactCenterX().coerceAtLeast(1f)
        val cy = bestRect.exactCenterY().coerceAtLeast(1f)
        
        Handler(Looper.getMainLooper()).post { Toast.makeText(service, "Pulsando X:\${cx.toInt()} Y:\${cy.toInt()}", Toast.LENGTH_SHORT).show() }

        val builder = GestureDescription.Builder()
        val p1 = Path().apply { moveTo(cx, cy) }
        // Se aumenta la duración a 120ms para que Jetpack Compose registre un clic válido
        builder.addStroke(GestureDescription.StrokeDescription(p1, 0L, 120L))
        
        return service.dispatchGesture(builder.build(), null, null)
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        
        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            if (clickableNode.isClickable && clickableNode.isEnabled) {
                if (clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { markActionDispatched(); return true }
                break
            }
            clickableNode = clickableNode.parent
            hops++
        }
        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { markActionDispatched(); return true }
        
        if (dispatchMultiTapAtLargestRect(service, node)) { markActionDispatched(); return true }
        
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val ok = triggerNodeOrGesture(service, findNodeByLabels(root, listOf("aceptar", "accept")))
        if (ok) resetOfferCycle()
        return ok
    }

    fun clickRejectStepOneOrConfirm(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(root, listOf("rechazar oferta", "confirmar rechazo", "decline offer"))
        if (confirmNode != null) {
            val ok = triggerNodeOrGesture(service, confirmNode)
            if (ok) resetOfferCycle()
            return ok
        }
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("rechazar", "decline")))
    }
}
KTEOF

log_green "[3/3] Compilando APK v2.8.1 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "ADB no encontrado. Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "FIX v2.8.1: Increased dispatchGesture duration to 120ms and added coordinates Toast for debugging" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: AUTO-CLICK REFORZADO APLICADO (v2.8.1)"
log_green "=========================================================="
