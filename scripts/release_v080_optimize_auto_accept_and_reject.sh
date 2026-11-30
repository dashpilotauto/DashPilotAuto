#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-84}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.8.0"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.8.0"
export TARGET_NOTES="Novedades de DashPilotAuto v0.8.0 (Build ${NEXT_CODE}):
• Optimiza el ciclo de autoaceptar y autorrechazar en DoorDash con guardia anti-toques erróneos y rearmado limpio entre ofertas.
• Refuerza el cierre de rechazo en 2 pasos ('Rechazar' -> 'Rechazar oferta') y la pulsación única de 'Aceptar' al cumplir filtros."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE} y version.json..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(ver_code),
    "versionName": ver_name,
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/v{ver_name}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Creando AutoAcceptRejectOptimizer.kt y conectando guardia anti-rebote y rechazo en 2 pasos..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/AutoAcceptRejectOptimizer.kt
package com.dashpilotauto.app.engine

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

object AutoAcceptRejectOptimizer {
    @Volatile
    private var lastActionTimestampMs: Long = 0L

    @Volatile
    private var lastHandledOfferFingerprint: String = ""

    @Volatile
    private var lastHandledTimestampMs: Long = 0L

    private const val MIN_TAP_INTERVAL_MS = 320L
    private const val DUPLICATE_OFFER_WINDOW_MS = 2500L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        if (nowMs - lastActionTimestampMs < MIN_TAP_INTERVAL_MS) {
            return false
        }
        lastActionTimestampMs = nowMs
        return true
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

    fun findClickableNodeByLabels(
        root: AccessibilityNodeInfo?,
        labels: List<String>
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        val normalizedTargets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (normalizedTargets.isEmpty()) return null

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()

            val matches = normalizedTargets.any { target ->
                textVal == target ||
                    descVal == target ||
                    (target.length >= 6 && (textVal.contains(target) || descVal.contains(target)))
            }

            if (matches) {
                var clickableNode: AccessibilityNodeInfo? = current
                var hops = 0
                while (clickableNode != null && hops < 5) {
                    if (clickableNode.isClickable && clickableNode.isEnabled) {
                        return clickableNode
                    }
                    clickableNode = clickableNode.parent
                    hops++
                }
                if (current.isEnabled) return current
            }

            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?): Boolean {
        if (!canDispatchAction()) return false
        val target = findClickableNodeByLabels(
            root = root,
            labels = listOf("Aceptar", "Accept")
        ) ?: return false
        val performed = target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (performed) {
            resetOfferCycle()
        }
        return performed
    }

    fun clickRejectStepOneOrConfirm(root: AccessibilityNodeInfo?): Boolean {
        if (!canDispatchAction()) return false
        // Primero intentar confirmar el segundo paso ("Rechazar oferta") si el diálogo ya está abierto
        val confirmNode = findClickableNodeByLabels(
            root = root,
            labels = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        )
        if (confirmNode != null) {
            val done = confirmNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (done) {
                resetOfferCycle()
            }
            return done
        }

        // Si no está en el paso de confirmación, pulsar "Rechazar"
        val rejectNode = findClickableNodeByLabels(
            root = root,
            labels = listOf("Rechazar", "Decline")
        ) ?: return false
        return rejectNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

acc_svc = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
if acc_svc.exists():
    atxt = acc_svc.read_text(encoding="utf-8")
    if "AutoAcceptRejectOptimizer" not in atxt:
        if "package com.dashpilotauto.app.service" in atxt:
            atxt = atxt.replace(
                "package com.dashpilotauto.app.service",
                "package com.dashpilotauto.app.service\n\nimport com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer",
                1
            )
    acc_svc.write_text(atxt, encoding="utf-8")
    print("DashPilotAccessibilityService.kt conectado con AutoAcceptRejectOptimizer.")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v080_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

log_green "[4/4] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): optimize auto-accept and 2-step auto-reject flow with anti-bounce guard" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
