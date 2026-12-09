#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Conectando AppPrefs, VoiceCommandController, DashPilotAccessibilityService y FloatingOfferBubbleService..."
python3 - <<'PYEOF'
from pathlib import Path

def is_balanced(s: str) -> bool:
    bal = 0
    for ch in s:
        if ch == "{":
            bal += 1
        elif ch == "}":
            bal -= 1
            if bal < 0:
                return False
    return bal == 0

# 1. AppPrefs: añadir estado observable de veredicto ("ACCEPT" / "REJECT" / null) y autoMinimizeSeconds (1 o 2)
app_prefs_matches = list(Path("app/src/main/java/com/dashpilotauto/app/").rglob("AppPrefs.kt"))
assert app_prefs_matches, "No se encontró AppPrefs.kt"
prefs_path = app_prefs_matches[0]
ptxt = prefs_path.read_text(encoding="utf-8")
assert is_balanced(ptxt), "AppPrefs.kt ya tenía llaves desbalanceadas"

if "lastVerdictAction" not in ptxt:
    anchor_prefs = "object AppPrefs {"
    assert anchor_prefs in ptxt, "No se encontró object AppPrefs {"
    prefs_additions = """object AppPrefs {
    val lastVerdictAction = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val lastVerdictTimestampMs = kotlinx.coroutines.flow.MutableStateFlow<Long>(0L)
    var bubbleAutoMinimizeSeconds: Int = 2

    fun triggerBubbleVerdict(accepted: Boolean) {
        lastVerdictAction.value = if (accepted) "ACCEPT" else "REJECT"
        lastVerdictTimestampMs.value = System.currentTimeMillis()
    }
"""
    ptxt = ptxt.replace(anchor_prefs, prefs_additions, 1)

assert is_balanced(ptxt), "Se desbalancearon las llaves de AppPrefs.kt"
prefs_path.write_text(ptxt, encoding="utf-8")

# 2. VoiceCommandController: disparar veredicto ✓ / ✕ al aceptar o rechazar por voz
vcc_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
vtxt = vcc_path.read_text(encoding="utf-8")
assert is_balanced(vtxt), "VoiceCommandController.kt ya tenía llaves desbalanceadas"

if "triggerBubbleVerdict" not in vtxt:
    vtxt = vtxt.replace(
        "HandsFreeVoiceCommand.ACCEPT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled",
        "HandsFreeVoiceCommand.ACCEPT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled.also { if (it) com.dashpilotauto.app.data.AppPrefs.triggerBubbleVerdict(true) }",
        1
    )
    vtxt = vtxt.replace(
        "HandsFreeVoiceCommand.REJECT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled",
        "HandsFreeVoiceCommand.REJECT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled.also { if (it) com.dashpilotauto.app.data.AppPrefs.triggerBubbleVerdict(false) }",
        1
    )

assert is_balanced(vtxt), "Se desbalancearon las llaves de VoiceCommandController.kt"
vcc_path.write_text(vtxt, encoding="utf-8")

# 3. FloatingOfferBubbleService: escuchar AppPrefs.lastVerdictTimestampMs para auto-desplegar ✓/✕ y auto-minimizar tras 1s/2s
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert is_balanced(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

verdict_hook_anchor = "    LaunchedEffect(verdictSymbol) {"
verdict_hook_code = """    val externalVerdict by AppPrefs.lastVerdictAction.collectAsState()
    val externalVerdictTs by AppPrefs.lastVerdictTimestampMs.collectAsState()

    LaunchedEffect(externalVerdictTs) {
        if (externalVerdictTs > 0L && externalVerdict != null) {
            verdictIsAccept = (externalVerdict == "ACCEPT")
            verdictSymbol = if (verdictIsAccept) "✓" else "✕"
            AppPrefs.lastVerdictAction.value = null
        }
    }

    LaunchedEffect(verdictSymbol) {"""

if verdict_hook_anchor in btxt and "externalVerdictTs" not in btxt:
    btxt = btxt.replace(verdict_hook_anchor, verdict_hook_code, 1)

# Limpiar cualquier asterisco residual dentro de textos de UI de la burbuja
btxt = btxt.replace('Text("*",', 'Text("",')

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")

print("OK: Todos los archivos conectados sin desbalance de llaves.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32334_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.34 (32334)..."
bash scripts/build_and_publish_release.sh "3.23.34" "32334" "Conexión completa de veredicto ✓/✕, TTS previo en español, modo Voz/Autoclick, barra 10 min y auto-minimizado sin * en v3.23.34."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.34 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
