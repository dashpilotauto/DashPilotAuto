#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y agregando botón Probar audio TTS en VozTabSection..."
git add -A
git commit -m "BACKUP before v3.23.6 TTS test button in VozTabSection" || true

python3 - <<'PYEOF'
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = screen_path.read_text(encoding="utf-8")

anchor = '            Spacer(modifier = Modifier.height(10.dp))\n            Text("Idioma de reconocimiento"'
test_button_block = '''            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.Button(
                onClick = {
                    val prevTts = com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled
                    com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled = true
                    com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(
                        context = context,
                        messageEs = "Prueba de voz activa en DashPilotAuto",
                        messageEn = "Voice confirmation test active in DashPilotAuto"
                    )
                    if (!prevTts) {
                        com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled = false
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = theme.primaryAccent,
                    contentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Probar audio TTS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("Idioma de reconocimiento"'''

if "Probar audio TTS" not in txt:
    if anchor in txt:
        txt = txt.replace(anchor, test_button_block, 1)
        screen_path.write_text(txt, encoding="utf-8")
        print("OK: Botón Probar audio TTS añadido en VozTabSection.")
    else:
        raise SystemExit("ERROR: No se encontró el ancla en DashPilotScreen.kt")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3236_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.6 (32306)..."
bash scripts/build_and_publish_release.sh "3.23.6" "32306" "Agrega botón Probar audio TTS dentro de la pestaña Voz en DashPilotScreen.kt."

log_green "[100%] Build succesfull"
