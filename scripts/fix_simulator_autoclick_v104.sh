#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_VER_NAME="1.0.4"
export TARGET_VER_CODE="104"
export TARGET_TAG="v1.0.4"
export TARGET_NOTES="DashPilotAuto v1.0.4 (Build 104): Habilita canPerformGestures y refuerza clic + gesto tactil en Aceptar, Rechazar y Rechazar oferta sobre el simulador."

log_green "[1/4] Actualizando versión a v1.0.4 (Build 104)..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}104", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.0.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": 104,
    "versionName": "1.0.4",
    "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v1.0.4/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Asegurando canRetrieveWindowContent y canPerformGestures en accessibility_service_config.xml..."
python3 - <<'PYEOF'
from pathlib import Path
import re

cfg = Path("app/src/main/res/xml/accessibility_service_config.xml")
if cfg.exists():
    ctxt = cfg.read_text(encoding="utf-8")
    if 'android:canRetrieveWindowContent=' not in ctxt:
        ctxt = ctxt.replace("<accessibility-service", '<accessibility-service\n    android:canRetrieveWindowContent="true"', 1)
    else:
        ctxt = re.sub(r'android:canRetrieveWindowContent="[^"]*"', 'android:canRetrieveWindowContent="true"', ctxt)

    if 'android:canPerformGestures=' not in ctxt:
        ctxt = ctxt.replace("<accessibility-service", '<accessibility-service\n    android:canPerformGestures="true"', 1)
    else:
        ctxt = re.sub(r'android:canPerformGestures="[^"]*"', 'android:canPerformGestures="true"', ctxt)

    cfg.write_text(ctxt, encoding="utf-8")
    print("accessibility_service_config.xml actualizado.")
PYEOF

log_green "[3/4] Escribiendo AutoAcceptRejectOptimizer.kt con respaldo táctil de precisión..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine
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
    @Volatile
    private var lastActionTimestampMs: Long = 0L

    @Volatile
    private var lastHandledOfferFingerprint: String = ""

    @Volatile
    private var lastHandledTimestampMs: Long = 0L

    private const val MIN_TAP_INTERVAL_MS = 250L
    private const val DUPLICATE_OFFER_WINDOW_MS = 1800L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        return (nowMs - lastActionTimestampMs) >= MIN_TAP_INTERVAL_MS
    }

    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) {
        lastActionTimestampMs = nowMs
    }

    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < DUPLICATE_OFFER_WINDOW_MS) {
            return false
        }
        lastHandledOfferFingerprint = clean
        lastHandledTimestampMs = nowMs
        return true
    }

    fun resetOfferCycle() {
        lastHandledOfferFingerprint = ""
        lastHandledTimestampMs = 0L
    }

    fun findNodeByLabels(
        root: AccessibilityNodeInfo?,
        labels: List<String>
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        val targets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (targets.isEmpty()) return null

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()

            val matches = targets.any { target ->
                textVal == target ||
                    descVal == target ||
                    (target.length >= 6 && (textVal.contains(target) || descVal.contains(target)))
            }

            if (matches) return current

            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun dispatchTapAtCenter(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) return false
        val x = rect.exactCenterX().coerceAtLeast(1f)
        val y = rect.exactCenterY().coerceAtLeast(1f)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun triggerNodeOrGesture(
        service: AccessibilityService?,
        node: AccessibilityNodeInfo?
    ): Boolean {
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

        if (dispatchTapAtCenter(service, node)) {
            markActionDispatched()
            return true
        }

        return false
    }

    fun clickAcceptButton(
        root: AccessibilityNodeInfo?,
        service: AccessibilityService? = null
    ): Boolean {
        if (!canDispatchAction()) return false
        val target = findNodeByLabels(
            root = root,
            labels = listOf("Aceptar", "Accept")
        ) ?: return false
        val ok = triggerNodeOrGesture(service, target)
        if (ok) resetOfferCycle()
        return ok
    }

    fun clickRejectStepOneOrConfirm(
        root: AccessibilityNodeInfo?,
        service: AccessibilityService? = null
    ): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(
            root = root,
            labels = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        )
        if (confirmNode != null) {
            val ok = triggerNodeOrGesture(service, confirmNode)
            if (ok) resetOfferCycle()
            return ok
        }

        val rejectNode = findNodeByLabels(
            root = root,
            labels = listOf("Rechazar", "Decline")
        ) ?: return false
        return triggerNodeOrGesture(service, rejectNode)
    }
}
KTEOF

log_green "[4/4] Compilando APK v1.0.4 (Build 104), instalando por USB y subiendo a GitHub..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || true
fi

git add -A
git commit -m "Release v1.0.4 (Build 104): enable accessibility gestures and reinforce accept/reject click and tap fallback on simulator" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
else
  gh release create "$TARGET_TAG" "$APK_PATH" --title "DashPilotAuto ${TARGET_TAG}" --notes "${TARGET_NOTES}" || true
fi

log_green "EXITO TOTAL: v1.0.4 (Build 104) compilada e instalada."
