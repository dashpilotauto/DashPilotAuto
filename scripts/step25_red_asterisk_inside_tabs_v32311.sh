#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y marcando controles nuevos con '*' rojo dentro de pestañas y burbuja..."
git add -A
git commit -m "BACKUP before v3.23.11 red asterisk on new inner controls" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. DashPilotScreen.kt: '*' rojo en Confirmación auditiva (TTS) y en Probar audio TTS
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

old_row_block = '''                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    ThemedSwitch(checked = stateVal, onCheckedChange = onChange, theme = theme)
                }'''

new_row_block = '''                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        if (label.contains("TTS")) {
                            Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                        }
                    }
                    ThemedSwitch(checked = stateVal, onCheckedChange = onChange, theme = theme)
                }'''

if 'if (label.contains("TTS"))' not in stxt and old_row_block in stxt:
    stxt = stxt.replace(old_row_block, new_row_block, 1)

old_test_txt = '''                Text("Probar audio TTS", fontSize = 12.sp, fontWeight = FontWeight.Bold)'''
new_test_txt = '''                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Probar audio TTS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                }'''

if 'Text("Probar audio TTS"' in stxt and new_test_txt not in stxt:
    stxt = stxt.replace(old_test_txt, new_test_txt, 1)

screen_path.write_text(stxt, encoding="utf-8")
print("OK: '*' rojo agregado en controles nuevos de VozTabSection (DashPilotScreen.kt).")

# 2. FloatingOfferBubbleService.kt: '*' rojo en controles nuevos de expandedPanel
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_solo_txt = '''                            Text(
                                text = if (isSoloVoice) "Modo: Solo Voz" else "Activar Solo Voz",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )'''

new_solo_txt = '''                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = if (isSoloVoice) "Modo: Solo Voz" else "Activar Solo Voz",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }'''

if "Activar Solo Voz" in btxt and new_solo_txt not in btxt:
    btxt = btxt.replace(old_solo_txt, new_solo_txt, 1)

old_hear_txt = '''                            Text(
                                text = if (VoiceCommandController.hasActiveOfferDetected || state.hasOffer) "Oír Oferta" else "Oír Comando",
                                color = Color(0xFF38BDF8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )'''

new_hear_txt = '''                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = if (VoiceCommandController.hasActiveOfferDetected || state.hasOffer) "Oír Oferta" else "Oír Comando",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }'''

if "Oír Oferta" in btxt and new_hear_txt not in btxt:
    btxt = btxt.replace(old_hear_txt, new_hear_txt, 1)

bubble_path.write_text(btxt, encoding="utf-8")
print("OK: '*' rojo agregado en controles nuevos de expandedPanel (FloatingOfferBubbleService.kt).")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32311_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.11 (32311)..."
bash scripts/build_and_publish_release.sh "3.23.11" "32311" "Marca con asterisco rojo (*) los controles nuevos dentro de la pestaña Voz y dentro de la burbuja desplegada."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.11 en el teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
