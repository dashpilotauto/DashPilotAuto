#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v2.5.0 (Inyección Táctil Absoluta)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}250", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}2.5.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Forzando permisos de gestos en accessibility_service_config.xml..."
cat <<'XMLEOF' > app/src/main/res/xml/accessibility_service_config.xml
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowContentChanged|typeViewClicked|typeViewTextChanged|typeWindowsChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault|flagIncludeNotImportantViews|flagReportViewIds|flagRetrieveInteractiveWindows|flagRequestFilterKeyEvents"
    android:canPerformGestures="true"
    android:canRetrieveWindowContent="true"
    android:description="@string/app_name"
    android:notificationTimeout="80" />
XMLEOF

log_green "[3/4] Reescribiendo AutoAcceptRejectOptimizer.kt con Inyección Multi-Toque Absoluta..."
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

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 400L
    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) { lastActionTimestampMs = nowMs }
    
    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 3000L) return false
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

    private fun dispatchMultiTapAtCenter(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        
        var targetNode: AccessibilityNodeInfo? = node
        var maxDepth = 0
        while (targetNode != null && (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) && maxDepth < 5) {
            targetNode = targetNode.parent
            targetNode?.getBoundsInScreen(rect)
            maxDepth++
        }
        
        if (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) return false
        
        val cx = rect.exactCenterX().coerceAtLeast(1f)
        val cy = rect.exactCenterY().coerceAtLeast(1f)
        
        // Multi-toque: Simulamos 3 toques rápidos muy cerca del centro para asegurar el acierto
        val builder = GestureDescription.Builder()
        
        val p1 = Path().apply { moveTo(cx, cy) }
        builder.addStroke(GestureDescription.StrokeDescription(p1, 0L, 40L))
        
        val p2 = Path().apply { moveTo(cx - 15f, cy) }
        builder.addStroke(GestureDescription.StrokeDescription(p2, 50L, 40L))
        
        val p3 = Path().apply { moveTo(cx + 15f, cy) }
        builder.addStroke(GestureDescription.StrokeDescription(p3, 100L, 40L))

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
        
        if (dispatchMultiTapAtCenter(service, node)) { markActionDispatched(); return true }
        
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

log_green "[4/4] Compilando APK v2.5.0 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "ADB no encontrado. Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "TACTILE INJECTION v2.5.0: Enhanced dispatchGesture with multi-tap fallback and explicit key events flag" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: MOTOR TÁCTIL ABSOLUTO APLICADO (v2.5.0)"
log_green "IMPORTANTE: Ve a Ajustes de Android, apaga la Accesibilidad de DashPilotAuto y vuélvela a encender."
log_green "=========================================================="
