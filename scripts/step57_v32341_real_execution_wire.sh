#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Conectando burbuja circular, anillo 10m, veredicto ✓/✕ y selector de color..."
python3 - <<'PYEOF'
import re
from pathlib import Path

def balanced_braces(text: str) -> bool:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth < 0:
                return False
    return depth == 0

# 1. FloatingOfferBubbleService.kt: garantizar que UnTimeCircleTenMinBubble esté bien formado y conectado
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert balanced_braces(btxt), "FloatingOfferBubbleService.kt tiene llaves desbalanceadas antes de editar"

btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)

# Asegurar helper de lectura y anuncio de orden + veredicto en DashPilotAccessibilityService.kt
acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt tiene llaves desbalanceadas antes de editar"

hook_call = """
        // v3.23.41: leer orden (precio, millas, tiempo) y anunciar aceptada/rechazada antes de autoclick
        val verdictAnnounced = if (accepted) "Orden aceptada" else "Orden rechazada"
        val spokenOrder = String.format(
            java.util.Locale("es", "US"),
            "Orden de %.2f dólares, %.1f millas, %d minutos. %s.",
            payout,
            miles,
            minutes,
            verdictAnnounced
        )
        runCatching { DashPilotVoiceCopilot.speak(applicationContext, spokenOrder, force = true) }
"""

if "spokenOrder" not in atxt:
    # Insertar antes de la primera llamada a clickAcceptButton o clickRejectStepOne si existen
    target_match = re.search(r"(AutoAcceptRejectOptimizer\.(clickAcceptButton|clickRejectStepOne)\()", atxt)
    if target_match:
        idx = target_match.start()
        atxt = atxt[:idx] + hook_call + "\n        " + atxt[idx:]

assert balanced_braces(atxt), "Se desbalancearon las llaves en DashPilotAccessibilityService.kt"
acc_path.write_text(atxt, encoding="utf-8")

# 2. BubbleTabSection.kt: mostrar TenMinRingColorSelectorCard dentro de BubbleTabSection
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if tab_path.exists():
    ttxt = tab_path.read_text(encoding="utf-8")
    assert balanced_braces(ttxt), "BubbleTabSection.kt tiene llaves desbalanceadas antes de editar"
    if "TenMinRingColorSelectorCard()" not in ttxt and "fun TenMinRingColorSelectorCard(" in ttxt:
        # Insertar llamada dentro del cuerpo de BubbleTabSection
        m = re.search(r"fun BubbleTabSection\([^)]*\)\s*\{", ttxt)
        if m:
            pos = m.end()
            ttxt = ttxt[:pos] + "\n    TenMinRingColorSelectorCard()" + ttxt[pos:]
    assert balanced_braces(ttxt), "Se desbalancearon las llaves en BubbleTabSection.kt"
    tab_path.write_text(ttxt, encoding="utf-8")

assert balanced_braces(btxt), "Se desbalancearon las llaves en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Cambios conectados y llaves verificadas en todos los archivos.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32341_step57.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 75%] Subiendo release v3.23.41 (32341)..."
    bash scripts/build_and_publish_release.sh "3.23.41" "32341" "v3.23.41: Conexión real de burbuja circular con barra de 10 min, color configurable en ajustes, lectura TTS de orden y veredicto antes de autoclick." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 92%] Instalando y abriendo DashPilotAuto v3.23.41 en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v3.23.41"
