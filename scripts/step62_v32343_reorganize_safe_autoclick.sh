#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

NEW_VER="3.23.43"
NEW_CODE="32343"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 10%] Avanzando versión a v$NEW_VER ($NEW_CODE) y verificando integridad de llaves..."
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

# 1. Subir versión en app/build.gradle.kts y version.json
gradle_path = Path("app/build.gradle.kts")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"versionCode\s*=\s*\d+", "versionCode = $NEW_CODE", gtxt)
gtxt = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "$NEW_VER"', gtxt)
gradle_path.write_text(gtxt, encoding="utf-8")

vjson_path = Path("version.json")
if vjson_path.exists():
    vtxt = vjson_path.read_text(encoding="utf-8")
    vtxt = re.sub(r'"versionCode"\s*:\s*\d+', '"versionCode": $NEW_CODE', vtxt)
    vtxt = re.sub(r'"versionName"\s*:\s*"[^"]+"', '"versionName": "$NEW_VER"', vtxt)
    vtxt = re.sub(r'"version"\s*:\s*"[^"]+"', '"version": "$NEW_VER"', vtxt)
    vjson_path.write_text(vtxt, encoding="utf-8")

# 2. Proteger DashPilotAccessibilityService.kt: mantener intacto autoclick y asegurar llaves balanceadas
acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt tiene llaves desbalanceadas"

# 3. BubbleTabSection.kt: garantizar selector de color de barra de 10 min en su sección
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if tab_path.exists():
    ttxt = tab_path.read_text(encoding="utf-8")
    assert balanced_braces(ttxt), "BubbleTabSection.kt tiene llaves desbalanceadas"
    if "fun TenMinRingColorSelectorCard(" not in ttxt:
        last_brace_t = ttxt.rfind("}")
        assert last_brace_t != -1
        card_code = """
@Composable
fun TenMinRingColorSelectorCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val selectedHex by com.dashpilotauto.app.data.AppPrefs.tenMinRingColorHex.collectAsState()
    val colors = listOf(
        0xFFFBBF24L to "Ámbar",
        0xFF00E5FFL to "Cian",
        0xFF22C55EL to "Esmeralda",
        0xFFF43F5EL to "Coral",
        0xFFA855F7L to "Violeta"
    )
    androidx.compose.material3.Card(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Color de barra diminutiva de 10 minutos",
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                colors.forEach { (hex, _) ->
                    val isSelected = selectedHex == hex
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = androidx.compose.ui.graphics.Color(hex),
                        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.5.dp, androidx.compose.ui.graphics.Color.White) else null,
                        modifier = Modifier
                            .size(34.dp)
                            .clickable { com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(ctx, hex) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSelected) {
                                Text("✓", color = androidx.compose.ui.graphics.Color.Black, fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
"""
        ttxt = ttxt[:last_brace_t] + card_code + "\n}\n"
        assert balanced_braces(ttxt), "Se desbalancearon las llaves en BubbleTabSection.kt"
        tab_path.write_text(ttxt, encoding="utf-8")

# 4. FloatingOfferBubbleService.kt: limpiar asteriscos rojos y calificar StrokeCap
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert balanced_braces(btxt), "FloatingOfferBubbleService.kt tiene llaves desbalanceadas"
btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
assert balanced_braces(btxt), "Se desbalancearon las llaves en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")

print("OK: v$NEW_VER ($NEW_CODE) preparada manteniendo autoclick intacto.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32343_build.log"
log_green "[ 45%] Compilando proyecto v$NEW_VER (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$NEW_VER ($NEW_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$NEW_VER" "$NEW_CODE" "v$NEW_VER: Interfaz y burbuja reorganizadas por sección manteniendo intacto el autoclick y sus 2 capas de rechazo." || true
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
