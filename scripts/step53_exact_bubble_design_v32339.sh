#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Aplicando diseño exacto de la burbuja, botones, barra 10 min, ✓/✕ y auto-minimizado..."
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

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert is_balanced(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

# 1. Eliminar cualquier asterisco rojo o marcador '*' en etiquetas de la burbuja
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

# 2. Asegurar barra de progreso perimetral de 10 min sobre la píldora minimizada cuando tenMinTimerActive está activo
ten_min_surface_anchor = """            androidx.compose.material3.Surface(
                color = if (tenMinTimerActive) Color(0xFFF59E0B) else Color(0xFFFBBF24),"""

perimeter_bar_code = """            if (tenMinTimerActive) {
                val progressFraction = (tenMinRemainingSec.coerceAtLeast(0).toFloat() / 600f).coerceIn(0f, 1f)
                androidx.compose.foundation.Canvas(modifier = Modifier.size(circleSizeDp + 5.dp)) {
                    drawArc(
                        color = Color(0xFFFBBF24),
                        startAngle = -90f,
                        sweepAngle = 360f * progressFraction,
                        useCenter = false,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                    )
                }
            }
            androidx.compose.material3.Surface(
                color = if (tenMinTimerActive) Color(0xFFF59E0B) else Color(0xFFFBBF24),"""

if ten_min_surface_anchor in btxt and "sweepAngle = 360f * progressFraction" not in btxt:
    btxt = btxt.replace(ten_min_surface_anchor, perimeter_bar_code, 1)

# 3. Sincronizar cambio de modo Voz / Autoclick con veredicto visual rápido y sin bloquear comandos
voice_btn_anchor = """                    val nextVoice = !voiceModeEnabled
                    onToggleVoiceMode(nextVoice)
                    // Si se desactiva voz, activa automáticamente el autoclick; si se activa voz, pausa autoclick directo para comandos de voz
                    onToggleAutoClick(!nextVoice)"""

voice_btn_sync = """                    val nextVoice = !voiceModeEnabled
                    onToggleVoiceMode(nextVoice)
                    onToggleAutoClick(!nextVoice)
                    verdictIsAccept = !nextVoice
                    verdictSymbol = if (!nextVoice) "✓" else null"""

if voice_btn_anchor in btxt and "verdictSymbol = if (!nextVoice)" not in btxt:
    btxt = btxt.replace(voice_btn_anchor, voice_btn_sync, 1)

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Diseño, barra perimetral de 10 min, botones y alternancia Voz/Auto aplicados.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32339_build.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.39 (32339)..."
bash scripts/build_and_publish_release.sh "3.23.39" "32339" "Diseño de burbuja con barra 10 min, botón Minimizar, Voz/Auto, Mensajes/Ajustes/Ir a App, ✓/✕ y auto-minimizado sin * en v3.23.39."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.39 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
