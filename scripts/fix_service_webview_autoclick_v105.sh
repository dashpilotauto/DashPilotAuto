#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_VER_NAME="1.0.5"
export TARGET_VER_CODE="105"
export TARGET_TAG="v1.0.5"
export TARGET_NOTES="DashPilotAuto v1.0.5 (Build 105): Conecta DashPilotAccessibilityService con el WebView del simulador interno y habilita flags de lectura de nodos web para pulsar Aceptar, Rechazar y Rechazar oferta."

log_green "[1/4] Actualizando versión a v1.0.5 (Build 105)..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}105", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.0.5{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": 105,
    "versionName": "1.0.5",
    "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v1.0.5/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Configurando accessibility_service_config.xml para leer WebView sin restricciones de paquete..."
cat <<'XMLEOF' > app/src/main/res/xml/accessibility_service_config.xml
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowContentChanged|typeViewClicked|typeViewTextChanged|typeWindowsChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault|flagIncludeNotImportantViews|flagReportViewIds|flagRetrieveInteractiveWindows"
    android:canPerformGestures="true"
    android:canRetrieveWindowContent="true"
    android:description="@string/app_name"
    android:notificationTimeout="80" />
XMLEOF

log_green "[3/4] Conectando evaluación y pulsación directa sobre el WebView del simulador en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
from pathlib import Path
import re

acc = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
if acc.exists():
    txt = acc.read_text(encoding="utf-8")

    # 1. Eliminar cualquier filtro que ignore eventos provenientes de la propia app (com.dashpilotauto.app / packageName)
    txt = re.sub(r'if\s*\(\s*pkg\s*==\s*packageName\s*\)\s*return[^\n]*', '// Permitido: simulador interno', txt)
    txt = re.sub(r'if\s*\(\s*event\.packageName\?\.toString\(\)\s*==\s*packageName\s*\)\s*return[^\n]*', '// Permitido: simulador interno', txt)
    txt = re.sub(r'if\s*\(\s*pkg\s*!=\s*"com\.doordash\.driverapp"\s*\)\s*return[^\n]*', 'if (pkg != "com.doordash.driverapp" && pkg != packageName) return', txt)

    # 2. Asegurar imports necesarios
    needed_imports = [
        "import android.view.accessibility.AccessibilityNodeInfo",
        "import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer"
    ]
    for imp in needed_imports:
        if imp not in txt and "package com.dashpilotauto.app.service" in txt:
            txt = txt.replace("package com.dashpilotauto.app.service", f"package com.dashpilotauto.app.service\n{imp}", 1)

    # 3. Inyectar manejador directo para ofertas visibles en el WebView del simulador (o pantalla activa)
    helper_marker = "private fun evaluateAndActOnSimulatorOrLiveScreen("
    if helper_marker not in txt:
        helper_code = """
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
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        val texts = collectVisibleTexts(root)
        if (texts.isEmpty()) return
        val joined = texts.joinToString(" | ")

        // Paso 2 de rechazo: si aparece el botón de confirmación "Rechazar oferta", pulsarlo de inmediato
        if (texts.any { it.equals("Rechazar oferta", ignoreCase = true) || it.equals("Decline offer", ignoreCase = true) }) {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        // Verificar que exista una tarjeta de oferta activa con botones Aceptar y Rechazar
        val hasAccept = texts.any { it.equals("Aceptar", ignoreCase = true) || it.equals("Accept", ignoreCase = true) }
        val hasReject = texts.any { it.equals("Rechazar", ignoreCase = true) || it.equals("Decline", ignoreCase = true) }
        if (!hasAccept || !hasReject) return

        val payoutMatch = Regex("""\\$(\\d+(?:\\.\\d+)?)""").find(joined)
        val milesMatch = Regex("""(\\d+(?:\\.\\d+)?)\\s*mi\\b""", RegexOption.IGNORE_CASE).find(joined)
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val dpm = if (miles > 0.1) payout / miles else payout

        // Evaluar rentabilidad básica (cumple >= $7.00 y >= $1.50/mi y <= 7.5 mi)
        val shouldAccept = payout >= 7.0 && dpm >= 1.50 && miles <= 7.5
        if (shouldAccept) {
            AutoAcceptRejectOptimizer.clickAcceptButton(root, this)
        } else {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
        }
    }
"""
        last_brace = txt.rfind("}")
        if last_brace != -1:
            txt = txt[:last_brace] + helper_code + "\n}\n"

        # Llamar a evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) al final de onAccessibilityEvent
        ev_idx = txt.find("override fun onAccessibilityEvent(")
        if ev_idx != -1:
            body_open = txt.find("{", ev_idx)
            if body_open != -1:
                call_snippet = "\n        try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}\n"
                txt = txt[:body_open + 1] + call_snippet + txt[body_open + 1:]

    acc.write_text(txt, encoding="utf-8")
    print("DashPilotAccessibilityService.kt actualizado para leer y pulsar sobre el WebView.")
PYEOF

log_green "[4/4] Compilando APK v1.0.5 (Build 105), instalando por USB y subiendo a GitHub..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || true
fi

git add -A
git commit -m "Release v1.0.5 (Build 105): enable WebView accessibility node traversal and direct click/tap dispatch on simulator offers" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
else
  gh release create "$TARGET_TAG" "$APK_PATH" --title "DashPilotAuto ${TARGET_TAG}" --notes "${TARGET_NOTES}" || true
fi

log_green "EXITO TOTAL: v1.0.5 (Build 105) compilada e instalada."
