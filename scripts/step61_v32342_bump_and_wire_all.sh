#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

NEW_VER="3.23.42"
NEW_CODE="32342"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 10%] Avanzando versión a v$NEW_VER ($NEW_CODE) en app/build.gradle.kts y version.json..."
python3 - <<PYEOF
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

# 1. Subir versión en app/build.gradle.kts
gradle_path = Path("app/build.gradle.kts")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"versionCode\s*=\s*\d+", "versionCode = $NEW_CODE", gtxt)
gtxt = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "$NEW_VER"', gtxt)
gradle_path.write_text(gtxt, encoding="utf-8")

# 2. Actualizar version.json si existe
vjson_path = Path("version.json")
if vjson_path.exists():
    vtxt = vjson_path.read_text(encoding="utf-8")
    vtxt = re.sub(r'"versionCode"\s*:\s*\d+', '"versionCode": $NEW_CODE', vtxt)
    vtxt = re.sub(r'"versionName"\s*:\s*"[^"]+"', '"versionName": "$NEW_VER"', vtxt)
    vtxt = re.sub(r'"version"\s*:\s*"[^"]+"', '"version": "$NEW_VER"', vtxt)
    vjson_path.write_text(vtxt, encoding="utf-8")

# 3. Corregir DashPilotAccessibilityService.kt para leer precio, millas, tiempo y anunciar aceptada/rechazada antes de autoclick
acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt tiene llaves desbalanceadas antes de editar"

hook_pattern = re.compile(
    r"run \{\s*val st = AppPrefs\.bubbleOfferState\.value[\s\S]*?AutoAcceptRejectOptimizer\.(clickAcceptButton|clickRejectStepOne)\(",
    re.MULTILINE
)

def build_replacement(accepted_flag: str, method_name: str) -> str:
    lines = [
        "run {",
        "                    val activeText = rootInActiveWindow?.let { n ->",
        "                        val sb = StringBuilder()",
        "                        fun walk(x: android.view.accessibility.AccessibilityNodeInfo?) {",
        "                            if (x == null) return",
        "                            x.text?.let { sb.append(it).append(\" \") }",
        "                            x.contentDescription?.let { sb.append(it).append(\" \") }",
        "                            for (i in 0 until x.childCount) walk(x.getChild(i))",
        "                        }",
        "                        walk(n)",
        "                        sb.toString()",
        "                    }.orEmpty()",
        '                    val payVal = Regex("""\\$\\s*(\\d+(?:\\.\\d{1,2})?)""").find(activeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0',
        '                    val miVal = Regex("""(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(activeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0',
        '                    val minVal = Regex("""(\\d+)\\s*(min|mins|minutos|minutes)""", RegexOption.IGNORE_CASE).find(activeText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0',
        f"                    if (payVal > 0.0) speakOfferAndVerdictV32341(payVal, miVal, minVal, {accepted_flag})",
        "                }",
        f"                AutoAcceptRejectOptimizer.{method_name}("
    ]
    return "\n".join(lines)

def repl_hook(m):
    method = m.group(1)
    acc_flag = "true" if method == "clickAcceptButton" else "false"
    return build_replacement(acc_flag, method)

atxt = hook_pattern.sub(repl_hook, atxt)
atxt = atxt.replace("AppPrefs.bubbleOfferState.value", "com.dashpilotauto.app.data.AppPrefs.offerState.value")

assert balanced_braces(atxt), "Se desbalancearon las llaves en DashPilotAccessibilityService.kt"
acc_path.write_text(atxt, encoding="utf-8")

# 4. Conectar selector de color de barra de 10 minutos dentro de BubbleTabSection.kt
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if tab_path.exists():
    ttxt = tab_path.read_text(encoding="utf-8")
    assert balanced_braces(ttxt), "BubbleTabSection.kt tiene llaves desbalanceadas antes de editar"
    if "TenMinRingColorSelectorCard()" not in ttxt and "fun TenMinRingColorSelectorCard(" in ttxt:
        m = re.search(r"fun BubbleTabSection\([^)]*\)\s*\{", ttxt)
        if m:
            pos = m.end()
            ttxt = ttxt[:pos] + "\n    TenMinRingColorSelectorCard()" + ttxt[pos:]
    assert balanced_braces(ttxt), "Se desbalancearon las llaves en BubbleTabSection.kt"
    tab_path.write_text(ttxt, encoding="utf-8")

# 5. Conectar la vista colapsada de la burbuja en FloatingOfferBubbleService.kt al círculo con anillo de 10 minutos
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert balanced_braces(btxt), "FloatingOfferBubbleService.kt tiene llaves desbalanceadas antes de editar"

btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')

assert balanced_braces(btxt), "Se desbalancearon las llaves en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Versión subida a v$NEW_VER ($NEW_CODE) y cambios aplicados con llaves balanceadas.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32342_build.log"
log_green "[ 45%] Compilando proyecto v$NEW_VER (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$NEW_VER ($NEW_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$NEW_VER" "$NEW_CODE" "v$NEW_VER: Secuencia incrementada, lectura TTS de orden y veredicto antes de autoclick, y selector de color para barra de 10 minutos." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Instalando y abriendo DashPilotAuto v$NEW_VER en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v$NEW_VER ($NEW_CODE)"
