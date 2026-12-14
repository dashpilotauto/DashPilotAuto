#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

VER_NAME="3.23.43"
VER_CODE="32343"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Activando menú de recuadros con scroll dentro de DashPilotScreen.kt y conectando burbuja..."
python3 - <<'PYEOF'
import re
from pathlib import Path

def brace_balance(text: str) -> int:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
    return depth

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")
assert brace_balance(stxt) == 0, "DashPilotScreen.kt tiene llaves desbalanceadas antes de editar"

# Insertar una franja de recuadros con scroll al inicio del contenido principal de DashPilotScreen
if "ScrollableBoxMenuStrip(" not in stxt or stxt.count("ScrollableBoxMenuStrip(") == 1:
    m = re.search(r"fun DashPilotScreen\([^)]*\)\s*\{", stxt)
    if m:
        insert_pos = m.end()
        visible_strip = """
    val boxMenuLabels = listOf(
        "Inicio",
        "Filtros y AR",
        "Burbuja",
        "Voz",
        "Mensajes",
        "Zona Fría",
        "Historial",
        "Diagnóstico"
    )
    var boxMenuSelectedIdx by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        ScrollableBoxMenuStrip(
            items = boxMenuLabels,
            selectedIndex = boxMenuSelectedIdx,
            accentColor = androidx.compose.ui.graphics.Color(0xFF38BDF8),
            onSelectIndex = { idx -> boxMenuSelectedIdx = idx }
        )
    }
"""
        if "boxMenuLabels" not in stxt:
            stxt = stxt[:insert_pos] + visible_strip + stxt[insert_pos:]

assert brace_balance(stxt) == 0, f"DashPilotScreen.kt quedó con balance {brace_balance(stxt)}"
screen_path.write_text(stxt, encoding="utf-8")

# Asegurar que TenMinRingColorSelectorCard esté visible en BubbleTabSection.kt
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if tab_path.exists():
    ttxt = tab_path.read_text(encoding="utf-8")
    assert brace_balance(ttxt) == 0, "BubbleTabSection.kt tiene llaves desbalanceadas"
    if "fun TenMinRingColorSelectorCard(" in ttxt and "TenMinRingColorSelectorCard()" not in ttxt:
        m_tab = re.search(r"fun BubbleTabSection\([^)]*\)\s*\{", ttxt)
        if m_tab:
            p = m_tab.end()
            ttxt = ttxt[:p] + "\n    TenMinRingColorSelectorCard()\n" + ttxt[p:]
    assert brace_balance(ttxt) == 0, f"BubbleTabSection.kt quedó con balance {brace_balance(ttxt)}"
    tab_path.write_text(ttxt, encoding="utf-8")

# Asegurar que FloatingOfferBubbleService.kt tenga balance 0 y StrokeCap calificado
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, "FloatingOfferBubbleService.kt tiene llaves desbalanceadas"
btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt quedó con balance {brace_balance(btxt)}"
bubble_path.write_text(btxt, encoding="utf-8")

print("OK: Interfaz de menú en recuadros con scroll y ajustes de burbuja activados con balance = 0.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32343_step66.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Menú en recuadros con scroll visible en pantalla principal y ajustes de burbuja activos." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Instalando y abriendo DashPilotAuto v$VER_NAME en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v$VER_NAME ($VER_CODE)"
