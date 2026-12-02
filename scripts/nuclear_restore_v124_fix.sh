#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0;31m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_red() { printf "${R}%s\033[0m\n" "$1"; }

export TARGET_VER_NAME="1.2.4"
export TARGET_VER_CODE="124"
export TARGET_TAG="v1.2.4"

log_green "[1/3] Actualizando versión a v1.2.4 (Build 124)..."
python3 - <<'PYEOF'
import json, re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}124", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.2.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Corrigiendo los errores de referencia 'q' en el motor..."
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

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 250L
    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) { lastActionTimestampMs = nowMs }
    
    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 2000L) return false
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
        val targets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val q = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (q.isNotEmpty()) {
            val current = q.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (targets.any { t -> textVal == t || descVal == t || (t.length >= 6 && (textVal.contains(t) || descVal.contains(t))) }) return current
            for (i in 0 until current.childCount) current.getChild(i)?.let { q.add(it) }
        }
        return null
    }

    private fun dispatchTapAtCenter(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) return false
        val path = Path().apply { moveTo(rect.exactCenterX().coerceAtLeast(1f), rect.exactCenterY().coerceAtLeast(1f)) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, 60L)).build()
        return service.dispatchGesture(gesture, null, null)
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
        if (dispatchTapAtCenter(service, node)) { markActionDispatched(); return true }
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

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/RouteIntelligenceSuite.kt
package com.dashpilotauto.app.engine

import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.ConcurrentHashMap

object RouteIntelligenceSuite {
    enum class StoreSpeedProfile(val label: String, val extraWaitMinutes: Int) {
        BULLET("Tienda Bala", 0), BALANCED("Ritmo Normal", 3), TRAP("Tienda Trampa", 12)
    }

    private val storeWaitLog = ConcurrentHashMap<String, MutableList<Int>>()

    fun getStoreSpeedProfile(storeName: String): StoreSpeedProfile {
        val key = storeName.trim().lowercase()
        val bucket = storeWaitLog[key] ?: return StoreSpeedProfile.BALANCED
        val avg = synchronized(bucket) { if (bucket.isEmpty()) return StoreSpeedProfile.BALANCED; bucket.average() }
        return when { avg <= 4.0 -> StoreSpeedProfile.BULLET; avg >= 11.0 -> StoreSpeedProfile.TRAP; else -> StoreSpeedProfile.BALANCED }
    }

    fun dismissAnnoyingPopupIfPresent(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val dismissLabels = setOf("ahora no", "no gracias", "descartar", "cerrar", "dismiss", "close", "not now")
        val q = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (q.isNotEmpty()) {
            val node = q.removeFirst()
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
            for (i in 0 until node.childCount) node.getChild(i)?.let { q.add(it) }
        }
        return false
    }
}
KTEOF

log_green "[3/3] Compilando e Instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  if adb -d install -r -d "$APK_PATH"; then
      log_green "=========================================================="
      log_green "EXITO TOTAL: FUNCIONES RESTAURADAS EN v1.2.4."
      log_green "=========================================================="
  else
      log_red "=========================================================="
      log_red "ERROR: ADB falló."
      log_red "=========================================================="
      exit 1
  fi
fi

git add -A
git commit -m "FIX v1.2.4: Resolved unresolved reference 'q' in engines" || true
git push origin main
