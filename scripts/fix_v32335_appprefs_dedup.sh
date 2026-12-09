#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Eliminando el bloque duplicado de lastVerdictAction en AppPrefs.kt..."
python3 - <<'PYEOF'
from pathlib import Path

prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = prefs_path.read_text(encoding="utf-8")

dup_block = """    private val bubbleSuiteInitialized: Boolean = true
    val lastVerdictAction = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val lastVerdictTimestampMs = kotlinx.coroutines.flow.MutableStateFlow<Long>(0L)
    var bubbleAutoMinimizeSeconds: Int = 2
    var bubbleTenMinActive: Boolean = false

    fun triggerBubbleVerdict(accepted: Boolean) {
        lastVerdictAction.value = if (accepted) "ACCEPT" else "REJECT"
        lastVerdictTimestampMs.value = System.currentTimeMillis()
    }
"""

assert dup_block in txt, "No se encontró el bloque duplicado en AppPrefs.kt"
txt = txt.replace(dup_block, "    var bubbleTenMinActive: Boolean = false\n", 1)
prefs_path.write_text(txt, encoding="utf-8")
print("OK: Bloque duplicado eliminado de AppPrefs.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32335_build.log"
log_green "[ 50%] Verificando compilación (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.35 (32335)..."
bash scripts/build_and_publish_release.sh "3.23.35" "32335" "Suite completa de burbuja sin * rojos, TTS previo en español, alternancia Voz/Autoclick, barra 10 min, insignias ✓/✕ y auto-minimizado en v3.23.35."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.35 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
