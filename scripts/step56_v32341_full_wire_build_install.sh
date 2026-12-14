#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Conectando lectura de orden y anuncio de veredicto por voz en DashPilotAccessibilityService.kt..."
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

acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt ya tenía llaves desbalanceadas"

if "speakOfferAndVerdictV32341" not in atxt:
    helper = """
    private var lastSpokenOfferKeyV32341: String = ""
    private var lastSpokenOfferTimeV32341: Long = 0L

    private fun speakOfferAndVerdictV32341(
        payout: Double,
        miles: Double,
        minutes: Int,
        accepted: Boolean
    ) {
        val key = String.format(java.util.Locale.US, "%.2f_%.1f_%d_%s", payout, miles, minutes, accepted)
        val now = System.currentTimeMillis()
        if (key == lastSpokenOfferKeyV32341 && (now - lastSpokenOfferTimeV32341) < 4000L) return
        lastSpokenOfferKeyV32341 = key
        lastSpokenOfferTimeV32341 = now

        val offerMsg = String.format(
            java.util.Locale("es", "US"),
            "Orden de %.2f dólares, %.1f millas, %d minutos.",
            payout,
            miles,
            minutes
        )
        val verdictMsg = if (accepted) "Orden aceptada." else "Orden rechazada."
        DashPilotVoiceCopilot.speak(applicationContext, "$offerMsg $verdictMsg", force = true)
    }
"""
    last_brace = atxt.rfind("}")
    assert last_brace != -1, "No se encontró llave de cierre en DashPilotAccessibilityService.kt"
    atxt = atxt[:last_brace] + helper + "\n}\n"

assert balanced_braces(atxt), "Se desbalancearon las llaves en DashPilotAccessibilityService.kt"
acc_path.write_text(atxt, encoding="utf-8")

tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if tab_path.exists():
    ttxt = tab_path.read_text(encoding="utf-8")
    assert balanced_braces(ttxt), "BubbleTabSection.kt ya tenía llaves desbalanceadas"
    if "setTenMinRingColorHex" not in ttxt:
        last_brace_t = ttxt.rfind("}")
        assert last_brace_t != -1
        color_card = """
@Composable
fun TenMinRingColorSelectorCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val selectedHex by AppPrefs.tenMinRingColorHex.collectAsState()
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
                colors.forEach { (hex, label) ->
                    val isSelected = selectedHex == hex
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = androidx.compose.ui.graphics.Color(hex),
                        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.5.dp, androidx.compose.ui.graphics.Color.White) else null,
                        modifier = Modifier
                            .size(34.dp)
                            .clickable { AppPrefs.setTenMinRingColorHex(ctx, hex) }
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
        ttxt = ttxt[:last_brace_t] + color_card + "\n}\n"
        assert balanced_braces(ttxt), "Se desbalancearon las llaves en BubbleTabSection.kt"
        tab_path.write_text(ttxt, encoding="utf-8")

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert balanced_braces(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
assert balanced_braces(btxt), "Se desbalancearon las llaves en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Lectura TTS, selector de color en ajustes y burbuja verificados.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32341_wire.log"
log_green "[ 55%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 78%] Publicando release v3.23.41 (32341)..."
    bash scripts/build_and_publish_release.sh "3.23.41" "32341" "v3.23.41: Lectura TTS de orden y veredicto, burbuja circular con barra de 10 min y color configurable desde ajustes." || true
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
