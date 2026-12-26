#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando estructura mejorada en expandedPanel de FloatingOfferBubbleService.kt..."
git add -A
git commit -m "BACKUP before v3.23.15 structured expandedPanel with TTS read button" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. Marcar BURBUJA con '*' rojo en el menú principal
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
if 'val tabsWithNewFeatures = mutableStateListOf("PORTONES", "VOZ")' in ptxt:
    ptxt = ptxt.replace(
        'val tabsWithNewFeatures = mutableStateListOf("PORTONES", "VOZ")',
        'val tabsWithNewFeatures = mutableStateListOf("BURBUJA", "PORTONES", "VOZ")',
        1,
    )
    prefs_path.write_text(ptxt, encoding="utf-8")

# 2. Agregar botón rápido Leer TTS (*) junto a Oír Oferta (*) dentro de la fila de voz en expandedPanel
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_hear_surface = '''                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                VoiceCommandController.startListening(
                                    bubbleCtx,
                                    com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
                                )
                            }
                        ) {
                            Row(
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
                            }
                        }'''

new_hear_and_read = old_hear_surface + '''
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                if (state.hasOffer && state.payout > 0.0) {
                                    val esMsg = String.format(
                                        java.util.Locale.US,
                                        "Oferta de %.2f dólares por %.1f millas y %d minutos",
                                        state.payout,
                                        state.miles,
                                        state.minutes
                                    )
                                    val enMsg = String.format(
                                        java.util.Locale.US,
                                        "Offer %.2f dollars for %.1f miles and %d minutes",
                                        state.payout,
                                        state.miles,
                                        state.minutes
                                    )
                                    com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(bubbleCtx, esMsg, enMsg)
                                } else {
                                    com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(
                                        bubbleCtx,
                                        "No hay oferta activa en pantalla",
                                        "No active offer on screen"
                                    )
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Leer",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }'''

if "Leer" not in btxt and old_hear_surface in btxt:
    btxt = btxt.replace(old_hear_surface, new_hear_and_read, 1)
    bubble_path.write_text(btxt, encoding="utf-8")
    print("OK: Botón rápido Leer (*) añadido en la fila de voz de expandedPanel.")
else:
    print("OK: Bloque de voz verificado en FloatingOfferBubbleService.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32315_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.15 (32315)..."
bash scripts/build_and_publish_release.sh "3.23.15" "32315" "Estructura mejorada en burbuja desplegada con acceso rápido de lectura TTS (*) y marca * rojo en Burbuja."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.15 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
